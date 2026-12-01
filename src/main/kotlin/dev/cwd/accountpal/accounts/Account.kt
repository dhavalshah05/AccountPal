package dev.cwd.accountpal.accounts

enum class AccountUsage(val allowsCredit: Boolean, val allowsDebit: Boolean) {
	CREDIT_ONLY(true, false),
	DEBIT_ONLY(false, true),
	CREDIT_AND_DEBIT(true, true),
}

data class Account(
	val name: String,
	val enabled: Boolean,
	val usage: AccountUsage,
) {
	val canCredit: Boolean get() = enabled && usage.allowsCredit
	val canDebit: Boolean get() = enabled && usage.allowsDebit
}
