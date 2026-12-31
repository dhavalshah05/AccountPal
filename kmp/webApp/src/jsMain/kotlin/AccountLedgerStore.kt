@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerViewModel
import dev.cwd.accountpal.feature.reports.ledger.LedgerFilter

@JsExport
typealias AccountLedgerStore = ScreenStore<AccountLedgerSnapshot, AccountLedgerActions>

internal fun createLedgerStore(
    name: String,
    mode: AccountLedgerMode,
    reports: ReportsRepository,
    totalsRange: LedgerTotalsRange,
): AccountLedgerStore =
    viewModelScreenStore(
        createViewModel = { AccountLedgerViewModel(name, mode, reports, totalsRange) },
        state = AccountLedgerViewModel::state,
        actions = ::AccountLedgerActions,
        toSnapshot = ::AccountLedgerSnapshot,
    )

@JsExport
class AccountLedgerActions internal constructor(private val model: AccountLedgerViewModel) {
    fun applyTotalsRange(start: String, end: String): Boolean {
        val range = parseDateRange(start, end) ?: return false
        return model.applyTotalsRange(range)
    }

    fun selectFilter(filter: WebLedgerFilter) = model.selectFilter(LedgerFilter.valueOf(filter.name))
    fun clearTotalsRange() = model.clearTotalsRange()
    fun refresh() = model.refresh()
    fun retry() = model.retry()
    fun dismissRefreshError() = model.dismissRefreshError()
}
