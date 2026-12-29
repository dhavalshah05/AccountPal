package dev.cwd.accountpal.workspace

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import dev.cwd.accountpal.ui.transactions.form.todayInIndia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class TransactionNavigationTest {
    private val model = WorkspaceViewModel()
    private val date = LocalDate(2026, 12, 28)
    private val range = DateRange(start = date)
    private val create = TransactionFormMode.Create(date)

    @Test
    fun newTransactionUsesIndiaMidnightRegardlessOfDeviceTimeZone() {
        val clock = object : Clock {
            var instant = Instant.parse("2026-12-27T18:29:59Z")
            override fun now() = instant
        }
        assertEquals(LocalDate(2026, 12, 27), todayInIndia(clock))
        clock.instant = Instant.parse("2026-12-27T18:30:00Z")
        assertEquals(date, todayInIndia(clock))
    }

    @Test
    fun onlyTheActiveFormMayCloseItself() {
        model.openTransactionForm(create, range)
        val form = assertIs<Destination.TransactionForm>(model.backStack.last())
        model.openTransactionForm(create, range)
        model.openProfile()
        model.back()
        assertEquals(listOf(Destination.Tabs, form), model.backStack)
        model.closeTransactionForm(form)
        model.openTransactionForm(create, range)
        model.closeTransactionForm(form)
        assertIs<Destination.TransactionForm>(model.backStack.last())
    }

    @Test
    fun editCarriesTheExactSnapshotAndFilterFromTransactions() {
        val original = Transaction("id", date, 25, "a", "Bank", "b", "Food", "Lunch")
        val edit = TransactionFormMode.Edit(original)
        model.selectTab(MainTab.OVERVIEW)
        model.openTransactionForm(edit, range)
        assertEquals(1, model.backStack.size)
        model.selectTab(MainTab.TRANSACTIONS)
        model.openTransactionForm(edit, range)
        val form = assertIs<Destination.TransactionForm>(model.backStack.last())
        assertSame(original, assertIs<TransactionFormMode.Edit>(form.mode).original)
        assertEquals(range, form.range)
        model.closeTransactionForm(form)
        assertEquals(listOf<Destination>(Destination.Tabs), model.backStack)
    }

    @Test
    fun savedNoticeRespectsInclusiveAndOpenEndedFilters() {
        assertEquals("Transaction saved", saveMessage(date, DateRange()))
        assertEquals("Transaction saved", saveMessage(date, DateRange(date, date)))
        assertEquals("Transaction saved. It is outside the selected date range.",
            saveMessage(LocalDate(2026, 12, 27), range))
    }
}
