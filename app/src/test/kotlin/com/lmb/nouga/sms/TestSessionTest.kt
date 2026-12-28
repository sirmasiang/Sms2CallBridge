package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class TestSessionTest {
  @Test fun noSession_isFirst() = assertEquals(ReplyKind.FIRST to 1_000L, TestSession.next(null, 1_000))

  @Test fun secondWithinWindow_isBusy() = assertEquals(ReplyKind.BUSY to 1_000L, TestSession.next(1_000, 30_000))

  @Test fun justBeforeEnd_isBusy() = assertEquals(ReplyKind.BUSY, TestSession.next(0, 119_999).first)

  @Test fun atEnd_isFirstAgain() = assertEquals(ReplyKind.FIRST to 120_000L, TestSession.next(0, 120_000))

  @Test
  fun busyDoesNotExtendSession() {
    val (_, start) = TestSession.next(0, 100_000)
    assertEquals(ReplyKind.FIRST, TestSession.next(start, 125_000).first)
  }

  @Test
  fun replyTexts() {
    assertEquals("test bien recu", ReplyKind.FIRST.text)
    assertEquals("test en cours", ReplyKind.BUSY.text)
  }
}
