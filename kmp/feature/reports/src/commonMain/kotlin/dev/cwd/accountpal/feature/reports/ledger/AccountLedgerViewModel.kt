package dev.cwd.accountpal.feature.reports.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AccountLedgerViewModel(
    private val accountName: String,
    private val mode: AccountLedgerMode,
    private val reportsRepository: ReportsRepository,
    private val totalsRange: LedgerTotalsRange,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    private val history = when (mode) {
        AccountLedgerMode.FullHistory -> LedgerHistory.ALL
        is AccountLedgerMode.Report -> LedgerHistory.WITHIN_RANGE
    }
    private val initialRange = when (mode) {
        AccountLedgerMode.FullHistory -> totalsRange.value
        is AccountLedgerMode.Report -> mode.range
    }
    private val mutableState = MutableStateFlow(AccountLedgerScreenState(accountName, mode, initialRange))
    val state = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun applyTotalsRange(range: DateRange): Boolean {
        if (!viewModelScope.isActive || mode != AccountLedgerMode.FullHistory || !range.isValid()) return false
        if (state.value.range == range) return true
        totalsRange.value = range
        mutableState.value = state.value.copy(range = range, content = AccountLedgerContent.Loading)
        refresh()
        return true
    }

    fun clearTotalsRange() {
        applyTotalsRange(DateRange())
    }

    fun refresh() {
        if (!viewModelScope.isActive) return
        loadJob?.cancel()
        val range = state.value.range
        val loaded = state.value.content as? AccountLedgerContent.Loaded
        setContent(loaded?.copy(isRefreshing = true, refreshError = null) ?: AccountLedgerContent.Loading)
        loadJob = viewModelScope.launch {
            val result = reportsRepository.getAccountLedger(accountName, range, history)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> showLedger(result.data)
                is RepositoryResult.Failure -> showError(AccountLedgerScreenError.Ledger(result.error))
                is RepositoryResult.CommonFailure -> showError(AccountLedgerScreenError.Common(result.error))
            }
        }
    }

    private fun showLedger(ledger: AccountLedger) {
        val groups = ledger.entries.groupBy(AccountLedgerEntry::date)
            .map { (date, entries) -> LedgerDateGroup(date, entries) }
        val summary = when (mode) {
            AccountLedgerMode.FullHistory -> LedgerSummary.Totals(ledger.debit, ledger.credit, ledger.net)
            is AccountLedgerMode.Report -> LedgerSummary.Report(ledger.opening, ledger.debit, ledger.credit, ledger.closing)
        }
        setContent(AccountLedgerContent.Loaded(ledger.account, summary, groups))
    }

    private fun showError(error: AccountLedgerScreenError) {
        val loaded = state.value.content as? AccountLedgerContent.Loaded
        setContent(loaded?.copy(isRefreshing = false, refreshError = error) ?: AccountLedgerContent.Error(error))
    }

    fun retry() = refresh()

    fun dismissRefreshError() {
        if (!viewModelScope.isActive) return
        val loaded = state.value.content as? AccountLedgerContent.Loaded ?: return
        setContent(loaded.copy(refreshError = null))
    }

    private fun setContent(content: AccountLedgerContent) {
        mutableState.value = state.value.copy(content = content)
    }
}
