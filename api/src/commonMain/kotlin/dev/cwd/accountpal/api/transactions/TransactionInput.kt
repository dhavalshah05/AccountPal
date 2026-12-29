package dev.cwd.accountpal.api.transactions

import kotlinx.datetime.LocalDate

data class TransactionInput(
    val date: LocalDate,
    val amountInPaisa: Long,
    val creditAccountId: String,
    val debitAccountId: String,
    val description: String = "",
) {
    val trimmedDescription: String get() = description.trim()

    fun validate(): TransactionError? = when {
        amountInPaisa <= 0 -> TransactionError.INVALID_AMOUNT
        creditAccountId.isBlank() -> TransactionError.INVALID_CREDIT_ACCOUNT
        debitAccountId.isBlank() -> TransactionError.INVALID_DEBIT_ACCOUNT
        else -> null
    }
}
