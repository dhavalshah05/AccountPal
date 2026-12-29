package dev.cwd.accountpal.implementation.transactions.dto

import dev.cwd.accountpal.api.transactions.Transaction
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
internal data class TransactionDto(
    val id: String,
    val date: LocalDate,
    val amountInPaisa: Long,
    val creditAccountId: String,
    val creditAccountName: String,
    val debitAccountId: String,
    val debitAccountName: String,
    val description: String,
)

internal fun TransactionDto.toDomain(): Transaction? {
    if (id.isBlank() || amountInPaisa <= 0) return null
    if (creditAccountId.isBlank() || creditAccountName.isBlank()) return null
    if (debitAccountId.isBlank() || debitAccountName.isBlank()) return null
    return Transaction(
        id, date, amountInPaisa, creditAccountId, creditAccountName, debitAccountId, debitAccountName, description,
    )
}

internal fun Transaction.toDto() = TransactionDto(
    id, date, amountInPaisa, creditAccountId, creditAccountName, debitAccountId, debitAccountName, description,
)
