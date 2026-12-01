package dev.cwd.accountpal.transactions

import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.LocalDate

@Service
class TransactionService {
	fun listTransactions(): List<Transaction> = listOf(
		sampleTransaction("2026-11-30", "849.00", "Checking", "Utilities", "Internet bill"),
		sampleTransaction("2026-11-29", "2450.75", "Credit Card", "Groceries", "Weekly groceries"),
		sampleTransaction("2026-11-27", "12000.00", "Checking", "Savings", "Monthly savings transfer"),
		sampleTransaction("2026-11-24", "1680.50", "Checking", "Credit Card", "Card repayment"),
		sampleTransaction("2026-11-22", "480.00", "Cash", "Dining", "Lunch"),
		sampleTransaction("2026-11-19", "725.00", "Checking", "Transport", "Fuel"),
		sampleTransaction("2026-11-15", "72000.00", "Salary", "Checking", "November salary"),
		sampleTransaction("2026-11-12", "245.50", "Credit Card", "Groceries", "Household supplies"),
	)

	private fun sampleTransaction(
		date: String,
		amount: String,
		creditAccount: String,
		debitAccount: String,
		description: String,
	): Transaction {
		val amountOnEachSide = BigDecimal(amount)
		return Transaction(LocalDate.parse(date), amountOnEachSide, creditAccount, amountOnEachSide, debitAccount, description)
	}
}
