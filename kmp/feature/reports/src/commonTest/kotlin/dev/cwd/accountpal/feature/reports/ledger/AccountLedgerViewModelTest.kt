package dev.cwd.accountpal.feature.reports.ledger

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class AccountLedgerViewModelTest {
    private val totals = LedgerTotalsRange()
    private val first = LocalDate(2026, 12, 1)
    private val last = LocalDate(2026, 12, 15)
    private val range = DateRange(first, last)
    private val account = Account("1", "Cash", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
    private fun amount(value: String) = requireNotNull(ReportAmount.parse(value))
    private val ledger = AccountLedger(
        account, amount("0"), amount("200"), amount("400"), amount("-200"), amount("-200"),
        listOf(
            AccountLedgerEntry("3", last, "Food", "Lunch", null, 200),
            AccountLedgerEntry("2", last, "Cash", "", 100, 100),
            AccountLedgerEntry("1", first, "Cash", "", 100, 100),
        ),
    )
    private data class Request(val name: String, val range: DateRange, val history: LedgerHistory)
    private val requests = mutableListOf<Request>()
    private var load: suspend () -> RepositoryResult<AccountLedger, LedgerError> = { RepositoryResult.Success(ledger) }
    private val reports = object : ReportsRepository {
        override suspend fun getFinancialSummary(range: DateRange) = error("Unexpected summary request")

        override suspend fun getBalances(range: DateRange) = error("Unexpected balances request")

        override suspend fun getAccountLedger(accountName: String, range: DateRange, history: LedgerHistory):
            RepositoryResult<AccountLedger, LedgerError> {
            requests.add(Request(accountName, range, history))
            return load()
        }
    }
    private val store = ViewModelStore()
    private lateinit var model: AccountLedgerViewModel
    private val state get() = model.state.value
    private val loaded get() = assertIs<AccountLedgerContent.Loaded>(state.content)

    private fun withModel(
        mode: AccountLedgerMode = AccountLedgerMode.FullHistory,
        test: suspend TestScope.() -> Unit,
    ) = runTest {
        model = store.getOrCreate {
            AccountLedgerViewModel("Cash", mode, reports, totals, StandardTestDispatcher(testScheduler))
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun incomeUsesCreditsMinusDebitsAndIgnoresOpeningBalance() = withModel(AccountLedgerMode.Report(range)) {
        val salary = ledger.copy(account = account.copy(accountType = AccountType.INCOME), opening = amount("-9000"))
        load = { RepositoryResult.Success(salary) }
        advanceUntilIdle()
        assertEquals(LedgerSummary.Activity(ledger.debit, ledger.credit, "Net income", amount("200")), loaded.summary)
        assertEquals(Request("Cash", range, LedgerHistory.WITHIN_RANGE), requests.single())
    }

    @Test
    fun expenseRefundKeepsItsNegativeSignAndIgnoresOpeningBalance() = withModel(AccountLedgerMode.Report(range)) {
        val food = ledger.copy(account = account.copy(accountType = AccountType.EXPENSE), opening = amount("9000"))
        load = { RepositoryResult.Success(food) }
        advanceUntilIdle()
        assertEquals(LedgerSummary.Activity(ledger.debit, ledger.credit, "Net expense", amount("-200")), loaded.summary)
    }

    @Test
    fun fullHistoryKeepsServerOrderAndGroupsSameAccountEntriesOnce() = withModel {
        assertEquals(AccountLedgerContent.Loading, state.content)
        advanceUntilIdle()
        assertEquals(Request("Cash", DateRange(), LedgerHistory.ALL), requests.single())
        assertEquals(account, loaded.account)
        assertEquals(LedgerSummary.Totals(ledger.debit, ledger.credit, ledger.net), loaded.summary)
        assertEquals(listOf(last, first), loaded.groups.map { it.date })
        assertEquals(listOf("3", "2"), loaded.groups.first().entries.map { it.id })
    }

    @Test
    fun filteringKeepsTotalsAndShowsOnlyTheSelectedPostingWithoutReloading() = withModel {
        advanceUntilIdle()
        val original = loaded
        assertEquals(LedgerFilter.ALL, state.filter)
        val rows = loaded.groups.first().entries
        assertTrue(rows.all { it.showSideLabels })
        assertEquals("Lunch", rows.first().title)
        assertEquals("Food", rows.first().subtitle)
        assertEquals("Cash", rows.last().title)
        assertNull(rows.last().subtitle)

        model.selectFilter(LedgerFilter.DEBIT)
        assertEquals(listOf("2", "1"), loaded.groups.flatMap { it.entries }.map { it.id })
        assertEquals(rows.last().copy(credit = null, showSideLabels = false), loaded.groups.first().entries.single())
        assertEquals(original.summary, loaded.summary)

        model.selectFilter(LedgerFilter.CREDIT)
        val credits = loaded.groups.first().entries
        assertEquals(rows.first().copy(showSideLabels = false), credits.first())
        assertEquals(rows.last().copy(debit = null, showSideLabels = false), credits.last())
        model.selectFilter(LedgerFilter.ALL)
        assertEquals(original, loaded)
        advanceUntilIdle()
        assertEquals(1, requests.size)
    }

    @Test
    fun selectingDuringLoadingFiltersTheFirstResult() = withModel {
        model.selectFilter(LedgerFilter.DEBIT)
        advanceUntilIdle()
        assertEquals(LedgerFilter.DEBIT, state.filter)
        assertEquals("2", loaded.groups.first().entries.single().id)
        assertEquals(1, requests.size)
    }

    @Test
    fun filterSurvivesTotalsChangesAndOmitsDaysWithNoMatches() = withModel {
        advanceUntilIdle()
        model.selectFilter(LedgerFilter.DEBIT)
        load = { RepositoryResult.Success(ledger.copy(entries = ledger.entries.take(1))) }
        model.applyTotalsRange(range)
        advanceUntilIdle()
        assertEquals(LedgerFilter.DEBIT, state.filter)
        assertTrue(loaded.groups.isEmpty())
        model.selectFilter(LedgerFilter.ALL)
        assertEquals(last, loaded.groups.single().date)
    }

    @Test
    fun totalsAllowOneBoundAndPersistAcrossAccountsUntilCleared() = withModel {
        advanceUntilIdle()
        assertFalse(model.applyTotalsRange(DateRange(last, first)))
        assertTrue(model.applyTotalsRange(DateRange(end = last)))
        advanceUntilIdle()
        assertTrue(model.applyTotalsRange(DateRange(end = last)))
        advanceUntilIdle()
        assertEquals(2, requests.size)
        store.clear()
        model = store.getOrCreate {
            AccountLedgerViewModel(
                "Bank", AccountLedgerMode.FullHistory, reports, totals, StandardTestDispatcher(testScheduler),
            )
        }
        advanceUntilIdle()
        assertEquals(Request("Bank", DateRange(end = last), LedgerHistory.ALL), requests.last())
        model.clearTotalsRange()
        advanceUntilIdle()
        assertEquals(DateRange(), totals.value)
        assertEquals(DateRange(), requests.last().range)
    }

    @Test
    fun reportIgnoresTotalsFiltersAndKeepsSummaryWithoutEntries() = withModel(AccountLedgerMode.Report(range)) {
        totals.value = DateRange(first)
        val carried = amount("34500")
        val zero = amount("0")
        load = { RepositoryResult.Success(AccountLedger(account, carried, zero, zero, zero, carried, emptyList())) }
        advanceUntilIdle()
        assertFalse(model.applyTotalsRange(DateRange()))
        model.clearTotalsRange()
        advanceUntilIdle()
        assertEquals(Request("Cash", range, LedgerHistory.WITHIN_RANGE), requests.single())
        assertEquals(range, state.range)
        assertEquals(DateRange(first), totals.value)
        assertTrue(loaded.groups.isEmpty())
        assertEquals(LedgerSummary.Report(carried, zero, zero, carried), loaded.summary)
    }

    @Test
    fun retryAndRefreshPreserveOnlyMatchingData() = withModel {
        load = { RepositoryResult.Failure(LedgerError.ACCOUNT_UNAVAILABLE) }
        advanceUntilIdle()
        val missing = AccountLedgerScreenError.Ledger(LedgerError.ACCOUNT_UNAVAILABLE)
        assertEquals(AccountLedgerContent.Error(missing), state.content)
        load = { RepositoryResult.Success(ledger) }
        model.retry()
        advanceUntilIdle()
        val previous = loaded
        load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        model.refresh()
        assertTrue(loaded.isRefreshing)
        advanceUntilIdle()
        val timeout = AccountLedgerScreenError.Common(CommonError.TIMEOUT)
        assertEquals(previous.copy(refreshError = timeout), loaded)
        model.dismissRefreshError()
        assertNull(loaded.refreshError)
        model.applyTotalsRange(range)
        assertEquals(AccountLedgerContent.Loading, state.content)
        advanceUntilIdle()
        assertEquals(AccountLedgerContent.Error(timeout), state.content)
    }

    @Test
    fun cancelledRequestsCannotOverwriteNewTotalsAndClearingStoreStopsWork() = withModel {
        val pending = CompletableDeferred<Unit>()
        load = {
            withContext(NonCancellable) { pending.await() }
            RepositoryResult.CommonFailure(CommonError.SERVER_ERROR)
        }
        advanceUntilIdle()
        load = { RepositoryResult.Success(ledger) }
        model.applyTotalsRange(range)
        advanceUntilIdle()
        pending.complete(Unit)
        advanceUntilIdle()
        assertEquals(range, state.range)
        assertEquals(account, loaded.account)
        assertNull(loaded.refreshError)
        store.clear()
        model.refresh()
        assertFalse(model.applyTotalsRange(DateRange()))
        advanceUntilIdle()
        assertEquals(2, requests.size)
    }
}
