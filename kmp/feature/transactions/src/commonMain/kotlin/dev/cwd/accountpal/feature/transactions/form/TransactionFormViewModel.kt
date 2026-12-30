package dev.cwd.accountpal.feature.transactions.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.common.parsePaisa
import dev.cwd.accountpal.api.inbox.ExpenseApproval
import dev.cwd.accountpal.api.inbox.InboxError
import dev.cwd.accountpal.api.inbox.InboxRepository
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

class TransactionFormViewModel internal constructor(
    mode: TransactionFormMode,
    private val accountsRepository: AccountsRepository,
    private val transactionsRepository: TransactionsRepository,
    dispatcher: CoroutineDispatcher,
    private val inbox: InboxRepository? = null,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(
        mode: TransactionFormMode,
        accountsRepository: AccountsRepository,
        transactionsRepository: TransactionsRepository,
        inbox: InboxRepository? = null,
    ) : this(mode, accountsRepository, transactionsRepository, Dispatchers.Main, inbox)

    private val mutableState = MutableStateFlow(TransactionFormScreenState(mode))
    val state = mutableState.asStateFlow()

    private val canEdit get() = viewModelScope.isActive && state.value.status == TransactionFormStatus.EDITING

    init {
        require(mode !is TransactionFormMode.ReviewExpense || inbox != null)
        loadAccounts()
    }

    fun retryAccounts() {
        if (!canEdit || state.value.accounts !is TransactionAccountsState.Error) return
        loadAccounts()
    }

    private fun loadAccounts(form: TransactionFormScreenState = state.value) {
        mutableState.value = form.copy(accounts = TransactionAccountsState.Loading)
        viewModelScope.launch {
            val result = accountsRepository.getAccounts()
            ensureActive()
            if (state.value.status == TransactionFormStatus.DISCARDED) return@launch
            when (result) {
                is RepositoryResult.Success -> showAccounts(result.data)
                is RepositoryResult.CommonFailure -> showAccountLoadError(result.error)
                is RepositoryResult.Failure -> result.error
            }
        }
    }

    private fun showAccounts(accounts: List<Account>) {
        var form = state.value.copy(accounts = TransactionAccountsState.Loaded(accounts.toList()))
        if (form.data.creditAccountId != null && form.selectedCreditAccount == null) {
            form = rejectCreditAccount(form)
        }
        if (form.data.debitAccountId != null && form.selectedDebitAccount == null) {
            form = rejectDebitAccount(form)
        }
        mutableState.value = form
    }

    private fun showAccountLoadError(error: CommonError) {
        mutableState.value = state.value.copy(accounts = TransactionAccountsState.Error(error))
    }

    private fun edit(data: TransactionFormData, errors: TransactionFormErrors) {
        if (!canEdit) return
        mutableState.value = state.value.copy(
            data = data,
            review = editedReview(data),
            errors = errors.copy(transaction = null),
            submissionError = null,
        )
    }

    private fun editedReview(data: TransactionFormData): ExpenseReview? {
        val form = state.value
        val review = form.review ?: return null
        if (review.error == InboxError.DRAFT_UNAVAILABLE) return review
        if (data.amount == form.data.amount && data.date == form.data.date) return review.copy(error = null)
        val original = data.date == review.draft.date && parsePaisa(data.amount) == review.draft.amountInPaisa
        return review.copy(possibleDuplicate = original && review.draft.possibleDuplicate, confirmed = false, error = null)
    }

    fun rememberChoices(remember: Boolean) {
        val review = state.value.review ?: return
        if (!canEdit || !review.draft.hasMappingLabels) return
        mutableState.value = state.value.copy(review = review.copy(remember = remember))
    }

    fun confirmDuplicate(confirmed: Boolean) {
        val review = state.value.review ?: return
        if (!canEdit || !review.possibleDuplicate) return
        mutableState.value = state.value.copy(review = review.copy(confirmed = confirmed))
    }

    fun onAmountChanged(amount: String) {
        val form = state.value
        edit(form.data.copy(amount = amount), form.errors.copy(amount = null))
    }

    fun onDateChanged(date: LocalDate?) {
        val form = state.value
        edit(form.data.copy(date = date), form.errors.copy(dateRequired = false))
    }

    fun onCreditAccountSelected(id: String?) {
        val form = state.value
        if (form.accounts !is TransactionAccountsState.Loaded) return
        if (id != null && form.creditAccounts.none { it.id == id }) return
        edit(form.data.copy(creditAccountId = id), form.errors.copy(creditAccount = null))
    }

    fun onDebitAccountSelected(id: String?) {
        val form = state.value
        if (form.accounts !is TransactionAccountsState.Loaded) return
        if (id != null && form.debitAccounts.none { it.id == id }) return
        edit(form.data.copy(debitAccountId = id), form.errors.copy(debitAccount = null))
    }

    fun onDescriptionChanged(description: String) {
        val form = state.value
        edit(form.data.copy(description = description), form.errors)
    }

    fun save() {
        val form = state.value
        if (!viewModelScope.isActive || !form.canSave) return
        val input = validateFields(form) ?: return
        val error = input.validate()
        if (error != null) {
            showSubmissionError(form, error)
            return
        }
        submit(input)
    }

    private fun validateFields(form: TransactionFormScreenState): TransactionInput? {
        val amount = parsePaisa(form.data.amount)
        val date = form.data.date
        val credit = form.selectedCreditAccount
        val debit = form.selectedDebitAccount
        if (amount != null && date != null && credit != null && debit != null) {
            return TransactionInput(date, amount, credit.id, debit.id, form.data.description)
        }
        val errors = TransactionFormErrors(
            amount = if (amount == null) TransactionError.INVALID_AMOUNT else null,
            dateRequired = date == null,
            creditAccount = if (credit == null) TransactionError.INVALID_CREDIT_ACCOUNT else null,
            debitAccount = if (debit == null) TransactionError.INVALID_DEBIT_ACCOUNT else null,
        )
        mutableState.value = form.copy(errors = errors)
        return null
    }

    private fun submit(input: TransactionInput) {
        val form = state.value.copy(errors = TransactionFormErrors(), submissionError = null)
        mutableState.value = form.copy(status = TransactionFormStatus.SAVING)
        viewModelScope.launch {
            val result = when (val mode = form.mode) {
                is TransactionFormMode.ReviewExpense -> return@launch approve(form, input)
                is TransactionFormMode.Create -> transactionsRepository.createTransaction(input)
                is TransactionFormMode.Edit -> transactionsRepository.updateTransaction(mode.original, input)
            }
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> mutableState.value = form.copy(status = TransactionFormStatus.SAVED)
                is RepositoryResult.CommonFailure -> mutableState.value = form.copy(submissionError = result.error)
                is RepositoryResult.Failure -> showSubmissionError(form, result.error)
            }
        }
    }

    private suspend fun approve(form: TransactionFormScreenState, input: TransactionInput) {
        val review = checkNotNull(form.review)
        val approval = ExpenseApproval(input, review.remember, review.confirmed)
        val result = checkNotNull(inbox).approveExpense(review.draft.id, approval)
        currentCoroutineContext().ensureActive()
        when (result) {
            is RepositoryResult.Success -> mutableState.value = form.copy(status = TransactionFormStatus.SAVED)
            is RepositoryResult.CommonFailure -> mutableState.value = form.copy(submissionError = result.error)
            is RepositoryResult.Failure -> showReviewError(form, review, result.error)
        }
    }

    private fun showReviewError(form: TransactionFormScreenState, review: ExpenseReview, error: InboxError) {
        when (error) {
            InboxError.DUPLICATE_EXPENSE -> mutableState.value = form.copy(
                review = review.copy(possibleDuplicate = true, confirmed = false),
            )
            InboxError.INVALID_INPUT -> loadAccounts(form.copy(review = review.copy(error = error)))
            else -> mutableState.value = form.copy(review = review.copy(error = error))
        }
    }

    private fun showSubmissionError(form: TransactionFormScreenState, error: TransactionError) {
        when (error) {
            TransactionError.INVALID_AMOUNT -> mutableState.value = form.copy(errors = form.errors.copy(amount = error))
            TransactionError.INVALID_CREDIT_ACCOUNT -> loadAccounts(rejectCreditAccount(form))
            TransactionError.INVALID_DEBIT_ACCOUNT -> loadAccounts(rejectDebitAccount(form))
            else -> mutableState.value = form.copy(errors = form.errors.copy(transaction = error))
        }
    }

    private fun rejectCreditAccount(form: TransactionFormScreenState) = form.copy(
        data = form.data.copy(creditAccountId = null),
        errors = form.errors.copy(creditAccount = TransactionError.INVALID_CREDIT_ACCOUNT),
    )

    private fun rejectDebitAccount(form: TransactionFormScreenState) = form.copy(
        data = form.data.copy(debitAccountId = null),
        errors = form.errors.copy(debitAccount = TransactionError.INVALID_DEBIT_ACCOUNT),
    )

    fun requestClose() {
        if (!canEdit) return
        val status = if (state.value.isDirty) TransactionFormStatus.CONFIRM_DISCARD else TransactionFormStatus.DISCARDED
        mutableState.value = state.value.copy(status = status)
    }

    fun keepEditing() {
        if (!viewModelScope.isActive || state.value.status != TransactionFormStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = TransactionFormStatus.EDITING)
    }

    fun discardChanges() {
        if (!viewModelScope.isActive || state.value.status != TransactionFormStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = TransactionFormStatus.DISCARDED)
    }
}
