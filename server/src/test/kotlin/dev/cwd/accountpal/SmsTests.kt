package dev.cwd.accountpal

import dev.cwd.accountpal.imports.ExpenseExtractor
import dev.cwd.accountpal.imports.FixtureExtractor
import dev.cwd.accountpal.imports.SmsPrivacy
import org.junit.jupiter.api.Test
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import kotlin.test.*

class SmsTests {
	private val today = LocalDate.of(2026, 12, 1)

	@Test
	fun `fixture extraction needs no provider and allows a missing amount`() {
		val extractor = FixtureExtractor()
		val expense = extractor.extract("Paid INR 1,250.50", today)
		assertEquals(125050L, expense.amount)
		assertEquals(today, expense.date)
		assertEquals("Demo merchant", expense.merchant)
		assertNull(extractor.extract("Payment complete", today).amount)
	}

	@Test
	fun `payment reference and privacy`() {
		val alert = "Sent Rs.1,200.50 from Example Bank A/c XX2233 to cafe@upi UPI Ref No. 123456789012"
		assertEquals("123456789012", SmsPrivacy.paymentRef(alert))
		val cleaned = SmsPrivacy.redact("$alert Available Balance INR 9,999.00 call 9876543210")
		assertTrue(cleaned.contains("1,200.50"))
		assertTrue(cleaned.contains("XX2233"))
		for (value in listOf("cafe@upi", "9,999", "9876543210", "123456789012")) assertFalse(cleaned.contains(value))
	}

	@Test
	fun `AI output cannot invent an amount or an account suffix`() {
		val extractor = ExpenseExtractor(ObjectMapper(), "", "", "")
		val alert = "INR 50 spent using Example card XX1234"
		val response = """{"expense":true,"amount":"50","bank":"Example","instrument":"CARD","last4":"6789"}"""
		val expense = assertNotNull(extractor.parse(response, alert, today))
		assertEquals(5000L, expense.amount)
		assertNull(expense.source)
		assertNull(extractor.parse("""{"expense":false}""", alert, today).amount)
		assertNull(extractor.parse(response, alert.replace("50", "150"), today).amount)
		assertEquals(5000L, extractor.parse(response, "Cafe 50", today).amount)
	}
}
