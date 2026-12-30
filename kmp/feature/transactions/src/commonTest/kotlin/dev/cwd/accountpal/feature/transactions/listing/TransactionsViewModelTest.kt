package dev.cwd.accountpal.feature.transactions.listing

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {
    private val today = LocalDate.parse("2026-12-12")
    private val yesterday = LocalDate.parse("2026-12-11")
    private val dinner = Transaction("1", today, 45000L, "wallet", "Wallet", "food", "Food", "Dinner")
    private val lunch = dinner.copy(id = "2", amountInPaisa = 8500L, description = "")
    private val taxi = dinner.copy(id = "3", date = yesterday, description = "Taxi")
    private val entries = listOf(dinner, lunch, taxi)
    private val receipt = TransactionDeletion(dinner.id, "2026-12-12T12:34:56.123456Z")
    private val repository = TestTransactionsRepository()
    private val store = ViewModelStore()
    private lateinit var viewModel: TransactionsViewModel

    private val state get() = viewModel.state.value
    private val loaded get() = assertIs<TransactionsContent.Loaded>(state.content)

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        repository.load = { range -> RepositoryResult.Success(entries.filter { range.includes(it.date) }) }
        viewModel = store.getOrCreate {
            TransactionsViewModel(repository, StandardTestDispatcher(testScheduler))
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun automaticallyLoadsAllDatesAndGroupsInRepositoryOrder() = runViewModelTest {
        assertEquals(TransactionsScreenState(), state)
        runCurrent()
        assertEquals(listOf(DateRange()), repository.loads)
        assertFalse(state.hasDateFilter)
        assertEquals(3, loaded.count)
        assertEquals(listOf(2, 1), loaded.groups.map { it.count })
        assertEquals(TransactionGroup(today, listOf(dinner, lunch)), loaded.groups.first())
        assertEquals(TransactionGroup(yesterday, listOf(taxi)), loaded.groups.last())
    }

    @Test
    fun appliesOpenAndClosedRangesAndClearsTheFilter() = runViewModelTest {
        runCurrent()
        val ranges = listOf(
            DateRange(start = today),
            DateRange(end = yesterday),
            DateRange(yesterday, today),
            DateRange(today, today),
        )
        for (range in ranges) {
            viewModel.applyDateRange(range)
            assertEquals(TransactionsContent.Loading, state.content)
            runCurrent()
            assertEquals(range, state.dateRange)
            assertTrue(state.hasDateFilter)
            assertEquals(entries.filter { range.includes(it.date) }, loaded.groups.flatMap { it.transactions })
        }

        viewModel.clearDateRange()
        runCurrent()
        assertEquals(listOf(DateRange()) + ranges + DateRange(), repository.loads)
        assertFalse(state.hasDateFilter)
        assertEquals(3, loaded.count)
    }

    @Test
    fun distinguishesNoTransactionsFromAnEmptyPeriod() = runViewModelTest {
        repository.load = { RepositoryResult.Success(emptyList()) }
        runCurrent()
        assertFalse(state.hasDateFilter)
        assertEquals(0, loaded.count)
        viewModel.applyDateRange(DateRange(end = yesterday))
        runCurrent()
        assertTrue(state.hasDateFilter)
        assertTrue(loaded.groups.isEmpty())
    }

    @Test
    fun invalidRangeKeepsTheAppliedRangeAndVisibleTransactions() = runViewModelTest {
        val applied = DateRange(start = yesterday)
        viewModel.applyDateRange(applied)
        runCurrent()
        val before = state
        viewModel.applyDateRange(DateRange(today, yesterday))
        runCurrent()
        val error = TransactionActionError.Business(TransactionError.INVALID_DATE_RANGE)
        assertEquals(before.copy(actionError = error), state)
        assertEquals(listOf(applied), repository.loads)
        viewModel.dismissActionError()
        assertEquals(before, state)
    }

    @Test
    fun retryAfterInitialFailureUsesTheSameDates() = runViewModelTest {
        val range = DateRange(end = yesterday)
        repository.load = { RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE) }
        viewModel.applyDateRange(range)
        runCurrent()
        val error = TransactionActionError.Common(CommonError.NETWORK_UNAVAILABLE)
        assertEquals(TransactionsContent.Error(error), state.content)

        repository.load = { RepositoryResult.Success(listOf(taxi)) }
        viewModel.retry()
        assertEquals(TransactionsContent.Loading, state.content)
        runCurrent()
        assertEquals(listOf(range, range), repository.loads)
        assertEquals(listOf(taxi), loaded.groups.single().transactions)
    }

    @Test
    fun refreshKeepsRowsAndShowsDismissibleFailures() = runViewModelTest {
        runCurrent()
        val original = loaded
        repository.load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.refresh()
        assertEquals(original.copy(isRefreshing = true), loaded)
        runCurrent()
        val error = TransactionActionError.Common(CommonError.TIMEOUT)
        assertEquals(original.copy(refreshError = error), loaded)
        viewModel.dismissRefreshError()
        assertEquals(original, loaded)

        repository.load = { RepositoryResult.Failure(TransactionError.INVALID_DATE_RANGE) }
        viewModel.retry()
        runCurrent()
        assertEquals(TransactionActionError.Business(TransactionError.INVALID_DATE_RANGE), loaded.refreshError)
        repository.load = { RepositoryResult.Success(emptyList()) }
        viewModel.retry()
        assertNull(loaded.refreshError)
        runCurrent()
        assertEquals(TransactionsContent.Loaded(emptyList()), loaded)
    }

    @Test
    fun olderLoadCannotOverwriteAChangedRange() = runViewModelTest {
        val response = CompletableDeferred<List<Transaction>>()
        repository.load = { RepositoryResult.Success(withContext(NonCancellable) { response.await() }) }
        runCurrent()
        repository.load = { RepositoryResult.Success(listOf(taxi)) }
        viewModel.applyDateRange(DateRange(end = yesterday))
        runCurrent()
        response.complete(entries)
        runCurrent()
        assertEquals(listOf(taxi), loaded.groups.single().transactions)
    }

    @Test
    fun repositoryChangesReloadTheAppliedRangeOncePerNotification() = runViewModelTest {
        val range = DateRange(start = today)
        viewModel.applyDateRange(range)
        runCurrent()
        val added = lunch.copy(id = "4")
        repository.load = { RepositoryResult.Success(listOf(added, dinner, lunch)) }
        repository.transactionChanges.emit(Unit)
        runCurrent()
        assertEquals(3, loaded.count)

        val edited = added.copy(description = "Changed")
        repository.load = { RepositoryResult.Success(listOf(edited, dinner, lunch)) }
        repository.transactionChanges.emit(Unit)
        runCurrent()
        assertEquals(edited, loaded.groups.single().transactions.first())
        assertEquals(listOf(range, range, range), repository.loads)
    }

    @Test
    fun cancellingConfirmationNeverDeletes() = runViewModelTest {
        runCurrent()
        viewModel.requestDelete(dinner)
        assertEquals(TransactionDeletionState.Confirming(dinner), state.deletion)
        viewModel.cancelDelete()
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(TransactionDeletionState.Idle, state.deletion)
        assertTrue(repository.deletes.isEmpty())
        assertNull(state.undoDeletion)
    }

    @Test
    fun confirmationUsesTheReviewedSnapshotEvenIfTheListChanges() = runViewModelTest {
        runCurrent()
        viewModel.requestDelete(dinner)
        repository.load = { RepositoryResult.Success(listOf(dinner.copy(description = "New"))) }
        repository.transactionChanges.emit(Unit)
        runCurrent()
        repository.delete = {
            repository.transactionChanges.emit(Unit)
            RepositoryResult.Failure(TransactionError.TRANSACTION_CONFLICT)
        }
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(listOf(dinner), repository.deletes)
        assertEquals(3, repository.loads.size)
        assertEquals("New", loaded.groups.single().transactions.single().description)
        assertEquals(TransactionDeletionState.Idle, state.deletion)
        assertEquals(TransactionActionError.Business(TransactionError.TRANSACTION_CONFLICT), state.actionError)
        assertNull(state.undoDeletion)
    }

    @Test
    fun deleteAndUndoRefreshOnlyThroughNotificationsAndKeepTheLatestContent() = runViewModelTest {
        runCurrent()
        val deletion = CompletableDeferred<TransactionDeletion>()
        repository.delete = {
            repository.load = { RepositoryResult.Success(listOf(lunch, taxi)) }
            repository.transactionChanges.emit(Unit)
            RepositoryResult.Success(deletion.await())
        }
        viewModel.requestDelete(dinner)
        viewModel.confirmDelete()
        viewModel.confirmDelete()
        viewModel.requestDelete(lunch)
        runCurrent()
        assertEquals(TransactionDeletionState.Deleting(dinner), state.deletion)
        assertEquals(listOf(dinner), repository.deletes)
        assertEquals(2, loaded.count)
        deletion.complete(receipt)
        runCurrent()
        assertEquals(receipt, state.undoDeletion)
        assertEquals(2, loaded.count)
        assertEquals(2, repository.loads.size)

        repository.restore = {
            repository.load = { RepositoryResult.Success(entries) }
            repository.transactionChanges.emit(Unit)
            RepositoryResult.Success(Unit)
        }
        viewModel.undoDelete()
        viewModel.undoDelete()
        viewModel.dismissUndo()
        viewModel.requestDelete(taxi)
        assertEquals(TransactionDeletionState.Restoring, state.deletion)
        assertEquals(receipt, state.undoDeletion)
        runCurrent()
        assertEquals(listOf(receipt), repository.restores)
        assertEquals(TransactionDeletionState.Idle, state.deletion)
        assertNull(state.undoDeletion)
        assertEquals(3, loaded.count)
        assertEquals(3, repository.loads.size)
    }

    private fun TestScope.deleteDinner() {
        repository.delete = { RepositoryResult.Success(receipt) }
        viewModel.requestDelete(dinner)
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(receipt, state.undoDeletion)
    }

    @Test
    fun undoSurvivesDateChangesAndIsReplacedOnlyBySuccessfulDeletion() = runViewModelTest {
        runCurrent()
        deleteDinner()
        viewModel.applyDateRange(DateRange(end = yesterday))
        runCurrent()
        assertEquals(receipt, state.undoDeletion)

        repository.delete = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.requestDelete(taxi)
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(TransactionActionError.Common(CommonError.TIMEOUT), state.actionError)
        assertEquals(receipt, state.undoDeletion)
        assertEquals(listOf(taxi), loaded.groups.single().transactions)

        val next = TransactionDeletion(taxi.id, "2026-12-12T12:35:00Z")
        repository.delete = { RepositoryResult.Success(next) }
        viewModel.requestDelete(taxi)
        viewModel.confirmDelete()
        runCurrent()
        assertNull(state.actionError)
        assertEquals(next, state.undoDeletion)
        viewModel.dismissUndo()
        viewModel.undoDelete()
        runCurrent()
        assertNull(state.undoDeletion)
        assertTrue(repository.restores.isEmpty())
    }

    @Test
    fun missingTransactionShowsAnErrorAndRefreshesFromNotification() = runViewModelTest {
        runCurrent()
        repository.delete = {
            repository.load = { RepositoryResult.Success(listOf(lunch, taxi)) }
            repository.transactionChanges.emit(Unit)
            RepositoryResult.Failure(TransactionError.TRANSACTION_NOT_FOUND)
        }
        viewModel.requestDelete(dinner)
        viewModel.confirmDelete()
        runCurrent()
        assertEquals(2, loaded.count)
        assertEquals(2, repository.loads.size)
        assertNull(state.undoDeletion)
        assertEquals(TransactionActionError.Business(TransactionError.TRANSACTION_NOT_FOUND), state.actionError)
    }

    @Test
    fun temporaryRestoreFailureKeepsTheReceiptForRetry() = runViewModelTest {
        runCurrent()
        deleteDinner()
        repository.restore = { RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE) }
        viewModel.undoDelete()
        runCurrent()
        assertEquals(receipt, state.undoDeletion)
        assertEquals(TransactionActionError.Common(CommonError.NETWORK_UNAVAILABLE), state.actionError)
        assertEquals(TransactionDeletionState.Idle, state.deletion)

        repository.restore = { RepositoryResult.Success(Unit) }
        viewModel.undoDelete()
        runCurrent()
        assertEquals(listOf(receipt, receipt), repository.restores)
        assertNull(state.undoDeletion)
        assertNull(state.actionError)
    }

    @Test
    fun unavailableDeletionClearsUndoAndPreventsRetry() = runViewModelTest {
        runCurrent()
        deleteDinner()
        repository.restore = { RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE) }
        viewModel.undoDelete()
        runCurrent()
        assertEquals(TransactionActionError.Business(TransactionError.RESTORE_UNAVAILABLE), state.actionError)
        assertNull(state.undoDeletion)
        viewModel.undoDelete()
        runCurrent()
        assertEquals(listOf(receipt), repository.restores)
    }

    @Test
    fun clearingStoreCancelsRequestsAndStopsNotificationsAndActions() = runViewModelTest {
        runCurrent()
        var loadCancelled = false
        var deleteCancelled = false
        repository.load = {
            try {
                awaitCancellation()
            } finally {
                loadCancelled = true
            }
        }
        repository.delete = {
            try {
                awaitCancellation()
            } finally {
                deleteCancelled = true
            }
        }
        viewModel.refresh()
        viewModel.requestDelete(dinner)
        viewModel.confirmDelete()
        runCurrent()
        val beforeClear = state
        store.clear()
        runCurrent()
        assertTrue(loadCancelled)
        assertTrue(deleteCancelled)
        assertEquals(0, repository.transactionChanges.subscriptionCount.value)
        repository.transactionChanges.emit(Unit)
        viewModel.applyDateRange(DateRange(start = today))
        viewModel.refresh()
        runCurrent()
        assertEquals(beforeClear, state)
        assertEquals(2, repository.loads.size)
    }
}
