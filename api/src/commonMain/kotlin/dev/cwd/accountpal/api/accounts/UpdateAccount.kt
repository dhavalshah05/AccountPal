package dev.cwd.accountpal.api.accounts

data class UpdateAccount(
    val enabled: Boolean,
    val usage: AccountUsage,
)
