package dev.cwd.accountpal

import android.content.Context
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.navigation.MainTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class WorkspaceTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    private val user = User("1234567890", "dhaval@example.test")
    private val session = TestSession(user)
    private val accounts = TestAccounts()
    private val transactions = TestTransactions()
    private val preferences get() = ui.activity.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private var previous: String? = null

    @Before
    fun setUp() {
        previous = preferences.getString("theme", null)
        preferences.edit().putString("theme", "System").commit()
    }

    @After
    fun tearDown() {
        preferences.edit().putString("theme", previous).commit()
    }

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

    private fun tab(label: String) = ui.onNodeWithContentDescription(label)

    private fun openProfile() {
        ui.onNodeWithContentDescription("Open profile").performClick()
        ui.onNodeWithText("Profile").assertIsDisplayed()
    }

    private fun back() {
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    private fun confirmSignOut() {
        ui.onNodeWithText("Sign out").performClick()
        ui.onNode(hasText("Sign out") and hasAnyAncestor(isDialog())).performClick()
    }

    @Test
    fun profileSlidesInFromTheRightAndBackOutOverTheSelectedTab() {
        show()
        tab("Accounts").performClick()
        ui.waitForIdle()
        val width = ui.onRoot().fetchSemanticsNode().size.width
        val profile = ui.onNodeWithText("Profile")
        ui.mainClock.autoAdvance = false
        try {
            ui.onNodeWithContentDescription("Open profile").performClick()
            ui.mainClock.advanceTimeBy(48)
            val entering = profile.fetchSemanticsNode().positionInRoot.x
            ui.mainClock.advanceTimeBy(224)
            val settled = profile.fetchSemanticsNode().positionInRoot.x
            assertTrue("Profile should slide in from the right", entering - settled > width / 2)
            tab("Accounts").assertDoesNotExist()

            ui.onNodeWithContentDescription("Back").performClick()
            ui.mainClock.advanceTimeBy(112)
            val leaving = profile.fetchSemanticsNode().positionInRoot.x
            assertTrue("Profile should slide back out to the right", leaving - settled > width / 2)
            ui.mainClock.advanceTimeBy(128)
            profile.assertDoesNotExist()
            tab("Accounts").assertIsSelected()
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test
    fun fiveTabsAndProfileBackNavigation() {
        var delegated = 0
        ui.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.addCallback(activity) { delegated++ }
        }
        show()
        tab("Transactions").assertIsSelected()
        tab("Inbox").assertIsDisplayed()
        for (destination in MainTab.entries) {
            tab(destination.label).assertHeightIsEqualTo(56.dp)
            ui.onNode(hasText(destination.label) and hasClickAction()).assertDoesNotExist()
            tab(destination.label).performClick()
            tab(destination.label).assertIsSelected()
            val expected = when (destination) {
                MainTab.TRANSACTIONS -> "Weekly shopping"
                MainTab.ACCOUNTS -> "Search"
                MainTab.BALANCES -> "Account balances"
                MainTab.OVERVIEW -> "Savings"
                MainTab.INBOX -> "All caught up"
            }
            ui.onNodeWithText(expected).assertIsDisplayed()
        }
        tab("Accounts").performClick()
        openProfile()
        tab("Accounts").assertDoesNotExist()
        ui.onNodeWithText("dhaval@example.test").assertIsDisplayed()
        ui.onNodeWithText("1234567890").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        tab("Accounts").assertIsSelected()
        openProfile()
        back()
        tab("Accounts").assertIsSelected()
        back()
        tab("Transactions").assertIsSelected()
        assertEquals(0, delegated)
        back()
        assertEquals(1, delegated)
    }

    @Test
    fun transactionActionsHideOnSwipeAndReturnAboveTheTabsOnReverse() {
        transactions.rows = (1..80).map { transactions.groceries.copy(id = "$it", description = "Item $it") }
        show()
        val list = ui.onNode(hasScrollToIndexAction())
        val dates = ui.onNodeWithText("All dates")
        val create = ui.onNodeWithText("+ New")
        val tabs = tab("Transactions")
        val tabBounds = tabs.fetchSemanticsNode().boundsInRoot
        val listBounds = list.fetchSemanticsNode().boundsInRoot

        list.performTouchInput { swipeUp() }
        dates.assertDoesNotExist()
        create.assertDoesNotExist()
        assertTrue(list.fetchSemanticsNode().boundsInRoot.bottom > listBounds.bottom)
        assertEquals(tabBounds, tabs.fetchSemanticsNode().boundsInRoot)

        tab("Accounts").performClick()
        ui.onNodeWithContentDescription("Search accounts").assertIsDisplayed()
        tabs.performClick()
        dates.assertDoesNotExist()
        create.assertDoesNotExist()

        list.performTouchInput { swipeDown(startY = centerY, endY = centerY + height * 0.15f, durationMillis = 400) }
        ui.onNodeWithText("Item 1").assertDoesNotExist()
        dates.assertIsDisplayed()
        create.assertIsDisplayed()
        assertEquals(listBounds, list.fetchSemanticsNode().boundsInRoot)
        assertEquals(tabBounds, tabs.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun transactionActionsStayAboveTabsAndWorkAfterProgrammaticScrolling() {
        transactions.rows = (1..30).map { transactions.groceries.copy(id = "$it", description = "Item $it") }
        show()
        val list = ui.onNode(hasScrollToIndexAction())
        val dates = ui.onNodeWithText("All dates")
        val create = ui.onNodeWithText("+ New")
        val dateBounds = dates.fetchSemanticsNode().boundsInRoot
        val createBounds = create.fetchSemanticsNode().boundsInRoot
        val listBottom = list.fetchSemanticsNode().boundsInRoot.bottom
        val tabsTop = tab("Transactions").fetchSemanticsNode().boundsInRoot.top
        assertTrue(listBottom <= dateBounds.top && dateBounds.bottom <= tabsTop)
        assertTrue(listBottom <= createBounds.top && createBounds.bottom <= tabsTop)
        assertTrue(dateBounds.right <= createBounds.left)

        list.performScrollToIndex(31)
        ui.onNodeWithText("Item 30").assertIsDisplayed()
        ui.onNodeWithText("Item 1").assertDoesNotExist()
        assertEquals(dateBounds, dates.fetchSemanticsNode().boundsInRoot)
        assertEquals(createBounds, create.fetchSemanticsNode().boundsInRoot)
        dates.performClick()
        ui.onNodeWithText("Date range").assertIsDisplayed()
        ui.onNodeWithText("Apply dates").performClick()
        ui.onNodeWithText("Item 30").assertIsDisplayed()
        create.performClick()
        ui.onNodeWithText("New transaction").assertIsDisplayed()
        back()
        ui.onNodeWithText("Item 30").assertIsDisplayed()
        tab("Overview").performClick()
        create.assertDoesNotExist()
    }

    @Test
    fun transactionsRetainScrollAcrossTabsProfileAndRecreation() {
        transactions.rows = (1..30).map { transactions.groceries.copy(id = "$it", description = "Item $it") }
        show()
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(16)
        ui.onNodeWithText("Item 16").assertIsDisplayed()
        ui.onNodeWithText("28 Dec 2026").assertIsDisplayed()
        tab("Balances").performClick()
        tab("Transactions").performClick()
        ui.onNodeWithText("Item 16").assertIsDisplayed()
        openProfile()
        ui.activityRule.scenario.recreate()
        show()
        back()
        ui.onNodeWithText("Item 16").assertIsDisplayed()
        assertEquals(listOf(DateRange()), transactions.loads)
    }

    @Test
    fun transactionsApplyCancelAndClearDatesAcrossTabSwitches() {
        transactions.rows = listOf(transactions.groceries.copy(date = LocalDate(1900, 1, 1)))
        show()
        ui.onNodeWithText("All dates").performClick()
        ui.onNodeWithText("Start date").performClick()
        ui.onNodeWithText(" 1,", substring = true).performClick()
        ui.onNodeWithText("OK").performClick()
        ui.onNodeWithText("Apply dates").performClick()
        ui.onNodeWithText("No transactions in this period.").assertIsDisplayed()
        val applied = transactions.loads.last()
        assertEquals(1, applied.start?.day)
        tab("Accounts").performClick()
        tab("Accounts").assertIsSelected()
        back()
        ui.onNodeWithText(applied.label()).performClick()
        ui.onNodeWithContentDescription("Clear start date").performClick()
        ui.onNodeWithText("Apply dates").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        ui.onNodeWithText(applied.label()).assertIsDisplayed()
        ui.onNodeWithText("Clear dates").performClick()
        ui.onNodeWithText("Weekly shopping").assertIsDisplayed()
        assertEquals(listOf(DateRange(), applied, DateRange()), transactions.loads)
    }

    @Test
    fun transactionChangesWhileOnAnotherTabReloadOnce() {
        show()
        tab("Overview").performClick()
        tab("Overview").assertIsSelected()
        ui.runOnIdle {
            transactions.rows = listOf(transactions.groceries.copy(description = "Updated groceries"))
            check(transactions.transactionChanges.tryEmit(Unit))
        }
        ui.waitForIdle()
        assertEquals(2, transactions.loads.size)
        tab("Transactions").performClick()
        ui.onNodeWithText("Updated groceries").assertIsDisplayed()
        assertEquals(2, transactions.loads.size)
    }

    @Test
    fun undoIsLocalToTransactionsAndClearedOnSignOut() {
        show()
        ui.onNodeWithContentDescription("Transaction actions").performClick()
        ui.onNodeWithText("Delete").performClick()
        ui.onNodeWithText("Delete transaction").performClick()
        ui.onNodeWithText("Undo").assertIsDisplayed()
        tab("Overview").performClick()
        ui.onNodeWithText("Undo").assertDoesNotExist()
        back()
        ui.onNodeWithText("Undo").assertIsDisplayed()
        openProfile()
        confirmSignOut()
        ui.waitUntil { transactions.transactionChanges.subscriptionCount.value == 0 }
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        ui.onNodeWithText("All dates").assertIsDisplayed()
        ui.onNodeWithText("Undo").assertDoesNotExist()
        assertEquals(3, transactions.loads.size)
    }

    @Test
    fun tabViewModelAndUiStateSurviveProfileSwitchesAndRecreation() {
        show()
        assertEquals(1, accounts.loads)
        tab("Accounts").performClick()
        ui.onNodeWithContentDescription("Search accounts").performTextReplacement("Bank")
        ui.onNodeWithText("No matching accounts.").assertIsDisplayed()
        tab("Overview").performClick()
        openProfile()
        ui.activityRule.scenario.recreate()
        show()
        ui.onNodeWithText("Profile").assertIsDisplayed()
        back()
        tab("Overview").assertIsSelected()
        tab("Accounts").performClick()
        ui.onNodeWithText("Bank").assertIsDisplayed()
        ui.onNodeWithText("No matching accounts.").assertIsDisplayed()
        assertEquals(2, accounts.accountChanges.subscriptionCount.value)
        assertEquals(1, accounts.loads)
    }

    @Test
    fun expiryClearsTabModelsAndStartsANewWorkspace() {
        show()
        tab("Accounts").performClick()
        ui.onNodeWithContentDescription("Account filters").performClick()
        ui.onFilterTab("All", 0).assertIsDisplayed()
        ui.onNodeWithText("Show 0 accounts").performClick()
        assertEquals(1, accounts.accountChanges.subscriptionCount.value)
        openProfile()
        ui.runOnIdle { session.authState.value = AuthState.SignedOut }
        ui.onNodeWithContentDescription("Sign in with Google").assertIsDisplayed()
        ui.waitUntil { accounts.accountChanges.subscriptionCount.value == 0 }
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(user) }
        tab("Transactions").assertIsSelected()
        tab("Accounts").performClick()
        ui.onNodeWithContentDescription("Account filters").performClick()
        ui.onFilterTab("All", 0).assertIsDisplayed()
        ui.onNodeWithText("Show 0 accounts").performClick()
        assertEquals(2, accounts.loads)
    }

    @Test
    fun changingTheSignedInUserDropsThePreviousWorkspace() {
        show()
        tab("Balances").performClick()
        openProfile()
        ui.runOnIdle { session.authState.value = AuthState.SignedIn(User("999", null)) }
        tab("Transactions").assertIsSelected()
        openProfile()
        ui.onNodeWithText("999").assertIsDisplayed()
        ui.onNodeWithText("Email unavailable").assertIsDisplayed()
        ui.onNodeWithText(user.googleId).assertDoesNotExist()
    }

    @Test
    fun profilePersistsAppearanceAcrossRecreation() {
        show()
        openProfile()
        ui.onNodeWithText("System").assertIsSelected()
        ui.onNodeWithText("Dark").performClick()
        ui.onNodeWithText("Dark").assertIsSelected()
        assertEquals("Dark", preferences.getString("theme", null))
        ui.activityRule.scenario.recreate()
        show()
        ui.onNodeWithText("Dark").assertIsSelected()
        ui.onNodeWithText("Light").performClick()
        ui.onNodeWithText("Light").assertIsSelected()
        ui.onNodeWithText("System").performClick()
        ui.onNodeWithText("System").assertIsSelected()
    }

    @Test
    fun cancellingThenFailingAndRetryingLogout() {
        show()
        openProfile()
        ui.onNodeWithText("Sign out").performClick()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(0, session.logouts)
        session.failLogout = true
        confirmSignOut()
        ui.onNodeWithText("Check your internet connection and try again.").assertIsDisplayed()
        session.failLogout = false
        confirmSignOut()
        ui.onNodeWithContentDescription("Sign in with Google").assertIsDisplayed()
        assertEquals(2, session.logouts)
    }
}

internal class TestSession(user: User) : AuthRepository, GoogleSignInRepository {
    override val authState = MutableStateFlow<AuthState>(AuthState.SignedIn(user))
    var logouts = 0
    var failLogout = false

    override suspend fun restoreSession() = error("Already authenticated")
    override suspend fun signIn(idToken: String) = error("Unexpected sign-in")
    override suspend fun logout(): RepositoryResult<Unit, Nothing> {
        logouts++
        if (failLogout) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        authState.value = AuthState.SignedOut
        return RepositoryResult.Success(Unit)
    }
}
