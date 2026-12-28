package com.lmb.nouga.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    assertTrue(gate.shouldSend("k1", "test"))
  }

  @Test
  fun smsNotification_doesNotSend() {
    claims = SmsClaims.add(claims, "test", now)
    assertFalse(gate.shouldSend("k1", "test"))
  }

  /** Finding 1 : la notification d'un SMS reposée après la fenêtre ne doit jamais déclencher de réponse. */
  @Test
  fun smsNotificationRepost_afterWindow_neverSends() {
    claims = SmsClaims.add(claims, "test", now)
    assertFalse(gate.shouldSend("k1", "test"))
    now = 90_000
    assertFalse(gate.shouldSend("k1", "test"))
  }

  @Test
  fun rcsRepost_sendsOnce() {
    assertTrue(gate.shouldSend("k1", "test"))
    now = 5_000
    assertFalse(gate.shouldSend("k1", "test"))
  }
}
