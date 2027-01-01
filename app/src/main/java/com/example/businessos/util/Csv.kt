package com.example.businessos.util

/** One line of a spreadsheet file. Text a spreadsheet would run as a formula is defused. */
fun csvLine(vararg cells: String): String = cells.joinToString(",") { raw ->
    val safe = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r" && raw.toDoubleOrNull() == null) "'$raw" else raw
    "\"" + safe.replace("\"", "\"\"") + "\""
}
