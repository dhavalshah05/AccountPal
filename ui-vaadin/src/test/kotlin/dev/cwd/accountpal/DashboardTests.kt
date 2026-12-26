package dev.cwd.accountpal

import com.vaadin.flow.router.BeforeEnterEvent
import com.vaadin.flow.router.QueryParameters
import com.vaadin.flow.spring.security.AuthenticationContext
import dev.cwd.accountpal.accounts.Account
import dev.cwd.accountpal.accounts.AccountBalance
import dev.cwd.accountpal.accounts.AccountService
import dev.cwd.accountpal.accounts.AccountSetup
import dev.cwd.accountpal.accounts.AccountType
import dev.cwd.accountpal.accounts.AccountUsage
import dev.cwd.accountpal.accounts.FinancialSummary
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.accounts.ReportRow
import dev.cwd.accountpal.accounts.ui.AccountSetupView
import dev.cwd.accountpal.home.ui.DashboardPeriod
import dev.cwd.accountpal.home.ui.DashboardSelection
import dev.cwd.accountpal.home.ui.DashboardView
import dev.cwd.accountpal.home.ui.FinancialSummaryPanel
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito

class DashboardTests {
	@Test
	fun `web setup lists disabled accounts and exits when another device finishes`() {
		val accounts = Mockito.mock(AccountService::class.java)
		val auth = Mockito.mock(AuthenticationContext::class.java)
		val event = Mockito.mock(BeforeEnterEvent::class.java)
		val goa = Account(UUID.randomUUID(), "Goa", false, AccountUsage.CREDIT_AND_DEBIT, null)
		Mockito.`when`(accounts.setup()).thenReturn(AccountSetup(2, listOf(goa)), AccountSetup(2, emptyList()))
		val setupView = AccountSetupView(accounts, auth)
		setupView.beforeEnter(event)
		assertContains(setupView.element.textRecursively, "1 of 2 saved")
		assertContains(setupView.element.textRecursively, "Goa (disabled)")
		setupView.beforeEnter(event)
		Mockito.verify(event).forwardTo(DashboardView::class.java)
	}

	@Test
	fun `expense refunds render with a minus sign and do not flip the ledger label`() {
		val refund = (-60025).toBigInteger()
		val balance = AccountBalance("Goa", refund)
		val report = FinancialSummary(listOf(ReportRow(UUID.randomUUID(), AccountType.EXPENSE, balance, refund)))
		val panel = FinancialSummaryPanel(report, LedgerDateRange())
		assertContains(panel.element.textRecursively, "Goa")
		assertContains(panel.element.textRecursively, "-₹600.25")
		assertEquals("₹600.25 Credit", RupeeFormatter().balance(refund))
	}

	@Test
	fun `closing balance labels preserve the side and paise`() {
		val money = RupeeFormatter()
		assertEquals("₹10,000 Debit", money.balance(1_000_000.toBigInteger()))
		assertEquals("₹1,200 Credit", money.balance((-120_000).toBigInteger()))
		assertEquals("₹4,750.50 Debit", money.balance(475_050.toBigInteger()))
		assertEquals("₹0.01 Credit", money.balance((-1).toBigInteger()))
		assertEquals("₹0", money.balance(0.toBigInteger()))
	}

	@Test
	fun `ledger links carry exact selected dates and the account name`() {
		val today = LocalDate.of(2026, 12, 2)
		val month = DashboardSelection.thisMonth(today)
		assertEquals(LedgerDateRange(today.withDayOfMonth(1), today), month.range)
		val selections = listOf(
			month,
			DashboardSelection(DashboardPeriod.LIFETIME, LedgerDateRange()),
			DashboardSelection(DashboardPeriod.CUSTOM, LedgerDateRange()),
			DashboardSelection(DashboardPeriod.CUSTOM, LedgerDateRange(today.minusMonths(2), today)),
		)
		for (selection in selections) {
			val query = selection.parameters("Bank & Cash")
			assertEquals(listOf("Bank & Cash"), query.parameters["account"])
			assertEquals(selection, DashboardSelection.read(query))
		}
	}

	@Test
	fun `custom mode round trips before applying dates and after clearing them`() {
		val custom = DashboardSelection(DashboardPeriod.CUSTOM, LedgerDateRange())
		assertEquals(mapOf("period" to listOf("custom")), custom.parameters().parameters)
		assertEquals(custom, DashboardSelection.read(custom.parameters()))
	}

	@Test
	fun `dated custom ranges require two valid ordered dates`() {
		for (field in listOf("start", "end")) {
			val query = QueryParameters.simple(mapOf("period" to "custom", field to "2026-12-02"))
			assertNull(DashboardSelection.read(query))
		}
		for (end in listOf("", "2026-11-31", "2026-12-01")) {
			val query = QueryParameters.simple(mapOf("period" to "custom", "start" to "2026-12-02", "end" to end))
			assertNull(DashboardSelection.read(query))
		}
	}
}
