package com.example.businessos.ui.accounting

import com.example.businessos.ui.util.AppLanguageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.businessos.data.local.entity.*
import com.example.businessos.data.model.*
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.repository.BusinessOsRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AccountingUiState(
    val totalSales: Money = Money.ZERO,
    val totalExpenses: Money = Money.ZERO,
    val netProfit: Money = Money.ZERO,
    val totalDeniOwed: Money = Money.ZERO,
    val totalPayables: Money = Money.ZERO,
    val mpesaSales: Money = Money.ZERO,
    val cashSales: Money = Money.ZERO,
    val recentExpenses: List<ExpenseEntity> = emptyList(),
    val userRole: Role? = null,
    val businessName: String = "",
    val isLoading: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

class AccountingViewModel(
    private val authRepository: AuthRepository,
    private val repository: BusinessOsRepository
) : ViewModel() {

    val session: StateFlow<CurrentUserSession?> = authRepository.session

    val sales: StateFlow<List<SaleEntity>> = repository.observeSales()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = repository.observeExpenses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deniCustomers: StateFlow<List<CustomerEntity>> = repository.observeDeniLedger()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accounts: StateFlow<List<AccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val invoices: StateFlow<List<InvoiceEntity>> = repository.observeInvoices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliers: StateFlow<List<SupplierEntity>> = repository.observeSuppliers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payments: StateFlow<List<PaymentEntity>> = repository.observePayments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val journalEntries: StateFlow<List<JournalEntryEntity>> = repository.observeJournalEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pnlReport = MutableStateFlow<ProfitAndLossReport?>(null)
    val pnlReport: StateFlow<ProfitAndLossReport?> = _pnlReport.asStateFlow()

    private val _balanceSheetReport = MutableStateFlow<BalanceSheetReport?>(null)
    val balanceSheetReport: StateFlow<BalanceSheetReport?> = _balanceSheetReport.asStateFlow()

    private val _trialBalanceReport = MutableStateFlow<TrialBalanceReport?>(null)
    val trialBalanceReport: StateFlow<TrialBalanceReport?> = _trialBalanceReport.asStateFlow()

    private val _arAgeingReport = MutableStateFlow<AccountsReceivableAgeingReport?>(null)
    val arAgeingReport: StateFlow<AccountsReceivableAgeingReport?> = _arAgeingReport.asStateFlow()

    private val _apAgeingReport = MutableStateFlow<AccountsPayableAgeingReport?>(null)
    val apAgeingReport: StateFlow<AccountsPayableAgeingReport?> = _apAgeingReport.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    init {
        viewModelScope.launch {
            session.collectLatest { sess ->
                sess?.activeBusinessId?.let { bizId ->
                    repository.ensureDefaultAccounts(bizId)
                    refreshReports()
                }
            }
        }
    }

    val uiState: StateFlow<AccountingUiState> = combine(
        sales,
        expenses,
        deniCustomers,
        session
    ) { salesList, expensesList, deniList, sess ->
        val totSales = salesList.fold(Money.ZERO) { acc, s -> acc + Money(s.totalCents) }
        val totExp = expensesList.fold(Money.ZERO) { acc, e -> acc + Money(e.amountCents) }
        val net = totSales - totExp
        val deni = deniList.fold(Money.ZERO) { acc, c -> acc + Money(c.balanceCents) }
        val mpesa = salesList.filter { it.paymentMethod == PaymentMethod.MPESA }.fold(Money.ZERO) { acc, s -> acc + Money(s.totalCents) }
        val cash = salesList.filter { it.paymentMethod == PaymentMethod.CASH }.fold(Money.ZERO) { acc, s -> acc + Money(s.totalCents) }

        AccountingUiState(
            totalSales = totSales,
            totalExpenses = totExp,
            netProfit = net,
            totalDeniOwed = deni,
            totalPayables = Money.ZERO,
            mpesaSales = mpesa,
            cashSales = cash,
            recentExpenses = expensesList.take(60),
            userRole = sess?.activeRole,
            businessName = sess?.activeBusinessName ?: "BusinessOS"
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountingUiState())

    val customers: StateFlow<List<CustomerEntity>> = repository.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _cashbook = MutableStateFlow<CashbookTotals?>(null)
    val cashbook: StateFlow<CashbookTotals?> = _cashbook.asStateFlow()

    private val _period = MutableStateFlow("month")
    val period: StateFlow<String> = _period.asStateFlow()

    fun setPeriod(p: String) {
        _period.value = p
        refreshReports()
    }

    private val _entryDetail = MutableStateFlow<EntryDetail?>(null)
    val entryDetail: StateFlow<EntryDetail?> = _entryDetail.asStateFlow()

    fun openEntry(id: String) {
        viewModelScope.launch { repository.getEntryDetail(id).onSuccess { _entryDetail.value = it } }
    }

    fun closeEntry() { _entryDetail.value = null }

    private val _statement = MutableStateFlow<List<SupplierStatementRow>>(emptyList())
    val statement: StateFlow<List<SupplierStatementRow>> = _statement.asStateFlow()

    fun loadStatement(supplierId: String) {
        _statement.value = emptyList()
        viewModelScope.launch { repository.getSupplierStatement(supplierId).onSuccess { _statement.value = it } }
    }

    fun refreshReports() {
        viewModelScope.launch {
            repository.cashbookTotals(
                com.example.businessos.util.Periods.start(_period.value),
                com.example.businessos.util.Periods.end(_period.value)
            ).onSuccess { _cashbook.value = it }
            repository.generateProfitAndLoss(
                com.example.businessos.util.Periods.start(_period.value),
                com.example.businessos.util.Periods.end(_period.value)
            ).onSuccess { _pnlReport.value = it }
            repository.generateBalanceSheet().onSuccess { _balanceSheetReport.value = it }
            repository.generateTrialBalance().onSuccess { _trialBalanceReport.value = it }
            repository.generateAccountsReceivableAgeing().onSuccess { _arAgeingReport.value = it }
            repository.generateAccountsPayableAgeing().onSuccess { _apAgeingReport.value = it }
        }
    }

    fun recordExpense(
        category: String,
        title: String,
        amount: Money,
        method: PaymentMethod,
        note: String,
        paidFromCode: String? = null,
        supplierId: String? = null,
        newSupplierName: String? = null
    ) {
        viewModelScope.launch {
            val res = repository.recordExpense(category, title, amount, method, note, paidFromCode = paidFromCode, supplierId = supplierId, newSupplierName = newSupplierName)
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Expense saved: ${it.expenseNumber}", "Matumizi yamehifadhiwa: ${it.expenseNumber}")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    fun createBank(name: String, balance: Money) {
        viewModelScope.launch {
            repository.createBankAccount(name, balance).onSuccess {
                _userMessage.value = AppLanguageManager.tr("${it.name} added", "${it.name} imeongezwa")
                refreshReports()
            }.onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    fun reportEngine() = repository.reportEngine()

    suspend fun businessName(): String = repository.businessName()

    fun paySupplier(supplierId: String, amount: Money, paidFromCode: String, note: String = "", onDone: () -> Unit) {
        viewModelScope.launch {
            repository.paySupplier(supplierId, amount, paidFromCode, note).onSuccess {
                _userMessage.value = AppLanguageManager.tr("Payment saved", "Malipo yamehifadhiwa")
                refreshReports()
                onDone()
            }.onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    fun createExpenseCategory(name: String, onCreated: (AccountEntity) -> Unit) {
        viewModelScope.launch {
            repository.createExpenseCategory(name).onSuccess {
                onCreated(it)
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: "Could not add"
            }
        }
    }

    fun recordMoneyIn(source: MoneyInSource, amount: Money, toCode: String, who: String, note: String) {
        viewModelScope.launch {
            repository.recordMoneyIn(source, amount, toCode, who, note).onSuccess {
                _userMessage.value = AppLanguageManager.tr("${amount.formatted} received and recorded", "${amount.formatted} imepokelewa na kurekodiwa")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: "Error"
            }
        }
    }

    fun voidPurchase(entryId: String) {
        viewModelScope.launch {
            repository.voidPurchase(entryId).onSuccess {
                _userMessage.value = AppLanguageManager.tr("Purchase undone", "Manunuzi yamefutwa")
                refreshReports()
            }.onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    fun reverseMoneyIn(entryId: String) {
        viewModelScope.launch {
            repository.reverseMoneyIn(entryId).onSuccess {
                _userMessage.value = AppLanguageManager.tr("Taken back", "Imerudishwa")
                refreshReports()
            }.onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    /** Past closing counts, newest first. */
    val dayCounts = repository.observeAuditLogs()
        .map { logs -> logs.filter { it.actionType == com.example.businessos.data.model.ActionType.DAY_CLOSED }.take(14) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveDayCount(cash: Money?, mpesa: Money?) {
        viewModelScope.launch {
            repository.saveDayCount(cash, mpesa).onSuccess {
                _userMessage.value = AppLanguageManager.tr("Today's count is saved", "Hesabu ya leo imehifadhiwa")
            }.onFailure { _userMessage.value = it.message ?: "Could not save" }
        }
    }

    fun adjustCount(accountCode: String, differenceCents: Long, extraAs: MoneyInSource?) {
        viewModelScope.launch {
            repository.recordCashAdjustment(accountCode, differenceCents, extraAs).onSuccess {
                _userMessage.value = AppLanguageManager.tr("Books now match your count", "Vitabu sasa vinalingana na hesabu yako")
                refreshReports()
            }.onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    private val _activity = MutableStateFlow<List<AccountActivityRow>>(emptyList())
    val activity: StateFlow<List<AccountActivityRow>> = _activity.asStateFlow()

    fun loadActivity(accountId: String, from: Long = 0L, to: Long = Long.MAX_VALUE) {
        _activity.value = emptyList()
        viewModelScope.launch {
            repository.getAccountActivity(accountId, from, to).onSuccess { _activity.value = it }
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            val res = repository.deleteExpense(id)
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Expense deleted", "Matumizi yamefutwa")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    fun createInvoice(
        customerId: String?,
        customerName: String,
        customerPhone: String,
        items: List<InvoiceLineItem>
    ) {
        viewModelScope.launch {
            val res = repository.createInvoice(
                customerId = customerId,
                customerName = customerName,
                customerPhone = customerPhone,
                items = items
            )
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Invoice ${it.invoiceNumber} issued", "Ankara ${it.invoiceNumber} imetolewa")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    fun recordInvoicePayment(
        invoiceId: String,
        amount: Money,
        paymentMethod: PaymentMethod,
        reference: String?,
        description: String?
    ) {
        viewModelScope.launch {
            val res = repository.recordInvoicePayment(invoiceId, amount, paymentMethod, reference, description)
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Payment of ${amount.formatted} recorded", "Malipo ya ${amount.formatted} yamerekodiwa")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    /** Creates a supplier from inside another form and hands it back so it can be picked straight away. */
    fun createSupplierQuick(name: String, phone: String, terms: com.example.businessos.data.model.PartyTerms, onCreated: (SupplierEntity) -> Unit) {
        viewModelScope.launch {
            repository.createSupplier(name, phone, null, terms).onSuccess { onCreated(it) }
                .onFailure { _userMessage.value = it.localizedMessage ?: "Error" }
        }
    }

    fun updateSupplier(id: String, name: String, phone: String, terms: com.example.businessos.data.model.PartyTerms) {
        viewModelScope.launch {
            repository.updateSupplierDetails(id, name, phone, terms)
                .onSuccess { _userMessage.value = AppLanguageManager.tr("Saved", "Imehifadhiwa") }
                .onFailure { _userMessage.value = it.message ?: "Could not save" }
        }
    }

    /** Writes the books for a period to a spreadsheet file and opens the share sheet. */
    fun exportBooks(context: android.content.Context, from: Long, to: Long) {
        viewModelScope.launch {
            repository.booksCsv(from, to).mapCatching { csv ->
                val dir = java.io.File(context.cacheDir, "receipts").apply { mkdirs() }
                val file = java.io.File(dir, "books.csv").apply { writeText(csv) }
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("", uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { _userMessage.value = it.message ?: "Could not export" }
        }
    }

    fun createSupplier(name: String, phone: String, terms: com.example.businessos.data.model.PartyTerms) {
        viewModelScope.launch {
            val res = repository.createSupplier(name, phone, null, terms)
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Supplier ${it.name} added", "Msambazaji ${it.name} ameongezwa")
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    fun recordAccountTransfer(
        fromAccountCode: String,
        toAccountCode: String,
        amount: Money,
        reference: String?,
        description: String?
    ) {
        viewModelScope.launch {
            val res = repository.recordAccountTransfer(fromAccountCode, toAccountCode, amount, reference, description)
            res.onSuccess {
                _userMessage.value = AppLanguageManager.tr("Moved ${amount.formatted}", "Uhamisho wa ${amount.formatted} umekamilika")
                refreshReports()
            }.onFailure {
                _userMessage.value = it.localizedMessage ?: AppLanguageManager.tr("Something went wrong", "Hitilafu imetokea")
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }
}
