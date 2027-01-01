package com.example.businessos.ui.reports

import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.Qty
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One report: a heading, the column names, the rows, and an optional totals row. */
data class ReportTable(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val totals: List<String>? = null,
    val note: String? = null
)

/** The few numbers that sit on top of every report. */
data class ReportSummary(val lines: List<Pair<String, String>>)

enum class ReportKind(val label: String, val garage: Boolean, val shop: Boolean) {
    PROFIT("Profit and loss", true, true),
    TREND("Sales and expenses over time", true, true),
    SALES_DAILY("Sales by day", false, true),
    TOP_ITEMS("Items sold", false, true),
    BY_METHOD("Sales by payment", false, true),
    BY_STAFF("Sales by person", false, true),
    EXPENSES("Expenses by type", true, true),
    MONEY("Cash, M-Pesa and banks", true, true),
    CUSTOMERS("Customers who owe", true, true),
    SUPPLIERS("Suppliers we owe", true, true),
    STOCK("Stock value", true, true),
    LOW_STOCK("Low stock", true, true),
    JOBS("Jobs", true, false),
    INVOICES("Invoices", true, false),
    MECHANICS("Work per mechanic", true, false),
    PARTS_USED("Parts used", true, false),
    BILLS_OWED("Unpaid bills, by age", true, true),
    PURCHASES("Purchases", true, true),
    BOOKS_CHECK("Books check", true, true)
}

/** Reads the business's own records for any period. Everything here is read-only. */
class ReportEngine(private val database: AppDatabase, private val businessId: () -> String) {

    private fun m(cents: Long) = Money(cents).formatted

    private fun rows(sql: String, vararg args: Any): List<List<String>> {
        val out = ArrayList<List<String>>()
        database.openHelper.readableDatabase.query(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(List(c.columnCount) { c.getString(it) ?: "" })
        }
        return out
    }

    private fun one(sql: String, vararg args: Any): List<String> = rows(sql, *args).firstOrNull() ?: emptyList()

    private fun prettyName(raw: String) = raw.substringBefore(" (").trim()

    private fun stamp(ms: Long) = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(ms))

    fun summary(from: Long, to: Long): ReportSummary {
        val biz = businessId()
        val sales = one("SELECT COALESCE(SUM(CASE WHEN returnOfSaleId IS NULL THEN 1 ELSE 0 END),0), COALESCE(SUM(totalCents),0) FROM sales WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<?", biz, from, to)
        val pl = rows(PL_SQL, biz, from, to)
        var income = 0L; var direct = 0L; var opex = 0L
        for (r in pl) {
            val net = r[3].toLong() // credits minus debits
            if (r[0] == "INCOME") income += net
            else if (r[1] == "DIRECT_COST") direct -= net
            else opex -= net
        }
        val moneyFlow = one(
            "SELECT COALESCE(SUM(l.debitCents),0), COALESCE(SUM(l.creditCents),0) FROM journal_lines l " +
                "JOIN journal_entries e ON e.id=l.entryId JOIN accounts a ON a.id=l.accountId " +
                "WHERE e.businessId=? AND e.date>=? AND e.date<? AND a.code>='1010' AND a.code<'1100' AND e.sourceType<>'TRANSFER'",
            biz, from, to
        )
        val moneyNow = one("SELECT COALESCE(SUM(balanceCents),0) FROM accounts WHERE businessId=? AND code>='1010' AND code<'1100'", biz)
        val stock = one("SELECT COALESCE(SUM(stockQty*costPriceCents/1000),0), COUNT(*), COALESCE(SUM(CASE WHEN stockQty<=lowStockThreshold THEN 1 ELSE 0 END),0) FROM items WHERE businessId=? AND isActive=1", biz)
        val owedToUs = one("SELECT COALESCE(SUM(balanceCents),0) FROM customers WHERE businessId=? AND balanceCents>0", biz)
        val weOwe = one("SELECT COALESCE(SUM(balanceCents),0) FROM suppliers WHERE businessId=? AND balanceCents>0", biz)
        val jobs = one("SELECT COUNT(*) FROM job_cards WHERE businessId=? AND isVoided=0 AND stage NOT IN ('INVOICED','CANCELLED')", biz)
        val lines = ArrayList<Pair<String, String>>()
        lines.add("Sales (${sales[0]})" to m(sales[1].toLong()))
        lines.add("Total income" to m(income))
        lines.add("Cost of goods" to m(direct))
        lines.add("Gross profit" to m(income - direct))
        lines.add("Other expenses" to m(opex))
        lines.add("Net profit" to m(income - direct - opex))
        lines.add("Money in" to m(moneyFlow[0].toLong()))
        lines.add("Money out" to m(moneyFlow[1].toLong()))
        lines.add("Cash, M-Pesa and banks now" to m(moneyNow[0].toLong()))
        lines.add("Stock at cost now (${stock[1]} items, ${stock[2]} low)" to m(stock[0].toLong()))
        lines.add("Customers owe us" to m(owedToUs[0].toLong()))
        lines.add("We owe suppliers" to m(weOwe[0].toLong()))
        if (jobs.isNotEmpty() && jobs[0] != "0") lines.add("Jobs still open" to jobs[0])
        return ReportSummary(lines)
    }

    fun table(kind: ReportKind, from: Long, to: Long, byMonth: Boolean = false): ReportTable {
        val biz = businessId()
        return when (kind) {
            ReportKind.PROFIT -> profit(biz, from, to)
            ReportKind.TREND -> trend(biz, from, to, byMonth)
            ReportKind.SALES_DAILY -> {
                val r = rows(
                    "SELECT strftime('%Y-%m-%d', createdAt/1000,'unixepoch','localtime') d, COUNT(*), SUM(totalCents) FROM sales " +
                        "WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? GROUP BY d ORDER BY d DESC LIMIT 400", biz, from, to
                )
                ReportTable(
                    "Sales by day", listOf("Day", "Sales", "Total"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong())) },
                    listOf("Total", r.sumOf { it[1].toLong() }.toString(), m(r.sumOf { it[2].toLong() }))
                )
            }
            ReportKind.TOP_ITEMS -> {
                val r = rows(
                    "SELECT si.itemName, SUM(si.quantity), SUM(si.subtotalCents), SUM(si.subtotalCents - si.costPriceCents*si.quantity/1000) " +
                        "FROM sale_items si JOIN sales s ON s.id=si.saleId WHERE s.businessId=? AND s.isVoided=0 AND s.createdAt>=? AND s.createdAt<? " +
                        "GROUP BY si.itemName ORDER BY 3 DESC LIMIT 200", biz, from, to
                )
                ReportTable(
                    "Items sold", listOf("Item", "Qty", "Sales", "Profit"),
                    r.map { listOf(it[0], Qty.format(it[1].toLong()), m(it[2].toLong()), m(it[3].toLong())) },
                    listOf("Total", "", m(r.sumOf { it[2].toLong() }), m(r.sumOf { it[3].toLong() })),
                    "Profit is selling price minus the cost recorded when it was sold."
                )
            }
            ReportKind.BY_METHOD -> {
                val r = rows(
                    "SELECT paymentMethod, COUNT(*), SUM(totalCents) FROM sales WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? " +
                        "GROUP BY paymentMethod ORDER BY 3 DESC", biz, from, to
                )
                ReportTable(
                    "Sales by payment", listOf("Paid by", "Sales", "Total"),
                    r.map { listOf(it[0].lowercase().replaceFirstChar { c -> c.uppercase() }, it[1], m(it[2].toLong())) },
                    listOf("Total", r.sumOf { it[1].toLong() }.toString(), m(r.sumOf { it[2].toLong() }))
                )
            }
            ReportKind.BY_STAFF -> {
                val r = rows(
                    "SELECT COALESCE(u.name,'Unknown'), COUNT(*), SUM(s.totalCents) FROM sales s LEFT JOIN users u ON u.id=s.userId " +
                        "WHERE s.businessId=? AND s.isVoided=0 AND s.createdAt>=? AND s.createdAt<? GROUP BY s.userId ORDER BY 3 DESC", biz, from, to
                )
                ReportTable(
                    "Sales by person", listOf("Person", "Sales", "Total"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong())) },
                    listOf("Total", r.sumOf { it[1].toLong() }.toString(), m(r.sumOf { it[2].toLong() }))
                )
            }
            ReportKind.EXPENSES -> {
                val r = rows(
                    "SELECT COALESCE(a.name, e.category), COUNT(*), SUM(e.amountCents) FROM expenses e " +
                        "LEFT JOIN accounts a ON a.businessId=e.businessId AND a.code=e.category " +
                        "WHERE e.businessId=? AND e.isVoided=0 AND e.createdAt>=? AND e.createdAt<? GROUP BY 1 ORDER BY 3 DESC", biz, from, to
                )
                val total = r.sumOf { it[2].toLong() }
                ReportTable(
                    "Expenses by type", listOf("Type", "Times", "Amount", "Share"),
                    r.map { listOf(prettyName(it[0]), it[1], m(it[2].toLong()), if (total > 0) "${it[2].toLong() * 100 / total}%" else "") },
                    listOf("Total", r.sumOf { it[1].toLong() }.toString(), m(total), "")
                )
            }
            ReportKind.MONEY -> {
                val r = rows("SELECT name, balanceCents FROM accounts WHERE businessId=? AND code>='1010' AND code<'1100' ORDER BY code", biz)
                ReportTable(
                    "Cash, M-Pesa and banks (now)", listOf("Account", "Balance"),
                    r.map { listOf(prettyName(it[0]), m(it[1].toLong())) },
                    listOf("Total", m(r.sumOf { it[1].toLong() }))
                )
            }
            ReportKind.CUSTOMERS -> {
                val r = rows("SELECT name, phone, balanceCents FROM customers WHERE businessId=? AND balanceCents>0 ORDER BY balanceCents DESC LIMIT 500", biz)
                ReportTable(
                    "Customers who owe (now)", listOf("Customer", "Phone", "Owes"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong())) },
                    listOf("Total", "", m(r.sumOf { it[2].toLong() }))
                )
            }
            ReportKind.SUPPLIERS -> {
                val r = rows("SELECT name, phone, balanceCents FROM suppliers WHERE businessId=? AND balanceCents>0 ORDER BY balanceCents DESC LIMIT 500", biz)
                ReportTable(
                    "Suppliers we owe (now)", listOf("Supplier", "Phone", "We owe"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong())) },
                    listOf("Total", "", m(r.sumOf { it[2].toLong() }))
                )
            }
            ReportKind.STOCK, ReportKind.LOW_STOCK -> {
                val low = kind == ReportKind.LOW_STOCK
                val r = rows(
                    "SELECT name, unit, stockQty, costPriceCents, retailPriceCents, stockQty*costPriceCents/1000, lowStockThreshold FROM items " +
                        "WHERE businessId=? AND isActive=1 ${if (low) "AND stockQty<=lowStockThreshold" else ""} ORDER BY ${if (low) "name" else "6 DESC"} LIMIT 1000", biz
                )
                ReportTable(
                    if (low) "Low stock (now)" else "Stock value (now)", listOf("Item", "Qty", "Cost", "Price", "Value"),
                    r.map { listOf(it[0], "${Qty.format(it[2].toLong())} ${it[1]}", m(it[3].toLong()), m(it[4].toLong()), m(it[5].toLong())) },
                    listOf("Total", "", "", "", m(r.sumOf { it[5].toLong() })),
                    "Value is quantity times cost."
                )
            }
            ReportKind.BILLS_OWED -> billsOwed(biz)
            ReportKind.PURCHASES -> {
                val r = rows(
                    "SELECT strftime('%Y-%m-%d', m.createdAt/1000,'unixepoch','localtime'), i.name, m.quantityDelta, m.unitCostCents, " +
                        "m.quantityDelta*m.unitCostCents/1000, m.notes FROM stock_movements m JOIN items i ON i.id=m.itemId " +
                        "WHERE m.businessId=? AND m.movementType='PURCHASE' AND m.referenceId NOT IN (SELECT sourceId FROM journal_entries WHERE sourceType='VOID_REVERSAL' AND sourceId IS NOT NULL) AND m.createdAt>=? AND m.createdAt<? ORDER BY m.createdAt DESC LIMIT 500", biz, from, to
                )
                ReportTable(
                    "Purchases", listOf("Day", "Item", "Qty", "Cost", "Total"),
                    r.map { listOf(it[0], it[1], Qty.format(it[2].toLong()), m(it[3].toLong()), m(it[4].toLong())) },
                    listOf("Total", "", "", "", m(r.sumOf { it[4].toLong() })),
                    "Stock bought, from stock records. Expenses are in Expenses by type."
                )
            }
            ReportKind.BOOKS_CHECK -> booksCheck(biz)
            ReportKind.JOBS -> {
                val r = rows(
                    "SELECT jobNumber, vehiclePlate, customerName, stage, laborCostCents, partsCostCents, createdAt FROM job_cards " +
                        "WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? ORDER BY createdAt DESC LIMIT 500", biz, from, to
                )
                ReportTable(
                    "Jobs", listOf("Job", "Plate", "Customer", "Stage", "Labour", "Parts"),
                    r.map { listOf(it[0], it[1], it[2], it[3].lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() }, m(it[4].toLong()), m(it[5].toLong())) },
                    listOf("Total", "", "", "", m(r.sumOf { it[4].toLong() }), m(r.sumOf { it[5].toLong() }))
                )
            }
            ReportKind.INVOICES -> {
                val r = rows(
                    "SELECT invoiceNumber, customerName, totalAmountCents, paidAmountCents, balanceDueCents, issueDate FROM invoices " +
                        "WHERE businessId=? AND issueDate>=? AND issueDate<? ORDER BY issueDate DESC LIMIT 500", biz, from, to
                )
                ReportTable(
                    "Invoices", listOf("Invoice", "Customer", "Total", "Paid", "Balance"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong()), m(it[3].toLong()), m(it[4].toLong())) },
                    listOf("Total", "", m(r.sumOf { it[2].toLong() }), m(r.sumOf { it[3].toLong() }), m(r.sumOf { it[4].toLong() }))
                )
            }
            ReportKind.MECHANICS -> {
                val r = rows(
                    "SELECT COALESCE(u.name,'Not assigned'), COUNT(*), SUM(j.laborCostCents), SUM(j.partsCostCents) FROM job_cards j " +
                        "LEFT JOIN users u ON u.id=j.assignedTechnicianId WHERE j.businessId=? AND j.isVoided=0 AND j.stage<>'CANCELLED' " +
                        "AND j.createdAt>=? AND j.createdAt<? GROUP BY j.assignedTechnicianId ORDER BY 3 DESC", biz, from, to
                )
                ReportTable(
                    "Work per mechanic", listOf("Mechanic", "Jobs", "Labour", "Parts"),
                    r.map { listOf(it[0], it[1], m(it[2].toLong()), m(it[3].toLong())) },
                    listOf("Total", r.sumOf { it[1].toLong() }.toString(), m(r.sumOf { it[2].toLong() }), m(r.sumOf { it[3].toLong() }))
                )
            }
            ReportKind.PARTS_USED -> {
                val r = rows(
                    "SELECT p.partName, SUM(p.quantity), SUM(p.unitPriceCents*p.quantity/1000), SUM(p.costPriceCents*p.quantity/1000) FROM job_parts p " +
                        "JOIN job_cards j ON j.id=p.jobCardId WHERE j.businessId=? AND j.isVoided=0 AND j.createdAt>=? AND j.createdAt<? " +
                        "GROUP BY p.partName ORDER BY 3 DESC LIMIT 300", biz, from, to
                )
                ReportTable(
                    "Parts used", listOf("Part", "Qty", "Billed", "Cost"),
                    r.map { listOf(it[0], Qty.format(it[1].toLong()), m(it[2].toLong()), m(it[3].toLong())) },
                    listOf("Total", "", m(r.sumOf { it[2].toLong() }), m(r.sumOf { it[3].toLong() }))
                )
            }
        }
    }

    /**
     * Each unpaid credit sale or invoice, with how old it is. Payments are counted against the oldest bills first,
     * so what is still unpaid is the newest bills; anything left over is shown as an earlier balance.
     */
    private fun billsOwed(biz: String): ReportTable {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val out = ArrayList<List<String>>()
        val buckets = LongArray(4) // 0-30, 31-60, 61-90, over 90
        fun put(customer: String, bill: String, date: Long?, amount: Long) {
            if (amount <= 0L) return
            val age = if (date == null) -1L else (now - date) / day
            val b = when { age < 0 -> 3; age <= 30 -> 0; age <= 60 -> 1; age <= 90 -> 2; else -> 3 }
            buckets[b] += amount
            out.add(listOf(customer, bill, if (date == null) "earlier" else stamp(date), if (age < 0) "" else "$age days", m(amount)))
        }
        for (c in rows("SELECT id, name, balanceCents FROM customers WHERE businessId=? AND balanceCents>0 ORDER BY name", biz)) {
            var remaining = c[2].toLong()
            for (inv in rows("SELECT invoiceNumber, issueDate, balanceDueCents FROM invoices WHERE businessId=? AND customerId=? AND balanceDueCents>0 ORDER BY issueDate DESC", biz, c[0])) {
                val take = minOf(remaining, inv[2].toLong())
                put(c[1], inv[0], inv[1].toLong(), take); remaining -= take
            }
            for (sale in rows("SELECT saleNumber, createdAt, totalCents FROM sales WHERE businessId=? AND customerId=? AND paymentMethod='CREDIT' AND isVoided=0 AND totalCents>0 ORDER BY createdAt DESC", biz, c[0])) {
                if (remaining <= 0L) break
                val take = minOf(remaining, sale[2].toLong())
                put(c[1], sale[0], sale[1].toLong(), take); remaining -= take
            }
            put(c[1], "Earlier balance", null, remaining)
        }
        return ReportTable(
            "Unpaid bills, by age", listOf("Customer", "Bill", "Date", "Age", "Unpaid"), out,
            listOf("Total", "", "", "", m(buckets.sum())),
            "Up to 30 days ${m(buckets[0])}. 31 to 60 days ${m(buckets[1])}. 61 to 90 days ${m(buckets[2])}. Over 90 days or earlier ${m(buckets[3])}. Payments are counted against the oldest bill first."
        )
    }

    /**
     * Proves the books agree with the records. Each row compares two independent figures.
     * Anything marked DIFFERS is a mistake in the entries, and the row says where to look.
     */
    fun booksCheck(biz: String): ReportTable {
        val out = ArrayList<List<String>>()
        fun add(name: String, a: Long, b: Long, tolerance: Long = 0L) {
            out.add(listOf(name, m(a), m(b), if (Math.abs(a - b) <= tolerance) "OK" else "DIFFERS"))
        }
        val lines = one("SELECT COALESCE(SUM(l.debitCents),0), COALESCE(SUM(l.creditCents),0) FROM journal_lines l JOIN journal_entries e ON e.id=l.entryId WHERE e.businessId=?", biz)
        add("Total debits equal total credits", lines[0].toLong(), lines[1].toLong())
        val unbalanced = one(
            "SELECT COUNT(*) FROM journal_entries e WHERE e.businessId=? AND ((SELECT COALESCE(SUM(debitCents),0) FROM journal_lines l WHERE l.entryId=e.id) <> " +
                "(SELECT COALESCE(SUM(creditCents),0) FROM journal_lines l WHERE l.entryId=e.id))", biz
        )[0].toLong()
        out.add(listOf("Entries that do not balance", unbalanced.toString(), "0", if (unbalanced == 0L) "OK" else "DIFFERS"))
        val drift = rows(
            "SELECT a.code, a.name, a.balanceCents, COALESCE(SUM(CASE WHEN a.category IN ('ASSET','EXPENSE') THEN l.debitCents-l.creditCents ELSE l.creditCents-l.debitCents END),0) " +
                "FROM accounts a LEFT JOIN journal_lines l ON l.accountId=a.id " +
                "WHERE a.businessId=? GROUP BY a.id HAVING a.balanceCents <> COALESCE(SUM(CASE WHEN a.category IN ('ASSET','EXPENSE') THEN l.debitCents-l.creditCents ELSE l.creditCents-l.debitCents END),0)", biz
        )
        out.add(listOf("Accounts whose balance differs from their entries", drift.size.toString(), "0", if (drift.isEmpty()) "OK" else "DIFFERS"))
        val invValue = one("SELECT COALESCE(SUM(stockQty*costPriceCents/1000),0) FROM items WHERE businessId=? AND isActive=1", biz)[0].toLong()
        val invBook = one("SELECT COALESCE(balanceCents,0) FROM accounts WHERE businessId=? AND code='1300'", biz).firstOrNull()?.toLong() ?: 0L
        // Items are priced at an average cost, so allow a little rounding for each item.
        val itemCount = one("SELECT COUNT(*) FROM items WHERE businessId=?", biz)[0].toLong()
        add("Stock in the books (1300) equals stock on the shelf at cost", invBook, invValue, itemCount * 50)
        val customers = one("SELECT COALESCE(SUM(balanceCents),0) FROM customers WHERE businessId=?", biz)[0].toLong()
        val ar = one("SELECT COALESCE(balanceCents,0) FROM accounts WHERE businessId=? AND code='1200'", biz).firstOrNull()?.toLong() ?: 0L
        // Invoices made without choosing a customer sit in the books only, so count them with the customers.
        val walkIn = one("SELECT COALESCE(SUM(balanceDueCents),0) FROM invoices WHERE businessId=? AND customerId IS NULL", biz)[0].toLong()
        add("Money owed by customers: books equal customer balances and open invoices", ar, customers + walkIn)
        val suppliers = one("SELECT COALESCE(SUM(balanceCents),0) FROM suppliers WHERE businessId=?", biz)[0].toLong()
        val ap = one("SELECT COALESCE(balanceCents,0) FROM accounts WHERE businessId=? AND code='2010'", biz).firstOrNull()?.toLong() ?: 0L
        add("Money owed to suppliers: books equal supplier balances", ap, suppliers)
        val badStock = one(
            "SELECT COUNT(*) FROM items i WHERE i.businessId=? AND i.stockQty <> COALESCE((SELECT SUM(quantityDelta) FROM stock_movements m WHERE m.itemId=i.id),0)", biz
        )[0].toLong()
        out.add(listOf("Items whose stock differs from their stock history", badStock.toString(), "0", if (badStock == 0L) "OK" else "DIFFERS"))
        val negMoney = rows("SELECT name, balanceCents FROM accounts WHERE businessId=? AND code>='1010' AND code<'1100' AND balanceCents<0", biz)
        out.add(listOf("Cash, M-Pesa or bank below zero", negMoney.size.toString(), "0", if (negMoney.isEmpty()) "OK" else "CHECK"))
        val negStock = one("SELECT COUNT(*) FROM items WHERE businessId=? AND isActive=1 AND stockQty<0", biz)[0].toLong()
        out.add(listOf("Items with stock below zero", negStock.toString(), "0", if (negStock == 0L) "OK" else "CHECK"))
        val problems = out.count { it[3] != "OK" }
        return ReportTable(
            "Books check", listOf("Check", "Books", "Records", "Result"), out,
            listOf(if (problems == 0) "Everything agrees" else "$problems to look at", "", "", ""),
            "DIFFERS means a number in the books does not match the records. CHECK means it is possible but unusual, for example money below zero usually means an entry is missing."
        )
    }

    private fun profit(biz: String, from: Long, to: Long): ReportTable {
        val pl = rows(PL_SQL, biz, from, to)
        val out = ArrayList<List<String>>()
        var income = 0L; var direct = 0L; var opex = 0L
        out.add(listOf("INCOME", ""))
        pl.filter { it[0] == "INCOME" }.forEach { out.add(listOf("  " + prettyName(it[2]), m(it[3].toLong()))); income += it[3].toLong() }
        out.add(listOf("Total income", m(income)))
        out.add(listOf("COST OF GOODS", ""))
        pl.filter { it[0] == "EXPENSE" && it[1] == "DIRECT_COST" }.forEach { out.add(listOf("  " + prettyName(it[2]), m(-it[3].toLong()))); direct -= it[3].toLong() }
        out.add(listOf("Gross profit", m(income - direct)))
        out.add(listOf("EXPENSES", ""))
        pl.filter { it[0] == "EXPENSE" && it[1] != "DIRECT_COST" }.forEach { out.add(listOf("  " + prettyName(it[2]), m(-it[3].toLong()))); opex -= it[3].toLong() }
        out.add(listOf("Total expenses", m(opex)))
        return ReportTable(
            "Profit and loss", listOf("", "Amount"), out, listOf("Net profit", m(income - direct - opex)),
            "Built from the books, so it includes every sale, invoice and expense in this period."
        )
    }

    private fun trend(biz: String, from: Long, to: Long, byMonth: Boolean): ReportTable {
        val fmt = if (byMonth) "%Y-%m" else "%Y-%m-%d"
        val sales = rows(
            "SELECT strftime('$fmt', createdAt/1000,'unixepoch','localtime') d, SUM(totalCents) FROM sales " +
                "WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? GROUP BY d", biz, from, to
        ).associate { it[0] to it[1].toLong() }
        val invoices = rows(
            "SELECT strftime('$fmt', issueDate/1000,'unixepoch','localtime') d, SUM(totalAmountCents) FROM invoices " +
                "WHERE businessId=? AND issueDate>=? AND issueDate<? GROUP BY d", biz, from, to
        ).associate { it[0] to it[1].toLong() }
        val exp = rows(
            "SELECT strftime('$fmt', createdAt/1000,'unixepoch','localtime') d, SUM(amountCents) FROM expenses " +
                "WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? GROUP BY d", biz, from, to
        ).associate { it[0] to it[1].toLong() }
        val keys = (sales.keys + invoices.keys + exp.keys).sortedDescending().take(400)
        val rowsOut = keys.map { k ->
            val s = (sales[k] ?: 0L) + (invoices[k] ?: 0L); val e = exp[k] ?: 0L
            listOf(k, m(s), m(e), m(s - e))
        }
        val ts = keys.sumOf { (sales[it] ?: 0L) + (invoices[it] ?: 0L) }; val te = keys.sumOf { exp[it] ?: 0L }
        return ReportTable(
            if (byMonth) "By month" else "By day", listOf(if (byMonth) "Month" else "Day", "Sales", "Expenses", "Difference"),
            rowsOut, listOf("Total", m(ts), m(te), m(ts - te)),
            "Sales include invoices. Difference is sales minus expenses, before the cost of goods."
        )
    }

    fun asText(business: String, periodLabel: String, summary: ReportSummary, table: ReportTable): String {
        val sb = StringBuilder("$business\n${table.title}: $periodLabel\n\n")
        summary.lines.forEach { sb.append("${it.first}: ${it.second}\n") }
        sb.append("\n").append(table.title).append("\n")
        table.rows.forEach { sb.append(it.filter { c -> c.isNotBlank() }.joinToString(" | ")).append("\n") }
        table.totals?.let { sb.append(it.filter { c -> c.isNotBlank() }.joinToString(" | ")).append("\n") }
        return sb.toString()
    }

    companion object {
        /** Credits minus debits per income or expense account for a period. */
        private const val PL_SQL =
            "SELECT a.category, a.subCategory, a.name, SUM(l.creditCents - l.debitCents) FROM journal_lines l " +
                "JOIN journal_entries e ON e.id=l.entryId JOIN accounts a ON a.id=l.accountId " +
                "WHERE e.businessId=? AND e.date>=? AND e.date<? AND a.category IN ('INCOME','EXPENSE') " +
                "GROUP BY a.id HAVING SUM(l.creditCents - l.debitCents) <> 0 ORDER BY a.code"
    }
}
