package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingSmsHandlerTest {
  private fun commands(vararg parts: SmsPart) = IncomingSmsHandler.commandsToReply(parts.toList())

  @Test
  fun singleMatchingSms_repliesToSender() =
    assertEquals(listOf(SmsCommand("0612345678", Command.TEST)), commands(SmsPart("0612345678", "test")))

  @Test
  fun ouvrirSms_isOpenCommand() =
    assertEquals(listOf(SmsCommand("0612345678", Command.OPEN)), commands(SmsPart("0612345678", "Ouvrir")))

  @Test
  fun multipartOuvrir_isOneOpen() =
    assertEquals(
      listOf(SmsCommand("0612345678", Command.OPEN)),
      commands(SmsPart("0612345678", "merci d'ouv"), SmsPart("0612345678", "rir")),
    )

  @Test
  fun multipartMessage_repliesOnce() =
    assertEquals(
      listOf(SmsCommand("0612345678", Command.TEST)),
      commands(SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st ici")),
    )

  @Test
  fun nonMatchingSms_noReply() = assertEquals(emptyList<SmsCommand>(), commands(SmsPart("0612345678", "salut")))

  @Test
  fun alphanumericSender_noReply() = assertEquals(emptyList<SmsCommand>(), commands(SmsPart("ORANGE", "ouvrir")))

  @Test fun emptyParts_noReply() = assertEquals(emptyList<SmsCommand>(), commands())

  /** Tout SMS déclencheur est mémorisé, même d'un expéditeur sans réponse, pour que sa notification soit ignorée. */
  @Test
  fun triggerBodies_includeUnreplyableSenders() =
    assertEquals(
      listOf("test", "un long test", "ouvrir"),
      IncomingSmsHandler.triggerBodies(
        listOf(
          SmsPart("ORANGE", "test"),
          SmsPart("0612345678", "un long te"),
          SmsPart("0612345678", "st"),
          SmsPart("0699999999", "salut"),
          SmsPart("0688888888", "ouvrir"),
        )
      ),
    )
}
