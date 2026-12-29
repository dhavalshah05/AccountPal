package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionInput
import kotlin.time.Instant

internal data class TransactionRecord(
    val id: String,
    val input: TransactionInput,
    val createdAt: Instant,
    val deletedAt: Instant? = null,
) {
    fun toTransaction(accounts: Map<String, Account>) = Transaction(
        id = id,
        date = input.date,
        amountInPaisa = input.amountInPaisa,
        creditAccountId = input.creditAccountId,
        creditAccountName = accounts.getValue(input.creditAccountId).name,
        debitAccountId = input.debitAccountId,
        debitAccountName = accounts.getValue(input.debitAccountId).name,
        description = input.description,
    )
}
