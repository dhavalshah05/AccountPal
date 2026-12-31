import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionActionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionGroup
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class TransactionsSnapshotTest {
    private val date = LocalDate(2026, 12, 12)
    private val transaction = Transaction("1", date, Long.MAX_VALUE, "3", "Bank", "2", "Food", "Lunch")

    @Test
    fun datesAndAmountsAreLosslessAndDeleteKeepsTheOriginal() {
        val state = TransactionsScreenState(
            dateRange = DateRange(start = date),
            content = TransactionsContent.Loaded(listOf(TransactionGroup(date, listOf(transaction)))),
            deletion = TransactionDeletionState.Deleting(transaction),
        )
        val snapshot = TransactionsSnapshot(state)
        assertTrue(snapshot.hasDateFilter)
        assertEquals("2026-12-12", snapshot.start)
        assertNull(snapshot.end)
        assertEquals("From 12 Dec 2026", snapshot.rangeLabel)
        assertEquals(1, assertIs<WebTransactionsContent.Loaded>(snapshot.content).count)
        assertTrue(snapshot.deleting)
        val pending = requireNotNull(snapshot.pendingDelete)
        assertSame(transaction, pending.transaction)
        assertEquals("₹92,23,37,20,36,85,47,758.07", pending.amount)
        assertEquals("2026-12-12", pending.date)
        assertEquals("12 Dec 2026", pending.dateLabel)
    }

    @Test
    fun blankDescriptionsUseTheDebitAccountOnlyForDisplay() {
        val row = WebTransaction(transaction.copy(description = "  "))
        assertEquals("Food", row.title)
        assertEquals("Bank → Food", row.accountNames)
        assertEquals("  ", row.description)
    }

    @Test
    fun undoAndRefreshErrorsAreIndependent() {
        val state = TransactionsScreenState(
            content = TransactionsContent.Loaded(
                emptyList(),
                refreshError = TransactionActionError.Common(CommonError.TIMEOUT),
            ),
            undoDeletion = TransactionDeletion("1", "2026-12-12T12:00:00Z"),
            actionError = TransactionActionError.Business(TransactionError.TRANSACTION_CONFLICT),
        )
        val snapshot = TransactionsSnapshot(state)
        assertTrue(snapshot.hasUndo)
        assertFalse(snapshot.restoring)
        assertEquals(WebTransactionError.TRANSACTION_CONFLICT, snapshot.actionError)
        val loaded = assertIs<WebTransactionsContent.Loaded>(snapshot.content)
        assertEquals(WebTransactionError.TIMEOUT, loaded.refreshError)
        val restoring = TransactionsSnapshot(state.copy(deletion = TransactionDeletionState.Restoring))
        assertTrue(restoring.restoring)
        assertNull(restoring.pendingDelete)
    }

    @Test
    fun mapsAllCommonAndBusinessErrors() {
        val errors = CommonError.entries.map { it.name } + TransactionError.entries.map { it.name }
        assertEquals(errors.sorted(), WebTransactionError.entries.map { it.name }.sorted())
    }

    @Test
    fun invalidDateStringsDoNotReplaceTheAppliedRange() {
        val store = SampleTransactionsSession().createTransactionsStore()
        try {
            assertTrue(store.actions.applyDateRange("", "2026-12-12"))
            assertFalse(store.actions.applyDateRange("2026-02-30", ""))
            assertFalse(store.actions.applyDateRange("2026-12-13", "2026-12-12"))
            assertNull(store.getSnapshot().start)
            assertEquals("2026-12-12", store.getSnapshot().end)
        } finally {
            store.close()
        }
    }
}
