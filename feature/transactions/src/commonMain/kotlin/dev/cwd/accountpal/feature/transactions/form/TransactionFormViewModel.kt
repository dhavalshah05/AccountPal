package dev.cwd.accountpal.feature.transactions.form

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.common.parsePaisa
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Call from the UI thread and close when the form is discarded. */
class TransactionFormViewModel internal constructor(
    mode: TransactionFormMode,
    private val accountsRepository: AccountsRepository,
    private val transactionsRepository: TransactionsRepository,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(
        mode: TransactionFormMode,
        accountsRepository: AccountsRepository,
        transactionsRepository: TransactionsRepository,
    ) : this(mode, accountsRepository, transactionsRepository, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(TransactionFormScreenState(mode))
    val state = mutableState.asStateFlow()

    private val canEdit get() = scope.isActive && state.value.status == TransactionFormStatus.EDITING

    init {
        loadAccounts()
    }

    fun retryAccounts() {
        if (!canEdit || state.value.accounts !is TransactionAccountsState.Error) return
        loadAccounts()
    }

    private fun loadAccounts(form: TransactionFormScreenState = state.value) {
        mutableState.value = form.copy(accounts = TransactionAccountsState.Loading)
        scope.launch {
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
            errors = errors.copy(transaction = null),
            submissionError = null,
        )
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
        if (!scope.isActive || !form.canSave) return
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
        scope.launch {
            val result = when (val mode = form.mode) {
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
        if (!scope.isActive || state.value.status != TransactionFormStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = TransactionFormStatus.EDITING)
    }

    fun discardChanges() {
        if (!scope.isActive || state.value.status != TransactionFormStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = TransactionFormStatus.DISCARDED)
    }

    override fun close() {
        scope.cancel()
    }
}
