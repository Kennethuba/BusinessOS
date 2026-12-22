package com.example.businessos.ui.theme

import androidx.compose.ui.graphics.Color

// Adaptive theme backgrounds (Default: Crisp White)
val DarkBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF101515) else Color(0xFFF6F4F1)

val DarkSurface: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF172020) else Color(0xFFFBFAF8)

val DarkSurfaceElevated: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF212C2C) else Color(0xFFEDEBE7)

val DarkBorder: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF2E3B3B) else Color(0xFFDDD9D2)

// Crisp high-contrast typography
val TextPrimary: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFFEFF4F3) else Color(0xFF1A1F1F)

val TextSecondary: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFFC3CECD) else Color(0xFF545A5A)

val TextMuted: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF93A09F) else Color(0xFF777D7D)

val TextOnAccent: Color = Color.White

// Structured cards & tags (No glowing neon gradients)
val CardBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF172020) else Color(0xFFEFEDE9)

val CardBorder: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF2E3B3B) else Color(0xFFDDD9D2)

val TagBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF212C2C) else Color(0xFFEDEBE7)

// Professional Business Accents
// The accent follows the colour the owner picked in More > Colour (default amber).
val AmberAccent: Color get() = ThemeManager.accent.value.main
val AmberAccentLight: Color get() = ThemeManager.accent.value.light
val AmberAccentDark: Color get() = ThemeManager.accent.value.dark

val TealAccent = Color(0xFF0F766E)
val TealAccentLight = Color(0xFF14B8A6)

// Authoritative Accounting Status Colors
val StatusGreen = Color(0xFF15803D)
val StatusAmber = Color(0xFFD97706)
// Not blue: a warm neutral that reads on both the light and the dark theme.
val StatusBlue: Color get() = if (ThemeManager.isDarkMode.value) Color(0xFFCDBBA8) else Color(0xFF5A3A28)
val StatusPurple: Color get() = if (ThemeManager.isDarkMode.value) Color(0xFFB59A86) else Color(0xFF7A4A2E)
val StatusRed = Color(0xFFDC2626)

// Warm Craft palette (concept 2): burgundy, brass, tan leather
val Burgundy: Color get() = ThemeManager.accent.value.main
val BurgundyDark: Color get() = ThemeManager.accent.value.dark
val Brass = Color(0xFFD9A441)
val TanBanner: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF212C2C) else Color(0xFFE6E3DE)
val LeatherBrown: Color get() = ThemeManager.accent.value.dark
val LeatherOrange = Color(0xFFB4642A)
val CreamText = Color(0xFFF6EDE0)
