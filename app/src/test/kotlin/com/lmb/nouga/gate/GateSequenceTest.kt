package com.lmb.nouga.gate

import com.lmb.nouga.sms.OpenSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GateSequenceTest {
  /** Centre de la carte « Portail rue St Exupery » de My Intratone (relevé le 29/12 : y 586–716). */
  @Test
  fun tapsGateCard() {
    assertEquals("com.cogelec.notificationpush", GateSequence.INTRATONE_PACKAGE)
    assertEquals(350f, GateSequence.TAP_X)
    assertEquals(650f, GateSequence.TAP_Y)
    assertEquals(100L, GateSequence.TAP_DURATION_MS)
  }

  @Test
  fun requestedDelays() {
    assertEquals(10_000L, GateSequence.TAP_DELAY_MS)
    assertEquals(10_000L, GateSequence.HOME_DELAY_MS)
  }

  /** Un « ouvrir » reçu pendant la séquence doit toujours recevoir « portail deja en cours d'ouverture ». */
  @Test
  fun openWindow_coversWholeSequence() =
    assertTrue(OpenSession.DURATION_MS >= GateSequence.TOTAL_MS)

  @Test
  fun wakeLock_coversWholeSequence() = assertTrue(GateSequence.WAKE_LOCK_MS >= GateSequence.TOTAL_MS)
}
