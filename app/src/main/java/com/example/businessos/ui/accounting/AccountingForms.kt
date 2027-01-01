package com.example.businessos.ui.accounting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.composed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Card
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.local.entity.AccountEntity
import com.example.businessos.data.local.entity.ExpenseEntity
import com.example.businessos.data.local.entity.SaleEntity
import com.example.businessos.data.model.*
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.*
import com.example.businessos.ui.util.AppLanguageManager.tr
import com.example.businessos.ui.util.displayAccountName
import java.text.SimpleDateFormat
import java.util.*

/** Prefill for the expense and money-received forms, used when "Close the day" hands over. */
data class FormPrefill(val amount: String = "", val accountCode: String = "1010")

/** Cash, M-Pesa and every bank account the business has. */
fun payChoicesFor(accounts: List<AccountEntity>): List<Pair<String, String>> =
    listOf("1010" to tr("Cash", "Taslimu"), "1020" to "M-Pesa") +
        accounts.filter { it.category == AccountCategory.ASSET && it.code.length == 4 && it.code.toIntOrNull() in 1030..1099 }
            .sortedBy { it.code }.map { it.code to displayAccountName(it.name) }

private fun methodFor(code: String) = when (code) {
    "1020" -> PaymentMethod.MPESA
    "1030" -> PaymentMethod.BANK
    "2010" -> PaymentMethod.CREDIT
    else -> PaymentMethod.CASH
}

/** The expense types: every operating expense account except depreciation and cash shortages. */
fun expenseTypes(accounts: List<AccountEntity>): List<AccountEntity> =
    accounts.filter {
        it.category == AccountCategory.EXPENSE && it.subCategory == AccountSubCategory.OPERATING_EXPENSE &&
            it.code !in setOf("6060", "6190")
    }.sortedBy { it.code }

@Composable
fun AddExpenseForm(
    accounts: List<AccountEntity>,
    prefill: FormPrefill,
    onCreateType: (String, (AccountEntity) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    suppliers: List<com.example.businessos.data.local.entity.SupplierEntity> = emptyList(),
    onCreateSupplier: (String, String, com.example.businessos.data.model.PartyTerms, (com.example.businessos.data.local.entity.SupplierEntity) -> Unit) -> Unit = { _, _, _, _ -> },
    onConfirm: (categoryCode: String, title: String, amount: Money, method: PaymentMethod, note: String, paidFromCode: String, supplierId: String?, newSupplier: String?) -> Unit
) {
    var supplierId by remember { mutableStateOf<String?>(null) }
    var newSupplier by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("BUYGOODS") }
    var showNewSupplier by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf(prefill.amount) }
    var payCode by remember { mutableStateOf(prefill.accountCode) }
    var note by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var newType by remember { mutableStateOf("") }
    val types = expenseTypes(accounts)
    val money = Money.parseOrZero(amountStr)

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(tr("Add expense", "Rekodi matumizi"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(tr("What was it for", "Matumizi ya nini")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text(tr("Amount (KSh)", "Kiasi (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())

                Text(tr("Type of expense:", "Aina ya gharama:"), fontSize = 14.sp, color = TextSecondary)
                types.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { acc ->
                            FilterChip(selected = category == acc.code, onClick = { category = acc.code }, label = { Text(displayAccountName(acc.name), fontSize = 13.sp) })
                        }
                    }
                }
                FilterChip(selected = adding, onClick = { adding = !adding }, label = { Text(tr("+ New type", "+ Aina mpya")) })
                if (adding) {
                    OutlinedTextField(value = newType, onValueChange = { newType = it }, singleLine = true, label = { Text(tr("Name of the new type", "Jina la aina mpya")) }, modifier = Modifier.fillMaxWidth())
                    Button(enabled = newType.isNotBlank(), onClick = {
                        onCreateType(newType) { acc -> category = acc.code; adding = false; newType = "" }
                    }) { Text(tr("Add this type", "Ongeza aina hii")) }
                }

                com.example.businessos.ui.components.PayAccountPicker(
                    tr("Paid from", "Ulilipa kutoka"),
                    payChoicesFor(accounts) + ("2010" to tr("Pay later (bill)", "Lipa baadaye (deni)")), payCode, { payCode = it }, channel, { channel = it }
                )
                if (payCode == "2010") {
                    if (suppliers.isNotEmpty()) {
                        com.example.businessos.ui.pos.PickField(
                            label = tr("Who you owe", "Unayemdai"),
                            options = suppliers.map { it.id to it.name }, selected = supplierId,
                            onSelect = { supplierId = it; newSupplier = "" }
                        )
                    }
                    androidx.compose.material3.OutlinedButton(onClick = { showNewSupplier = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("+ New supplier", "+ Msambazaji mpya")) }
                    if (showNewSupplier) com.example.businessos.ui.components.PartyForm(supplier = true, onDismiss = { showNewSupplier = false }, onSave = { n, ph, t -> onCreateSupplier(n, ph, t) { supplierId = it.id; newSupplier = "" }; showNewSupplier = false })
                    Text(tr("It counts as an expense now. You pay it later from Accounts, Suppliers.", "Inahesabiwa kama gharama sasa. Utalipa baadaye kutoka Accounts, Suppliers."), color = TextMuted, fontSize = 12.sp)
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(tr("Note (optional)", "Maelezo (si lazima)")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && money > Money.ZERO && category != null &&
                    (payCode != "2010" || supplierId != null || newSupplier.isNotBlank()),
                onClick = { onConfirm(category!!, title, money, methodFor(payCode), com.example.businessos.ui.components.withChannel(note, payCode, channel), payCode, supplierId, newSupplier.ifBlank { null }) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Ghairi")) } }
    )
}

@Composable
fun ReceiveMoneyForm(
    accounts: List<AccountEntity>,
    prefill: FormPrefill,
    onDismiss: () -> Unit,
    onConfirm: (source: MoneyInSource, amount: Money, toCode: String, who: String, note: String) -> Unit
) {
    var source by remember { mutableStateOf<MoneyInSource?>(null) }
    var amountStr by remember { mutableStateOf(prefill.amount) }
    var toCode by remember { mutableStateOf(prefill.accountCode) }
    var channel by remember { mutableStateOf("BUYGOODS") }
    var who by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val money = Money.parseOrZero(amountStr)
    val sources = listOf(
        Triple(MoneyInSource.INCOME, tr("Income (not a sale in the app)", "Mapato (si mauzo ya programu)"), tr("Fees, commission, a payment for work, anything you earned.", "Ada, kamisheni, malipo ya kazi, chochote ulichopata.")),
        Triple(MoneyInSource.OWNER, tr("I added my own money", "Nimeweka pesa zangu"), tr("Not income. It is your money going into the business.", "Si mapato. Ni pesa zako zinaingia kwenye biashara.")),
        Triple(MoneyInSource.LOAN, tr("A loan I received", "Mkopo niliopokea"), tr("Not income. You will owe this money back.", "Si mapato. Utalazimika kurudisha."))
    )

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(tr("Receive money", "Pokea pesa"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text(tr("Amount (KSh)", "Kiasi (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Text(tr("What is this money?", "Pesa hii ni ya nini?"), fontSize = 14.sp, color = TextSecondary)
                sources.forEach { (s, label, help) ->
                    FilterChip(selected = source == s, onClick = { source = s }, label = { Text(label) })
                    if (source == s) Text(help, fontSize = 12.sp, color = TextMuted)
                }
                com.example.businessos.ui.components.PayAccountPicker(tr("It went into", "Imeingia kwenye"), payChoicesFor(accounts), toCode, { toCode = it }, channel, { channel = it })
                OutlinedTextField(value = who, onValueChange = { who = it }, singleLine = true, label = { Text(tr("From whom (optional)", "Kutoka kwa nani (si lazima)")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(tr("Note (optional)", "Maelezo (si lazima)")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = money > Money.ZERO && source != null,
                onClick = { onConfirm(source!!, money, toCode, who, com.example.businessos.ui.components.withChannel(note, toCode, channel)) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)
            ) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Ghairi")) } }
    )
}

/** Every payment in and out of one account, with where the money came from or went to. */
@Composable
fun AccountDetailForm(account: AccountEntity, rows: List<AccountActivityRow>, onDismiss: () -> Unit, periodLabel: String? = null, onOpenEntry: (String) -> Unit = {}) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val lead: (Boolean) -> String = { up ->
        when (account.category) {
            AccountCategory.ASSET -> if (up) tr("From", "Kutoka") else tr("To", "Kwenda")
            AccountCategory.EXPENSE -> if (up) tr("Paid from", "Imelipwa kutoka") else tr("Refunded to", "Imerudishwa kwa")
            AccountCategory.INCOME -> if (up) tr("Received into", "Imeingia kwenye") else tr("Returned from", "Imerudishwa kutoka")
            else -> tr("With", "Na")
        }
    }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(displayAccountName(account.name), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                periodLabel?.let { Text(tr("Showing: $it", "Inaonyesha: $it"), color = TextSecondary, fontSize = 13.sp) }
                Text(tr("Balance now", "Salio sasa"), color = TextSecondary, fontSize = 12.sp)
                Text(Money(account.balanceCents).formatted, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = TextPrimary)
                if (rows.isEmpty()) {
                    Text(tr("Nothing has moved in this account yet.", "Hakuna kilichoingia au kutoka kwenye akaunti hii bado."), color = TextMuted)
                }
                rows.take(300).forEach { r ->
                    val up = r.effect >= Money.ZERO
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenEntry(r.entryId) }, colors = CardDefaults.cardColors(containerColor = CardBackground), border = BorderStroke(1.dp, CardBorder), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sdf.format(Date(r.date)), color = TextMuted, fontSize = 12.sp)
                                Text(r.entryNumber, color = TextMuted, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(r.description, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (r.otherAccounts.isNotEmpty()) {
                                Text("${lead(up)}: ${r.otherAccounts.joinToString(", ") { displayAccountName(it) }}", color = TextSecondary, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    (if (up) "+ " else "- ") + Money(kotlin.math.abs(r.effect.cents)).formatted,
                                    color = if (up) StatusGreen else StatusRed, fontWeight = FontWeight.Bold
                                )
                                Text("${tr("Balance", "Salio")}: ${r.balanceAfter.formatted}", color = TextSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "Funga")) } }
    )
}

@Composable
fun DailyCashUpTab(
    sales: List<SaleEntity>,
    expenses: List<ExpenseEntity>,
    accounts: List<AccountEntity>,
    onAdjust: (accountCode: String, differenceCents: Long, extraAs: MoneyInSource?) -> Unit,
    onAddExpense: (FormPrefill) -> Unit,
    onReceiveMoney: (FormPrefill) -> Unit,
    pastCounts: List<com.example.businessos.data.local.entity.AuditLogEntity> = emptyList(),
    onSaveCount: (Money?, Money?) -> Unit = { _, _ -> }
) {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = cal.timeInMillis
    val todaySales = sales.filter { !it.isVoided && it.createdAt >= startOfToday }
    val todayExpenses = expenses.filter { !it.isVoided && it.createdAt >= startOfToday }
    val cashSales = Money(todaySales.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalCents })
    val mpesaSales = Money(todaySales.filter { it.paymentMethod == PaymentMethod.MPESA }.sumOf { it.totalCents })
    val cashSpent = Money(todayExpenses.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.amountCents })
    val mpesaSpent = Money(todayExpenses.filter { it.paymentMethod == PaymentMethod.MPESA }.sumOf { it.amountCents })

    // What the books say you should have: the real balance of each account, not just today.
    val booksCash = Money(accounts.firstOrNull { it.code == "1010" }?.balanceCents ?: 0L)
    val booksMpesa = Money(accounts.firstOrNull { it.code == "1020" }?.balanceCents ?: 0L)

    var cashStr by remember { mutableStateOf("") }
    var mpesaStr by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Triple<String, Long, MoneyInSource?>?>(null) }

    LazyColumnCompat {
        InfoCard(tr("Close the day", "Funga siku"), tr("Count what you really have and compare it with what the app says you should have.", "Hesabu ulichonacho kisha ulinganishe na kile programu inasema unapaswa kuwa nacho."))

        SectionCard(tr("1. What the app says", "1. Programu inasema nini")) {
            LineRow(tr("Cash sales today", "Mauzo ya taslimu leo"), cashSales.formatted, TextPrimary)
            LineRow(tr("Cash spent today", "Matumizi ya taslimu leo"), "- ${cashSpent.formatted}", StatusRed)
            LineRow(tr("M-Pesa sales today", "Mauzo ya M-Pesa leo"), mpesaSales.formatted, TextPrimary)
            LineRow(tr("M-Pesa spent today", "Matumizi ya M-Pesa leo"), "- ${mpesaSpent.formatted}", StatusRed)
            Spacer(Modifier.height(6.dp))
            LineRow(tr("Cash you should have", "Taslimu unayopaswa kuwa nayo"), booksCash.formatted, AmberAccent, bold = true)
            LineRow(tr("M-Pesa you should have", "M-Pesa unayopaswa kuwa nayo"), booksMpesa.formatted, TealAccent, bold = true)
            Text(
                tr("These totals include everything recorded so far, including money you started with.", "Jumla hizi zinajumuisha kila kitu kilichorekodiwa, pamoja na pesa ulizoanza nazo."),
                color = TextMuted, fontSize = 12.sp
            )
        }

        SectionCard(tr("2. What you have now", "2. Ulichonacho sasa")) {
            OutlinedTextField(value = cashStr, onValueChange = { cashStr = it }, label = { Text(tr("Cash you counted (KSh)", "Pesa taslimu ulizohesabu (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = mpesaStr, onValueChange = { mpesaStr = it }, label = { Text(tr("Real M-Pesa balance (KSh)", "Salio halisi la M-Pesa (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        }

        if (cashStr.isNotBlank()) {
            val diff = Money.parseOrZero(cashStr) - booksCash
            DifferenceCard("1010", tr("Cash", "Taslimu"), booksCash, Money.parseOrZero(cashStr), diff,
                onShortLoss = { confirm = Triple("1010", diff.cents, null) },
                onExtraAs = { confirm = Triple("1010", diff.cents, it) },
                onSpent = { onAddExpense(FormPrefill(Money(-diff.cents).toFormattedDouble(), "1010")) },
                onForgot = { onReceiveMoney(FormPrefill(diff.toFormattedDouble(), "1010")) })
        }
        if (mpesaStr.isNotBlank()) {
            val diff = Money.parseOrZero(mpesaStr) - booksMpesa
            DifferenceCard("1020", "M-Pesa", booksMpesa, Money.parseOrZero(mpesaStr), diff,
                onShortLoss = { confirm = Triple("1020", diff.cents, null) },
                onExtraAs = { confirm = Triple("1020", diff.cents, it) },
                onSpent = { onAddExpense(FormPrefill(Money(-diff.cents).toFormattedDouble(), "1020")) },
                onForgot = { onReceiveMoney(FormPrefill(diff.toFormattedDouble(), "1020")) })
        }
        if (cashStr.isNotBlank() || mpesaStr.isNotBlank()) {
            // Fix any difference first: the saved count records what the books say right now.
            com.example.businessos.ui.components.Button(
                onClick = { onSaveCount(cashStr.takeIf { it.isNotBlank() }?.let { Money.parseOrZero(it) }, mpesaStr.takeIf { it.isNotBlank() }?.let { Money.parseOrZero(it) }) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr("Save today's count", "Hifadhi hesabu ya leo")) }
        }
        if (pastCounts.isNotEmpty()) {
            SectionCard(tr("Saved counts", "Hesabu zilizohifadhiwa")) {
                pastCounts.forEach {
                    Text(java.text.SimpleDateFormat("EEE d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it.createdAt)), color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text(it.afterValue ?: "", color = TextMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    confirm?.let { (code, diffCents, extra) ->
        val name = if (code == "1010") tr("Cash", "Taslimu") else "M-Pesa"
        val amt = Money(kotlin.math.abs(diffCents)).formatted
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(tr("Make the books match?", "Vitabu vilingane?")) },
            text = {
                Text(
                    if (diffCents < 0) tr("$amt will be written off as lost money from $name. Your profit goes down by $amt.", "$amt itaandikwa kama pesa iliyopotea kutoka $name. Faida yako itapungua kwa $amt.")
                    else if (extra == MoneyInSource.INCOME) tr("$amt will be added to $name as other income. Your profit goes up by $amt.", "$amt itaongezwa kwenye $name kama mapato mengine. Faida yako itaongezeka kwa $amt.")
                    else tr("$amt will be added to $name as your own money or opening balance. Profit does not change.", "$amt itaongezwa kwenye $name kama pesa zako mwenyewe au salio la kuanzia. Faida haibadiliki.")
                )
            },
            confirmButton = { TextButton(onClick = { onAdjust(code, diffCents, extra); confirm = null }) { Text(tr("Yes, record it", "Ndiyo, rekodi")) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("Cancel", "Ghairi")) } }
        )
    }
}

@Composable
private fun LazyColumnCompat(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScrollCompat(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        content()
        Spacer(Modifier.height(72.dp))
    }
}

private fun Modifier.verticalScrollCompat(): Modifier = composed {
    this.then(Modifier.verticalScroll(rememberScrollState()))
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = DarkSurface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = StatusBlue, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            Text(body, fontSize = 14.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = CardBackground), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun LineRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = if (bold) color else TextSecondary, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DifferenceCard(
    code: String, name: String, books: Money, counted: Money, diff: Money,
    onShortLoss: () -> Unit, onExtraAs: (MoneyInSource) -> Unit, onSpent: () -> Unit, onForgot: () -> Unit
) {
    val matches = diff == Money.ZERO
    val short = diff < Money.ZERO
    val tone = if (matches) StatusGreen else if (short) StatusRed else AmberAccent
    Card(
        colors = CardDefaults.cardColors(containerColor = tone.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, tone), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (matches) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null, tint = tone)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (matches) tr("$name matches", "$name inalingana")
                    else if (short) tr("$name: ${Money(-diff.cents).formatted} is missing", "$name: ${Money(-diff.cents).formatted} inakosekana")
                    else tr("$name: ${diff.formatted} extra", "$name: ${diff.formatted} ya ziada"),
                    fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp
                )
            }
            if (!matches) {
                Text(tr("App says ${books.formatted}, you have ${counted.formatted}.", "Programu inasema ${books.formatted}, una ${counted.formatted}."), color = TextSecondary, fontSize = 13.sp)
                Text(tr("What happened? Pick one so the books are right:", "Nini kilitokea? Chagua moja ili vitabu viwe sahihi:"), color = TextSecondary, fontSize = 13.sp)
                if (short) {
                    OutlinedButton(onClick = onSpent, modifier = Modifier.fillMaxWidth()) { Text(tr("I spent it: add an expense", "Nilitumia: ongeza matumizi")) }
                    OutlinedButton(onClick = onShortLoss, modifier = Modifier.fillMaxWidth()) { Text(tr("I don't know: record it as lost", "Sijui: rekodi kama imepotea")) }
                } else {
                    OutlinedButton(onClick = onForgot, modifier = Modifier.fillMaxWidth()) { Text(tr("I forgot to record money I received", "Nilisahau kurekodi pesa niliyopokea")) }
                    OutlinedButton(onClick = { onExtraAs(MoneyInSource.OWNER) }, modifier = Modifier.fillMaxWidth()) { Text(tr("It is my own money / opening balance", "Ni pesa yangu / salio la kuanzia")) }
                    OutlinedButton(onClick = { onExtraAs(MoneyInSource.INCOME) }, modifier = Modifier.fillMaxWidth()) { Text(tr("It is other income", "Ni mapato mengine")) }
                }
            }
        }
    }
}


@Composable
fun AddBankForm(onDismiss: () -> Unit, onConfirm: (name: String, balance: Money) -> Unit) {
    var name by remember { mutableStateOf("") }
    var balance by remember { mutableStateOf("") }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(tr("Add a bank", "Ongeza benki"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(tr("Bank name (e.g. Equity, KCB)", "Jina la benki (mf. Equity, KCB)")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = balance, onValueChange = { balance = it }, singleLine = true, label = { Text(tr("Balance in the bank today (KSh)", "Salio la benki leo (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Text(tr("The balance counts as your own money put into the business. After this, you can choose this bank when you pay, receive or move money.", "Salio linahesabiwa kama pesa zako ulizoweka kwenye biashara. Baada ya hapo unaweza kuchagua benki hii unapolipa, kupokea au kuhamisha pesa."), color = TextMuted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name, Money.parseOrZero(balance)) }) { Text(tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Ghairi")) } }
    )
}


/** Pay money owed to a supplier. Stays open when the amount is refused. */
@Composable
fun PaySupplierForm(
    supplier: com.example.businessos.data.local.entity.SupplierEntity,
    accounts: List<com.example.businessos.data.local.entity.AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Money, paidFromCode: String, note: String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(when (supplier.payMethod) { "MPESA_PAYBILL", "MPESA_TILL", "MPESA_SEND" -> "1020"; else -> "1010" }) }
    var channel by remember { mutableStateOf(when (supplier.payMethod) { "MPESA_PAYBILL" -> "PAYBILL"; "MPESA_SEND" -> "SEND"; else -> "BUYGOODS" }) }
    val parsed = Money.parseOrZero(amount.replace(",", ""))
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(tr("Pay ${supplier.name}", "Lipa ${supplier.name}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it }, singleLine = true,
                    label = { Text(tr("Amount (KSh)", "Kiasi (KSh)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                Text(tr("You owe ${Money(supplier.balanceCents).formatted}", "Unamdai ${Money(supplier.balanceCents).formatted}"), color = TextMuted)
                TextButton(onClick = { amount = Money(supplier.balanceCents).toFormattedDouble() }) { Text(tr("Pay all", "Lipa yote")) }
                val hint = com.example.businessos.ui.components.payHint(supplier.payMethod, supplier.payBank, supplier.payNumber, supplier.payAccount)
                if (hint.isNotBlank()) Text(tr("They like to be paid: $hint", "Wanapenda kulipwa: $hint"), color = TextSecondary, fontSize = 14.sp)
                com.example.businessos.ui.components.PayAccountPicker(tr("Paid from", "Imelipwa kutoka"), payChoicesFor(accounts), from, { from = it }, channel, { channel = it })
            }
        },
        confirmButton = {
            Button(enabled = parsed > Money.ZERO, onClick = { onConfirm(parsed, from, com.example.businessos.ui.components.withChannel("", from, channel)) }) { Text(tr("Pay", "Lipa"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Ghairi")) } }
    )
}


/** One entry in full: what it is, who entered it and which accounts moved. */
@Composable
fun EntryDetailForm(detail: EntryDetail, canCancel: Boolean, onCancel: () -> Unit, onDismiss: () -> Unit) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(detail.number, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail.description, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                Text(sdf.format(Date(detail.date)), color = TextSecondary)
                Text(tr("Type: ${entryTypeName(detail.type.name)}", "Aina: ${entryTypeName(detail.type.name)}"), color = TextSecondary)
                Text(
                    if (detail.createdBy.isNotBlank()) tr("Entered by: ${detail.createdBy}", "Imeingizwa na: ${detail.createdBy}")
                    else tr("Entered by: not recorded", "Imeingizwa na: haijarekodiwa"),
                    color = TextSecondary
                )
                if (detail.isReversed) Text(tr("This entry was taken back.", "Muamala huu ulirudishwa."), color = StatusRed)
                Text(tr("Accounts that moved", "Akaunti zilizohusika"), fontWeight = FontWeight.Bold, color = TextSecondary)
                detail.lines.forEach { l ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(displayAccountName(l.accountName), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            if (l.debit > Money.ZERO) Text(tr("Money in / increase: ${l.debit.formatted}", "Imeongezeka: ${l.debit.formatted}"), color = StatusGreen)
                            if (l.credit > Money.ZERO) Text(tr("Money out / decrease: ${l.credit.formatted}", "Imepungua: ${l.credit.formatted}"), color = StatusRed)
                            if (l.note.isNotBlank()) Text(l.note, color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }
                Text(tr("Increase and decrease are the accounting terms: each entry moves the same amount both ways, which is why it always balances.", "Kila muamala unahamisha kiasi kilekile pande mbili, ndiyo maana unalingana."), color = TextMuted, fontSize = 12.sp)
                if (canCancel && !detail.isReversed) {
                    TextButton(onClick = onCancel) { Text(tr("Cancel this entry (it was a mistake)", "Futa muamala huu (ulikuwa kosa)")) }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "Funga")) } }
    )
}

/** Bills and payments with one supplier. */
@Composable
fun SupplierStatementForm(
    supplier: com.example.businessos.data.local.entity.SupplierEntity,
    rows: List<SupplierStatementRow>,
    onOpenEntry: (String) -> Unit,
    onPay: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: () -> Unit = {}
) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(supplier.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (supplier.phone.isNotBlank()) Text(supplier.phone, color = TextSecondary)
                TextButton(onClick = onEdit) { Text(tr("Edit details and terms", "Hariri maelezo")) }
                Text(tr("You owe", "Unadaiwa"), color = TextSecondary, fontSize = 12.sp)
                Text(Money(supplier.balanceCents).formatted, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = if (supplier.balanceCents > 0L) StatusRed else TextPrimary)
                if (supplier.balanceCents > 0L) Button(onClick = onPay, modifier = Modifier.fillMaxWidth()) { Text(tr("Pay this supplier", "Lipa msambazaji huyu")) }
                if (rows.isEmpty()) Text(tr("No bills or payments recorded yet. Bills bought on credit before this update show only in the balance above.", "Hakuna bili au malipo bado. Bili za deni za kabla ya sasisho hili zinaonekana kwenye salio tu."), color = TextMuted)
                rows.forEach { r ->
                    val bill = r.amountCents >= 0L
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenEntry(r.entryId) }) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sdf.format(Date(r.date)), color = TextMuted, fontSize = 12.sp)
                                Text(r.number, color = TextMuted, fontSize = 12.sp)
                            }
                            Text(r.description, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                (if (bill) tr("Bill: ", "Bili: ") else tr("Paid: ", "Imelipwa: ")) + Money(kotlin.math.abs(r.amountCents)).formatted,
                                color = if (bill) StatusRed else StatusGreen, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "Funga")) } }
    )
}

private fun entryTypeName(raw: String): String = raw.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() }
