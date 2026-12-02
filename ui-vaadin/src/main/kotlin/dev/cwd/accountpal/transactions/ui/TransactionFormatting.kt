package dev.cwd.accountpal.transactions.ui

import java.math.BigDecimal
import java.math.BigInteger
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val TRANSACTION_DATE_PATTERN = "d MMM, yyyy"
internal val transactionDateFormat = DateTimeFormatter.ofPattern(TRANSACTION_DATE_PATTERN, Locale.ENGLISH)

internal class RupeeFormatter {
	private val currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))

	private val balanceFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN")).apply {
		minimumFractionDigits = 0
	}

	fun balanceAmount(netInPaisa: BigInteger): String {
		val amount = BigDecimal(netInPaisa.abs(), 2)
		if (amount.stripTrailingZeros().scale() <= 0) return balanceFormat.format(amount)
		return currencyFormat.format(amount)
	}

	fun balanceSide(netInPaisa: BigInteger): String = when (netInPaisa.signum()) {
		1 -> "Debit"
		-1 -> "Credit"
		else -> ""
	}

	fun balance(netInPaisa: BigInteger): String = "${balanceAmount(netInPaisa)} ${balanceSide(netInPaisa)}".trimEnd()

	fun format(amountInPaisa: Long): String = currencyFormat.format(BigDecimal.valueOf(amountInPaisa, 2))

	fun format(amountInPaisa: BigInteger): String = currencyFormat.format(BigDecimal(amountInPaisa, 2))
}
