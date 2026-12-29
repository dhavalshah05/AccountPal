package dev.cwd.accountpal.implementation

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.accounts.RemoteAccountsRepository
import dev.cwd.accountpal.implementation.auth.RemoteAuthRepository
import dev.cwd.accountpal.implementation.auth.SessionState
import dev.cwd.accountpal.implementation.auth.SessionStorage
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.implementation.reports.RemoteReportsRepository
import dev.cwd.accountpal.implementation.transactions.RemoteTransactionsRepository

class AppDependencies internal constructor(config: ApiConfig, storage: SessionStorage?) : AutoCloseable {
    constructor(config: ApiConfig) : this(config, null)

    private val session = SessionState()
    private val client = ApiClient(config, onSessionExpired = session::signOut, storage = storage)
    private val authentication = RemoteAuthRepository(client, session)

    val authRepository: AuthRepository = authentication
    val googleSignInRepository: GoogleSignInRepository = authentication
    val accountsRepository: AccountsRepository = RemoteAccountsRepository(client)
    val reportsRepository: ReportsRepository = RemoteReportsRepository(client)
    val transactionsRepository: TransactionsRepository = RemoteTransactionsRepository(client, accountsRepository)

    override fun close() = client.close()
}
