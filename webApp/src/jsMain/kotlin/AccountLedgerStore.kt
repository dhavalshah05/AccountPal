@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerViewModel

@JsExport
typealias AccountLedgerStore = ScreenStore<AccountLedgerSnapshot, AccountLedgerActions>

internal fun createLedgerStore(
    name: String,
    mode: AccountLedgerMode,
    reports: ReportsRepository,
    totalsRange: LedgerTotalsRange,
): AccountLedgerStore {
    val model = AccountLedgerViewModel(name, mode, reports, totalsRange)
    return screenStore(
        state = model.state,
        actions = AccountLedgerActions(model),
        onClose = model::close,
        toSnapshot = ::AccountLedgerSnapshot,
    )
}

@JsExport
class AccountLedgerActions internal constructor(private val model: AccountLedgerViewModel) {
    fun applyTotalsRange(start: String, end: String): Boolean {
        val range = parseDateRange(start, end) ?: return false
        return model.applyTotalsRange(range)
    }

    fun clearTotalsRange() = model.clearTotalsRange()
    fun refresh() = model.refresh()
    fun retry() = model.retry()
    fun dismissRefreshError() = model.dismissRefreshError()
}
