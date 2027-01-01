package dev.cwd.accountpal.feature.reports.balances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

class BalancesViewModel internal constructor(
    private val repository: ReportsRepository,
    private val periods: ReportPeriodState,
    changes: Flow<Unit>,
    dispatcher: CoroutineDispatcher,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(
        reports: ReportsRepository,
        accounts: AccountsRepository,
        transactions: TransactionsRepository,
        periods: ReportPeriodState,
    ) : this(reports, periods, merge(accounts.accountChanges, transactions.transactionChanges), Dispatchers.Main)

    private val mutableState = MutableStateFlow(BalancesScreenState(periods.period.value))
    val state = mutableState.asStateFlow()
    private var allBalances = emptyList<AccountBalance>()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch { periods.period.collect { showPeriod(it) } }
        viewModelScope.launch { changes.collect { refresh() } }
        refresh()
    }

    fun selectThisMonth() {
        if (viewModelScope.isActive) periods.selectThisMonth()
    }

    fun selectLifetime() {
        if (viewModelScope.isActive) periods.selectLifetime()
    }

    fun applyCustomRange(start: LocalDate, end: LocalDate): Boolean =
        viewModelScope.isActive && periods.applyCustomRange(start, end)

    fun onVisible() {
        if (viewModelScope.isActive) periods.updateToday()
    }

    private fun showPeriod(period: ReportPeriod) {
        val current = state.value
        if (current.period == period) return
        if (current.period.range == period.range) {
            mutableState.value = current.copy(period = period)
            return
        }
        allBalances = emptyList()
        mutableState.value = current.copy(period = period, content = BalancesContent.Loading)
        loadBalances()
    }

    fun onSideSelected(side: BalanceSide) {
        if (viewModelScope.isActive) showSelection(state.value.copy(selectedSide = side))
    }

    fun setShowZeroBalances(show: Boolean) {
        if (viewModelScope.isActive) showSelection(state.value.copy(showZeroBalances = show))
    }

    fun onSortOrderChanged(order: BalanceSortOrder) {
        if (viewModelScope.isActive) showSelection(state.value.copy(sortOrder = order))
    }

    private fun showSelection(selection: BalancesScreenState) {
        val content = selection.content
        if (content !is BalancesContent.Loaded) {
            mutableState.value = selection
            return
        }
        val rows = rowsFor(selection)
        mutableState.value = selection.copy(
            content = rows.copy(isRefreshing = content.isRefreshing, refreshError = content.refreshError),
        )
    }

    private fun rowsFor(selection: BalancesScreenState): BalancesContent.Loaded {
        val counts = BalanceCounts(
            credit = allBalances.count { it.side == BalanceSide.CREDIT },
            debit = allBalances.count { it.side == BalanceSide.DEBIT },
            settled = allBalances.count { it.side == BalanceSide.SETTLED },
        )
        val rows = allBalances.filter { balance ->
            balance.side == selection.selectedSide || (selection.showZeroBalances && balance.side == BalanceSide.SETTLED)
        }.sortedByOrder(selection.sortOrder)
        val reason = if (rows.isEmpty()) emptyReason(selection.selectedSide) else null
        return BalancesContent.Loaded(rows, counts, reason)
    }

    private fun emptyReason(side: BalanceSide): BalancesEmptyReason {
        if (allBalances.isEmpty()) return BalancesEmptyReason.NO_ACCOUNTS
        return when (side) {
            BalanceSide.CREDIT -> BalancesEmptyReason.NO_CREDIT_ACCOUNTS
            BalanceSide.DEBIT -> BalancesEmptyReason.NO_DEBIT_ACCOUNTS
            BalanceSide.SETTLED -> BalancesEmptyReason.NO_SETTLED_ACCOUNTS
        }
    }

    fun refresh() {
        if (!viewModelScope.isActive) return
        periods.updateToday()
        if (periods.period.value.range != state.value.period.range) return
        loadBalances()
    }

    private fun loadBalances() {
        loadJob?.cancel()
        val range = state.value.period.range
        val loaded = state.value.content as? BalancesContent.Loaded
        setContent(loaded?.copy(isRefreshing = true, refreshError = null) ?: BalancesContent.Loading)
        loadJob = viewModelScope.launch {
            val result = repository.getBalances(range)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> showBalances(result.data)
                is RepositoryResult.CommonFailure -> showError(result.error)
                is RepositoryResult.Failure -> result.error
            }
        }
    }

    private fun showBalances(balances: List<AccountBalance>) {
        allBalances = balances
        setContent(rowsFor(state.value))
    }

    private fun showError(error: CommonError) {
        val loaded = state.value.content as? BalancesContent.Loaded
        setContent(loaded?.copy(isRefreshing = false, refreshError = error) ?: BalancesContent.Error(error))
    }

    fun retry() = refresh()

    fun dismissRefreshError() {
        if (!viewModelScope.isActive) return
        val loaded = state.value.content as? BalancesContent.Loaded ?: return
        setContent(loaded.copy(refreshError = null))
    }

    private fun setContent(content: BalancesContent) {
        mutableState.value = state.value.copy(content = content)
    }
}
