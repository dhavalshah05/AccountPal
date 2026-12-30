package dev.cwd.accountpal.feature.transactions.form

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.testing.TestInboxRepository
import dev.cwd.accountpal.feature.testing.getOrCreate
import dev.cwd.accountpal.feature.transactions.listing.TestTransactionsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormViewModelTest {
    private val today = LocalDate(2026, 12, 12)
    private val yesterday = LocalDate(2026, 12, 11)
    private val bank = Account("1", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val food = Account("2", "Food", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val salary = Account("3", "Salary", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY)
    private val wallet = Account("4", "Wallet", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
    private val accounts = listOf(bank, food, salary, wallet)
    private val accountsRepository = TestAccountsRepository { RepositoryResult.Success(accounts) }
    private val transactionsRepository = TestTransactionsRepository()
    private val store = ViewModelStore()
    private val inbox = TestInboxRepository()
    private val draft = ExpenseDraft("draft", today, 12550L, "Card", "Cafe", bank.id, food.id,
        ExpenseDraftStatus.READY_FOR_REVIEW, false)
    private lateinit var viewModel: TransactionFormViewModel
    private val state get() = viewModel.state.value

    private val original = Transaction("tx", yesterday, 125000L, bank.id, bank.name, food.id, food.name, "Lunch")
    private val editMode = TransactionFormMode.Edit(original)

    private fun runViewModelTest(
        mode: TransactionFormMode = TransactionFormMode.Create(today),
        test: suspend TestScope.() -> Unit,
    ) = runTest {
        viewModel = store.getOrCreate {
            TransactionFormViewModel(
                mode, accountsRepository, transactionsRepository, StandardTestDispatcher(testScheduler), inbox,
            )
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    private fun fillForm() {
        viewModel.onAmountChanged("1250.50")
        viewModel.onDateChanged(yesterday)
        viewModel.onCreditAccountSelected(bank.id)
        viewModel.onDebitAccountSelected(food.id)
        viewModel.onDescriptionChanged("  Lunch  ")
    }

    @Test
    fun loadsOnceWithoutObservingAccountChanges() = runViewModelTest {
        assertEquals(TransactionFormScreenState(TransactionFormMode.Create(today)), state)
        assertEquals(today, state.data.date)
        assertFalse(state.isEditingExistingTransaction)
        assertFalse(state.isDirty)
        assertFalse(state.canSave)
        runCurrent()
        assertEquals(listOf(bank, salary), state.creditAccounts)
        assertEquals(listOf(bank, food), state.debitAccounts)
        assertTrue(state.canSave)
        assertFalse(state.isDirty)
        assertEquals(0, accountsRepository.accountChanges.subscriptionCount.value)

        accountsRepository.load = { RepositoryResult.Success(emptyList()) }
        accountsRepository.accountChanges.emit(Unit)
        viewModel.retryAccounts()
        runCurrent()
        assertEquals(1, accountsRepository.loadCount)
        assertEquals(TransactionAccountsState.Loaded(accounts), state.accounts)
    }

    @Test
    fun loadFailureAndRetryPreserveEditsAndPreventPrematureSaves() = runViewModelTest {
        accountsRepository.load = { RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE) }
        fillForm()
        viewModel.save()
        runCurrent()
        assertEquals(TransactionAccountsState.Error(CommonError.NETWORK_UNAVAILABLE), state.accounts)
        assertFalse(state.canSave)
        assertNull(state.data.creditAccountId)
        assertNull(state.data.debitAccountId)
        viewModel.save()

        accountsRepository.load = { RepositoryResult.Success(accounts) }
        viewModel.retryAccounts()
        viewModel.retryAccounts()
        assertEquals(TransactionAccountsState.Loading, state.accounts)
        viewModel.onDescriptionChanged("Updated while loading")
        runCurrent()
        assertEquals(2, accountsRepository.loadCount)
        assertTrue(state.canSave)
        assertEquals("1250.50", state.data.amount)
        assertEquals(yesterday, state.data.date)
        assertEquals("Updated while loading", state.data.description)
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun noEligibleAccountsOnEitherSidePreventsSubmission() = runViewModelTest {
        accountsRepository.load = { RepositoryResult.Success(emptyList()) }
        runCurrent()
        viewModel.save()
        runCurrent()
        assertTrue(state.creditAccounts.isEmpty())
        assertTrue(state.debitAccounts.isEmpty())
        assertFalse(state.canSave)
        assertFalse(state.copy(accounts = TransactionAccountsState.Loaded(listOf(food))).canSave)
        assertFalse(state.copy(accounts = TransactionAccountsState.Loaded(listOf(salary))).canSave)
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun ignoresUnknownDisabledAndWrongSideSelections() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        viewModel.onCreditAccountSelected(food.id)
        viewModel.onDebitAccountSelected(salary.id)
        viewModel.onCreditAccountSelected(wallet.id)
        viewModel.onDebitAccountSelected(wallet.id)
        viewModel.onCreditAccountSelected("missing")
        viewModel.onDebitAccountSelected("missing")
        assertEquals(draft, state)
        assertEquals(bank, state.selectedCreditAccount)
        assertEquals(food, state.selectedDebitAccount)
    }

    @Test
    fun reportsAllMissingFieldsAndClearsOnlyTheCorrectedErrors() = runViewModelTest {
        runCurrent()
        viewModel.onDateChanged(null)
        viewModel.save()
        assertEquals(TransactionError.INVALID_AMOUNT, state.errors.amount)
        assertTrue(state.errors.dateRequired)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.errors.creditAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.errors.debitAccount)

        viewModel.onAmountChanged("10.")
        assertEquals("10.", state.data.amount)
        assertNull(state.errors.amount)
        assertTrue(state.errors.dateRequired)
        viewModel.onDateChanged(today)
        assertFalse(state.errors.dateRequired)
        viewModel.onCreditAccountSelected(salary.id)
        assertNull(state.errors.creditAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.errors.debitAccount)
        viewModel.onDebitAccountSelected(bank.id)
        assertNull(state.errors.debitAccount)
        runCurrent()
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun rejectsInvalidAmountsWithoutRoundingOrSaving() = runViewModelTest {
        runCurrent()
        fillForm()
        for (amount in listOf("", ".", "0", "-1", "1.001", "abc", "92233720368547758.08")) {
            viewModel.onAmountChanged(amount)
            viewModel.save()
            assertEquals(TransactionError.INVALID_AMOUNT, state.errors.amount, amount)
            assertEquals(amount, state.data.amount)
        }
        runCurrent()
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun allowsOneDualUseAccountAndAnEmptyDescription() = runViewModelTest {
        runCurrent()
        transactionsRepository.create = { RepositoryResult.Success(Unit) }
        viewModel.onAmountChanged(".05")
        viewModel.onCreditAccountSelected(bank.id)
        viewModel.onDebitAccountSelected(bank.id)
        viewModel.save()
        runCurrent()
        assertEquals(TransactionInput(today, 5L, bank.id, bank.id), transactionsRepository.submissions.single())
        assertEquals(TransactionFormStatus.SAVED, state.status)
    }

    @Test
    fun locksFormWhileSavingAndSubmitsOnlyOnce() = runViewModelTest {
        val response = CompletableDeferred<Unit>()
        transactionsRepository.create = { RepositoryResult.Success(response.await()) }
        runCurrent()
        fillForm()
        val draft = state
        viewModel.save()
        viewModel.save()
        runCurrent()
        viewModel.onDateChanged(today)
        viewModel.onAmountChanged("1")
        viewModel.onCreditAccountSelected(salary.id)
        viewModel.onDebitAccountSelected(bank.id)
        viewModel.onDescriptionChanged("changed")
        viewModel.requestClose()
        viewModel.discardChanges()
        assertEquals(draft.copy(status = TransactionFormStatus.SAVING), state)
        assertFalse(state.canSave)

        response.complete(Unit)
        runCurrent()
        viewModel.save()
        viewModel.requestClose()
        runCurrent()
        assertEquals(TransactionFormStatus.SAVED, state.status)
        assertEquals(
            TransactionInput(yesterday, 125050L, bank.id, food.id, "  Lunch  "),
            transactionsRepository.submissions.single(),
        )
        assertEquals(1, accountsRepository.loadCount)
    }

    @Test
    fun commonFailurePreservesDraftForRetryWithoutReloadingAccounts() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        transactionsRepository.create = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(submissionError = CommonError.TIMEOUT), state)

        transactionsRepository.create = { RepositoryResult.Success(Unit) }
        viewModel.save()
        assertNull(state.submissionError)
        runCurrent()
        assertEquals(TransactionFormStatus.SAVED, state.status)
        assertEquals(2, transactionsRepository.submissions.size)
        assertEquals(1, accountsRepository.loadCount)
    }

    @Test
    fun invalidAmountFromRepositoryRequiresCorrectionWithoutReloadingAccounts() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        transactionsRepository.create = { RepositoryResult.Failure(TransactionError.INVALID_AMOUNT) }
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(errors = TransactionFormErrors(amount = TransactionError.INVALID_AMOUNT)), state)
        viewModel.onAmountChanged("50")
        assertNull(state.errors.amount)
        assertEquals(1, accountsRepository.loadCount)
    }

    @Test
    fun rejectedCreditReloadsAccountsAndKeepsTheRestOfTheDraft() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        transactionsRepository.create = { RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT) }
        accountsRepository.load = { RepositoryResult.Success(listOf(food, salary)) }
        viewModel.save()
        runCurrent()
        assertEquals(2, accountsRepository.loadCount)
        assertEquals(
            draft.copy(
                accounts = TransactionAccountsState.Loaded(listOf(food, salary)),
                data = draft.data.copy(creditAccountId = null),
                errors = TransactionFormErrors(creditAccount = TransactionError.INVALID_CREDIT_ACCOUNT),
            ),
            state,
        )
        viewModel.onCreditAccountSelected(salary.id)
        assertNull(state.errors.creditAccount)
        transactionsRepository.create = { RepositoryResult.Success(Unit) }
        viewModel.save()
        runCurrent()
        assertEquals(salary.id, transactionsRepository.submissions.last().creditAccountId)
        assertEquals(TransactionFormStatus.SAVED, state.status)
    }

    @Test
    fun rejectedDebitRequiresReselectionEvenIfAccountIsStillListedAfterRetry() = runViewModelTest {
        runCurrent()
        fillForm()
        transactionsRepository.create = { RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT) }
        accountsRepository.load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.save()
        runCurrent()
        assertEquals(TransactionAccountsState.Error(CommonError.TIMEOUT), state.accounts)
        assertFalse(state.canSave)
        assertEquals(bank.id, state.data.creditAccountId)
        assertNull(state.data.debitAccountId)

        accountsRepository.load = { RepositoryResult.Success(accounts) }
        viewModel.retryAccounts()
        runCurrent()
        assertEquals(3, accountsRepository.loadCount)
        assertEquals(bank, state.selectedCreditAccount)
        assertNull(state.selectedDebitAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.errors.debitAccount)
        viewModel.onDebitAccountSelected(food.id)
        assertNull(state.errors.debitAccount)
    }

    @Test
    fun reloadAlsoClearsAnOppositeSelectionThatIsNoLongerEligible() = runViewModelTest {
        runCurrent()
        fillForm()
        transactionsRepository.create = { RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT) }
        accountsRepository.load = { RepositoryResult.Success(listOf(bank.copy(enabled = false), food, salary)) }
        viewModel.save()
        runCurrent()
        assertNull(state.data.creditAccountId)
        assertNull(state.data.debitAccountId)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.errors.creditAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.errors.debitAccount)
    }

    @Test
    fun revertingAllFieldsClosesWithoutConfirmation() = runViewModelTest {
        runCurrent()
        fillForm()
        viewModel.onAmountChanged("")
        viewModel.onDescriptionChanged("")
        viewModel.onCreditAccountSelected(null)
        viewModel.onDebitAccountSelected(null)
        assertTrue(state.isDirty)
        viewModel.onDateChanged(today)
        assertFalse(state.isDirty)
        viewModel.requestClose()
        assertEquals(TransactionFormStatus.DISCARDED, state.status)
    }

    @Test
    fun dirtyFormRequiresConfirmationAndCanResumeOrDiscard() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        viewModel.requestClose()
        assertEquals(TransactionFormStatus.CONFIRM_DISCARD, state.status)
        viewModel.save()
        viewModel.onAmountChanged("1")
        viewModel.keepEditing()
        assertEquals(draft, state)
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.save()
        runCurrent()
        assertEquals(TransactionFormStatus.DISCARDED, state.status)
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun clearingStoreCancelsAccountLoading() = runViewModelTest {
        var cancelled = false
        accountsRepository.load = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        store.clear()
        runCurrent()
        assertTrue(cancelled)
    }

    @Test
    fun clearingStoreCancelsSavingAndPreventsFurtherActions() = runViewModelTest {
        var cancelled = false
        transactionsRepository.create = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        fillForm()
        viewModel.save()
        runCurrent()
        store.clear()
        viewModel.save()
        runCurrent()
        assertTrue(cancelled)
        assertEquals(1, transactionsRepository.submissions.size)
    }

    @Test
    fun editPrefillsAllFieldsAndSkipsAnUnchangedSave() = runViewModelTest(editMode) {
        assertTrue(state.isEditingExistingTransaction)
        assertEquals(TransactionFormData("1250.00", yesterday, bank.id, food.id, "Lunch"), state.data)
        assertEquals(state.initialData, state.data)
        runCurrent()
        assertEquals(bank, state.selectedCreditAccount)
        assertEquals(food, state.selectedDebitAccount)
        assertFalse(state.isDirty)
        assertFalse(state.canSave)
        viewModel.save()
        runCurrent()
        assertEquals(1, accountsRepository.loadCount)
        assertEquals(0, accountsRepository.accountChanges.subscriptionCount.value)
        assertTrue(transactionsRepository.loads.isEmpty())
        assertTrue(transactionsRepository.updates.isEmpty())
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun editComparesPaisaAndTrimmedDescriptionsButKeepsTypedText() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onDescriptionChanged("  Lunch  ")
        for (amount in listOf("1250", "1250.", "1250.0", "01250.00")) {
            viewModel.onAmountChanged(amount)
            assertEquals(amount, state.data.amount)
            assertFalse(state.isDirty)
            assertFalse(state.canSave)
        }
        viewModel.onAmountChanged("1250.01")
        assertTrue(state.canSave)
        viewModel.onAmountChanged("1250.00")
        viewModel.requestClose()
        assertEquals(TransactionFormStatus.DISCARDED, state.status)
    }

    @Test
    fun editKeepsFullPaisaPrecisionBeyondJavaScriptNumberRange() =
        runViewModelTest(TransactionFormMode.Edit(original.copy(amountInPaisa = Long.MAX_VALUE))) {
            runCurrent()
            assertEquals("92233720368547758.07", state.data.amount)
            viewModel.onAmountChanged("92233720368547758.06")
            assertTrue(state.isDirty)
            transactionsRepository.update = { _, _ -> RepositoryResult.Success(Unit) }
            viewModel.save()
            runCurrent()
            val (snapshot, input) = transactionsRepository.updates.single()
            assertEquals(Long.MAX_VALUE, snapshot.amountInPaisa)
            assertEquals(Long.MAX_VALUE - 1, input.amountInPaisa)
        }

    @Test
    fun editTracksEachFieldAndReturnsToCleanAfterReverting() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onDateChanged(today)
        assertTrue(state.canSave)
        viewModel.onDateChanged(yesterday)
        assertFalse(state.canSave)
        viewModel.onCreditAccountSelected(salary.id)
        assertTrue(state.canSave)
        viewModel.onCreditAccountSelected(bank.id)
        assertFalse(state.canSave)
        viewModel.onDebitAccountSelected(bank.id)
        assertTrue(state.canSave)
        viewModel.onDebitAccountSelected(food.id)
        assertFalse(state.canSave)
        viewModel.onDescriptionChanged("Dinner")
        assertTrue(state.canSave)
        viewModel.onDescriptionChanged("Lunch")
        assertFalse(state.isDirty)
    }

    @Test
    fun disabledOriginalAccountsRemainSelectableOnlyOnTheirOwnSide() = runViewModelTest(editMode) {
        val oldBank = bank.copy(enabled = false)
        val oldFood = food.copy(enabled = false)
        accountsRepository.load = { RepositoryResult.Success(listOf(oldBank, oldFood, salary, wallet)) }
        runCurrent()
        assertEquals(listOf(oldBank, salary), state.creditAccounts)
        assertEquals(listOf(oldFood), state.debitAccounts)
        assertFalse(state.isDirty)

        viewModel.onCreditAccountSelected(salary.id)
        viewModel.onDebitAccountSelected(bank.id)
        assertEquals(oldFood, state.selectedDebitAccount)
        viewModel.onCreditAccountSelected(oldBank.id)
        assertEquals(oldBank, state.selectedCreditAccount)
        assertFalse(state.isDirty)

        viewModel.onDescriptionChanged("Team lunch")
        transactionsRepository.update = { _, _ -> RepositoryResult.Success(Unit) }
        viewModel.save()
        runCurrent()
        assertEquals(TransactionFormStatus.SAVED, state.status)
        val changes = transactionsRepository.updates.single().second
        assertEquals(bank.id, changes.creditAccountId)
        assertEquals(food.id, changes.debitAccountId)
    }

    @Test
    fun originalSelectionsSurviveChangedAccountUsageAndLoadRetry() = runViewModelTest(editMode) {
        accountsRepository.load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        runCurrent()
        viewModel.onAmountChanged("50")
        assertFalse(state.canSave)
        val debitOnlyBank = bank.copy(usage = AccountUsage.DEBIT_ONLY)
        val creditOnlyFood = food.copy(usage = AccountUsage.CREDIT_ONLY)
        accountsRepository.load = { RepositoryResult.Success(listOf(debitOnlyBank, creditOnlyFood)) }
        viewModel.retryAccounts()
        runCurrent()
        assertEquals(debitOnlyBank, state.selectedCreditAccount)
        assertEquals(creditOnlyFood, state.selectedDebitAccount)
        assertEquals("50", state.data.amount)
        assertTrue(state.canSave)
        viewModel.onDebitAccountSelected(bank.id)
        viewModel.onDebitAccountSelected(food.id)
        assertEquals(creditOnlyFood, state.selectedDebitAccount)
    }

    @Test
    fun invalidEditsAreDirtyButCannotReachTheRepository() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onAmountChanged("1250.001")
        assertTrue(state.isDirty)
        viewModel.onDateChanged(null)
        viewModel.onCreditAccountSelected(null)
        viewModel.onDebitAccountSelected(null)
        viewModel.save()
        runCurrent()
        assertEquals(TransactionError.INVALID_AMOUNT, state.errors.amount)
        assertTrue(state.errors.dateRequired)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.errors.creditAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.errors.debitAccount)
        assertTrue(transactionsRepository.updates.isEmpty())
        viewModel.requestClose()
        assertEquals(TransactionFormStatus.CONFIRM_DISCARD, state.status)
        viewModel.keepEditing()
        assertEquals("1250.001", state.data.amount)
        viewModel.requestClose()
        viewModel.discardChanges()
        assertEquals(TransactionFormStatus.DISCARDED, state.status)
    }

    @Test
    fun editSubmitsTheOriginalSnapshotAndOnlyOneUpdate() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onDateChanged(today)
        viewModel.onAmountChanged("42.50")
        viewModel.onCreditAccountSelected(salary.id)
        viewModel.onDebitAccountSelected(bank.id)
        viewModel.onDescriptionChanged("Bonus")
        transactionsRepository.update = { _, _ -> RepositoryResult.Success(Unit) }
        viewModel.save()
        viewModel.save()
        viewModel.onAmountChanged("1")
        assertEquals(TransactionFormStatus.SAVING, state.status)
        runCurrent()
        val (snapshot, changes) = transactionsRepository.updates.single()
        assertSame(original, snapshot)
        assertEquals(TransactionInput(today, 4250L, salary.id, bank.id, "Bonus"), changes)
        assertEquals(TransactionFormStatus.SAVED, state.status)
        assertTrue(transactionsRepository.submissions.isEmpty())
        assertTrue(transactionsRepository.loads.isEmpty())
    }

    @Test
    fun rejectedReplacementLeavesOriginalAccountAvailableAfterReload() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onCreditAccountSelected(salary.id)
        viewModel.onDescriptionChanged("Dinner")
        transactionsRepository.update = { _, _ -> RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT) }
        accountsRepository.load = { RepositoryResult.Success(listOf(bank.copy(enabled = false), food)) }
        viewModel.save()
        runCurrent()
        assertEquals(2, accountsRepository.loadCount)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.errors.creditAccount)
        assertNull(state.data.creditAccountId)
        assertEquals(food, state.selectedDebitAccount)
        assertEquals("Dinner", state.data.description)
        viewModel.onCreditAccountSelected(bank.id)
        assertNull(state.errors.creditAccount)
        assertEquals(bank.id, state.data.creditAccountId)
        assertTrue(state.canSave)
    }

    @Test
    fun failedEditCanRetryWithTheSameOriginalAndDraft() = runViewModelTest(editMode) {
        runCurrent()
        viewModel.onDescriptionChanged("Dinner")
        val draft = state
        transactionsRepository.update = { _, _ -> RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(submissionError = CommonError.TIMEOUT), state)
        transactionsRepository.update = { _, _ -> RepositoryResult.Success(Unit) }
        viewModel.save()
        runCurrent()
        assertEquals(TransactionFormStatus.SAVED, state.status)
        assertEquals(2, transactionsRepository.updates.size)
        assertEquals(transactionsRepository.updates.first(), transactionsRepository.updates.last())
        assertEquals(1, accountsRepository.loadCount)
    }

    @Test
    fun approveUneditedSuggestionsOnceThroughInbox() = runViewModelTest(TransactionFormMode.ReviewExpense(draft)) {
        runCurrent()
        assertTrue(state.canSave)
        assertFalse(state.isDirty)
        assertEquals("125.50", state.data.amount)
        assertEquals("Cafe", state.data.description)
        assertTrue(state.review!!.remember)
        viewModel.rememberChoices(false)
        viewModel.save()
        viewModel.save()
        runCurrent()
        assertEquals(listOf("approve draft"), inbox.writes)
        val entry = TransactionInput(today, 12550, bank.id, food.id, "Cafe")
        assertEquals(ExpenseApproval(entry, false, false), inbox.approval)
        assertEquals(TransactionFormStatus.SAVED, state.status)
    }

    @Test
    fun reviewDoesNotKeepDisabledAccountsOrInventAmounts() =
        runViewModelTest(TransactionFormMode.ReviewExpense(draft.copy(amountInPaisa = null, creditAccountId = wallet.id))) {
            runCurrent()
            assertNull(state.data.creditAccountId)
            assertTrue(wallet !in state.creditAccounts)
            assertEquals("", state.data.amount)
            viewModel.save()
            assertEquals(TransactionError.INVALID_AMOUNT, state.errors.amount)
            assertTrue(inbox.writes.isEmpty())
        }

    @Test
    fun duplicateConfirmationIsBoundToDateAndAmount() =
        runViewModelTest(TransactionFormMode.ReviewExpense(draft.copy(possibleDuplicate = true))) {
            runCurrent()
            viewModel.save()
            assertFalse(state.canSave)
            assertTrue(inbox.writes.isEmpty())
            viewModel.confirmDuplicate(true)
            assertTrue(state.canSave)
            viewModel.onAmountChanged("150")
            assertFalse(state.review!!.confirmed)
            assertFalse(state.review!!.possibleDuplicate)
            viewModel.onAmountChanged("125.5")
            assertFalse(state.canSave)
            viewModel.confirmDuplicate(true)
            viewModel.onDateChanged(yesterday)
            assertFalse(state.review!!.confirmed)
            viewModel.save()
            runCurrent()
            assertEquals(false, inbox.approval?.confirmDuplicate)
        }

    @Test
    fun serverDuplicateKeepsEditsAndAllowsExplicitConfirmation() =
        runViewModelTest(TransactionFormMode.ReviewExpense(draft)) {
            runCurrent()
            inbox.error = InboxError.DUPLICATE_EXPENSE
            viewModel.onDescriptionChanged("Edited")
            viewModel.save()
            runCurrent()
            assertFalse(state.canSave)
            assertEquals("Edited", state.data.description)
            assertTrue(state.review!!.possibleDuplicate)
            viewModel.confirmDuplicate(true)
            inbox.error = null
            viewModel.save()
            runCurrent()
            assertEquals(true, inbox.approval?.confirmDuplicate)
            assertEquals(TransactionFormStatus.SAVED, state.status)
        }

    @Test
    fun staleReviewCannotBeResubmitted() = runViewModelTest(TransactionFormMode.ReviewExpense(draft)) {
        runCurrent()
        inbox.error = InboxError.DRAFT_UNAVAILABLE
        viewModel.save()
        runCurrent()
        viewModel.onAmountChanged("222")
        assertFalse(state.canSave)
        assertEquals(InboxError.DRAFT_UNAVAILABLE, state.review?.error)
    }
}
