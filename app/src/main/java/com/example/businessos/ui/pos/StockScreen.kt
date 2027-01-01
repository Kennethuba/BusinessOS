package com.example.businessos.ui.pos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Qty
import com.example.businessos.data.model.SizeSpec
import com.example.businessos.data.model.timesQty
import com.example.businessos.data.local.entity.ItemSizeEntity
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

private fun money(text: String): Money? {
    val t = text.trim().replace(",", "")
    if (t.isEmpty()) return Money.ZERO
    val d = t.toDoubleOrNull() ?: return null
    return if (d < 0 || d.isNaN() || d.isInfinite()) null else Money.fromShillingsDouble(d)
}

/** All items with their stock. Add an item, buy more of one, or go to a stock count. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(viewModel: PosViewModel, onBack: () -> Unit, onStockCount: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizesByItem by viewModel.itemSizes.collectAsState()
    val error by viewModel.errorMessage.collectAsState()
    val ok by viewModel.successMessage.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var purchasing by remember { mutableStateOf(false) }
    var buying by remember { mutableStateOf<ItemEntity?>(null) }
    var historyOf by remember { mutableStateOf<ItemEntity?>(null) }
    var making by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(error, ok) {
        (error ?: ok)?.let { snackbar.showSnackbar(it); viewModel.clearMessages() }
    }

    Scaffold(
        containerColor = DarkBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(tr("Stock", "Akiba"), color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = TextPrimary) }
                },
                actions = {
                    TextButton(onClick = { making = true }) { Text(tr("Make stock", "Tengeneza")) }
                    TextButton(onClick = onStockCount) { Text(tr("Count stock", "Hesabu akiba")) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(tr("Add item", "Ongeza bidhaa")) }
            )
        }
    ) { padding ->
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text(tr("No items yet", "Hakuna bidhaa bado"), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(tr("Tap Add item to start.", "Gusa Ongeza bidhaa kuanza."), color = TextSecondary)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    com.example.businessos.ui.components.Button(onClick = { purchasing = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("New purchase (several items)", "Ununuzi mpya (bidhaa kadhaa)"))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.businessos.ui.components.Button(onClick = { opening = true }, modifier = Modifier.weight(1f)) { Text(tr("Open a pack", "Fungua pakiti")) }
                        com.example.businessos.ui.components.Button(onClick = { reordering = true }, modifier = Modifier.weight(1f)) { Text(tr("Reorder list", "Kuagiza")) }
                    }
                }
                items(items, key = { it.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth().clickable { buying = item }.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                            Text("${tr("Price", "Bei")} ${Money(item.retailPriceCents).formatted}", color = TextSecondary)
                            sizesByItem[item.id]?.takeIf { it.isNotEmpty() }?.let { Text(sizeSummary(it), color = TextMuted, style = MaterialTheme.typography.bodySmall) }
                        }
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            val low = item.stockQty <= item.lowStockThreshold
                            Text("${Qty.format(item.stockQty)} ${item.unit}", color = if (low) StatusRed else TextPrimary, fontWeight = FontWeight.Bold)
                            if (low) Text(tr("Low", "Chini"), color = StatusRed)
                            TextButton(onClick = { historyOf = item }) { Text(tr("History", "Historia")) }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (showAdd) AddItemForm(viewModel) { showAdd = false }
    if (purchasing) NewPurchaseForm(viewModel) { purchasing = false }
    if (making) ProductionForm(viewModel, null) { making = false }
    if (opening) OpenPackForm(viewModel) { opening = false }
    if (reordering) ReorderForm(viewModel) { reordering = false }
    historyOf?.let { StockHistoryForm(it, viewModel) { historyOf = null } }
    buying?.let { BuyStockForm(it, sizesByItem[it.id].orEmpty(), viewModel) { buying = null } }
}

@Composable
fun AddItemForm(viewModel: PosViewModel, initialName: String = "", onClose: () -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var retail by remember { mutableStateOf("") }
    var wholesale by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("") }
    var low by remember { mutableStateOf("3") }
    var category by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pcs") }
    val allUnits = listOf("pcs", "pair", "dozen", "bundle", "roll", "sheet", "box", "carton", "packet", "set", "sack", "jerrican", "drum", "kg", "gram", "litre", "ml", "metre", "ft", "sq ft")
    var photo by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { b -> if (b != null) photo = b }
    var hasSizes by remember { mutableStateOf(false) }
    var paidFrom by remember { mutableStateOf<String?>(null) }
    var sizeRows by remember { mutableStateOf(listOf<SizeRow>()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionNow by viewModel.session.collectAsState()
    val kind = if (sessionNow?.isPracticeEnabled == true) com.example.businessos.util.BusinessKind.PRACTICE else if (sessionNow?.isGarageEnabled == true && sessionNow?.isShopEnabled != true)
        com.example.businessos.util.BusinessKind.GARAGE else com.example.businessos.util.BusinessKind.STALL
    val categories = when (kind) {
        com.example.businessos.util.BusinessKind.PRACTICE -> listOf(tr("Books", "Vitabu"), tr("Gifts", "Zawadi"))
        com.example.businessos.util.BusinessKind.STALL -> listOf(
            tr("Leather", "Ngozi"), tr("Soles", "Soli"), tr("Shoes", "Viatu"), tr("Belts", "Mikanda"),
            tr("Bags", "Mikoba"), tr("Thread and glue", "Uzi na gundi"), tr("Dye and polish", "Rangi na kiwi")
        )
        com.example.businessos.util.BusinessKind.GARAGE -> listOf(
            tr("Engine parts", "Vipuri vya injini"), tr("Brakes", "Breki"), tr("Tyres", "Matairi"),
            tr("Oil and fluids", "Mafuta"), tr("Electrical", "Umeme"), tr("Body and paint", "Bodi na rangi"), tr("Tools", "Zana")
        )
        else -> emptyList()
    }
    val r = money(retail); val w = money(wholesale); val c = money(cost)
    val q = if (qty.isBlank()) 0L else Qty.parse(qty)
    val sizesOk = !hasSizes || (sizeRows.isNotEmpty() && sizeRows.all {
        (it.qty.isBlank() || Qty.parse(it.qty) != null) && (it.price.isBlank() || money(it.price) != null)
    })
    val totalMilli = if (hasSizes) sizeRows.sumOf { Qty.parse(it.qty) ?: 0L } else (q ?: 0L)
    val stockWorth = (c ?: Money.ZERO).timesQty(totalMilli)
    val needsSource = stockWorth > Money.ZERO
    val valid = (!needsSource || paidFrom != null) && name.isNotBlank() && r != null && r > Money.ZERO && w != null && c != null && (hasSizes || (q != null && q >= 0)) && sizesOk

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Add item", "Ongeza bidhaa"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(tr("Item name", "Jina la bidhaa")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(category, { category = it }, label = { Text(tr("Category (optional)", "Aina (si lazima)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (categories.isNotEmpty()) PickField(
                    label = tr("Pick a category", "Chagua aina"),
                    options = categories.map { it to it },
                    selected = category.takeIf { it in categories },
                    onSelect = { category = it }
                )
                PickField(
                    label = tr("Sold by", "Inauzwa kwa"),
                    options = (allUnits + unit).distinct().map { it to it },
                    selected = unit,
                    onSelect = { unit = it }
                )
                com.example.businessos.ui.components.Button(onClick = { camera.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (photo == null) tr("Take a photo (optional)", "Piga picha (si lazima)") else tr("Photo taken. Tap to retake", "Picha imepigwa. Gusa kupiga tena"))
                }
                if (kind == com.example.businessos.util.BusinessKind.STALL) {
                    FilterChip(
                        selected = hasSizes, onClick = { hasSizes = !hasSizes },
                        label = { Text(tr("This item comes in sizes", "Bidhaa hii ina size")) }
                    )
                }
                NumberField(retail, { retail = it }, tr("Selling price (KES)", "Bei ya kuuza (KES)"))
                NumberField(wholesale, { wholesale = it }, tr("Wholesale price (KES), optional", "Bei ya jumla (KES), si lazima"))
                NumberField(cost, { cost = it }, tr("Buying price (KES), optional", "Bei ya kununua (KES), si lazima"))
                if (hasSizes) SizesEditor(sizeRows) { sizeRows = it }
                else NumberField(qty, { qty = it }, tr("Stock you have now (decimals ok, e.g. 12.5)", "Akiba uliyonayo sasa (desimali sawa, mf. 12.5)"))
                NumberField(low, { low = it }, tr("Warn me when stock is at or below", "Nionye akiba ikiwa chini ya"))
                if (needsSource) {
                    Text(tr("Where did the money for this stock come from? (worth ${stockWorth.formatted})", "Pesa za akiba hii zilitoka wapi? (thamani ${stockWorth.formatted})"), color = TextSecondary)
                    com.example.businessos.ui.components.Choice(
                        "",
                        listOf(
                            "3010" to tr("It was already mine", "Ilikuwa yangu tayari"),
                            "1010" to tr("Paid cash", "Nililipa taslimu"),
                            "1020" to tr("Paid M-Pesa", "Nililipa M-Pesa"),
                            "1030" to tr("Paid bank", "Nililipa benki")
                        ),
                        paidFrom, { paidFrom = it }
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                viewModel.addItemToInventory(
                    name = name.trim(), retail = r!!,
                    wholesale = if (w!! > Money.ZERO) w else r,
                    stock = if (hasSizes) 0L else q!!, minStockLevel = Qty.parse(low) ?: 3000L, cost = c!!,
                    category = category.trim().ifBlank { null }, unit = unit,
                    sizes = if (hasSizes) sizeRows.map { SizeSpec(it.label, Qty.parse(it.qty) ?: 0L, if (it.price.isBlank()) null else money(it.price)?.cents) } else emptyList(),
                    paidFromCode = paidFrom ?: "3010",
                    onItemCreated = { newItem ->
                        photo?.let { com.example.businessos.ui.components.StockImageStorage.saveCustomImage(context, newItem.id, it) }
                    }
                )
                onClose()
            }) { Text(tr("Save", "Hifadhi")) }
        }
    )
}

@Composable
private fun BuyStockForm(item: ItemEntity, sizes: List<ItemSizeEntity>, viewModel: PosViewModel, onClose: () -> Unit) {
    var qty by remember { mutableStateOf("") }
    var pickedSize by remember { mutableStateOf<String?>(null) }
    var newSize by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf(Money(item.costPriceCents).let { if (it > Money.ZERO) it.toFormattedDouble() else "" }) }
    var payCode by remember { mutableStateOf("1010") }
    val accounts by viewModel.accounts.collectAsState()
    var hideLen by remember { mutableStateOf("") }
    var hideWid by remember { mutableStateOf("") }
    var hidePcs by remember { mutableStateOf("1") }
    var totalPaid by remember { mutableStateOf("") }
    val suppliers by viewModel.suppliers.collectAsState()
    var supplierId by remember { mutableStateOf<String?>(null) }
    var newSupplier by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("BUYGOODS") }
    var showNewSupplier by remember { mutableStateOf(false) }
    val error by viewModel.errorMessage.collectAsState()
    val q = Qty.parse(qty)
    val c = money(cost)
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Buy stock: ${item.name}", "Nunua akiba: ${item.name}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${tr("In stock now", "Akiba sasa")}: ${Qty.format(item.stockQty)} ${item.unit}", color = TextMuted)
                if (sizes.isNotEmpty()) {
                    SizeField(
                        label = tr("Size bought (pick, or type a new size)", "Size uliyonunua (chagua, au andika mpya)"),
                        existing = sizes.map { it.label },
                        value = pickedSize ?: "",
                        onChange = { pickedSize = it.ifBlank { null } }
                    )
                }
                if (item.unit == "sq ft") {
                    Text(tr("Hide size: length x width in feet", "Ukubwa wa ngozi: urefu x upana kwa futi"), color = TextSecondary)
                    fun refill(l: String, w: String, p: String) {
                        val v = (l.toDoubleOrNull() ?: 0.0) * (w.toDoubleOrNull() ?: 0.0) * (p.toDoubleOrNull() ?: 1.0)
                        if (v > 0) qty = Qty.format(Math.round(v * 1000))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hideLen, { hideLen = it; refill(it, hideWid, hidePcs) }, label = { Text(tr("Length", "Urefu")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(hideWid, { hideWid = it; refill(hideLen, it, hidePcs) }, label = { Text(tr("Width", "Upana")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(hidePcs, { hidePcs = it; refill(hideLen, hideWid, it) }, label = { Text(tr("Pieces", "Vipande")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.8f))
                    }
                    Text(tr("Different hides can be different sizes: buy them one at a time, or change the pieces.", "Ngozi zinaweza kuwa za ukubwa tofauti: nunua moja moja."), color = TextMuted)
                }
                NumberField(qty, { qty = it }, tr("How many did you buy (decimals ok)", "Umenunua kiasi gani (desimali sawa)"))
                if (item.unit == "sq ft") {
                    NumberField(totalPaid, {
                        totalPaid = it
                        val t = it.toDoubleOrNull(); val u = (Qty.parse(qty) ?: 0L) / 1000.0
                        if (t != null && u > 0) cost = String.format(java.util.Locale.US, "%.2f", t / u)
                    }, tr("Total I paid for this (KES), optional", "Jumla niliyolipa (KES), si lazima"))
                }
                NumberField(cost, { cost = it }, tr("Buying price per ${item.unit} (KES)", "Bei ya kununua kwa ${item.unit} (KES)"))
                if (q != null && q > 0 && c != null && item.stockQty > 0 && item.costPriceCents > 0) {
                    val avg = (item.costPriceCents * item.stockQty + c.cents * q + (item.stockQty + q) / 2) / (item.stockQty + q)
                    Text(tr("New average cost: ${Money(avg).formatted} per ${item.unit}", "Gharama mpya ya wastani: ${Money(avg).formatted} kwa ${item.unit}"), color = TextMuted)
                }
                com.example.businessos.ui.components.PayAccountPicker(
                    tr("How did you pay?", "Ulilipa vipi?"),
                    com.example.businessos.ui.accounting.payChoicesFor(accounts) + ("CREDIT" to tr("On credit", "Deni")), payCode, { payCode = it }, channel, { channel = it }
                )
                if (payCode == "CREDIT") {
                    if (suppliers.isNotEmpty()) {
                        PickField(
                            label = tr("Supplier you owe", "Msambazaji unayemdai"),
                            options = suppliers.map { it.id to it.name },
                            selected = supplierId,
                            onSelect = { supplierId = it; newSupplier = "" }
                        )
                    }
                    androidx.compose.material3.OutlinedButton(onClick = { showNewSupplier = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("+ New supplier", "+ Msambazaji mpya")) }
                    if (showNewSupplier) com.example.businessos.ui.components.PartyForm(supplier = true, onDismiss = { showNewSupplier = false }, onSave = { n, ph, t -> viewModel.createSupplierQuick(n, ph, t) { supplierId = it.id; newSupplier = "" }; showNewSupplier = false })
                }
                error?.let { Text(it, color = com.example.businessos.ui.theme.StatusRed) }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } },
        confirmButton = {
            TextButton(enabled = q != null && q > 0 && c != null && (sizes.isEmpty() || !pickedSize.isNullOrBlank()) &&
                (payCode != "CREDIT" || supplierId != null || newSupplier.isNotBlank()), onClick = {
                val method = when (payCode) {
                    "1010" -> PaymentMethod.CASH
                    "1020" -> PaymentMethod.MPESA
                    "CREDIT" -> PaymentMethod.CREDIT
                    else -> PaymentMethod.BANK
                }
                // The form stays open until the save works, so an error is never lost.
                viewModel.receiveStock(
                    item.id, q!!, c!!, method, sizeLabel = pickedSize, paidFromCode = payCode.takeIf { it != "CREDIT" },
                    supplierId = supplierId, newSupplierName = newSupplier.ifBlank { null },
                    note = com.example.businessos.ui.components.withChannel("", payCode, channel)
                ) { onClose() }
            }) { Text(tr("Save", "Hifadhi")) }
        }
    )
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, decimal: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}


private data class PLine(val itemId: String? = null, val size: String = "", val qty: String = "", val cost: String = "")

/** The page behind the "New purchase" tile on the home screen. */
@Composable
fun PurchaseScreen(viewModel: PosViewModel, onBack: () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
    NewPurchaseForm(viewModel, onBack)
}

/** Buy several items from one supplier in one go. Transport and other extras are added to the cost of the goods. */
@Composable
fun NewPurchaseForm(viewModel: PosViewModel, onClose: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizesByItem by viewModel.itemSizes.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val suppliers by viewModel.suppliers.collectAsState()
    val error by viewModel.errorMessage.collectAsState()
    val lines = remember { androidx.compose.runtime.mutableStateListOf(PLine()) }
    var payCode by remember { mutableStateOf("1010") }
    var supplierId by remember { mutableStateOf<String?>(null) }
    var newSupplier by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("BUYGOODS") }
    var showNewSupplier by remember { mutableStateOf(false) }
    var extra by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var scanned by remember { mutableStateOf<List<com.example.businessos.util.ScannedLine>>(emptyList()) }
    var creatingName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.clearMessages() }
    // After a missing item is created, pick up the scanned lines that now match it.
    LaunchedEffect(items) {
        if (scanned.any { it.item == null }) {
            val again = com.example.businessos.util.ListScanner.match(scanned.map { it.text }, items, sizesByItem)
            val fresh = again.filterIndexed { i, r -> r.item != null && scanned[i].item == null }
            if (fresh.isNotEmpty()) {
                if (lines.size == 1 && lines[0].itemId == null) lines.clear()
                lines.addAll(fresh.map { r -> PLine(itemId = r.item!!.id, size = r.size, cost = if (r.item.costPriceCents > 0L) Money(r.item.costPriceCents).toFormattedDouble() else "") })
            }
            scanned = again
        }
    }

    fun parsed(l: PLine): PurchaseLineParsed? {
        val item = items.firstOrNull { it.id == l.itemId } ?: return null
        val q = Qty.parse(l.qty) ?: return null
        val c = money(l.cost) ?: return null
        if (q <= 0L) return null
        return PurchaseLineParsed(item, q, c)
    }
    val extraMoney = money(extra)
    val allOk = lines.isNotEmpty() && extraMoney != null && lines.all { l ->
        parsed(l) != null && (sizesByItem[l.itemId].orEmpty().isEmpty() || l.size.isNotBlank())
    } && (payCode != "CREDIT" || supplierId != null || newSupplier.isNotBlank())
    val itemsTotal = lines.sumOf { l -> parsed(l)?.let { it.cost.timesQty(it.qty).cents } ?: 0L }
    val total = itemsTotal + (extraMoney?.cents ?: 0L)

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("New purchase", "Ununuzi mpya"), fontWeight = FontWeight.Bold) },
        confirmButton = {
            TextButton(enabled = allOk, onClick = {
                val method = when (payCode) {
                    "1010" -> PaymentMethod.CASH
                    "1020" -> PaymentMethod.MPESA
                    "CREDIT" -> PaymentMethod.CREDIT
                    else -> PaymentMethod.BANK
                }
                viewModel.receivePurchase(
                    lines.mapNotNull { l -> parsed(l)?.let { com.example.businessos.data.model.PurchaseLine(it.item.id, it.qty, it.cost, l.size.ifBlank { null }) } },
                    method, payCode.takeIf { it != "CREDIT" }, supplierId, newSupplier.ifBlank { null },
                    extraMoney ?: Money.ZERO, com.example.businessos.ui.components.withChannel(note, payCode, channel)
                ) { onClose() }
            }) { Text(tr("Save", "Hifadhi")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                error?.let { Text(it, color = StatusRed) }
                com.example.businessos.ui.components.ScanListButtons(items, sizesByItem, onScanned = { res ->
                    scanned = res
                    val found = res.filter { it.item != null }.map { r ->
                        PLine(itemId = r.item!!.id, size = r.size, cost = if (r.item.costPriceCents > 0L) Money(r.item.costPriceCents).toFormattedDouble() else "")
                    }
                    if (found.isNotEmpty()) {
                        if (lines.size == 1 && lines[0].itemId == null) lines.clear()
                        lines.addAll(found)
                    }
                })
                com.example.businessos.ui.components.UnmatchedNote(scanned) { creatingName = it }
                creatingName?.let { n -> AddItemForm(viewModel, initialName = n) { creatingName = null } }
                lines.forEachIndexed { i, l ->
                    val sizes = sizesByItem[l.itemId].orEmpty()
                    val item = items.firstOrNull { it.id == l.itemId }
                    com.example.businessos.ui.components.Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PickField(
                                label = tr("Item ${i + 1}", "Bidhaa ${i + 1}"),
                                options = items.map { it.id to it.name },
                                selected = l.itemId,
                                onSelect = { id ->
                                    val it = items.first { x -> x.id == id }
                                    lines[i] = l.copy(itemId = id, size = "", cost = if (it.costPriceCents > 0L) Money(it.costPriceCents).toFormattedDouble() else l.cost)
                                }
                            )
                            if (sizes.isNotEmpty()) {
                                SizeField(
                                    label = tr("Size (pick, or type a new size)", "Size (chagua, au andika mpya)"),
                                    existing = sizes.map { it.label }, value = l.size,
                                    onChange = { lines[i] = l.copy(size = it) }
                                )
                            }
                            NumberField(l.qty, { lines[i] = l.copy(qty = it) }, tr("How many${item?.let { " (${it.unit})" } ?: ""}", "Kiasi${item?.let { " (${it.unit})" } ?: ""}"))
                            NumberField(l.cost, { lines[i] = l.copy(cost = it) }, tr("Buying price each (KES)", "Bei ya kununua kila moja (KES)"))
                            parsed(l)?.let { Text("${tr("Line total", "Jumla")}: ${it.cost.timesQty(it.qty).formatted}", color = TextMuted) }
                            if (lines.size > 1) TextButton(onClick = { lines.removeAt(i) }) { Text(tr("Remove this item", "Ondoa bidhaa hii")) }
                        }
                    }
                }
                com.example.businessos.ui.components.Button(onClick = { lines.add(PLine()) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Add another item", "Ongeza bidhaa nyingine"))
                }
                NumberField(extra, { extra = it }, tr("Transport or other extra cost (KES), optional", "Usafiri au gharama nyingine (KES), si lazima"))
                if ((extraMoney?.cents ?: 0L) > 0L) {
                    Text(tr("The extra cost is shared across the items, so each item's cost is the true cost to you.", "Gharama ya ziada inagawanywa kwa bidhaa, ili gharama ya kila moja iwe kamili."), color = TextMuted)
                }
                com.example.businessos.ui.components.PayAccountPicker(
                    tr("How did you pay?", "Ulilipa vipi?"),
                    com.example.businessos.ui.accounting.payChoicesFor(accounts) + ("CREDIT" to tr("On credit", "Deni")), payCode, { payCode = it }, channel, { channel = it }
                )
                if (payCode == "CREDIT") {
                    if (suppliers.isNotEmpty()) PickField(
                        label = tr("Supplier you owe", "Msambazaji unayemdai"),
                        options = suppliers.map { it.id to it.name }, selected = supplierId,
                        onSelect = { supplierId = it; newSupplier = "" }
                    )
                    androidx.compose.material3.OutlinedButton(onClick = { showNewSupplier = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("+ New supplier", "+ Msambazaji mpya")) }
                    if (showNewSupplier) com.example.businessos.ui.components.PartyForm(supplier = true, onDismiss = { showNewSupplier = false }, onSave = { n, ph, t -> viewModel.createSupplierQuick(n, ph, t) { supplierId = it.id; newSupplier = "" }; showNewSupplier = false })
                }
                OutlinedTextField(note, { note = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Note (optional)", "Maelezo (si lazima)")) })
                Text("${tr("Total to pay", "Jumla ya kulipa")}: ${Money(total).formatted}", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        }
    )
}

private class PurchaseLineParsed(val item: ItemEntity, val qty: Long, val cost: Money)
