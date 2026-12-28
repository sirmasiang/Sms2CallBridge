package com.lmb.nouga.sms

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.SharedPrefsReplyLog

/**
 * Écoute les notifications de Google Messages pour capter les messages RCS (inaccessibles autrement)
 * et y répond via l'action « Répondre » de la notification. Les SMS sont laissés au [SmsAutoReplyReceiver] :
 * la décision est retardée de [DECISION_DELAY_MS] pour que le receiver ait le temps d'enregistrer le SMS.
 */
class MessagesNotificationListener : NotificationListenerService() {
  private lateinit var worker: HandlerThread
  private lateinit var handler: Handler

  override fun onCreate() {
    super.onCreate()
    worker = HandlerThread("rcs-auto-reply").apply { start() }
    handler = Handler(worker.looper)
  }

  override fun onDestroy() {
    worker.quitSafely()
    super.onDestroy()
  }

  override fun onNotificationPosted(sbn: StatusBarNotification) {
    if (sbn.packageName != NotificationReplyDecider.MESSAGES_PACKAGE) return
    try {
      val pending = prepare(sbn) ?: return
      handler.postDelayed({ decideAndReply(pending) }, DECISION_DELAY_MS)
    } catch (e: RuntimeException) {
      Log.w(TAG, "Could not read Messages notification", e)
    }
  }

  private class Pending(val key: String, val sender: String, val text: String, val action: NotificationCompat.Action)

  /** Lit la notification tout de suite (elle peut changer pendant le délai) et applique le filtre pur. */
  private fun prepare(sbn: StatusBarNotification): Pending? {
    val notification = sbn.notification
    val incoming = readLastMessage(notification) ?: return null
    val replyAction = findReplyAction(notification)
    val candidate =
      NotificationMessage(
        packageName = sbn.packageName,
        sender = incoming.sender,
        text = incoming.text,
        fromSelf = incoming.fromSelf,
        isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
        hasReplyAction = replyAction != null,
      )
    if (!NotificationReplyDecider.shouldReply(candidate) || replyAction == null) return null
    val key = "${sbn.key}|${incoming.timestamp ?: notification.`when`}|${ReplyRules.normalize(incoming.text)}"
    return Pending(key, incoming.sender.orEmpty(), incoming.text, replyAction)
  }

  private fun decideAndReply(pending: Pending) {
    try {
      val gate =
        RcsReplyGate(
          markSeen = { SharedPrefsSeenMessages.get(this).tryMark(it) },
          consumeSmsClaim = { SharedPrefsSmsClaims.get(this).consume(it) },
        )
      if (!gate.shouldSend(pending.key, pending.text)) {
        Log.i(TAG, "Notification already handled (SMS or repost)")
        return
      }
      val kind = SharedPrefsTestSession.get(this).nextReply()
      send(pending.action, kind.text)
      SharedPrefsReplyLog(this).add(ReplyEntry(pending.sender, System.currentTimeMillis(), ReplyChannel.MESSAGES, kind))
      Log.i(TAG, "Messages reply '${kind.text}' sent to ${pending.sender}")
    } catch (e: PendingIntent.CanceledException) {
      Log.w(TAG, "Reply action no longer valid", e)
    } catch (e: RuntimeException) {
      Log.w(TAG, "Could not reply to Messages notification", e)
    }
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

  private companion object {
    const val TAG = "SmsAutoReply"
    const val DECISION_DELAY_MS = 3_000L
  }
}
