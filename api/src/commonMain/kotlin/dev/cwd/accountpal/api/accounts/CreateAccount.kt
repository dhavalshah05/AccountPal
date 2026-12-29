package dev.cwd.accountpal.api.accounts

data class CreateAccount(
    val name: String,
    val accountType: AccountType,
    val enabled: Boolean = true,
    val usage: AccountUsage = AccountUsage.CREDIT_AND_DEBIT,
) {
    val trimmedName: String get() = name.trim()

    fun validate(): AccountError? = if (trimmedName.isEmpty()) AccountError.EMPTY_NAME else null
}
