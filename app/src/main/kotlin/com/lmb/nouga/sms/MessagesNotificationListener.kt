package com.lmb.nouga.sms

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.SharedPrefsReplyLog

/**
 * Écoute les notifications de Google Messages pour capter les messages RCS (inaccessibles autrement)
 * et y répond via l'action « Répondre » de la notification. Les SMS sont laissés au [SmsAutoReplyReceiver].
 */
class MessagesNotificationListener : NotificationListenerService() {

  override fun onNotificationPosted(sbn: StatusBarNotification) {
    if (sbn.packageName != NotificationReplyDecider.MESSAGES_PACKAGE) return
    try {
      handle(sbn)
    } catch (e: PendingIntent.CanceledException) {
      Log.w(TAG, "Reply action no longer valid", e)
    } catch (e: RuntimeException) {
      Log.w(TAG, "Could not handle Messages notification", e)
    }
  }

  private fun handle(sbn: StatusBarNotification) {
    val notification = sbn.notification
    val incoming = readLastMessage(notification) ?: return
    val replyAction = findReplyAction(notification)
    val candidate =
      NotificationMessage(
        packageName = sbn.packageName,
        sender = incoming.sender,
        text = incoming.text,
        fromSelf = incoming.fromSelf,
        isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
        hasReplyAction = replyAction != null,
        isKnownSms = false,
      )
    // Pré-filtre bon marché avant la requête dans la boîte SMS.
    if (!NotificationReplyDecider.shouldReply(candidate)) return

    if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
      Log.w(TAG, "READ_SMS not granted: cannot tell SMS from RCS, no reply")
      return
    }
    val isKnownSms = NotificationReplyDecider.matchesRecentSms(incoming.text, recentInboxBodies())
    if (!NotificationReplyDecider.shouldReply(candidate.copy(isKnownSms = isKnownSms))) {
      Log.i(TAG, "Notification is an SMS already handled by the SMS receiver")
      return
    }

    val key = "${sbn.key}|${incoming.timestamp ?: sbn.postTime}|${ReplyRules.normalize(incoming.text)}"
    if (!SharedPrefsSeenMessages.get(this).tryMark(key)) return

    val action = replyAction ?: return
    val kind = SharedPrefsTestSession.get(this).nextReply()
    send(action, kind.text)
    val sender = incoming.sender.orEmpty()
    SharedPrefsReplyLog(this).add(ReplyEntry(sender, System.currentTimeMillis(), ReplyChannel.MESSAGES, kind))
    Log.i(TAG, "Messages reply '${kind.text}' sent to $sender")
  }

  private data class IncomingMessage(val sender: String?, val text: String, val fromSelf: Boolean, val timestamp: Long?)

  private fun readLastMessage(notification: Notification): IncomingMessage? {
    val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
    if (style != null) {
      val message = style.messages.lastOrNull() ?: return null
      val text = message.text?.toString() ?: return null
      val person = message.person
      val user = style.user
      val fromSelf =
        person == null ||
          (user.key != null && person.key == user.key) ||
          (person.key == null && user.key == null && person.name?.toString() == user.name?.toString())
      val sender = person?.name?.toString() ?: style.conversationTitle?.toString()
      return IncomingMessage(sender, text, fromSelf, message.timestamp)
    }
    val extras = notification.extras
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return null
    val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    return IncomingMessage(sender, text, fromSelf = false, timestamp = null)
  }

  private fun findReplyAction(notification: Notification): NotificationCompat.Action? {
    val actions =
      (0 until NotificationCompat.getActionCount(notification))
        .mapNotNull { NotificationCompat.getAction(notification, it) }
        .filter { !it.remoteInputs.isNullOrEmpty() && it.actionIntent != null }
    return actions.firstOrNull { it.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_REPLY }
      ?: actions.firstOrNull()
  }

  private fun send(action: NotificationCompat.Action, reply: String) {
    val inputs: Array<RemoteInput> = action.remoteInputs ?: return
    val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, reply) } }
    val fillIn = Intent()
    RemoteInput.addResultsToIntent(inputs, fillIn, results)
    action.actionIntent!!.send(this, 0, fillIn)
  }

  private fun recentInboxBodies(): List<String> {
    val since = System.currentTimeMillis() - NotificationReplyDecider.SMS_MATCH_WINDOW_MS
    return contentResolver
      .query(
        Telephony.Sms.Inbox.CONTENT_URI,
        arrayOf(Telephony.Sms.Inbox.BODY),
        "${Telephony.Sms.Inbox.DATE} > ?",
        arrayOf(since.toString()),
        null,
      )
      ?.use { cursor -> buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) } }
      .orEmpty()
  }

  private companion object {
    const val TAG = "SmsAutoReply"
  }
}
