package com.lmb.nouga.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenSessionTest {
  @Test fun noOpening_isOpen() = assertEquals(ReplyKind.OPEN to 5L, OpenSession.next(null, 5))

  @Test fun secondWithinWindow_isBusy() = assertEquals(ReplyKind.OPEN_BUSY to 0L, OpenSession.next(0, 3_000))

  @Test fun justBeforeEnd_isBusy() = assertEquals(ReplyKind.OPEN_BUSY, OpenSession.next(0, 24_999).first)

  @Test fun atEnd_isOpenAgain() = assertEquals(ReplyKind.OPEN to 25_000L, OpenSession.next(0, 25_000))
}
