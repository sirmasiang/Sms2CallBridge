package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRulesTest {
  @Test fun ouvrir_isOpen() = assertEquals(Command.OPEN, ReplyRules.command("Ouvrir"))

  @Test fun ouvirTypo_isOpen() = assertEquals(Command.OPEN, ReplyRules.command("ouvir stp"))

  @Test fun spacedOuvrir_isOpen() = assertEquals(Command.OPEN, ReplyRules.command("OUV RIR"))

  @Test fun ouvrirAndTest_isOpenOnly() = assertEquals(Command.OPEN, ReplyRules.command("test ouvrir"))

  @Test fun test_isTest() = assertEquals(Command.TEST, ReplyRules.command("un test"))

  @Test fun other_isNull() = assertNull(ReplyRules.command("bonjour"))

  @Test
  fun ownReplies_areIgnored() {
    assertNull(ReplyRules.command(ReplyRules.OPEN_REPLY))
    assertNull(ReplyRules.command(ReplyRules.OPEN_BUSY_REPLY))
    assertNull(ReplyRules.command(ReplyRules.FIRST_REPLY))
    assertNull(ReplyRules.command(ReplyRules.BUSY_REPLY))
  }

  @Test fun shouldReply_includesOuvrir() = assertTrue(ReplyRules.shouldReply("ouvrir"))

  @Test
  fun openReplyTexts() {
    assertEquals(
      "Ouverture du portail en cours. Si rien ne se passe, veillez ré-essayer dans 30 secondes.",
      ReplyKind.OPEN.text,
    )
    assertEquals("portail deja en cours d'ouverture", ReplyKind.OPEN_BUSY.text)
  }
}
