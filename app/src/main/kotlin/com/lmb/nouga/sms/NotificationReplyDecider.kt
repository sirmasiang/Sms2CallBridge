package com.lmb.nouga.sms

/** Ce qu'on retient d'une notification de messagerie pour décider d'y répondre. */
data class NotificationMessage(
  val packageName: String,
  val sender: String?,
  val text: String,
  val fromSelf: Boolean,
  val isGroupSummary: Boolean,
  val hasReplyAction: Boolean,
  val isKnownSms: Boolean,
)

object NotificationReplyDecider {
  const val MESSAGES_PACKAGE = "com.google.android.apps.messaging"
  const val SMS_MATCH_WINDOW_MS = 60_000L

  /** Vrai seulement pour un message RCS d'un tiers, contenant « test », auquel on peut répondre. */
  fun shouldReply(message: NotificationMessage): Boolean =
    message.packageName == MESSAGES_PACKAGE &&
      !message.isGroupSummary &&
      !message.fromSelf &&
      !message.isKnownSms &&
      message.hasReplyAction &&
      ReplyRules.isReplyableNotificationSender(message.sender) &&
      ReplyRules.shouldReply(message.text)

  /** Vrai si un SMS récent de la boîte de réception a le même texte (donc déjà traité par le receiver SMS). */
  fun matchesRecentSms(text: String, inboxBodies: List<String>): Boolean {
    val normalized = ReplyRules.normalize(text)
    return inboxBodies.any { ReplyRules.normalize(it) == normalized }
  }
}
