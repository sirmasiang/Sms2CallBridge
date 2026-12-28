package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsClaimsTest {
  @Test
  fun recordedSms_isConsumedByMatchingNotification() {
    val claims = SmsClaims.add(emptyList(), "Ceci est un TEST", 1_000)
    assertTrue(SmsClaims.consume(claims, "ceci est un test", 3_000).first)
  }

  /** Finding 3 : un SMS « test » de A ne doit masquer qu'une seule notification, pas le RCS « test » de B. */
  @Test
  fun eachClaim_consumedOnlyOnce() {
    val claims = SmsClaims.add(emptyList(), "test", 1_000)
    val (firstMatched, remaining) = SmsClaims.consume(claims, "test", 3_000)
    assertTrue(firstMatched)
    assertFalse(SmsClaims.consume(remaining, "test", 20_000).first)
  }

  @Test
  fun twoSameTextSms_coverTwoNotifications() {
    val claims = SmsClaims.add(SmsClaims.add(emptyList(), "test", 1_000), "test", 2_000)
    val (_, remaining) = SmsClaims.consume(claims, "test", 3_000)
    assertTrue(SmsClaims.consume(remaining, "test", 4_000).first)
  }

  @Test
  fun expiredClaim_notMatched() {
    val claims = SmsClaims.add(emptyList(), "test", 0)
    assertFalse(SmsClaims.consume(claims, "test", 61_000).first)
  }

  @Test
  fun differentText_notMatched() {
    val claims = SmsClaims.add(emptyList(), "test", 0)
    assertFalse(SmsClaims.consume(claims, "test 2", 1_000).first)
  }

  @Test
  fun encodeDecode_roundTrip() {
    val claims = SmsClaims.add(SmsClaims.add(emptyList(), "a|b", 5), "test", 6)
    assertEquals(claims, SmsClaims.decode(SmsClaims.encode(claims)))
  }
}
