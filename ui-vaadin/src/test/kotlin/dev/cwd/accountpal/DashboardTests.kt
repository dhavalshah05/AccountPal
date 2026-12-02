package dev.cwd.accountpal

import com.vaadin.flow.router.QueryParameters
import dev.cwd.accountpal.accounts.LedgerDateRange
import dev.cwd.accountpal.home.ui.DashboardPeriod
import dev.cwd.accountpal.home.ui.DashboardSelection
import dev.cwd.accountpal.transactions.ui.RupeeFormatter
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DashboardTests {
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
