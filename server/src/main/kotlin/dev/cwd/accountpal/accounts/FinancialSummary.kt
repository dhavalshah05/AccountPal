package dev.cwd.accountpal.accounts

import java.math.BigInteger
import java.util.UUID

data class ReportRow(
	val id: UUID,
	val accountType: AccountType?,
	val balance: AccountBalance,
	val activity: BigInteger,
	val hasActivity: Boolean,
) {
	fun reportBalance(): AccountBalance = when (accountType) {
		AccountType.INCOME, AccountType.EXPENSE -> AccountBalance(balance.name, activity)
		else -> balance
	}
}

data class ExpenseRow(val id: UUID, val name: String, val amount: BigInteger)

class FinancialSummary(rows: List<ReportRow>) {
	private val byType = rows.groupBy { requireNotNull(it.accountType) { "Finish account setup first." } }

	val balances = rows.map { it.reportBalance() }
	val breakdown = byType[AccountType.EXPENSE].orEmpty()
		.filter { it.hasActivity }
		.map { ExpenseRow(it.id, it.balance.name, it.activity) }
	val expenses = breakdown.sumOf { it.amount }
	val income = -byType[AccountType.INCOME].orEmpty().sumOf { it.activity }
	val savings = income - expenses
	val assets = closingTotal(AccountType.ASSET)
	val liabilities = -closingTotal(AccountType.LIABILITY)
	val netWorth = assets - liabilities

	private fun closingTotal(type: AccountType) = byType[type].orEmpty().sumOf { it.balance.netInPaisa }
}
