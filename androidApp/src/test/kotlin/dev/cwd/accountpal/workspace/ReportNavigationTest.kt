package dev.cwd.accountpal.workspace

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class ReportNavigationTest {
    private val model = WorkspaceViewModel()
    private val start = LocalDate(2026, 1, 1)
    private val end = LocalDate(2026, 1, 7)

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
    fun onlyAccountAndBalanceRowsCanOpenALedger() {
        model.openLedger("Bank")
        model.selectTab(MainTab.OVERVIEW)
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
