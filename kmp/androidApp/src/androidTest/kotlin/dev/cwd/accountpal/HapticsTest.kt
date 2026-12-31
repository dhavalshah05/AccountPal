package dev.cwd.accountpal

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.*
import dev.cwd.accountpal.api.auth.*
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.ui.auth.GoogleResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HapticsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("owner", "test@example.test")
    private val session = TestSession(user)
    private val accounts = TestAccounts().apply {
        rows = listOf(
            Account("bank", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY),
            Account("food", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
        )
    }
    private val transactions = TestTransactions(accounts.rows)
    private val inbox = TestInbox()
    private val reports = TestReports()
    private val shares = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val events = mutableListOf<HapticFeedbackType>()
    private val recorder = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events.add(hapticFeedbackType)
        }
    }
    private val tick = HapticFeedbackType.SegmentTick
    private val success = HapticFeedbackType.Confirm
    private val reject = HapticFeedbackType.Reject
    private val preferences get() = ui.activity.getSharedPreferences("haptics", Context.MODE_PRIVATE)
    private var previous: Boolean? = null

    @Before
    fun useDefault() {
        if (preferences.contains("enabled")) previous = preferences.getBoolean("enabled", true)
        preferences.edit().remove("enabled").commit()
    }

    @After
    fun restore() {
        val editor = preferences.edit().remove("enabled")
        previous?.let { editor.putBoolean("enabled", it) }
        editor.commit()
    }

    private fun show(
        google: GoogleSignInRepository = session,
        token: () -> GoogleResult = { error("Unexpected login") },
    ) {
        ui.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, google) {} }
                CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                    activity.AccountPalApp(auth, token, accounts, transactions, reports, inbox, { inbox }, shares)
                }
            }
        }
        ui.waitForIdle()
    }

    private fun expect(expected: List<HapticFeedbackType> = emptyList()) {
        ui.runOnIdle {
            assertEquals(expected, events)
            events.clear()
        }
    }

    private fun text(label: String) = ui.onNodeWithText(label)
    private fun tap(label: String) = ui.onNode(hasText(label) and hasClickAction()).performClick()
    private fun field(label: String) = text(label).performScrollTo()
    private fun icon(label: String) = ui.onNodeWithContentDescription(label).performClick()
    private fun confirm(label: String) = ui.onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()

    @Test
    fun preferenceDefaultsOnPersistsAndStopsFeedbackImmediately() {
        show()
        icon("Transactions")
        expect()
        icon("Accounts")
        icon("Accounts")
        icon("Account filters")
        ui.onFilterTab("Enabled", 2).performClick()
        tap("Show 2 accounts")
        icon("Account filters")
        ui.onFilterTab("Enabled", 2).performClick()
        tap("Show 2 accounts")
        expect(listOf(tick, tick))
        icon("Open profile")
        field("Haptic feedback").assertIsOn().performClick()
        field("Haptic feedback").assertIsOff()
        icon("Back")
        icon("Overview")
        expect()
        ui.activityRule.scenario.recreate()
        show()
        icon("Open profile")
        field("Haptic feedback").assertIsOff().performClick()
        expect(listOf(HapticFeedbackType.ToggleOn))
        icon("Back")
        icon("Inbox")
        expect(listOf(tick))
    }

    @Test
    fun overviewPeriodFeedbackOnlyFiresWhenTheRangeChanges() {
        show()
        icon("Overview")
        expect(listOf(tick))
        tap("This month")
        tap("Custom")
        tap("Apply dates")
        expect()
        tap("Lifetime")
        tap("Lifetime")
        expect(listOf(tick))
        tap("This month")
        expect(listOf(tick))
    }

    @Test
    fun invalidAttemptsRejectOnceEachAndSuccessfulSaveWaitsForServer() {
        show()
        tap("+ New")
        expect(listOf(tick))
        field("Save transaction").performClick()
        expect(listOf(reject))
        field("Save transaction").performClick()
        expect(listOf(reject))
        field("Amount").performTextReplacement("15")
        field("Credit account").performClick()
        tap("HDFC Bank")
        field("Credit account").performClick()
        confirm("HDFC Bank")
        field("Debit account").performClick()
        tap("Groceries")
        expect(listOf(tick, tick))
        val gate = CompletableDeferred<Unit>()
        transactions.saveGate = gate
        field("Save transaction").performClick()
        expect()
        ui.runOnIdle { gate.complete(Unit) }
        text("Transaction saved").assertIsDisplayed()
        expect(listOf(success))
        ui.activityRule.scenario.recreate()
        show()
        expect()
    }

    @Test
    fun accountTypeConfirmationAndCancellationAreSilent() {
        show()
        icon("Accounts")
        icon("Edit HDFC Bank")
        field("Account type").performClick()
        tap("Liability")
        field("Enabled").performClick()
        expect(listOf(tick, tick, HapticFeedbackType.ToggleOff))
        field("Save account").performClick()
        tap("Cancel")
        field("Save account").performClick()
        expect()
        tap("Confirm change")
        expect(listOf(success))
    }

    private fun delete() {
        icon("Transaction actions")
        tap("Delete")
        tap("Delete transaction")
    }

    @Test
    fun deletionAndUndoDistinguishFailuresRetriesAndDismissal() {
        show()
        transactions.offline = true
        delete()
        expect(listOf(reject))
        transactions.offline = false
        delete()
        expect(listOf(success))
        transactions.offline = true
        tap("Undo")
        expect(listOf(reject))
        transactions.offline = false
        tap("Undo")
        expect(listOf(success))
        delete()
        icon("Dismiss undo")
        expect(listOf(success))
    }

    @Test
    fun approvalAndShareEachConfirmOnceAndBackgroundEventsStaySilent() {
        val draft = ExpenseDraft("one", LocalDate(2026, 12, 1), 12550, "Card", "Cafe", "bank", "food",
            ExpenseDraftStatus.READY_FOR_REVIEW, true)
        inbox.contents = InboxContents(listOf(draft), emptyList())
        show()
        ui.runOnIdle { shares.tryEmit("other") }
        expect()
        ui.runOnIdle { shares.tryEmit(user.googleId) }
        tap("Review")
        expect(listOf(success))
        field("Remember choices").performClick()
        field("This is a separate expense").performClick()
        field("Approve expense").performClick()
        text("All caught up").assertIsDisplayed()
        expect(listOf(HapticFeedbackType.ToggleOff, HapticFeedbackType.ToggleOn, success))
        ui.runOnIdle { transactions.transactionChanges.tryEmit(Unit) }
        expect()
    }

    @Test
    fun ignoringAnAlertConfirmsOnlyAfterAcceptingTheDialog() {
        val draft = ExpenseDraft("one", LocalDate(2026, 12, 1), 12550, "Card", "Cafe", "bank", "food",
            ExpenseDraftStatus.READY_FOR_REVIEW, false)
        inbox.contents = InboxContents(listOf(draft), emptyList())
        show()
        icon("Inbox")
        tap("Ignore")
        tap("Cancel")
        expect(listOf(tick))
        tap("Ignore")
        confirm("Ignore")
        text("All caught up").assertIsDisplayed()
        expect(listOf(success))
    }

    @Test
    fun mappingWritesGiveOneConfirmationAndReselectionIsSilent() {
        inbox.contents = InboxContents(emptyList(), listOf(AccountMapping("1", MappingType.MERCHANT, "CAFE", "old")))
        show()
        icon("Inbox")
        tap("Mappings")
        tap("Choose an account")
        tap("Groceries")
        expect(listOf(tick, tick, success))
        tap("Groceries")
        confirm("Groceries")
        expect()
        tap("Forget")
        confirm("Forget")
        expect(listOf(success))
    }

    @Test
    fun pullToRefreshTicksOnceAndOrdinaryReloadsAreSilent() {
        show()
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
        expect(listOf(HapticFeedbackType.GestureThresholdActivate))
        ui.runOnIdle { transactions.transactionChanges.tryEmit(Unit) }
        expect()
    }

    @Test
    fun onlyAnExplicitSuccessfulGoogleLoginConfirms() {
        session.authState.value = AuthState.SignedOut
        var result: GoogleResult = GoogleResult.Cancelled
        val google = object : GoogleSignInRepository {
            override suspend fun signIn(idToken: String): RepositoryResult<Unit, GoogleSignInError> {
                session.authState.value = AuthState.SignedIn(user)
                return RepositoryResult.Success(Unit)
            }
        }
        show(google) { result }
        icon("Sign in with Google")
        expect()
        result = GoogleResult.Token("test")
        icon("Sign in with Google")
        text("Weekly shopping").assertIsDisplayed()
        expect(listOf(success))
    }
}
