package dev.cwd.accountpal.workspace

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReportNavigationTest {
    private val model = WorkspaceViewModel()
    private val start = LocalDate(2026, 1, 1)
    private val end = LocalDate(2026, 1, 7)

    private val range = DateRange(start, end)
    private val zero = ReportAmount.ZERO
    private val summary = FinancialSummary(zero, zero, zero, zero, zero, zero, emptyList(), emptyList())

    @Test
    fun overviewExpenseOpensLedgerDirectlyAndReturnsToOverview() {
        model.selectTab(MainTab.OVERVIEW)
        model.reportPeriods.applyCustomRange(start, end)
        model.openLedger("Food")
        val ledger = assertIs<Destination.AccountLedger>(model.backStack.last())
        assertEquals(AccountLedgerMode.Report(range), ledger.mode)
        assertEquals("Food", ledger.name)
        model.back()
        assertSame(Destination.Tabs, model.backStack.single())
        assertEquals(MainTab.OVERVIEW, model.selectedTab)
        assertFalse(model.consumeOverviewRefresh())
    }

    @Test
    fun breakdownKeepsItsSnapshotAndLedgerPopsOneLevelAtATime() {
        model.openBreakdown(FinancialMetric.INCOME, summary, range)
        assertSame(Destination.Tabs, model.backStack.single())
        model.selectTab(MainTab.OVERVIEW)
        model.openBreakdown(FinancialMetric.NET_WORTH, summary, range)
        model.openBreakdown(FinancialMetric.ASSETS, summary, range)
        val page = assertIs<Destination.MetricBreakdown>(model.backStack.last())
        assertEquals(FinancialMetric.NET_WORTH, page.metric)
        assertSame(summary, page.summary)
        model.reportPeriods.selectLifetime()
        assertEquals(range, page.range)
        val throughEnd = DateRange(end = end)
        model.openBreakdownLedger(page, "Bank", throughEnd)
        model.openBreakdownLedger(page, "Card", throughEnd)
        model.refreshOverviewFrom(page)
        assertEquals(3, model.backStack.size)
        val ledger = assertIs<Destination.AccountLedger>(model.backStack.last())
        assertEquals(AccountLedgerMode.Report(throughEnd), ledger.mode)
        assertEquals("Bank", ledger.name)
        model.back()
        assertSame(page, model.backStack.last())
        model.back()
        assertSame(Destination.Tabs, model.backStack.single())
        assertFalse(model.consumeOverviewRefresh())
    }

    @Test
    fun onlyTheCurrentBreakdownCanRequestOneRefresh() {
        model.selectTab(MainTab.OVERVIEW)
        model.openBreakdown(FinancialMetric.EXPENSES, summary, range)
        val old = assertIs<Destination.MetricBreakdown>(model.backStack.last())
        model.back()
        model.openBreakdown(FinancialMetric.EXPENSES, summary, range)
        val current = assertIs<Destination.MetricBreakdown>(model.backStack.last())
        model.openBreakdownLedger(old, "Food", range)
        model.refreshOverviewFrom(old)
        assertSame(current, model.backStack.last())
        assertFalse(model.consumeOverviewRefresh())
        model.refreshOverviewFrom(current)
        model.refreshOverviewFrom(current)
        assertSame(Destination.Tabs, model.backStack.single())
        assertEquals(MainTab.OVERVIEW, model.selectedTab)
        assertTrue(model.consumeOverviewRefresh())
        assertFalse(model.consumeOverviewRefresh())
    }

    @Test
    fun balancesCapturesTheRangeAndBackKeepsTheSourceTab() {
        model.selectTab(MainTab.BALANCES)
        model.reportPeriods.applyCustomRange(start, end)
        model.openLedger("Bank")
        val ledger = assertIs<Destination.AccountLedger>(model.backStack.last())
        model.reportPeriods.selectLifetime()
        model.openLedger("Card")
        model.selectTab(MainTab.ACCOUNTS)
        assertEquals("Bank", ledger.name)
        assertEquals(AccountLedgerMode.Report(DateRange(start, end)), ledger.mode)
        assertSame(ledger, model.backStack.last())
        model.back()
        assertSame(Destination.Tabs, model.backStack.single())
        assertEquals(MainTab.BALANCES, model.selectedTab)
        model.openLedger("Bank")
        val next = assertIs<Destination.AccountLedger>(model.backStack.last())
        assertNotSame(ledger, next)
        assertEquals(AccountLedgerMode.Report(DateRange()), next.mode)
    }

    @Test
    fun transactionAndProfileScreensCannotOpenLedger() {
        model.openLedger("Bank")
        assertSame(Destination.Tabs, model.backStack.single())
        model.selectTab(MainTab.ACCOUNTS)
        model.reportPeriods.applyCustomRange(start, end)
        model.openProfile()
        model.openLedger("Bank")
        assertSame(Destination.Profile, model.backStack.last())
        model.back()
        model.openLedger("Bank")
        val ledger = assertIs<Destination.AccountLedger>(model.backStack.last())
        assertEquals(AccountLedgerMode.FullHistory, ledger.mode)
        model.back()
        assertEquals(MainTab.ACCOUNTS, model.selectedTab)
    }
}
