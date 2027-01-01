package com.example.businessos.ui.pos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.local.entity.ItemSizeEntity
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Qty
import com.example.businessos.data.model.timesQty
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

/** "40: 3 · 41: 5" for a stock list line. */
fun sizeSummary(sizes: List<ItemSizeEntity>): String =
    sizes.joinToString(" · ") { "${it.label}: ${Qty.format(it.stockQty)}" }

/** One line of the sale: a size (typed or picked from the list) and how many of it. */
private data class SizeLine(val size: String = "", val qty: String = "")

/**
 * Selling a sized item: pick or type a size, see how many are left, type the quantity.
 * The + adds another line so several sizes go into one sale.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SizePickerForm(
    item: ItemEntity,
    sizes: List<ItemSizeEntity>,
    onAdd: (List<Pair<ItemSizeEntity, Long>>) -> Unit,
    onDismiss: () -> Unit
) {
    val lines = remember { mutableStateListOf(SizeLine()) }
    fun match(text: String) = sizes.firstOrNull { it.label.equals(text.trim(), ignoreCase = true) }
    val chosen = lines.mapNotNull { l ->
        val s = match(l.size) ?: return@mapNotNull null
        val q = Qty.parse(l.qty)?.takeIf { it > 0 } ?: return@mapNotNull null
        s to q
    }
    val total = chosen.fold(Money.ZERO) { acc, (s, q) -> acc + Money(s.priceCents ?: item.retailPriceCents).timesQty(q) }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(item.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("Pick or type a size, then type how many. Tap + to add another size.", "Chagua au andika size, kisha idadi. Gusa + kuongeza size nyingine."),
                    color = TextSecondary
                )
                lines.forEachIndexed { i, line ->
                    val found = match(line.size)
                    val asked = Qty.parse(line.qty) ?: 0L
                    var expanded by remember { mutableStateOf(false) }
                    val options = sizes.filter { line.size.isBlank() || it.label.contains(line.size.trim(), ignoreCase = true) }
                    Column {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExposedDropdownMenuBox(
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = line.size,
                                    onValueChange = { lines[i] = line.copy(size = it); expanded = true },
                                    singleLine = true,
                                    label = { Text(tr("Size", "Size")) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor()
                                )
                                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    options.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text("${tr("Size", "Size")} ${s.label}  ·  ${tr("left", "zimebaki")}: ${Qty.format(s.stockQty)}") },
                                            onClick = { lines[i] = line.copy(size = s.label); expanded = false }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = line.qty,
                                onValueChange = { lines[i] = line.copy(qty = it) },
                                singleLine = true,
                                label = { Text(tr("Qty", "Idadi")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(100.dp)
                            )
                            if (lines.size > 1) {
                                IconButton(onClick = { lines.removeAt(i) }) {
                                    Icon(Icons.Default.Close, contentDescription = tr("Remove", "Ondoa"), tint = TextMuted)
                                }
                            }
                        }
                        if (found != null) {
                            val price = Money(found.priceCents ?: item.retailPriceCents)
                            Text(
                                "${price.format()}  ·  ${tr("Available", "Zilizopo")}: ${Qty.format(found.stockQty)}",
                                color = if (asked > found.stockQty) StatusRed else TextMuted,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                            )
                        } else if (line.size.isNotBlank()) {
                            Text(tr("No such size", "Size hiyo haipo"), color = StatusRed, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                        }
                    }
                }
                OutlinedButton(onClick = { lines.add(SizeLine()) }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Add another size", "Ongeza size nyingine"))
                }
                if (chosen.isNotEmpty()) {
                    Text(
                        "${tr("Adding", "Unaongeza")}: ${Qty.format(chosen.sumOf { it.second })}  ·  ${total.format()}",
                        fontWeight = FontWeight.Bold, color = TextPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = { onAdd(chosen) }) {
                Text(tr("Add to sale", "Ongeza kwenye mauzo"), fontWeight = FontWeight.Bold)
            }
        }
    )
}

/** One row of the editor used when adding an item that comes in sizes. */
class SizeRow(val label: String, var qty: String = "", var price: String = "")

/** Adding an item with sizes: tick sizes (or type your own), then give each its quantity and an optional price. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SizesEditor(
    rows: List<SizeRow>,
    onChange: (List<SizeRow>) -> Unit
) {
    var custom by remember { mutableStateOf("") }
    fun toggle(label: String) {
        onChange(if (rows.any { it.label == label }) rows.filter { it.label != label } else (rows + SizeRow(label)).sortedBy { it.label.toDoubleOrNull() ?: Double.MAX_VALUE })
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Add each size you stock", "Ongeza kila size unayo"), color = TextSecondary)
        var expanded by remember { mutableStateOf(false) }
        val common = remember { (20..47).map { it.toString() } + listOf("XS", "S", "M", "L", "XL", "XXL") }
        val options = common.filter { c -> rows.none { it.label == c } && (custom.isBlank() || c.contains(custom.trim(), ignoreCase = true)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = custom, onValueChange = { custom = it; expanded = true }, singleLine = true,
                    label = { Text(tr("Size (pick or type, e.g. 8.5)", "Size (chagua au andika, mf. 8.5)")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { o ->
                        DropdownMenuItem(text = { Text(o) }, onClick = { toggle(o); custom = ""; expanded = false })
                    }
                }
            }
            TextButton(enabled = custom.isNotBlank() && rows.none { it.label == custom.trim() }, onClick = { toggle(custom.trim()); custom = ""; expanded = false }) {
                Text(tr("Add", "Ongeza"))
            }
        }
        // A whole run at once, for example 38 to 45.
        var from by remember { mutableStateOf("") }
        var to by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(from, { from = it.filter { c -> c.isDigit() }.take(2) }, singleLine = true, label = { Text(tr("From", "Kutoka")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(to, { to = it.filter { c -> c.isDigit() }.take(2) }, singleLine = true, label = { Text(tr("To", "Hadi")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            val a = from.toIntOrNull()
            val b = to.toIntOrNull()
            TextButton(enabled = a != null && b != null && b >= a && b - a <= 30, onClick = {
                val added = (a!!..b!!).map { it.toString() }.filter { n -> rows.none { it.label == n } }.map { SizeRow(it) }
                onChange((rows + added).sortedBy { it.label.toDoubleOrNull() ?: Double.MAX_VALUE })
                from = ""; to = ""
            }) { Text(tr("Add run", "Ongeza zote")) }
        }
        rows.forEachIndexed { i, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.width(44.dp))
                OutlinedTextField(
                    value = row.qty, onValueChange = { v -> onChange(rows.toMutableList().also { it[i] = SizeRow(row.label, v, row.price) }) },
                    singleLine = true, label = { Text(tr("Qty", "Idadi")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = row.price, onValueChange = { v -> onChange(rows.toMutableList().also { it[i] = SizeRow(row.label, row.qty, v) }) },
                    singleLine = true, label = { Text(tr("Price (optional)", "Bei (si lazima)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1.3f)
                )
                IconButton(onClick = { onChange(rows.filterIndexed { k, _ -> k != i }) }) {
                    Icon(Icons.Default.Close, contentDescription = tr("Remove", "Ondoa"), tint = TextMuted)
                }
            }
        }
        if (rows.isNotEmpty()) {
            Text("${tr("Total pieces", "Jumla ya vipande")}: ${Qty.format(rows.sumOf { Qty.parse(it.qty) ?: 0L })}", color = TextMuted)
        }
    }
}
