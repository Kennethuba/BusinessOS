package com.example.businessos.ui.reports

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.assistant.AssistantTools
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Card
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

private val PERIODS = listOf(
    "today" to ("Today" to "Leo"),
    "yesterday" to ("Yesterday" to "Jana"),
    "week" to ("This week" to "Wiki hii"),
    "month" to ("This month" to "Mwezi huu"),
    "year" to ("This year" to "Mwaka huu"),
    "all" to ("All time" to "Zote"),
    "custom" to ("Choose dates" to "Chagua tarehe")
)

/**
 * A big reports screen: pick any period, see the headline numbers, then open any report underneath.
 * The headline summary stays at the top whichever report is open.
 */
@Composable
fun ReportsCenter(engine: ReportEngine, businessName: String, showShop: Boolean, showGarage: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var period by remember { mutableStateOf("month") }
    var fromText by remember { mutableStateOf("") }
    var toText by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ReportKind.PROFIT) }
    var byMonth by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<ReportSummary?>(null) }
    var table by remember { mutableStateOf<ReportTable?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val kinds = ReportKind.values().filter { (it.shop && showShop) || (it.garage && showGarage) }
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false } }
    val range: Pair<Long, Long>? = if (period == "custom") {
        val f = runCatching { parser.parse(fromText.trim())?.time }.getOrNull()
        val t = runCatching { parser.parse(toText.trim())?.time }.getOrNull()
        if (f != null && t != null && t >= f) f to (t + 86_400_000L) else null
    } else AssistantTools.periodStart(period) to AssistantTools.periodEnd(period)
    val periodLabel = PERIODS.first { it.first == period }.second.first.let {
        if (period == "custom") "$fromText to $toText" else it
    }

    LaunchedEffect(range, kind, byMonth) {
        val r = range
        if (r == null) { error = tr("Type both dates as year-month-day, for example 2026-12-01.", "Andika tarehe zote kama mwaka-mwezi-siku, mfano 2026-12-01."); return@LaunchedEffect }
        error = null
        try {
            val (s, t) = withContext(Dispatchers.IO) { engine.summary(r.first, r.second) to engine.table(kind, r.first, r.second, byMonth) }
            summary = s; table = t
        } catch (e: Exception) {
            error = e.message ?: tr("Could not build this report", "Imeshindwa kutengeneza ripoti")
        }
    }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Reports", "Ripoti"), fontWeight = FontWeight.Bold) },
        confirmButton = { Button(onClick = onClose) { Text(tr("Close", "Funga")) } },
        dismissButton = {
            val s = summary; val t = table
            if (s != null && t != null) {
                Button(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, engine.asText(businessName, periodLabel, s, t))
                    }
                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(tr("Share", "Tuma")) }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Period", "Kipindi"), color = TextSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PERIODS.forEach { (id, label) ->
                        FilterChip(selected = period == id, onClick = { period = id }, label = { Text(tr(label.first, label.second)) })
                    }
                }
                if (period == "custom") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(fromText, { fromText = it }, singleLine = true, label = { Text(tr("From (2026-12-01)", "Kuanzia (2026-12-01)")) }, modifier = Modifier.weight(1f))
                        OutlinedTextField(toText, { toText = it }, singleLine = true, label = { Text(tr("To (2026-12-31)", "Hadi (2026-12-31)")) }, modifier = Modifier.weight(1f))
                    }
                }
                error?.let { Text(it, color = StatusRed) }

                summary?.let { s ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(tr("Summary: $periodLabel", "Muhtasari: $periodLabel"), fontWeight = FontWeight.Bold, color = TextPrimary)
                            s.lines.forEach { (k, v) ->
                                val strong = k == "Net profit"
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(k, color = if (strong) TextPrimary else TextSecondary, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                    Text(v, color = TextPrimary, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                Text(tr("Open a report", "Fungua ripoti"), color = TextSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                }
                if (kind == ReportKind.TREND) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Group by", "Panga kwa"), color = TextSecondary)
                        FilterChip(selected = !byMonth, onClick = { byMonth = false }, label = { Text(tr("Day", "Siku")) })
                        FilterChip(selected = byMonth, onClick = { byMonth = true }, label = { Text(tr("Month", "Mwezi")) })
                    }
                }

                table?.let { t -> TableView(t) }
            }
        }
    )
}

@Composable
private fun TableView(t: ReportTable) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t.title, fontWeight = FontWeight.Bold, color = TextPrimary)
            if (t.rows.isEmpty()) {
                Text(tr("Nothing to show for this period.", "Hakuna cha kuonyesha kwa kipindi hiki."), color = TextMuted)
            } else {
                TableRow(t.headers, bold = true, muted = true)
                HorizontalDivider()
                t.rows.forEach { TableRow(it, bold = it.drop(1).all { c -> c.isBlank() }) }
                t.totals?.let { HorizontalDivider(); TableRow(it, bold = true) }
            }
            t.note?.let { Text(it, color = TextMuted, fontSize = 12.sp) }
        }
    }
}

/** First column takes the space; the numbers sit on the right. */
@Composable
private fun TableRow(cells: List<String>, bold: Boolean = false, muted: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c,
                modifier = Modifier.weight(if (i == 0) 1.6f else 1f),
                color = if (muted) TextMuted else TextPrimary,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontSize = 13.sp,
                textAlign = if (i == 0) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.End
            )
        }
    }
}
