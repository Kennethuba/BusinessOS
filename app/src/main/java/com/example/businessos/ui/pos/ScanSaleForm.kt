package com.example.businessos.ui.pos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.model.Qty
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.components.ScanListButtons
import com.example.businessos.ui.components.UnmatchedNote
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.util.AppLanguageManager.tr
import com.example.businessos.util.ScannedLine

private class SaleScanRow(var itemId: String?, size: String, qty: String = "") {
    var size by mutableStateOf(size)
    var qty by mutableStateOf(qty)
    var picked by mutableStateOf(itemId)
}

/** Photograph a list, then type only the quantity for each line the app found. Lines go into the current sale. */
@Composable
fun ScanSaleForm(viewModel: PosViewModel, onClose: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizesByItem by viewModel.itemSizes.collectAsState()
    val rows = remember { mutableStateListOf<SaleScanRow>() }
    var scanned by remember { mutableStateOf<List<ScannedLine>>(emptyList()) }
    var creatingName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items) {
        if (scanned.any { it.item == null }) {
            val again = com.example.businessos.util.ListScanner.match(scanned.map { it.text }, items, sizesByItem)
            again.forEachIndexed { i, r -> if (r.item != null && scanned[i].item == null) rows.add(SaleScanRow(r.item.id, r.size)) }
            scanned = again
        }
    }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Scan a list for a sale", "Piga picha orodha ya mauzo"), fontWeight = FontWeight.Bold) },
        confirmButton = {
            TextButton(
                enabled = rows.any { r -> r.picked != null && (Qty.parse(r.qty) ?: 0L) > 0L },
                onClick = {
                    rows.forEach { r ->
                        val item = items.firstOrNull { it.id == r.picked } ?: return@forEach
                        val q = Qty.parse(r.qty) ?: return@forEach
                        if (q <= 0L) return@forEach
                        val size = sizesByItem[item.id].orEmpty().firstOrNull { it.label == r.size }
                        viewModel.addToCart(item, size, q)
                    }
                    onClose()
                }
            ) { Text(tr("Add to sale", "Ongeza kwenye mauzo")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScanListButtons(items, sizesByItem, onScanned = { res ->
                    scanned = res
                    rows.clear()
                    res.filter { it.item != null }.forEach { rows.add(SaleScanRow(it.item!!.id, it.size)) }
                })
                UnmatchedNote(scanned) { creatingName = it }
                creatingName?.let { n -> AddItemForm(viewModel, initialName = n) { creatingName = null } }
                if (rows.isEmpty()) Text(tr("Take a photo of the list. The names and sizes come from your stock; you only type how many.", "Piga picha orodha. Majina na size zinatoka kwenye akiba yako; wewe andika kiasi tu."), color = TextMuted)
                rows.forEachIndexed { i, r ->
                    val item = items.firstOrNull { it.id == r.picked }
                    val sizes = sizesByItem[r.picked].orEmpty()
                    com.example.businessos.ui.components.Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PickField(tr("Item", "Bidhaa"), items.map { it.id to it.name }, r.picked, { r.picked = it; r.size = "" })
                            if (sizes.isNotEmpty()) PickField(tr("Size", "Size"), sizes.map { it.label to it.label }, r.size.ifBlank { null }, { r.size = it })
                            OutlinedTextField(
                                value = r.qty, onValueChange = { r.qty = it }, singleLine = true,
                                label = { Text(tr("How many${item?.let { " (${it.unit})" } ?: ""}", "Kiasi${item?.let { " (${it.unit})" } ?: ""}")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(onClick = { rows.removeAt(i) }) { Text(tr("Remove", "Ondoa")) }
                        }
                    }
                }
            }
        }
    )
}
