package com.example.businessos.ui.practice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.BusinessOsApplication
import com.example.businessos.data.local.entity.AppointmentEntity
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Role
import com.example.businessos.ui.components.BackupRestoreHelper
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Choice
import com.example.businessos.ui.components.UpdateForm
import com.example.businessos.ui.home.HomeViewModel
import com.example.businessos.ui.navigation.Screen
import com.example.businessos.ui.theme.AmberAccent
import com.example.businessos.ui.theme.CardBackground
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.theme.ThemeManager
import com.example.businessos.ui.util.AppLanguageManager.tr
import com.example.businessos.util.AppUpdater
import com.example.businessos.util.Periods
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private var updateChecked = false

private fun startOfDay(at: Long): Long = Calendar.getInstance().apply {
    timeInMillis = at; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun addDays(at: Long, days: Int): Long = Calendar.getInstance().apply { timeInMillis = at; add(Calendar.DAY_OF_MONTH, days) }.timeInMillis

@Composable
private fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardBackground).border(1.dp, CardBorder, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) { content() }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Box(modifier) {
        Card {
            Text(label, fontSize = 13.sp, color = TextSecondary)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
    }
}

@Composable
private fun Wide(text: String, onClick: () -> Unit) = Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }

@Composable
private fun SessionCard(a: AppointmentEntity, showDay: Boolean, onClick: () -> Unit) {
    val over = a.status == "BOOKED" && !a.isBlock && a.endAt <= System.currentTimeMillis()
    Card(onClick) {
        Text((if (showDay) dayText(a.startAt) + ", " else "") + spanText(a), fontSize = 13.sp, color = TextSecondary)
        Text(a.title, fontWeight = FontWeight.Bold, color = TextPrimary)
        val note = when {
            a.isBlock -> tr("Blocked", "Imefungwa")
            over -> tr("Ended. Invoice it?", "Imeisha. Tuma ankara?")
            a.status == "BOOKED" -> if (a.isOnline) tr("Online", "Mtandaoni") else tr("In person", "Ana kwa ana")
            a.status == "INVOICED" -> tr("Invoiced", "Ankara imetumwa")
            a.status == "CANCELLED" -> tr("Cancelled", "Imefutwa")
            a.status == "WAITING" -> tr("Needs a new time", "Inahitaji muda mpya")
            else -> tr("Moved", "Imehamishwa")
        }
        Text(note, fontSize = 13.sp, color = if (over) StatusRed else TextSecondary)
    }
}

/** The whole app for a counselling practice. */
@Composable
fun PracticeShell(
    viewModel: PracticeViewModel,
    homeViewModel: HomeViewModel,
    onSwitchCompany: () -> Unit,
    onNavigate: (Screen) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as BusinessOsApplication
    val scope = rememberCoroutineScope()
    val session by viewModel.session.collectAsState()
    val business by homeViewModel.currentBusiness.collectAsState()
    val all by viewModel.appointments.collectAsState()
    val clients by viewModel.clients.collectAsState()
    val invoices by viewModel.invoices.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val received by viewModel.receivedToday.collectAsState()
    val message by viewModel.message.collectAsState()
    val businessId = session?.activeBusinessId ?: return
    val owner = session?.activeRole == Role.OWNER
    val settings = remember(businessId) { PracticeSettings(context, businessId) }

    var tab by rememberSaveable { mutableStateOf("HOME") }
    var clientId by rememberSaveable { mutableStateOf<String?>(null) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var form by rememberSaveable { mutableStateOf<String?>(null) }
    var day by rememberSaveable { mutableStateOf(startOfDay(System.currentTimeMillis())) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val asked = remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        while (true) { delay(20_000); now = System.currentTimeMillis() }
    }
    LaunchedEffect(all, businessId) { SessionAlarms.sync(context, businessId, all) }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!updateChecked) {
            updateChecked = true
            val latest = AppUpdater.latest()
            if (latest != null && latest.versionCode > AppUpdater.installedVersion(context)) form = "OFFER_UPDATE"
        }
    }

    var restore by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restore = it }

    val mine = all.filter { it.businessId == businessId }
    val toClose = mine.filter { !it.isBlock && it.status == "BOOKED" && it.endAt <= now }
    val waiting = mine.filter { it.status == "WAITING" }
    val unpaid = invoices.filter { it.businessId == businessId && it.balanceDueCents > 0 && it.status.name != "VOIDED" }
    val today = startOfDay(now)

    BackHandler(enabled = clientId != null || tab != "HOME") {
        if (clientId != null) clientId = null else tab = "HOME"
    }

    Column(Modifier.fillMaxSize().background(DarkBackground).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val client = clients.firstOrNull { it.id == clientId }
            if (client != null) {
                ClientPage(viewModel, client, mine, unpaid.filter { it.customerId == client.id }.sumOf { it.balanceDueCents }, owner,
                    onBack = { clientId = null }, onOpen = { openId = it }, onBook = { form = "BOOK" }, onPay = { form = "PAY" },
                    onSell = { onNavigate(Screen.Pos) })
            } else when (tab) {
                "HOME" -> {
                    Text(business?.name ?: session?.activeBusinessName ?: "", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(dayText(now), color = TextSecondary)
                    val todays = mine.filter { startOfDay(it.startAt) == today && it.status != "POSTPONED" && it.status != "WAITING" }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat(tr("Sessions today", "Vipindi leo"), todays.count { !it.isBlock && it.status != "CANCELLED" }.toString(), Modifier.weight(1f))
                        Stat(tr("Received today", "Imepokelewa leo"), received.formatted, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat(tr("Owed to you", "Unadai"), Money(unpaid.sumOf { it.balanceDueCents }).formatted, Modifier.weight(1f))
                        val month = Periods.start("month")
                        Stat(tr("Expenses this month", "Matumizi mwezi huu"),
                            Money(expenses.filter { it.businessId == businessId && it.createdAt >= month && !it.isVoided }.sumOf { it.amountCents }).formatted, Modifier.weight(1f))
                    }
                    if (toClose.isNotEmpty()) {
                        Heading(tr("Needs attention", "Zinahitaji hatua"))
                        toClose.forEach { a -> SessionCard(a, true) { openId = a.id } }
                    }
                    Heading(tr("Today", "Leo"))
                    if (todays.isEmpty()) Text(tr("Nothing in the diary today.", "Hakuna kitu leo."), color = TextSecondary)
                    todays.forEach { a -> SessionCard(a, false) { openId = a.id } }
                    Wide(tr("Open the schedule", "Fungua ratiba")) { tab = "SCHEDULE" }
                    Wide(tr("New session", "Kipindi kipya")) { form = "BOOK" }
                }
                "SCHEDULE" -> {
                    Heading(dayText(day))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { day = addDays(day, -1) }, modifier = Modifier.weight(1f)) { Text(tr("Before", "Nyuma")) }
                        Button(onClick = { day = today }, modifier = Modifier.weight(1f)) { Text(tr("Today", "Leo")) }
                        Button(onClick = { day = addDays(day, 1) }, modifier = Modifier.weight(1f)) { Text(tr("Next", "Mbele")) }
                    }
                    val list = mine.filter { startOfDay(it.startAt) == day && it.status != "POSTPONED" && it.status != "WAITING" }
                    if (list.isEmpty()) Text(tr("This day is free.", "Siku hii iko wazi."), color = TextSecondary)
                    list.forEach { a -> SessionCard(a, false) { openId = a.id } }
                    val later = mine.filter { it.status == "BOOKED" && it.startAt >= addDays(day, 1) }.take(5)
                    if (later.isNotEmpty()) {
                        Heading(tr("Coming up", "Zinazokuja"))
                        later.forEach { a -> SessionCard(a, true) { openId = a.id } }
                    }
                    Wide(tr("New session", "Kipindi kipya")) { form = "BOOK" }
                    Wide(tr("Block time", "Funga muda")) { form = "BLOCK" }
                }
                "ENTRY" -> {
                    Heading(tr("Data entry", "Ingiza data"))
                    Wide(tr("New session", "Kipindi kipya")) { form = "BOOK" }
                    Wide(tr("Block time", "Funga muda")) { form = "BLOCK" }
                    Wide(tr("Payment received", "Malipo yamepokelewa")) { form = "PAY" }
                    Wide(tr("Expense or other money", "Matumizi au pesa nyingine")) { onNavigate(Screen.Accounting) }
                    Wide(tr("Sell a book, gift or service", "Uza kitabu, zawadi au huduma")) { onNavigate(Screen.Pos) }
                    Wide(tr("New client", "Mteja mpya")) { form = "CLIENT" }
                }
                "PENDING" -> {
                    Heading(tr("Sessions to close", "Vipindi vya kufunga"))
                    if (toClose.isEmpty()) Text(tr("None.", "Hakuna."), color = TextSecondary)
                    toClose.forEach { a -> SessionCard(a, true) { openId = a.id } }
                    Heading(tr("Waiting for payment", "Zinasubiri malipo"))
                    if (unpaid.isEmpty()) Text(tr("None.", "Hakuna."), color = TextSecondary)
                    unpaid.forEach { i ->
                        Card({ i.customerId?.let { clientId = it } }) {
                            Text(i.customerName, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text("${i.invoiceNumber}, ${dayText(i.issueDate)}: ${i.balanceDueMoney.formatted}", color = TextSecondary)
                        }
                    }
                    Heading(tr("To reschedule", "Za kupanga upya"))
                    if (waiting.isEmpty()) Text(tr("None.", "Hakuna."), color = TextSecondary)
                    waiting.forEach { a -> SessionCard(a, true) { openId = a.id } }
                }
                "CLIENTS" -> {
                    Heading(tr("Clients", "Wateja"))
                    var search by rememberSaveable { mutableStateOf("") }
                    Field(tr("Search", "Tafuta"), search, { search = it })
                    Wide(tr("New client", "Mteja mpya")) { form = "CLIENT" }
                    clients.filter { it.name.contains(search.trim(), ignoreCase = true) || it.phone.contains(search.trim()) }.forEach { c ->
                        Card({ clientId = c.id }) {
                            Text(c.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                            if (c.phone.isNotBlank()) Text(c.phone, color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
                else -> {
                    Heading(tr("More", "Zaidi"))
                    Wide(tr("Clients", "Wateja")) { tab = "CLIENTS" }
                    Wide(tr("Accounts and reports", "Hesabu na ripoti")) { onNavigate(Screen.Accounting) }
                    Wide(tr("Sales", "Mauzo")) { onNavigate(Screen.Pos) }
                    Wide(tr("Books and gifts in stock", "Vitabu na zawadi")) { onNavigate(Screen.Stock) }
                    Wide(tr("Receipts", "Risiti")) { onNavigate(Screen.Receipts) }
                    Wide(tr("Practice settings", "Mipangilio")) { form = "SETTINGS" }
                    if (owner) {
                        Wide(tr("Company profile", "Wasifu wa kampuni")) { onNavigate(Screen.CompanyProfile) }
                        Wide(tr("Users", "Wafanyakazi")) { onNavigate(Screen.StaffManagement) }
                        Wide(tr("Activity log", "Kumbukumbu")) { onNavigate(Screen.AuditLog) }
                        Wide(tr("Back up", "Hifadhi nakala")) {
                            BackupRestoreHelper.exportDatabaseBackup(context, app.database)?.let { viewModel.message.value = it }
                        }
                        Wide(tr("Restore a backup", "Rudisha nakala")) { pickBackup.launch(arrayOf("*/*")) }
                    }
                    Wide(tr("Sign-in security", "Usalama")) { onNavigate(Screen.Security) }
                    Choice(tr("Colour", "Rangi"), listOf("0" to tr("Same as phone", "Kama simu"), "1" to tr("White", "Nyeupe"), "2" to tr("Dark", "Giza")),
                        ThemeManager.mode.value.toString(), { ThemeManager.setMode(context, it.toInt()) })
                    Wide(tr("App update", "Sasisho la programu")) { form = "UPDATE" }
                    Wide(tr("Companies", "Kampuni"), onSwitchCompany)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(CardBackground).padding(6.dp)) {
            listOf("HOME" to tr("Home", "Nyumbani"), "ENTRY" to tr("Data Entry", "Ingiza"), "PENDING" to tr("Pendings", "Zinasubiri"), "MORE" to tr("More", "Zaidi"))
                .forEach { (key, label) ->
                    Box(Modifier.weight(1f).clickable { tab = key; clientId = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        val count = if (key == "PENDING") toClose.size + waiting.size else 0
                        Text(if (count > 0) "$label ($count)" else label, fontSize = 13.sp,
                            color = if (tab == key) AmberAccent else TextSecondary,
                            fontWeight = if (tab == key) FontWeight.Bold else FontWeight.Normal)
                    }
                }
        }
    }

    when (form) {
        "BOOK" -> BookForm(viewModel, settings, clientId) { form = null }
        "BLOCK" -> BlockForm(viewModel) { form = null }
        "PAY" -> PaymentForm(viewModel, clientId) { form = null }
        "CLIENT" -> ClientForm(viewModel, { form = null }) { form = null; clientId = it.id }
        "UPDATE" -> UpdateForm(onClose = { form = null })
        "OFFER_UPDATE" -> PracticeForm(tr("Update available", "Sasisho linapatikana"), { form = null }) {
            Text(tr("A new version of the app is ready. Your data stays on the phone.", "Toleo jipya liko tayari."))
            Wide(tr("Update now", "Sasisha sasa")) { form = "UPDATE" }
            Wide(tr("Later", "Baadaye")) { form = null }
        }
        "SETTINGS" -> {
            var fee by remember { mutableStateOf(settings.feeText) }
            var minutes by remember { mutableStateOf(settings.minutes.toString()) }
            var link by remember { mutableStateOf(settings.link) }
            PracticeForm(tr("Practice settings", "Mipangilio"), { form = null }, tr("Save", "Hifadhi"), {
                val m = minutes.toIntOrNull()
                if (parseMoney(fee) == null || m == null || m !in 5..600) viewModel.message.value = "Check the fee and the length"
                else { settings.feeText = fee.trim(); settings.minutes = m; settings.link = link.trim(); form = null }
            }) {
                Field(tr("Usual session fee (KSh)", "Ada ya kawaida"), fee, { fee = it }, number = true)
                Field(tr("Usual session length (minutes)", "Muda wa kawaida (dakika)"), minutes, { minutes = it }, number = true)
                Field(tr("Your online meeting link", "Kiungo cha mkutano"), link, { link = it })
            }
        }
    }

    // A session that is open, or else one whose time has just run out.
    val opened = mine.firstOrNull { it.id == openId }
    val due = if (opened == null && form == null) toClose.firstOrNull { it.id !in asked.value } else null
    val shown = opened ?: due
    if (shown != null) {
        LaunchedEffect(shown.id) { openId = shown.id; asked.value = asked.value + shown.id }
        SessionForm(viewModel, settings, shown) { openId = null }
    }

    restore?.let { uri ->
        PracticeForm(tr("Restore a backup", "Rudisha nakala"), { restore = null }, tr("Restore", "Rudisha"), {
            restore = null
            scope.launch {
                val result = withContext(Dispatchers.IO) { BackupRestoreHelper.restoreDatabaseFromUri(context, uri) }
                when (result) {
                    is BackupRestoreHelper.RestoreResult.Success -> { app.authRepository.logout(); BackupRestoreHelper.restartApp(context) }
                    is BackupRestoreHelper.RestoreResult.RolledBack -> {
                        android.widget.Toast.makeText(context, result.reason, android.widget.Toast.LENGTH_LONG).show()
                        BackupRestoreHelper.restartApp(context)
                    }
                    is BackupRestoreHelper.RestoreResult.Failure -> viewModel.message.value = result.reason
                }
            }
        }) {
            Text(tr("This replaces all data on this phone with the backup. The app will restart.", "Hii inabadilisha data yote. Programu itaanza upya."))
        }
    }

    message?.let { text ->
        PracticeForm(tr("Please note", "Tafadhali"), { viewModel.message.value = null }, "OK", { viewModel.message.value = null }) { Text(text) }
    }
}

@Composable
private fun ClientPage(
    vm: PracticeViewModel,
    client: com.example.businessos.data.local.entity.CustomerEntity,
    diary: List<AppointmentEntity>,
    owes: Long,
    owner: Boolean,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onBook: () -> Unit,
    onPay: () -> Unit,
    onSell: () -> Unit
) {
    val history = diary.filter { it.customerId == client.id }.sortedByDescending { it.startAt }
    var credit by remember { mutableStateOf(Money.ZERO) }
    LaunchedEffect(client, history) { credit = vm.creditOf(client.id) }
    Wide(tr("Back", "Rudi"), onBack)
    Text(client.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
    listOf(client.phone, client.email).filter { it.isNotBlank() }.forEach { Text(it, color = TextSecondary) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(tr("Sessions attended", "Vipindi"), history.count { it.status == "INVOICED" }.toString(), Modifier.weight(1f))
        Stat(tr("Owes", "Anadaiwa"), Money(owes).formatted, Modifier.weight(1f))
    }
    if (credit > Money.ZERO) Stat(tr("Paid in advance", "Amelipa mapema"), credit.formatted, Modifier.fillMaxWidth())
    Wide(tr("Book a session", "Weka kipindi"), onBook)
    Wide(tr("Payment received", "Malipo yamepokelewa"), onPay)
    Wide(tr("Sell a book or gift", "Uza kitabu au zawadi"), onSell)

    if (owner) {
        val notes by remember(client.id) { vm.repository.observeCustomerNotes(client.id) }.collectAsState(initial = emptyList())
        var note by rememberSaveable(client.id) { mutableStateOf("") }
        Heading(tr("Private notes (only the owner sees these)", "Maandishi ya siri"))
        notes.filter { it.kind == "NOTE" }.forEach { n ->
            Card { Text(dayText(n.createdAt), fontSize = 13.sp, color = TextSecondary); Text(n.text, color = TextPrimary) }
        }
        Field(tr("New note", "Andiko jipya"), note, { note = it }, lines = 2)
        Wide(tr("Save note", "Hifadhi")) { vm.addNote(client.id, note) { note = "" } }
    }

    Heading(tr("Sessions", "Vipindi"))
    if (history.isEmpty()) Text(tr("None yet.", "Bado hakuna."), color = TextSecondary)
    history.forEach { a -> SessionCard(a, true) { onOpen(a.id) } }
}
