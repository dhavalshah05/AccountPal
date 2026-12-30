package dev.cwd.accountpal

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.theme.AccountPalTheme
import dev.cwd.accountpal.ui.transactions.TransactionsRoute
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionsScreenTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val repository = TestTransactions()
    private val offline = "Check your internet connection and try again."

    private fun show() {
        val messages = SnackbarHostState()
        ui.setContent {
            AccountPalTheme(dark = false) { TransactionsRoute(repository, messages) { _, _ -> error("Unexpected form") } }
        }
        ui.waitForIdle()
    }

    private fun text(label: String) = ui.onNodeWithText(label)
    private fun actions() = ui.onNodeWithContentDescription("Transaction actions")

    private fun requestDelete() {
        actions().performClick()
        text("Delete").performClick()
        text("Delete transaction?").assertIsDisplayed()
    }

    private fun delete() {
        requestDelete()
        text("Delete transaction").performClick()
        ui.waitForIdle()
    }

    @Test
    fun loadingThenFailureAndRetryShowsGroupedRows() {
        val first = repository.groceries
        repository.rows = listOf(
            first,
            first.copy(id = "2", description = "", amountInPaisa = 45000),
            first.copy(id = "3", date = LocalDate(2026, 12, 27), description = "Dinner"),
        )
        val gate = CompletableDeferred<Unit>()
        repository.loadGate = gate
        repository.offline = true
        show()
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        text("All dates").assertIsDisplayed()
        text("+ New").assertIsDisplayed()
        ui.runOnIdle { gate.complete(Unit) }
        text(offline).assertIsDisplayed()
        text("All dates").assertIsDisplayed()
        text("+ New").assertIsEnabled()
        repository.offline = false
        text("Retry").performClick()
        text("3 transactions").assertIsDisplayed()
        text("28 Dec 2026").assertIsDisplayed()
        text("2 transactions").assertIsDisplayed()
        text("₹450.00").assertIsDisplayed()
        text("27 Dec 2026").assertIsDisplayed()
        text("1 transaction").assertIsDisplayed()
        text("Dinner").assertIsDisplayed()
        assertEquals(2, repository.loads.size)
    }

    @Test
    fun swipingAShortListKeepsBothActionsAvailable() {
        show()
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        text("All dates").assertIsDisplayed()
        text("+ New").assertIsDisplayed()
    }

    @Test
    fun pullToRefreshKeepsRowsAndOffersRetry() {
        show()
        repository.offline = true
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
        text(offline).assertIsDisplayed()
        text("Weekly shopping").assertIsDisplayed()
        text("All dates").assertIsDisplayed()
        text("+ New").assertIsDisplayed()
        repository.offline = false
        repository.rows = emptyList()
        text("Retry").performClick()
        text("No transactions yet.").assertIsDisplayed()
        text(offline).assertDoesNotExist()
        assertEquals(3, repository.loads.size)
    }

    @Test
    fun cancelAndConfirmDeleteThenUndoReloadsOncePerWrite() {
        show()
        val newButton = text("+ New")
        val initialBounds = newButton.fetchSemanticsNode().boundsInRoot
        text("HDFC Bank → Groceries").assertIsDisplayed()
        requestDelete()
        text("₹1,250.00 · 28 Dec 2026").assertIsDisplayed()
        text("Cancel").performClick()
        assertEquals(0, repository.deletes)
        val deleting = CompletableDeferred<Unit>()
        repository.deleteGate = deleting
        delete()
        actions().assertIsNotEnabled()
        newButton.assertIsNotEnabled()
        ui.runOnIdle { deleting.complete(Unit) }
        text("No transactions yet.").assertIsDisplayed()
        text("Transaction deleted").assertIsDisplayed()
        newButton.assertIsEnabled()
        assertEquals(initialBounds, newButton.fetchSemanticsNode().boundsInRoot)
        assertTrue(text("Undo").fetchSemanticsNode().boundsInRoot.bottom <= initialBounds.top)
        assertEquals(2, repository.loads.size)
        val restoring = CompletableDeferred<Unit>()
        repository.restoreGate = restoring
        text("Undo").performClick()
        text("Restoring transaction…").assertIsDisplayed()
        newButton.assertIsNotEnabled()
        ui.onNodeWithContentDescription("Dismiss undo").assertIsNotEnabled()
        ui.runOnIdle { restoring.complete(Unit) }
        text("Weekly shopping").assertIsDisplayed()
        text("Undo").assertDoesNotExist()
        newButton.assertIsEnabled()
        assertEquals(1, repository.deletes)
        assertEquals(1, repository.restores)
        assertEquals(3, repository.loads.size)
    }

    @Test
    fun failedDeleteKeepsRowAndDismissedUndoStaysDismissed() {
        show()
        repository.offline = true
        delete()
        text(offline).assertIsDisplayed()
        text("Weekly shopping").assertIsDisplayed()
        text("Undo").assertDoesNotExist()
        text("Dismiss").performClick()
        repository.offline = false
        delete()
        ui.onNodeWithContentDescription("Dismiss undo").performClick()
        text("Undo").assertDoesNotExist()
        assertEquals(0, repository.restores)
    }

    @Test
    fun temporaryRestoreFailureAllowsRetry() {
        show()
        delete()
        repository.offline = true
        text("Undo").performClick()
        text(offline).assertIsDisplayed()
        repository.offline = false
        text("Undo").performClick()
        text("Weekly shopping").assertIsDisplayed()
        text(offline).assertDoesNotExist()
        assertEquals(2, repository.restores)
    }

    @Test
    fun unavailableRestoreRemovesUndo() {
        show()
        delete()
        repository.restoreUnavailable = true
        text("Undo").performClick()
        text("This deletion is no longer available to undo.").assertIsDisplayed()
        text("Undo").assertDoesNotExist()
    }

    @Test
    fun dateSheetValidatesSelectionsAndSupportsAnOpenRange() {
        val first = LocalDate(2026, 12, 10)
        val last = LocalDate(2026, 12, 20)
        var applied: DateRange? = null
        ui.setContent {
            AccountPalTheme(dark = true) {
                DateRangeSheet(DateRange(first, last), onApply = { applied = it }, onDismiss = {})
            }
        }
        text("End date").performClick()
        text("Saturday, December 5, 2026").performClick()
        text("OK").performClick()
        text("End date must be on or after start date.").assertIsDisplayed()
        text("Apply dates").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Clear end date").performClick()
        text("Apply dates").performClick()
        ui.runOnIdle { assertEquals(DateRange(start = first), applied) }
    }
}
