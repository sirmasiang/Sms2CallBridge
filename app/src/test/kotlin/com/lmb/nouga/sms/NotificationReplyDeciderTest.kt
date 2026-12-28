package com.lmb.nouga.sms

import org.junit.Assert.assertFalse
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

  @Test fun otherApp_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(packageName = "com.whatsapp")))

  @Test fun fromSelf_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(fromSelf = true)))

  @Test fun ownReplyText_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(text = "test en cours")))

  @Test fun groupSummary_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(isGroupSummary = true)))

  @Test fun noReplyAction_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(hasReplyAction = false)))

  @Test fun shortCodeSender_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(sender = "36173")))
}
