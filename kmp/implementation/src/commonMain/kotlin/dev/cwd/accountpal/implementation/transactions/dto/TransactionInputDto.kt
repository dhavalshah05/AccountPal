package dev.cwd.accountpal.implementation.transactions.dto

import dev.cwd.accountpal.api.transactions.TransactionInput
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
internal data class TransactionInputDto(
    val date: LocalDate,
    val amountInPaisa: Long,
    val creditAccountId: String,
    val debitAccountId: String,
    val description: String,
)

internal fun TransactionInput.toDto() = TransactionInputDto(
    date, amountInPaisa, creditAccountId, debitAccountId, trimmedDescription,
)

@Serializable
internal data class TransactionEditDto(val original: TransactionDto, val changes: TransactionInputDto)
