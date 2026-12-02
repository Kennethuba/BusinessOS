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
