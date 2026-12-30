package dev.cwd.accountpal.accounts

import java.math.BigInteger
import java.util.UUID

enum class AccountType { ASSET, LIABILITY, INCOME, EXPENSE, EQUITY }

enum class AccountUsage(val allowsCredit: Boolean, val allowsDebit: Boolean) {
	CREDIT_ONLY(true, false),
	DEBIT_ONLY(false, true),
	CREDIT_AND_DEBIT(true, true),
}

data class Account(
	val id: UUID,
	val name: String,
	val enabled: Boolean,
	val usage: AccountUsage,
	val accountType: AccountType?,
) {
	val canCredit: Boolean get() = enabled && usage.allowsCredit
	val canDebit: Boolean get() = enabled && usage.allowsDebit
}

data class AccountBalance(val name: String, val netInPaisa: BigInteger)
