package dev.cwd.accountpal.workspace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab

internal class WorkspaceViewModel : ViewModel() {
    val reportPeriods = ReportPeriodState()
    val ledgerTotalsRange = LedgerTotalsRange()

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

    fun back() {
        if (destinations.size > 1) {
            destinations.removeAt(destinations.lastIndex)
        } else {
            selectedTab = MainTab.TRANSACTIONS
        }
    }
}
