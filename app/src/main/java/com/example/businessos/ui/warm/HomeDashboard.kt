package com.example.businessos.ui.warm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.ui.theme.AmberAccent
import com.example.businessos.ui.theme.CardBackground
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.StatusGreen
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextOnAccent
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

data class HomeTile(val label: String, val value: String, val note: String, val noteGood: Boolean?)
data class HomeAttention(val title: String, val detail: String, val icon: ImageVector, val tint: Color, val onClick: () -> Unit)
data class HomeQuick(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The landing page: greeting, one big action, today's numbers, what needs attention, quick links. */
@Composable
fun HomeDashboard(
    appName: String,
    companyName: String,
    greeting: String,
    userName: String,
    tagline: String,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    tiles: List<HomeTile>,
    period: String,
    onPeriod: (String) -> Unit,
    attention: List<HomeAttention>,
    quick: List<HomeQuick>,
    onMenu: () -> Unit,
    onViewAll: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(DarkBackground).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { onMenu() }, verticalAlignment = Alignment.CenterVertically) {
                Text(appName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AmberAccent, maxLines = 1)
                Icon(Icons.Default.ExpandMore, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(22.dp))
            }
            Text(companyName, fontSize = 14.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(26.dp).background(CardBorder))
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Default.Tune, contentDescription = tr("Menu", "Menyu"), tint = TextPrimary, modifier = Modifier.size(26.dp).clickable { onMenu() })
        }

        Spacer(Modifier.height(22.dp))
        Text(greeting + ",", fontSize = 30.sp, color = TextPrimary, lineHeight = 36.sp)
        Text(userName, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = AmberAccent, lineHeight = 38.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(tagline, fontSize = 15.sp, color = TextSecondary)

        if (primaryLabel != null) {
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(AmberAccent).clickable { onPrimary() },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("+", fontSize = 28.sp, color = TextOnAccent, fontWeight = FontWeight.Light)
                Spacer(Modifier.width(12.dp))
                Text(primaryLabel, fontSize = 19.sp, color = TextOnAccent, fontWeight = FontWeight.SemiBold)
            }
        }

        if (tiles.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            com.example.businessos.ui.pos.PickField(
                label = tr("Period", "Kipindi"),
                options = listOf(
                    "today" to tr("Today", "Leo"), "yesterday" to tr("Yesterday", "Jana"), "week" to tr("This week", "Wiki hii"),
                    "month" to tr("This month", "Mwezi huu"), "year" to tr("This year", "Mwaka huu"), "all" to tr("All time", "Muda wote")
                ),
                selected = period, onSelect = onPeriod
            )
            Spacer(Modifier.height(10.dp))
            // Three across on a normal phone, two across on a very small one, so nothing is squeezed.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val perRow = if (maxWidth >= 340.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tiles.chunked(perRow).forEach { rowTiles ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowTiles.forEach { t -> Tile(t, Modifier.weight(1f)) }
                            repeat(perRow - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Needs attention", "Inahitaji umakini"), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, modifier = Modifier.weight(1f))
            Text(tr("View all", "Ona zote"), fontSize = 15.sp, color = AmberAccent, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { onViewAll() }.padding(4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBackground)) {
            if (attention.isEmpty()) {
                Text(tr("All caught up. Nothing needs you right now.", "Hakuna kinachosubiri kwa sasa."), color = TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(16.dp))
            }
            attention.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(color = CardBorder)
                RowItem(a.title, a.detail, a.icon, a.tint, a.onClick)
            }
        }

        Spacer(Modifier.height(26.dp))
        Text(tr("Quick access", "Njia za haraka"), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBackground)) {
            quick.forEachIndexed { i, q ->
                if (i > 0) HorizontalDivider(color = CardBorder)
                RowItem(q.label, "", q.icon, AmberAccent, q.onClick, big = true)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Tile(t: HomeTile, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(CardBackground).padding(12.dp)
    ) {
        Text(t.label, fontSize = 13.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(t.value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            t.note, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when (t.noteGood) { true -> StatusGreen; false -> StatusRed; null -> TextMuted }
        )
    }
}


@Composable
private fun RowItem(title: String, detail: String, icon: ImageVector, tint: Color, onClick: () -> Unit, big: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = if (big) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(if (big) 50.dp else 44.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = if (big) 20.sp else 17.sp, fontWeight = FontWeight.Medium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail.isNotBlank()) {
            Text("  •  ", fontSize = 15.sp, color = TextMuted)
            Text(detail, fontSize = 16.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        } else Spacer(Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(24.dp))
    }
}
