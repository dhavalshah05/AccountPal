package dev.cwd.accountpal.transactions

import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
class TransactionService {
	private val transactions = mutableListOf(
		sampleTransaction("2026-11-30", 84_900, "Checking", "Utilities", "Internet bill"),
		sampleTransaction("2026-11-29", 245_075, "Credit Card", "Groceries", "Weekly groceries"),
		sampleTransaction("2026-11-27", 1_200_000, "Checking", "Savings", "Monthly savings transfer"),
		sampleTransaction("2026-11-24", 168_050, "Checking", "Credit Card", "Card repayment"),
		sampleTransaction("2026-11-22", 48_000, "Cash", "Dining", "Lunch"),
		sampleTransaction("2026-11-19", 72_500, "Checking", "Transport", "Fuel"),
		sampleTransaction("2026-11-15", 7_200_000, "Salary", "Checking", "November salary"),
		sampleTransaction("2026-11-12", 24_550, "Credit Card", "Groceries", "Household supplies"),
	)

	private val accountNames = transactions
		.flatMap { listOf(it.creditAccount, it.debitAccount) }
		.distinct()
		.sorted()

	fun listAccounts(): List<String> = accountNames.toList()

	@Synchronized
	fun listTransactions(): List<Transaction> = transactions.sortedByDescending(Transaction::date)

	@Synchronized
	fun addTransaction(
		date: LocalDate,
		amountInPaisa: Long,
		creditAccount: String,
		debitAccount: String,
		description: String,
	) {
		require(amountInPaisa > 0) {
			"Enter an amount greater than zero."
		}
		require(creditAccount in accountNames && debitAccount in accountNames) {
			"Choose a credit account and a debit account from the list."
		}

		val transaction = Transaction(date, amountInPaisa, creditAccount, amountInPaisa, debitAccount, description.trim())
		transactions.add(0, transaction)
	}

	private fun sampleTransaction(
		date: String,
		amountInPaisa: Long,
		creditAccount: String,
		debitAccount: String,
		description: String,
	): Transaction {
		return Transaction(LocalDate.parse(date), amountInPaisa, creditAccount, amountInPaisa, debitAccount, description)
	}
}
