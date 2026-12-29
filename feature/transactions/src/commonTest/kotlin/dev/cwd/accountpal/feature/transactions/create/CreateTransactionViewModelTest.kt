package dev.cwd.accountpal.feature.transactions.create

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.transactions.listing.TestTransactionsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
class CreateTransactionViewModelTest {
    private val today = LocalDate(2026, 12, 12)
    private val yesterday = LocalDate(2026, 12, 11)
    private val bank = Account("1", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val food = Account("2", "Food", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val salary = Account("3", "Salary", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY)
    private val wallet = Account("4", "Wallet", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
    private val accounts = listOf(bank, food, salary, wallet)
    private val accountsRepository = TestAccountsRepository { RepositoryResult.Success(accounts) }
    private val transactionsRepository = TestTransactionsRepository()
    private lateinit var viewModel: CreateTransactionViewModel
    private val state get() = viewModel.state.value

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        viewModel = CreateTransactionViewModel(
            accountsRepository, transactionsRepository, today, StandardTestDispatcher(testScheduler),
        )
        try {
            test()
        } finally {
            viewModel.close()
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
        assertEquals(CreateTransactionScreenState(today), state)
        assertEquals(today, state.date)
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
        assertNull(state.creditAccountId)
        assertNull(state.debitAccountId)
        viewModel.save()

        accountsRepository.load = { RepositoryResult.Success(accounts) }
        viewModel.retryAccounts()
        viewModel.retryAccounts()
        assertEquals(TransactionAccountsState.Loading, state.accounts)
        viewModel.onDescriptionChanged("Updated while loading")
        runCurrent()
        assertEquals(2, accountsRepository.loadCount)
        assertTrue(state.canSave)
        assertEquals("1250.50", state.amount)
        assertEquals(yesterday, state.date)
        assertEquals("Updated while loading", state.description)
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
        assertEquals(TransactionError.INVALID_AMOUNT, state.amountError)
        assertTrue(state.showDateRequiredError)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.creditAccountError)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.debitAccountError)

        viewModel.onAmountChanged("10.")
        assertEquals("10.", state.amount)
        assertNull(state.amountError)
        assertTrue(state.showDateRequiredError)
        viewModel.onDateChanged(today)
        assertFalse(state.showDateRequiredError)
        viewModel.onCreditAccountSelected(salary.id)
        assertNull(state.creditAccountError)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.debitAccountError)
        viewModel.onDebitAccountSelected(bank.id)
        assertNull(state.debitAccountError)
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
            assertEquals(TransactionError.INVALID_AMOUNT, state.amountError, amount)
            assertEquals(amount, state.amount)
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
        assertEquals(CreateTransactionStatus.SAVED, state.status)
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
        assertEquals(draft.copy(status = CreateTransactionStatus.SAVING), state)
        assertFalse(state.canSave)

        response.complete(Unit)
        runCurrent()
        viewModel.save()
        viewModel.requestClose()
        runCurrent()
        assertEquals(CreateTransactionStatus.SAVED, state.status)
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
        assertEquals(CreateTransactionStatus.SAVED, state.status)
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
        assertEquals(draft.copy(amountError = TransactionError.INVALID_AMOUNT), state)
        viewModel.onAmountChanged("50")
        assertNull(state.amountError)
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
                creditAccountId = null,
                creditAccountError = TransactionError.INVALID_CREDIT_ACCOUNT,
            ),
            state,
        )
        viewModel.onCreditAccountSelected(salary.id)
        assertNull(state.creditAccountError)
        transactionsRepository.create = { RepositoryResult.Success(Unit) }
        viewModel.save()
        runCurrent()
        assertEquals(salary.id, transactionsRepository.submissions.last().creditAccountId)
        assertEquals(CreateTransactionStatus.SAVED, state.status)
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
        assertEquals(bank.id, state.creditAccountId)
        assertNull(state.debitAccountId)

        accountsRepository.load = { RepositoryResult.Success(accounts) }
        viewModel.retryAccounts()
        runCurrent()
        assertEquals(3, accountsRepository.loadCount)
        assertEquals(bank, state.selectedCreditAccount)
        assertNull(state.selectedDebitAccount)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.debitAccountError)
        viewModel.onDebitAccountSelected(food.id)
        assertNull(state.debitAccountError)
    }

    @Test
    fun reloadAlsoClearsAnOppositeSelectionThatIsNoLongerEligible() = runViewModelTest {
        runCurrent()
        fillForm()
        transactionsRepository.create = { RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT) }
        accountsRepository.load = { RepositoryResult.Success(listOf(bank.copy(enabled = false), food, salary)) }
        viewModel.save()
        runCurrent()
        assertNull(state.creditAccountId)
        assertNull(state.debitAccountId)
        assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, state.creditAccountError)
        assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, state.debitAccountError)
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
        assertEquals(CreateTransactionStatus.DISCARDED, state.status)
    }

    @Test
    fun dirtyFormRequiresConfirmationAndCanResumeOrDiscard() = runViewModelTest {
        runCurrent()
        fillForm()
        val draft = state
        viewModel.requestClose()
        assertEquals(CreateTransactionStatus.CONFIRM_DISCARD, state.status)
        viewModel.save()
        viewModel.onAmountChanged("1")
        viewModel.keepEditing()
        assertEquals(draft, state)
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.save()
        runCurrent()
        assertEquals(CreateTransactionStatus.DISCARDED, state.status)
        assertTrue(transactionsRepository.submissions.isEmpty())
    }

    @Test
    fun closingCancelsAccountLoading() = runViewModelTest {
        var cancelled = false
        accountsRepository.load = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        viewModel.close()
        runCurrent()
        assertTrue(cancelled)
    }

    @Test
    fun closingCancelsSavingAndPreventsFurtherActions() = runViewModelTest {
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
        viewModel.close()
        viewModel.save()
        runCurrent()
        assertTrue(cancelled)
        assertEquals(1, transactionsRepository.submissions.size)
    }
}
