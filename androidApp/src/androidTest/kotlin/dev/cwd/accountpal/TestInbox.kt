package dev.cwd.accountpal

import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestInbox : InboxRepository, PendingAlertsRepository {
    override val inboxChanges = MutableSharedFlow<Unit>()
    override val pendingCount = MutableStateFlow(0)
    override val notice = MutableStateFlow<UploadNotice?>(null)
    override fun dismissNotice() { notice.value = null }
    override suspend fun enqueue(text: String): Unit = error("Unexpected enqueue")
    override suspend fun uploadPending(): UploadResult = error("Unexpected upload")
    var receipt: RepositoryResult<AlertReceipt, InboxError> = RepositoryResult.Success(AlertReceipt.ACCEPTED)
    val uploads = mutableListOf<SharedAlert>()
    var contents = InboxContents(emptyList(), emptyList())
    var approved: ExpenseApproval? = null

    override suspend fun getInbox() = RepositoryResult.Success(contents)
    override suspend fun submitAlert(alert: SharedAlert): RepositoryResult<AlertReceipt, InboxError> {
        uploads.add(alert)
        return receipt
    }

    override suspend fun approveExpense(id: String, approval: ExpenseApproval): RepositoryResult<Unit, InboxError> {
        approved = approval
        return ignoreExpense(id)
    }

    override suspend fun ignoreExpense(id: String): RepositoryResult<Unit, InboxError> {
        contents = contents.copy(drafts = contents.drafts.filterNot { it.id == id })
        inboxChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun retryExtraction(id: String): Nothing = error("Unexpected retry")

    override suspend fun changeMapping(id: String, accountId: String): RepositoryResult<Unit, InboxError> {
        contents = contents.copy(mappings = contents.mappings.map { if (it.id == id) it.copy(accountId = accountId) else it })
        inboxChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun forgetMapping(id: String): RepositoryResult<Unit, InboxError> {
        contents = contents.copy(mappings = contents.mappings.filterNot { it.id == id })
        inboxChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }
}
