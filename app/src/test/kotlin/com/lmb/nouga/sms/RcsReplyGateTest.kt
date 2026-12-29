package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class RcsReplyGateTest {
  /** Mémoires en RAM branchées sur la vraie logique pure. */
  private var seen = emptyMap<String, Long>()
  private var claims = emptyList<SmsClaims.Claim>()
  private var now = 0L

  private val gate =
    RcsReplyGate(
      markSeen = { key -> SeenMessages.tryMark(seen, key, now).let { (isNew, s) -> seen = s; isNew } },
      consumeSmsClaim = { text -> SmsClaims.consume(claims, text, now).let { (hit, c) -> claims = c; hit } },
    )

  @Test
  fun rcsMessage_sends() {
    assertEquals(GateOutcome.SEND, gate.decide("k1", "test"))
  }

  @Test
  fun smsNotification_isKnownSms() {
    claims = SmsClaims.add(claims, "test", now)
    assertEquals(GateOutcome.KNOWN_SMS, gate.decide("k1", "test"))
  }

  /** La notification d'un SMS reposée après la fenêtre ne doit jamais déclencher de réponse. */
  @Test
  fun smsNotificationRepost_afterWindow_neverSends() {
    claims = SmsClaims.add(claims, "test", now)
    assertEquals(GateOutcome.KNOWN_SMS, gate.decide("k1", "test"))
    now = 90_000
    assertEquals(GateOutcome.ALREADY_SEEN, gate.decide("k1", "test"))
  }

  @Test
  fun rcsRepost_sendsOnce() {
    assertEquals(GateOutcome.SEND, gate.decide("k1", "test"))
    now = 5_000
    assertEquals(GateOutcome.ALREADY_SEEN, gate.decide("k1", "test"))
  }
}
