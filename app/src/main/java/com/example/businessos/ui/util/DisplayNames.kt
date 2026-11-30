package com.example.businessos.ui.util

/**
 * Built-in account names are stored as "English (Kiswahili)". Show only the language the owner chose.
 * Names the owner typed (no brackets) are shown as they are.
 */
fun displayAccountName(raw: String): String {
    val m = Regex("^(.*?)\\s*\\((.*)\\)\\s*$").matchEntire(raw) ?: return raw
    return if (AppLanguageManager.isEnglish()) m.groupValues[1] else m.groupValues[2]
}

/** CURRENT_ASSET -> "Current asset". */
fun prettyEnum(name: String): String =
    name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
