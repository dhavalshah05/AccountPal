package dev.cwd.accountpal

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.common.todayInIndia
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.auth.AuthViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionFormTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("123", "test@example.com")
    private val session = TestSession(user)
    private val bank = Account("bank", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)
    private val food = Account("food", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val accounts = TestAccounts().apply { rows = listOf(bank, food) }
    private val transactions = TestTransactions(accounts.rows)
    private val offline = "Check your internet connection and try again."

    private fun show() {
        ui.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, session) {} }
                val inbox = androidx.compose.runtime.remember { TestInbox() }
                activity.AccountPalApp(auth, { error("Unexpected Google sign-in") }, accounts, transactions, TestReports(), inbox, { inbox })
            }
        }
        ui.waitForIdle()
    }

    private fun text(label: String) = ui.onNodeWithText(label)
    private fun tap(label: String) = text(label).performScrollTo().performClick()
    private fun type(label: String, value: String) = text(label).performScrollTo().performTextReplacement(value)

    private fun saveWithKeyboardOpen(action: String) {
        tap(action)
        val message = text("Transaction saved")
        ui.waitUntil(timeoutMillis = 3000) { message.isDisplayed() }
    }

    private fun newTransaction() {
        text("+ New").performClick()
        text("New transaction").assertIsDisplayed()
        ui.onNodeWithContentDescription("Overview").assertDoesNotExist()
    }

    private fun editTransaction() {
        ui.onNodeWithContentDescription("Transaction actions").performClick()
        text("Edit").performClick()
        text("Edit transaction").assertIsDisplayed()
    }

    private fun back() {
        ui.waitForIdle()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    @Test
    fun newTransactionKeepsFieldsStillUntilAccountsCanBeSelected() {
        show()
        ui.withPausedClock {
            text("+ New").performClick()
            ui.mainClock.advanceTimeBy(112)
            text("Amount").assertIsDisplayed().assertIsFocused()
            ui.runOnIdle { assertEquals(2, accounts.loads) }
            text("Credit account").assertIsNotEnabled()
            text("Debit account").assertIsNotEnabled()
            text("Save transaction").assertIsNotEnabled()
            ui.onNodeWithContentDescription("Loading accounts").assertDoesNotExist()
            val description = text("Description (optional)")
            val top = description.fetchSemanticsNode().positionInRoot.y
            ui.mainClock.advanceTimeBy(320)
            text("Credit account").assertIsEnabled()
            text("Debit account").assertIsEnabled()
            text("Save transaction").assertIsEnabled()
            assertEquals(top, description.fetchSemanticsNode().positionInRoot.y, 1f)
            assertEquals(2, accounts.loads)
        }
    }

    @Test
    fun editShowsOriginalNamesUntilTheLatestAccountsCanBeDisplayed() {
        accounts.rows = listOf(bank.copy(name = "Renamed bank"), food)
        show()
        ui.onNodeWithContentDescription("Transaction actions").performClick()
        ui.withPausedClock {
            text("Edit").performClick()
            ui.mainClock.advanceTimeBy(112)
            text("1250").assertIsDisplayed()
            text("HDFC Bank").assertIsDisplayed()
            text("Groceries").assertIsDisplayed()
            text("Renamed bank").assertDoesNotExist()
            text("Credit account").assertIsNotEnabled()
            ui.mainClock.advanceTimeBy(320)
            text("Renamed bank").assertIsDisplayed()
            text("Credit account").assertIsEnabled()
            text("Save changes").assertIsNotEnabled()
        }
    }

    @Test
    fun accountErrorWaitsForTheOpeningSlideBeforeOfferingRetry() {
        accounts.offline = true
        show()
        ui.withPausedClock {
            text("+ New").performClick()
            ui.mainClock.advanceTimeBy(112)
            text("Amount").assertIsDisplayed()
            text(offline).assertDoesNotExist()
            text("Retry").assertDoesNotExist()
        }
        text(offline).assertIsDisplayed()
        text("Retry").assertIsDisplayed()
    }

    @Test
    fun creditPickerKeepsSearchBelowTheScrollingAccountsUntilTapped() {
        accounts.rows += (1..24).map { bank.copy(id = "card$it", name = "Card $it") }
        show()
        newTransaction()
        tap("Credit account")
        val search = text("Find an account").assertIsDisplayed().assertIsNotFocused()
        val top = search.fetchSemanticsNode().boundsInRoot.top
        val list = ui.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("HDFC Bank")))
        assertTrue(list.fetchSemanticsNode().boundsInRoot.bottom <= top)
        list.performScrollToIndex(24)
        text("Card 24").assertIsDisplayed()
        assertEquals(top, search.fetchSemanticsNode().boundsInRoot.top, 1f)

        search.performClick().assertIsFocused().performTextInput("missing")
        text("No matching accounts.").assertIsDisplayed()
        search.assertIsDisplayed().performTextReplacement("hdfc")
        text("HDFC Bank").assertIsDisplayed()
    }

    @Test
    fun createUsesEligibleAccountsAndRefreshesTheListingOnce() {
        show()
        newTransaction()
        text("Amount").assertIsFocused()
        val date = todayInIndia()
        text(date.label()).assertIsDisplayed()
        type("Amount", "125.05")
        tap("Credit account")
        text("Groceries").assertDoesNotExist()
        text("Find an account").assertIsNotFocused().performClick().performTextInput("cash")
        text("No matching accounts.").assertIsDisplayed()
        text("Find an account").performTextReplacement(" hdfc ")
        text("HDFC Bank").performClick()
        tap("Debit account")
        text("Find an account").assertIsNotFocused()
        text("Groceries").performClick()
        type("Description (optional)", "Dinner")
        saveWithKeyboardOpen("Save transaction")
        text("Dinner").assertIsDisplayed()
        assertEquals(listOf(TransactionInput(date, 12505, "bank", "food", "Dinner")), transactions.created)
        assertEquals(2, transactions.loads.size)
        assertEquals(2, accounts.loads)
        newTransaction()
        text("Dinner").assertDoesNotExist()
        assertEquals(3, accounts.loads)
    }

    @Test
    fun editPrefillsFieldsKeepsOriginalAccountAndUsesExactSnapshot() {
        accounts.rows = listOf(bank.copy(enabled = false), food)
        show()
        editTransaction()
        text("1250").assertIsDisplayed()
        text("HDFC Bank").assertIsDisplayed()
        text("Groceries").assertIsDisplayed()
        text("Weekly shopping").performScrollTo().assertIsDisplayed()
        text("Save changes").assertIsNotEnabled()
        type("Amount", "1250.00")
        text("Save changes").assertIsNotEnabled()
        tap("Transaction date")
        text("Saturday, December 5, 2026").performClick()
        text("OK").performClick()
        text("5 Dec 2026").assertIsDisplayed()
        tap("Save changes")
        text("Transaction saved").assertIsDisplayed()
        val changes = TransactionInput(LocalDate(2026, 12, 5), 125000, "bank", "food", "Weekly shopping")
        assertEquals(listOf(transactions.groceries to changes), transactions.updated)
        assertEquals(2, transactions.loads.size)
    }

    @Test
    fun menuEditAndBothBackActionsProtectTheDraftAcrossRecreation() {
        show()
        ui.onNodeWithContentDescription("Transaction actions").performClick()
        text("Edit").performClick()
        type("Amount", "1.05")
        ui.activityRule.scenario.recreate()
        show()
        text("1.05").assertIsDisplayed()
        assertEquals(2, accounts.loads)
        back()
        text("Discard changes?").assertIsDisplayed()
        text("Keep editing").performClick()
        text("1.05").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        text("Discard").performClick()
        text("Weekly shopping").assertIsDisplayed()
        assertEquals(1, transactions.loads.size)
        editTransaction()
        text("1250").assertIsDisplayed()
        back()
        text("+ New").assertIsDisplayed()
    }

    @Test
    fun validationRejectsInvalidMoneyAndMissingAccountsWithoutSubmitting() {
        show()
        newTransaction()
        type("Amount", "5.678")
        tap("Save transaction")
        text("Enter a positive amount with up to two decimal places.").assertIsDisplayed()
        text("Select a credit account.").assertIsDisplayed()
        text("Select a debit account.").assertIsDisplayed()
        type("Amount", ".05")
        text("Enter a positive amount with up to two decimal places.").assertDoesNotExist()
        text("Select a debit account.").assertIsDisplayed()
        assertEquals(0, transactions.created.size)
    }

    @Test
    fun retryAccountsPreservesTypedTextAndBlocksSaveIfOneSideIsMissing() {
        accounts.offline = true
        val loading = CompletableDeferred<Unit>()
        accounts.loadGate = loading
        show()
        val progress = ui.onNodeWithContentDescription("Loading accounts")
        ui.withPausedClock {
            text("+ New").performClick()
            ui.mainClock.advanceTimeBy(272)
            progress.assertDoesNotExist()
            ui.mainClock.advanceTimeBy(128)
            progress.assertIsDisplayed()
        }
        text("Save transaction").assertIsNotEnabled()
        type("Amount", "18.50")
        ui.runOnIdle { loading.complete(Unit) }
        progress.assertDoesNotExist()
        text(offline).assertIsDisplayed()
        text("Save transaction").assertIsNotEnabled()
        accounts.offline = false
        accounts.rows = listOf(bank)
        tap("Retry")
        text("18.50").assertIsDisplayed()
        text("No eligible debit account is available.").assertIsDisplayed()
        text("Save transaction").assertIsNotEnabled()
        assertEquals(3, accounts.loads)
    }

    @Test
    fun saveLocksTheFormAndBackUntilTheWriteFinishes() {
        val saving = CompletableDeferred<Unit>()
        transactions.saveGate = saving
        show()
        editTransaction()
        type("Amount", "1200")
        tap("Save changes")
        text("Saving…").assertIsNotEnabled()
        text("Amount").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Back").assertIsNotEnabled()
        back()
        text("Saving…").assertIsDisplayed()
        ui.runOnIdle { saving.complete(Unit) }
        text("Transaction saved").assertIsDisplayed()
        assertEquals(1, transactions.updated.size)
        assertEquals(2, transactions.loads.size)
    }

    @Test
    fun rejectedReplacementReloadsAccountsAndKeepsTheDraft() {
        accounts.rows = listOf(bank, food, bank.copy(id = "cash", name = "Cash"))
        transactions.saveError = TransactionError.INVALID_CREDIT_ACCOUNT
        show()
        editTransaction()
        type("Amount", "10")
        tap("Credit account")
        text("Cash").performClick()
        tap("Save changes")
        text("Select a credit account.").assertIsDisplayed()
        text("10").assertIsDisplayed()
        text("Groceries").assertIsDisplayed()
        assertEquals(3, accounts.loads)
    }

    @Test
    fun failedEditKeepsDraftAndCanBeRetried() {
        show()
        editTransaction()
        type("Amount", "90.10")
        transactions.offline = true
        tap("Save changes")
        text(offline).performScrollTo().assertIsDisplayed()
        text("90.10").assertIsDisplayed()
        transactions.offline = false
        tap("Save changes")
        text("₹90.10").assertIsDisplayed()
        assertEquals(2, transactions.updated.size)
        assertEquals(transactions.updated.first(), transactions.updated.last())
        assertEquals(2, transactions.loads.size)
    }

    @Test
    fun conflictAndMissingTransactionNeverSilentlyCloseOrOverwrite() {
        show()
        editTransaction()
        type("Amount", "15")
        transactions.saveError = TransactionError.TRANSACTION_CONFLICT
        tap("Save changes")
        ui.onNodeWithText("This transaction changed.", substring = true).performScrollTo().assertIsDisplayed()
        text("15").assertIsDisplayed()
        transactions.saveError = TransactionError.TRANSACTION_NOT_FOUND
        tap("Save changes")
        ui.onNodeWithText("This transaction no longer exists.", substring = true).performScrollTo().assertIsDisplayed()
        text("15").assertIsDisplayed()
        assertEquals(transactions.groceries, transactions.rows.single())
    }

    @Test
    fun sessionExpiryRemovesTheFormAndDraft() {
        show()
        editTransaction()
        type("Amount", "500.55")
        ui.runOnIdle { session.authState.value = AuthState.SignedOut }
        ui.onNodeWithContentDescription("Sign in with Google").assertIsDisplayed()
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        newTransaction()
        text("500.55").assertDoesNotExist()
        assertEquals(4, accounts.loads)
    }

    @Test
    fun saveOutsideFilterKeepsThePeriodAndExplainsWhyTheRowIsHidden() {
        show()
        text("All dates").performClick()
        text("End date").performClick()
        ui.onNodeWithContentDescription("Change to previous month").performClick()
        // The calendar can keep adjacent months composed offscreen.
        val days = ui.onAllNodesWithText(" 1,", substring = true)
        val visibleDay = days.fetchSemanticsNodes().indices.single { days[it].isDisplayed() }
        days[visibleDay].performClick()
        text("OK").performClick()
        text("Apply dates").performClick()
        ui.waitForIdle()
        val range = transactions.loads.last()
        val buttonBounds = text("+ New").fetchSemanticsNode().boundsInRoot
        newTransaction()
        type("Amount", "22")
        tap("Credit account")
        text("HDFC Bank").performClick()
        tap("Debit account")
        text("Groceries").performClick()
        tap("Save transaction")
        val message = text("Transaction saved. It is outside the selected date range.").assertIsDisplayed()
        assertTrue(message.fetchSemanticsNode().boundsInRoot.bottom <= buttonBounds.top)
        assertEquals(buttonBounds, text("+ New").fetchSemanticsNode().boundsInRoot)
        text(range.label()).assertIsDisplayed()
        text("₹22").assertDoesNotExist()
        assertEquals(3, transactions.loads.size)
        assertEquals(range, transactions.loads.last())
    }

    @Test
    fun cancellingPickersLeavesTheOriginalUnchanged() {
        show()
        editTransaction()
        tap("Transaction date")
        text("Saturday, December 5, 2026").performClick()
        text("Cancel").performClick()
        text("28 Dec 2026").assertIsDisplayed()
        tap("Credit account")
        text("Find an account").assertIsDisplayed().assertIsNotFocused()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        text("Save changes").assertIsNotEnabled()
        back()
        text("+ New").assertIsDisplayed()
        assertEquals(0, transactions.updated.size)
    }

    @Test
    fun descriptionInputAndSaveAreReachableWithTheKeyboardOpen() {
        show()
        editTransaction()
        val description = text("Description (optional)")
        description.performScrollTo().performClick()
        description.performTextInput(" list")
        saveWithKeyboardOpen("Save changes")
        assertTrue(transactions.updated.single().second.description.contains("list"))
    }
}
