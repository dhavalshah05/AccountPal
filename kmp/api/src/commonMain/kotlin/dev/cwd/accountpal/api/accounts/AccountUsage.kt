package dev.cwd.accountpal.api.accounts

enum class AccountUsage(val allowsCredit: Boolean, val allowsDebit: Boolean) {
    CREDIT_ONLY(true, false),
    DEBIT_ONLY(false, true),
    CREDIT_AND_DEBIT(true, true),
}
