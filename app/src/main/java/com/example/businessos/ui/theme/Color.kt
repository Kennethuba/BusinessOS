package com.example.businessos.ui.theme

import androidx.compose.ui.graphics.Color

// Adaptive theme backgrounds (Default: Crisp White)
val DarkBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF1C1310) else Color(0xFFE9DCC6)

val DarkSurface: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF281C17) else Color(0xFFFBF6EE)

val DarkSurfaceElevated: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF352720) else Color(0xFFEFE3D0)

val DarkBorder: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF4A382E) else Color(0xFFE3D5BF)

// Crisp high-contrast typography
val TextPrimary: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFFF6EDE0) else Color(0xFF2B1A14)

val TextSecondary: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFFCDBBA8) else Color(0xFF6B5444)

val TextMuted: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFFA38F7C) else Color(0xFF8A7563)

val TextOnAccent: Color = Color.White

// Structured cards & tags (No glowing neon gradients)
val CardBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF281C17) else Color(0xFFFBF6EE)

val CardBorder: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF4A382E) else Color(0xFFE3D5BF)

val TagBackground: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF352720) else Color(0xFFEFE3D0)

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
val Burgundy = Color(0xFF6B1A27)
val BurgundyDark = Color(0xFF4F111B)
val Brass = Color(0xFFC49A45)
val TanBanner: Color
    get() = if (ThemeManager.isDarkMode.value) Color(0xFF4A3626) else Color(0xFFE8D3AE)
val LeatherBrown = Color(0xFF5A3A28)
val LeatherOrange = Color(0xFFB4642A)
val CreamText = Color(0xFFF6EDE0)
