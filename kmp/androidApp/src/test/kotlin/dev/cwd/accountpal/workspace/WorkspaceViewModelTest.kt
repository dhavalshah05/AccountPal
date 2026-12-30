package dev.cwd.accountpal.workspace

import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class WorkspaceViewModelTest {
    private val model = WorkspaceViewModel()

    @Test
    fun startsAtTransactionsWithFiveTabs() {
        assertEquals(MainTab.TRANSACTIONS, model.selectedTab)
        assertEquals(listOf("Transactions", "Overview", "Balances", "Accounts", "Inbox"), MainTab.entries.map { it.label })
        assertEquals(listOf(Destination.Tabs), model.backStack)
    }

    @Test
    fun switchingOrReselectingTabsNeverBuildsHistory() {
        MainTab.entries.forEach { tab ->
            model.selectTab(tab)
            model.selectTab(tab)
            assertEquals(tab, model.selectedTab)
            assertEquals(listOf(Destination.Tabs), model.backStack)
            model.back()
            assertEquals(MainTab.TRANSACTIONS, model.selectedTab)
        }
    }

    @Test
    fun profileOpensOnceAndBackReturnsToItsTabBeforeTransactions() {
        model.selectTab(MainTab.ACCOUNTS)
        model.openProfile()
        model.openProfile()
        model.selectTab(MainTab.OVERVIEW)
        assertEquals(listOf(Destination.Tabs, Destination.Profile), model.backStack)
        model.back()
        assertEquals(MainTab.ACCOUNTS, model.selectedTab)
        model.back()
        assertEquals(MainTab.TRANSACTIONS, model.selectedTab)
        assertEquals(listOf(Destination.Tabs), model.backStack)
    }

    @Test
    fun reportSelectionBelongsToOneWorkspace() {
        val totals = model.ledgerTotalsRange
        model.selectTab(MainTab.OVERVIEW)
        model.reportPeriods.selectLifetime()
        model.selectTab(MainTab.BALANCES)
        assertEquals(ReportPeriod.Lifetime, model.reportPeriods.period.value)
        assertSame(totals, model.ledgerTotalsRange)
        val fresh = WorkspaceViewModel()
        assertIs<ReportPeriod.ThisMonth>(fresh.reportPeriods.period.value)
        assertNotSame(totals, fresh.ledgerTotalsRange)
    }

    @Test
    fun avatarHasAFallbackForAbsentOrBlankEmail() {
        assertEquals("D", User("123", "dhaval@example.test").initial())
        assertEquals("P", User("123", null).initial())
        assertEquals("P", User("123", " ").initial())
    }
}
