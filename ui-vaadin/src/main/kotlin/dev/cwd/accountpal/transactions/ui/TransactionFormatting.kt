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

	fun format(amountInPaisa: Long): String = currencyFormat.format(BigDecimal.valueOf(amountInPaisa, 2))

	fun format(amountInPaisa: BigInteger): String = currencyFormat.format(BigDecimal(amountInPaisa, 2))
}
