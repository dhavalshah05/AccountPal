package dev.cwd.accountpal.api.accounts

data class UpdateAccount(
    val accountType: AccountType,
    val previousType: AccountType,
    val enabled: Boolean,
    val usage: AccountUsage,
)
