package dev.cwd.accountpal.imports

import java.time.LocalDate

internal class FixtureExtractor {
	private val amount = Regex("""(?i)(?:INR|Rs\.?|₹)\s*([\d,]+(?:\.\d{1,2})?)(?![\d.])""")

	fun extract(message: String, received: LocalDate): Expense {
		val value = amount.find(message)?.groupValues?.get(1)?.replace(",", "")
		val paisa = value?.toBigDecimalOrNull()?.movePointRight(2)?.toLongExactOrNull()
		return Expense(received, paisa, "Demo card •1234", "Demo merchant")
	}

	private fun java.math.BigDecimal.toLongExactOrNull() = try {
		longValueExact().takeIf { it > 0 }
	} catch (_: ArithmeticException) {
		null
	}
}
