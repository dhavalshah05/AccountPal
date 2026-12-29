package dev.cwd.accountpal.feature.transactions.create

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.transactions.TransactionError
import kotlinx.datetime.LocalDate

enum class CreateTransactionStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

sealed interface TransactionAccountsState {
    data object Loading : TransactionAccountsState
    data class Error(val error: CommonError) : TransactionAccountsState
    data class Loaded(val accounts: List<Account>) : TransactionAccountsState {
        val creditAccounts = accounts.filter { it.canCredit }
        val debitAccounts = accounts.filter { it.canDebit }
    }
}

data class CreateTransactionScreenState(
    val initialDate: LocalDate,
    val amount: String = "",
    val date: LocalDate? = initialDate,
    val creditAccountId: String? = null,
    val debitAccountId: String? = null,
    val description: String = "",
    val accounts: TransactionAccountsState = TransactionAccountsState.Loading,
    val amountError: TransactionError? = null,
    val showDateRequiredError: Boolean = false,
    val creditAccountError: TransactionError? = null,
    val debitAccountError: TransactionError? = null,
    val submissionError: CommonError? = null,
    val status: CreateTransactionStatus = CreateTransactionStatus.EDITING,
) {
    val creditAccounts: List<Account>
        get() = (accounts as? TransactionAccountsState.Loaded)?.creditAccounts.orEmpty()
    val debitAccounts: List<Account>
        get() = (accounts as? TransactionAccountsState.Loaded)?.debitAccounts.orEmpty()

    val selectedCreditAccount: Account? get() = creditAccounts.find { it.id == creditAccountId }
    val selectedDebitAccount: Account? get() = debitAccounts.find { it.id == debitAccountId }

    val canSave: Boolean
        get() = status == CreateTransactionStatus.EDITING && creditAccounts.isNotEmpty() && debitAccounts.isNotEmpty()

    val isDirty: Boolean
        get() = amount.isNotEmpty() || date != initialDate || creditAccountId != null ||
            debitAccountId != null || description.isNotEmpty()
}
