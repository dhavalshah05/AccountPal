package dev.cwd.accountpal.transactions

import java.time.LocalDate
import java.util.UUID

data class Transaction(
	val date: LocalDate,
	val creditAmountInPaisa: Long,
	val creditAccount: String,
	val debitAmountInPaisa: Long,
	val debitAccount: String,
	val description: String,
	val id: UUID = UUID.randomUUID(),
)
