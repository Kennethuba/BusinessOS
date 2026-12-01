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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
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

/** Selling: every size is a row with what is left and a quantity box, so several sizes go into one sale. */
@Composable
fun SizePickerForm(
    item: ItemEntity,
    sizes: List<ItemSizeEntity>,
    onAdd: (List<Pair<ItemSizeEntity, Long>>) -> Unit,
    onDismiss: () -> Unit
) {
    val qtys = remember { mutableStateMapOf<String, String>() }
    val chosen = sizes.mapNotNull { s -> Qty.parse(qtys[s.id].orEmpty())?.takeIf { it > 0 }?.let { s to it } }
    val total = chosen.fold(Money.ZERO) { acc, (s, q) -> acc + Money(s.priceCents ?: item.retailPriceCents).timesQty(q) }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(item.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Type how many of each size you are selling. Leave the others empty.", "Andika idadi ya kila size unayouza. Acha zingine tupu."),
                    color = TextSecondary
                )
                sizes.forEach { s ->
                    val price = Money(s.priceCents ?: item.retailPriceCents)
                    val asked = Qty.parse(qtys[s.id].orEmpty()) ?: 0L
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${tr("Size", "Size")} ${s.label}", fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(
                                "${price.format()}  ·  ${tr("left", "zimebaki")}: ${Qty.format(s.stockQty)}",
                                color = if (asked > s.stockQty) StatusRed else TextMuted
                            )
                        }
                        OutlinedTextField(
                            value = qtys[s.id].orEmpty(),
                            onValueChange = { qtys[s.id] = it },
                            singleLine = true,
                            label = { Text(tr("Qty", "Idadi")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(110.dp)
                        )
                    }
                }
                if (chosen.isNotEmpty()) {
                    Text(
                        "${tr("Adding", "Unaongeza")}: ${Qty.format(chosen.sumOf { it.second })}  ·  ${total.format()}",
                        fontWeight = FontWeight.Bold, color = TextPrimary
                    )
                    Text(tr("Then open the cart at the bottom of the sale screen to pay.", "Kisha fungua kikapu chini ya skrini ya mauzo kulipa."), color = TextMuted)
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
        Text(tr("Pick every size you stock", "Chagua size zote ulizonazo"), color = TextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items((20..47).map { it.toString() }) { n ->
                FilterChip(selected = rows.any { it.label == n }, onClick = { toggle(n) }, label = { Text(n) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = custom, onValueChange = { custom = it }, singleLine = true,
                label = { Text(tr("Other size (e.g. 8.5, XL)", "Size nyingine (mf. 8.5, XL)")) },
                modifier = Modifier.weight(1f)
            )
            TextButton(enabled = custom.isNotBlank() && rows.none { it.label == custom.trim() }, onClick = { toggle(custom.trim()); custom = "" }) {
                Text(tr("Add", "Ongeza"))
            }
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
            }
        }
        if (rows.isNotEmpty()) {
            Text("${tr("Total pieces", "Jumla ya vipande")}: ${Qty.format(rows.sumOf { Qty.parse(it.qty) ?: 0L })}", color = TextMuted)
        }
    }
}
