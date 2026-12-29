package dev.cwd.accountpal.feature.reports.breakdown

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.BreakdownCalculator
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MetricBreakdownViewModel internal constructor(
    private val metric: FinancialMetric,
    private val summary: FinancialSummary,
    private val range: DateRange,
    private val getAccounts: suspend () -> RepositoryResult<List<Account>, Nothing>,
    private val getTransactions: suspend (DateRange) -> RepositoryResult<List<Transaction>, TransactionError>,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(
        metric: FinancialMetric,
        summary: FinancialSummary,
        range: DateRange,
        accounts: AccountsRepository,
        transactions: TransactionsRepository,
    ) : this(metric, summary, range, accounts::getAccounts, transactions::getTransactions, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(MetricBreakdownScreenState(metric, range, summary.total(metric)))
    val state = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        retry()
    }

    fun retry() {
        if (!scope.isActive) return
        loadJob?.cancel()
        setContent(MetricBreakdownContent.Loading)
        loadJob = scope.launch {
            val accounts = getAccounts()
            ensureActive()
            when (accounts) {
                is RepositoryResult.Success -> loadBreakdown(accounts.data)
                is RepositoryResult.CommonFailure -> setContent(MetricBreakdownContent.Error(ReportLoadError.Common(accounts.error)))
                is RepositoryResult.Failure -> accounts.error
            }
        }
    }

    private suspend fun loadBreakdown(accounts: List<Account>) {
        if (!metric.isActivity) {
            showBreakdown(accounts, emptyList())
            return
        }
        val result = getTransactions(range)
        currentCoroutineContext().ensureActive()
        when (result) {
            is RepositoryResult.Success -> showBreakdown(accounts, result.data)
            is RepositoryResult.CommonFailure -> setContent(MetricBreakdownContent.Error(ReportLoadError.Common(result.error)))
            is RepositoryResult.Failure -> setContent(MetricBreakdownContent.Error(ReportLoadError.InvalidDateRange))
        }
    }

    private fun showBreakdown(accounts: List<Account>, transactions: List<Transaction>) {
        val result = BreakdownCalculator.calculate(metric, summary, accounts, transactions)
        if (result == null) setContent(MetricBreakdownContent.SummaryMismatch)
        else setContent(MetricBreakdownContent.Loaded(result))
    }

    private fun setContent(content: MetricBreakdownContent) {
        mutableState.value = state.value.copy(content = content)
    }

    override fun close() = scope.cancel()
}
