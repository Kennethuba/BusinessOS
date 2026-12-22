package com.example.businessos.util

import java.util.Calendar

/** Start and end of the named report periods (week starts on Monday). */
object Periods {
    fun start(period: String, now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (period) {
            "today" -> {}
            "yesterday" -> c.add(Calendar.DAY_OF_YEAR, -1)
            "week" -> {
                val back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
                c.add(Calendar.DAY_OF_YEAR, -back)
            }
            "month" -> c.set(Calendar.DAY_OF_MONTH, 1)
            "year" -> c.set(Calendar.DAY_OF_YEAR, 1)
            else -> return 0L
        }
        return c.timeInMillis
    }

    fun end(period: String, now: Long = System.currentTimeMillis()): Long =
        if (period == "yesterday") start("today", now) else Long.MAX_VALUE
}
