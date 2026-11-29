package com.example.businessos.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF6B1A27),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEFE3D0),
    onPrimaryContainer = Color(0xFF2B1A14),
    secondary = Color(0xFFB4642A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE3D0),
    onSecondaryContainer = Color(0xFF2B1A14),
    background = Color(0xFFF4ECDF),
    onBackground = Color(0xFF2B1A14),
    surface = Color(0xFFFBF6EE),
    onSurface = Color(0xFF2B1A14),
    surfaceVariant = Color(0xFFEFE3D0),
    onSurfaceVariant = Color(0xFF6B5444),
    outline = Color(0xFFE3D5BF)
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberAccent,
    onPrimary = TextOnAccent,
    primaryContainer = Color(0xFF352720),
    onPrimaryContainer = AmberAccentLight,
    secondary = TealAccent,
    onSecondary = TextOnAccent,
    secondaryContainer = Color(0xFF352720),
    onSecondaryContainer = TealAccentLight,
    background = Color(0xFF1C1310),
    onBackground = Color(0xFFF6EDE0),
    surface = Color(0xFF281C17),
    onSurface = Color(0xFFF6EDE0),
    surfaceVariant = Color(0xFF352720),
    onSurfaceVariant = Color(0xFFCDBBA8),
    outline = Color(0xFF352720)
)

@Composable
fun BusinessOSTheme(
    content: @Composable () -> Unit
) {
    val isDark = ThemeManager.isDarkMode.value
    val colorScheme = (if (isDark) DarkColorScheme else LightColorScheme)
        .copy(primary = AmberAccent, onPrimary = TextOnAccent)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = BurgundyDark.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
