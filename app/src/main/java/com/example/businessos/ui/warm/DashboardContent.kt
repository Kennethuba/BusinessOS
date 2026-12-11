package com.example.businessos.ui.warm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.model.Money
import com.example.businessos.ui.theme.Brass
import com.example.businessos.ui.theme.Burgundy
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.CreamText
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.LeatherBrown
import com.example.businessos.ui.theme.TanBanner
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

data class DashStage(val label: String, val count: Int, val icon: ImageVector, val tint: Color)
data class DashRow(val title: String, val subtitle: String, val status: String, val statusColor: Color, val time: String, val icon: ImageVector)
data class DashMoney(val title: String, val value: Money, val series: List<Long>, val trendPct: Int?, val goodWhenUp: Boolean)

/** The Home tab: burgundy header, stats card, tagline, stage strip, recent list and money cards. */
@Composable
fun DashboardContent(
    companyName: String,
    headerIcon: ImageVector,
    dateText: String,
    stats: List<Pair<String, String>>,
    bannerIcon: ImageVector,
    bannerTitle: String,
    bannerSub: String,
    stageTitle: String,
    stages: List<DashStage>,
    progress: Float,
    listTitle: String,
    rows: List<DashRow>,
    moneyCards: List<DashMoney>,
    needsAttention: Boolean,
    onHeaderIcon: () -> Unit,
    onBell: () -> Unit,
    onOpenWork: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(DarkBackground).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(170.dp).background(Burgundy))
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(headerIcon, contentDescription = null, tint = Brass, modifier = Modifier.size(34.dp).clickable { onHeaderIcon() })
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(companyName, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = CreamText, maxLines = 1)
                        Text(dateText, fontSize = 14.sp, color = CreamText.copy(alpha = 0.85f))
                    }
                    Box(Modifier.clickable { onBell() }.padding(6.dp)) {
                        Icon(Icons.Default.Notifications, contentDescription = tr("Things to do", "Yanayosubiri"), tint = Brass, modifier = Modifier.size(28.dp))
                        if (needsAttention) Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFE5484D)).align(Alignment.TopEnd))
                    }
                }
                WarmCard { StatRow(stats) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(0.dp))
            // Tan tagline banner
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TanBanner).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(bannerIcon, contentDescription = null, tint = LeatherBrown, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(bannerTitle, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextPrimary)
                    Text(bannerSub, fontSize = 14.sp, color = TextSecondary)
                }
            }
            // Stage strip
            WarmCard(Modifier.clickable { onOpenWork() }) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SerifTitle(stageTitle, Modifier.weight(1f))
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
                    }
                    Spacer(Modifier.height(12.dp))
                    // Stages in a grid, three across, so nothing scrolls sideways.
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        stages.chunked(3).forEach { rowStages ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowStages.forEach { st ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                        Icon(st.icon, contentDescription = null, tint = st.tint, modifier = Modifier.size(26.dp))
                                        Text(st.label, fontSize = 12.sp, color = TextSecondary, maxLines = 2, lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        Spacer(Modifier.height(4.dp))
                                        Text("${st.count}", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = TextPrimary)
                                    }
                                }
                                repeat(3 - rowStages.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GlowProgress(progress)
                }
            }
            // Recent activity / orders
            WarmCard {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SerifTitle(listTitle, Modifier.weight(1f))
                        Text(tr("View all", "Ona zote"), fontSize = 14.sp, color = Burgundy, textDecoration = TextDecoration.Underline, modifier = Modifier.clickable { onOpenWork() })
                    }
                    if (rows.isEmpty()) {
                        Text(tr("Nothing yet. New orders will show here.", "Bado hakuna. Oda mpya zitaonekana hapa."), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    rows.forEachIndexed { i, r ->
                        if (i > 0) HorizontalDivider(color = CardBorder)
                        Row(Modifier.fillMaxWidth().clickable { onOpenWork() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(r.icon, contentDescription = null, tint = LeatherBrown, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.title, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = TextPrimary, maxLines = 1)
                                if (r.subtitle.isNotBlank()) Text(r.subtitle, fontSize = 12.sp, color = TextSecondary, maxLines = 1)
                            }
                            Box(Modifier.size(8.dp).clip(CircleShape).background(r.statusColor))
                            Spacer(Modifier.width(6.dp))
                            Text(r.status, fontSize = 13.sp, color = r.statusColor, maxLines = 1)
                            if (r.time.isNotBlank()) { Spacer(Modifier.width(10.dp)); Text(r.time, fontSize = 12.sp, color = TextSecondary) }
                        }
                    }
                }
            }
            // Money cards
            if (moneyCards.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                moneyCards.forEach { m ->
                    WarmCard(Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(m.title, fontSize = 13.sp, color = TextSecondary)
                            Text(m.value.formatted, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TextPrimary, maxLines = 1)
                            Sparkline(m.series, Burgundy, Modifier.fillMaxWidth().height(34.dp).padding(vertical = 4.dp))
                            TrendText(m.trendPct, m.goodWhenUp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
