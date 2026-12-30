package dev.cwd.accountpal.feature.reports.breakdown

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class MetricBreakdownViewModelTest {
    private val range = DateRange(LocalDate(2026, 12, 1), LocalDate(2026, 12, 31))
    private val zero = ReportAmount.ZERO
    private val amount = ReportAmount.fromPaisa(90)
    private val summary = FinancialSummary(zero, amount, -amount, amount, zero, amount, emptyList(),
        listOf(AccountBalance("Bank", amount)))
    private val accounts = listOf(
        Account("1", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
        Account("2", "Food", AccountType.EXPENSE, false, AccountUsage.DEBIT_ONLY),
    )
    private val entries = listOf(Transaction("1", range.start!!, 90, "1", "Bank", "2", "Food", ""))
    private val requests = mutableListOf<DateRange>()
    private var failAccounts = false
    private var failEntries = false
    private var transactions = entries

    private val store = ViewModelStore()

    @AfterTest
    fun clearStore() {
        store.clear()
    }

    private fun TestScope.open(metric: FinancialMetric) = store.getOrCreate {
        MetricBreakdownViewModel(
            metric, summary, range,
            getAccounts = {
                if (failAccounts) RepositoryResult.CommonFailure(CommonError.TIMEOUT)
                else RepositoryResult.Success(accounts)
            },
            getTransactions = {
                requests.add(it)
                if (failEntries) RepositoryResult.CommonFailure(CommonError.SERVER_ERROR)
                else RepositoryResult.Success(transactions)
            },
            dispatcher = StandardTestDispatcher(testScheduler),
        )
    }

    @Test
    fun onlyActivityRequestsTransactionsAndUsesBothLedgerBounds() = runTest {
        for (metric in FinancialMetric.entries) {
            val model = open(metric)
            assertEquals(MetricBreakdownContent.Loading, model.state.value.content)
            assertEquals(summary.total(metric), model.state.value.total)
            advanceUntilIdle()
            assertIs<MetricBreakdownContent.Loaded>(model.state.value.content)
            val activity = metric == FinancialMetric.INCOME || metric == FinancialMetric.EXPENSES
            assertEquals(if (activity) range else DateRange(end = range.end), model.state.value.ledgerRange)
            store.clear()
        }
        assertEquals(listOf(range, range), requests)
    }

    @Test
    fun mismatchedTotalsHideRows() = runTest {
        transactions = emptyList()
        val model = open(FinancialMetric.EXPENSES)
        advanceUntilIdle()
        assertEquals(MetricBreakdownContent.SummaryMismatch, model.state.value.content)
    }

    @Test
    fun errorsRetryAndClearingStoreStopsFurtherRequests() = runTest {
        failAccounts = true
        val model = open(FinancialMetric.EXPENSES)
        advanceUntilIdle()
        assertEquals(MetricBreakdownContent.Error(ReportLoadError.Common(CommonError.TIMEOUT)), model.state.value.content)
        assertEquals(0, requests.size)
        failAccounts = false
        failEntries = true
        model.retry()
        advanceUntilIdle()
        assertEquals(MetricBreakdownContent.Error(ReportLoadError.Common(CommonError.SERVER_ERROR)), model.state.value.content)
        failEntries = false
        model.retry()
        advanceUntilIdle()
        assertIs<MetricBreakdownContent.Loaded>(model.state.value.content)
        store.clear()
        model.retry()
        advanceUntilIdle()
        assertEquals(2, requests.size)
    }
}
