package com.lmb.nouga.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyRulesTest {
  @Test fun shouldReply_lowercase() = assertTrue(ReplyRules.shouldReply("ceci est un test"))

  @Test fun shouldReply_uppercase() = assertTrue(ReplyRules.shouldReply("TEST"))

  @Test fun shouldReply_spaced() = assertTrue(ReplyRules.shouldReply("Te st"))

  @Test fun shouldReply_noKeyword() = assertFalse(ReplyRules.shouldReply("bonjour"))

  @Test fun shouldReply_empty() = assertFalse(ReplyRules.shouldReply(""))

  @Test
  fun shouldReply_ownReplies() {
    assertFalse(ReplyRules.shouldReply("Test bien recu"))
    assertFalse(ReplyRules.shouldReply("test en cours"))
  }

  @Test fun sender_mobileNumber() = assertTrue(ReplyRules.isReplyableSender("+33612345678"))

  @Test fun sender_localNumber() = assertTrue(ReplyRules.isReplyableSender("0612345678"))

  @Test fun sender_alphanumeric() = assertFalse(ReplyRules.isReplyableSender("ORANGE"))

  @Test fun sender_shortCode() = assertFalse(ReplyRules.isReplyableSender("36173"))

  @Test fun sender_null() = assertFalse(ReplyRules.isReplyableSender(null))

  @Test fun notifSender_contactName() = assertTrue(ReplyRules.isReplyableNotificationSender("Marie"))

  @Test fun notifSender_number() = assertTrue(ReplyRules.isReplyableNotificationSender("+33 6 12 34 56 78"))

  @Test fun notifSender_shortCode() = assertFalse(ReplyRules.isReplyableNotificationSender("36173"))

  @Test fun notifSender_blank() = assertFalse(ReplyRules.isReplyableNotificationSender(" "))
}
