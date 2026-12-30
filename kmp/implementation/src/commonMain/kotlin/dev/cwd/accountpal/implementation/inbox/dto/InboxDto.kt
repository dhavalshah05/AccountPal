package dev.cwd.accountpal.implementation.inbox.dto

import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.implementation.transactions.dto.TransactionInputDto
import dev.cwd.accountpal.implementation.transactions.dto.toDto
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
internal data class InboxDto(val drafts: List<DraftDto>, val mappings: List<MappingDto>)

@Serializable
internal data class DraftDto(
    val id: String,
    val date: LocalDate,
    val amountInPaisa: Long? = null,
    val source: String? = null,
    val merchant: String? = null,
    val creditAccountId: String? = null,
    val debitAccountId: String? = null,
    val duplicate: Boolean,
    val retrying: Boolean,
    val readyForReview: Boolean,
)

@Serializable
internal data class MappingDto(val id: String, val kind: MappingType, val label: String, val accountId: String)

@Serializable
internal data class MappingChangeDto(val accountId: String?)

@Serializable
internal data class AlertDto(val owner: String, val text: String, val received: LocalDate)

@Serializable
internal data class ReceiptDto(val accepted: Boolean)

@Serializable
internal data class ApprovalDto(val entry: TransactionInputDto, val remember: Boolean, val confirmDuplicate: Boolean)

internal fun InboxDto.toDomain() = InboxContents(drafts.map { it.toDomain() }, mappings.map { it.toDomain() })

private fun DraftDto.toDomain(): ExpenseDraft {
    val status = when {
        readyForReview -> ExpenseDraftStatus.READY_FOR_REVIEW
        retrying -> ExpenseDraftStatus.RETRYING
        else -> ExpenseDraftStatus.PROCESSING
    }
    return ExpenseDraft(id, date, amountInPaisa, source, merchant, creditAccountId, debitAccountId, status, duplicate)
}

private fun MappingDto.toDomain() = AccountMapping(id, kind, label, accountId)

internal fun ExpenseApproval.toDto() = ApprovalDto(entry.toDto(), remember, confirmDuplicate)
internal fun SharedAlert.toDto() = AlertDto(owner, text, received)
internal fun ReceiptDto.toDomain() = if (accepted) AlertReceipt.ACCEPTED else AlertReceipt.ALREADY_RECEIVED
