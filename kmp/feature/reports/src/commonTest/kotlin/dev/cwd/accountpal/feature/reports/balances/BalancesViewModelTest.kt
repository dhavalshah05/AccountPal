package dev.cwd.accountpal.feature.reports.balances

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class BalancesViewModelTest {
    private val today = LocalDate(2026, 12, 15)
    private val start = LocalDate(2026, 12, 2)
    private val periods = ReportPeriodState(object : Clock {
        override fun now() = Instant.parse("2026-12-15T12:00:00Z")
    })
    private val changes = MutableSharedFlow<Unit>()
    private val month = DateRange(LocalDate(2026, 12, 1), today)
    private val calls = mutableListOf<DateRange>()
    private val rows = listOf(
        balance("Loan", "-9223372036854775809"),
        balance("Card", "-999"),
        balance("Cash", "12345"),
        balance("Old wallet", "0"),
        balance("bike", "-999"),
    )

    private fun balance(name: String, amount: String) = AccountBalance(name, requireNotNull(ReportAmount.parse(amount)))

    private var load: suspend () -> RepositoryResult<List<AccountBalance>, Nothing> = { RepositoryResult.Success(rows) }
    private val reports = object : ReportsRepository {
        override suspend fun getFinancialSummary(range: DateRange) = error("Unexpected summary request")

        override suspend fun getAccountLedger(
            accountName: String,
            range: DateRange,
            history: LedgerHistory,
        ): RepositoryResult<AccountLedger, LedgerError> = error("Unexpected ledger request")

        override suspend fun getBalances(range: DateRange): RepositoryResult<List<AccountBalance>, Nothing> {
            calls.add(range)
            return load()
        }
    }
    private val store = ViewModelStore()
    private lateinit var model: BalancesViewModel
    private val state get() = model.state.value
    private val loaded get() = assertIs<BalancesContent.Loaded>(state.content)
    private val names get() = loaded.balances.map { it.name }

    private fun withModel(test: suspend TestScope.() -> Unit) = runTest {
        model = store.getOrCreate {
            BalancesViewModel(reports, periods, changes, StandardTestDispatcher(testScheduler))
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun loadsOnceAndSortsAbsoluteAmountsWithNamesAsTieBreakers() = withModel {
        assertEquals(BalancesContent.Loading, state.content)
        advanceUntilIdle()
        assertEquals(ReportPeriod.ThisMonth(today), state.period)
        assertEquals(BalanceSide.CREDIT, state.selectedSide)
        assertEquals(BalanceCounts(3, 1, 1), loaded.counts)
        assertEquals(listOf("bike", "Card", "Loan"), names)
        model.onSortOrderChanged(BalanceSortOrder.NAME_DESC)
        assertEquals(listOf("Loan", "Card", "bike"), names)
        model.onSortOrderChanged(BalanceSortOrder.HIGHEST_BALANCE)
        assertEquals(listOf("Loan", "bike", "Card"), names)
        model.onSortOrderChanged(BalanceSortOrder.LOWEST_BALANCE)
        assertEquals(listOf("bike", "Card", "Loan"), names)
        model.onSideSelected(BalanceSide.DEBIT)
        assertEquals(listOf("Cash"), names)
        assertFalse(state.showZeroBalances)
        model.setShowZeroBalances(true)
        assertEquals(listOf("Old wallet", "Cash"), names)
        model.onSideSelected(BalanceSide.CREDIT)
        assertEquals(listOf("Old wallet", "bike", "Card", "Loan"), names)
        model.setShowZeroBalances(false)
        assertEquals(listOf("bike", "Card", "Loan"), names)
        assertEquals(BalanceCounts(3, 1, 1), loaded.counts)
        assertEquals(listOf(month), calls)
    }

    @Test
    fun changingOnlyTheStartDateReloadsActivityAndKeepsSelection() = withModel {
        advanceUntilIdle()
        model.onSideSelected(BalanceSide.DEBIT)
        model.onSortOrderChanged(BalanceSortOrder.HIGHEST_BALANCE)
        assertFalse(model.applyCustomRange(today, start))
        assertTrue(model.applyCustomRange(start, today))
        advanceUntilIdle()
        assertEquals(ReportPeriod.Custom(start, today), state.period)
        assertEquals(listOf(month, DateRange(start, today)), calls)
        periods.selectLifetime()
        advanceUntilIdle()
        assertEquals(ReportPeriod.Lifetime, state.period)
        model.selectThisMonth()
        advanceUntilIdle()
        assertEquals(listOf(month, DateRange(start, today), DateRange(), month), calls)
        assertEquals(listOf("Cash"), names)
        assertEquals(BalanceSortOrder.HIGHEST_BALANCE, state.sortOrder)
    }

    @Test
    fun distinguishesAnEmptyLedgerFromAnEmptySide() = withModel {
        load = { RepositoryResult.Success(emptyList()) }
        advanceUntilIdle()
        assertEquals(BalancesEmptyReason.NO_ACCOUNTS, loaded.emptyReason)
        load = { RepositoryResult.Success(listOf(balance("Cash", "1"))) }
        changes.emit(Unit)
        advanceUntilIdle()
        assertEquals(BalancesEmptyReason.NO_CREDIT_ACCOUNTS, loaded.emptyReason)
        model.onSideSelected(BalanceSide.SETTLED)
        assertEquals(BalancesEmptyReason.NO_SETTLED_ACCOUNTS, loaded.emptyReason)
        model.onSideSelected(BalanceSide.DEBIT)
        assertNull(loaded.emptyReason)
        load = { RepositoryResult.Success(listOf(balance("Loan", "-1"))) }
        changes.emit(Unit)
        advanceUntilIdle()
        assertEquals(BalancesEmptyReason.NO_DEBIT_ACCOUNTS, loaded.emptyReason)
    }

    @Test
    fun retriesInitialLoadAndKeepsRowsOnlyWhenRefreshingTheSameDate() = withModel {
        load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        advanceUntilIdle()
        assertEquals(BalancesContent.Error(CommonError.TIMEOUT), state.content)
        load = { RepositoryResult.Success(rows) }
        model.retry()
        advanceUntilIdle()
        load = { RepositoryResult.CommonFailure(CommonError.SERVER_ERROR) }
        model.refresh()
        assertTrue(loaded.isRefreshing)
        model.onSideSelected(BalanceSide.DEBIT)
        advanceUntilIdle()
        assertFalse(loaded.isRefreshing)
        assertEquals(listOf("Cash"), names)
        assertEquals(CommonError.SERVER_ERROR, loaded.refreshError)
        model.dismissRefreshError()
        assertNull(loaded.refreshError)
        model.selectLifetime()
        advanceUntilIdle()
        assertEquals(BalancesContent.Error(CommonError.SERVER_ERROR), state.content)
    }

    @Test
    fun ignoresACancelledResponseEvenIfItCompletesAfterTheNewReport() = withModel {
        advanceUntilIdle()
        val slow = CompletableDeferred<Unit>()
        load = {
            withContext(NonCancellable) { slow.await() }
            RepositoryResult.Success(rows)
        }
        model.selectLifetime()
        advanceUntilIdle()
        assertEquals(BalancesContent.Loading, state.content)
        load = { RepositoryResult.Success(listOf(balance("New", "-12"))) }
        model.applyCustomRange(start, start)
        advanceUntilIdle()
        slow.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("New"), names)
        assertEquals(listOf(month, DateRange(), DateRange(start, start)), calls)
    }

    @Test
    fun clearingStoreStopsRequestsAndChangesToTheSharedPeriod() = withModel {
        advanceUntilIdle()
        store.clear()
        model.selectLifetime()
        model.refresh()
        changes.emit(Unit)
        advanceUntilIdle()
        assertEquals(1, calls.size)
        assertEquals(ReportPeriod.ThisMonth(today), periods.period.value)
    }
}
