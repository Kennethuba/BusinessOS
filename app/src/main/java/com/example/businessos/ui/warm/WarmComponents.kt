package com.example.businessos.ui.warm

import com.example.businessos.ui.util.AppLanguageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.businessos.ui.components.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.ui.theme.Brass
import com.example.businessos.ui.theme.Burgundy
import com.example.businessos.ui.theme.BurgundyDark
import com.example.businessos.ui.theme.CardBackground
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.CreamText
import com.example.businessos.ui.theme.DarkBorder
import com.example.businessos.ui.theme.StatusGreen
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary

/** Warm cream card with a soft border, used everywhere on the dashboards. */
@Composable
fun WarmCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) { content() }
}

/** Serif section title, e.g. "Work overview". */
@Composable
fun SerifTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = TextPrimary)
}

/** Round burgundy button with a white arrow, as on the business cards. */
@Composable
fun RoundArrow(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier.size(40.dp).clip(CircleShape).background(Burgundy), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Dark leather panel used where the mockup shows a photo. */
@Composable
fun LeatherPanel(modifier: Modifier = Modifier, dark: Boolean = true, content: @Composable () -> Unit = {}) {
    val colors = if (dark) listOf(Color(0xFF2F2723), Color(0xFF4A3B33), Color(0xFF2A2320))
    else listOf(Color(0xFF6B3F25), Color(0xFF9A5B30), Color(0xFF5B3320))
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Small line chart (sparkline) from a list of values. */
@Composable
fun Sparkline(values: List<Long>, color: Color = Burgundy, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val max = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
        val min = (values.minOrNull() ?: 0L).toFloat()
        val range = (max - min).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height - ((v - min) / range) * (size.height * 0.85f) - size.height * 0.075f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

/** Progress line with a glowing marker, like the stage strips in the mockup. */
@Composable
fun GlowProgress(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2
        drawLine(DarkBorderColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 4f, cap = StrokeCap.Round)
        val x = size.width * fraction.coerceIn(0f, 1f)
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Burgundy)), Offset(0f, y), Offset(x, y), strokeWidth = 5f, cap = StrokeCap.Round)
        drawCircle(Brass.copy(alpha = 0.35f), radius = 12f, center = Offset(x, y))
        drawCircle(Brass, radius = 6f, center = Offset(x, y))
    }
}

private val DarkBorderColor = Color(0xFFD9C8AE)

/** One number with a caption under it, separated by thin dividers. */
@Composable
fun StatRow(stats: List<Pair<String, String>>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        stats.forEachIndexed { i, (label, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TextPrimary, maxLines = 1)
                Text(label, fontSize = 13.sp, color = TextSecondary, maxLines = 1)
            }
            if (i < stats.lastIndex) Box(Modifier.width(1.dp).height(36.dp).background(CardBorder))
        }
    }
}

/** Trend text such as "+12% vs last month" in green or red. */
@Composable
fun TrendText(percent: Int?, goodWhenUp: Boolean = true) {
    if (percent == null) { Text("", fontSize = 12.sp); return }
    val up = percent >= 0
    val good = if (goodWhenUp) up else !up
    Text(
        (if (up) "+" else "") + "$percent% " + com.example.businessos.ui.util.AppLanguageManager.tr("vs last month", "dhidi ya mwezi uliopita"),
        fontSize = 12.sp, color = if (good) StatusGreen else StatusRed
    )
}

@Composable
fun Caption(text: String) { Text(text, fontSize = 13.sp, color = TextMuted) }

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))
