package com.example.businessos.ui.accounting

import com.example.businessos.ui.pos.PickField
import com.example.businessos.ui.util.displayAccountName
import com.example.businessos.ui.util.prettyEnum
import com.example.businessos.ui.util.AppLanguageManager
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.DarkSurface
import com.example.businessos.ui.components.FullScreenForm
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Card
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.local.entity.*
import com.example.businessos.data.model.*
import com.example.businessos.ui.components.BusinessOsTopBar
import com.example.businessos.ui.components.WhatsAppHelper
import com.example.businessos.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountingScreen(
    viewModel: AccountingViewModel,
    onSwitchWorkspace: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val sales by viewModel.sales.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val invoices by viewModel.invoices.collectAsState()
    val suppliers by viewModel.suppliers.collectAsState()
    val journalEntries by viewModel.journalEntries.collectAsState()
    val userMessage by viewModel.userMessage.collectAsState()

    val pnlReport by viewModel.pnlReport.collectAsState()
    val balanceSheetReport by viewModel.balanceSheetReport.collectAsState()
    val trialBalanceReport by viewModel.trialBalanceReport.collectAsState()
    val arAgeingReport by viewModel.arAgeingReport.collectAsState()
    val apAgeingReport by viewModel.apAgeingReport.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    val tabTitles = listOf(com.example.businessos.ui.util.AppLanguageManager.tr("Cashbook","Daftari la pesa"), com.example.businessos.ui.util.AppLanguageManager.tr("Invoices","Ankara"), com.example.businessos.ui.util.AppLanguageManager.tr("Suppliers","Wasambazaji"), com.example.businessos.ui.util.AppLanguageManager.tr("Ledger","Leja"), com.example.businessos.ui.util.AppLanguageManager.tr("Reports","Ripoti"), com.example.businessos.ui.util.AppLanguageManager.tr("Close the day","Funga siku"))

    var expenseForm by remember { mutableStateOf<FormPrefill?>(null) }
    var showAddBank by remember { mutableStateOf(false) }
    var showFullReports by remember { mutableStateOf(false) }
    var payingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var receiveForm by remember { mutableStateOf<FormPrefill?>(null) }
    var detailAccount by remember { mutableStateOf<AccountEntity?>(null) }
    val activity by viewModel.activity.collectAsState()
    val period by viewModel.period.collectAsState()
    val cashbookTotals by viewModel.cashbook.collectAsState()
    val customerList by viewModel.customers.collectAsState()
    val entryDetail by viewModel.entryDetail.collectAsState()
    val statement by viewModel.statement.collectAsState()
    var statementSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var editingSupplier by remember { mutableStateOf<com.example.businessos.data.local.entity.SupplierEntity?>(null) }
    var detailPeriodLabel by remember { mutableStateOf<String?>(null) }
    var cancelEntryId by remember { mutableStateOf<String?>(null) }
    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var showAddSupplierDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var targetInvoiceForPayment by remember { mutableStateOf<InvoiceEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(DarkBackground)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = AppLanguageManager.tr("Back", "Rudi"), tint = TextPrimary)
                    }
                    BusinessOsTopBar(
                        title = com.example.businessos.ui.util.AppLanguageManager.tr("Accounts","Hesabu"),
                        businessName = uiState.businessName,
                        role = uiState.userRole,
                        onSwitchWorkspace = onSwitchWorkspace,
                        modifier = Modifier.weight(1f)
                    )
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = DarkSurface,
                    contentColor = AmberAccent,
                    edgePadding = 12.dp
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                selectedTab = index
                                if (index == 4) viewModel.refreshReports()
                            },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 14.sp
                                )
                            }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            when (selectedTab) {
                0 -> PlusMenuFab(listOf(
                    Triple(AppLanguageManager.tr("Receive money", "Pokea pesa"), StatusGreen) { receiveForm = FormPrefill() },
                    Triple(AppLanguageManager.tr("Add expense", "Rekodi matumizi"), Color(0xFFEF4444)) { expenseForm = FormPrefill() }
                ))
                1 -> {
                    ExtendedFloatingActionButton(
                        onClick = { showCreateInvoiceDialog = true },
                        containerColor = AmberAccent,
                        contentColor = TextOnAccent,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(AppLanguageManager.tr("New invoice", "Ankara mpya"), fontWeight = FontWeight.Bold) }
                    )
                }
                2 -> {
                    ExtendedFloatingActionButton(
                        onClick = { showAddSupplierDialog = true },
                        containerColor = AmberAccent,
                        contentColor = TextOnAccent,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(AppLanguageManager.tr("New supplier", "Msambazaji mpya"), fontWeight = FontWeight.Bold) }
                    )
                }
                3 -> PlusMenuFab(listOf(
                    Triple(AppLanguageManager.tr("Add bank", "Ongeza benki"), AmberAccent) { showAddBank = true },
                    Triple(AppLanguageManager.tr("Move money", "Hamisha pesa"), TealAccent) { showTransferDialog = true }
                ))
                else -> {}
            }
        },
        containerColor = DarkBackground
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> CashbookTab(
                    uiState = uiState,
                    accounts = accounts,
                    onOpenAccount = { detailPeriodLabel = null; detailAccount = it; viewModel.loadActivity(it.id) },
                    period = period, onPeriod = { viewModel.setPeriod(it) },
                    cashbook = cashbookTotals, pnl = pnlReport, suppliers = suppliers,
                    onDeleteExpense = { viewModel.deleteExpense(it) }
                )
                1 -> InvoicesTab(
                    invoices = invoices,
                    onPayInvoice = { targetInvoiceForPayment = it }
                )
                2 -> SuppliersTab(
                    suppliers = suppliers,
                    onPay = { payingSupplier = it },
                    onOpen = { statementSupplier = it; viewModel.loadStatement(it.id) }
                )
                3 -> GeneralLedgerTab(
                    accounts = accounts,
                    journalEntries = journalEntries,
                    onOpenAccount = { detailPeriodLabel = null; detailAccount = it; viewModel.loadActivity(it.id) },
                    onOpenEntry = { viewModel.openEntry(it) },
                    onTakeBack = { cancelEntryId = it }
                )
                4 -> ReportsTab(
                    pnl = pnlReport,
                    balanceSheet = balanceSheetReport,
                    trialBalance = trialBalanceReport,
                    arAgeing = arAgeingReport,
                    apAgeing = apAgeingReport,
                    onRefresh = { viewModel.refreshReports() },
                    period = period,
                    onPeriod = { viewModel.setPeriod(it) },
                    onOpenAccountCode = { code ->
                        accounts.firstOrNull { it.code == code }?.let { acc ->
                            detailPeriodLabel = periodName(period)
                            detailAccount = acc
                            viewModel.loadActivity(acc.id, com.example.businessos.util.Periods.start(period), com.example.businessos.util.Periods.end(period))
                        }
                    },
                    onOpenFull = { showFullReports = true }
                )
                5 -> DailyCashUpTab(
                    sales = sales,
                    expenses = expenses,
                    accounts = accounts,
                    onAdjust = { code, diff, extra -> viewModel.adjustCount(code, diff, extra) },
                    onAddExpense = { expenseForm = it },
                    onReceiveMoney = { receiveForm = it },
                    pastCounts = viewModel.dayCounts.collectAsState().value,
                    onSaveCount = { cash, mpesa -> viewModel.saveDayCount(cash, mpesa) }
                )
            }
        }
    }

    // Dialogs
    expenseForm?.let { pre ->
        AddExpenseForm(
            accounts = accounts,
            prefill = pre,
            onCreateType = { name, done -> viewModel.createExpenseCategory(name, done) },
            onDismiss = { expenseForm = null },
            suppliers = suppliers,
            onCreateSupplier = { n, ph, t, done -> viewModel.createSupplierQuick(n, ph, t, done) },
            onConfirm = { cat, title, amount, method, note, paidFrom, supId, newSup ->
                viewModel.recordExpense(cat, title, amount, method, note, paidFrom, supId, newSup)
                expenseForm = null
            }
        )
    }

    receiveForm?.let { pre ->
        ReceiveMoneyForm(
            accounts = accounts,
            prefill = pre,
            onDismiss = { receiveForm = null },
            onConfirm = { source, amount, toCode, who, note ->
                viewModel.recordMoneyIn(source, amount, toCode, who, note)
                receiveForm = null
            }
        )
    }

    if (showFullReports) {
        val sess by viewModel.session.collectAsState()
        var bizName by remember { mutableStateOf("") }
        val exportContext = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(Unit) { bizName = runCatching { viewModel.businessName() }.getOrDefault("") }
        val garage = sess?.isGarageEnabled == true
        val shop = sess?.isShopEnabled != false
        com.example.businessos.ui.reports.ReportsCenter(
            engine = viewModel.reportEngine(), businessName = bizName,
            showShop = shop || !garage, showGarage = garage,
            onExport = { from, to -> viewModel.exportBooks(exportContext, from, to) },
            onClose = { showFullReports = false }
        )
    }
    payingSupplier?.let { sup ->
        PaySupplierForm(
            supplier = sup, accounts = accounts,
            onDismiss = { payingSupplier = null },
            onConfirm = { amt, code, note -> viewModel.paySupplier(sup.id, amt, code, note) { payingSupplier = null } }
        )
    }
    if (showAddBank) {
        AddBankForm(
            onDismiss = { showAddBank = false },
            onConfirm = { name, bal -> viewModel.createBank(name, bal); showAddBank = false }
        )
    }

    detailAccount?.let { acc ->
        val fresh = accounts.firstOrNull { it.id == acc.id } ?: acc
        AccountDetailForm(
            account = fresh, rows = activity, onDismiss = { detailAccount = null },
            periodLabel = detailPeriodLabel, onOpenEntry = { viewModel.openEntry(it) }
        )
    }

    entryDetail?.let { d ->
        EntryDetailForm(
            detail = d,
            canCancel = d.type == JournalSourceType.MONEY_IN || d.type == JournalSourceType.CASH_ADJUSTMENT,
            onCancel = { cancelEntryId = d.id },
            onDismiss = { viewModel.closeEntry() }
        )
    }

    statementSupplier?.let { sup ->
        val fresh = suppliers.firstOrNull { it.id == sup.id } ?: sup
        SupplierStatementForm(
            supplier = fresh, rows = statement,
            onOpenEntry = { viewModel.openEntry(it) },
            onPay = { payingSupplier = fresh },
            onDismiss = { statementSupplier = null },
            onEdit = { editingSupplier = fresh }
        )
    }

    editingSupplier?.let { sup ->
        com.example.businessos.ui.components.PartyForm(
            supplier = true,
            onDismiss = { editingSupplier = null },
            initialName = sup.name, initialPhone = sup.phone,
            initialTerms = com.example.businessos.data.model.PartyTerms(
                sup.email, sup.payMethod, sup.payBank, sup.payNumber, sup.payAccount, sup.creditDays, com.example.businessos.data.model.Money(sup.creditLimitCents)
            ),
            onSave = { name, phone, terms -> viewModel.updateSupplier(sup.id, name, phone, terms); editingSupplier = null }
        )
    }

    cancelEntryId?.let { id ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { cancelEntryId = null },
            title = { Text(AppLanguageManager.tr("Cancel this entry?", "Futa muamala huu?"), fontWeight = FontWeight.Bold) },
            text = { Text(AppLanguageManager.tr("Use this only if it was entered by mistake. The app records an opposite entry, so the books stay correct and the history is kept.", "Tumia hii kama ulikosea tu. Programu itarekodi muamala wa kinyume, hesabu zibaki sahihi na historia ibaki.")) },
            confirmButton = {
                TextButton(onClick = {
                    if (journalEntries.firstOrNull { it.id == id }?.sourceType == JournalSourceType.PURCHASE_BILL) viewModel.voidPurchase(id)
                    else viewModel.reverseMoneyIn(id)
                    cancelEntryId = null; viewModel.closeEntry()
                }) {
                    Text(AppLanguageManager.tr("Yes, cancel it", "Ndiyo, futa"))
                }
            },
            dismissButton = { TextButton(onClick = { cancelEntryId = null }) { Text(AppLanguageManager.tr("No, keep it", "Hapana, iache")) } }
        )
    }

    if (showCreateInvoiceDialog) {
        CreateInvoiceDialog(
            customers = customerList,
            onDismiss = { showCreateInvoiceDialog = false },
            onConfirm = { custId, custName, custPhone, items ->
                viewModel.createInvoice(custId, custName, custPhone, items)
                showCreateInvoiceDialog = false
            }
        )
    }

    if (showAddSupplierDialog) {
        com.example.businessos.ui.components.PartyForm(
            supplier = true,
            onDismiss = { showAddSupplierDialog = false },
            onSave = { name, phone, terms ->
                viewModel.createSupplier(name, phone, terms)
                showAddSupplierDialog = false
            }
        )
    }

    if (showTransferDialog) {
        AccountTransferDialog(
            accounts = accounts,
            onDismiss = { showTransferDialog = false },
            onConfirm = { fromCode, toCode, amount, ref, desc ->
                viewModel.recordAccountTransfer(fromCode, toCode, amount, ref, desc)
                showTransferDialog = false
            }
        )
    }

    if (targetInvoiceForPayment != null) {
        RecordInvoicePaymentDialog(
            invoice = targetInvoiceForPayment!!,
            onDismiss = { targetInvoiceForPayment = null },
            onConfirm = { amt, method, ref ->
                viewModel.recordInvoicePayment(targetInvoiceForPayment!!.id, amt, method, ref, "")
                targetInvoiceForPayment = null
            }
        )
    }
}

/** The readable name of an expense's type: the account for a code, or the word an older record kept. */
private fun expenseTypeName(category: String, accounts: List<AccountEntity>): String =
    accounts.firstOrNull { it.code == category }?.let { displayAccountName(it.name) } ?: category

// ==========================================
// TAB 1: CASHBOOK
// ==========================================
@Composable
private fun CashbookTab(
    uiState: AccountingUiState,
    accounts: List<AccountEntity>,
    onOpenAccount: (AccountEntity) -> Unit,
    period: String,
    onPeriod: (String) -> Unit,
    cashbook: CashbookTotals?,
    pnl: ProfitAndLossReport?,
    suppliers: List<SupplierEntity>,
    onDeleteExpense: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            CashbookHeroCard(
                period = period, onPeriod = onPeriod,
                moneyIn = cashbook?.moneyIn ?: Money.ZERO, moneyOut = cashbook?.moneyOut ?: Money.ZERO,
                profit = pnl?.netProfit ?: Money.ZERO,
                owedToYou = uiState.totalDeniOwed,
                youOwe = Money(suppliers.sumOf { it.balanceCents })
            )
        }

        item {
            Text(
                AppLanguageManager.tr("MONEY ACCOUNTS (tap to see every payment)", "AKAUNTI ZA PESA (bonyeza kuona malipo yote)"),
                style = MaterialTheme.typography.labelSmall,
                color = AmberAccent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
        }
        items(accounts.filter { it.category == AccountCategory.ASSET && it.code.length == 4 && it.code.toIntOrNull() in 1010..1099 }.sortedBy { it.code }.chunked(2)) { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { acc ->
                    Card(
                        modifier = Modifier.weight(1f).clickable { onOpenAccount(acc) },
                        colors = CardDefaults.cardColors(containerColor = CardBackground),
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(displayAccountName(acc.name), color = TextSecondary, fontSize = 13.sp, maxLines = 2)
                            Text(Money(acc.balanceCents).formatted, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        item {
            Text(
                AppLanguageManager.tr("RECENT EXPENSES", "MATUMIZI YA HIVI MAJUZI"),
                style = MaterialTheme.typography.labelSmall,
                color = AmberAccent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
        }

        if (uiState.recentExpenses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(AppLanguageManager.tr("No expenses yet", "Hakuna matumizi bado"), color = TextSecondary, fontWeight = FontWeight.Bold)
                        Text(AppLanguageManager.tr("Tap the button below to add an expense.", "Bofya kitufe cha chini kuweka gharama."), fontSize = 14.sp, color = TextMuted)
                    }
                }
            }
        } else {
            items(uiState.recentExpenses, key = { it.id }) { expense ->
                ExpenseRowItem(expense = expense, typeName = expenseTypeName(expense.category, accounts), onDelete = { onDeleteExpense(expense.id) })
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun CashbookHeroCard(
    period: String,
    onPeriod: (String) -> Unit,
    moneyIn: Money,
    moneyOut: Money,
    profit: Money,
    owedToYou: Money,
    youOwe: Money
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PickField(
                label = AppLanguageManager.tr("Period", "Kipindi"),
                options = listOf("today", "yesterday", "week", "month", "year", "all").map { it to periodName(it) },
                selected = period,
                onSelect = onPeriod
            )
            Text(
                AppLanguageManager.tr("Cash, M-Pesa and bank, ${periodName(period).lowercase()}", "Pesa taslimu, M-Pesa na benki, ${periodName(period).lowercase()}"),
                style = MaterialTheme.typography.labelSmall, color = AmberAccent, fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(AppLanguageManager.tr("Money in", "Pesa zilizoingia"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(moneyIn.formatted, fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 16.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(AppLanguageManager.tr("Money out", "Pesa zilizotoka"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(moneyOut.formatted, fontWeight = FontWeight.Bold, color = StatusRed, fontSize = 16.sp)
                }
            }
            Text(AppLanguageManager.tr("Net cash movement", "Mabadiliko ya pesa"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                (if (moneyIn >= moneyOut) "" else "- ") + Money(kotlin.math.abs(moneyIn.cents - moneyOut.cents)).formatted,
                fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary
            )
            Text(
                AppLanguageManager.tr("Money in includes money you added yourself and loans. Moving money between your own accounts is not counted.", "Pesa zilizoingia zinajumuisha pesa ulizoweka mwenyewe na mikopo. Kuhamisha pesa kati ya akaunti zako hakuhesabiwi."),
                color = TextMuted, fontSize = 12.sp
            )
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TextMuted.copy(alpha = 0.3f)))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(AppLanguageManager.tr("Profit (from Profit and loss)", "Faida (kutoka Faida na hasara)"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(profit.formatted, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(AppLanguageManager.tr("Owed to you now", "Unadaiwa sasa"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(owedToYou.formatted, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(AppLanguageManager.tr("You owe suppliers", "Unadaiwa na wasambazaji"), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(youOwe.formatted, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun ExpenseRowItem(expense: ExpenseEntity, typeName: String, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(expense.title.ifBlank { expense.category }, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                Text(
                    "$typeName • ${prettyEnum(expense.paymentMethod.name)}",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "- ${Money(expense.amountCents).formatted}",
                    color = StatusRed,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = AppLanguageManager.tr("Delete", "Futa"), tint = StatusRed.copy(alpha = 0.8f))
                }
            }
        }
    }
}

// ==========================================
// TAB 2: INVOICES
// ==========================================
@Composable
private fun InvoicesTab(
    invoices: List<InvoiceEntity>,
    onPayInvoice: (InvoiceEntity) -> Unit
) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val totalReceivables = Money(invoices.filter { it.status != InvoiceStatus.PAID && it.status != InvoiceStatus.VOIDED }.sumOf { it.balanceDueCents })
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardBackground),
                border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(AppLanguageManager.tr("Invoices owed to you", "Madeni ya ankara"), style = MaterialTheme.typography.labelSmall, color = StatusGreen, fontWeight = FontWeight.Bold)
                        Text(totalReceivables.formatted, style = MaterialTheme.typography.headlineMedium, color = TextPrimary, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(AppLanguageManager.tr("${invoices.size} invoices", "Ankara ${invoices.size}"), color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        if (invoices.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(AppLanguageManager.tr("No invoices yet", "Hakuna ankara bado"), color = TextSecondary, fontWeight = FontWeight.Bold)
                        Text(AppLanguageManager.tr("Tap New invoice to bill a customer.", "Bofya 'Ankara mpya' kumtolea mteja ankara."), fontSize = 14.sp, color = TextMuted)
                    }
                }
            }
        } else {
            items(invoices, key = { it.id }) { invoice ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(invoice.invoiceNumber, fontWeight = FontWeight.Bold, color = AmberAccent, fontSize = 14.sp)
                                Text(invoice.customerName, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 15.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Money(invoice.totalAmountCents).formatted, fontWeight = FontWeight.ExtraBold, color = TextPrimary, fontSize = 16.sp)
                                Surface(
                                    color = when (invoice.status) {
                                        InvoiceStatus.PAID -> StatusGreen.copy(alpha = 0.2f)
                                        InvoiceStatus.PARTIALLY_PAID -> AmberAccent.copy(alpha = 0.2f)
                                        InvoiceStatus.OVERDUE -> StatusRed.copy(alpha = 0.2f)
                                        else -> Color.Gray.copy(alpha = 0.2f)
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = prettyEnum(invoice.status.name),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (invoice.status == InvoiceStatus.PAID) StatusGreen else AmberAccent
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                        Spacer(Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLanguageManager.tr("Date: ${sdf.format(Date(invoice.issueDate))}", "Tarehe: ${sdf.format(Date(invoice.issueDate))}"), fontSize = 12.sp, color = TextMuted)
                            if (invoice.status != InvoiceStatus.PAID && invoice.status != InvoiceStatus.VOIDED) {
                                Button(
                                    onClick = { onPayInvoice(invoice) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = TextOnAccent),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(AppLanguageManager.tr("Take payment (${Money(invoice.balanceDueCents).formatted})", "Pokea malipo (${Money(invoice.balanceDueCents).formatted})"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

// ==========================================
// TAB 3: SUPPLIERS
// ==========================================
@Composable
private fun SuppliersTab(
    suppliers: List<SupplierEntity>,
    onPay: (SupplierEntity) -> Unit = {},
    onOpen: (SupplierEntity) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = StatusBlue.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, com.example.businessos.ui.theme.StatusBlue.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(AppLanguageManager.tr("Suppliers", "Wasambazaji"), style = MaterialTheme.typography.labelSmall, color = StatusBlue, fontWeight = FontWeight.Bold)
                        Text(AppLanguageManager.tr("${suppliers.size} suppliers", "Wasambazaji ${suppliers.size}"), style = MaterialTheme.typography.headlineMedium, color = TextPrimary, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        if (suppliers.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(AppLanguageManager.tr("No suppliers yet", "Hakuna wasambazaji bado"), color = TextSecondary, fontWeight = FontWeight.Bold)
                        Text(AppLanguageManager.tr("Tap New supplier to add one.", "Bofya 'Msambazaji mpya' kuongeza."), fontSize = 14.sp, color = TextMuted)
                    }
                }
            }
        } else {
            items(suppliers, key = { it.id }) { supplier ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(supplier) },
                    colors = CardDefaults.cardColors(containerColor = CardBackground),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(supplier.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                            Text(supplier.phone, color = TextSecondary, fontSize = 14.sp)
                            if (supplier.email.isNotBlank()) {
                                Text(supplier.email, color = TextMuted, fontSize = 12.sp)
                            }
                        }
                        if (supplier.balanceCents > 0L) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "Deni: ${Money(supplier.balanceCents).formatted}",
                                    color = StatusRed,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                TextButton(onClick = { onPay(supplier) }) { Text(AppLanguageManager.tr("Pay", "Lipa")) }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

// ==========================================
// TAB 4: GENERAL LEDGER
// ==========================================
@Composable
private fun GeneralLedgerTab(
    accounts: List<AccountEntity>,
    journalEntries: List<JournalEntryEntity>,
    onOpenAccount: (AccountEntity) -> Unit,
    onOpenEntry: (String) -> Unit,
    onTakeBack: (String) -> Unit
) {
    var viewSubTab by remember { mutableStateOf(0) }
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        TabRow(selectedTabIndex = viewSubTab, containerColor = DarkSurface) {
            Tab(selected = viewSubTab == 0, onClick = { viewSubTab = 0 }, text = { Text(AppLanguageManager.tr("Accounts", AppLanguageManager.tr("Account", "Akaunti")), fontSize = 14.sp) })
            Tab(selected = viewSubTab == 1, onClick = { viewSubTab = 1 }, text = { Text(AppLanguageManager.tr("Entries", "Miamala"), fontSize = 14.sp) })
        }

        Spacer(Modifier.height(12.dp))

        if (viewSubTab == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts, key = { it.id }) { acc ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenAccount(acc) }, colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${acc.code} • ${displayAccountName(acc.name)}", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                                Text("${prettyEnum(acc.category.name)} • ${prettyEnum(acc.subCategory.name)}", color = TextSecondary, fontSize = 12.sp)
                            }
                            Text(Money(acc.balanceCents).formatted, fontWeight = FontWeight.Bold, color = AmberAccent, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(journalEntries, key = { it.id }) { entry ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenEntry(entry.id) }, colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(entry.entryNumber, fontWeight = FontWeight.Bold, color = TealAccent, fontSize = 14.sp)
                                Text(sdf.format(Date(entry.date)), color = TextMuted, fontSize = 12.sp)
                            }
                            Text(entry.description, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(AppLanguageManager.tr("Type: ${prettyEnum(entry.sourceType.name)}", "Aina: ${prettyEnum(entry.sourceType.name)}"), color = TextSecondary, fontSize = 12.sp)
                                Text((if (entry.isReversed) AppLanguageManager.tr("Taken back. ", "Imerudishwa. ") else "") + AppLanguageManager.tr("In ${Money(entry.totalDebitCents).formatted} / Out ${Money(entry.totalCreditCents).formatted}", "Ndani ${Money(entry.totalDebitCents).formatted} / Nje ${Money(entry.totalCreditCents).formatted}"), fontWeight = FontWeight.Bold, color = if (entry.isReversed) StatusRed else StatusGreen, fontSize = 14.sp)
                            }
                            if (entry.isReversed) {
                                Text(AppLanguageManager.tr("Taken back", "Imerudishwa"), color = TextMuted, fontSize = 12.sp)
                            } else if (entry.sourceType == JournalSourceType.MONEY_IN || entry.sourceType == JournalSourceType.CASH_ADJUSTMENT || entry.sourceType == JournalSourceType.PURCHASE_BILL) {
                                TextButton(onClick = { onTakeBack(entry.id) }) { Text(AppLanguageManager.tr("Cancel this entry (it was a mistake)", "Futa muamala huu (ulikuwa kosa)")) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// TAB 5: FINANCIAL REPORTS
// ==========================================
@Composable
private fun ReportsTab(
    pnl: ProfitAndLossReport?,
    balanceSheet: BalanceSheetReport?,
    trialBalance: TrialBalanceReport?,
    arAgeing: AccountsReceivableAgeingReport?,
    apAgeing: AccountsPayableAgeingReport?,
    onRefresh: () -> Unit,
    period: String = "all",
    onPeriod: (String) -> Unit = {},
    onOpenAccountCode: (String) -> Unit = {},
    onOpenFull: () -> Unit = {}
) {
    var reportType by remember { mutableStateOf(0) }
    var advanced by remember { mutableStateOf(false) }
    val reportTitles = if (advanced) listOf(com.example.businessos.ui.util.AppLanguageManager.tr("Profit and loss","Faida na hasara"), com.example.businessos.ui.util.AppLanguageManager.tr("Balance sheet","Mizania"), com.example.businessos.ui.util.AppLanguageManager.tr("Trial balance","Mizani ya majaribio"), com.example.businessos.ui.util.AppLanguageManager.tr("Owed and owing","Madeni"))
    else listOf(com.example.businessos.ui.util.AppLanguageManager.tr("Profit and loss","Faida na hasara"))

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.FilterChip(
                selected = advanced,
                onClick = { advanced = !advanced; reportType = 0 },
                label = { Text(com.example.businessos.ui.util.AppLanguageManager.tr("Advanced","Zaidi")) }
            )
            Button(onClick = onOpenFull) { Text(com.example.businessos.ui.util.AppLanguageManager.tr("More reports: stock, who owes, bills", "Ripoti zaidi: akiba, madeni, bili")) }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = AppLanguageManager.tr("Refresh", "Onyesha upya"), tint = AmberAccent)
            }
        }

        if (advanced) TabRow(selectedTabIndex = reportType, containerColor = DarkSurface) {
            reportTitles.forEachIndexed { idx, title ->
                Tab(
                    selected = reportType == idx,
                    onClick = { reportType = idx },
                    text = { Text(title, fontSize = 12.sp, fontWeight = if (reportType == idx) FontWeight.Bold else FontWeight.Normal) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        PickField(
            label = com.example.businessos.ui.util.AppLanguageManager.tr("Period", "Kipindi"),
            options = listOf("today", "yesterday", "week", "month", "year", "all").map { it to periodName(it) },
            selected = period,
            onSelect = onPeriod
        )
        if (reportType != 0) Text(
            com.example.businessos.ui.util.AppLanguageManager.tr("This report is as at today. The period applies to Profit and loss.", "Ripoti hii ni ya leo. Kipindi kinahusu Faida na hasara."),
            color = TextMuted, fontSize = 12.sp
        )
        Spacer(Modifier.height(12.dp))

        when (reportType) {
            0 -> ProfitAndLossView(pnl, onOpenAccountCode)
            1 -> BalanceSheetView(balanceSheet)
            2 -> TrialBalanceView(trialBalance)
            3 -> AgeingAnalysisView(arAgeing, apAgeing)
        }
    }
}

@Composable
private fun ProfitAndLossView(pnl: ProfitAndLossReport?, onOpen: (String) -> Unit = {}) {
    if (pnl == null) {
        Text(AppLanguageManager.tr("Loading profit and loss...", "Inapakia faida na hasara..."), color = TextSecondary)
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(AppLanguageManager.tr("Income (tap a line to see what is in it)", "Mapato (bonyeza mstari kuona yaliyomo)"), fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 14.sp)
                    pnl.revenueItems.forEach {
                        Row(modifier = Modifier.fillMaxWidth().clickable { onOpen(it.accountCode) }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(displayAccountName(it.accountName), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(it.amount.formatted, color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(AppLanguageManager.tr("Total income:", "Jumla ya mapato:"), fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(pnl.totalRevenue.formatted, fontWeight = FontWeight.Bold, color = StatusGreen)
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(AppLanguageManager.tr("Cost of goods sold", "Gharama za bidhaa zilizouzwa"), fontWeight = FontWeight.Bold, color = StatusRed, fontSize = 14.sp)
                    pnl.costOfSalesItems.forEach {
                        Row(modifier = Modifier.fillMaxWidth().clickable { onOpen(it.accountCode) }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(displayAccountName(it.accountName), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(it.amount.formatted, color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(AppLanguageManager.tr("Gross profit:", "Faida ya awali:"), fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(pnl.grossProfit.formatted, fontWeight = FontWeight.Bold, color = if (pnl.grossProfit >= Money.ZERO) StatusGreen else StatusRed)
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(AppLanguageManager.tr("Running costs", "Gharama za uendeshaji"), fontWeight = FontWeight.Bold, color = StatusRed, fontSize = 14.sp)
                    pnl.operatingExpenses.forEach {
                        Row(modifier = Modifier.fillMaxWidth().clickable { onOpen(it.accountCode) }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(displayAccountName(it.accountName), color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(it.amount.formatted, color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(AppLanguageManager.tr("Net profit or loss:", "Faida au hasara safi:"), fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                        Text(pnl.netProfit.formatted, fontWeight = FontWeight.ExtraBold, color = if (pnl.netProfit >= Money.ZERO) StatusGreen else StatusRed, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceSheetView(bs: BalanceSheetReport?) {
    if (bs == null) {
        Text(AppLanguageManager.tr("Loading balance sheet...", "Inapakia mizania..."), color = TextSecondary)
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(AppLanguageManager.tr("What you own", "Rasilimali"), fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 14.sp)
                    Text(AppLanguageManager.tr("Current assets: ${bs.totalCurrentAssets.formatted}", "Rasilimali za sasa: ${bs.totalCurrentAssets.formatted}"), color = TextSecondary, fontSize = 14.sp)
                    Text(AppLanguageManager.tr("Fixed assets: ${bs.totalFixedAssets.formatted}", "Rasilimali za kudumu: ${bs.totalFixedAssets.formatted}"), color = TextSecondary, fontSize = 14.sp)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(AppLanguageManager.tr("Total assets:", "Jumla ya rasilimali:"), fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(bs.totalAssets.formatted, fontWeight = FontWeight.Bold, color = StatusGreen)
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(AppLanguageManager.tr("What you owe and your capital", "Madeni na mtaji"), fontWeight = FontWeight.Bold, color = StatusBlue, fontSize = 14.sp)
                    Text(AppLanguageManager.tr("Current debts: ${bs.totalCurrentLiabilities.formatted}", "Madeni ya sasa: ${bs.totalCurrentLiabilities.formatted}"), color = TextSecondary, fontSize = 14.sp)
                    Text(AppLanguageManager.tr("Capital and profit: ${bs.totalEquity.formatted}", "Mtaji na faida: ${bs.totalEquity.formatted}"), color = TextSecondary, fontSize = 14.sp)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(AppLanguageManager.tr("Total debts and capital:", "Jumla ya madeni na mtaji:"), fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(bs.totalLiabilitiesAndEquity.formatted, fontWeight = FontWeight.Bold, color = StatusBlue)
                    }
                }
            }
        }

        item {
            Surface(
                color = if (bs.isBalanced) StatusGreen.copy(alpha = 0.15f) else StatusRed.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(AppLanguageManager.tr("Balance check:", "Ukaguzi wa mizania:"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                    Text(if (bs.isBalanced) AppLanguageManager.tr("Balanced", "Imelingana") else AppLanguageManager.tr("Does not balance", "Haijalingana"), fontWeight = FontWeight.ExtraBold, color = if (bs.isBalanced) StatusGreen else StatusRed)
                }
            }
        }
    }
}

@Composable
private fun TrialBalanceView(tb: TrialBalanceReport?) {
    if (tb == null) {
        Text(AppLanguageManager.tr("Loading trial balance...", "Inapakia mizani ya majaribio..."), color = TextSecondary)
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(AppLanguageManager.tr("Account", "Akaunti"), fontWeight = FontWeight.Bold, color = TextSecondary, fontSize = 14.sp)
                Row {
                    Text(AppLanguageManager.tr("Debit", "Debit"), fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 14.sp)
                    Spacer(Modifier.width(30.dp))
                    Text(AppLanguageManager.tr("Credit", "Credit"), fontWeight = FontWeight.Bold, color = StatusBlue, fontSize = 14.sp)
                }
            }
        }

        items(tb.items) { item ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${item.accountCode} ${displayAccountName(item.accountName)}", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Row {
                        Text(if (item.debit > Money.ZERO) item.debit.formatted else "-", color = TextSecondary, fontSize = 14.sp)
                        Spacer(Modifier.width(16.dp))
                        Text(if (item.credit > Money.ZERO) item.credit.formatted else "-", color = TextSecondary, fontSize = 14.sp)
                    }
                }
            }
        }

        item {
            Surface(
                color = if (tb.isBalanced) StatusGreen.copy(alpha = 0.15f) else StatusRed.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(AppLanguageManager.tr("Totals (debit and credit):", "Jumla (debit na credit):"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                    Text("${tb.totalDebit.formatted} / ${tb.totalCredit.formatted}", fontWeight = FontWeight.Bold, color = if (tb.isBalanced) StatusGreen else StatusRed)
                }
            }
        }
    }
}

@Composable
private fun AgeingAnalysisView(
    ar: AccountsReceivableAgeingReport?,
    ap: AccountsPayableAgeingReport?
) {
    var side by remember { mutableStateOf("ar") }
    val items = if (side == "ar") ar?.customers.orEmpty() else ap?.suppliers.orEmpty()
    val overall = if (side == "ar") ar?.overall else ap?.overall
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.example.businessos.ui.components.Choice(
            "",
            listOf("ar" to AppLanguageManager.tr("Owed to you", "Wanaokudai"), "ap" to AppLanguageManager.tr("You owe", "Unaodaiwa")),
            side, { side = it }
        )
        Text(
            if (side == "ar") AppLanguageManager.tr("Age counts from the invoice due date, or from the sale date when there is no due date. Payments settle the oldest bill first. Money owed from before bills were dated shows as 90+ days.", "Umri unahesabiwa kuanzia tarehe ya malipo ya ankara, au tarehe ya mauzo. Malipo yanamaliza bili ya zamani kwanza.")
            else AppLanguageManager.tr("Age counts from the bill date. Payments settle the oldest bill first. Money owed from before bills were dated shows as 90+ days.", "Umri unahesabiwa kuanzia tarehe ya bili. Malipo yanamaliza bili ya zamani kwanza."),
            color = TextMuted, fontSize = 12.sp
        )
        overall?.let { o ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(Modifier.padding(12.dp)) {
                    Text(AppLanguageManager.tr("Total ${o.total.formatted}", "Jumla ${o.total.formatted}"), fontWeight = FontWeight.Bold, color = TextPrimary)
                    AgeingLines(o)
                }
            }
        }
        if (items.isEmpty()) {
            Text(if (side == "ar") AppLanguageManager.tr("Nobody owes you now.", "Hakuna anayekudai sasa.") else AppLanguageManager.tr("You owe no supplier now.", "Huna deni kwa msambazaji sasa."), color = TextMuted, fontSize = 14.sp)
        }
        items.forEach { item ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardBackground)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.entityName, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(item.bucket.total.formatted, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                    AgeingLines(item.bucket)
                }
            }
        }
    }
}

@Composable
private fun AgeingLines(b: AgeingBucket) {
    listOf(
        AppLanguageManager.tr("Not yet due", "Bado") to b.current,
        AppLanguageManager.tr("1 to 30 days", "Siku 1 hadi 30") to b.days1to30,
        AppLanguageManager.tr("31 to 60 days", "Siku 31 hadi 60") to b.days31to60,
        AppLanguageManager.tr("61 to 90 days", "Siku 61 hadi 90") to b.days61to90,
        AppLanguageManager.tr("Over 90 days", "Zaidi ya siku 90") to b.days90Plus
    ).filter { it.second > Money.ZERO }.forEach { (label, amount) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(amount.formatted, color = if (label.startsWith("Over") || label.startsWith("Zaidi")) StatusRed else TextPrimary, fontSize = 13.sp)
        }
    }
}

// ==========================================
// DIALOGS
// ==========================================

@Composable
private fun CreateInvoiceDialog(
    customers: List<CustomerEntity>,
    onDismiss: () -> Unit,
    onConfirm: (customerId: String?, customerName: String, customerPhone: String, items: List<InvoiceLineItem>) -> Unit
) {
    var pickedId by remember { mutableStateOf<String?>(null) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(AppLanguageManager.tr("New invoice", "Ankara mpya"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (customers.isNotEmpty()) PickField(
                    label = AppLanguageManager.tr("Pick a customer you already have", "Chagua mteja uliye naye"),
                    options = customers.map { it.id to it.name },
                    selected = pickedId,
                    onSelect = { id -> pickedId = id; customers.firstOrNull { it.id == id }?.let { customerName = it.name; customerPhone = it.phone } }
                )
                OutlinedTextField(value = customerName, onValueChange = { customerName = it; pickedId = null }, label = { Text(AppLanguageManager.tr("Customer name", "Jina la mteja")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = customerPhone, onValueChange = { customerPhone = it }, label = { Text(AppLanguageManager.tr("Phone number", "Nambari ya simu")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text(AppLanguageManager.tr("What is it for", "Huduma au bidhaa")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text(AppLanguageManager.tr("Invoice amount (KSh)", "Kiasi cha ankara (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val money = Money.parseOrZero(amountStr)
                    if (customerName.isNotBlank() && money > Money.ZERO) {
                        val item = InvoiceLineItem(description = description.ifBlank { "Service Invoice" }, unitPrice = money)
                        onConfirm(pickedId, customerName, customerPhone, listOf(item))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = TextOnAccent)
            ) { Text(AppLanguageManager.tr("Create invoice", "Toa ankara"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } }
    )
}

@Composable
private fun AddSupplierDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, email: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(AppLanguageManager.tr("New supplier", "Msambazaji mpya"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(AppLanguageManager.tr("Supplier name", "Jina la msambazaji")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(AppLanguageManager.tr("Phone number", "Nambari ya simu")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(AppLanguageManager.tr("Email", "Barua pepe")) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, phone, email)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = com.example.businessos.ui.theme.StatusBlue)
            ) { Text(AppLanguageManager.tr("Save", "Hifadhi"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } }
    )
}

@Composable
private fun AccountTransferDialog(
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (fromCode: String, toCode: String, amount: Money, ref: String, desc: String) -> Unit
) {
    var fromCode by remember { mutableStateOf("1020") }
    var toCode by remember { mutableStateOf("1030") }
    var amountStr by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(AppLanguageManager.tr("Move money between accounts", "Hamisha pesa kati ya akaunti"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(AppLanguageManager.tr("Choose accounts:", "Chagua akaunti:"), fontSize = 14.sp, color = TextSecondary)
                val moneyAccounts = accounts.filter { it.category == AccountCategory.ASSET && it.code.toIntOrNull() in 1010..1099 }
                    .sortedBy { it.code }
                com.example.businessos.ui.components.Choice(AppLanguageManager.tr("From", "Kutoka"), moneyAccounts.map { it.code to displayAccountName(it.name) }, fromCode, { fromCode = it })
                com.example.businessos.ui.components.Choice(AppLanguageManager.tr("To", "Kwenda"), moneyAccounts.map { it.code to displayAccountName(it.name) }, toCode, { toCode = it })
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text(AppLanguageManager.tr("Amount to move (KSh)", "Kiasi cha kuhamisha (KSh)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text(AppLanguageManager.tr("Reference", "Namba ya muamala")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val money = Money.parseOrZero(amountStr)
                    if (money > Money.ZERO && fromCode != toCode) {
                        onConfirm(fromCode, toCode, money, reference, "")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent)
            ) { Text(AppLanguageManager.tr("Move the money", "Hamisha pesa"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } }
    )
}

@Composable
private fun RecordInvoicePaymentDialog(
    invoice: InvoiceEntity,
    onDismiss: () -> Unit,
    onConfirm: (amount: Money, method: PaymentMethod, reference: String) -> Unit
) {
    var amountStr by remember { mutableStateOf(Money(invoice.balanceDueCents).toFormattedDouble()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.MPESA) }
    var reference by remember { mutableStateOf("") }

    FullScreenForm(
        onDismissRequest = onDismiss,
        title = { Text(AppLanguageManager.tr("Take payment for invoice ${invoice.invoiceNumber}", "Pokea malipo ya ankara ${invoice.invoiceNumber}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AppLanguageManager.tr("Customer: ${invoice.customerName} - Left: ${Money(invoice.balanceDueCents).formatted}", "Mteja: ${invoice.customerName} - Baki: ${Money(invoice.balanceDueCents).formatted}"), color = AmberAccent, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text(AppLanguageManager.tr("Amount paid (KSh)", "Kiasi kilicholipwa (KSh)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = reference, onValueChange = { reference = it }, label = { Text(AppLanguageManager.tr("M-Pesa code or cheque number", "Msimbo wa M-Pesa au namba ya hundi")) }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = paymentMethod == PaymentMethod.MPESA, onClick = { paymentMethod = PaymentMethod.MPESA }, label = { Text("M-Pesa") })
                    FilterChip(selected = paymentMethod == PaymentMethod.CASH, onClick = { paymentMethod = PaymentMethod.CASH }, label = { Text(AppLanguageManager.tr("Cash", "Taslimu")) })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val money = Money.parseOrZero(amountStr)
                    if (money > Money.ZERO) {
                        onConfirm(money, paymentMethod, reference)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = TextOnAccent)
            ) { Text(AppLanguageManager.tr("Save payment", "Hifadhi malipo"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } }
    )
}


private fun periodName(p: String): String = when (p) {
    "today" -> AppLanguageManager.tr("Today", "Leo")
    "yesterday" -> AppLanguageManager.tr("Yesterday", "Jana")
    "week" -> AppLanguageManager.tr("This week", "Wiki hii")
    "month" -> AppLanguageManager.tr("This month", "Mwezi huu")
    "year" -> AppLanguageManager.tr("This year", "Mwaka huu")
    else -> AppLanguageManager.tr("All time", "Wakati wote")
}


/** One round + button. Tap it and the choices open above it; tap a choice (or the button again) and they close. */
@Composable
private fun PlusMenuFab(actions: List<Triple<String, Color, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (open) actions.forEach { (label, color, run) ->
            ExtendedFloatingActionButton(
                onClick = { open = false; run() },
                containerColor = color, contentColor = Color.White,
                text = { Text(label, fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) }
            )
        }
        androidx.compose.material3.FloatingActionButton(
            onClick = { open = !open },
            containerColor = AmberAccent, contentColor = TextOnAccent
        ) {
            Icon(if (open) Icons.Filled.Close else Icons.Filled.Add, contentDescription = AppLanguageManager.tr("Add", "Ongeza"))
        }
    }
}
