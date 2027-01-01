package com.example.businessos.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ReorderTest {
    @Test
    fun ordersEnoughForTheDaysAsked() {
        // 70 sold in 14 days, 30 left, to last 30 days: 150 needed, order 120.
        assertEquals(120_000L, Reorder.suggest(30_000L, 5_000L, 70_000L, 14L, 30))
        assertEquals(0L, Reorder.suggest(500_000L, 5_000L, 70_000L, 14L, 30))
        // Nothing sold but below the warning level: top up to twice the level.
        assertEquals(5_000L, Reorder.suggest(1_000L, 3_000L, 0L, 14L, 30))
        assertEquals(0L, Reorder.suggest(10_000L, 3_000L, 0L, 14L, 30))
    }

    @Test
    fun spreadsheetTextCannotRunAsAFormula() {
        assertEquals("\"'=1+1\",\"-50.00\",\"say \"\"hi\"\"\"", csvLine("=1+1", "-50.00", "say \"hi\""))
    }
}
