package com.example.businessos.data.model

/** Where money that is not a sale came from. [accountCode] is the account the other side is booked to. */
enum class MoneyInSource(val label: String, val accountCode: String) {
    INCOME("Other income", "4030"),
    OWNER("Owner added money", "3010"),
    LOAN("Loan received", "2020")
}

/** One movement in an account: [effect] is the change to the account's balance. */
data class AccountActivityRow(
    val entryId: String,
    val date: Long,
    val entryNumber: String,
    val description: String,
    val sourceType: JournalSourceType,
    val effect: Money,
    val otherAccounts: List<String>,
    val balanceAfter: Money
)

/** "Rent Expense (Kodi ya Chumba)" gives "Rent Expense". */
fun englishAccountName(raw: String): String =
    Regex("^(.*?)\\s*\\((.*)\\)\\s*$").matchEntire(raw)?.groupValues?.get(1) ?: raw


/** One line of a journal entry, for the entry detail page. */
data class EntryLineView(val accountName: String, val debit: Money, val credit: Money, val note: String)

/** Everything about one entry: what it is, who entered it, and which accounts moved. */
data class EntryDetail(
    val id: String, val number: String, val date: Long, val description: String,
    val type: JournalSourceType, val createdBy: String, val isReversed: Boolean, val lines: List<EntryLineView>
)

/** One bill (positive) or payment (negative) with a supplier. */
data class SupplierStatementRow(val entryId: String, val date: Long, val number: String, val description: String, val amountCents: Long)

/** One item on a purchase of several items. */
data class PurchaseLine(val itemId: String, val quantity: Long, val unitCost: Money, val sizeLabel: String?)

/** Money that came into and went out of cash, M-Pesa and bank accounts in a period. Moves between your own accounts are left out. */
data class CashbookTotals(val moneyIn: Money, val moneyOut: Money)

/** The numbers on the Home page for one period. Owed amounts are as at now. */
data class HomeSummary(
    val sales: Money, val purchases: Money, val moneyIn: Money, val moneyOut: Money,
    val profit: Money, val owedToYou: Money, val youOwe: Money
)
