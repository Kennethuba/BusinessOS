package com.example.businessos.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.businessos.ui.theme.ThemeManager

/*
 * Depth for the whole app. Cards and buttons rise off the page with a soft, warm shadow, a light edge on
 * their top-left and a darker edge on their bottom-right, like a thick piece of leather. Buttons also get a
 * gloss and press down when tapped. Nothing here changes size or position, so layouts stay as they were.
 */

private val WarmShadow = Color(0xFF3B1F12)

/** Lifts a surface off the page with a shadow; when [pressed] it sinks and shrinks a little. */
fun Modifier.raised(shape: Shape, level: Dp = 6.dp, pressed: Boolean = false): Modifier = composed {
    val lift by animateDpAsState(if (pressed) level / 3 else level, label = "lift")
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, label = "press")
    val tint = if (ThemeManager.isDarkMode.value) Color.Black else WarmShadow
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .shadow(lift, shape, clip = false, ambientColor = tint.copy(alpha = 0.55f), spotColor = tint.copy(alpha = 0.90f))
}

/** Light on the top-left edge, shade on the bottom-right edge. */
@Composable
fun bevelBorder(): BorderStroke {
    val dark = ThemeManager.isDarkMode.value
    return BorderStroke(
        1.dp,
        Brush.linearGradient(
            if (dark) listOf(Color.White.copy(alpha = 0.20f), Color.Black.copy(alpha = 0.40f))
            else listOf(Color.White.copy(alpha = 0.95f), Color(0xFFCDB894).copy(alpha = 0.85f))
        )
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = ThemeManager.isDarkMode.value
    val sheen = Brush.verticalGradient(
        colorStops = arrayOf(0f to Color.White.copy(alpha = if (dark) 0.07f else 0.30f), 0.45f to Color.Transparent)
    )
    androidx.compose.material3.Card(
        modifier = modifier
            .raised(shape, 11.dp)
            .clip(shape)
            .drawWithContent { drawContent(); drawRect(sheen) },
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border ?: bevelBorder(),
        content = content
    )
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(
        contentColor = if (MaterialTheme.colorScheme.primary.luminance() > 0.5f) Color(0xFF1B1410) else Color.White
    ),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val gloss = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent, Color.Black.copy(alpha = 0.16f)))
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier
            .raised(shape, if (enabled) 9.dp else 0.dp, pressed)
            .clip(shape)
            .then(if (enabled) Modifier.drawWithContent { drawContent(); drawRect(gloss) } else Modifier),
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        contentPadding = contentPadding,
        interactionSource = source,
        content = content
    )
}
