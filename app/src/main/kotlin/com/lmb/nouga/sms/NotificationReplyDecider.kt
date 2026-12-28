package com.lmb.nouga.sms

/** Ce qu'on retient d'une notification de messagerie pour décider d'y répondre. */
data class NotificationMessage(
  val packageName: String,
  val sender: String?,
  val text: String,
  val fromSelf: Boolean,
  val isGroupSummary: Boolean,
  val hasReplyAction: Boolean,
)

object NotificationReplyDecider {
  const val MESSAGES_PACKAGE = "com.google.android.apps.messaging"

  /**
   * Vrai pour un message d'un tiers, contenant « test », auquel on peut répondre. Le tri SMS / RCS et les
   * reposts sont traités ensuite par [RcsReplyGate].
   */
  fun shouldReply(message: NotificationMessage): Boolean =
    message.packageName == MESSAGES_PACKAGE &&
      !message.isGroupSummary &&
      !message.fromSelf &&
      message.hasReplyAction &&
      ReplyRules.isReplyableNotificationSender(message.sender) &&
      ReplyRules.shouldReply(message.text)
}
