package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationReplyDeciderTest {
  private val ok =
    NotificationMessage(
      packageName = NotificationReplyDecider.MESSAGES_PACKAGE,
      sender = "Marie",
      text = "test",
      fromSelf = false,
      isGroupSummary = false,
      hasReplyAction = true,
    )

  @Test fun matchingMessage_replies() = assertTrue(NotificationReplyDecider.shouldReply(ok))

  @Test fun ouvrirMessage_replies() = assertTrue(NotificationReplyDecider.shouldReply(ok.copy(text = "ouvrir")))

  @Test
  fun ownOpenReply_noReply() =
    assertEquals(Rejection.TEXT, NotificationReplyDecider.rejection(ok.copy(text = ReplyRules.OPEN_BUSY_REPLY)))

  @Test fun otherApp_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(packageName = "com.whatsapp")))

  @Test fun fromSelf_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(fromSelf = true)))

  @Test fun ownReplyText_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(text = "test en cours")))

  @Test fun groupSummary_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(isGroupSummary = true)))

  @Test fun noReplyAction_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(hasReplyAction = false)))

  @Test fun shortCodeSender_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(sender = "36173")))

  // Raisons de rejet, affichées dans les logs.

  @Test fun rejection_none() = assertNull(NotificationReplyDecider.rejection(ok))

  @Test
  fun rejection_otherApp() =
    assertEquals(Rejection.OTHER_APP, NotificationReplyDecider.rejection(ok.copy(packageName = "com.whatsapp")))

  @Test
  fun rejection_groupSummary() =
    assertEquals(Rejection.GROUP_SUMMARY, NotificationReplyDecider.rejection(ok.copy(isGroupSummary = true)))

  @Test fun rejection_fromSelf() = assertEquals(Rejection.FROM_SELF, NotificationReplyDecider.rejection(ok.copy(fromSelf = true)))

  @Test
  fun rejection_noReplyAction() =
    assertEquals(Rejection.NO_REPLY_ACTION, NotificationReplyDecider.rejection(ok.copy(hasReplyAction = false)))

  @Test
  fun rejection_sender() = assertEquals(Rejection.SENDER, NotificationReplyDecider.rejection(ok.copy(sender = "36173")))

  @Test fun rejection_noKeyword() = assertEquals(Rejection.TEXT, NotificationReplyDecider.rejection(ok.copy(text = "bonjour")))

  @Test
  fun rejection_ownReply() = assertEquals(Rejection.TEXT, NotificationReplyDecider.rejection(ok.copy(text = "test bien recu")))
}
