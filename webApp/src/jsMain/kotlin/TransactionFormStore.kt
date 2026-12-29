@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.transactions.form.TransactionAccountsState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormViewModel
import kotlinx.datetime.LocalDate

@JsExport
enum class WebTransactionFormStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

@JsExport
class TransactionFormSnapshot internal constructor(state: TransactionFormScreenState, range: DateRange) {
    val isEditingExistingTransaction = state.isEditingExistingTransaction
    val status = WebTransactionFormStatus.valueOf(state.status.name)
    val amount = state.data.amount
    val date = state.data.date?.toString().orEmpty()
    val description = state.data.description
    val creditAccountId = state.data.creditAccountId
    val debitAccountId = state.data.debitAccountId
    val creditAccounts = state.creditAccounts.map(::WebAccount).asJsReadonlyArrayView()
    val debitAccounts = state.debitAccounts.map(::WebAccount).asJsReadonlyArrayView()
    val loadingAccounts = state.accounts is TransactionAccountsState.Loading
    val accountsError = (state.accounts as? TransactionAccountsState.Error)?.let { WebCommonError.valueOf(it.error.name) }
    val amountError = state.errors.amount?.let { WebTransactionError.valueOf(it.name) }
    val showDateRequiredError = state.errors.dateRequired
    val creditAccountError = state.errors.creditAccount?.let { WebTransactionError.valueOf(it.name) }
    val debitAccountError = state.errors.debitAccount?.let { WebTransactionError.valueOf(it.name) }
    val transactionError = state.errors.transaction?.let { WebTransactionError.valueOf(it.name) }
    val submissionError = state.submissionError?.let { WebCommonError.valueOf(it.name) }
    val canSave = state.canSave
    val outsideDateRange = state.data.date?.let { !range.includes(it) } ?: false
}

@JsExport
typealias TransactionFormStore = ScreenStore<TransactionFormSnapshot, TransactionFormActions>

internal fun transactionFormStore(
    mode: TransactionFormMode,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    range: DateRange,
): TransactionFormStore {
    val viewModel = TransactionFormViewModel(mode, accounts, transactions)
    return screenStore(
        state = viewModel.state,
        actions = TransactionFormActions(viewModel),
        onClose = viewModel::close,
        toSnapshot = { TransactionFormSnapshot(it, range) },
    )
}

@JsExport
class TransactionFormActions internal constructor(private val viewModel: TransactionFormViewModel) {
    fun onAmountChanged(amount: String) = viewModel.onAmountChanged(amount)
    fun onDateChanged(date: String) {
        val parsed = try {
            LocalDate.parse(date)
        } catch (_: IllegalArgumentException) {
            null
        }
        viewModel.onDateChanged(parsed)
    }

    fun onCreditAccountSelected(id: String?) = viewModel.onCreditAccountSelected(id)
    fun onDebitAccountSelected(id: String?) = viewModel.onDebitAccountSelected(id)
    fun onDescriptionChanged(description: String) = viewModel.onDescriptionChanged(description)
    fun retryAccounts() = viewModel.retryAccounts()
    fun save() = viewModel.save()
    fun requestClose() = viewModel.requestClose()
    fun keepEditing() = viewModel.keepEditing()
    fun discardChanges() = viewModel.discardChanges()
}
