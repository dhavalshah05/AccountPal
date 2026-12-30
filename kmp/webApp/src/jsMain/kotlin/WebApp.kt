@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.implementation.AppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig

@JsExport
class WebApp {
    private val dependencies = AppDependencies(ApiConfig("/api/mobile/"))
    val auth = createAuthStore(dependencies.authRepository)

    fun createWorkspace() = WebWorkspace(dependencies)

    fun close() {
        auth.close()
        dependencies.close()
    }
}

@JsExport
class WebWorkspace internal constructor(private val dependencies: AppDependencies) {
    private val reportPeriods = ReportPeriodState()
    private val totalsRange = LedgerTotalsRange()

    fun createAccountLedgerStore(name: String): AccountLedgerStore =
        createLedgerStore(name, AccountLedgerMode.FullHistory, dependencies.reportsRepository, totalsRange)

    fun createReportLedgerStore(name: String, start: String, end: String): AccountLedgerStore? {
        val range = parseDateRange(start, end) ?: return null
        return createLedgerStore(name, AccountLedgerMode.Report(range), dependencies.reportsRepository, totalsRange)
    }

    fun createOverviewStore(): OverviewStore = createOverviewStore(
        dependencies.reportsRepository,
        dependencies.accountsRepository,
        dependencies.transactionsRepository,
        reportPeriods,
    )

    fun useCurrentMonth() = reportPeriods.selectThisMonth()

    fun restoreReportPeriod(start: String, end: String) {
        val range = parseDateRange(start, end) ?: return
        if (range.start == null && range.end == null) reportPeriods.selectLifetime()
        else reportPeriods.applyCustomRange(range.start ?: return, range.end ?: return)
    }

    fun createAccountsStore(): AccountsStore = createAccountsStore(dependencies.accountsRepository)

    fun createTransactionsStore(): TransactionsStore =
        createTransactionsStore(dependencies.transactionsRepository, dependencies.accountsRepository)

    fun createBalancesStore(): BalancesStore = createBalancesStore(
        dependencies.reportsRepository,
        dependencies.accountsRepository,
        dependencies.transactionsRepository,
        reportPeriods,
    )
}
