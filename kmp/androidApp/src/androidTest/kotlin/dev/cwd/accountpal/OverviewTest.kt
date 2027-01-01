package dev.cwd.accountpal

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.common.todayInIndia
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.ExpenseAccount
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.auth.AuthViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OverviewTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("123", "test@example.com")
    private val session = TestSession(user)
    private val reports = TestReports()
    private val empty = reports.summary
    private val today = todayInIndia()
    private val month = DateRange(LocalDate(today.year, today.month, 1), today)
    private val bank = reports.bank
    private val card = reports.card.copy(accountType = AccountType.LIABILITY)
    private val salary = bank.copy(id = "3", name = "Salary", accountType = AccountType.INCOME)
    private val food = bank.copy(id = "4", name = "Food", accountType = AccountType.EXPENSE)
    private val rent = food.copy(id = "5", name = "Rent")
    private val accounts = TestAccounts().apply { rows = listOf(bank, card, salary, food, rent) }
    private val transactions = TestTransactions(accounts.rows)
    private val offline = "Check your internet connection and try again."

    private fun amount(paisa: Long) = ReportAmount.fromPaisa(paisa)

    private fun entry(id: String, paisa: Long, credit: Account, debit: Account) =
        Transaction(id, today, paisa, credit.id, credit.name, debit.id, debit.name, "")

    init {
        reports.ledgerAccounts = accounts.rows
        transactions.rows = listOf(
            entry("a", 110000, salary, bank),
            entry("b", 10000, bank, salary),
            entry("c", 42550, card, food),
            entry("d", 5000, food, bank),
            entry("e", 50000, bank, rent),
        )
        reports.summary = FinancialSummary(
            income = amount(100000),
            expenses = amount(87550),
            savings = amount(12450),
            assets = amount(250000),
            liabilities = amount(42550),
            netWorth = amount(207450),
            expensesByAccount = listOf(
                ExpenseAccount(food.id, food.name, amount(37550)),
                ExpenseAccount(rent.id, rent.name, amount(50000)),
            ),
            balances = listOf(AccountBalance("Bank", amount(250000)), AccountBalance("Card", amount(-42550))),
        )
    }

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
    private fun tab(label: String) = ui.onNodeWithContentDescription(label)
    private fun list() = ui.onNode(hasScrollToIndexAction())
    private fun scrollTo(label: String) = list().performScrollToNode(hasText(label))
    private fun tap(label: String) = text(label).performClick()

    private fun back() {
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    private fun overview() {
        show()
        assertTrue(reports.summaryRequests.isEmpty())
        tab("Overview").performClick()
        text("This month").assertIsSelected()
    }

    private fun assertLedger(name: String, range: DateRange) {
        text("Account ledger").assertIsDisplayed()
        ui.onNodeWithContentDescription("Filter totals").assertDoesNotExist()
        assertEquals(LedgerRequest(name, range, LedgerHistory.WITHIN_RANGE), reports.requests.last())
    }

    @Test
    fun periodControlsHideOnScrollAndReturnOnReverseWithoutMovingTabs() {
        reports.summary = reports.summary.copy(
            expensesByAccount = (1..80).map { ExpenseAccount("e$it", "Account $it", amount(100)) },
        )
        overview()
        val tabs = tab("Overview").fetchSemanticsNode().boundsInRoot
        val report = list().fetchSemanticsNode().boundsInRoot
        val labels = listOf("This month", "Lifetime", "Custom")
        val controls = labels.map { text(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        for (bounds in controls) {
            assertTrue(bounds.top >= report.bottom && bounds.bottom <= tabs.top)
        }
        assertTrue(controls[0].right <= controls[1].left && controls[1].right <= controls[2].left)

        list().performTouchInput { swipeUp() }
        labels.forEach { text(it).assertDoesNotExist() }
        assertTrue(list().fetchSemanticsNode().boundsInRoot.bottom > report.bottom)
        assertEquals(tabs, tab("Overview").fetchSemanticsNode().boundsInRoot)

        tab("Transactions").performClick()
        tab("Overview").performClick()
        labels.forEach { text(it).assertDoesNotExist() }

        list().performTouchInput { swipeDown(startY = centerY, endY = centerY + height * 0.15f, durationMillis = 400) }
        text("Savings").assertDoesNotExist()
        assertEquals(controls, labels.map { text(it).fetchSemanticsNode().boundsInRoot })
        assertEquals(tabs, tab("Overview").fetchSemanticsNode().boundsInRoot)
        assertEquals(listOf(month), reports.summaryRequests)
        tap("Lifetime")
        text("Lifetime").assertIsSelected()
        text("This month").assertIsNotSelected()
        text("Savings").assertIsDisplayed()
        assertEquals(listOf(month, DateRange()), reports.summaryRequests)
    }

    @Test
    fun customPeriodSurvivesBreakdownAndClearsToLifetime() {
        overview()
        tap("Custom")
        ui.onNodeWithContentDescription("Clear start date").performClick()
        text("Apply dates").assertIsNotEnabled()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        text("This month").assertIsSelected()
        tap("Custom")
        tap("Apply dates")
        text("Custom").assertIsSelected()
        tap("Income")
        text("Income by account").assertIsDisplayed()
        text("Custom").assertDoesNotExist()
        back()
        text("Custom").assertIsSelected()
        tap("Custom")
        tap("Clear dates")
        text("Lifetime").assertIsSelected()
        assertEquals(listOf(month, DateRange()), reports.summaryRequests)
    }

    @Test
    fun dailySpendingMatchesOverviewEvenWhenAccountsAreFiltered() {
        show()
        text("Spent ₹875.50").assertIsDisplayed()
        tab("Accounts").performClick()
        ui.onNodeWithContentDescription("Search accounts").performTextReplacement("Salary")
        tab("Transactions").performClick()
        text("Spent ₹875.50").assertIsDisplayed()
        assertEquals(1, accounts.loads)
    }

    @Test
    fun overviewShowsSignedTotalsAndSortedExpensesOpenDatedLedgerDirectly() {
        reports.summary = reports.summary.copy(savings = amount(-12450))
        overview()
        text("−₹124.50").assertIsDisplayed()
        ui.onNode(hasText("Income") and hasText("₹1,000")).assertIsDisplayed()
        ui.onNode(hasText("Expenses") and hasText("₹875.50")).assertIsDisplayed()
        text("As of ${today.label()}").assertIsDisplayed()
        ui.onNode(hasText("Net worth") and hasText("₹2,074.50")).assertIsDisplayed()
        list().performTouchInput { swipeUp() }
        text("Food").assertIsDisplayed()
        val rentTop = text("Rent").fetchSemanticsNode().boundsInRoot.top
        assertTrue(rentTop < text("Food").fetchSemanticsNode().boundsInRoot.top)
        tap("Food")
        assertLedger("Food", month)
        ui.onNode(hasText("Net expense") and hasText("−₹3")).assertIsDisplayed()
        text("Opening balance").assertDoesNotExist()
        text("Closing balance").assertDoesNotExist()
        back()
        tab("Overview").assertIsSelected()
        text("Food").assertIsDisplayed()
        assertEquals(listOf(month), reports.summaryRequests)
        assertEquals(1, accounts.loads)
        assertEquals(listOf(DateRange()), transactions.loads)
    }

    @Test
    fun periodIsSharedWithBalancesButNotTransactions() {
        overview()
        tap("Lifetime")
        text("Lifetime").assertIsSelected()
        tab("Balances").performClick()
        ui.onNodeWithContentDescription("Period and sort").performClick()
        text("Lifetime").assertIsSelected()
        assertEquals(listOf<LocalDate?>(null), reports.dates)
        tap("This month")
        ui.onNodeWithText("Balances as of ${today.label()}", substring = true).assertIsDisplayed()
        tab("Overview").performClick()
        text("This month").assertIsSelected()
        tap("Custom")
        tap("Apply dates")
        text("Custom").assertIsSelected()
        assertEquals(listOf(month, DateRange(), month), reports.summaryRequests)
        tab("Balances").performClick()
        ui.onNodeWithContentDescription("Period and sort").performClick()
        text("Custom").assertIsSelected()
        tap("Name A–Z")
        tab("Transactions").performClick()
        text("All dates").assertIsDisplayed()
        assertEquals(listOf(DateRange()), transactions.loads)
    }

    @Test
    fun breakdownShowsKnownSummaryDuringSlideAndRevealsRowsAfterwards() {
        overview()
        ui.withPausedClock {
            tap("Income")
            ui.mainClock.advanceTimeBy(112)
            text("Income received minus reversals").assertIsDisplayed()
            ui.runOnIdle { assertEquals(2, accounts.loads) }
            text("Income by account").assertDoesNotExist()
            text("Salary").assertDoesNotExist()
            ui.onNodeWithContentDescription("Loading breakdown").assertDoesNotExist()
            ui.mainClock.advanceTimeBy(320)
            text("Income by account").assertIsDisplayed()
            text("Salary").assertIsDisplayed()
            assertEquals(2, accounts.loads)
        }
    }

    @Test
    fun incomeAndExpensesExplainBothSidesAndOpenPeriodLedgers() {
        overview()
        tap("Income")
        text("Income by account").assertIsDisplayed()
        tab("Overview").assertDoesNotExist()
        text("₹1,100 credited − ₹100 debited").assertIsDisplayed()
        tap("Salary")
        assertLedger("Salary", month)
        ui.onNode(hasText("Net income") and hasText("₹3")).assertIsDisplayed()
        text("Opening balance").assertDoesNotExist()
        text("Closing balance").assertDoesNotExist()
        back()
        text("Salary").assertIsDisplayed()
        back()
        tap("Expenses")
        text("₹425.50 debited − ₹50 credited").assertIsDisplayed()
        tap("Food")
        assertLedger("Food", month)
        ui.onNode(hasText("Net expense") and hasText("−₹3")).assertIsDisplayed()
        text("Opening balance").assertDoesNotExist()
        text("Closing balance").assertDoesNotExist()
        ui.onNodeWithContentDescription("Back").performClick()
        text("Food").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        tab("Overview").assertIsSelected()
        assertEquals(listOf(DateRange(), month, month), transactions.loads)
        assertEquals(3, accounts.loads)
        assertEquals(listOf(month), reports.summaryRequests)
    }

    @Test
    fun positionMetricsUseOnlyTheClosingDateAndDoNotRequestTransactions() {
        overview()
        val throughToday = DateRange(end = today)
        tap("Assets")
        text("As of ${today.label()}").assertIsDisplayed()
        text("Card").assertDoesNotExist()
        tap("Bank")
        assertLedger("Bank", throughToday)
        back()
        back()
        tap("Liabilities")
        text("Bank").assertDoesNotExist()
        ui.onNode(hasText("Card") and hasText("₹425.50")).performClick()
        assertLedger("Card", throughToday)
        back()
        back()
        tap("Net worth")
        text("₹2,500 − ₹425.50").assertIsDisplayed()
        ui.onNode(hasText("Assets") and hasText("₹2,500")).assertIsDisplayed()
        ui.onNode(hasText("Liabilities") and hasText("₹425.50")).assertIsDisplayed()
        tap("Card")
        assertLedger("Card", throughToday)
        back()
        text("Bank").assertIsDisplayed()
        back()
        tab("Overview").assertIsSelected()
        assertEquals(listOf(DateRange()), transactions.loads)
        assertEquals(4, accounts.loads)
        assertEquals(listOf(month), reports.summaryRequests)
    }

    @Test
    fun negativeBalancesAndRefundsKeepTheirSigns() {
        transactions.rows = listOf(entry("refund", 5000, food, bank))
        reports.summary = empty.copy(
            expenses = amount(-5000), savings = amount(5000),
            assets = amount(-4000), liabilities = amount(-1000), netWorth = amount(-3000),
            balances = listOf(AccountBalance("Bank", amount(-4000)), AccountBalance("Card", amount(1000))),
            expensesByAccount = listOf(ExpenseAccount(food.id, food.name, amount(-5000))),
        )
        overview()
        tap("Net worth")
        text("−₹40 − (−₹10)").assertIsDisplayed()
        ui.onNode(hasText("Card") and hasText("−₹10")).assertIsDisplayed()
        ui.onNode(hasText("Bank") and hasText("−₹40")).assertIsDisplayed()
        back()
        tap("Lifetime")
        tap("Expenses")
        ui.onNode(hasText("Food") and hasText("−₹50")).performClick()
        assertLedger("Food", DateRange())
    }

    @Test
    fun mismatchHidesRowsAndReturnsForExactlyOneFreshSummary() {
        transactions.rows = emptyList()
        overview()
        ui.withPausedClock {
            tap("Expenses")
            ui.mainClock.advanceTimeBy(112)
            text("Refresh Overview").assertDoesNotExist()
        }
        text("These accounts no longer match the Overview total.").assertIsDisplayed()
        text("Food").assertDoesNotExist()
        reports.summary = empty
        tap("Refresh Overview")
        tab("Overview").assertIsSelected()
        ui.onNode(hasText("Expenses") and hasText("₹0")).assertIsDisplayed()
        tab("Transactions").performClick()
        tab("Overview").performClick()
        list().performTouchInput { swipeUp() }
        val emptyMessage = text("No expense activity in this period.").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(emptyMessage.size.height.toFloat(), emptyMessage.boundsInRoot.height, 1f)
        assertEquals(listOf(month, month), reports.summaryRequests)
    }

    @Test
    fun noAccountsShowEmptySectionsAndZeroTotals() {
        accounts.rows = emptyList()
        transactions.rows = emptyList()
        reports.summary = empty
        overview()
        ui.onNode(hasText("Income") and hasText("₹0")).assertIsDisplayed()
        tap("Income")
        text("No entries in this period.").assertIsDisplayed()
        back()
        tap("Net worth")
        ui.onAllNodesWithText("No accounts in this group.").assertCountEquals(2)
    }

    @Test
    fun failedRefreshKeepsTheSummaryAndAccountAndTransactionWritesReloadIt() {
        val gate = CompletableDeferred<Unit>()
        reports.gate = gate
        reports.offline = true
        overview()
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        text("This month").assertIsDisplayed()
        ui.runOnIdle { gate.complete(Unit) }
        text(offline).assertIsDisplayed()
        text("Custom").assertIsDisplayed()
        reports.offline = false
        tap("Retry")
        text("Savings").assertIsDisplayed()
        reports.offline = true
        list().performTouchInput { swipeDown() }
        text(offline).assertIsDisplayed()
        text("This month").assertIsDisplayed().assertIsSelected()
        text("₹124.50").assertIsDisplayed()
        tap("Dismiss")
        reports.offline = false
        ui.runOnIdle {
            reports.summary = reports.summary.copy(savings = amount(300))
            check(transactions.transactionChanges.tryEmit(Unit))
        }
        text("₹3").assertIsDisplayed()
        ui.runOnIdle {
            reports.summary = reports.summary.copy(savings = amount(400))
            accounts.rows = listOf(bank)
        }
        runBlocking { accounts.accountChanges.emit(Unit) }
        text("₹4").assertIsDisplayed()
        assertEquals(5, reports.summaryRequests.size)
    }

    @Test
    fun breakdownKeepsTheSelectedTotalWhileLoadingAndRetriesBothRequests() {
        val gate = CompletableDeferred<Unit>()
        accounts.loadGate = gate
        accounts.offline = true
        overview()
        val placeholder = ui.onNodeWithContentDescription("Loading breakdown")
        ui.withPausedClock {
            tap("Income")
            ui.mainClock.advanceTimeBy(272)
            placeholder.assertDoesNotExist()
            ui.mainClock.advanceTimeBy(128)
            placeholder.assertIsDisplayed()
        }
        text("₹1,000").assertIsDisplayed()
        ui.runOnIdle { gate.complete(Unit) }
        placeholder.assertDoesNotExist()
        text(offline).assertIsDisplayed()
        accounts.offline = false
        transactions.offline = true
        tap("Retry")
        text(offline).assertIsDisplayed()
        transactions.offline = false
        tap("Retry")
        text("Salary").assertIsDisplayed()
        assertEquals(4, accounts.loads)
        assertEquals(listOf(month), reports.summaryRequests)
    }

    @Test
    fun nestedNavigationRetainsScrollAndDataUntilSessionExpires() {
        val expenses = (1..30).map { food.copy(id = "e$it", name = "Account $it") }
        accounts.rows = expenses
        transactions.rows = expenses.map { entry(it.id, 100, bank, it) }
        reports.summary = empty.copy(
            expenses = amount(3000), savings = amount(-3000),
            expensesByAccount = expenses.map { ExpenseAccount(it.id, it.name, amount(100)) },
        )
        overview()
        tap("Expenses")
        scrollTo("Account 25")
        tap("Account 25")
        assertLedger("Account 25", month)
        ui.activityRule.scenario.recreate()
        show()
        assertLedger("Account 25", month)
        back()
        text("Account 25").assertIsDisplayed()
        assertEquals(2, accounts.loads)
        assertEquals(1, reports.requests.size)
        assertEquals(listOf(DateRange(), month), transactions.loads)
        tap("Account 25")
        text("Account ledger").assertIsDisplayed()
        ui.runOnIdle { session.authState.value = AuthState.SignedOut }
        ui.onNodeWithContentDescription("Sign in with Google").assertIsDisplayed()
        ui.waitUntil { accounts.accountChanges.subscriptionCount.value == 0 }
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        tab("Transactions").assertIsSelected()
        tab("Overview").performClick()
        text("Savings").assertIsDisplayed()
        assertEquals(listOf(month, month), reports.summaryRequests)
    }
}
