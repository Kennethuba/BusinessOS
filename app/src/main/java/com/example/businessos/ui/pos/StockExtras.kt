package com.example.businessos.ui.pos

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.model.MakeLine
import com.example.businessos.data.model.Qty
import com.example.businessos.data.repository.ReorderLine
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

@Composable
private fun Amount(value: String, onChange: (String) -> Unit, label: String) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
)

/** Turn a big pack into the small pieces it is sold as, for example a 5 litre into cups. The cost carries across. */
@Composable
fun OpenPackForm(viewModel: PosViewModel, onClose: () -> Unit) {
    val items by viewModel.items.collectAsState()
    val sizes by viewModel.itemSizes.collectAsState()
    var from by remember { mutableStateOf<String?>(null) }
    var packs by remember { mutableStateOf("1") }
    var into by remember { mutableStateOf<String?>(null) }
    var pieces by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val plain = items.filter { sizes[it.id].isNullOrEmpty() }
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Open a pack", "Fungua pakiti"), fontWeight = FontWeight.Bold) },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val f = from
                val i = into
                val used = Qty.parse(packs) ?: 0L
                val made = Qty.parse(pieces) ?: 0L
                if (f == null || i == null || f == i || used <= 0 || made <= 0) {
                    error = tr("Choose two different items and both quantities", "Chagua bidhaa mbili tofauti na idadi zote")
                    return@TextButton
                }
                saving = true
                viewModel.makeStock(i, null, made, listOf(MakeLine(f, null, used)), emptyList(), emptyList(), "1010", "Opened pack", onClose) { saving = false; error = it }
            }) { Text(tr("Save", "Hifadhi")) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                error?.let { Text(it, color = StatusRed, fontWeight = FontWeight.Bold) }
                Text(tr("Add the small item first (for example \"Soap cup\"), with its selling price.", "Ongeza kwanza bidhaa ndogo, na bei yake."), color = TextSecondary)
                PickField(tr("Pack to open", "Pakiti ya kufungua"), plain.map { it.id to "${it.name} (${Qty.format(it.stockQty)} ${it.unit})" }, from, { from = it })
                Amount(packs, { packs = it }, tr("How many packs opened", "Pakiti ngapi"))
                PickField(tr("Sold afterwards as", "Inauzwa baadaye kama"), plain.filter { it.id != from }.map { it.id to it.name }, into, { into = it })
                Amount(pieces, { pieces = it }, tr("How many pieces came out", "Vipande vingapi vimetoka"))
            }
        }
    )
}

/** What to order, worked out from what has been selling. */
@Composable
fun ReorderForm(viewModel: PosViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var days by remember { mutableStateOf("30") }
    var lines by remember { mutableStateOf<List<ReorderLine>?>(null) }
    val n = days.toIntOrNull()?.takeIf { it in 1..365 }
    LaunchedEffect(n) { if (n != null) lines = viewModel.reorderList(n) }
    val text = lines.orEmpty().joinToString("\n") { "${it.name}: ${Qty.format(it.order)} ${it.unit}" }
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Reorder list", "Orodha ya kuagiza"), fontWeight = FontWeight.Bold) },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Close", "Funga")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Amount(days, { days = it.filter { c -> c.isDigit() }.take(3) }, tr("The order should last how many days?", "Agizo lidumu siku ngapi?"))
                val list = lines
                if (list != null && list.isEmpty()) Text(tr("Nothing needs ordering for that many days.", "Hakuna cha kuagiza."), color = TextSecondary)
                list.orEmpty().forEach {
                    Column {
                        Text("${it.name}: ${Qty.format(it.order)} ${it.unit}", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("${tr("You have", "Unayo")} ${Qty.format(it.stock)}", color = TextSecondary)
                    }
                }
                if (text.isNotBlank()) Button(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, modifier = Modifier.fillMaxWidth()) { Text(tr("Send the list", "Tuma orodha")) }
            }
        }
    )
}
