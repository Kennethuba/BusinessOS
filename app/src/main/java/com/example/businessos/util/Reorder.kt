package com.example.businessos.util

import com.example.businessos.data.model.Qty

object Reorder {
    /**
     * How much to order (milli-units, whole units) so stock lasts [coverDays], judging by [sold] over [overDays].
     * An item that has not sold but is at or below its warning level is topped up to twice that level.
     */
    fun suggest(stock: Long, low: Long, sold: Long, overDays: Long, coverDays: Int): Long {
        val need = if (sold > 0) (sold * coverDays + overDays.coerceAtLeast(1) - 1) / overDays.coerceAtLeast(1) - stock
        else if (stock <= low) low * 2 - stock else 0L
        return if (need <= 0) 0L else (need + Qty.ONE - 1) / Qty.ONE * Qty.ONE
    }
}
