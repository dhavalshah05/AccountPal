package dev.cwd.accountpal.ui.accounts

import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsEmptyReason

internal fun AccountFilter.label() = when (this) {
    AccountFilter.ALL -> "All"
    AccountFilter.ENABLED -> "Enabled"
    AccountFilter.DISABLED -> "Disabled"
}

internal fun AccountType.label() = when (this) {
    AccountType.ASSET -> "Asset"
    AccountType.LIABILITY -> "Liability"
    AccountType.INCOME -> "Income"
    AccountType.EXPENSE -> "Expense"
    AccountType.EQUITY -> "Equity"
}

internal fun AccountUsage.label() = when (this) {
    AccountUsage.CREDIT_AND_DEBIT -> "Credit & debit"
    AccountUsage.CREDIT_ONLY -> "Credit only"
    AccountUsage.DEBIT_ONLY -> "Debit only"
}

internal fun AccountError.message() = when (this) {
    AccountError.EMPTY_NAME -> "Enter an account name."
    AccountError.DUPLICATE_NAME -> "An account with this name already exists."
    AccountError.ACCOUNT_NOT_FOUND -> "This account no longer exists."
    AccountError.ACCOUNT_CONFLICT -> "This account changed elsewhere. Reopen it to review the latest type."
}

internal fun AccountsEmptyReason.message() = when (this) {
    AccountsEmptyReason.NO_ACCOUNTS -> "Create your first account to start a ledger."
    AccountsEmptyReason.NO_ENABLED_ACCOUNTS -> "No enabled accounts."
    AccountsEmptyReason.NO_DISABLED_ACCOUNTS -> "No disabled accounts."
    AccountsEmptyReason.NO_FILTER_MATCHES -> "No accounts match these filters."
    AccountsEmptyReason.NO_SEARCH_RESULTS -> "No matching accounts."
}
