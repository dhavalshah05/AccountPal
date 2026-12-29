@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.transactions.create.CreateTransactionScreenState
import dev.cwd.accountpal.feature.transactions.create.CreateTransactionViewModel
import dev.cwd.accountpal.feature.transactions.create.TransactionAccountsState
import kotlin.js.Date
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDate

@JsExport
enum class WebCreateTransactionStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

@JsExport
class CreateTransactionSnapshot internal constructor(state: CreateTransactionScreenState, range: DateRange) {
    val status = WebCreateTransactionStatus.valueOf(state.status.name)
    val amount = state.amount
    val date = state.date?.toString().orEmpty()
    val description = state.description
    val creditAccountId = state.creditAccountId
    val debitAccountId = state.debitAccountId
    val creditAccounts = state.creditAccounts.map(::WebAccount).asJsReadonlyArrayView()
    val debitAccounts = state.debitAccounts.map(::WebAccount).asJsReadonlyArrayView()
    val loadingAccounts = state.accounts is TransactionAccountsState.Loading
    val accountsError = (state.accounts as? TransactionAccountsState.Error)?.let { WebCommonError.valueOf(it.error.name) }
    val amountError = state.amountError?.let { WebTransactionError.valueOf(it.name) }
    val showDateRequiredError = state.showDateRequiredError
    val creditAccountError = state.creditAccountError?.let { WebTransactionError.valueOf(it.name) }
    val debitAccountError = state.debitAccountError?.let { WebTransactionError.valueOf(it.name) }
    val submissionError = state.submissionError?.let { WebCommonError.valueOf(it.name) }
    val canSave = state.canSave
    val outsideDateRange = state.date?.let { !range.includes(it) } ?: false
}

@JsExport
typealias CreateTransactionStore = ScreenStore<CreateTransactionSnapshot, CreateTransactionActions>

internal fun createTransactionStore(
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    range: DateRange,
): CreateTransactionStore {
    val viewModel = CreateTransactionViewModel(accounts, transactions, todayInIndia())
    return screenStore(
        state = viewModel.state,
        actions = CreateTransactionActions(viewModel),
        onClose = viewModel::close,
        toSnapshot = { CreateTransactionSnapshot(it, range) },
    )
}

private fun todayInIndia(): LocalDate {
    val indiaOffset = 330.minutes
    val localTime = Date(Date.now() + indiaOffset.inWholeMilliseconds.toDouble())
    return LocalDate.parse(localTime.toISOString().substringBefore('T'))
}

@JsExport
class CreateTransactionActions internal constructor(private val viewModel: CreateTransactionViewModel) {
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
