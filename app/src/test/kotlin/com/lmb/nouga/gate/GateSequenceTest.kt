package com.lmb.nouga.gate

import com.lmb.nouga.sms.OpenSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GateSequenceTest {
  /** Carte « Portail rue St Exupery » : x fixe ; y trouvé sur capture, sinon position au lancement normal (450–580). */
  @Test
  fun tapsGateCard() {
    assertEquals("com.cogelec.notificationpush", GateSequence.INTRATONE_PACKAGE)
    assertEquals(350f, GateSequence.TAP_X)
    assertEquals(515f, GateSequence.FALLBACK_TAP_Y)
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
