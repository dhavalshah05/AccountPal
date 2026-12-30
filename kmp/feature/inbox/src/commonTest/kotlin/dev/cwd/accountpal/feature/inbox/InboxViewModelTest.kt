package dev.cwd.accountpal.feature.inbox

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.*
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.feature.testing.*
import kotlin.test.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.*
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest {
    private val inbox = TestInboxRepository()
    private val pending = TestPendingAlerts()
    private val draft = ExpenseDraft("one", LocalDate(2026, 1, 1), null, null, null, null, null,
        ExpenseDraftStatus.PROCESSING, false)
    private val merchant = AccountMapping("m", MappingType.MERCHANT, "Cafe", "missing")
    private val bank = Account("bank", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)
    private val food = Account("food", "Food", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val accounts = object : AccountsRepository {
        override val accountChanges = MutableSharedFlow<Unit>()
        override suspend fun getAccounts() = RepositoryResult.Success(listOf(bank, food))
        override suspend fun createAccount(account: CreateAccount): Nothing = error("Unexpected creation")
        override suspend fun updateAccount(accountId: String, changes: UpdateAccount): Nothing = error("Unexpected edit")
    }
    private lateinit var model: InboxViewModel
    private val state get() = model.state.value

    private fun scenario(test: suspend TestScope.() -> Unit) = runTest {
        val store = ViewModelStore()
        model = store.getOrCreate { InboxViewModel(inbox, accounts, pending, StandardTestDispatcher(testScheduler)) }
        try {
            model.setVisible(true)
            runCurrent()
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun onlyPollsWhileVisibleAndProcessingAndBacksOffAfterFailure() = scenario {
        inbox.data = InboxContents(listOf(draft), emptyList())
        inbox.inboxChanges.emit(Unit)
        runCurrent()
        assertEquals(2, inbox.loads)
        inbox.offline = true
        advanceTimeBy(4000)
        runCurrent()
        assertEquals(3, inbox.loads)
        assertEquals(CommonError.NETWORK_UNAVAILABLE, state.error)
        assertEquals(listOf(draft), state.drafts)
        advanceTimeBy(14999)
        assertEquals(3, inbox.loads)
        inbox.offline = false
        advanceTimeBy(1)
        runCurrent()
        assertEquals(4, inbox.loads)
        model.setVisible(false)
        advanceTimeBy(20000)
        assertEquals(4, inbox.loads)
        inbox.data = InboxContents(listOf(draft.copy(status = ExpenseDraftStatus.READY_FOR_REVIEW)), emptyList())
        model.setVisible(true)
        advanceTimeBy(20000)
        assertEquals(5, inbox.loads)
        assertFalse(state.processing)
        assertNull(state.error)
    }

    @Test
    fun deviceQueueAndServerRowsAreIndependent() = scenario {
        assertTrue(state.caughtUp)
        pending.pendingCount.value = 2
        pending.notice.value = UploadNotice.ALREADY_RECEIVED
        runCurrent()
        assertFalse(state.caughtUp)
        assertTrue(state.drafts.isEmpty())
        assertEquals(2, state.pendingUploadCount)
        assertEquals(UploadNotice.ALREADY_RECEIVED, state.notice)
        model.dismissNotice()
        pending.pendingCount.value = 0
        runCurrent()
        assertTrue(state.caughtUp)
        assertNull(state.notice)
    }

    @Test
    fun retriesOnlyFailedDraftsAndGuardsConfirmedActions() = scenario {
        val retrying = draft.copy(status = ExpenseDraftStatus.RETRYING)
        inbox.data = InboxContents(listOf(retrying), emptyList())
        model.refresh()
        runCurrent()
        model.retryExtraction(draft)
        model.requestIgnore(retrying)
        model.cancelConfirmation()
        assertTrue(inbox.writes.isEmpty())
        model.retryExtraction(retrying)
        runCurrent()
        inbox.gate = CompletableDeferred()
        model.requestIgnore(retrying)
        model.confirm()
        model.confirm()
        model.retryExtraction(retrying)
        runCurrent()
        assertFalse(state.actionsEnabled)
        assertEquals(listOf("retry one", "ignore one"), inbox.writes)
        inbox.gate?.complete(Unit)
        runCurrent()
        assertTrue(state.actionsEnabled)
    }

    @Test
    fun mappingEligibilityAndServerErrorsSurviveRefresh() = scenario {
        inbox.data = InboxContents(emptyList(), listOf(merchant))
        accounts.accountChanges.emit(Unit)
        runCurrent()
        model.selectSection(InboxSection.MAPPINGS)
        assertEquals(listOf(food), state.eligibleAccounts)
        model.changeMapping(merchant, "bank")
        model.changeMapping(merchant, "food")
        runCurrent()
        assertEquals(listOf("change m food"), inbox.writes)
        inbox.error = InboxError.MAPPING_UNAVAILABLE
        model.requestForget(merchant)
        model.confirm()
        runCurrent()
        assertEquals(InboxError.MAPPING_UNAVAILABLE, state.actionError)
        model.selectSide(MappingType.SOURCE)
        assertTrue(state.visibleMappings.isEmpty())
        assertEquals(listOf(bank), state.eligibleAccounts)
        model.setVisible(false)
        model.setVisible(true)
        runCurrent()
        assertEquals(InboxSection.MAPPINGS, state.selectedSection)
        assertEquals(MappingType.SOURCE, state.selectedMappingSide)
    }
}
