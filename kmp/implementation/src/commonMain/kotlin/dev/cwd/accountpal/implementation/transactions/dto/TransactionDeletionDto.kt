package dev.cwd.accountpal.implementation.transactions.dto

import dev.cwd.accountpal.api.transactions.TransactionDeletion
import kotlinx.serialization.Serializable

@Serializable
internal data class TransactionDeletionDto(val deletedAt: String)

internal fun TransactionDeletionDto.toDomain(transactionId: String): TransactionDeletion? {
    if (deletedAt.isBlank()) return null
    return TransactionDeletion(transactionId, deletedAt)
}

internal fun TransactionDeletion.toDto() = TransactionDeletionDto(deletedAt)
