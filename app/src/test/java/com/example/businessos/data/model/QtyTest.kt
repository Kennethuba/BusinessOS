package com.example.businessos.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QtyTest {
    @Test fun parsesDecimalsAndWholeNumbers() {
        assertEquals(2500L, Qty.parse("2.5"))
        assertEquals(750L, Qty.parse("0,75"))
        assertEquals(3000L, Qty.parse("3"))
        assertEquals(500L, Qty.parse(".5"))
    }
    @Test fun rejectsBadInput() {
        assertNull(Qty.parse(""))
        assertNull(Qty.parse("abc"))
        assertNull(Qty.parse("-1"))
        assertNull(Qty.parse("1.2.3"))
    }
    @Test fun formatsWithoutTrailingZeros() {
        assertEquals("2.5", Qty.format(2500))
        assertEquals("3", Qty.format(3000))
        assertEquals("0.075", Qty.format(75))
        assertEquals("-1.5", Qty.format(-1500))
    }
    @Test fun priceTimesQuantityRoundsToCent() {
        assertEquals(Money(2750), Money(1000).timesQty(2750))
        assertEquals(Money(333), Money(1000).timesQty(333))
    }
}
