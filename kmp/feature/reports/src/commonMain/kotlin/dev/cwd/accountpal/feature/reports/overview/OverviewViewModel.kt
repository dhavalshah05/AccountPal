package dev.cwd.accountpal.feature.reports.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.ExpenseAccount
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.ReportError
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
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

class OverviewViewModel internal constructor(
    private val getSummary: suspend (DateRange) -> RepositoryResult<FinancialSummary, ReportError>,
    private val periods: ReportPeriodState,
    changes: Flow<Unit>,
    dispatcher: CoroutineDispatcher,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(
        reports: ReportsRepository,
        accounts: AccountsRepository,
        transactions: TransactionsRepository,
        periods: ReportPeriodState,
    ) : this(reports::getFinancialSummary, periods, merge(accounts.accountChanges, transactions.transactionChanges),
        Dispatchers.Main)

    private val mutableState = MutableStateFlow(OverviewScreenState(periods.period.value))
    val state = mutableState.asStateFlow()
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
        val previous = state.value
        if (period == previous.period) return
        if (period.range == previous.period.range) {
            mutableState.value = previous.copy(period = period)
            return
        }
        mutableState.value = OverviewScreenState(period)
        loadSummary()
    }

    fun refresh() {
        if (!viewModelScope.isActive) return
        periods.updateToday()
        if (periods.period.value.range == state.value.period.range) loadSummary()
    }

    private fun loadSummary() {
        loadJob?.cancel()
        val range = state.value.period.range
        val loaded = state.value.content as? OverviewContent.Loaded
        setContent(loaded?.copy(isRefreshing = true, refreshError = null) ?: OverviewContent.Loading)
        loadJob = viewModelScope.launch {
            val result = getSummary(range)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> showSummary(result.data)
                is RepositoryResult.CommonFailure -> showError(ReportLoadError.Common(result.error))
                is RepositoryResult.Failure -> showError(ReportLoadError.InvalidDateRange)
            }
        }
    }

    private fun showSummary(summary: FinancialSummary) {
        val order = compareByDescending<ExpenseAccount> { it.amount }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        val sorted = summary.expensesByAccount.sortedWith(order)
        setContent(OverviewContent.Loaded(summary.copy(expensesByAccount = sorted)))
    }

    private fun showError(error: ReportLoadError) {
        val loaded = state.value.content as? OverviewContent.Loaded
        setContent(loaded?.copy(isRefreshing = false, refreshError = error) ?: OverviewContent.Error(error))
    }

    fun retry() = refresh()

    fun dismissRefreshError() {
        if (!viewModelScope.isActive) return
        val loaded = state.value.content as? OverviewContent.Loaded ?: return
        setContent(loaded.copy(refreshError = null))
    }

    private fun setContent(content: OverviewContent) {
        mutableState.value = state.value.copy(content = content)
    }
}
