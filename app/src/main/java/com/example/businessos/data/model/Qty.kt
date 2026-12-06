package com.example.businessos.data.model

import java.util.Locale

/**
 * Quantities are stored as Long "milli-units": 1000 = 1 whole unit, 2500 = 2.5 (e.g. sq ft, kg, metres).
 * This keeps stock exact (no floating point) while allowing fractions.
 */
object Qty {
    const val ONE: Long = 1000L

    fun fromWhole(n: Int): Long = n * ONE

    /** Parses user input such as "2.5", "3", "0,75". Returns null when invalid or negative. Up to 3 decimals. */
    fun parse(text: String): Long? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty() || t == ".") return null
        if (!Regex("^\\d*\\.?\\d*$").matches(t)) return null
        if (t.substringBefore('.').length > 9) return null
        return try {
            java.math.BigDecimal(t).multiply(java.math.BigDecimal(ONE))
                .setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        } catch (e: Exception) { null }
    }

    /** "2.5", "3", "0.75" — trailing zeros removed. */
    fun format(milli: Long): String {
        val neg = milli < 0
        val a = Math.abs(milli)
        val whole = a / ONE
        val frac = (a % ONE).toInt()
        val sign = if (neg) "-" else ""
        if (frac == 0) return "$sign$whole"
        val f = String.format(Locale.US, "%03d", frac).trimEnd('0')
        return "$sign$whole.$f"
    }
}

/** One size when creating an item: its label, starting stock (milli-units) and optional own price. */
data class SizeSpec(val label: String, val qty: Long, val priceCents: Long? = null)

/** Price per unit x quantity in milli-units, rounded to the nearest cent. */
fun Money.timesQty(milli: Long): Money {
    val p = cents * milli
    return Money(if (p >= 0) (p + 500) / 1000 else -((-p + 500) / 1000))
}
