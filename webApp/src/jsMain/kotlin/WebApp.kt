@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.implementation.AppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig

@JsExport
class WebApp {
    private val dependencies = AppDependencies(ApiConfig("/api/mobile/"))
    val auth = createAuthStore(dependencies.authRepository)

    fun createAccountsStore(): AccountsStore = createAccountsStore(dependencies.accountsRepository)

    fun createTransactionsStore(): TransactionsStore =
        createTransactionsStore(dependencies.transactionsRepository, dependencies.accountsRepository)

    fun close() {
        auth.close()
        dependencies.close()
    }
}
