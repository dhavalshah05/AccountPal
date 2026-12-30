package dev.cwd.accountpal.feature.accounts.create

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.accounts.TestAccountsRepository
import dev.cwd.accountpal.feature.testing.getOrCreate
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

@OptIn(ExperimentalCoroutinesApi::class)
class CreateAccountViewModelTest {
    private val repository = TestAccountsRepository()
    private val store = ViewModelStore()
    private lateinit var viewModel: CreateAccountViewModel
    private val state get() = viewModel.state.value

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        viewModel = store.getOrCreate {
            CreateAccountViewModel(repository, StandardTestDispatcher(testScheduler))
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    private fun fillForm() {
        viewModel.onNameChanged("Wallet")
        viewModel.onAccountTypeSelected(AccountType.ASSET)
        viewModel.onUsageChanged(AccountUsage.DEBIT_ONLY)
        viewModel.onEnabledChanged(false)
    }

    @Test
    fun startsCleanWithNoTypeAndClosesWithoutPrompting() = runViewModelTest {
        assertEquals("", state.name)
        assertNull(state.selectedType)
        assertTrue(state.enabled)
        assertEquals(AccountUsage.CREDIT_AND_DEBIT, state.usage)
        assertFalse(state.isDirty)
        assertNull(state.nameError)
        assertFalse(state.showTypeRequiredError)
        assertNull(state.submissionError)
        assertEquals(CreateAccountStatus.EDITING, state.status)

        viewModel.requestClose()
        assertEquals(CreateAccountStatus.DISCARDED, state.status)
    }

    @Test
    fun dirtyTracksCurrentValuesInsteadOfEditHistory() = runViewModelTest {
        viewModel.onEnabledChanged(false)
        assertTrue(state.isDirty)
        viewModel.onEnabledChanged(true)
        viewModel.onUsageChanged(AccountUsage.CREDIT_ONLY)
        assertTrue(state.isDirty)
        viewModel.onUsageChanged(AccountUsage.CREDIT_AND_DEBIT)
        viewModel.onNameChanged(" ")
        assertTrue(state.isDirty)
        viewModel.onNameChanged("")
        assertFalse(state.isDirty)
        viewModel.onAccountTypeSelected(AccountType.EXPENSE)
        assertTrue(state.isDirty)
    }

    @Test
    fun missingTypeAndBlankNameStayLocalAndClearOnCorrection() = runViewModelTest {
        viewModel.save()
        assertTrue(state.showTypeRequiredError)
        viewModel.onAccountTypeSelected(AccountType.ASSET)
        assertFalse(state.showTypeRequiredError)
        for (name in listOf("", " \t ")) {
            viewModel.onNameChanged(name)
            viewModel.save()
            assertEquals(AccountError.EMPTY_NAME, state.nameError)
        }
        viewModel.onNameChanged("Wallet")
        assertNull(state.nameError)
        runCurrent()
        assertTrue(repository.submissions.isEmpty())
    }

    @Test
    fun keepsDraftOnDuplicateAndAllowsCorrection() = runViewModelTest {
        fillForm()
        val draft = state
        repository.create = { RepositoryResult.Failure(AccountError.DUPLICATE_NAME) }
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(nameError = AccountError.DUPLICATE_NAME), state)

        viewModel.onNameChanged("Cash")
        assertNull(state.nameError)
        repository.create = { RepositoryResult.Success(Unit) }
        viewModel.save()
        runCurrent()
        assertEquals("Cash", repository.submissions.last().name)
        assertEquals(CreateAccountStatus.SAVED, state.status)
    }

    @Test
    fun commonFailurePreservesDraftAndClearsOnRetry() = runViewModelTest {
        fillForm()
        val draft = state
        repository.create = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(submissionError = CommonError.TIMEOUT), state)

        repository.create = { RepositoryResult.Success(Unit) }
        viewModel.save()
        assertNull(state.submissionError)
        runCurrent()
        assertEquals(CreateAccountStatus.SAVED, state.status)
        assertEquals(2, repository.submissions.size)
    }

    @Test
    fun savingLocksFormAndSubmitsExactlyOnce() = runViewModelTest {
        val response = CompletableDeferred<Unit>()
        repository.create = { RepositoryResult.Success(response.await()) }
        fillForm()
        val draft = state
        viewModel.save()
        viewModel.save()
        runCurrent()
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.onNameChanged("Changed")
        viewModel.onEnabledChanged(true)
        viewModel.onAccountTypeSelected(AccountType.EQUITY)
        viewModel.onUsageChanged(AccountUsage.CREDIT_ONLY)
        assertEquals(draft.copy(status = CreateAccountStatus.SAVING), state)

        response.complete(Unit)
        runCurrent()
        viewModel.save()
        viewModel.requestClose()
        runCurrent()
        assertEquals(CreateAccountStatus.SAVED, state.status)
        assertEquals(
            CreateAccount("Wallet", AccountType.ASSET, false, AccountUsage.DEBIT_ONLY),
            repository.submissions.single(),
        )
    }

    @Test
    fun discardRequiresConfirmationAndKeepEditingRestoresDraft() = runViewModelTest {
        fillForm()
        val draft = state
        viewModel.requestClose()
        assertEquals(CreateAccountStatus.CONFIRM_DISCARD, state.status)
        viewModel.save()
        viewModel.keepEditing()
        assertEquals(draft, state)
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.save()
        runCurrent()
        assertEquals(CreateAccountStatus.DISCARDED, state.status)
        assertTrue(repository.submissions.isEmpty())
    }

    @Test
    fun clearingStoreCancelsPendingSubmission() = runViewModelTest {
        var cancelled = false
        repository.create = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        fillForm()
        viewModel.save()
        runCurrent()
        store.clear()
        runCurrent()
        assertTrue(cancelled)
        assertEquals(1, repository.submissions.size)
    }
}
