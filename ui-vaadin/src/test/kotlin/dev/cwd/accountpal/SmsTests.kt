package dev.cwd.accountpal

import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountType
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

	@Test
	fun `Vaadin inbox renders processing and review rows with mappings`() {
		val inbox = Mockito.mock(Inbox::class.java)
		val accounts = Mockito.mock(AccountService::class.java)
		val transactions = Mockito.mock(TransactionService::class.java)
		val bank = Account(UUID.randomUUID(), "Bank", true, AccountUsage.CREDIT_ONLY, AccountType.ASSET)
		val mapping = Mapping(UUID.randomUUID(), "SOURCE", "EXAMPLE CARD •1234", bank.id)
		val draft = Draft(UUID.randomUUID(), today, 12550, mapping.label, "Cafe", bank.id, null, true, false, true)
		val pending = draft.copy(id = UUID.randomUUID(), amountInPaisa = null, retrying = true, readyForReview = false)
		val incomplete = draft.copy(id = UUID.randomUUID(), amountInPaisa = null)
		Mockito.`when`(inbox.list()).thenReturn(InboxContents(listOf(draft, pending, incomplete), listOf(mapping)))
		Mockito.`when`(accounts.listAccounts()).thenReturn(listOf(bank))
		val view = InboxView(inbox, accounts, transactions)
		view.beforeEnter(Mockito.mock(com.vaadin.flow.router.BeforeEnterEvent::class.java))
		val text = view.element.textRecursively
		assertContains(text, "Cafe")
		assertContains(text, "₹125.50")
		assertContains(text, "Possible duplicate")
		assertContains(text, "Waiting for AI")
		assertContains(text, "Enter amount")
		assertContains(text, "Saved mappings")
		Mockito.verifyNoInteractions(transactions)
	}
}
