package dev.cwd.accountpal.api.accounts

data class Account(
    val id: String,
    val name: String,
    val accountType: AccountType,
    val enabled: Boolean,
    val usage: AccountUsage,
) {
    val canCredit: Boolean get() = enabled && usage.allowsCredit
    val canDebit: Boolean get() = enabled && usage.allowsDebit
}
