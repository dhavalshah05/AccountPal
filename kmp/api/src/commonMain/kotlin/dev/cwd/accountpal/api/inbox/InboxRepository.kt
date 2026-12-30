package dev.cwd.accountpal.api.inbox

import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.Flow

enum class InboxError {
    DUPLICATE_EXPENSE, DRAFT_UNAVAILABLE, MAPPING_UNAVAILABLE, SMS_IMPORT_DISABLED, INVALID_INPUT, OWNER_MISMATCH,
}

enum class AlertReceipt { ACCEPTED, ALREADY_RECEIVED }

interface InboxRepository {
    val inboxChanges: Flow<Unit>
    suspend fun getInbox(): RepositoryResult<InboxContents, Nothing>
    suspend fun submitAlert(alert: SharedAlert): RepositoryResult<AlertReceipt, InboxError>
    suspend fun approveExpense(id: String, approval: ExpenseApproval): RepositoryResult<Unit, InboxError>
    suspend fun ignoreExpense(id: String): RepositoryResult<Unit, InboxError>
    suspend fun retryExtraction(id: String): RepositoryResult<Unit, InboxError>
    suspend fun changeMapping(id: String, accountId: String): RepositoryResult<Unit, InboxError>
    suspend fun forgetMapping(id: String): RepositoryResult<Unit, InboxError>
}
