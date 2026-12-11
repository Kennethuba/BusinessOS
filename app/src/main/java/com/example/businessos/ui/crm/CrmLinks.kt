package com.example.businessos.ui.crm

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.businessos.util.KenyanPhone
import java.net.URLEncoder

/**
 * Opens the customer's chat in the app they already use. Links only: nothing is sent by BusinessOS itself,
 * so the owner always sees and taps Send. Facebook, Instagram and TikTok cannot be given a ready message,
 * so the message is copied first and the owner pastes it.
 */
object CrmLinks {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun handle(raw: String): String = raw.trim().removePrefix("@").trim()

    private fun isUrl(raw: String) = raw.trim().startsWith("http", ignoreCase = true)

    fun whatsappUrl(phoneOrWhatsapp: String, text: String): String? {
        val digits = KenyanPhone.forWhatsApp(phoneOrWhatsapp) ?: return null
        return "https://wa.me/$digits" + if (text.isBlank()) "" else "?text=${enc(text)}"
    }

    fun messengerUrl(raw: String): String? {
        if (raw.isBlank()) return null
        if (isUrl(raw)) return raw.trim()
        return "https://m.me/${handle(raw).removePrefix("https://").substringAfterLast('/')}"
    }

    fun instagramUrl(raw: String): String? {
        if (raw.isBlank()) return null
        if (isUrl(raw)) return raw.trim()
        return "https://ig.me/m/${handle(raw)}"
    }

    fun tiktokUrl(raw: String): String? {
        if (raw.isBlank()) return null
        if (isUrl(raw)) return raw.trim()
        return "https://www.tiktok.com/@${handle(raw)}"
    }

    /** Replaces {name}, {balance} and {business} in a message template. */
    fun fill(template: String, name: String, balance: String, business: String): String =
        template.replace("{name}", name.substringBefore(' ')).replace("{balance}", balance).replace("{business}", business.ifBlank { "our shop" })

    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: Exception) {
        Toast.makeText(context, "No app found to open this", Toast.LENGTH_SHORT).show(); false
    }

    private fun copy(context: Context, text: String) {
        if (text.isBlank()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("message", text))
        Toast.makeText(context, "Message copied. Paste it in the chat.", Toast.LENGTH_LONG).show()
    }

    fun view(context: Context, url: String?, copyFirst: String? = null): Boolean {
        if (url == null) { Toast.makeText(context, "Add the number or name first", Toast.LENGTH_SHORT).show(); return false }
        copyFirst?.let { copy(context, it) }
        return open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun call(context: Context, phone: String): Boolean =
        phone.isNotBlank() && open(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))

    fun sms(context: Context, phone: String, text: String): Boolean =
        phone.isNotBlank() && open(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).putExtra("sms_body", text))

    fun email(context: Context, to: String, subject: String, text: String): Boolean =
        to.isNotBlank() && open(
            context,
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to")).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
        )

    /** Any other app: the phone's own share menu. */
    fun share(context: Context, text: String): Boolean = open(
        context,
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
    )
}
