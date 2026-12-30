package dev.cwd.accountpal.workspace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.inbox.ExpenseDraft
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab

internal class WorkspaceViewModel : ViewModel() {
    val reportPeriods = ReportPeriodState()
    val ledgerTotalsRange = LedgerTotalsRange()

    private var overviewRefreshRequested = false
    private val destinations = mutableStateListOf<Destination>(Destination.Tabs)
    val backStack: List<Destination> get() = destinations
    var selectedTab by mutableStateOf(MainTab.TRANSACTIONS)
        private set

    fun selectTab(tab: MainTab) {
        if (destinations.last() == Destination.Tabs) selectedTab = tab
    }

    fun openProfile() {
        if (destinations.last() == Destination.Tabs) destinations.add(Destination.Profile)
    }

    fun openTransactionForm(mode: TransactionFormMode, range: DateRange) {
        if (destinations.last() != Destination.Tabs || selectedTab != MainTab.TRANSACTIONS) return
        destinations.add(Destination.TransactionForm(mode, range))
    }

    fun openReview(draft: ExpenseDraft) {
        if (destinations.last() != Destination.Tabs || selectedTab != MainTab.INBOX || !draft.readyForReview) return
        destinations.add(Destination.Review(TransactionFormMode.ReviewExpense(draft)))
    }

    fun openAccountForm(original: Account?) {
        if (destinations.last() != Destination.Tabs) return
        val addingFromBalances = selectedTab == MainTab.BALANCES && original == null
        if (selectedTab != MainTab.ACCOUNTS && !addingFromBalances) return
        destinations.add(Destination.AccountForm(original))
    }

    fun openLedger(name: String) {
        if (destinations.last() != Destination.Tabs) return
        val mode = when (selectedTab) {
            MainTab.ACCOUNTS -> AccountLedgerMode.FullHistory
            MainTab.OVERVIEW, MainTab.BALANCES -> AccountLedgerMode.Report(reportPeriods.period.value.range)
            MainTab.TRANSACTIONS, MainTab.INBOX -> return
        }
        destinations.add(Destination.AccountLedger(name, mode))
    }

    fun openBreakdown(metric: FinancialMetric, summary: FinancialSummary, range: DateRange) {
        if (destinations.last() != Destination.Tabs || selectedTab != MainTab.OVERVIEW) return
        destinations.add(Destination.MetricBreakdown(metric, summary, range))
    }

    fun openBreakdownLedger(source: Destination.MetricBreakdown, name: String, range: DateRange) {
        if (destinations.last() != source) return
        destinations.add(Destination.AccountLedger(name, AccountLedgerMode.Report(range)))
    }

    fun refreshOverviewFrom(source: Destination.MetricBreakdown) {
        if (destinations.last() != source) return
        overviewRefreshRequested = true
        back()
    }

    fun consumeOverviewRefresh(): Boolean {
        val requested = overviewRefreshRequested
        overviewRefreshRequested = false
        return requested
    }

    fun closeForm(form: Destination.Form): Boolean {
        if (destinations.last() != form) return false
        destinations.removeAt(destinations.lastIndex)
        return true
    }

    fun back() {
        if (destinations.last() is Destination.Form) return
        if (destinations.size > 1) {
            destinations.removeAt(destinations.lastIndex)
        } else {
            selectedTab = MainTab.TRANSACTIONS
        }
    }
}
