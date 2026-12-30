package dev.cwd.accountpal.feature.transactions.listing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TransactionsViewModel internal constructor(
    private val repository: TransactionsRepository,
    dispatcher: CoroutineDispatcher,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(repository: TransactionsRepository) : this(repository, Dispatchers.Main)

    private val mutableState = MutableStateFlow(TransactionsScreenState())
    val state: StateFlow<TransactionsScreenState> = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.transactionChanges.collect { refresh() }
        }
        refresh()
    }

    fun applyDateRange(range: DateRange) {
        if (!viewModelScope.isActive) return
        if (!range.isValid()) {
            mutableState.value = state.value.copy(
                actionError = TransactionActionError.Business(TransactionError.INVALID_DATE_RANGE),
            )
            return
        }
        mutableState.value = state.value.copy(
            dateRange = range,
            content = TransactionsContent.Loading,
            actionError = null,
        )
        refresh()
    }

    fun clearDateRange() = applyDateRange(DateRange())

    fun refresh() {
        if (!viewModelScope.isActive) return
        loadJob?.cancel()
        val range = state.value.dateRange
        val loaded = state.value.content as? TransactionsContent.Loaded
        setContent(loaded?.copy(isRefreshing = true, refreshError = null) ?: TransactionsContent.Loading)

        loadJob = viewModelScope.launch {
            val result = repository.getTransactions(range)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> showTransactions(result.data)
                is RepositoryResult.Failure -> showLoadError(TransactionActionError.Business(result.error))
                is RepositoryResult.CommonFailure -> showLoadError(TransactionActionError.Common(result.error))
            }
        }
    }

    fun retry() = refresh()

    fun dismissRefreshError() {
        if (!viewModelScope.isActive) return
        val loaded = state.value.content as? TransactionsContent.Loaded ?: return
        setContent(loaded.copy(refreshError = null))
    }

    private fun showTransactions(transactions: List<Transaction>) {
        val groups = transactions.groupBy { it.date }.map { (date, entries) ->
            TransactionGroup(date, entries)
        }
        setContent(TransactionsContent.Loaded(groups))
    }

    private fun showLoadError(error: TransactionActionError) {
        val loaded = state.value.content as? TransactionsContent.Loaded
        setContent(loaded?.copy(isRefreshing = false, refreshError = error) ?: TransactionsContent.Error(error))
    }

    private fun setContent(content: TransactionsContent) {
        mutableState.value = state.value.copy(content = content)
    }

    fun requestDelete(transaction: Transaction) {
        if (!viewModelScope.isActive || state.value.deletion != TransactionDeletionState.Idle) return
        mutableState.value = state.value.copy(
            deletion = TransactionDeletionState.Confirming(transaction),
            actionError = null,
        )
    }

    fun cancelDelete() {
        if (!viewModelScope.isActive || state.value.deletion !is TransactionDeletionState.Confirming) return
        mutableState.value = state.value.copy(deletion = TransactionDeletionState.Idle)
    }

    fun confirmDelete() {
        if (!viewModelScope.isActive) return
        val pending = state.value.deletion as? TransactionDeletionState.Confirming ?: return
        mutableState.value = state.value.copy(deletion = TransactionDeletionState.Deleting(pending.transaction))
        viewModelScope.launch {
            val result = repository.deleteTransaction(pending.transaction)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> mutableState.value = state.value.copy(
                    deletion = TransactionDeletionState.Idle,
                    undoDeletion = result.data,
                )
                is RepositoryResult.Failure -> showActionError(TransactionActionError.Business(result.error))
                is RepositoryResult.CommonFailure -> showActionError(TransactionActionError.Common(result.error))
            }
        }
    }

    fun undoDelete() {
        if (!viewModelScope.isActive || state.value.deletion != TransactionDeletionState.Idle) return
        val receipt = state.value.undoDeletion ?: return
        mutableState.value = state.value.copy(deletion = TransactionDeletionState.Restoring, actionError = null)
        viewModelScope.launch {
            val result = repository.restoreTransaction(receipt)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> mutableState.value = state.value.copy(
                    deletion = TransactionDeletionState.Idle,
                    undoDeletion = null,
                )
                is RepositoryResult.Failure -> showActionError(TransactionActionError.Business(result.error))
                is RepositoryResult.CommonFailure -> showActionError(TransactionActionError.Common(result.error))
            }
        }
    }

    private fun showActionError(error: TransactionActionError) {
        val unavailable = error == TransactionActionError.Business(TransactionError.RESTORE_UNAVAILABLE)
        mutableState.value = state.value.copy(
            deletion = TransactionDeletionState.Idle,
            undoDeletion = if (unavailable) null else state.value.undoDeletion,
            actionError = error,
        )
    }

    fun dismissUndo() {
        if (!viewModelScope.isActive || state.value.deletion != TransactionDeletionState.Idle) return
        mutableState.value = state.value.copy(undoDeletion = null)
    }

    fun dismissActionError() {
        if (!viewModelScope.isActive) return
        mutableState.value = state.value.copy(actionError = null)
    }
}
