package com.example.businessos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.ui.pos.PickField
import com.example.businessos.ui.theme.TextSecondary

/** A big tappable tile. The chosen one is filled; the rest are plain. */
@Composable
fun Tile(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val readable = if (scheme.primary.luminance() > 0.5f) Color(0xFF1B1410) else Color.White
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) scheme.primary else scheme.surface,
            contentColor = if (selected) readable else scheme.onSurface
        )
    ) {
        Text(text, maxLines = 3, fontSize = 14.sp, textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * Choose one thing. A few choices show as tiles in a grid (never a sideways scroll);
 * many choices become a dropdown.
 */
@Composable
fun Choice(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    tilesUpTo: Int = 4
) {
    if (options.size > tilesUpTo) {
        PickField(label, options, selected, onSelect, modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) Text(label, color = TextSecondary, fontSize = 13.sp)
        options.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (key, text) -> Tile(text, key == selected, Modifier.weight(1f)) { onSelect(key) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}


/** A grid that always shows whole columns for this screen: two on a small phone, more on a bigger phone or tablet. */
@androidx.compose.runtime.Composable
fun fitCells(minCell: androidx.compose.ui.unit.Dp = 150.dp): androidx.compose.foundation.lazy.grid.GridCells {
    val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return androidx.compose.foundation.lazy.grid.GridCells.Fixed((w / minCell).toInt().coerceAtLeast(2))
}
