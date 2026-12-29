package dev.cwd.accountpal.feature.transactions.create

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
class CreateTransactionViewModel internal constructor(
    private val accountsRepository: AccountsRepository,
    private val transactionsRepository: TransactionsRepository,
    initialDate: LocalDate,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(
        accountsRepository: AccountsRepository,
        transactionsRepository: TransactionsRepository,
        initialDate: LocalDate,
    ) : this(accountsRepository, transactionsRepository, initialDate, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(CreateTransactionScreenState(initialDate))
    val state = mutableState.asStateFlow()

    private val canEdit get() = scope.isActive && state.value.status == CreateTransactionStatus.EDITING

    init {
        loadAccounts()
    }

    fun retryAccounts() {
        if (!canEdit || state.value.accounts !is TransactionAccountsState.Error) return
        loadAccounts()
    }

    private fun loadAccounts(form: CreateTransactionScreenState = state.value) {
        mutableState.value = form.copy(accounts = TransactionAccountsState.Loading)
        scope.launch {
            val result = accountsRepository.getAccounts()
            ensureActive()
            if (state.value.status == CreateTransactionStatus.DISCARDED) return@launch
            when (result) {
                is RepositoryResult.Success -> showAccounts(result.data)
                is RepositoryResult.CommonFailure -> showAccountLoadError(result.error)
                is RepositoryResult.Failure -> result.error
            }
        }
    }

    private fun showAccounts(accounts: List<Account>) {
        var form = state.value.copy(accounts = TransactionAccountsState.Loaded(accounts.toList()))
        if (form.creditAccountId != null && form.selectedCreditAccount == null) {
            form = form.copy(creditAccountId = null, creditAccountError = TransactionError.INVALID_CREDIT_ACCOUNT)
        }
        if (form.debitAccountId != null && form.selectedDebitAccount == null) {
            form = form.copy(debitAccountId = null, debitAccountError = TransactionError.INVALID_DEBIT_ACCOUNT)
        }
        mutableState.value = form
    }

    private fun showAccountLoadError(error: CommonError) {
        mutableState.value = state.value.copy(accounts = TransactionAccountsState.Error(error))
    }

    fun onAmountChanged(amount: String) {
        if (!canEdit) return
        mutableState.value = state.value.copy(amount = amount, amountError = null, submissionError = null)
    }

    fun onDateChanged(date: LocalDate?) {
        if (!canEdit) return
        mutableState.value = state.value.copy(date = date, showDateRequiredError = false, submissionError = null)
    }

    fun onCreditAccountSelected(id: String?) {
        if (!canEdit || state.value.accounts !is TransactionAccountsState.Loaded) return
        if (id != null && state.value.creditAccounts.none { it.id == id }) return
        mutableState.value = state.value.copy(creditAccountId = id, creditAccountError = null, submissionError = null)
    }

    fun onDebitAccountSelected(id: String?) {
        if (!canEdit || state.value.accounts !is TransactionAccountsState.Loaded) return
        if (id != null && state.value.debitAccounts.none { it.id == id }) return
        mutableState.value = state.value.copy(debitAccountId = id, debitAccountError = null, submissionError = null)
    }

    fun onDescriptionChanged(description: String) {
        if (!canEdit) return
        mutableState.value = state.value.copy(description = description, submissionError = null)
    }

    fun save() {
        val form = state.value
        if (!scope.isActive || !form.canSave) return
        val amount = parsePaisa(form.amount)
        val credit = form.selectedCreditAccount
        val debit = form.selectedDebitAccount
        if (amount == null || form.date == null || credit == null || debit == null) {
            mutableState.value = form.copy(
                amountError = if (amount == null) TransactionError.INVALID_AMOUNT else null,
                showDateRequiredError = form.date == null,
                creditAccountError = if (credit == null) TransactionError.INVALID_CREDIT_ACCOUNT else null,
                debitAccountError = if (debit == null) TransactionError.INVALID_DEBIT_ACCOUNT else null,
            )
            return
        }
        val input = TransactionInput(form.date, amount, credit.id, debit.id, form.description)
        val error = input.validate()
        if (error != null) {
            showSubmissionError(form, error)
            return
        }
        submit(input)
    }

    private fun submit(input: TransactionInput) {
        val form = state.value.copy(amountError = null, submissionError = null)
        mutableState.value = form.copy(status = CreateTransactionStatus.SAVING)
        scope.launch {
            val result = transactionsRepository.createTransaction(input)
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> mutableState.value = form.copy(status = CreateTransactionStatus.SAVED)
                is RepositoryResult.CommonFailure -> mutableState.value = form.copy(submissionError = result.error)
                is RepositoryResult.Failure -> showSubmissionError(form, result.error)
            }
        }
    }

    private fun showSubmissionError(form: CreateTransactionScreenState, error: TransactionError) {
        when (error) {
            TransactionError.INVALID_AMOUNT -> mutableState.value = form.copy(amountError = error)
            TransactionError.INVALID_CREDIT_ACCOUNT -> loadAccounts(form.copy(creditAccountId = null, creditAccountError = error))
            TransactionError.INVALID_DEBIT_ACCOUNT -> loadAccounts(form.copy(debitAccountId = null, debitAccountError = error))
            else -> mutableState.value = form.copy(submissionError = CommonError.UNKNOWN)
        }
    }

    fun requestClose() {
        if (!canEdit) return
        val status = if (state.value.isDirty) CreateTransactionStatus.CONFIRM_DISCARD else CreateTransactionStatus.DISCARDED
        mutableState.value = state.value.copy(status = status)
    }

    fun keepEditing() {
        if (!scope.isActive || state.value.status != CreateTransactionStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = CreateTransactionStatus.EDITING)
    }

    fun discardChanges() {
        if (!scope.isActive || state.value.status != CreateTransactionStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = CreateTransactionStatus.DISCARDED)
    }

    override fun close() {
        scope.cancel()
    }
}
