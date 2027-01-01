package dev.cwd.accountpal.feature.reports.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.common.formatMoney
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
    private var entries = emptyList<AccountLedgerEntry>()

    init {
        refresh()
    }

    fun selectFilter(filter: LedgerFilter) {
        if (!viewModelScope.isActive || filter == state.value.filter) return
        val current = state.value.content
        val content = if (current is AccountLedgerContent.Loaded) {
            current.copy(groups = visibleGroups(filter))
        } else current
        mutableState.value = state.value.copy(filter = filter, content = content)
    }

    private fun visibleGroups(filter: LedgerFilter): List<LedgerDateGroup> {
        val visible = when (filter) {
            LedgerFilter.ALL -> entries
            LedgerFilter.CREDIT -> entries.filter { it.creditInPaisa != null }
            LedgerFilter.DEBIT -> entries.filter { it.debitInPaisa != null }
        }
        return visible.groupBy(AccountLedgerEntry::date).map { (date, day) ->
            LedgerDateGroup(date, day.map { it.toRow(filter) })
        }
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
        entries = ledger.entries
        val groups = visibleGroups(state.value.filter)
        val summary = when (mode) {
            AccountLedgerMode.FullHistory -> LedgerSummary.Totals(ledger.debit, ledger.credit, ledger.net)
            is AccountLedgerMode.Report -> ledger.reportSummary()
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

private fun AccountLedger.reportSummary(): LedgerSummary = when (account.accountType) {
    AccountType.INCOME -> LedgerSummary.Activity(debit, credit, "Net income", -net)
    AccountType.EXPENSE -> LedgerSummary.Activity(debit, credit, "Net expense", net)
    AccountType.ASSET, AccountType.LIABILITY, AccountType.EQUITY -> LedgerSummary.Report(opening, debit, credit, closing)
}

private fun AccountLedgerEntry.toRow(filter: LedgerFilter) = LedgerEntryRow(
    id = id,
    title = description.ifBlank { otherAccount },
    showSideLabels = filter == LedgerFilter.ALL,
    subtitle = if (description.isBlank()) null else otherAccount,
    debit = if (filter == LedgerFilter.CREDIT) null else debitInPaisa?.let(::formatMoney),
    credit = if (filter == LedgerFilter.DEBIT) null else creditInPaisa?.let(::formatMoney),
)
