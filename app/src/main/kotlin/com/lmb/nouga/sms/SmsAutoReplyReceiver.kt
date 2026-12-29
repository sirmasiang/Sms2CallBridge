package com.lmb.nouga.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.SharedPrefsReplyLog
import com.lmb.nouga.data.SharedPrefsServiceSwitch

/** Reçoit chaque SMS (même appli fermée) et répond aux messages « test » et « ouvrir ». */
class SmsAutoReplyReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    if (!SharedPrefsServiceSwitch(context).isEnabled()) {
      Log.i(TAG, "SMS ignoré : service arrêté")
      return
    }
    val parts =
      Telephony.Sms.Intents.getMessagesFromIntent(intent)
        ?.filterNotNull()
        ?.map { SmsPart(it.originatingAddress, it.messageBody.orEmpty()) }
        .orEmpty()
    // Mémoriser chaque SMS déclencheur pour que l'écoute des notifications ne le prenne pas pour un RCS.
    val claims = SharedPrefsSmsClaims.get(context)
    IncomingSmsHandler.triggerBodies(parts).forEach { claims.add(it) }
    val commands = IncomingSmsHandler.commandsToReply(parts)
    if (commands.isEmpty()) return

    val smsManager = smsManagerFor(context, subscriptionId(intent))
    val log = SharedPrefsReplyLog(context)
    for ((address, command) in commands) {
      val kind = CommandProcessor.replyFor(context, command)
      try {
        smsManager.sendTextMessage(address, null, kind.text, null, null)
        log.add(ReplyEntry(address, System.currentTimeMillis(), ReplyChannel.SMS, kind))
        Log.i(TAG, "SMS reply '${kind.text}' sent to $address")
      } catch (e: SecurityException) {
        Log.w(TAG, "SEND_SMS not granted, no reply to $address", e)
      } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Invalid reply to $address", e)
      }
      CommandProcessor.afterReply(context, kind)
    }
  }

  private fun subscriptionId(intent: Intent): Int {
    val default = SubscriptionManager.getDefaultSmsSubscriptionId()
    return intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", default))
  }

  @Suppress("DEPRECATION")
  private fun smsManagerFor(context: Context, subId: Int): SmsManager {
    val valid = subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val base = context.getSystemService(SmsManager::class.java)
      if (valid) base.createForSubscriptionId(subId) else base
    } else {
      if (valid) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
    }
  }

  private companion object {
    const val TAG = "SmsAutoReply"
  }
}
