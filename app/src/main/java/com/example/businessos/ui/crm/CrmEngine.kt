package com.example.businessos.ui.crm

import com.example.businessos.data.local.AppDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One customer with what they have bought, for the Customers (CRM) list. */
data class CrmRow(
    val id: String,
    val name: String,
    val phone: String,
    val whatsapp: String,
    val balanceCents: Long,
    val tags: String,
    val birthday: String,
    val spentCents: Long,
    val lastBuyAt: Long,
    val visits: Int,
    val dueFollowUps: Int
)

data class CrmHistoryLine(val date: String, val label: String, val amountCents: Long)

/** Reads customer activity from the business's own records. Read-only. */
class CrmEngine(private val database: AppDatabase, private val businessId: () -> String) {

    fun overview(now: Long = System.currentTimeMillis()): List<CrmRow> {
        val out = ArrayList<CrmRow>()
        database.openHelper.readableDatabase.query(
            "SELECT c.id, c.name, c.phone, c.whatsapp, c.balanceCents, c.tags, c.birthday, " +
                "COALESCE((SELECT SUM(s.totalCents) FROM sales s WHERE s.customerId=c.id AND s.isVoided=0),0) + " +
                "COALESCE((SELECT SUM(i.totalAmountCents) FROM invoices i WHERE i.customerId=c.id),0), " +
                "MAX(COALESCE((SELECT MAX(s.createdAt) FROM sales s WHERE s.customerId=c.id AND s.isVoided=0),0), " +
                "COALESCE((SELECT MAX(i.issueDate) FROM invoices i WHERE i.customerId=c.id),0)), " +
                "(SELECT COUNT(*) FROM sales s WHERE s.customerId=c.id AND s.isVoided=0) + (SELECT COUNT(*) FROM invoices i WHERE i.customerId=c.id), " +
                "(SELECT COUNT(*) FROM customer_notes n WHERE n.customerId=c.id AND n.kind='FOLLOW_UP' AND n.doneAt IS NULL AND n.dueAt IS NOT NULL AND n.dueAt<=?) " +
                "FROM customers c WHERE c.businessId=? ORDER BY c.name COLLATE NOCASE",
            arrayOf(now.toString(), businessId())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CrmRow(
                        c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getLong(4),
                        c.getString(5) ?: "", c.getString(6) ?: "", c.getLong(7), c.getLong(8), c.getInt(9), c.getInt(10)
                    )
                )
            }
        }
        return out
    }

    /** Latest purchases (sales and invoices) for one customer. */
    fun history(customerId: String, limit: Int = 20): List<CrmHistoryLine> {
        val fmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
        val out = ArrayList<Triple<Long, String, Long>>()
        val biz = businessId()
        database.openHelper.readableDatabase.query(
            "SELECT createdAt, saleNumber, totalCents, paymentMethod FROM sales WHERE businessId=? AND customerId=? AND isVoided=0 ORDER BY createdAt DESC LIMIT $limit",
            arrayOf(biz, customerId)
        ).use { c -> while (c.moveToNext()) out.add(Triple(c.getLong(0), "Sale ${c.getString(1)} (${c.getString(3).lowercase()})", c.getLong(2))) }
        database.openHelper.readableDatabase.query(
            "SELECT issueDate, invoiceNumber, totalAmountCents FROM invoices WHERE businessId=? AND customerId=? ORDER BY issueDate DESC LIMIT $limit",
            arrayOf(biz, customerId)
        ).use { c -> while (c.moveToNext()) out.add(Triple(c.getLong(0), "Invoice ${c.getString(1)}", c.getLong(2))) }
        return out.sortedByDescending { it.first }.take(limit).map { CrmHistoryLine(fmt.format(Date(it.first)), it.second, it.third) }
    }
}
