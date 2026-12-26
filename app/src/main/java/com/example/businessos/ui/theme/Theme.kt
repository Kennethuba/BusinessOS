package com.example.businessos.ui.theme

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F6670),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDEBE7),
    onPrimaryContainer = Color(0xFF1A1F1F),
    secondary = Color(0xFFB4642A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDEBE7),
    onSecondaryContainer = Color(0xFF1A1F1F),
    background = Color(0xFFF6F4F1),
    onBackground = Color(0xFF1A1F1F),
    surface = Color(0xFFFBFAF8),
    onSurface = Color(0xFF1A1F1F),
    surfaceVariant = Color(0xFFEDEBE7),
    onSurfaceVariant = Color(0xFF545A5A),
    outline = Color(0xFFDDD9D2),
    outlineVariant = Color(0xFFDDD9D2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F1ED),
    surfaceContainer = Color(0xFFEFEDE9),
    surfaceContainerHigh = Color(0xFFEDEBE7),
    surfaceContainerHighest = Color(0xFFE6E3DE)
)

private val DarkColorScheme = darkColorScheme(
    primary = AmberAccent,
    onPrimary = TextOnAccent,
    primaryContainer = Color(0xFF212C2C),
    onPrimaryContainer = AmberAccentLight,
    secondary = TealAccent,
    onSecondary = TextOnAccent,
    secondaryContainer = Color(0xFF212C2C),
    onSecondaryContainer = TealAccentLight,
    background = Color(0xFF101515),
    onBackground = Color(0xFFEFF4F3),
    surface = Color(0xFF172020),
    onSurface = Color(0xFFEFF4F3),
    surfaceVariant = Color(0xFF212C2C),
    onSurfaceVariant = Color(0xFFC3CECD),
    outline = Color(0xFF5B6B6B),
    outlineVariant = Color(0xFF2E3B3B),
    surfaceContainerLowest = Color(0xFF0C1111),
    surfaceContainerLow = Color(0xFF141C1C),
    surfaceContainer = Color(0xFF172020),
    surfaceContainerHigh = Color(0xFF212C2C),
    surfaceContainerHighest = Color(0xFF2A3636)
)

@Composable
fun BusinessOSTheme(
    content: @Composable () -> Unit
) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    androidx.compose.runtime.LaunchedEffect(systemDark, ThemeManager.mode.value) {
        ThemeManager.isDarkMode.value = ThemeManager.resolve(systemDark)
    }
    val isDark = ThemeManager.resolve(systemDark)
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

    // Fit any phone: follow the phone's text size, but stop it at 130% so nothing breaks, and shrink a
    // little on very narrow screens. On a tablet the app stays a comfortable phone-width column.
    val density = LocalDensity.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    val narrow = if (widthDp < 340) 0.92f else 1f
    val fontScale = minOf(density.fontScale, 1.3f) * narrow

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            androidx.compose.material3.LocalContentColor provides TextPrimary
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().background(DarkBackground), contentAlignment = Alignment.TopCenter) {
                val column = if (maxWidth > 640.dp) 640.dp else maxWidth
                Box(Modifier.width(column).fillMaxHeight()) { content() }
            }
        }
    }
}
