package dev.cwd.accountpal.transactions

import java.time.LocalDate
import java.util.UUID

data class Transaction(
	val id: UUID,
	val date: LocalDate,
	val amountInPaisa: Long,
	val creditAccountId: UUID,
	val creditAccountName: String,
	val debitAccountId: UUID,
	val debitAccountName: String,
	val description: String,
)
