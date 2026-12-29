package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeenMessagesTest {
  @Test fun newKey_marked() = assertTrue(SeenMessages.tryMark(emptyMap(), "k1", 0).first)

  @Test
  fun sameKey_rejected() {
    val (_, seen) = SeenMessages.tryMark(emptyMap(), "k1", 0)
    assertFalse(SeenMessages.tryMark(seen, "k1", 5_000).first)
  }

  @Test
  fun oldKeys_purged() {
    val (_, seen) = SeenMessages.tryMark(mapOf("old" to 0L), "k1", 700_000)
    assertEquals(setOf("k1"), seen.keys)
  }

  @Test
  fun encodeDecode_roundTrip() {
    val seen = mapOf("a|b|c" to 5L, "k2" to 6L)
    assertEquals(seen, SeenMessages.decode(SeenMessages.encode(seen)))
  }
}
