package dev.cwd.accountpal.transactions

import java.math.BigDecimal
import java.time.LocalDate

data class Transaction(
	val date: LocalDate,
	val creditAmount: BigDecimal,
	val creditAccount: String,
	val debitAmount: BigDecimal,
	val debitAccount: String,
	val description: String,
)
