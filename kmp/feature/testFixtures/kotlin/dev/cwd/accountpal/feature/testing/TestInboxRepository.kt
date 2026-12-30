package dev.cwd.accountpal.feature.testing

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestInboxRepository : InboxRepository {
    var data = InboxContents(emptyList(), emptyList())
    var offline = false
    var loads = 0
    var error: InboxError? = null
    var gate: CompletableDeferred<Unit>? = null
    val writes = mutableListOf<String>()
    var approval: ExpenseApproval? = null
    override val inboxChanges = MutableSharedFlow<Unit>()

    override suspend fun getInbox(): RepositoryResult<InboxContents, Nothing> {
        loads++
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return RepositoryResult.Success(data)
    }

    private suspend fun write(action: String): RepositoryResult<Unit, InboxError> {
        writes.add(action)
        gate?.await()
        error?.let { return RepositoryResult.Failure(it) }
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        inboxChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun submitAlert(alert: SharedAlert): Nothing = error("Unexpected upload")
    override suspend fun approveExpense(id: String, approval: ExpenseApproval): RepositoryResult<Unit, InboxError> {
        this.approval = approval
        return write("approve $id")
    }
    override suspend fun ignoreExpense(id: String) = write("ignore $id")
    override suspend fun retryExtraction(id: String) = write("retry $id")
    override suspend fun changeMapping(id: String, accountId: String) = write("change $id $accountId")
    override suspend fun forgetMapping(id: String) = write("forget $id")
}

internal class TestPendingAlerts : PendingAlertsRepository {
    override val pendingCount = MutableStateFlow(0)
    override val notice = MutableStateFlow<UploadNotice?>(null)
    override fun dismissNotice() { notice.value = null }
    override suspend fun enqueue(text: String): Nothing = error("Unexpected enqueue")
    override suspend fun uploadPending(): Nothing = error("Unexpected upload")
}
