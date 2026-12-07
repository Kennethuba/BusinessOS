package com.example.businessos.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AssistantToolsTest {
    private fun at(y: Int, m: Int, d: Int, h: Int) = Calendar.getInstance().apply {
        clear(); set(y, m, d, h, 30)
    }.timeInMillis

    @Test
    fun periodsStartAtTheRightMoment() {
        val now = at(2026, Calendar.DECEMBER, 9, 15) // a Wednesday
        val today = AssistantTools.periodStart("today", now)
        assertEquals(at(2026, Calendar.DECEMBER, 9, 0) - 30 * 60_000, today)
        assertEquals(today - 86_400_000L, AssistantTools.periodStart("yesterday", now))
        val monday = Calendar.getInstance().apply { timeInMillis = AssistantTools.periodStart("week", now) }
        assertEquals(Calendar.MONDAY, monday.get(Calendar.DAY_OF_WEEK))
        val month = Calendar.getInstance().apply { timeInMillis = AssistantTools.periodStart("month", now) }
        assertEquals(1, month.get(Calendar.DAY_OF_MONTH))
        assertEquals(0L, AssistantTools.periodStart("all", now))
        assertTrue(AssistantTools.periodEnd("yesterday", now) == today)
    }
}
