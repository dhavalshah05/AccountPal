package dev.cwd.accountpal.feature.transactions.form

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.inbox.ExpenseDraft
import dev.cwd.accountpal.api.inbox.InboxError
import dev.cwd.accountpal.api.transactions.TransactionError

enum class TransactionFormStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

sealed interface TransactionAccountsState {
    data object Loading : TransactionAccountsState
    data class Error(val error: CommonError) : TransactionAccountsState
    data class Loaded(val accounts: List<Account>) : TransactionAccountsState
}

data class TransactionFormErrors(
    val amount: TransactionError? = null,
    val dateRequired: Boolean = false,
    val creditAccount: TransactionError? = null,
    val debitAccount: TransactionError? = null,
    val transaction: TransactionError? = null,
)

data class ExpenseReview(
    val draft: ExpenseDraft,
    val remember: Boolean = draft.hasMappingLabels,
    val possibleDuplicate: Boolean = draft.possibleDuplicate,
    val confirmed: Boolean = false,
    val error: InboxError? = null,
)

data class TransactionFormScreenState(
    val mode: TransactionFormMode,
    val review: ExpenseReview? = (mode as? TransactionFormMode.ReviewExpense)?.let { ExpenseReview(it.draft) },
    val data: TransactionFormData = mode.initialData,
    val accounts: TransactionAccountsState = TransactionAccountsState.Loading,
    val errors: TransactionFormErrors = TransactionFormErrors(),
    val submissionError: CommonError? = null,
    val status: TransactionFormStatus = TransactionFormStatus.EDITING,
) {
    val initialData: TransactionFormData get() = mode.initialData
    val isEditingExistingTransaction: Boolean get() = mode is TransactionFormMode.Edit
    val isDirty: Boolean get() = data.hasChangesComparedTo(initialData)

    private val availableAccounts = (accounts as? TransactionAccountsState.Loaded)?.accounts.orEmpty()

    // An existing posting may keep its account even if that side is no longer enabled.
    val creditAccounts = availableAccounts.filter { it.canCredit || isEditingExistingTransaction && it.id == initialData.creditAccountId }
    val debitAccounts = availableAccounts.filter { it.canDebit || isEditingExistingTransaction && it.id == initialData.debitAccountId }
    val selectedCreditAccount: Account? get() = creditAccounts.find { it.id == data.creditAccountId }
    val selectedDebitAccount: Account? get() = debitAccounts.find { it.id == data.debitAccountId }

    val canSave: Boolean
        get() {
            if (status != TransactionFormStatus.EDITING) return false
            if (creditAccounts.isEmpty() || debitAccounts.isEmpty()) return false
            if (review?.error == InboxError.DRAFT_UNAVAILABLE) return false
            if (review != null && review.possibleDuplicate && !review.confirmed) return false
            return !isEditingExistingTransaction || isDirty
        }
}
