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

/** Raison pour laquelle une notification ne reçoit pas de réponse (affichée dans les logs). */
enum class Rejection(val label: String) {
  OTHER_APP("autre application"),
  GROUP_SUMMARY("résumé de groupe"),
  FROM_SELF("message envoyé par moi"),
  NO_REPLY_ACTION("pas d'action Répondre"),
  SENDER("expéditeur non répondable"),
  TEXT("pas de « test » / « ouvrir » ou c'est notre propre réponse"),
}

object NotificationReplyDecider {
  const val MESSAGES_PACKAGE = "com.google.android.apps.messaging"

  /**
   * `null` pour un message d'un tiers, contenant « test », auquel on peut répondre ; sinon la raison du rejet.
   * Le tri SMS / RCS et les reposts sont traités ensuite par [RcsReplyGate].
   */
  fun rejection(message: NotificationMessage): Rejection? =
    when {
      message.packageName != MESSAGES_PACKAGE -> Rejection.OTHER_APP
      message.isGroupSummary -> Rejection.GROUP_SUMMARY
      message.fromSelf -> Rejection.FROM_SELF
      !message.hasReplyAction -> Rejection.NO_REPLY_ACTION
      !ReplyRules.isReplyableNotificationSender(message.sender) -> Rejection.SENDER
      !ReplyRules.shouldReply(message.text) -> Rejection.TEXT
      else -> null
    }

  fun shouldReply(message: NotificationMessage): Boolean = rejection(message) == null
}
