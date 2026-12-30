package dev.cwd.accountpal.api.transactions

import kotlinx.datetime.LocalDate

data class Transaction(
    val id: String,
    val date: LocalDate,
    val amountInPaisa: Long,
    val creditAccountId: String,
    val creditAccountName: String,
    val debitAccountId: String,
    val debitAccountName: String,
    val description: String,
)
