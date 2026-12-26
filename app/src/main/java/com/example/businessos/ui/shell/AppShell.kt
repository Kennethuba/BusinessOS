package com.example.businessos.ui.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.components.FullScreenForm
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewList
import com.example.businessos.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import com.example.businessos.ui.components.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.model.InvoiceStatus
import com.example.businessos.data.model.JobStage
import com.example.businessos.ui.warm.*
import com.example.businessos.ui.theme.Burgundy
import com.example.businessos.ui.theme.LeatherBrown
import com.example.businessos.ui.theme.LeatherOrange
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Permission
import com.example.businessos.data.model.Role
import com.example.businessos.data.model.RolePermissions
import com.example.businessos.ui.components.BackupRestoreHelper
import com.example.businessos.ui.home.HomeViewModel
import com.example.businessos.ui.theme.AmberAccent
import com.example.businessos.ui.theme.CardBackground
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.DarkSurface
import com.example.businessos.ui.theme.DarkSurfaceElevated
import com.example.businessos.ui.theme.TextOnAccent
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.theme.ThemeManager
import com.example.businessos.ui.util.AppLanguageManager
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class ShellTab { HOME, DATA_ENTRY, PENDINGS, MORE }

private data class Entry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

private const val PREFS = "app_settings"
private const val KEY_MORE_GRID = "more_grid_view"

/**
 * The app frame: a side drawer opened from the three-line button, and four bottom tabs
 * (Home, Data entry, Pending, More). In landscape a fifth "Go to" button is added to the
 * bottom bar that opens the same drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    viewModel: HomeViewModel,
    onSwitchCompany: () -> Unit,
    onNavigateToPos: () -> Unit,
    onNavigateToJobOrders: () -> Unit,
    onNavigateToDeni: () -> Unit,
    onNavigateToCrm: () -> Unit = {},
    onNavigateToPurchase: () -> Unit = {},
    onNavigateToAccounting: () -> Unit,
    onNavigateToStockAudit: () -> Unit,
    onNavigateToLayaway: () -> Unit,
    onNavigateToVehicleHistory: () -> Unit,
    onNavigateToStaff: () -> Unit,
    onNavigateToAuditLog: () -> Unit,
    onNavigateToManual: () -> Unit,
    onNavigateToSecurity: () -> Unit,
    onNavigateToReceipts: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    var backupMessage by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var pendingRestore by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null) }
    val restorePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pendingRestore = uri }
    pendingRestore?.let { uri ->
        FullScreenForm(
            onDismissRequest = { pendingRestore = null },
            title = { Text(AppLanguageManager.tr("Restore a backup", "Rudisha nakala"), fontWeight = FontWeight.Bold) },
            text = {
                Text(AppLanguageManager.tr(
                    "This replaces all data on this phone with the backup. The file is checked first, and your current data is kept if anything goes wrong. The app will restart.",
                    "Hii inabadilisha data yote kwenye simu hii na nakala. Faili hukaguliwa kwanza, na data yako ya sasa hubaki ikiwa kuna tatizo. Programu itaanza upya."
                ))
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    // Copying a database can take seconds: do it off the main thread so the app never freezes.
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        val r = BackupRestoreHelper.restoreDatabaseFromUri(context, uri)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            when (r) {
                                is BackupRestoreHelper.RestoreResult.Success -> {
                                    (context.applicationContext as com.example.businessos.BusinessOsApplication).authRepository.logout()
                                    BackupRestoreHelper.restartApp(context)
                                }
                                // The database was closed to try the restore, so start fresh with the old data.
                                is BackupRestoreHelper.RestoreResult.RolledBack -> {
                                    android.widget.Toast.makeText(context, r.reason, android.widget.Toast.LENGTH_LONG).show()
                                    BackupRestoreHelper.restartApp(context)
                                }
                                is BackupRestoreHelper.RestoreResult.Failure -> backupMessage = r.reason
                            }
                        }
                    }
                }) { Text(AppLanguageManager.tr("Restore", "Rudisha")) }
            }
        )
    }
    backupMessage?.let { msg ->
        FullScreenForm(
            onDismissRequest = { backupMessage = null },
            title = { Text(AppLanguageManager.tr("Backup", "Nakala"), fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } }
        )
    }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(ShellTab.HOME) }
    var salesJobsOpen by rememberSaveable { mutableStateOf(false) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val session by viewModel.session.collectAsState()
    val business by viewModel.currentBusiness.collectAsState()
    val jobCards by viewModel.jobCards.collectAsState()
    val sales by viewModel.sales.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val owingCustomers by viewModel.deniCustomers.collectAsState()
    val items by viewModel.items.collectAsState()
    val invoices by viewModel.invoices.collectAsState()
    val message by viewModel.message.collectAsState()

    val role = session?.activeRole ?: Role.VIEWER
    // A company is one of two kinds, chosen when it is created: an auto garage or a leather shop.
    val garageFlag = business?.isGarageEnabled ?: session?.isGarageEnabled ?: false
    val shopFlag = business?.isShopEnabled ?: session?.isShopEnabled ?: true
    val isGarage = garageFlag && !shopFlag
    val shopOn = !isGarage // selling (sales, layaway) belongs to the leather shop
    val jobsOn = true      // both kinds take orders: vehicle jobs, or customer and production orders
    val ordersLabel = if (isGarage) AppLanguageManager.tr("Job orders", "Kazi za wateja") else AppLanguageManager.tr("Orders", "Oda")
    val newOrderLabel = if (isGarage) AppLanguageManager.tr("New job order", "Kazi mpya") else AppLanguageManager.tr("New order", "Oda mpya")
    val companyName = business?.name ?: session?.activeBusinessName ?: ""
    var showUpdate by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showUpdate) com.example.businessos.ui.components.UpdateForm(onClose = { showUpdate = false })
    // Once each time the app is opened, look for a newer build and offer it: update now or later.
    var offer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.example.businessos.util.AppUpdater.Info?>(null) }
    LaunchedEffect(Unit) {
        if (!updateOfferedThisLaunch) {
            updateOfferedThisLaunch = true
            val latest = com.example.businessos.util.AppUpdater.latest()
            if (latest != null && latest.versionCode > com.example.businessos.util.AppUpdater.installedVersion(context)) offer = latest
        }
    }
    offer?.let { o ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { offer = null },
            title = { Text(AppLanguageManager.tr("Update available", "Sasisho linapatikana"), fontWeight = FontWeight.Bold) },
            text = { Text(AppLanguageManager.tr("A new version (build ${o.versionCode}) is ready. Your data stays on the phone.", "Toleo jipya (build ${o.versionCode}) liko tayari. Data yako inabaki kwenye simu.")) },
            confirmButton = { com.example.businessos.ui.components.Button(onClick = { offer = null; showUpdate = true }) { Text(AppLanguageManager.tr("Update now", "Sasisha sasa")) } },
            dismissButton = { TextButton(onClick = { offer = null }) { Text(AppLanguageManager.tr("Later", "Baadaye")) } }
        )
    }
    var showColours by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showColours) {
        FullScreenForm(
            onDismissRequest = { showColours = false },
            title = { Text(AppLanguageManager.tr("Colour", "Rangi"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(AppLanguageManager.tr("Pick a colour that matches your logo.", "Chagua rangi inayolingana na nembo yako."))
                    com.example.businessos.ui.theme.AccentTheme.values().forEach { t ->
                        val picked = ThemeManager.accent.value == t
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth().clickable { ThemeManager.setAccent(context, t) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier.size(32.dp).background(t.main, androidx.compose.foundation.shape.CircleShape)
                            )
                            androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
                            Text(AppLanguageManager.tr(t.label, t.swLabel), modifier = Modifier.weight(1f), fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal)
                            if (picked) Icon(Icons.Default.Check, contentDescription = null)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showColours = false }) { Text(AppLanguageManager.tr("Done", "Sawa")) } }
        )
    }
    var showDelete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var deleteTyped by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var deleteError by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val deleteScope = androidx.compose.runtime.rememberCoroutineScope()
    if (showDelete) {
        FullScreenForm(
            onDismissRequest = { showDelete = false; deleteTyped = ""; deleteError = null },
            title = { Text(AppLanguageManager.tr("Delete company", "Futa kampuni"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(AppLanguageManager.tr(
                        "This permanently deletes $companyName and all its sales, stock, customers and accounts. Make a backup first. Type the company name to confirm.",
                        "Hii inafuta $companyName na mauzo yote, akiba, wateja na hesabu zake milele. Fanya nakala kwanza. Andika jina la kampuni kuthibitisha."
                    ))
                    androidx.compose.material3.OutlinedTextField(
                        value = deleteTyped,
                        onValueChange = { deleteTyped = it },
                        label = { Text(AppLanguageManager.tr("Company name", "Jina la kampuni")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    )
                    deleteError?.let { Text(it, color = StatusRed, modifier = Modifier.padding(top = 8.dp)) }
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false; deleteTyped = ""; deleteError = null }) { Text(AppLanguageManager.tr("Cancel", "Ghairi")) } },
            confirmButton = {
                TextButton(
                    enabled = deleteTyped.trim() == companyName && companyName.isNotEmpty(),
                    onClick = {
                        val id = session?.activeBusinessId ?: return@TextButton
                        val app = context.applicationContext as com.example.businessos.BusinessOsApplication
                        deleteScope.launch {
                            app.authRepository.deleteBusiness(id, deleteTyped)
                                .onSuccess { showDelete = false; deleteTyped = ""; onSwitchCompany() }
                                .onFailure { deleteError = it.message }
                        }
                    }
                ) { Text(AppLanguageManager.tr("Delete", "Futa"), color = StatusRed) }
            }
        )
    }
    fun can(permission: Permission) = RolePermissions.has(role, permission)

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    /** Closes the drawer, then runs the action. */
    fun go(action: () -> Unit) {
        scope.launch { drawerState.close() }
        action()
    }

    // ---- numbers for Home ----
    val dayStart = startOfToday()
    val salesToday = Money(sales.filter { !it.isVoided && it.createdAt >= dayStart }.sumOf { it.totalCents })
    val expensesToday = Money(expenses.filter { !it.isVoided && it.createdAt >= dayStart }.sumOf { it.amountCents })
    val owedTotal = Money(owingCustomers.filter { it.balanceCents > 0 }.sumOf { it.balanceCents })

    // ---- pending list ----
    val pendings = buildList {
        val owing = owingCustomers.filter { it.balanceCents > 0 }
        if (owing.isNotEmpty() && can(Permission.TAKE_PAYMENT)) {
            add(
                Entry(
                    AppLanguageManager.tr("Customers who owe you", "Wateja wanaodaiwa"),
                    "${owing.size} - ${Money(owing.sumOf { it.balanceCents }).format()}",
                    Icons.Default.People, onNavigateToDeni
                )
            )
        }
        if (jobsOn) {
            val open = jobCards.filter { !it.isVoided && it.stage != JobStage.INVOICED && it.stage != JobStage.CANCELLED }
            if (open.isNotEmpty()) {
                val waiting = open.count { it.stage == JobStage.AWAITING_APPROVAL }
                val detail = if (waiting > 0) {
                    AppLanguageManager.tr("${open.size} open, $waiting waiting for approval", "${open.size} wazi, $waiting zinasubiri idhini")
                } else {
                    AppLanguageManager.tr("${open.size} open", "${open.size} wazi")
                }
                add(Entry(AppLanguageManager.tr("Orders in progress", "Kazi zinazoendelea"), detail, Icons.Default.Build, onNavigateToJobOrders))
            }
        }
        if (can(Permission.STOCK_TAKE_ADJUST)) {
            val low = items.filter { it.isActive && it.stockQty <= it.lowStockThreshold }
            if (low.isNotEmpty()) {
                add(
                    Entry(
                        AppLanguageManager.tr("Running low on stock", "Akiba inaisha"),
                        AppLanguageManager.tr("${low.size} items", "bidhaa ${low.size}"),
                        Icons.Default.Inventory2, onNavigateToStockAudit
                    )
                )
            }
        }
        if (can(Permission.VIEW_FINANCIAL_REPORTS)) {
            val unpaid = invoices.filter {
                it.balanceDueCents > 0 &&
                    (it.status == InvoiceStatus.UNPAID || it.status == InvoiceStatus.PARTIALLY_PAID || it.status == InvoiceStatus.OVERDUE)
            }
            if (unpaid.isNotEmpty()) {
                add(
                    Entry(
                        AppLanguageManager.tr("Unpaid invoices", "Ankara zisizolipwa"),
                        "${unpaid.size} - ${Money(unpaid.sumOf { it.balanceDueCents }).format()}",
                        Icons.Default.Receipt, onNavigateToAccounting
                    )
                )
            }
        }
    }

    // ---- data entry list ----
    val dataEntries = buildList {
        if (shopOn && can(Permission.MAKE_SALE)) {
            add(Entry(AppLanguageManager.tr("New sale", "Mauzo mapya"), AppLanguageManager.tr("Sell items", "Uza bidhaa"), Icons.Default.AddShoppingCart, onNavigateToPos))
        }
        if (can(Permission.EDIT_STOCK)) {
            add(Entry(AppLanguageManager.tr("New purchase", "Ununuzi mpya"), AppLanguageManager.tr("Buy stock from a supplier", "Nunua akiba kwa msambazaji"), Icons.Default.Inventory2, onNavigateToPurchase))
        }
        if (jobsOn && can(Permission.INTAKE_JOB)) {
            add(Entry(newOrderLabel, if (isGarage) AppLanguageManager.tr("Repair a customer's vehicle", "Tengeneza gari la mteja") else AppLanguageManager.tr("For a customer, or to make stock", "Ya mteja, au ya kutengeneza akiba"), Icons.Default.Build, onNavigateToJobOrders))
        }
        if (can(Permission.CREATE_CUSTOMER) || can(Permission.TAKE_PAYMENT)) {
            add(Entry(AppLanguageManager.tr("Customers and payments", "Wateja na malipo"), AppLanguageManager.tr("Add a customer, record a payment", "Ongeza mteja, rekodi malipo"), Icons.Default.People, onNavigateToDeni))
        }
        if (can(Permission.CREATE_CUSTOMER)) {
            add(Entry(AppLanguageManager.tr("Customer relations (CRM)", "Uhusiano na wateja (CRM)"), AppLanguageManager.tr("History, follow-ups, WhatsApp and social links", "Historia, kufuatilia, WhatsApp na mitandao"), Icons.Default.People, onNavigateToCrm))
        }
        if (can(Permission.STOCK_TAKE_ADJUST) || can(Permission.EDIT_STOCK)) {
            add(Entry(if (isGarage) AppLanguageManager.tr("Spare parts", "Vipuri") else AppLanguageManager.tr("Stock", "Akiba"), AppLanguageManager.tr("Add items, buy stock, count", "Ongeza bidhaa, nunua akiba, hesabu"), Icons.Default.Inventory2, onNavigateToStockAudit))
        }
        if (can(Permission.RECORD_EXPENSE)) {
            add(Entry(AppLanguageManager.tr("Purchases and expenses", "Manunuzi na gharama"), AppLanguageManager.tr("Suppliers, bills, expenses", "Wasambazaji, bili, gharama"), Icons.Default.ShoppingCart, onNavigateToAccounting))
        }
        if (can(Permission.VIEW_FINANCIAL_REPORTS) || can(Permission.MAKE_SALE) || can(Permission.TAKE_PAYMENT)) {
            add(Entry(AppLanguageManager.tr("Receipts", "Risiti"), AppLanguageManager.tr("Find and share a receipt", "Tafuta na tuma risiti"), Icons.Default.Receipt, onNavigateToReceipts))
        }
        if (can(Permission.VIEW_FINANCIAL_REPORTS)) {
            add(Entry(AppLanguageManager.tr("Invoices", "Ankara"), AppLanguageManager.tr("Invoices, cashbook", "Ankara, daftari la pesa"), Icons.Default.Receipt, onNavigateToAccounting))
        }
    }


    // ---- Warm Craft dashboard data ----
    val nowMs = System.currentTimeMillis()
    val monthStart = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val lastMonthStart = Calendar.getInstance().apply { timeInMillis = monthStart; add(Calendar.MONTH, -1) }.timeInMillis
    val elapsedMs = nowMs - monthStart
    val liveSales = sales.filter { !it.isVoided }
    val liveExpenses = expenses.filter { !it.isVoided }
    fun cumulative(points: List<Pair<Long, Long>>): List<Long> {
        val days = (((nowMs - monthStart) / 86_400_000L).toInt() + 1).coerceAtLeast(2)
        val arr = LongArray(days)
        points.forEach { (t, v) -> if (t >= monthStart) arr[((t - monthStart) / 86_400_000L).toInt().coerceIn(0, days - 1)] += v }
        var run = 0L
        return arr.map { run += it; run }
    }
    fun trendPct(cur: Long, prev: Long): Int? = if (prev <= 0L) null else (((cur - prev) * 100) / prev).toInt()
    val salesMtdCents = liveSales.filter { it.createdAt >= monthStart }.sumOf { it.totalCents }
    val salesPrevCents = liveSales.filter { it.createdAt >= lastMonthStart && it.createdAt < lastMonthStart + elapsedMs }.sumOf { it.totalCents }
    val costMtdCents = liveExpenses.filter { it.createdAt >= monthStart }.sumOf { it.amountCents }
    val costPrevCents = liveExpenses.filter { it.createdAt >= lastMonthStart && it.createdAt < lastMonthStart + elapsedMs }.sumOf { it.amountCents }
    val moneyCards = buildList {
        if (can(Permission.VIEW_FINANCIAL_REPORTS) || can(Permission.MAKE_SALE)) {
            add(DashMoney(AppLanguageManager.tr("Sales (this month)", "Mauzo (mwezi huu)"), Money(salesMtdCents), cumulative(liveSales.map { it.createdAt to it.totalCents }), trendPct(salesMtdCents, salesPrevCents), true))
        }
        if (can(Permission.VIEW_FINANCIAL_REPORTS)) {
            add(DashMoney(AppLanguageManager.tr("Costs (this month)", "Gharama (mwezi huu)"), Money(costMtdCents), cumulative(liveExpenses.map { it.createdAt to it.amountCents }), trendPct(costMtdCents, costPrevCents), false))
        }
    }
    val liveJobs = jobCards.filter { !it.isVoided }
    val openJobs = liveJobs.filter { it.stage != JobStage.INVOICED && it.stage != JobStage.CANCELLED }
    val inWork = openJobs.count { it.stage != JobStage.INTAKE && it.stage != JobStage.COMPLETED }
    val doneToday = liveJobs.count { (it.stage == JobStage.COMPLETED || it.stage == JobStage.INVOICED) && it.updatedAt >= dayStart }
    val dashStats = buildList {
        if (isGarage) {
            add(AppLanguageManager.tr("Booked", "Zilizopokelewa") to "${openJobs.count { it.stage == JobStage.INTAKE }}")
            add(AppLanguageManager.tr("In service", "Zinatengenezwa") to "$inWork")
        } else {
            add(AppLanguageManager.tr("Orders", "Oda") to "${openJobs.size}")
            add(AppLanguageManager.tr("In production", "Zinatengenezwa") to "$inWork")
        }
        add(AppLanguageManager.tr("Completed", "Zilizokamilika") to "$doneToday")
        if (can(Permission.VIEW_FINANCIAL_REPORTS) || can(Permission.MAKE_SALE)) add(AppLanguageManager.tr("Today's sales", "Mauzo ya leo") to salesToday.formatted)
    }
    val stageOrder = listOf(JobStage.INTAKE, JobStage.DIAGNOSIS, JobStage.PARTS_ASSIGNED, JobStage.AWAITING_APPROVAL, JobStage.IN_PROGRESS, JobStage.COMPLETED)
    val garageIcons = listOf(Icons.Default.DirectionsCar, Icons.Default.Search, Icons.Default.Settings, Icons.Default.Assignment, Icons.Default.Handyman, Icons.Default.CheckCircle)
    val leatherIcons = listOf(Icons.Default.Assignment, Icons.Default.Inventory2, Icons.Default.ContentCut, Icons.Default.Edit, Icons.Default.Brush, Icons.Default.CheckCircle)
    val stageTints = listOf(Burgundy, LeatherBrown, LeatherOrange, Burgundy, LeatherBrown, com.example.businessos.ui.theme.StatusGreen)
    val dashStages = stageOrder.mapIndexed { i, st ->
        DashStage(stageLabel(st, isGarage), openJobs.count { it.stage == st }, if (isGarage) garageIcons[i] else leatherIcons[i], stageTints[i])
    }
    val dashProgress = if (openJobs.isEmpty()) 0f else openJobs.map { stageOrder.indexOf(it.stage).coerceAtLeast(0) }.average().toFloat() / (stageOrder.size - 1)
    fun stageColor(st: JobStage): androidx.compose.ui.graphics.Color = when (st) {
        JobStage.COMPLETED, JobStage.INVOICED -> com.example.businessos.ui.theme.StatusGreen
        JobStage.IN_PROGRESS -> Burgundy
        JobStage.CANCELLED -> TextSecondary
        else -> LeatherOrange
    }
    val timeFmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
    val dashRows = liveJobs.sortedByDescending { it.updatedAt }.take(4).map { j ->
        if (isGarage) {
            val car = listOf(j.vehicleMake, j.vehicleModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { j.vehiclePlate }
            DashRow(car, if (car == j.vehiclePlate) "" else j.vehiclePlate, stageLabel(j.stage, true), stageColor(j.stage), timeFmt.format(java.util.Date(j.updatedAt)), Icons.Default.DirectionsCar)
        } else {
            DashRow(j.jobNumber, j.vehiclePlate, stageLabel(j.stage, false), stageColor(j.stage), "", Icons.Default.Assignment)
        }
    }

    // ---- Landing page data ----
    val yStart = dayStart - 86_400_000L
    val salesYesterdayCents = sales.filter { !it.isVoided && it.createdAt in yStart until dayStart }.sumOf { it.totalCents }
    val expensesYesterdayCents = expenses.filter { !it.isVoided && it.createdAt in yStart until dayStart }.sumOf { it.amountCents }
    fun vsYesterday(now: Long, before: Long): String =
        if (before <= 0L) AppLanguageManager.tr("today", "leo") else {
            val pct = ((now - before) * 100 / before).toInt()
            (if (pct >= 0) "+" else "") + "$pct%"
        }
    val owingList = owingCustomers.filter { it.balanceCents > 0 }
    val canMoney = can(Permission.VIEW_FINANCIAL_REPORTS) || can(Permission.MAKE_SALE)
    val summary by viewModel.summary.collectAsState()
    val homePeriod by viewModel.period.collectAsState()
    val zero = Money.ZERO
    val homeTiles = buildList {
        val sm = summary
        if (canMoney) add(HomeTile(AppLanguageManager.tr("Sales", "Mauzo"), (sm?.sales ?: zero).formatCompact(), "", null))
        if (can(Permission.EDIT_STOCK) || can(Permission.VIEW_FINANCIAL_REPORTS)) add(HomeTile(AppLanguageManager.tr("Purchases", "Manunuzi"), (sm?.purchases ?: zero).formatCompact(), "", null))
        if (can(Permission.VIEW_FINANCIAL_REPORTS)) {
            add(HomeTile(AppLanguageManager.tr("Money in", "Pesa zilizoingia"), (sm?.moneyIn ?: zero).formatCompact(), "", null))
            add(HomeTile(AppLanguageManager.tr("Money out", "Pesa zilizotoka"), (sm?.moneyOut ?: zero).formatCompact(), "", null))
            val pr = sm?.profit ?: zero
            add(HomeTile(AppLanguageManager.tr("Income statement", "Faida au hasara"), pr.formatCompact(), if (pr >= zero) AppLanguageManager.tr("profit", "faida") else AppLanguageManager.tr("loss", "hasara"), pr >= zero))
            add(HomeTile(AppLanguageManager.tr("You owe", "Unadaiwa"), (sm?.youOwe ?: zero).formatCompact(), AppLanguageManager.tr("now", "sasa"), null))
            add(HomeTile(AppLanguageManager.tr("Owed to you", "Unadai"), (sm?.owedToYou ?: zero).formatCompact(), AppLanguageManager.tr("now", "sasa"), null))
        }
    }
    val lowItems = items.filter { it.isActive && it.stockQty <= it.lowStockThreshold }
    val openOrders = jobCards.filter { !it.isVoided && it.stage != JobStage.INVOICED && it.stage != JobStage.CANCELLED }
    val homeAttention = buildList {
        if (can(Permission.STOCK_TAKE_ADJUST) && lowItems.isNotEmpty()) add(HomeAttention(AppLanguageManager.tr("Low stock", "Akiba inaisha"), AppLanguageManager.tr("${lowItems.size} items", "bidhaa ${lowItems.size}"), Icons.Default.Inventory2, com.example.businessos.ui.theme.StatusAmber, onNavigateToStockAudit))
        if (can(Permission.TAKE_PAYMENT) && owingList.isNotEmpty()) add(HomeAttention(AppLanguageManager.tr("Payments due", "Malipo yanayodaiwa"), AppLanguageManager.tr("${owingList.size} customers", "wateja ${owingList.size}"), Icons.Default.People, AmberAccent, onNavigateToDeni))
        if (openOrders.isNotEmpty()) add(HomeAttention(ordersLabel, AppLanguageManager.tr("${openOrders.size} open", "${openOrders.size} wazi"), Icons.Default.Build, AmberAccent, onNavigateToJobOrders))
    }
    val homeQuick = buildList {
        if (can(Permission.STOCK_TAKE_ADJUST) || can(Permission.EDIT_STOCK)) add(HomeQuick(if (isGarage) AppLanguageManager.tr("Spare parts summary", "Muhtasari wa vipuri") else AppLanguageManager.tr("Stock summary", "Muhtasari wa akiba"), Icons.Default.Inventory2, onNavigateToStockAudit))
        if (can(Permission.EDIT_STOCK)) add(HomeQuick(AppLanguageManager.tr("New purchase", "Ununuzi mpya"), Icons.Default.AddShoppingCart, onNavigateToPurchase))
        if (can(Permission.VIEW_FINANCIAL_REPORTS)) add(HomeQuick(AppLanguageManager.tr("Reports", "Ripoti"), Icons.Default.Assessment, onNavigateToAccounting))
        if (can(Permission.VIEW_FINANCIAL_REPORTS) || can(Permission.MAKE_SALE) || can(Permission.TAKE_PAYMENT)) add(HomeQuick(AppLanguageManager.tr("Payments and receipts", "Malipo na risiti"), Icons.Default.Receipt, onNavigateToReceipts))
    }
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greetingText = when { hour < 12 -> AppLanguageManager.tr("Good morning", "Habari za asubuhi"); hour < 17 -> AppLanguageManager.tr("Good afternoon", "Habari za mchana"); else -> AppLanguageManager.tr("Good evening", "Habari za jioni") }
    val firstName = (session?.name ?: "").trim().split(" ").firstOrNull().orEmpty()
    val canSell = shopOn && can(Permission.MAKE_SALE)
    val canOrder = jobsOn && can(Permission.INTAKE_JOB)
    val primaryLabel: String? = if (canSell) AppLanguageManager.tr("New sale", "Mauzo mapya") else if (canOrder) newOrderLabel else null
    val primaryAction: () -> Unit = if (canSell) onNavigateToPos else onNavigateToJobOrders

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = DarkSurface) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
                        com.example.businessos.ui.components.BusinessLogo(session?.activeBusinessId, size = 56.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = companyName,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = role.name.lowercase().replaceFirstChar { it.uppercase() },
                            fontSize = 14.sp,
                            color = TextSecondary
                        )
                    }
                    HorizontalDivider(color = CardBorder)
                    Spacer(Modifier.height(8.dp))

                    DrawerItem(Icons.Default.Business, AppLanguageManager.tr("Companies", "Kampuni")) { go(onSwitchCompany) }

                    if ((shopOn && can(Permission.MAKE_SALE)) || (jobsOn && can(Permission.INTAKE_JOB))) {
                        DrawerItem(
                            icon = Icons.Default.Storefront,
                            label = if (isGarage) ordersLabel else AppLanguageManager.tr("Sales and orders", "Mauzo na oda"),
                            trailing = if (salesJobsOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore
                        ) { salesJobsOpen = !salesJobsOpen }
                        if (salesJobsOpen) {
                            if (shopOn && can(Permission.MAKE_SALE)) {
                                DrawerItem(Icons.Default.AddShoppingCart, AppLanguageManager.tr("Sales", "Mauzo"), indent = true) { go(onNavigateToPos) }
                            }
                            if (jobsOn && can(Permission.INTAKE_JOB)) {
                                DrawerItem(Icons.Default.Build, ordersLabel, indent = true) { go(onNavigateToJobOrders) }
                            }
                        }
                    }

                    if (can(Permission.RECORD_EXPENSE)) {
                        DrawerItem(Icons.Default.ShoppingCart, AppLanguageManager.tr("Purchases", "Manunuzi")) { go(onNavigateToAccounting) }
                    }
                    if (can(Permission.MANAGE_STAFF)) {
                        DrawerItem(Icons.Default.People, AppLanguageManager.tr("Users", "Watumiaji")) { go(onNavigateToStaff) }
                    }
                    DrawerItem(Icons.Default.Settings, AppLanguageManager.tr("Settings", "Mipangilio")) {
                        go { tab = ShellTab.MORE }
                    }

                    HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.businessos.ui.components.Choice(
                            AppLanguageManager.tr("Look", "Mwonekano"),
                            listOf(
                                "0" to AppLanguageManager.tr("Like my phone", "Kama simu yangu"),
                                "1" to AppLanguageManager.tr("Light", "Mwanga"),
                                "2" to AppLanguageManager.tr("Dark", "Giza")
                            ),
                            ThemeManager.mode.value.toString(),
                            { ThemeManager.setMode(context, it.toInt()) }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = DarkBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (tab != ShellTab.HOME) TopAppBar(
                    title = {
                        Text(
                            text = when (tab) {
                                ShellTab.HOME -> AppLanguageManager.tr("Home", "Mwanzo")
                                ShellTab.DATA_ENTRY -> AppLanguageManager.tr("Work", "Kazi")
                                ShellTab.PENDINGS -> AppLanguageManager.tr("Pending", "Yanayosubiri")
                                ShellTab.MORE -> AppLanguageManager.tr("More", "Zaidi")
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = AppLanguageManager.tr("Menu", "Menyu"))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DarkSurface,
                        titleContentColor = TextPrimary,
                        navigationIconContentColor = TextPrimary,
                        actionIconContentColor = TextPrimary
                    )
                )
            },
            bottomBar = {
                Box(Modifier.fillMaxWidth()) {
                    Column {
                        Spacer(Modifier.height(26.dp))
                        NavigationBar(containerColor = DarkSurface, modifier = Modifier.shadow(10.dp, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))) {
                            ShellNavItem(tab == ShellTab.HOME, Icons.Default.Home, AppLanguageManager.tr("Home", "Mwanzo")) { tab = ShellTab.HOME }
                            ShellNavItem(tab == ShellTab.DATA_ENTRY, Icons.Default.EditNote, if (shopOn) AppLanguageManager.tr("Sales", "Mauzo") else AppLanguageManager.tr("Work", "Kazi")) { tab = ShellTab.DATA_ENTRY }
                            Spacer(Modifier.weight(0.8f))
                            if (can(Permission.VIEW_FINANCIAL_REPORTS)) ShellNavItem(false, Icons.Default.Assessment, AppLanguageManager.tr("Reports", "Ripoti")) { onNavigateToAccounting() }
                            ShellNavItem(tab == ShellTab.MORE, Icons.Default.MoreHoriz, AppLanguageManager.tr("More", "Zaidi")) { tab = ShellTab.MORE }
                        }
                    }
                    if (primaryLabel != null) {
                        Box(
                            Modifier.align(Alignment.TopCenter).size(62.dp).shadow(8.dp, androidx.compose.foundation.shape.CircleShape)
                                .background(AmberAccent, androidx.compose.foundation.shape.CircleShape).clickable { primaryAction() },
                            contentAlignment = Alignment.Center
                        ) { Text("+", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Light) }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (tab) {
                    ShellTab.HOME -> HomeDashboard(
                        appName = "BusinessOS",
                        companyName = companyName,
                        greeting = greetingText,
                        userName = firstName,
                        tagline = AppLanguageManager.tr("Manage your shop. Keep growing.", "Simamia biashara yako. Endelea kukua."),
                        primaryLabel = primaryLabel,
                        onPrimary = primaryAction,
                        tiles = homeTiles,
                        period = homePeriod,
                        onPeriod = viewModel::setPeriod,
                        attention = homeAttention,
                        quick = homeQuick,
                        onMenu = { scope.launch { drawerState.open() } },
                        onViewAll = { tab = ShellTab.PENDINGS }
                    )

                    ShellTab.DATA_ENTRY -> EntryGrid(dataEntries)

                    ShellTab.PENDINGS -> PendingContent(pendings)

                    ShellTab.MORE -> MoreContent(
                        shopOn = shopOn,
                        jobsOn = jobsOn,
                        role = role,
                        canEditSettings = can(Permission.EDIT_BUSINESS_SETTINGS),
                        onSetModules = viewModel::setModules,
                        entries = buildList {
                            add(Entry(AppLanguageManager.tr("Companies", "Kampuni"), AppLanguageManager.tr("Switch or add a company", "Badilisha au ongeza kampuni"), Icons.Default.Business, onSwitchCompany))
                            if (can(Permission.EDIT_BUSINESS_SETTINGS)) {
                                add(Entry(AppLanguageManager.tr("Company profile", "Wasifu wa kampuni"), AppLanguageManager.tr("Name, logo, phone, address", "Jina, nembo, simu, anwani"), Icons.Default.Business, onNavigateToProfile))
                            }
                            if (can(Permission.MANAGE_STAFF)) {
                                add(Entry(AppLanguageManager.tr("Users", "Watumiaji"), AppLanguageManager.tr("Staff and roles", "Wafanyakazi na majukumu"), Icons.Default.People, onNavigateToStaff))
                            }
                            if (can(Permission.VIEW_FINANCIAL_REPORTS)) {
                                add(Entry(AppLanguageManager.tr("Reports", "Ripoti"), AppLanguageManager.tr("Cashbook, profit, ledger", "Daftari la pesa, faida"), Icons.Default.Assessment, onNavigateToAccounting))
                            }
                            if (shopOn && can(Permission.MAKE_SALE)) {
                                add(Entry(AppLanguageManager.tr("Layaway", "Awali"), AppLanguageManager.tr("Pay in instalments", "Lipa kidogo kidogo"), Icons.Default.Receipt, onNavigateToLayaway))
                            }
                            if (isGarage) {
                                add(Entry(AppLanguageManager.tr("Vehicle history", "Historia ya gari"), AppLanguageManager.tr("Find past jobs", "Tafuta kazi za zamani"), Icons.Default.Build, onNavigateToVehicleHistory))
                            }
                            if (can(Permission.BACKUP_RESTORE)) {
                                add(Entry(AppLanguageManager.tr("Backup", "Hifadhi nakala"), AppLanguageManager.tr("Save a copy of your data", "Hifadhi nakala ya data"), Icons.Default.CloudUpload) {
                                    val app = context.applicationContext as com.example.businessos.BusinessOsApplication
                                    BackupRestoreHelper.exportDatabaseBackup(context, app.database)?.let { backupMessage = it }
                                })
                                add(Entry(AppLanguageManager.tr("Restore", "Rudisha nakala"), AppLanguageManager.tr("Replace data with a backup file", "Badilisha data na nakala"), Icons.Default.CloudUpload) {
                                    restorePicker.launch(arrayOf("*/*"))
                                })
                            }
                            if (role == Role.OWNER) {
                                add(Entry(AppLanguageManager.tr("Delete company", "Futa kampuni"), AppLanguageManager.tr("Remove this company and its data", "Ondoa kampuni hii na data yake"), Icons.Default.Security) { showDelete = true })
                            }
                            add(Entry(AppLanguageManager.tr("Security", "Usalama"), AppLanguageManager.tr("PIN and auto-lock", "PIN na kufunga"), Icons.Default.Lock, onNavigateToSecurity))
                            if (role == Role.OWNER) {
                                add(Entry(AppLanguageManager.tr("Activity log", "Kumbukumbu"), AppLanguageManager.tr("Who did what", "Nani alifanya nini"), Icons.Default.Security, onNavigateToAuditLog))
                            }
                            add(Entry(
                                AppLanguageManager.tr("Language", "Lugha"),
                                if (AppLanguageManager.isEnglish()) "English" else "Kiswahili",
                                Icons.Default.Translate
                            ) { AppLanguageManager.toggleLanguage(context) })
                            add(Entry(
                                AppLanguageManager.tr("Colour", "Rangi"),
                                AppLanguageManager.tr(ThemeManager.accent.value.label, ThemeManager.accent.value.swLabel),
                                Icons.Default.Palette
                            ) { showColours = true })
                            add(Entry(
                                AppLanguageManager.tr("Light or dark", "Mwanga au giza"),
                                if (ThemeManager.isDarkMode.value) AppLanguageManager.tr("Dark", "Giza") else AppLanguageManager.tr("Light", "Mwanga"),
                                if (ThemeManager.isDarkMode.value) Icons.Default.DarkMode else Icons.Default.LightMode
                            ) { ThemeManager.toggleTheme(context) })
                            add(Entry(
                                AppLanguageManager.tr("App update", "Sasisho la programu"),
                                AppLanguageManager.tr("Version", "Toleo") + " " + com.example.businessos.util.AppUpdater.installedName(context),
                                Icons.Default.CloudUpload
                            ) { showUpdate = true })
                            add(Entry(AppLanguageManager.tr("User guide", "Mwongozo"), AppLanguageManager.tr("How to use the app", "Jinsi ya kutumia"), Icons.Default.MenuBook, onNavigateToManual))
                        }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    indent: Boolean = false,
    trailing: ImageVector? = null,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        selected = false,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null, tint = AmberAccent) },
        label = { Text(label, fontSize = 16.sp, color = TextPrimary) },
        badge = if (trailing != null) {
            { Icon(trailing, contentDescription = null, tint = TextSecondary) }
        } else null,
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .padding(start = if (indent) 24.dp else 0.dp)
    )
}

@Composable
private fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Burgundy,
    selectedTextColor = Burgundy,
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary,
    indicatorColor = androidx.compose.ui.graphics.Color.Transparent
)

@Composable
private fun androidx.compose.foundation.layout.RowScope.ShellNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label, fontSize = 14.sp, maxLines = 1) },
        colors = navItemColors()
    )
}

@Composable
private fun HomeContent(
    isLandscape: Boolean,
    salesToday: Money,
    expensesToday: Money,
    owed: Money,
    showNewSale: Boolean,
    showNewJob: Boolean,
    newOrderLabel: String,
    attentionCount: Int,
    canSeeReports: Boolean,
    canSeeSalesToday: Boolean,
    onNewSale: () -> Unit,
    onNewJob: () -> Unit,
    onSeeAttention: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val metrics = buildList {
            if (canSeeSalesToday) add(AppLanguageManager.tr("Sales today", "Mauzo ya leo") to salesToday)
            if (canSeeReports) {
                add(AppLanguageManager.tr("Spent today", "Matumizi ya leo") to expensesToday)
                add(AppLanguageManager.tr("Owed to you", "Unaodai") to owed)
            }
        }
        if (metrics.isNotEmpty()) {
            if (isLandscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    metrics.forEach { (label, value) -> MetricCard(label, value, Modifier.weight(1f)) }
                }
            } else {
                metrics.forEach { (label, value) -> MetricCard(label, value, Modifier.fillMaxWidth()) }
            }
        }

        if (showNewSale) {
            BigButton(AppLanguageManager.tr("New sale", "Mauzo mapya"), Icons.Default.AddShoppingCart, onNewSale)
        }
        if (showNewJob) {
            BigButton(newOrderLabel, Icons.Default.Build, onNewJob)
        }

        if (attentionCount > 0) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeeAttention() },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = CardBackground),
                border = BorderStroke(1.dp, AmberAccent)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PendingActions, contentDescription = null, tint = AmberAccent)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        AppLanguageManager.tr("$attentionCount things need your attention", "Mambo $attentionCount yanahitaji umakini wako"),
                        fontSize = 16.sp,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: Money, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, fontSize = 14.sp, color = TextSecondary)
            Spacer(Modifier.height(4.dp))
            Text(value.format(), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun BigButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = TextOnAccent)
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EntryGrid(entries: List<Entry>) {
    if (entries.isEmpty()) {
        EmptyNote(AppLanguageManager.tr("Nothing to add with your role.", "Hakuna cha kuongeza kwa jukumu lako."))
        return
    }
    LazyVerticalGrid(
        columns = com.example.businessos.ui.components.fitCells(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        gridItems(entries) { EntryCard(it) }
    }
}

@Composable
private fun EntryCard(entry: Entry) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { entry.onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(entry.icon, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(10.dp))
            Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(entry.subtitle, fontSize = 14.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun EntryRow(entry: Entry) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { entry.onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(entry.icon, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(entry.subtitle, fontSize = 14.sp, color = TextSecondary)
            }
            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextSecondary)
        }
    }
}

@Composable
private fun PendingContent(pendings: List<Entry>) {
    if (pendings.isEmpty()) {
        EmptyNote(AppLanguageManager.tr("Nothing pending. You are up to date.", "Hakuna kinachosubiri. Uko sawa."))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(pendings) { EntryRow(it) }
    }
}

@Composable
private fun MoreContent(
    shopOn: Boolean,
    jobsOn: Boolean,
    role: Role,
    canEditSettings: Boolean,
    onSetModules: (Boolean, Boolean) -> Unit,
    entries: List<Entry>
) {
    val context = LocalContext.current
    var gridView by remember {
        mutableStateOf(
            try {
                context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean(KEY_MORE_GRID, true)
            } catch (e: Exception) {
                true
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                AppLanguageManager.tr("Settings and tools", "Mipangilio na zana"),
                fontSize = 14.sp,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                gridView = !gridView
                try {
                    context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_MORE_GRID, gridView).apply()
                } catch (e: Exception) {
                    // remembering the choice is a convenience only
                }
            }) {
                Icon(
                    if (gridView) Icons.Default.ViewList else Icons.Default.GridView,
                    contentDescription = if (gridView) AppLanguageManager.tr("List view", "Orodha") else AppLanguageManager.tr("Grid view", "Gridi"),
                    tint = AmberAccent
                )
            }
        }

        val header: @Composable () -> Unit = {
            // The kind of company is fixed when it is created, so there are no switches here.
        }

        if (gridView) {
            LazyVerticalGrid(
                columns = com.example.businessos.ui.components.fitCells(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (canEditSettings) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { header() }
                }
                gridItems(entries) { EntryCard(it) }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (canEditSettings) {
                    item { header() }
                }
                items(entries) { EntryRow(it) }
            }
        }
    }
}

@Composable
private fun ModulesCard(shopOn: Boolean, jobsOn: Boolean, onSetModules: (Boolean, Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                AppLanguageManager.tr("What this company uses", "Kampuni hii inatumia nini"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(Modifier.height(8.dp))
            ModuleSwitchRow(AppLanguageManager.tr("Sales", "Mauzo"), shopOn) { onSetModules(it, jobsOn) }
            ModuleSwitchRow(AppLanguageManager.tr("Job orders", "Kazi"), jobsOn) { onSetModules(shopOn, it) }
            Text(
                AppLanguageManager.tr(
                    "Switching one off only hides it. Your records are kept.",
                    "Kuzima kunaficha tu. Rekodi zako zinabaki."
                ),
                fontSize = 14.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun ModuleSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 16.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun EmptyNote(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, fontSize = 16.sp, color = TextSecondary)
    }
}

private fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** True once the update offer has been shown since the app process started. */
private var updateOfferedThisLaunch = false
