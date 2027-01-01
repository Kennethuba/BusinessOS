package com.example.businessos.ui.practice

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.businessos.data.local.entity.AppointmentEntity
import com.example.businessos.data.local.entity.CustomerEntity
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Choice
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Usual fee, session length and online meeting link for one practice. */
class PracticeSettings(context: Context, businessId: String) {
    private val p = context.getSharedPreferences("practice_$businessId", Context.MODE_PRIVATE)
    var feeText: String
        get() = p.getString("fee", "") ?: ""
        set(v) { p.edit().putString("fee", v).apply() }
    var minutes: Int
        get() = p.getInt("minutes", 60)
        set(v) { p.edit().putInt("minutes", v).apply() }
    var link: String
        get() = p.getString("link", "") ?: ""
        set(v) { p.edit().putString("link", v).apply() }
}

fun dayText(at: Long): String = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(at))
fun timeText(at: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
fun spanText(a: AppointmentEntity): String = "${timeText(a.startAt)} to ${timeText(a.endAt)}"
fun parseMoney(text: String): Money? {
    if (text.isBlank()) return Money.ZERO
    val v = text.replace(",", "").trim().toBigDecimalOrNull() ?: return null
    if (v.signum() < 0 || v > java.math.BigDecimal(100_000_000)) return null
    return Money(v.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong())
}

/** The next whole hour. */
fun nextHour(): Long = Calendar.getInstance().apply {
    add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Opens the phone's calendar with the session filled in and the client invited. Nothing is read back. */
fun addToCalendar(context: Context, a: AppointmentEntity, email: String, link: String) {
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, a.startAt)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, a.endAt)
        .putExtra(CalendarContract.Events.TITLE, "Appointment")
    if (email.isNotBlank()) intent.putExtra(Intent.EXTRA_EMAIL, email)
    if (a.isOnline && link.isNotBlank()) intent.putExtra(CalendarContract.Events.DESCRIPTION, link)
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "No calendar app was found on this phone", Toast.LENGTH_LONG).show() }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, number: Boolean = false, lines: Int = 1) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = lines == 1, minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
        modifier = Modifier.fillMaxWidth()
    )
}

/** One form: full screen, title, Save at the top, fields that scroll. */
@Composable
fun PracticeForm(title: String, onClose: () -> Unit, save: String? = null, onSave: () -> Unit = {}, content: @Composable () -> Unit) {
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } },
        confirmButton = { if (save != null) TextButton(onClick = onSave) { Text(save) } }
    )
}

/** Date and start time, picked with the phone's own pickers. */
@Composable
fun WhenPicker(at: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    Button(onClick = {
        DatePickerDialog(context, { _, y, m, d ->
            onChange((cal.clone() as Calendar).apply { set(y, m, d) }.timeInMillis)
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }, modifier = Modifier.fillMaxWidth()) { Text("${tr("Date", "Tarehe")}: ${dayText(at)}") }
    Button(onClick = {
        TimePickerDialog(context, { _, h, min ->
            onChange((cal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min) }.timeInMillis)
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }, modifier = Modifier.fillMaxWidth()) { Text("${tr("Starts", "Inaanza")}: ${timeText(at)}") }
}

@Composable
private fun LengthChoice(minutes: Int, onChange: (Int) -> Unit) {
    val options = listOf(30, 45, 60, 90, 120, 180, 240, 480).let { if (minutes in it) it else it + minutes }
    Choice(tr("How long", "Muda"), options.sorted().map { it.toString() to "$it min" }, minutes.toString(), { onChange(it.toInt()) }, tilesUpTo = 0)
}

val moneyMethods: List<Pair<String, String>>
    get() = listOf("MPESA" to "M-Pesa", "CASH" to tr("Cash", "Taslimu"), "BANK" to tr("Bank", "Benki"))

@Composable
fun ClientForm(vm: PracticeViewModel, onClose: () -> Unit, onSaved: (CustomerEntity) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    PracticeForm(tr("New client", "Mteja mpya"), onClose, tr("Save", "Hifadhi"), { vm.addClient(name, phone, email, onSaved) }) {
        Field(tr("Name", "Jina"), name, { name = it })
        Field(tr("Phone", "Simu"), phone, { phone = it })
        Field(tr("Email (for calendar invites)", "Barua pepe"), email, { email = it })
    }
}

@Composable
fun BookForm(vm: PracticeViewModel, settings: PracticeSettings, clientId: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val clients by vm.clients.collectAsState()
    var client by rememberSaveable { mutableStateOf(clientId) }
    var at by rememberSaveable { mutableStateOf(nextHour()) }
    var minutes by rememberSaveable { mutableStateOf(settings.minutes) }
    var place by rememberSaveable { mutableStateOf("IN_PERSON") }
    var fee by rememberSaveable { mutableStateOf(settings.feeText) }
    var received by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("MPESA") }
    var adding by remember { mutableStateOf(false) }
    var booked by remember { mutableStateOf<AppointmentEntity?>(null) }
    var first by remember { mutableStateOf(false) }
    var credit by remember { mutableStateOf(Money.ZERO) }
    LaunchedEffect(client, clients) {
        client?.let { first = vm.isFirstSession(it); credit = vm.creditOf(it) }
    }

    booked?.let { a ->
        val who = clients.firstOrNull { it.id == a.customerId }
        PracticeForm(tr("Booked", "Imewekwa"), onClose, tr("Done", "Tayari"), onClose) {
            Text("${a.title}\n${dayText(a.startAt)}, ${spanText(a)}")
            Button(onClick = { addToCalendar(context, a, who?.email ?: "", settings.link) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Add to Google Calendar and invite", "Ongeza kwenye Google Calendar"))
            }
        }
        return
    }

    PracticeForm(tr("New session", "Kipindi kipya"), onClose, tr("Book", "Weka"), {
        val f = parseMoney(fee)
        val r = parseMoney(received)
        val c = client
        when {
            c == null -> vm.message.value = "Choose the client"
            f == null || r == null -> vm.message.value = "Check the amounts"
            else -> vm.book(c, at, at + minutes * 60_000L, place == "ONLINE", f, r, PaymentMethod.valueOf(method)) { booked = it }
        }
    }) {
        Choice(tr("Client", "Mteja"), clients.map { it.id to it.name }, client, { client = it }, tilesUpTo = 0)
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("New client", "Mteja mpya")) }
        WhenPicker(at) { at = it }
        LengthChoice(minutes) { minutes = it }
        Choice(tr("Where", "Mahali"), listOf("IN_PERSON" to tr("In person", "Ana kwa ana"), "ONLINE" to tr("Online", "Mtandaoni")), place, { place = it })
        Field(tr("Fee (KSh)", "Ada (KSh)"), fee, { fee = it }, number = true)
        if (credit > Money.ZERO) Text("${tr("Already paid in advance", "Amelipa mapema")}: ${credit.formatted}")
        if (client != null) {
            Text(
                if (first) tr("This is their first session, so it is paid before booking.", "Hiki ni kipindi cha kwanza: hulipwa kabla.")
                else tr("Enter a payment only if they have paid you now.", "Andika malipo tu kama amelipa sasa."),
                color = TextSecondary
            )
            Field(tr("Money received now (KSh)", "Pesa iliyopokelewa sasa"), received, { received = it }, number = true)
            if (received.isNotBlank()) Choice(tr("Paid by", "Njia"), moneyMethods, method, { method = it })
        }
    }
    if (adding) ClientForm(vm, { adding = false }) { client = it.id; adding = false }
}

@Composable
fun BlockForm(vm: PracticeViewModel, onClose: () -> Unit) {
    var why by rememberSaveable { mutableStateOf("PERSONAL") }
    var where by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf(nextHour()) }
    var minutes by rememberSaveable { mutableStateOf(60) }
    PracticeForm(tr("Block time", "Funga muda"), onClose, tr("Save", "Hifadhi"), {
        vm.block(if (why == "PERSONAL") "Personal time" else where, at, at + minutes * 60_000L, onClose)
    }) {
        Choice(tr("Why", "Sababu"), listOf("PERSONAL" to tr("Personal time", "Muda binafsi"), "OUT" to tr("Going somewhere", "Naenda mahali")), why, { why = it })
        if (why == "OUT") Field(tr("Where to", "Wapi"), where, { where = it })
        WhenPicker(at) { at = it }
        LengthChoice(minutes) { minutes = it }
    }
}

/** A client paid. The counsellor records it by hand. */
@Composable
fun PaymentForm(vm: PracticeViewModel, clientId: String?, onClose: () -> Unit) {
    val clients by vm.clients.collectAsState()
    var client by rememberSaveable { mutableStateOf(clientId) }
    var amount by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("MPESA") }
    PracticeForm(tr("Payment received", "Malipo yamepokelewa"), onClose, tr("Save", "Hifadhi"), {
        val m = parseMoney(amount)
        val c = client
        if (c == null) vm.message.value = "Choose the client"
        else if (m == null || m.isZero) vm.message.value = "Enter the amount"
        else vm.receive(c, m, PaymentMethod.valueOf(method), onClose)
    }) {
        Choice(tr("Client", "Mteja"), clients.map { it.id to it.name + if (it.balanceCents > 0) " (owes ${it.balanceMoney.formatted})" else "" }, client, { client = it }, tilesUpTo = 0)
        Field(tr("Amount (KSh)", "Kiasi (KSh)"), amount, { amount = it }, number = true)
        Choice(tr("Paid by", "Njia"), moneyMethods, method, { method = it })
    }
}

/**
 * Everything that can happen to one session. Cancel and postpone work at any time;
 * invoicing only once the session's time is up.
 */
@Composable
fun SessionForm(vm: PracticeViewModel, settings: PracticeSettings, a: AppointmentEntity, onClose: () -> Unit) {
    val context = LocalContext.current
    val clients by vm.clients.collectAsState()
    val who = clients.firstOrNull { it.id == a.customerId }
    val ended = a.endAt <= System.currentTimeMillis()
    var step by rememberSaveable(a.id) { mutableStateOf("MAIN") }
    var at by rememberSaveable(a.id) { mutableStateOf(nextHour()) }
    var method by rememberSaveable(a.id) { mutableStateOf("MPESA") }
    var credit by remember { mutableStateOf(Money.ZERO) }

    fun afterCancel() {
        step = "CANCELLED"
    }
    LaunchedEffect(step, clients) {
        a.customerId?.let { credit = vm.creditOf(it) }
    }

    if (a.isBlock) {
        PracticeForm(a.title, onClose) {
            Text("${dayText(a.startAt)}, ${spanText(a)}")
            Button(onClick = { vm.unblock(a.id); onClose() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Free this time", "Fungua muda huu")) }
        }
        return
    }

    PracticeForm(a.title, onClose) {
        Text("${dayText(a.startAt)}, ${spanText(a)}\n${if (a.isOnline) tr("Online", "Mtandaoni") else tr("In person", "Ana kwa ana")}, ${Money(a.feeCents).formatted}")
        val wide = Modifier.fillMaxWidth()
        when (step) {
            "MAIN" -> when (a.status) {
                "BOOKED" -> {
                    if (ended) {
                        Text(tr("The session time is over. Invoice it?", "Muda umeisha. Tuma ankara?"), fontWeight = FontWeight.Bold)
                        Button(onClick = { vm.invoice(a.id, onClose) }, modifier = wide) { Text(tr("Yes, invoice", "Ndiyo, tuma ankara")) }
                        Button(onClick = { step = "NO" }, modifier = wide) { Text(tr("No", "Hapana")) }
                    } else {
                        Button(onClick = { addToCalendar(context, a, who?.email ?: "", settings.link) }, modifier = wide) {
                            Text(tr("Add to Google Calendar and invite", "Ongeza kwenye Google Calendar"))
                        }
                        Button(onClick = { step = "POSTPONE" }, modifier = wide) { Text(tr("Postpone", "Ahirisha")) }
                        Button(onClick = { vm.cancel(a.id) { afterCancel() } }, modifier = wide) { Text(tr("Cancel the session", "Futa kipindi")) }
                        Text(tr("You can invoice once the session time is over.", "Ankara hutumwa baada ya muda kuisha."), color = TextSecondary)
                    }
                }
                "WAITING" -> {
                    Text(tr("Postponed, waiting for a new time.", "Imeahirishwa, inasubiri muda mpya."))
                    Button(onClick = { step = "POSTPONE" }, modifier = wide) { Text(tr("Set the new time", "Weka muda mpya")) }
                    Button(onClick = { vm.cancel(a.id) { afterCancel() } }, modifier = wide) { Text(tr("Cancel the session", "Futa kipindi")) }
                }
                else -> Text(
                    when (a.status) {
                        "INVOICED" -> tr("Invoiced.", "Ankara imetumwa.")
                        "CANCELLED" -> tr("Cancelled.", "Imefutwa.")
                        else -> tr("Moved to another time.", "Imehamishwa.")
                    }
                )
            }
            "NO" -> {
                Text(tr("Was it cancelled or postponed?", "Ilifutwa au iliahirishwa?"), fontWeight = FontWeight.Bold)
                Button(onClick = { vm.cancel(a.id) { afterCancel() } }, modifier = wide) { Text(tr("Cancelled", "Imefutwa")) }
                Button(onClick = { step = "POSTPONE" }, modifier = wide) { Text(tr("Postponed", "Imeahirishwa")) }
            }
            "POSTPONE" -> {
                Text(tr("When is it now?", "Sasa ni lini?"), fontWeight = FontWeight.Bold)
                WhenPicker(at) { at = it }
                Button(onClick = { vm.postpone(a.id, at, at + (a.endAt - a.startAt), onClose) }, modifier = wide) { Text(tr("Move to this time", "Hamishia muda huu")) }
                Button(onClick = { vm.postpone(a.id, null, null, onClose) }, modifier = wide) { Text(tr("Not known yet", "Bado haijulikani")) }
            }
            else -> {
                Text(tr("The session is cancelled.", "Kipindi kimefutwa."))
                val held = Money(minOf(credit.cents, a.feeCents))
                if (held > Money.ZERO && a.customerId != null) {
                    Text("${tr("They have paid in advance", "Amelipa mapema")}: ${credit.formatted}", fontWeight = FontWeight.Bold)
                    Button(onClick = onClose, modifier = wide) { Text(tr("Keep it for their next session", "Ihifadhi kwa kipindi kijacho")) }
                    Button(onClick = { vm.keepAsFee(a.customerId, held, onClose) }, modifier = wide) { Text("${tr("Keep as cancellation fee", "Ada ya kufuta")}: ${held.formatted}") }
                    Choice(tr("Refund by", "Rudisha kwa"), moneyMethods, method, { method = it })
                    Button(onClick = { vm.refund(a.customerId, held, PaymentMethod.valueOf(method), onClose) }, modifier = wide) { Text("${tr("Refund", "Rudisha")} ${held.formatted}") }
                } else {
                    Button(onClick = onClose, modifier = wide) { Text(tr("Done", "Tayari")) }
                }
            }
        }
    }
}
