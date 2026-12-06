package com.example.businessos.ui.pos

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import com.example.businessos.ui.components.Button
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.local.entity.ItemSizeEntity
import com.example.businessos.data.model.BomLineSpec
import com.example.businessos.data.model.MakeCost
import com.example.businessos.data.model.MakeLine
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Qty
import com.example.businessos.data.model.StockMovementType
import com.example.businessos.data.model.timesQty
import com.example.businessos.ui.accounting.payChoicesFor
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusGreen
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun parseMoney(text: String): Money? {
    val t = text.trim().replace(",", "")
    if (t.isEmpty()) return Money.ZERO
    val d = t.toDoubleOrNull() ?: return null
    return if (d < 0 || d.isNaN() || d.isInfinite()) null else Money.fromShillingsDouble(d)
}

/** A dropdown where you pick one of the options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickField(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    var expanded by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == selected }?.second ?: ""
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = shown, onValueChange = {}, readOnly = true, singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(key); expanded = false })
            }
        }
    }
}

/** A size box: pick one of your sizes from the dropdown, or type a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SizeField(
    label: String,
    existing: List<String>,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    var expanded by remember { mutableStateOf(false) }
    val options = existing.filter { value.isBlank() || it.contains(value.trim(), ignoreCase = true) }
    val open = expanded && options.isNotEmpty()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value, onValueChange = { onChange(it); expanded = true }, singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { expanded = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onChange(o); expanded = false }) }
        }
    }
}

private class MatRow(item: String? = null, size: String = "", qty: String = "", value: String = "") {
    var itemId by mutableStateOf(item)
    var size by mutableStateOf(size)
    var qty by mutableStateOf(qty)
    var value by mutableStateOf(value)
}

private class CostRow(desc: String = "", amount: String = "") {
    var desc by mutableStateOf(desc)
    var amount by mutableStateOf(amount)
}

@Composable
private fun SectionTitle(text: String, hint: String? = null) {
    Spacer(Modifier.height(6.dp))
    Text(text, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    hint?.let { Text(it, color = TextMuted, style = MaterialTheme.typography.bodySmall) }
}

/** One material, scrap or recipe line: item dropdown, optional size dropdown, quantity (and a value for scrap). */
@Composable
private fun MaterialRowEditor(
    row: MatRow,
    items: List<ItemEntity>,
    sizes: Map<String, List<ItemSizeEntity>>,
    withSize: Boolean,
    showValue: Boolean,
    finishedSize: String,
    onTouch: () -> Unit,
    onRemove: () -> Unit
) {
    val item = items.firstOrNull { it.id == row.itemId }
    val itemSizes = if (withSize) item?.let { sizes[it.id].orEmpty() }.orEmpty() else emptyList()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PickField(
                label = tr("Stock item", "Bidhaa ya akiba"),
                options = items.map { it.id to it.name },
                selected = row.itemId,
                onSelect = { id ->
                    row.itemId = id
                    row.size = sizes[id]?.firstOrNull { it.label == finishedSize.trim() }?.label ?: ""
                    onTouch()
                },
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = tr("Remove", "Ondoa"), tint = TextMuted) }
        }
        if (itemSizes.isNotEmpty()) {
            PickField(
                label = tr("Size", "Size"),
                options = itemSizes.map { it.label to "${it.label}  (${Qty.format(it.stockQty)} ${tr("left", "zimebaki")})" },
                selected = row.size.ifBlank { null },
                onSelect = { row.size = it; onTouch() }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = row.qty, onValueChange = { row.qty = it; onTouch() }, singleLine = true,
                label = { Text(tr("Quantity", "Kiasi") + (item?.let { " (${it.unit})" } ?: "")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            if (showValue) {
                OutlinedTextField(
                    value = row.value, onValueChange = { row.value = it }, singleLine = true,
                    label = { Text(tr("Value, optional (KSh)", "Thamani, si lazima (KSh)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (item != null) {
            val left = row.size.ifBlank { null }?.let { l -> sizes[item.id]?.firstOrNull { it.label == l }?.stockQty } ?: item.stockQty
            Text("${tr("In stock", "Akiba")}: ${Qty.format(left)} ${item.unit}", color = TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Make stock, like a Tally stock journal: what was used, scrap kept, labour and other costs, what came out. */
@Composable
fun ProductionForm(viewModel: PosViewModel, startItemId: String?, onClose: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizesByItem by viewModel.itemSizes.collectAsState()
    val boms by viewModel.boms.collectAsState()
    val bomLines by viewModel.bomLines.collectAsState()
    val accounts by viewModel.accounts.collectAsState()

    var finishedId by remember { mutableStateOf(startItemId) }
    var size by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("") }
    val used = remember { mutableStateListOf(MatRow()) }
    val scrap = remember { mutableStateListOf<MatRow>() }
    val costs = remember { mutableStateListOf(CostRow("Labour")) }
    var paidFrom by remember { mutableStateOf("1010") }
    var note by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var recipeFor by remember { mutableStateOf<String?>(null) }

    val finished = items.firstOrNull { it.id == finishedId }
    val finSizes = sizesByItem[finishedId].orEmpty()
    val q = Qty.parse(qty)
    val bom = boms.firstOrNull { it.itemId == finishedId }

    fun fillFromRecipe() {
        val b = bom ?: return
        val qn = q ?: return
        if (qn <= 0) return
        used.clear(); scrap.clear()
        bomLines.filter { it.bomId == b.id }.forEach { bl ->
            val scaled = bl.qty * qn / b.outputQty
            val sz = sizesByItem[bl.itemId]?.firstOrNull { it.label == size.trim() }?.label ?: ""
            val row = MatRow(bl.itemId, sz, Qty.format(scaled))
            if (bl.kind == "BYPRODUCT") scrap.add(row) else used.add(row)
        }
        if (used.isEmpty()) used.add(MatRow())
        touched = false
    }
    LaunchedEffect(finishedId, qty, size, bom?.id, bomLines.size) {
        if (!touched && bom != null && q != null && q > 0) fillFromRecipe()
    }

    val materials = used.sumOf { r ->
        items.firstOrNull { it.id == r.itemId }?.let { Money(it.costPriceCents).timesQty(Qty.parse(r.qty) ?: 0L).cents } ?: 0L
    }
    val extra = costs.sumOf { parseMoney(it.amount)?.cents ?: 0L }
    val scrapValue = scrap.sumOf { parseMoney(it.value)?.cents ?: 0L }
    val total = (materials + extra - scrapValue).coerceAtLeast(0L)
    val perUnit = if (q != null && q > 0) (total * 1000 + q / 2) / q else 0L

    val usedOk = used.isNotEmpty() && used.all { it.itemId != null && (Qty.parse(it.qty) ?: 0L) > 0 }
    val valid = finished != null && q != null && q > 0 && (finSizes.isEmpty() || size.isNotBlank()) && usedOk &&
        costs.all { parseMoney(it.amount) != null } && scrap.all { parseMoney(it.value) != null }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Make stock", "Tengeneza akiba"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(tr("What are you making?", "Unatengeneza nini?"))
                PickField(
                    label = tr("Finished item", "Bidhaa inayotengenezwa"),
                    options = items.map { it.id to it.name },
                    selected = finishedId,
                    onSelect = { finishedId = it; size = ""; touched = false }
                )
                if (finSizes.isNotEmpty()) {
                    SizeField(
                        label = tr("Size (pick or type a new one)", "Size (chagua au andika mpya)"),
                        existing = finSizes.map { it.label },
                        value = size, onChange = { size = it }
                    )
                }
                OutlinedTextField(
                    value = qty, onValueChange = { qty = it }, singleLine = true,
                    label = { Text(tr("How many made", "Ngapi zimetengenezwa") + (finished?.let { " (${it.unit})" } ?: "")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (finished != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (bom != null) tr("Recipe found: materials are filled in for you.", "Mapishi yamepatikana: vifaa vimejazwa.")
                            else tr("No recipe yet. Add the materials yourself, or set a recipe.", "Hakuna mapishi bado. Weka vifaa mwenyewe, au weka mapishi."),
                            color = TextMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { recipeFor = finishedId }) { Text(if (bom != null) tr("Edit recipe", "Hariri mapishi") else tr("Set recipe", "Weka mapishi")) }
                    }
                    if (bom != null && touched) {
                        TextButton(onClick = { fillFromRecipe() }) { Text(tr("Reset to the recipe", "Rudisha kwa mapishi")) }
                    }
                }

                SectionTitle(tr("Materials used", "Vifaa vilivyotumika"), tr("Taken out of your stock.", "Vinatolewa kwenye akiba yako."))
                used.forEachIndexed { i, row ->
                    MaterialRowEditor(row, items, sizesByItem, withSize = true, showValue = false, finishedSize = size, onTouch = { touched = true }, onRemove = { used.removeAt(i); touched = true })
                }
                OutlinedButton(onClick = { used.add(MatRow()); touched = true }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add material", "Ongeza kifaa"))
                }

                SectionTitle(tr("Scrap kept (optional)", "Mabaki unayobaki nayo (si lazima)"), tr("Offcuts you keep go back into stock. Pick any stock item, and give a value only if you want one.", "Mabaki yanarudi kwenye akiba. Chagua bidhaa yoyote, weka thamani ukitaka."))
                scrap.forEachIndexed { i, row ->
                    MaterialRowEditor(row, items, sizesByItem, withSize = true, showValue = true, finishedSize = "", onTouch = {}, onRemove = { scrap.removeAt(i) })
                }
                OutlinedButton(onClick = { scrap.add(MatRow()) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add scrap", "Ongeza mabaki"))
                }

                SectionTitle(tr("Labour and other costs", "Kazi na gharama nyingine"))
                costs.forEachIndexed { i, c ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = c.desc, onValueChange = { c.desc = it }, singleLine = true,
                            label = { Text(tr("What for", "Ya nini")) }, modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = c.amount, onValueChange = { c.amount = it }, singleLine = true,
                            label = { Text(tr("KSh", "KSh")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { costs.removeAt(i) }) { Icon(Icons.Default.Close, null, tint = TextMuted) }
                    }
                }
                OutlinedButton(onClick = { costs.add(CostRow()) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add cost", "Ongeza gharama"))
                }
                if (extra > 0) {
                    Text(tr("Paid from", "Imelipwa kutoka"), color = TextSecondary)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        payChoicesFor(accounts).forEach { (code, label) ->
                            FilterChip(selected = paidFrom == code, onClick = { paidFrom = code }, label = { Text(label) })
                        }
                    }
                }

                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(tr("Note (optional)", "Maelezo (si lazima)")) }, modifier = Modifier.fillMaxWidth())

                SectionTitle(tr("Cost of this making", "Gharama ya utengenezaji huu"))
                Text("${tr("Materials", "Vifaa")}: ${Money(materials).formatted}", color = TextSecondary)
                Text("${tr("Labour and other costs", "Kazi na gharama")}: ${Money(extra).formatted}", color = TextSecondary)
                if (scrapValue > 0) Text("${tr("Scrap value kept", "Thamani ya mabaki")}: -${Money(scrapValue).formatted}", color = TextSecondary)
                Text("${tr("Total", "Jumla")}: ${Money(total).formatted}", color = TextPrimary, fontWeight = FontWeight.Bold)
                if (q != null && q > 0) {
                    Text("${tr("Cost per", "Gharama kwa")} ${finished?.unit ?: ""}: ${Money(perUnit).formatted}", color = StatusGreen, fontWeight = FontWeight.Bold)
                }
                error?.let { Text(it, color = StatusRed, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            Button(enabled = valid && !saving, onClick = {
                error = null; saving = true
                viewModel.makeStock(
                    itemId = finishedId!!, sizeLabel = size.trim().ifBlank { null }, qty = q!!,
                    used = used.map { MakeLine(it.itemId!!, it.size.trim().ifBlank { null }, Qty.parse(it.qty) ?: 0L) },
                    scrap = scrap.filter { it.itemId != null && (Qty.parse(it.qty) ?: 0L) > 0 }
                        .map { MakeLine(it.itemId!!, it.size.trim().ifBlank { null }, Qty.parse(it.qty) ?: 0L, parseMoney(it.value)?.cents ?: 0L) },
                    costs = costs.map { MakeCost(it.desc, parseMoney(it.amount) ?: Money.ZERO) },
                    paidFromCode = paidFrom, note = note,
                    onDone = onClose,
                    onError = { error = it; saving = false }
                )
            }) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } }
    )

    recipeFor?.let { id -> RecipeForm(id, viewModel) { recipeFor = null } }
}

/** The recipe (bill of materials) of a finished item: what goes into making some quantity of it. */
@Composable
fun RecipeForm(finishedId: String, viewModel: PosViewModel, onClose: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizesByItem by viewModel.itemSizes.collectAsState()
    val boms by viewModel.boms.collectAsState()
    val bomLines by viewModel.bomLines.collectAsState()
    val finished = items.firstOrNull { it.id == finishedId } ?: return
    val bom = boms.firstOrNull { it.itemId == finishedId }

    var makes by remember { mutableStateOf(bom?.let { Qty.format(it.outputQty) } ?: "1") }
    val comps = remember {
        mutableStateListOf<MatRow>().also { l ->
            bom?.let { b -> bomLines.filter { it.bomId == b.id && it.kind == "COMPONENT" }.forEach { l.add(MatRow(it.itemId, "", Qty.format(it.qty))) } }
            if (l.isEmpty()) l.add(MatRow())
        }
    }
    val bys = remember {
        mutableStateListOf<MatRow>().also { l ->
            bom?.let { b -> bomLines.filter { it.bomId == b.id && it.kind == "BYPRODUCT" }.forEach { l.add(MatRow(it.itemId, "", Qty.format(it.qty))) } }
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    val others = items.filter { it.id != finishedId }
    val m = Qty.parse(makes)
    val good = comps.filter { it.itemId != null && (Qty.parse(it.qty) ?: 0L) > 0 }
    val goodBys = bys.filter { it.itemId != null && (Qty.parse(it.qty) ?: 0L) > 0 }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Recipe: ${finished.name}", "Mapishi: ${finished.name}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Say what goes into making a set amount. When you make stock, the materials are filled in for you and you can still change them.",
                        "Sema kinachotumika kutengeneza kiasi fulani. Ukitengeneza, vifaa vinajazwa na bado unaweza kubadilisha."),
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = makes, onValueChange = { makes = it }, singleLine = true,
                    label = { Text(tr("This recipe makes (${finished.unit})", "Mapishi haya yanatengeneza (${finished.unit})")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                SectionTitle(tr("Materials", "Vifaa"), tr("Quantity for the amount above. Leather can be a typical sq ft per pair.", "Kiasi kwa kiasi cha juu. Ngozi inaweza kuwa sq ft ya kawaida kwa jozi."))
                comps.forEachIndexed { i, row ->
                    MaterialRowEditor(row, others, sizesByItem, withSize = false, showValue = false, finishedSize = "", onTouch = {}, onRemove = { comps.removeAt(i) })
                }
                OutlinedButton(onClick = { comps.add(MatRow()) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add material", "Ongeza kifaa"))
                }
                SectionTitle(tr("Scrap or by-products (optional)", "Mabaki au bidhaa nyingine (si lazima)"))
                bys.forEachIndexed { i, row ->
                    MaterialRowEditor(row, others, sizesByItem, withSize = false, showValue = false, finishedSize = "", onTouch = {}, onRemove = { bys.removeAt(i) })
                }
                OutlinedButton(onClick = { bys.add(MatRow()) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add scrap", "Ongeza mabaki"))
                }
                if (bom != null) {
                    TextButton(onClick = {
                        viewModel.saveBom(finishedId, 1000L, emptyList(), onDone = onClose, onError = { error = it })
                    }) { Text(tr("Delete this recipe", "Futa mapishi haya"), color = StatusRed) }
                }
                error?.let { Text(it, color = StatusRed, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            Button(enabled = m != null && m > 0 && good.isNotEmpty(), onClick = {
                viewModel.saveBom(
                    finishedId, m!!,
                    good.map { BomLineSpec(it.itemId!!, Qty.parse(it.qty) ?: 0L) } + goodBys.map { BomLineSpec(it.itemId!!, Qty.parse(it.qty) ?: 0L, byProduct = true) },
                    onDone = onClose, onError = { error = it }
                )
            }) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } }
    )
}

private fun movementLabel(t: StockMovementType): String = when (t) {
    StockMovementType.OPENING -> tr("Opening stock", "Akiba ya kwanza")
    StockMovementType.PURCHASE -> tr("Bought", "Imenunuliwa")
    StockMovementType.SALE -> tr("Sold", "Imeuzwa")
    StockMovementType.JOB_PART -> tr("Used on an order", "Imetumika kwenye oda")
    StockMovementType.ADJUSTMENT -> tr("Stock count", "Hesabu ya akiba")
    StockMovementType.VOID_SALE -> tr("Sale cancelled", "Mauzo yamefutwa")
    StockMovementType.VOID_JOB -> tr("Order cancelled", "Oda imefutwa")
    StockMovementType.PRODUCTION_USED -> tr("Used to make stock", "Imetumika kutengeneza")
    StockMovementType.PRODUCTION_OUTPUT -> tr("Made", "Imetengenezwa")
    StockMovementType.SCRAP_IN -> tr("Scrap kept", "Mabaki yaliyobaki")
}

/** Every movement of one item: what came in, what went out, and what was left after each. */
@Composable
fun StockHistoryForm(item: ItemEntity, viewModel: PosViewModel, onClose: () -> Unit) {
    val flow = remember(item.id) { viewModel.stockHistory(item.id) }
    val rows by flow.collectAsState(initial = emptyList())
    val fmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("History: ${item.name}", "Historia: ${item.name}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${tr("In stock now", "Akiba sasa")}: ${Qty.format(item.stockQty)} ${item.unit}", color = TextSecondary, fontWeight = FontWeight.Bold)
                if (rows.isEmpty()) Text(tr("Nothing recorded yet.", "Hakuna kilichorekodiwa bado."), color = TextMuted)
                rows.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(movementLabel(m.movementType) + (m.sizeLabel?.let { "  ·  ${tr("size", "size")} $it" } ?: ""), color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text(fmt.format(Date(m.createdAt)), color = TextMuted, style = MaterialTheme.typography.bodySmall)
                            if (m.notes.isNotBlank()) Text(m.notes, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            if (m.unitCostCents > 0 && m.quantityDelta > 0) {
                                Text("${tr("Cost", "Gharama")} ${Money(m.unitCostCents).formatted} / ${item.unit}", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val d = m.quantityDelta
                            Text((if (d > 0) "+" else "") + Qty.format(d), color = if (d < 0) StatusRed else StatusGreen, fontWeight = FontWeight.Bold)
                            Text("${tr("left", "zimebaki")} ${Qty.format(m.balanceAfter)}", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Close", "Funga"), fontWeight = FontWeight.Bold) } }
    )
}
