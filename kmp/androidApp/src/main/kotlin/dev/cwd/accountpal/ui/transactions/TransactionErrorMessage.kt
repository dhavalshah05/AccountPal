package dev.cwd.accountpal.ui.transactions

import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionActionError
import dev.cwd.accountpal.ui.message

internal fun TransactionActionError.message(): String = when (this) {
    is TransactionActionError.Common -> error.message()
    is TransactionActionError.Business -> error.message()
}

private fun TransactionError.message(): String = when (this) {
    TransactionError.INVALID_DATE_RANGE -> "End date must be on or after start date."
    TransactionError.TRANSACTION_NOT_FOUND -> "This transaction no longer exists."
    TransactionError.TRANSACTION_CONFLICT -> "This transaction has changed. Review the latest details before deleting it."
    TransactionError.RESTORE_UNAVAILABLE -> "This deletion is no longer available to undo."
    TransactionError.INVALID_AMOUNT -> "Enter a valid amount."
    TransactionError.INVALID_CREDIT_ACCOUNT -> "Choose a valid credit account."
    TransactionError.INVALID_DEBIT_ACCOUNT -> "Choose a valid debit account."
}
