package com.example.businessos.ui.crm

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.local.entity.CustomerEntity
import com.example.businessos.data.model.Money
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Card
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class Segment(val en: String, val sw: String) {
    ALL("Everyone", "Wote"),
    OWING("Owe money", "Wanadaiwa"),
    TOP("Best customers", "Wateja bora"),
    LAPSED("Not back in 60 days", "Hawajarudi siku 60"),
    NEW("Not bought yet", "Hawajanunua"),
    FOLLOW("Follow-up due", "Kufuatilia leo"),
    BDAY("Birthdays this month", "Kuzaliwa mwezi huu")
}

/** A message the owner can send with one tap. {name}, {balance} and {business} are filled in. */
private class Template(val id: String, val en: String, val sw: String, val textEn: String, val textSw: String)

private val TEMPLATES = listOf(
    Template("remind", "Payment reminder", "Kukumbusha deni",
        "Hello {name}, this is {business}. A friendly reminder that you have a balance of KSh {balance}. Thank you.",
        "Habari {name}, hii ni {business}. Tunakukumbusha una deni la KSh {balance}. Asante."),
    Template("thanks", "Thank you", "Asante",
        "Hello {name}, thank you for buying from {business}. We appreciate you.",
        "Habari {name}, asante kwa kununua kutoka {business}. Tunakuthamini."),
    Template("ready", "Order ready", "Oda tayari",
        "Hello {name}, your order is ready for collection at {business}.",
        "Habari {name}, oda yako iko tayari kuchukuliwa {business}."),
    Template("miss", "We miss you", "Tumekukosa",
        "Hello {name}, it has been a while! Visit {business} to see what is new.",
        "Habari {name}, tumekukosa! Tembelea {business} uone vipya."),
    Template("bday", "Birthday", "Siku ya kuzaliwa",
        "Happy birthday {name}! From all of us at {business}.",
        "Heri ya kuzaliwa {name}! Kutoka kwetu sote {business}.")
)

private fun templateText(t: Template, c: CustomerEntity, business: String) =
    CrmLinks.fill(tr(t.textEn, t.textSw), c.name, Money(c.balanceCents).formatted, business)

private fun day(ms: Long) = if (ms <= 0L) "" else SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(ms))

/** Customers with their history, follow-ups and one-tap messages to WhatsApp, SMS, Facebook, Instagram and TikTok. */
@Composable
fun CrmScreen(viewModel: CrmViewModel, onNavigateBack: () -> Unit) {
    val rows by viewModel.rows.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val business by viewModel.businessName.collectAsState()
    val context = LocalContext.current
    var segment by remember { mutableStateOf(Segment.ALL) }
    var search by remember { mutableStateOf("") }
    var templateId by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val month = Calendar.getInstance().get(Calendar.MONTH) + 1
    val shown = when (segment) {
        Segment.ALL -> rows
        Segment.OWING -> rows.filter { it.balanceCents > 0 }.sortedByDescending { it.balanceCents }
        Segment.TOP -> rows.filter { it.spentCents > 0 }.sortedByDescending { it.spentCents }.take(30)
        Segment.LAPSED -> rows.filter { it.visits > 0 && now - it.lastBuyAt > 60 * dayMs }.sortedBy { it.lastBuyAt }
        Segment.NEW -> rows.filter { it.visits == 0 }
        Segment.FOLLOW -> rows.filter { it.dueFollowUps > 0 }
        Segment.BDAY -> rows.filter { it.birthday.startsWith(String.format("%02d-", month)) }
    }.filter { search.isBlank() || it.name.contains(search, true) || it.phone.contains(search) || it.tags.contains(search, true) }
    val template = TEMPLATES.firstOrNull { it.id == templateId }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Customers (CRM)", "Wateja (CRM)"), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { adding = true }) { Text(tr("Add customer", "Ongeza mteja")) }
                Button(onClick = onNavigateBack) { Text(tr("Back", "Rudi")) }
            }
        }
        Text(
            tr("${rows.size} customers. ${rows.count { it.balanceCents > 0 }} owe ${Money(rows.sumOf { maxOf(it.balanceCents, 0L) }).formatted}.",
                "Wateja ${rows.size}. ${rows.count { it.balanceCents > 0 }} wanadaiwa ${Money(rows.sumOf { maxOf(it.balanceCents, 0L) }).formatted}."),
            color = TextSecondary, fontSize = 13.sp
        )
        OutlinedTextField(search, { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Search name, phone or tag", "Tafuta jina, simu au lebo")) })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Segment.values().forEach { s ->
                FilterChip(selected = segment == s, onClick = { segment = s }, label = { Text(tr(s.en, s.sw)) })
            }
        }
        Text(tr("Message everyone in this list: pick a message, then tap WhatsApp on each row.", "Tuma ujumbe kwa wote: chagua ujumbe, kisha bonyeza WhatsApp kwenye kila mstari."), color = TextMuted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = templateId == null, onClick = { templateId = null }, label = { Text(tr("No message", "Bila ujumbe")) })
            TEMPLATES.forEach { t -> FilterChip(selected = templateId == t.id, onClick = { templateId = t.id }, label = { Text(tr(t.en, t.sw)) }) }
        }

        if (shown.isEmpty()) {
            Text(tr("Nobody in this list.", "Hakuna mtu kwenye orodha hii."), color = TextMuted)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { r ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.name, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
                            if (r.balanceCents > 0) Text(tr("Owes ", "Deni ") + Money(r.balanceCents).formatted, color = StatusRed, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            listOf(r.phone, r.tags).filter { it.isNotBlank() }.joinToString("  ·  ").ifBlank { tr("No phone yet", "Hakuna simu") },
                            color = TextSecondary, fontSize = 13.sp
                        )
                        Text(
                            tr("Spent ${Money(r.spentCents).formatted} in ${r.visits} purchases", "Ametumia ${Money(r.spentCents).formatted} kwa manunuzi ${r.visits}") +
                                if (r.lastBuyAt > 0) tr(". Last: ${day(r.lastBuyAt)}", ". Mwisho: ${day(r.lastBuyAt)}") else "",
                            color = TextMuted, fontSize = 12.sp
                        )
                        if (r.dueFollowUps > 0) Text(tr("${r.dueFollowUps} follow-up due", "Kufuatilia ${r.dueFollowUps}"), color = StatusRed, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { openId = r.id }) { Text(tr("Open", "Fungua")) }
                            if (template != null) {
                                Button(onClick = {
                                    val c = customers.firstOrNull { it.id == r.id }
                                    if (c != null) {
                                        val text = templateText(template, c, business)
                                        if (CrmLinks.view(context, CrmLinks.whatsappUrl(c.whatsapp.ifBlank { c.phone }, text))) {
                                            viewModel.addNote(c.id, "MESSAGE", "WhatsApp: " + text.take(80), null)
                                        }
                                    }
                                }) { Text("WhatsApp") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) AddCustomerForm(viewModel) { adding = false }
    openId?.let { id ->
        val c = customers.firstOrNull { it.id == id }
        val row = rows.firstOrNull { it.id == id }
        if (c != null) CustomerDetail(viewModel, c, row, business) { openId = null }
    }
}

@Composable
private fun AddCustomerForm(viewModel: CrmViewModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val error by viewModel.error.collectAsState()
    LaunchedEffect(Unit) { viewModel.clearError() }
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Add customer", "Ongeza mteja"), fontWeight = FontWeight.Bold) },
        confirmButton = { Button(enabled = name.isNotBlank(), onClick = { viewModel.addCustomer(name, phone, onClose) }) { Text(tr("Save", "Hifadhi")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Ghairi")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name", "Jina")) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, singleLine = true, label = { Text(tr("Phone (0712345678)", "Simu (0712345678)")) }, modifier = Modifier.fillMaxWidth())
                Text(tr("You can add WhatsApp, Facebook, Instagram, birthday and notes after saving.", "Unaweza kuongeza WhatsApp, Facebook, Instagram, siku ya kuzaliwa na maelezo baada ya kuhifadhi."), color = TextMuted, fontSize = 12.sp)
                error?.let { Text(it, color = StatusRed) }
            }
        }
    )
}

@Composable
private fun CustomerDetail(viewModel: CrmViewModel, c: CustomerEntity, row: CrmRow?, business: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val notes by viewModel.notes(c.id).collectAsState(initial = emptyList())
    var history by remember { mutableStateOf<List<CrmHistoryLine>>(emptyList()) }
    LaunchedEffect(c.id, row?.visits) { history = viewModel.history(c.id) }
    val error by viewModel.error.collectAsState()
    LaunchedEffect(c.id) { viewModel.clearError() }

    var message by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var followUp by remember { mutableStateOf(true) }
    var dueText by remember { mutableStateOf("") }
    var name by remember(c.id) { mutableStateOf(c.name) }
    var phone by remember(c.id) { mutableStateOf(c.phone) }
    var whatsapp by remember(c.id) { mutableStateOf(c.whatsapp) }
    var email by remember(c.id) { mutableStateOf(c.email) }
    var facebook by remember(c.id) { mutableStateOf(c.facebook) }
    var instagram by remember(c.id) { mutableStateOf(c.instagram) }
    var tiktok by remember(c.id) { mutableStateOf(c.tiktok) }
    var town by remember(c.id) { mutableStateOf(c.town) }
    var tags by remember(c.id) { mutableStateOf(c.tags) }
    var birthday by remember(c.id) { mutableStateOf(c.birthday) }
    var about by remember(c.id) { mutableStateOf(c.notes) }
    var saved by remember { mutableStateOf(false) }
    val parser = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false } }

    fun log(text: String) = viewModel.addNote(c.id, "MESSAGE", text, null)
    val chatNumber = c.whatsapp.ifBlank { c.phone }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(c.name, fontWeight = FontWeight.Bold) },
        confirmButton = { Button(onClick = onClose) { Text(tr("Close", "Funga")) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Spent ${Money(row?.spentCents ?: 0L).formatted} in ${row?.visits ?: 0} purchases. ", "Ametumia ${Money(row?.spentCents ?: 0L).formatted} kwa manunuzi ${row?.visits ?: 0}. ") +
                        (if ((row?.lastBuyAt ?: 0L) > 0) tr("Last bought ${day(row!!.lastBuyAt)}. ", "Alinunua mwisho ${day(row!!.lastBuyAt)}. ") else "") +
                        (if (c.balanceCents > 0) tr("Owes ${Money(c.balanceCents).formatted}.", "Anadaiwa ${Money(c.balanceCents).formatted}.") else ""),
                    color = TextPrimary
                )

                Text(tr("Contact", "Wasiliana"), fontWeight = FontWeight.Bold, color = TextSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (c.phone.isNotBlank()) Button(onClick = { CrmLinks.call(context, c.phone); log("Called") }) { Text(tr("Call", "Piga simu")) }
                    if (chatNumber.isNotBlank()) Button(onClick = { CrmLinks.view(context, CrmLinks.whatsappUrl(chatNumber, message)); log("Opened WhatsApp" + if (message.isBlank()) "" else ": " + message.take(80)) }) { Text("WhatsApp") }
                    if (c.phone.isNotBlank()) Button(onClick = { CrmLinks.sms(context, c.phone, message); log("SMS" + if (message.isBlank()) "" else ": " + message.take(80)) }) { Text("SMS") }
                    if (c.email.isNotBlank()) Button(onClick = { CrmLinks.email(context, c.email, business, message); log("Email") }) { Text("Email") }
                    if (c.facebook.isNotBlank()) Button(onClick = { CrmLinks.view(context, CrmLinks.messengerUrl(c.facebook), message); log("Opened Facebook Messenger") }) { Text("Facebook") }
                    if (c.instagram.isNotBlank()) Button(onClick = { CrmLinks.view(context, CrmLinks.instagramUrl(c.instagram), message); log("Opened Instagram") }) { Text("Instagram") }
                    if (c.tiktok.isNotBlank()) Button(onClick = { CrmLinks.view(context, CrmLinks.tiktokUrl(c.tiktok), message); log("Opened TikTok") }) { Text("TikTok") }
                    Button(onClick = { CrmLinks.share(context, message.ifBlank { c.name }) }) { Text(tr("Other app", "Programu nyingine")) }
                }

                Text(tr("Message", "Ujumbe"), fontWeight = FontWeight.Bold, color = TextSecondary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TEMPLATES.forEach { t -> FilterChip(selected = false, onClick = { message = templateText(t, c, business) }, label = { Text(tr(t.en, t.sw)) }) }
                }
                OutlinedTextField(message, { message = it }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
                    label = { Text(tr("Write or pick a message, then tap a button above", "Andika au chagua ujumbe, kisha bonyeza kitufe juu")) })
                Text(tr("Facebook, Instagram and TikTok cannot be given a ready message, so it is copied: paste it in the chat. WhatsApp and SMS open with it filled in. You always press Send yourself.",
                    "Facebook, Instagram na TikTok hazipokei ujumbe tayari, kwa hiyo unanakiliwa: ubandike kwenye mazungumzo. WhatsApp na SMS hufunguka na ujumbe. Wewe ndiye unayebonyeza Tuma."), color = TextMuted, fontSize = 12.sp)

                Text(tr("Notes and follow-ups", "Maelezo na kufuatilia"), fontWeight = FontWeight.Bold, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = followUp, onClick = { followUp = true }, label = { Text(tr("Follow-up", "Kufuatilia")) })
                    FilterChip(selected = !followUp, onClick = { followUp = false }, label = { Text(tr("Note", "Maelezo")) })
                }
                OutlinedTextField(noteText, { noteText = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (followUp) tr("What to follow up", "Nini cha kufuatilia") else tr("Note", "Maelezo")) })
                if (followUp) OutlinedTextField(dueText, { dueText = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Due date (2026-12-20), optional", "Tarehe (2026-12-20), si lazima")) })
                Button(enabled = noteText.isNotBlank(), onClick = {
                    val due = if (followUp && dueText.isNotBlank()) runCatching { parser.parse(dueText.trim())?.time }.getOrNull() else null
                    viewModel.addNote(c.id, if (followUp) "FOLLOW_UP" else "NOTE", noteText, due) { noteText = ""; dueText = "" }
                }) { Text(tr("Add", "Ongeza")) }
                error?.let { Text(it, color = StatusRed) }
                notes.forEach { n ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                when (n.kind) { "FOLLOW_UP" -> tr("Follow-up", "Kufuatilia"); "MESSAGE" -> tr("Message", "Ujumbe"); else -> tr("Note", "Maelezo") } +
                                    "  ·  ${day(n.createdAt)}" + (n.dueAt?.let { "  ·  " + tr("due ", "tarehe ") + day(it) } ?: ""),
                                color = TextMuted, fontSize = 12.sp
                            )
                            Text(n.text, color = if (n.doneAt != null) TextMuted else TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (n.kind == "FOLLOW_UP") TextButton(onClick = { viewModel.setDone(n.id, n.doneAt == null) }) {
                                    Text(if (n.doneAt == null) tr("Done", "Imekwisha") else tr("Undo", "Rudisha"))
                                }
                                TextButton(onClick = { viewModel.deleteNote(n.id) }) { Text(tr("Delete", "Futa")) }
                            }
                        }
                    }
                }

                Text(tr("Details", "Taarifa"), fontWeight = FontWeight.Bold, color = TextSecondary)
                OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Name", "Jina")) })
                OutlinedTextField(phone, { phone = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Phone", "Simu")) })
                OutlinedTextField(whatsapp, { whatsapp = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("WhatsApp number (if different)", "Namba ya WhatsApp (kama tofauti)")) })
                OutlinedTextField(email, { email = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Email") })
                OutlinedTextField(facebook, { facebook = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Facebook name or link", "Jina au kiungo cha Facebook")) })
                OutlinedTextField(instagram, { instagram = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Instagram name", "Jina la Instagram")) })
                OutlinedTextField(tiktok, { tiktok = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("TikTok name", "Jina la TikTok")) })
                OutlinedTextField(town, { town = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Town or area", "Mji au eneo")) })
                OutlinedTextField(tags, { tags = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Tags, for example school, wholesale", "Lebo, mfano shule, jumla")) })
                OutlinedTextField(birthday, { birthday = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Birthday (month-day, 03-27)", "Siku ya kuzaliwa (mwezi-siku, 03-27)")) })
                OutlinedTextField(about, { about = it }, modifier = Modifier.fillMaxWidth(), minLines = 2, label = { Text(tr("About this customer", "Kuhusu mteja huyu")) })
                Button(onClick = {
                    saved = false
                    viewModel.saveProfile(c.id, name, phone, whatsapp, email, facebook, instagram, tiktok, town, tags, birthday, about) { saved = true }
                }) { Text(tr("Save details", "Hifadhi taarifa")) }
                if (saved) Text(tr("Saved", "Imehifadhiwa"), color = TextSecondary)

                Text(tr("Purchases", "Manunuzi"), fontWeight = FontWeight.Bold, color = TextSecondary)
                if (history.isEmpty()) Text(tr("No purchases recorded for this customer yet. Choose them when selling to keep their history here.", "Hakuna manunuzi bado. Mchague unapouza ili historia ionekane hapa."), color = TextMuted)
                history.forEach { h ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${h.date}  ${h.label}", color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(Money(h.amountCents).formatted, color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }
    )
}
