package com.lmb.nouga.data

import com.lmb.nouga.sms.ReplyKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyLogTest {
  @Test
  fun encodeDecode_roundTrip() {
    val entries =
      listOf(
        ReplyEntry("0612345678", 1000L, ReplyChannel.SMS, ReplyKind.FIRST),
        ReplyEntry("Marie|Pro", 2000L, ReplyChannel.MESSAGES, ReplyKind.BUSY),
      )
    assertEquals(entries, ReplyLogCodec.decode(ReplyLogCodec.encode(entries)))
  }

  @Test
  fun decode_nullOrGarbage_isEmpty() {
    assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode(null))
    assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode("abc"))
  }

  @Test
  fun prepend_newestFirst() =
    assertEquals(
      "B",
      ReplyLogCodec.prepend(
          listOf(ReplyEntry("A", 1, ReplyChannel.SMS, ReplyKind.FIRST)),
          ReplyEntry("B", 2, ReplyChannel.SMS, ReplyKind.BUSY),
        )
        .first()
        .sender,
    )

  @Test
  fun prepend_capsAt20() =
    assertEquals(
      20,
      ReplyLogCodec.prepend(
          List(20) { ReplyEntry("$it", it.toLong(), ReplyChannel.SMS, ReplyKind.FIRST) },
          ReplyEntry("x", 99, ReplyChannel.SMS, ReplyKind.FIRST),
        )
        .size,
    )
}
