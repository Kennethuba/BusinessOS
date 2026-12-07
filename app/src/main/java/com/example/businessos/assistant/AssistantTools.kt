package com.example.businessos.assistant

import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.model.Money
import com.example.businessos.data.model.PaymentMethod
import com.example.businessos.data.repository.BusinessOsRepository
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** What the assistant can look at and do. Reads run at once; actions wait for the owner's tap. */
class AssistantTools(
    private val database: AppDatabase,
    private val repo: BusinessOsRepository
) {
    companion object {
        val ACTION_TOOLS = setOf("record_expense")

        fun periodStart(period: String, now: Long = System.currentTimeMillis()): Long {
            val c = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            when (period) {
                "today" -> {}
                "yesterday" -> c.add(Calendar.DAY_OF_YEAR, -1)
                "week" -> {
                    val back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
                    c.add(Calendar.DAY_OF_YEAR, -back)
                }
                "month" -> c.set(Calendar.DAY_OF_MONTH, 1)
                "year" -> { c.set(Calendar.DAY_OF_YEAR, 1) }
                else -> return 0L
            }
            return c.timeInMillis
        }

        fun periodEnd(period: String, now: Long = System.currentTimeMillis()): Long =
            if (period == "yesterday") periodStart("today", now) else Long.MAX_VALUE
    }

    fun definitions(): JSONArray {
        fun tool(name: String, desc: String, props: JSONObject, required: List<String> = emptyList()) =
            JSONObject().put("name", name).put("description", desc).put(
                "input_schema",
                JSONObject().put("type", "object").put("properties", props)
                    .put("required", JSONArray(required))
            )

        val period = JSONObject().put(
            "period",
            JSONObject().put("type", "string")
                .put("enum", JSONArray(listOf("today", "yesterday", "week", "month", "year", "all")))
                .put("description", "Time range. week starts Monday.")
        )
        return JSONArray()
            .put(tool("business_summary",
                "Sales total and count, expenses total and by type, and money in minus money out for a period.", period, listOf("period")))
            .put(tool("stock_report",
                "Stock on hand with cost and selling price. Use filter low for items at or below their alert level, or text to search by name.",
                JSONObject().put("filter", JSONObject().put("type", "string").put("description", "all, low, or part of an item name"))))
            .put(tool("who_owes_us",
                "Customers with an unpaid balance (credit sales), largest first.", JSONObject()))
            .put(tool("money_balances",
                "Current balance in cash, M-Pesa and each bank account.", JSONObject()))
            .put(tool("record_expense",
                "Record a business expense. The owner must confirm before it is saved. Ask for anything missing first.",
                JSONObject()
                    .put("category", JSONObject().put("type", "string").put("description", "Expense type, e.g. Salaries, Rent, Transport, Electricity & Water"))
                    .put("title", JSONObject().put("type", "string").put("description", "Short description"))
                    .put("amount", JSONObject().put("type", "number").put("description", "Amount in Kenya shillings"))
                    .put("paid_from", JSONObject().put("type", "string").put("enum", JSONArray(listOf("cash", "mpesa", "bank")))),
                listOf("category", "title", "amount", "paid_from")))
            .put(JSONObject().put("type", "web_search_20250305").put("name", "web_search").put("max_uses", 3))
    }

    /** One line the owner reads before confirming an action. */
    fun describeAction(name: String, input: JSONObject): String = when (name) {
        "record_expense" -> "Record expense: ${input.optString("title")} (${input.optString("category")}) " +
            "${Money.fromShillingsDouble(input.optDouble("amount", 0.0)).formatted} paid from ${input.optString("paid_from")}"
        else -> name
    }

    suspend fun run(name: String, input: JSONObject): String = try {
        when (name) {
            "business_summary" -> summary(input.optString("period", "today"))
            "stock_report" -> stock(input.optString("filter", "all"))
            "who_owes_us" -> owing()
            "money_balances" -> balances()
            "record_expense" -> expense(input)
            else -> "Unknown tool $name"
        }
    } catch (e: Exception) {
        "That could not be done: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun cents(v: Long) = Money(v).formatted

    private fun rows(sql: String, args: Array<String>): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        database.openHelper.readableDatabase.query(sql, args).use { c ->
            while (c.moveToNext()) out.add(Array(c.columnCount) { c.getString(it) ?: "" })
        }
        return out
    }

    private fun summary(period: String): String {
        val biz = repo.getActiveBusinessId()
        val from = periodStart(period); val to = periodEnd(period)
        val a = arrayOf(biz, from.toString(), to.toString())
        val sales = rows("SELECT COUNT(*), COALESCE(SUM(totalCents),0) FROM sales WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<?", a)[0]
        val byType = rows("SELECT category, COALESCE(SUM(amountCents),0) FROM expenses WHERE businessId=? AND isVoided=0 AND createdAt>=? AND createdAt<? GROUP BY category ORDER BY 2 DESC", a)
        val expTotal = byType.sumOf { it[1].toLong() }
        val sb = StringBuilder("Period: $period\nSales: ${sales[0]} sales, total ${cents(sales[1].toLong())}\n")
        sb.append("Expenses: total ${cents(expTotal)}\n")
        byType.forEach { sb.append("  ${it[0]}: ${cents(it[1].toLong())}\n") }
        sb.append("Sales minus expenses (not true profit, stock cost not removed): ${cents(sales[1].toLong() - expTotal)}")
        return sb.toString()
    }

    private fun stock(filter: String): String {
        val biz = repo.getActiveBusinessId()
        val f = filter.trim().lowercase()
        val base = "SELECT name, unit, stockQty, costPriceCents, retailPriceCents, lowStockThreshold FROM items WHERE businessId=? AND isActive=1"
        val list = when {
            f == "low" -> rows("$base AND stockQty<=lowStockThreshold ORDER BY name LIMIT 60", arrayOf(biz))
            f.isEmpty() || f == "all" -> rows("$base ORDER BY name LIMIT 60", arrayOf(biz))
            else -> rows("$base AND LOWER(name) LIKE ? ORDER BY name LIMIT 60", arrayOf(biz, "%$f%"))
        }
        if (list.isEmpty()) return "No matching items."
        return list.joinToString("\n") {
            "${it[0]}: ${it[2].toLong() / 1000.0} ${it[1]}, cost ${cents(it[3].toLong())}, price ${cents(it[4].toLong())}, alert at ${it[5].toLong() / 1000.0}"
        }
    }

    private fun owing(): String {
        val biz = repo.getActiveBusinessId()
        val list = rows("SELECT name, balanceCents FROM customers WHERE businessId=? AND balanceCents>0 ORDER BY balanceCents DESC LIMIT 60", arrayOf(biz))
        if (list.isEmpty()) return "Nobody owes the business anything."
        val total = list.sumOf { it[1].toLong() }
        return "Total owed ${cents(total)}\n" + list.joinToString("\n") { "${it[0]}: ${cents(it[1].toLong())}" }
    }

    private fun balances(): String {
        val biz = repo.getActiveBusinessId()
        val list = rows("SELECT code, name, balanceCents FROM accounts WHERE businessId=? AND code>='1010' AND code<'1100' ORDER BY code", arrayOf(biz))
        if (list.isEmpty()) return "No money accounts yet."
        return list.joinToString("\n") { "${it[1]}: ${cents(it[2].toLong())}" }
    }

    private suspend fun expense(input: JSONObject): String {
        val amount = input.optDouble("amount", 0.0)
        if (amount <= 0.0) return "Amount must be more than zero."
        val method = when (input.optString("paid_from")) {
            "mpesa" -> PaymentMethod.MPESA
            "bank" -> PaymentMethod.BANK
            else -> PaymentMethod.CASH
        }
        val code = when (method) { PaymentMethod.MPESA -> "1020"; PaymentMethod.BANK -> "1030"; else -> "1010" }
        val r = repo.recordExpense(
            category = input.optString("category").ifBlank { "General & Miscellaneous" },
            title = input.optString("title"),
            amount = Money.fromShillingsDouble(amount),
            paymentMethod = method,
            paidFromCode = code
        )
        return if (r.isSuccess) "Saved." else "Not saved: ${r.exceptionOrNull()?.message}"
    }
}
