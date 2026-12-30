package dev.cwd.accountpal.accounts

import java.io.Serializable
import java.math.BigInteger
import java.time.LocalDate
import java.util.UUID

data class AccountLedgerEntry(
	val id: UUID,
	val date: LocalDate,
	val description: String,
	val otherAccount: String,
	val creditInPaisa: Long?,
	val debitInPaisa: Long?,
)

data class LedgerDateRange(val start: LocalDate? = null, val end: LocalDate? = null) : Serializable {
	init {
		require(start == null || end == null || !start.isAfter(end)) {
			"The end date must be on or after the start date."
		}
	}

	fun includes(date: LocalDate): Boolean {
		return (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))
	}
}

data class AccountTotals(val creditInPaisa: BigInteger, val debitInPaisa: BigInteger) {
	val netInPaisa: BigInteger get() = debitInPaisa - creditInPaisa
}

class AccountLedger(val entries: List<AccountLedgerEntry>) {
	fun openingBalance(range: LedgerDateRange): BigInteger {
		val start = range.start ?: return BigInteger.ZERO
		return entries.filter { it.date < start }.sumOf {
			BigInteger.valueOf(it.debitInPaisa ?: 0) - BigInteger.valueOf(it.creditInPaisa ?: 0)
		}
	}

	fun totals(range: LedgerDateRange): AccountTotals {
		var credit = BigInteger.ZERO
		var debit = BigInteger.ZERO
		for (entry in entries) {
			if (range.includes(entry.date)) {
				credit += BigInteger.valueOf(entry.creditInPaisa ?: 0)
				debit += BigInteger.valueOf(entry.debitInPaisa ?: 0)
			}
		}
		return AccountTotals(credit, debit)
	}
}
