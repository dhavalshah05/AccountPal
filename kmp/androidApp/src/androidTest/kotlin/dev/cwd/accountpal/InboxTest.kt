package dev.cwd.accountpal

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.*
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.inbox.takeSharedText
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class InboxTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val session = TestSession(User("owner", "test@example.com"))
    private val accounts = TestAccounts().apply {
        rows = listOf(
            Account("bank", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY),
            Account("food", "Food", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
        )
    }
    private val transactions = TestTransactions(accounts.rows)
    private val inbox = TestInbox()
    private val shared = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val draft = ExpenseDraft("one", LocalDate(2026, 12, 1), 12550, "Card", "Cafe", "bank", "food",
        ExpenseDraftStatus.READY_FOR_REVIEW, true)

    private fun show() {
        ui.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, session) {} }
                activity.AccountPalApp(auth, { error("Unexpected login") }, accounts, transactions, TestReports(), inbox, { inbox }, shared)
            }
        }
        ui.waitForIdle()
    }

    private fun tab(label: String) = ui.onNodeWithContentDescription(label)
    private fun text(label: String) = ui.onNodeWithText(label)

    @Test
    fun pendingAndMappingFiltersFollowTheActiveList() {
        val drafts = (1..50).map { draft.copy(id = "alert$it", merchant = "Cafe $it") }
        val merchants = (1..50).map { AccountMapping("m$it", MappingType.MERCHANT, "Store $it", "food") }
        inbox.contents = InboxContents(drafts, merchants + AccountMapping("source", MappingType.SOURCE, "Card", "bank"))
        show()
        tab("Inbox").performClick()
        ui.checkBottomControls(tab("Inbox"), text("Pending"), text("Mappings"))
        text("Cafe 1").assertDoesNotExist()
        text("Mappings").performClick()
        ui.checkBottomControls(tab("Inbox"), text("Pending"), text("Mappings"), text("Debit"), text("Credit")) {
            tab("Transactions").performClick()
            tab("Inbox").performClick()
        }
        text("Credit").performClick()
        text("Card").assertIsDisplayed()
        ui.onFilterTab("Credit", 1).assertIsSelected()
        text("Pending").performClick()
        text("Cafe 1").assertDoesNotExist()
        text("Mappings").performClick()
        text("Card").assertIsDisplayed()
    }

    @Test
    fun reviewShowsDraftBeforeRevealingAccountMappings() {
        inbox.contents = InboxContents(listOf(draft.copy(possibleDuplicate = false)), emptyList())
        show()
        tab("Inbox").performClick()
        ui.withPausedClock {
            text("Review").performClick()
            ui.mainClock.advanceTimeBy(112)
            text("125.50").assertIsDisplayed()
            text("1 Dec 2026").assertIsDisplayed()
            text("Credit account").assertIsNotEnabled()
            text("Card → Bank").assertDoesNotExist()
            text("Cafe → Food").assertDoesNotExist()
            text("Approve expense").assertIsNotEnabled()
            ui.mainClock.advanceTimeBy(320)
            text("Credit account").assertIsEnabled()
            text("Card → Bank").assertExists()
            text("Cafe → Food").assertExists()
            text("Approve expense").assertIsEnabled()
        }
    }

    @Test
    fun wholeRupeesStayCompactInInboxAndReview() {
        inbox.contents = InboxContents(listOf(draft.copy(amountInPaisa = 1500000)), emptyList())
        show()
        tab("Inbox").performClick()
        text("₹15,000").assertIsDisplayed()
        text("Review").performClick()
        text("15000").assertIsDisplayed()
        text("Approve expense").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun reviewRequiresConfirmationAndReturnsToPending() {
        inbox.contents = InboxContents(listOf(draft), emptyList())
        show()
        tab("Inbox").performClick()
        text("Review").performClick()
        text("Review expense").assertIsDisplayed()
        text("Approve expense").performScrollTo().assertIsNotEnabled()
        text("Remember choices").assertIsOn().performClick()
        text("This is a separate expense").performScrollTo().performClick()
        text("Approve expense").performScrollTo().performClick()
        text("All caught up").assertIsDisplayed()
        assertEquals(12550L, inbox.approved?.entry?.amountInPaisa)
        assertEquals(false, inbox.approved?.remember)
        assertEquals(true, inbox.approved?.confirmDuplicate)
    }

    @Test
    fun shareOpensInboxButDoesNotInterruptAFormAndIgnoreNeedsConfirmation() {
        inbox.contents = InboxContents(listOf(draft.copy(amountInPaisa = null)), emptyList())
        show()
        text("+ New").performClick()
        ui.runOnIdle { shared.tryEmit("owner") }
        text("New transaction").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.runOnIdle { shared.tryEmit("owner") }
        text("Enter the amount during review.").assertIsDisplayed()
        text("Ignore").performClick()
        text("Cancel").performClick()
        text("Ignore").performClick()
        ui.onNode(hasText("Ignore") and hasAnyAncestor(isDialog())).performClick()
        text("All caught up").assertIsDisplayed()
    }

    @Test
    fun mappingsFilterAccountsAndConfirmForget() {
        inbox.contents = InboxContents(emptyList(), listOf(
            AccountMapping("1", MappingType.MERCHANT, "CAFE", "old"),
            AccountMapping("2", MappingType.SOURCE, "CARD", "bank"),
        ))
        show()
        tab("Inbox").performClick()
        text("Mappings").performClick()
        text("Choose an account").performClick()
        text("Bank").assertDoesNotExist()
        text("Find an account").assertIsDisplayed().assertIsNotFocused()
        text("Food").performClick()
        text("Food").assertIsDisplayed()
        text("Credit").performClick()
        text("CARD").assertIsDisplayed()
        text("Forget").performClick()
        ui.onNode(hasText("Forget") and hasAnyAncestor(isDialog())).performClick()
        text("No saved mappings for this side.").assertIsDisplayed()
        assertEquals("food", inbox.contents.mappings.single().accountId)
    }

    @Test
    fun acceptsOnlyNonBlankTextSharesOnce() {
        val intent = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "Payment")
        intent.type = "image/png"
        assertNull(intent.takeSharedText())
        intent.type = "text/plain"
        assertEquals("Payment", intent.takeSharedText())
        assertNull(intent.takeSharedText())
        assertNull(intent.putExtra(Intent.EXTRA_TEXT, "  ").takeSharedText())
    }
}
