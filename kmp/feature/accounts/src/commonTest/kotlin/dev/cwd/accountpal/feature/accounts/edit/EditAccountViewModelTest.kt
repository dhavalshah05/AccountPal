package dev.cwd.accountpal.feature.accounts.edit

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.UpdateAccount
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
class EditAccountViewModelTest {
    private val original = Account("42", "Wallet", AccountType.ASSET, false, AccountUsage.CREDIT_ONLY)
    private val repository = TestAccountsRepository()
    private val store = ViewModelStore()
    private lateinit var viewModel: EditAccountViewModel
    private val state get() = viewModel.state.value

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        viewModel = store.getOrCreate {
            EditAccountViewModel(original, repository, StandardTestDispatcher(testScheduler))
        }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun unchangedFormStartsWithOriginalValuesAndClosesWithoutWriting() = runViewModelTest {
        assertEquals(original, state.original)
        assertEquals(original.accountType, state.selectedType)
        assertEquals(original.usage, state.usage)
        assertFalse(state.enabled)
        assertFalse(state.isDirty)
        assertFalse(state.canSave)
        viewModel.save()
        viewModel.confirmTypeChange()
        viewModel.requestClose()
        runCurrent()
        assertTrue(repository.updates.isEmpty())
        assertEquals(EditAccountStatus.DISCARDED, state.status)
    }

    @Test
    fun restoringEachFieldMakesTheFormCleanAgain() = runViewModelTest {
        viewModel.onAccountTypeSelected(AccountType.LIABILITY)
        assertTrue(state.hasTypeChanged)
        assertTrue(state.canSave)
        viewModel.onAccountTypeSelected(original.accountType)
        assertFalse(state.hasTypeChanged)
        viewModel.onUsageChanged(AccountUsage.DEBIT_ONLY)
        assertTrue(state.canSave)
        viewModel.onUsageChanged(original.usage)
        viewModel.onEnabledChanged(true)
        assertTrue(state.canSave)
        viewModel.onEnabledChanged(original.enabled)
        assertFalse(state.isDirty)
        assertFalse(state.canSave)
    }

    @Test
    fun usageChangeWithRestoredTypeSavesDirectlyWithOriginalType() = runViewModelTest {
        viewModel.onAccountTypeSelected(AccountType.EXPENSE)
        viewModel.onAccountTypeSelected(original.accountType)
        viewModel.onUsageChanged(AccountUsage.DEBIT_ONLY)
        viewModel.save()
        assertEquals(EditAccountStatus.SAVING, state.status)
        runCurrent()
        val expected = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.DEBIT_ONLY)
        assertEquals(original.id to expected, repository.updates.single())
        assertEquals(EditAccountStatus.SAVED, state.status)
    }

    @Test
    fun typeConfirmationKeepsTheDraftAndWritesOnlyTheReviewedChange() = runViewModelTest {
        viewModel.onAccountTypeSelected(AccountType.EXPENSE)
        viewModel.onUsageChanged(AccountUsage.DEBIT_ONLY)
        viewModel.onEnabledChanged(true)
        val draft = state
        viewModel.save()
        viewModel.onAccountTypeSelected(AccountType.INCOME)
        viewModel.save()
        runCurrent()
        assertEquals(draft.copy(status = EditAccountStatus.CONFIRM_TYPE_CHANGE), state)
        assertTrue(repository.updates.isEmpty())
        viewModel.cancelTypeChange()
        viewModel.confirmTypeChange()
        runCurrent()
        assertEquals(draft, state)
        assertTrue(repository.updates.isEmpty())

        viewModel.save()
        viewModel.confirmTypeChange()
        viewModel.confirmTypeChange()
        runCurrent()
        val expected = UpdateAccount(AccountType.EXPENSE, AccountType.ASSET, true, AccountUsage.DEBIT_ONLY)
        assertEquals(original.id to expected, repository.updates.single())
        assertEquals(EditAccountStatus.SAVED, state.status)
    }

    @Test
    fun savingBlocksChangesDismissalAndDuplicateWrites() = runViewModelTest {
        val response = CompletableDeferred<Unit>()
        repository.update = { RepositoryResult.Success(response.await()) }
        viewModel.onEnabledChanged(true)
        viewModel.save()
        runCurrent()
        val pending = state
        assertEquals(EditAccountStatus.SAVING, pending.status)
        assertFalse(pending.canSave)
        viewModel.save()
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.onEnabledChanged(false)
        viewModel.onUsageChanged(AccountUsage.DEBIT_ONLY)
        viewModel.onAccountTypeSelected(AccountType.EXPENSE)
        assertEquals(pending, state)
        response.complete(Unit)
        runCurrent()
        viewModel.save()
        viewModel.requestClose()
        runCurrent()
        assertEquals(EditAccountStatus.SAVED, state.status)
        assertEquals(1, repository.updates.size)
    }

    @Test
    fun retryPreservesDraftAndRequiresFreshConfirmation() = runViewModelTest {
        repository.update = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.onAccountTypeSelected(AccountType.EQUITY)
        val draft = state
        viewModel.save()
        viewModel.confirmTypeChange()
        runCurrent()
        assertEquals(draft.copy(submissionError = CommonError.TIMEOUT), state)

        repository.update = { RepositoryResult.Success(Unit) }
        viewModel.save()
        assertEquals(EditAccountStatus.CONFIRM_TYPE_CHANGE, state.status)
        viewModel.confirmTypeChange()
        assertNull(state.submissionError)
        runCurrent()
        assertEquals(EditAccountStatus.SAVED, state.status)
        assertEquals(2, repository.updates.size)
    }

    @Test
    fun conflictBlocksResubmissionUntilEditorIsClosed() = runViewModelTest {
        repository.update = { RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT) }
        viewModel.onEnabledChanged(true)
        viewModel.save()
        runCurrent()
        assertEquals(EditAccountStatus.CONFLICT, state.status)
        assertEquals(AccountError.ACCOUNT_CONFLICT, state.accountError)
        assertFalse(state.canSave)
        viewModel.onAccountTypeSelected(AccountType.EXPENSE)
        viewModel.keepEditing()
        viewModel.save()
        viewModel.confirmTypeChange()
        runCurrent()
        assertEquals(original.accountType, state.selectedType)
        assertEquals(1, repository.updates.size)
        viewModel.requestClose()
        assertEquals(EditAccountStatus.DISCARDED, state.status)
    }

    @Test
    fun missingAccountCannotBeRetriedAsANewAccount() = runViewModelTest {
        repository.update = { RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND) }
        viewModel.onEnabledChanged(true)
        viewModel.save()
        runCurrent()
        assertEquals(AccountError.ACCOUNT_NOT_FOUND, state.accountError)
        assertFalse(state.canSave)
        viewModel.requestClose()
        assertEquals(EditAccountStatus.DISCARDED, state.status)
        assertTrue(repository.submissions.isEmpty())
    }

    @Test
    fun discardAndKeepEditingAreSeparateFromTypeConfirmation() = runViewModelTest {
        viewModel.onAccountTypeSelected(AccountType.INCOME)
        val draft = state
        viewModel.requestClose()
        assertEquals(EditAccountStatus.CONFIRM_DISCARD, state.status)
        viewModel.confirmTypeChange()
        viewModel.keepEditing()
        assertEquals(draft, state)
        viewModel.requestClose()
        viewModel.discardChanges()
        viewModel.save()
        runCurrent()
        assertEquals(EditAccountStatus.DISCARDED, state.status)
        assertTrue(repository.updates.isEmpty())
    }

    @Test
    fun clearingStoreCancelsAnInFlightUpdate() = runViewModelTest {
        var cancelled = false
        repository.update = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        viewModel.onEnabledChanged(true)
        viewModel.save()
        runCurrent()
        store.clear()
        runCurrent()
        assertTrue(cancelled)
    }
}
