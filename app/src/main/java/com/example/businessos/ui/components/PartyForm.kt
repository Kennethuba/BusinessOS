package com.example.businessos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PartyTerms
import com.example.businessos.ui.pos.PickField
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextOnAccent
import com.example.businessos.ui.theme.AmberAccent
import com.example.businessos.ui.util.AppLanguageManager.tr

val KenyanBanks = listOf(
    "Absa Bank Kenya", "Access Bank Kenya", "Bank of Africa Kenya", "Bank of Baroda Kenya", "Bank of India Kenya",
    "Citibank Kenya", "Consolidated Bank", "Co-operative Bank", "Credit Bank", "Development Bank of Kenya",
    "Diamond Trust Bank", "DIB Bank Kenya", "Ecobank Kenya", "Equity Bank", "Family Bank", "First Community Bank",
    "Guaranty Trust Bank Kenya", "Guardian Bank", "Gulf African Bank", "HFC Bank", "I&M Bank", "Kenya Commercial Bank (KCB)",
    "Kingdom Bank", "M-Oriental Bank", "Middle East Bank Kenya", "NCBA Bank", "Paramount Bank", "Prime Bank",
    "SBM Bank Kenya", "Sidian Bank", "Spire Bank", "Stanbic Bank Kenya", "Standard Chartered Kenya", "UBA Kenya",
    "Victoria Commercial Bank", "Other bank"
)

/** The ways a person can be paid. */
fun payMethodOptions(): List<Pair<String, String>> = listOf(
    "" to tr("Not set", "Haijawekwa"),
    "CASH" to tr("Cash", "Taslimu"),
    "MPESA_PAYBILL" to tr("M-Pesa Paybill", "M-Pesa Paybill"),
    "MPESA_TILL" to tr("M-Pesa Buy Goods (till)", "M-Pesa Buy Goods (till)"),
    "MPESA_SEND" to tr("M-Pesa Send money / Pochi la Biashara", "M-Pesa Tuma pesa / Pochi la Biashara"),
    "BANK" to tr("Bank account", "Akaunti ya benki")
)

fun payMethodName(code: String): String = payMethodOptions().firstOrNull { it.first == code }?.second ?: ""

/** Everything typed into the contact and credit part of a customer or supplier form. */
class PartyTermsState(t: PartyTerms = PartyTerms()) {
    var email by mutableStateOf(t.email)
    var method by mutableStateOf(t.payMethod)
    var bank by mutableStateOf(t.payBank)
    var number by mutableStateOf(t.payNumber)
    var account by mutableStateOf(t.payAccount)
    var days by mutableStateOf(if (t.creditDays > 0) t.creditDays.toString() else "")
    var limit by mutableStateOf(if (t.creditLimit > Money.ZERO) t.creditLimit.toFormattedDouble() else "")

    fun toTerms() = PartyTerms(
        email = email.trim(), payMethod = method,
        payBank = if (method == "BANK") bank else "", payNumber = if (method.isBlank() || method == "CASH") "" else number.trim(),
        payAccount = if (method == "MPESA_PAYBILL" || method == "BANK") account.trim() else "",
        creditDays = days.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0,
        creditLimit = Money.parseOrZero(limit)
    )

    val valid: Boolean get() = days.isBlank() || days.trim().toIntOrNull() != null
}

/** Email, preferred way of paying, and credit days and limit. [paying] is true for a supplier (we pay them). */
@Composable
fun PartyTermsFields(state: PartyTermsState, paying: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = state.email, onValueChange = { state.email = it }, singleLine = true,
            label = { Text(tr("Email (optional)", "Barua pepe (si lazima)")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth()
        )
        PickField(
            label = if (paying) tr("How we pay them", "Tunavyowalipa") else tr("How they pay us", "Wanavyotulipa"),
            options = payMethodOptions(), selected = state.method, onSelect = { state.method = it }
        )
        when (state.method) {
            "MPESA_PAYBILL" -> {
                OutlinedTextField(value = state.number, onValueChange = { state.number = it }, singleLine = true, label = { Text(tr("Paybill number", "Nambari ya Paybill")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = state.account, onValueChange = { state.account = it }, singleLine = true, label = { Text(tr("Account number or name", "Nambari au jina la akaunti")) }, modifier = Modifier.fillMaxWidth())
            }
            "MPESA_TILL" -> OutlinedTextField(value = state.number, onValueChange = { state.number = it }, singleLine = true, label = { Text(tr("Till number", "Nambari ya till")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            "MPESA_SEND" -> OutlinedTextField(value = state.number, onValueChange = { state.number = it }, singleLine = true, label = { Text(tr("Phone number (Send money or Pochi la Biashara)", "Nambari ya simu (Tuma pesa au Pochi la Biashara)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            "BANK" -> {
                PickField(label = tr("Bank", "Benki"), options = KenyanBanks.map { it to it }, selected = state.bank.ifBlank { null }, onSelect = { state.bank = it })
                OutlinedTextField(value = state.number, onValueChange = { state.number = it }, singleLine = true, label = { Text(tr("Bank account number", "Nambari ya akaunti")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = state.account, onValueChange = { state.account = it }, singleLine = true, label = { Text(tr("Account name (optional)", "Jina la akaunti (si lazima)")) }, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = state.days, onValueChange = { state.days = it.filter { c -> c.isDigit() }.take(3) }, singleLine = true,
                label = { Text(tr("Credit days", "Siku za deni")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.limit, onValueChange = { state.limit = it }, singleLine = true,
                label = { Text(tr("Credit limit (KSh)", "Kikomo cha deni (KSh)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
            )
        }
        Text(
            if (paying) tr("Credit days: how long they give you to pay. Limit: the most you can owe them. Leave empty for none.", "Siku za deni: muda wanaokupa kulipa. Kikomo: deni kubwa zaidi. Acha wazi kama hakuna.")
            else tr("Credit days: how long they have to pay. Limit: the most they can owe you. Leave empty for none.", "Siku za deni: muda wa kulipa. Kikomo: deni kubwa zaidi. Acha wazi kama hakuna."),
            color = TextMuted, fontSize = 12.sp
        )
    }
}

/** A full-screen form for a new customer or supplier: name, phone, then the contact and credit details. */
@Composable
fun PartyForm(
    supplier: Boolean,
    onDismiss: () -> Unit,
    initialName: String = "",
    initialPhone: String = "",
    initialTerms: PartyTerms? = null,
    termsOnly: Boolean = false,
    onSave: (name: String, phone: String, terms: PartyTerms) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    val terms = remember { PartyTermsState(initialTerms ?: PartyTerms()) }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialTerms != null) tr("Edit details", "Hariri maelezo") else if (supplier) tr("New supplier", "Msambazaji mpya") else tr("New customer", "Mteja mpya"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!termsOnly) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(if (supplier) tr("Supplier name", "Jina la msambazaji") else tr("Customer name", "Jina la mteja")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, singleLine = true, label = { Text(tr("Phone number", "Nambari ya simu")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                }
                PartyTermsFields(terms, paying = supplier)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && terms.valid,
                onClick = { onSave(name, phone, terms.toTerms()) },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = TextOnAccent)
            ) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Ghairi")) } }
    )
}

/** The three ways money moves through M-Pesa. */
fun mpesaChannelOptions(): List<Pair<String, String>> = listOf(
    "BUYGOODS" to tr("Buy Goods (till)", "Buy Goods (till)"),
    "PAYBILL" to tr("Paybill", "Paybill"),
    "SEND" to tr("Send money / Pochi la Biashara", "Tuma pesa / Pochi la Biashara")
)

fun mpesaChannelName(code: String): String = mpesaChannelOptions().firstOrNull { it.first == code }?.second ?: ""

/**
 * Where the money moved from or to: one dropdown of cash, M-Pesa and the banks. When M-Pesa is chosen a second dropdown
 * asks which kind of M-Pesa, so it is never a long list of tiles.
 */
@Composable
fun PayAccountPicker(
    label: String,
    options: List<Pair<String, String>>,
    code: String?,
    onCode: (String) -> Unit,
    channel: String?,
    onChannel: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PickField(label, options, code, onCode)
        if (code == "1020") PickField(tr("M-Pesa type", "Aina ya M-Pesa"), mpesaChannelOptions(), channel, onChannel)
    }
}

/** Adds which kind of M-Pesa was used to the note, when the money moved through M-Pesa. */
fun withChannel(note: String, code: String?, channel: String): String =
    if (code == "1020") listOf("M-Pesa " + mpesaChannelName(channel), note.trim()).filter { it.isNotBlank() }.joinToString(" - ") else note

/** One line saying how a customer or supplier likes to pay or be paid, or empty if not set. */
fun payHint(method: String, bank: String, number: String, account: String): String = when (method) {
    "CASH" -> tr("Cash", "Taslimu")
    "MPESA_PAYBILL" -> tr("Paybill $number, account $account", "Paybill $number, akaunti $account")
    "MPESA_TILL" -> tr("Buy Goods till $number", "Buy Goods till $number")
    "MPESA_SEND" -> tr("Send money to $number", "Tuma pesa kwa $number")
    "BANK" -> "$bank, ${tr("account", "akaunti")} $number"
    else -> ""
}
