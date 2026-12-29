@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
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
