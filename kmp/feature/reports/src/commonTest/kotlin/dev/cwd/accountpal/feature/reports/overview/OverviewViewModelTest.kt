package dev.cwd.accountpal.feature.reports.overview

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.ExpenseAccount
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.ReportError
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
class OverviewViewModelTest {
    private val changes = MutableSharedFlow<Unit>()
    private var now = Instant.parse("2026-12-15T10:00:00Z")
    private val periods = ReportPeriodState(object : Clock {
        override fun now() = now
    })
    private val start = LocalDate(2026, 12, 1)
    private val today = LocalDate(2026, 12, 15)
    private val calls = mutableListOf<DateRange>()
    private fun row(name: String, amount: Long) = ExpenseAccount(name, name, ReportAmount.fromPaisa(amount))
    private val zero = ReportAmount.ZERO
    private val summary = FinancialSummary(zero, zero, zero, zero, zero, zero,
        listOf(row("Idle", 0), row("Trip", 5), row("Refund", -10), row("Food", 5)), emptyList())
    private var load: suspend () -> RepositoryResult<FinancialSummary, ReportError> = { RepositoryResult.Success(summary) }
    private val store = ViewModelStore()
    private lateinit var model: OverviewViewModel
    private val content get() = model.state.value.content
    private val loaded get() = assertIs<OverviewContent.Loaded>(content)

    private fun withModel(test: suspend TestScope.() -> Unit) = runTest {
        model = store.getOrCreate {
            OverviewViewModel(
                getSummary = { range ->
                    calls.add(range)
                    load()
                },
                periods = periods,
                changes = changes,
                dispatcher = StandardTestDispatcher(testScheduler),
            )
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun sortsSignedExpensesAndReloadsOnEitherBoundOnly() = withModel {
        assertEquals(OverviewContent.Loading, content)
        advanceUntilIdle()
        assertEquals(listOf("Food", "Trip", "Idle", "Refund"), loaded.summary.expensesByAccount.map { it.name })
        assertFalse(model.applyCustomRange(today, start))
        assertTrue(model.applyCustomRange(start, today))
        advanceUntilIdle()
        assertEquals(ReportPeriod.Custom(start, today), model.state.value.period)
        assertEquals(1, calls.size)
        periods.applyCustomRange(today, today)
        advanceUntilIdle()
        model.selectLifetime()
        advanceUntilIdle()
        assertEquals(listOf(DateRange(start, today), DateRange(today, today), DateRange()), calls)
    }

    @Test
    fun retryRefreshAndRangeChangesHandleFailuresDifferently() = withModel {
        val timeout = ReportLoadError.Common(CommonError.TIMEOUT)
        load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        advanceUntilIdle()
        assertEquals(OverviewContent.Error(timeout), content)
        load = { RepositoryResult.Success(summary) }
        model.retry()
        advanceUntilIdle()
        val previous = loaded
        load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        model.refresh()
        assertTrue(loaded.isRefreshing)
        advanceUntilIdle()
        assertEquals(previous.copy(refreshError = timeout), loaded)
        model.dismissRefreshError()
        assertEquals(previous, loaded)
        model.selectLifetime()
        advanceUntilIdle()
        assertEquals(OverviewContent.Error(timeout), content)
    }

    @Test
    fun updatesOnWritesAndIndianMidnightAndStopsAfterStoreIsCleared() = withModel {
        advanceUntilIdle()
        changes.emit(Unit)
        advanceUntilIdle()
        now = Instant.parse("2026-12-15T18:30:00Z")
        model.onVisible()
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 12, 16), calls.last().end)
        store.clear()
        changes.emit(Unit)
        model.refresh()
        model.selectLifetime()
        advanceUntilIdle()
        assertEquals(3, calls.size)
    }

    @Test
    fun aLateResponseCannotReplaceAnotherPeriod() = withModel {
        val pending = CompletableDeferred<Unit>()
        load = {
            withContext(NonCancellable) { pending.await() }
            RepositoryResult.CommonFailure(CommonError.TIMEOUT)
        }
        advanceUntilIdle()
        load = { RepositoryResult.Success(summary) }
        model.selectLifetime()
        advanceUntilIdle()
        pending.complete(Unit)
        advanceUntilIdle()
        assertIs<OverviewContent.Loaded>(content)
        assertEquals(ReportPeriod.Lifetime, model.state.value.period)
    }
}
