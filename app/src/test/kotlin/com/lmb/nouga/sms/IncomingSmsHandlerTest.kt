package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingSmsHandlerTest {
  @Test
  fun singleMatchingSms_repliesToSender() =
    assertEquals(listOf("0612345678"), IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "test"))))

  @Test
  fun multipartMessage_repliesOnce() =
    assertEquals(
      listOf("0612345678"),
      IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st ici"))),
    )

  @Test
  fun nonMatchingSms_noReply() =
    assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "salut"))))

  @Test
  fun alphanumericSender_noReply() =
    assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(listOf(SmsPart("ORANGE", "test"))))

  @Test fun emptyParts_noReply() = assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(emptyList()))

  /** Tout SMS déclencheur est mémorisé, même d'un expéditeur sans réponse, pour que sa notification soit ignorée. */
  @Test
  fun triggerBodies_includeUnreplyableSenders() =
    assertEquals(
      listOf("test", "un long test"),
      IncomingSmsHandler.triggerBodies(
        listOf(SmsPart("ORANGE", "test"), SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st"), SmsPart("0699999999", "salut"))
      ),
    )
}
