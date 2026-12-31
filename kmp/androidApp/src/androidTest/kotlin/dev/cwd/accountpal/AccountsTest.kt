package dev.cwd.accountpal

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.feature.auth.AuthViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("123", "test@example.com")
    private val session = TestSession(user)
    private val bank = Account("1", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val food = Account("2", "Groceries", AccountType.EXPENSE, false, AccountUsage.DEBIT_ONLY)
    private val accounts = TestAccounts().apply { rows = listOf(food, bank) }
    private val transactions = TestTransactions()
    private val offline = "Check your internet connection and try again."

    private fun show() {
        ui.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, session) {} }
                val inbox = androidx.compose.runtime.remember { TestInbox() }
                activity.AccountPalApp(auth, { error("Unexpected Google picker") }, accounts, transactions, TestReports(), inbox, { inbox })
            }
        }
        ui.waitForIdle()
    }

    private fun text(label: String) = ui.onNodeWithText(label)
    private fun tap(label: String) = text(label).performScrollTo().performClick()
    private fun name(value: String) = text("Account name").performScrollTo().performTextReplacement(value)
    private fun search(value: String) = icon("Search accounts").performTextReplacement(value)
    private fun icon(label: String) = ui.onNodeWithContentDescription(label)
    private fun tab(label: String) = ui.onNode(hasText(label) and hasClickAction()).performClick()

    private fun openAccounts() {
        show()
        tab("Accounts")
        icon("Search accounts").assertIsDisplayed()
    }

    private fun openFilters() = icon("Account filters").performClick()

    private fun checkStatusCount(label: String, count: Int) {
        openFilters()
        ui.onFilterTab(label, count).assertIsDisplayed()
        tap("Show ${accounts.rows.size} accounts")
    }

    private fun newAccount() {
        icon("Add account").performClick()
        text("New account").assertIsDisplayed()
        text("Overview").assertDoesNotExist()
    }

    private fun editBank() {
        icon("Edit HDFC Bank").performClick()
        text("Edit account").assertIsDisplayed()
    }

    private fun choose(field: String, value: String) {
        tap(field)
        text(value).performClick()
    }

    private fun back() {
        ui.waitForIdle()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    @Test
    fun accountActionsReturnOnReverseAndSearchResetsScroll() {
        accounts.rows = (1..80).map { bank.copy(id = "$it", name = "Account $it") }
        openAccounts()
        val search = icon("Search accounts")
        ui.checkBottomControls(
            ui.onNode(hasText("Accounts") and hasClickAction()),
            search, icon("Account filters"), icon("Add account"),
        )
        text("Account 1").assertDoesNotExist()
        search.performClick()
        search.performTextReplacement("Account 72")
        search.assertIsDisplayed()
        icon("Edit Account 72").assertIsDisplayed()
        icon("Account filters").assertDoesNotExist()
        search.performImeAction()
        icon("Clear search").performClick()
        text("Account 1").assertIsDisplayed()
        icon("Account filters").assertIsDisplayed()
        newAccount()
    }

    @Test
    fun filtersShowCountsAndSearchIncludesDisabledAccounts() {
        openAccounts()
        text("Expense · Debit only").assertIsDisplayed()
        text("Asset · Credit & debit").assertIsDisplayed()
        openFilters()
        ui.onFilterTab("All", 2).assertIsSelected()
        ui.onFilterTab("Enabled", 1).performClick()
        tap("Show 1 account")
        text("Groceries").assertDoesNotExist()
        icon("Search accounts").performClick()
        search("  GrOC ")
        ui.waitUntil(timeoutMillis = 3000) { text("1 account").isDisplayed() }
        text("Disabled").assertIsDisplayed()
        text("Groceries").assertIsDisplayed()
        icon("Account filters").assertDoesNotExist()
        search("missing")
        text("No matching accounts.").assertIsDisplayed()
        icon("Clear search").performClick()
        openFilters()
        ui.onFilterTab("Enabled", 1).assertIsSelected()
        ui.onFilterTab("Disabled", 1).performClick()
        tap("Show 1 account")
        text("HDFC Bank").assertDoesNotExist()
        text("Groceries").assertIsDisplayed()
        assertEquals(1, accounts.loads)
    }

    @Test
    fun multipleTypesCombineWithStatusAndSearchRemainsGlobal() {
        val salary = bank.copy(id = "3", name = "Salary", accountType = AccountType.INCOME)
        val rent = food.copy(id = "4", name = "Rent", enabled = true)
        accounts.rows = listOf(food, bank, salary, rent)
        openAccounts()
        openFilters()
        ui.onFilterTab("Enabled", 3).performClick()
        tap("Asset")
        text("Show 1 account").assertIsDisplayed()
        tap("Income")
        ui.onFilterTab("Enabled", 2).assertIsSelected()
        tap("Show 2 accounts")
        text("Filters (2)").assertIsDisplayed()
        text("Salary").assertIsDisplayed()
        text("HDFC Bank").assertIsDisplayed()
        text("Rent").assertDoesNotExist()

        search("groc")
        text("Groceries").assertIsDisplayed()
        icon("Account filters").assertDoesNotExist()
        icon("Clear search").performClick()
        text("Groceries").assertDoesNotExist()
        text("Rent").assertDoesNotExist()
        openFilters()
        text("Asset").assertIsSelected()
        text("Income").assertIsSelected()
        ui.onFilterTab("Enabled", 2).assertIsSelected()
        tap("Reset all")
        tap("Show 4 accounts")
        text("Filters").assertIsDisplayed()
        text("Groceries").assertIsDisplayed()
        text("Rent").assertIsDisplayed()
        assertEquals(1, accounts.loads)
    }

    @Test
    fun dismissingTheSheetDiscardsChangesAndEmptyMatchesCanBeReset() {
        openAccounts()
        openFilters()
        tap("Equity")
        tap("Show 0 accounts")
        text("No accounts match these filters.").assertIsDisplayed()
        openFilters()
        tap("Reset all")
        text("Show 2 accounts").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        ui.waitForIdle()
        text("Filters (1)").assertIsDisplayed()
        openFilters()
        text("Equity").assertIsSelected().performClick()
        tap("Show 2 accounts")
        text("HDFC Bank").assertIsDisplayed()
    }

    @Test
    fun initialErrorRetryAndRefreshFailureKeepRowsAndFilters() {
        val gate = CompletableDeferred<Unit>()
        accounts.loadGate = gate
        accounts.offline = true
        openAccounts()
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        ui.runOnIdle { gate.complete(Unit) }
        text(offline).assertIsDisplayed()
        accounts.offline = false
        text("Retry").performClick()
        openFilters()
        ui.onFilterTab("All", 2).assertIsSelected()
        ui.onFilterTab("Enabled", 1).performClick()
        tap("Show 1 account")
        accounts.offline = true
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
        text(offline).assertIsDisplayed()
        text("HDFC Bank").assertIsDisplayed()
        text("Dismiss").performClick()
        text(offline).assertDoesNotExist()
        openFilters()
        ui.onFilterTab("Enabled", 1).assertIsSelected()
        assertEquals(3, accounts.loads)
    }

    @Test
    fun newAccountFocusesNameDuringTheOpeningSlide() {
        openAccounts()
        ui.withPausedClock {
            icon("Add account").performClick()
            ui.mainClock.advanceTimeBy(112)
            text("Account name").assertIsFocused()
        }
        text("Account name").assertIsFocused()
    }

    @Test
    fun createRequiresTypeAndNameAndRejectsDuplicatesEvenWhenDisabled() {
        openAccounts()
        newAccount()
        text("Account name").assertIsFocused()
        text("Enabled").assertIsOn()
        text("Credit & debit").assertIsDisplayed()
        tap("Save account")
        text("Choose an account type.").assertIsDisplayed()
        choose("Account type", "Expense")
        name("   ")
        tap("Save account")
        text("Enter an account name.").assertIsDisplayed()
        assertEquals(0, accounts.created.size)
        name("groCERies")
        tap("Save account")
        text("An account with this name already exists.").assertIsDisplayed()
        name("  Rent  ")
        choose("Allowed for", "Debit only")
        tap("Enabled")
        text("Enabled").assertIsOff()
        tap("Save account")
        text("Account saved").assertIsDisplayed()
        text("Rent").assertIsDisplayed()
        checkStatusCount("Disabled", 2)
        assertEquals(Account("new-2", "Rent", AccountType.EXPENSE, false, AccountUsage.DEBIT_ONLY), accounts.rows.last())
        assertEquals(2, accounts.loads)
        newAccount()
        text("Choose type").assertIsDisplayed()
        text("Rent").assertDoesNotExist()
        text("Enabled").assertIsOn()
    }

    @Test
    fun editRequiresConfirmationOnlyForTypeChanges() {
        openAccounts()
        editBank()
        text("HDFC Bank").assertIsDisplayed()
        text("Asset").assertIsDisplayed()
        text("Save account").assertIsNotEnabled()
        choose("Account type", "Liability")
        choose("Allowed for", "Credit only")
        tap("Enabled")
        tap("Save account")
        text("Change account type?").assertIsDisplayed()
        ui.onNodeWithText("Change HDFC Bank from Asset to Liability?", substring = true).assertIsDisplayed()
        text("Cancel").performClick()
        assertEquals(0, accounts.updates.size)
        text("Liability").assertIsDisplayed()
        tap("Save account")
        text("Confirm change").performClick()
        text("Account saved").assertIsDisplayed()
        text("Liability · Credit only").assertIsDisplayed()
        checkStatusCount("Disabled", 2)
        val change = UpdateAccount(AccountType.LIABILITY, AccountType.ASSET, false, AccountUsage.CREDIT_ONLY)
        assertEquals(listOf(bank.id to change), accounts.updates)
        assertEquals(2, accounts.loads)
        editBank()
        tap("Enabled")
        tap("Save account")
        checkStatusCount("Enabled", 1)
        assertEquals(2, accounts.updates.size)
        assertEquals(3, accounts.loads)
    }

    @Test
    fun staleTypeClosesTheEditorAndShowsLatestAccount() {
        openAccounts()
        editBank()
        tap("Enabled")
        accounts.rows = listOf(bank.copy(accountType = AccountType.EQUITY))
        tap("Save account")
        text("Account has changed").assertIsDisplayed()
        text("Close").performClick()
        text("Equity · Credit & debit").assertIsDisplayed()
        assertEquals(2, accounts.loads)
        editBank()
        text("Equity").assertIsDisplayed()
        text("Enabled").assertIsOn()
    }

    @Test
    fun missingAccountCannotBeOverwritten() {
        openAccounts()
        editBank()
        tap("Enabled")
        accounts.rows = emptyList()
        tap("Save account")
        text("Account unavailable").assertIsDisplayed()
        text("Close").performClick()
        text("Create your first account to start a ledger.").assertIsDisplayed()
        text("Account saved").assertDoesNotExist()
    }

    @Test
    fun dirtyFormsPromptOnBackAndKeepDraftAcrossRecreation() {
        openAccounts()
        newAccount()
        back()
        icon("Add account").assertIsDisplayed()
        newAccount()
        name("Bonus")
        choose("Account type", "Income")
        ui.activityRule.scenario.recreate()
        show()
        text("Bonus").assertIsDisplayed()
        text("Income").assertIsDisplayed()
        back()
        text("Keep editing").performClick()
        text("Bonus").assertIsDisplayed()
        icon("Back").performClick()
        text("Discard").performClick()
        editBank()
        tap("Enabled")
        back()
        text("Discard").performClick()
        checkStatusCount("Enabled", 1)
        assertEquals(1, accounts.loads)
        assertEquals(0, accounts.created.size)
        assertEquals(0, accounts.updates.size)
    }

    @Test
    fun createCanRetryAndLocksTheFormDuringSave() {
        openAccounts()
        newAccount()
        name("Salary")
        choose("Account type", "Income")
        accounts.offline = true
        tap("Save account")
        text(offline).performScrollTo().assertIsDisplayed()
        text("Salary").assertIsDisplayed()
        accounts.offline = false
        val saving = CompletableDeferred<Unit>()
        accounts.saveGate = saving
        tap("Save account")
        text("Saving…").assertIsNotEnabled()
        icon("Back").assertIsNotEnabled()
        text("Account name").assertIsNotEnabled()
        back()
        text("Saving…").assertIsDisplayed()
        ui.runOnIdle { saving.complete(Unit) }
        text("Salary").assertIsDisplayed()
        assertEquals(2, accounts.created.size)
        assertEquals(accounts.created.first(), accounts.created.last())
        assertEquals(2, accounts.loads)
    }

    @Test
    fun listRetainsItsFilterAfterEditAndSearchAcrossTabs() {
        openAccounts()
        openFilters()
        ui.onFilterTab("All", 2).assertIsSelected()
        ui.onFilterTab("Enabled", 1).performClick()
        tap("Show 1 account")
        editBank()
        tap("Enabled")
        tap("Save account")
        openFilters()
        ui.onFilterTab("Enabled", 0).assertIsSelected()
        tap("Show 0 accounts")
        text("No enabled accounts.").assertIsDisplayed()
        search("HDFC")
        text("HDFC Bank").assertIsDisplayed()
        tab("Transactions")
        tab("Accounts")
        text("HDFC Bank").assertIsDisplayed()
        icon("Clear search").performClick()
        openFilters()
        ui.onFilterTab("Enabled", 0).assertIsSelected()
        tap("Show 0 accounts")
        assertEquals(2, accounts.loads)
    }

    @Test
    fun signOutDropsAnyUnsavedAccount() {
        openAccounts()
        newAccount()
        name("Private account")
        ui.runOnIdle { session.authState.value = AuthState.SignedOut }
        icon("Sign in with Google").assertIsDisplayed()
        ui.waitUntil { accounts.accountChanges.subscriptionCount.value == 0 }
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        tab("Accounts")
        newAccount()
        text("Private account").assertDoesNotExist()
    }

    @Test
    fun hiddenAccountActionsStayHiddenAfterProfileAndEdit() {
        accounts.rows = (1..80).map { bank.copy(id = "$it", name = "Account $it") }
        openAccounts()
        val list = ui.onNode(hasScrollToIndexAction())
        list.performTouchInput { swipeUp() }
        icon("Search accounts").assertDoesNotExist()
        icon("Open profile").performClick()
        text("Profile").assertIsDisplayed()
        returnToAccountsWithHiddenActions()

        list.performScrollToIndex(16)
        val position = text("Account 16").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        icon("Edit Account 16").performClick()
        text("Edit account").assertIsDisplayed()
        returnToAccountsWithHiddenActions()
        assertEquals(position, text("Account 16").fetchSemanticsNode().boundsInRoot)
        list.performScrollToIndex(0)
        icon("Search accounts").assertIsDisplayed()
    }

    private fun returnToAccountsWithHiddenActions() {
        ui.withPausedClock {
            icon("Back").performClick()
            ui.mainClock.advanceTimeBy(64)
            ui.onNode(hasScrollToIndexAction()).assertExists()
            icon("Search accounts").assertDoesNotExist()
            ui.mainClock.advanceTimeBy(64)
            icon("Search accounts").assertDoesNotExist()
        }
        icon("Search accounts").assertDoesNotExist()
    }

    @Test
    fun scrollingIsRetainedAfterReturningFromEdit() {
        accounts.rows = (1..30).map { bank.copy(id = "$it", name = "Account $it") }
        openAccounts()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Account 15"))
        icon("Edit Account 15").performClick()
        text("Edit account").assertIsDisplayed()
        back()
        text("Account 15").assertIsDisplayed()
        assertEquals(1, accounts.loads)
    }
}
