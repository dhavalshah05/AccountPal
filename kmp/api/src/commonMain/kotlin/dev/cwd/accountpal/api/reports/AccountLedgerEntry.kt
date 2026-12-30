package dev.cwd.accountpal.api.reports

import kotlinx.datetime.LocalDate

data class AccountLedgerEntry(
    val id: String,
    val date: LocalDate,
    val otherAccount: String,
    val description: String,
    val debitInPaisa: Long?,
    val creditInPaisa: Long?,
) {
    fun isValid(): Boolean {
        if (id.isBlank() || otherAccount.isBlank()) return false
        if (debitInPaisa != null && debitInPaisa <= 0) return false
        if (creditInPaisa != null && creditInPaisa <= 0) return false
        // A transaction within one account appears once, with the same amount on both sides.
        if (debitInPaisa != null && creditInPaisa != null) return debitInPaisa == creditInPaisa
        return debitInPaisa != null || creditInPaisa != null
    }
}
