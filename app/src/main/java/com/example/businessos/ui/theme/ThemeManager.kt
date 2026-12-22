package com.example.businessos.ui.theme

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/** Accent colours the owner can pick, for example to match their logo. White text reads clearly on every one. */
enum class AccentTheme(val label: String, val swLabel: String, val main: Color, val light: Color, val dark: Color) {
    BURGUNDY("Burgundy", "Zabibu", Color(0xFF6B1A27), Color(0xFFB4505C), Color(0xFF4F111B)),
    AMBER("Amber", "Chungwa", Color(0xFFB45309), Color(0xFFF59E0B), Color(0xFF92400E)),
    TEAL("Teal", "Kijani-bluu", Color(0xFF0F766E), Color(0xFF14B8A6), Color(0xFF115E59)),
    GREEN("Green", "Kijani", Color(0xFF15803D), Color(0xFF4ADE80), Color(0xFF166534)),
    PURPLE("Purple", "Zambarau", Color(0xFF6D28D9), Color(0xFFA78BFA), Color(0xFF5B21B6)),
    RED("Red", "Nyekundu", Color(0xFFB91C1C), Color(0xFFF87171), Color(0xFF991B1B)),
    ROSE("Rose", "Waridi", Color(0xFFBE185D), Color(0xFFF472B6), Color(0xFF9D174D))
}

object ThemeManager {
    val accent = mutableStateOf(AccentTheme.BURGUNDY)

    fun setAccent(context: Context, theme: AccentTheme) {
        accent.value = theme
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putString("accent_theme_v2", theme.name).apply()
    }

    /** 0 = follow the phone, 1 = always light, 2 = always dark. */
    val mode = mutableStateOf(0)
    val isDarkMode = mutableStateOf(false)

    private fun systemIsDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        mode.value = prefs.getInt("theme_mode", 0)
        isDarkMode.value = resolve(systemIsDark(context))
        accent.value = try { AccentTheme.valueOf(prefs.getString("accent_theme_v2", "BURGUNDY") ?: "BURGUNDY") } catch (e: Exception) { AccentTheme.BURGUNDY }
    }

    fun resolve(systemDark: Boolean): Boolean = when (mode.value) { 1 -> false; 2 -> true; else -> systemDark }

    fun setMode(context: Context, m: Int) {
        mode.value = m
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putInt("theme_mode", m).apply()
        isDarkMode.value = resolve(systemIsDark(context))
    }

    fun setDarkMode(context: Context, dark: Boolean) = setMode(context, if (dark) 2 else 1)

    fun toggleTheme(context: Context) {
        setDarkMode(context, !isDarkMode.value)
    }
}
