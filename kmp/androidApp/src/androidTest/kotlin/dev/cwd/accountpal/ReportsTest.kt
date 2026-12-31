package dev.cwd.accountpal

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.feature.auth.AuthViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReportsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("123", "test@example.com")
    private val session = TestSession(user)
    private val reports = TestReports()
    private val accounts = TestAccounts().apply { rows = listOf(reports.bank, reports.card) }
    private val transactions = TestTransactions()
    private val offline = "Check your internet connection and try again."

    private fun show() {
        ui.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, session) {} }
                val inbox = androidx.compose.runtime.remember { TestInbox() }
                activity.AccountPalApp(auth, { error("Unexpected Google picker") }, accounts, transactions, reports, inbox, { inbox })
            }
        }
        ui.waitForIdle()
    }

    private fun text(label: String) = ui.onNodeWithText(label)
    private fun tap(label: String) = text(label).performClick()
    private fun tab(label: String) = ui.onNodeWithContentDescription(label)
    private fun ledgerTab(label: String) = ui.onNode(hasText(label) and hasClickAction())
    private fun totalsOptions() = ui.onNodeWithContentDescription("Filter totals")
    private fun list() = ui.onNode(hasScrollToIndexAction())
    private fun back() {
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    private fun balances() {
        show()
        assertTrue(reports.dates.isEmpty())
        tab("Balances").performClick()
        text("Account balances").assertIsDisplayed()
    }

    private fun options() = ui.onNodeWithContentDescription("Period and sort").performClick()

    private fun chooseFirstDay() {
        tap("Start date")
        ui.onNodeWithText(" 1,", substring = true).performClick()
        tap("OK")
    }

    @Test
    fun balancesActionsMoveTogetherAndChangingSideResetsTheList() {
        reports.balances = (1..80).map { AccountBalance("Bank $it", ReportAmount.fromPaisa(-100)) }
        balances()
        ui.checkBottomControls(
            tab("Balances"), ui.onFilterTab("Credit", 80), ui.onFilterTab("Debit", 0),
            ui.onFilterTab("Settled", 0), ui.onNodeWithContentDescription("Period and sort"),
        ) {
            tab("Transactions").performClick()
            tab("Balances").performClick()
        }
        text("Account balances").assertDoesNotExist()
        ui.onFilterTab("Debit", 0).performClick()
        text("No debit accounts.").assertIsDisplayed()
        ui.onFilterTab("Debit", 0).assertIsSelected()
        assertEquals(1, reports.dates.size)
    }

    @Test
    fun fullHistoryLedgerFilterReturnsOnReverseAndOpensTheDateSheet() {
        reports.entries = (1..80).map { reports.entries.first().copy(id = "entry-$it") }
        show()
        tab("Accounts").performClick()
        tap("Bank")
        text("Net balance").assertIsDisplayed()
        ui.checkBottomControls(null, ledgerTab("All"), ledgerTab("Credit"), ledgerTab("Debit"), totalsOptions()) {
            ui.activityRule.scenario.recreate()
            show()
            text("Account ledger").assertIsDisplayed()
        }
        text("Net balance").assertDoesNotExist()
        totalsOptions().performClick()
        text("Date range").assertIsDisplayed()
        tap("Apply dates")
        assertEquals(1, reports.requests.size)
    }

    @Test
    fun filtersAndSortUseCachedBalancesAndSurviveTabChanges() {
        balances()
        options()
        text("This month").assertIsSelected().performClick()
        text("As of ${checkNotNull(reports.dates.single()).label()}").assertIsDisplayed()
        ui.onFilterTab("Credit", 2).assertIsSelected()
        text("₹1,250").assertIsDisplayed()
        assertBefore("Bank", "Card")
        text("Sort: Name A–Z").assertIsDisplayed()
        options()
        tap("Highest balance")
        assertBefore("Card", "Bank")
        text("Sort: Highest balance").assertIsDisplayed()
        options()
        tap("Lowest balance")
        assertBefore("Bank", "Card")
        text("Sort: Lowest balance").assertIsDisplayed()
        options()
        tap("Name Z–A")
        assertBefore("Card", "Bank")
        ui.onFilterTab("Debit", 1).performClick()
        text("Rent").assertIsDisplayed()
        text("₹41").assertIsDisplayed()
        ui.onFilterTab("Settled", 1).performClick()
        text("Cash").assertIsDisplayed()
        text("₹0").assertIsDisplayed()
        tab("Overview").performClick()
        tab("Balances").performClick()
        ui.onFilterTab("Settled", 1).assertIsSelected()
        text("Sort: Name Z–A").assertIsDisplayed()
        assertEquals(1, reports.dates.size)
    }

    private fun assertBefore(first: String, second: String) {
        val top = text(first).fetchSemanticsNode().boundsInRoot.top
        assertTrue(top < text(second).fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun customDatesRequireBothBoundsAndClearingMeansLifetime() {
        balances()
        val end = checkNotNull(reports.dates.single())
        options()
        tap("Custom")
        ui.onNodeWithContentDescription("Clear start date").performClick()
        text("Apply dates").assertIsNotEnabled()
        chooseFirstDay()
        tap("Apply dates")
        options()
        text("Custom").assertIsSelected()
        tap("Name A–Z")
        assertEquals(1, reports.dates.size)
        tap("Card")
        text("Disabled account").assertIsDisplayed()
        val expected = DateRange(LocalDate(end.year, end.month, 1), end)
        assertEquals(LedgerRequest("Card", expected, LedgerHistory.WITHIN_RANGE), reports.requests.single())
        back()
        options()
        tap("Custom")
        tap("Clear dates")
        options()
        text("Lifetime").assertIsSelected().performClick()
        assertEquals(listOf(end, null), reports.dates)
        options()
        tap("This month")
        options()
        text("This month").assertIsSelected().performClick()
        assertEquals(end, reports.dates.last())
    }

    @Test
    fun reportLedgerShowsBalancesAndGroupedPostingsAndReturnsToBalances() {
        balances()
        options()
        tap("Lifetime")
        tap("Bank")
        text("Account ledger").assertIsDisplayed()
        tab("Balances").assertDoesNotExist()
        totalsOptions().assertDoesNotExist()
        text("Active account").assertIsDisplayed()
        text("Opening balance").assertIsDisplayed()
        text("₹1 Debit").assertIsDisplayed()
        text("Total debit").assertIsDisplayed()
        text("₹3.50").assertIsDisplayed()
        text("Total credit").assertIsDisplayed()
        text("₹6.50").assertIsDisplayed()
        text("Closing balance").assertIsDisplayed()
        text("₹2 Credit").assertIsDisplayed()
        text("Net balance").assertDoesNotExist()
        ledgerTab("All").assertIsSelected()
        ledgerTab("Debit").performClick()
        ledgerTab("Debit").assertIsSelected()
        text("Snacks").assertDoesNotExist()
        text("Refund").assertIsDisplayed()
        ui.onNode(hasText("Refund") and hasText("Debit")).assertDoesNotExist()
        ledgerTab("Credit").performClick()
        text("Refund").assertDoesNotExist()
        text("Snacks").assertIsDisplayed()
        ui.onNode(hasText("Snacks") and hasText("Credit")).assertDoesNotExist()
        ledgerTab("All").performClick()
        ui.onNode(hasText("Snacks") and hasText("Credit")).assertIsDisplayed()
        text("2 Jan 2026").assertIsDisplayed()
        text("2 transactions").assertDoesNotExist()
        text("Shop").assertIsDisplayed()
        text("Snacks").assertIsDisplayed()
        list().performScrollToNode(hasText("Internal"))
        text("1 Jan 2026").assertIsDisplayed()
        text("1 transaction").assertDoesNotExist()
        val internal = hasText("Internal") and hasText("Debit") and hasText("Credit") and hasText("₹1.50")
        ui.onNode(internal).assertIsDisplayed()
        assertEquals(LedgerRequest("Bank", DateRange(), LedgerHistory.WITHIN_RANGE), reports.requests.single())
        ui.onNodeWithContentDescription("Back").performClick()
        tab("Balances").assertIsSelected()
        options()
        text("Lifetime").assertIsSelected().performClick()
        assertEquals(2, reports.dates.size)
    }

    @Test
    fun fastLedgerStartsLoadingDuringNavigationButRevealsOnlyAfterTheSlide() {
        show()
        tab("Accounts").performClick()
        ui.withPausedClock {
            tap("Card")
            ui.mainClock.advanceTimeBy(112)
            text("Account ledger").assertIsDisplayed()
            assertEquals("Card", reports.requests.single().name)
            val filterTop = totalsOptions().fetchSemanticsNode().positionInRoot.y
            text("Disabled account").assertDoesNotExist()
            text("Net balance").assertDoesNotExist()
            text("Transaction history").assertDoesNotExist()
            ui.onNodeWithContentDescription("Loading account ledger").assertDoesNotExist()

            ui.mainClock.advanceTimeBy(320)
            text("Disabled account").assertIsDisplayed()
            text("Net balance").assertIsDisplayed()
            text("Transaction history").assertIsDisplayed()
            assertEquals(filterTop, totalsOptions().fetchSemanticsNode().positionInRoot.y, 1f)
            assertEquals(1, reports.requests.size)
        }
    }

    @Test
    fun slowLedgerShowsDelayedPlaceholderThenRevealsBalances() {
        balances()
        val gate = CompletableDeferred<Unit>()
        reports.gate = gate
        val placeholder = ui.onNodeWithContentDescription("Loading account ledger")
        ui.withPausedClock {
            tap("Bank")
            ui.mainClock.advanceTimeBy(272)
            text("Account ledger").assertIsDisplayed()
            placeholder.assertDoesNotExist()
            ui.mainClock.advanceTimeBy(128)
            placeholder.assertIsDisplayed()
            text("Opening balance").assertDoesNotExist()
            ui.runOnUiThread { gate.complete(Unit) }
            ui.mainClock.advanceTimeBy(240)
            placeholder.assertDoesNotExist()
            text("Opening balance").assertIsDisplayed()
            assertEquals(1, reports.requests.size)
        }
    }

    @Test
    fun backDuringOpeningSlideSkipsLedgerReveal() {
        show()
        tab("Accounts").performClick()
        ui.withPausedClock {
            tap("Card")
            ui.mainClock.advanceTimeBy(112)
            text("Account ledger").assertIsDisplayed()
            back()
            ui.mainClock.advanceTimeBy(80)
            text("Net balance").assertDoesNotExist()
            ui.mainClock.advanceTimeBy(320)
            text("Account ledger").assertDoesNotExist()
            tab("Accounts").assertIsSelected()
        }
    }

    @Test
    fun leavingWhileLedgerLoadsDoesNotRevealLateResults() {
        show()
        tab("Accounts").performClick()
        val gate = CompletableDeferred<Unit>()
        reports.gate = gate
        tap("Card")
        text("Account ledger").assertIsDisplayed()
        ui.withPausedClock {
            back()
            ui.mainClock.advanceTimeBy(64)
            ui.runOnUiThread { gate.complete(Unit) }
            ui.mainClock.advanceTimeBy(64)
            text("Net balance").assertDoesNotExist()
            ui.mainClock.advanceTimeBy(200)
            tab("Accounts").assertIsSelected()
            text("Account ledger").assertDoesNotExist()
        }
    }

    @Test
    fun predictiveBackSlidesLedgerRightAndCancellationRestoresIt() {
        show()
        tab("Accounts").performClick()
        tap("Card")
        val ledger = text("Account ledger")
        ledger.assertIsDisplayed()
        val start = ledger.fetchSemanticsNode().positionInRoot
        val width = ui.onRoot().fetchSemanticsNode().size.width
        val dispatcher = ui.activity.onBackPressedDispatcher

        ui.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_NONE))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.35f, BackEventCompat.EDGE_NONE))
        }
        ui.waitForIdle()
        val preview = ledger.fetchSemanticsNode().positionInRoot
        text("Net balance").assertExists()
        assertTrue("Ledger should slide right", preview.x - start.x > width / 4)
        assertEquals(start.y, preview.y, 1f)

        ui.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        ui.waitForIdle()
        assertEquals(start, ledger.fetchSemanticsNode().positionInRoot)
        text("Net balance").assertIsDisplayed()
        assertEquals(1, reports.requests.size)
        back()
        tab("Accounts").assertIsSelected()
    }

    @Test
    fun accountsRememberTotalsAcrossLedgersAndNeverFilterHistory() {
        show()
        tab("Accounts").performClick()
        tap("Card")
        text("Net balance").assertIsDisplayed()
        text("₹3 Credit").assertIsDisplayed()
        text("Opening balance").assertDoesNotExist()
        totalsOptions().performClick()
        chooseFirstDay()
        tap("Apply dates")
        text("Snacks").assertIsDisplayed()
        val range = reports.requests.last().range
        assertEquals(1, range.start?.day)
        assertEquals(null, range.end)
        assertEquals(LedgerRequest("Card", range, LedgerHistory.ALL), reports.requests.last())
        back()
        tab("Accounts").assertIsSelected()
        tap("Bank")
        text(range.label()).assertIsDisplayed()
        assertEquals(LedgerRequest("Bank", range, LedgerHistory.ALL), reports.requests.last())
        back()
        tab("Balances").performClick()
        options()
        tap("Lifetime")
        tap("Bank")
        text("All dates").assertIsDisplayed()
        assertEquals(LedgerHistory.WITHIN_RANGE, reports.requests.last().history)
        back()
        tab("Accounts").performClick()
        tap("Bank")
        totalsOptions().performClick()
        tap("Clear dates")
        text("All dates").assertIsDisplayed()
        assertEquals(LedgerRequest("Bank", DateRange(), LedgerHistory.ALL), reports.requests.last())
    }

    @Test
    fun emptyBalancesCanCreateAnAccountAndReceiveRepositoryUpdates() {
        accounts.rows = emptyList()
        reports.balances = emptyList()
        balances()
        tap("Add an account")
        text("New account").assertIsDisplayed()
        text("Account name").performScrollTo().performTextReplacement("Cash")
        text("Account type").performScrollTo().performClick()
        tap("Asset")
        reports.balances = listOf(AccountBalance("Cash", ReportAmount.ZERO))
        text("Save account").performScrollTo().performClick()
        tab("Balances").assertIsSelected()
        text("No credit accounts.").assertIsDisplayed()
        text("Add an account").assertDoesNotExist()
        ui.onFilterTab("Debit", 0).performClick()
        text("No debit accounts.").assertIsDisplayed()
        ui.onFilterTab("Settled", 1).performClick()
        text("Cash").assertIsDisplayed()
        assertEquals(2, reports.dates.size)
        ui.runOnIdle {
            reports.balances = listOf(AccountBalance("Cash", ReportAmount.fromPaisa(100)))
            check(transactions.transactionChanges.tryEmit(Unit))
        }
        text("No settled accounts.").assertIsDisplayed()
        ui.onFilterTab("Debit", 1).performClick()
        text("₹1").assertIsDisplayed()
        assertEquals(3, reports.dates.size)
    }

    @Test
    fun balancesRetryInitialErrorAndPreserveRowsOnFailedRefresh() {
        val gate = CompletableDeferred<Unit>()
        reports.gate = gate
        reports.offline = true
        balances()
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        ui.runOnIdle { gate.complete(Unit) }
        text(offline).assertIsDisplayed()
        reports.offline = false
        tap("Retry")
        ui.onFilterTab("Debit", 1).performClick()
        reports.offline = true
        list().performTouchInput { swipeDown() }
        text(offline).assertIsDisplayed()
        text("Rent").assertIsDisplayed()
        tap("Dismiss")
        text(offline).assertDoesNotExist()
        ui.onFilterTab("Debit", 1).assertIsSelected()
        assertEquals(3, reports.dates.size)
    }

    @Test
    fun ledgerRetryAndRefreshPreserveMatchingSummaryEvenWithoutTransactions() {
        reports.ledgerError = LedgerError.ACCOUNT_UNAVAILABLE
        reports.entries = emptyList()
        balances()
        val unavailable = ui.onNodeWithText("This account is unavailable", substring = true)
        ui.withPausedClock {
            tap("Bank")
            ui.mainClock.advanceTimeBy(112)
            text("Account ledger").assertIsDisplayed()
            unavailable.assertDoesNotExist()
        }
        unavailable.assertIsDisplayed()
        reports.ledgerError = null
        tap("Retry")
        text("No transactions in this period.").assertIsDisplayed()
        reports.offline = true
        list().performTouchInput { swipeDown() }
        text(offline).assertIsDisplayed()
        text("Closing balance").assertIsDisplayed()
        reports.offline = false
        tap("Retry")
        text(offline).assertDoesNotExist()
        assertEquals(4, reports.requests.size)
        back()
        tab("Accounts").performClick()
        tap("Bank")
        text("No transactions for this account yet.").assertIsDisplayed()
    }

    @Test
    fun ledgerAndScrollSurviveRecreationAndExpiryClearsTheWorkspace() {
        reports.balances = (1..40).map { AccountBalance("Bank $it", ReportAmount.fromPaisa(-100)) }
        balances()
        options()
        tap("Lifetime")
        list().performScrollToNode(hasText("Bank 26"))
        tap("Bank 26")
        text("Account ledger").assertIsDisplayed()
        ui.activityRule.scenario.recreate()
        show()
        text("Account ledger").assertIsDisplayed()
        assertEquals(1, reports.requests.size)
        back()
        text("Bank 26").assertIsDisplayed()
        tap("Bank 26")
        text("Account ledger").assertIsDisplayed()
        assertEquals(2, reports.requests.size)
        ui.runOnIdle { session.authState.value = AuthState.SignedOut }
        ui.onNodeWithContentDescription("Sign in with Google").assertIsDisplayed()
        ui.waitUntil { accounts.accountChanges.subscriptionCount.value == 0 }
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        tab("Transactions").assertIsSelected()
        tab("Balances").performClick()
        options()
        text("This month").assertIsSelected().performClick()
        assertEquals(3, reports.dates.size)
    }
}
