package dev.cwd.accountpal.implementation.inbox

import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.implementation.inbox.dto.*
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal class RemoteInboxRepository(
    private val client: ApiClient,
    private val transactionChanges: MutableSharedFlow<Unit>,
) : InboxRepository {
    private val changes = MutableSharedFlow<Unit>()
    override val inboxChanges = changes.asSharedFlow()

    override suspend fun getInbox() = when (val result = client.get<InboxDto>("inbox")) {
        is ApiResult.Success -> RepositoryResult.Success(result.data.toDomain())
        is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
    }

    override suspend fun submitAlert(alert: SharedAlert): RepositoryResult<AlertReceipt, InboxError> {
        if (alert.text.isBlank() || alert.owner.isBlank()) return RepositoryResult.Failure(InboxError.INVALID_INPUT)
        return when (val result = client.post<AlertDto, ReceiptDto>("inbox", alert.toDto())) {
            is ApiResult.Success -> {
                changes.emit(Unit)
                RepositoryResult.Success(result.data.toDomain())
            }
            is ApiResult.Failure -> failure(result.error)
        }
    }

    override suspend fun approveExpense(id: String, approval: ExpenseApproval): RepositoryResult<Unit, InboxError> {
        if (approval.entry.validate() != null) return RepositoryResult.Failure(InboxError.INVALID_INPUT)
        val result = client.post<ApprovalDto, Unit>("inbox/$id/approve", approval.toDto())
        if (result is ApiResult.Success) transactionChanges.emit(Unit)
        return finish(result)
    }

    override suspend fun ignoreExpense(id: String) = finish(client.post<Unit>("inbox/$id/ignore"))

    override suspend fun retryExtraction(id: String) = finish(client.post<Unit>("inbox/$id/retry"))

    override suspend fun changeMapping(id: String, accountId: String) =
        finish(client.post<MappingChangeDto, Unit>("mappings/$id", MappingChangeDto(accountId)))

    override suspend fun forgetMapping(id: String) =
        finish(client.post<MappingChangeDto, Unit>("mappings/$id", MappingChangeDto(null)))

    private suspend fun finish(result: ApiResult<Unit>): RepositoryResult<Unit, InboxError> {
        if (result is ApiResult.Failure) return failure(result.error)
        changes.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    private fun failure(error: ApiError): RepositoryResult<Nothing, InboxError> {
        if (error is ApiError.Http) {
            val reason = InboxError.entries.find { it.name == error.code }
            if (reason != null) return RepositoryResult.Failure(reason)
            if (error.status == 400) return RepositoryResult.Failure(InboxError.INVALID_INPUT)
        }
        return RepositoryResult.CommonFailure(error.toCommonError())
    }
}
