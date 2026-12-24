package dev.cwd.accountpal

import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.imports.*
import dev.cwd.accountpal.transactions.TransactionService
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.UUID
import kotlin.test.*

class SmsTests {
	private val today = LocalDate.of(2026, 12, 1)

	@Test
	fun `expense filtering and privacy`() {
		val alert = "Sent Rs.1,200.50 from Example Bank A/c XX2233 to cafe@upi UPI Ref No. 123456789012"
		SmsPrivacy.validate(alert)
		assertEquals("123456789012", SmsPrivacy.paymentRef(alert))
		val cleaned = SmsPrivacy.redact("$alert Available Balance INR 9,999.00 call 9876543210")
		assertTrue(cleaned.contains("1,200.50"))
		assertTrue(cleaned.contains("XX2233"))
		for (value in listOf("cafe@upi", "9,999", "9876543210", "123456789012")) assertFalse(cleaned.contains(value))
		for (text in listOf("OTP 567890 $alert", "Your payment failed INR 99", "Lunch tomorrow?", "INR 50 cashback offer")) {
			assertFailsWith<IllegalArgumentException> { SmsPrivacy.validate(text) }
		}
	}

	@Test
	fun `AI output cannot invent an amount or an account suffix`() {
		val extractor = ExpenseExtractor(ObjectMapper(), "", "", "")
		val alert = "INR 50 spent using Example card XX1234"
		val response = """{"expense":true,"amount":"50","bank":"Example","instrument":"CARD","last4":"6789"}"""
		val expense = assertNotNull(extractor.parse(response, alert, today))
		assertEquals(5000L, expense.amount)
		assertNull(expense.source)
		assertNull(extractor.parse("""{"expense":false}""", alert, today))
		assertFailsWith<IllegalArgumentException> { extractor.parse(response, alert.replace("50", "150"), today) }
	}

	@Test
	fun `Vaadin inbox renders processing and review rows with mappings`() {
		val inbox = Mockito.mock(Inbox::class.java)
		val accounts = Mockito.mock(AccountService::class.java)
		val transactions = Mockito.mock(TransactionService::class.java)
		val bank = Account(UUID.randomUUID(), "Bank", true, AccountUsage.CREDIT_ONLY)
		val mapping = Mapping(UUID.randomUUID(), "SOURCE", "EXAMPLE CARD •1234", bank.id)
		val draft = Draft(UUID.randomUUID(), today, 12550, mapping.label, "Cafe", bank.id, null, true, false)
		val pending = draft.copy(id = UUID.randomUUID(), amountInPaisa = null, retrying = true)
		Mockito.`when`(inbox.list()).thenReturn(InboxContents(listOf(draft, pending), listOf(mapping)))
		Mockito.`when`(accounts.listAccounts()).thenReturn(listOf(bank))
		val view = InboxView(inbox, accounts, transactions)
		val text = view.element.textRecursively
		assertContains(text, "Cafe")
		assertContains(text, "₹125.50")
		assertContains(text, "Possible duplicate")
		assertContains(text, "Waiting for AI")
		assertContains(text, "Saved mappings")
		Mockito.verifyNoInteractions(transactions)
	}
}
