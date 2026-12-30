package dev.cwd.accountpal.imports

import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
@Profile("inbox-fixture")
class FixtureExtractor : AlertExtractor {
	private val amount = Regex("""(?i)(?:INR|Rs\.?|₹)\s*([\d,]+(?:\.\d{1,2})?)(?![\d.])""")

	override fun extract(message: String, received: LocalDate): Expense {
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
