package dev.cwd.accountpal.implementation

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.inbox.InboxRepository
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.accounts.RemoteAccountsRepository
import dev.cwd.accountpal.implementation.auth.RemoteAuthRepository
import dev.cwd.accountpal.implementation.auth.SessionState
import dev.cwd.accountpal.implementation.auth.SessionStorage
import dev.cwd.accountpal.implementation.inbox.RemoteInboxRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.implementation.reports.RemoteReportsRepository
import dev.cwd.accountpal.implementation.transactions.RemoteTransactionsRepository
import kotlinx.coroutines.flow.MutableSharedFlow

class AppDependencies internal constructor(config: ApiConfig, storage: SessionStorage?) : AutoCloseable {
    constructor(config: ApiConfig) : this(config, null)

    private val session = SessionState()
    private val client = ApiClient(config, onSessionExpired = session::signOut, storage = storage)
    private val authentication = RemoteAuthRepository(client, session)

    val authRepository: AuthRepository = authentication
    val googleSignInRepository: GoogleSignInRepository = authentication
    val accountsRepository: AccountsRepository = RemoteAccountsRepository(client)
    val reportsRepository: ReportsRepository = RemoteReportsRepository(client)
    private val transactionChanges = MutableSharedFlow<Unit>()
    val inboxRepository: InboxRepository = RemoteInboxRepository(client, transactionChanges)
    val transactionsRepository: TransactionsRepository = RemoteTransactionsRepository(client, accountsRepository, transactionChanges)

    // A cold worker must verify the session without changing the foreground login state.
    suspend fun uploadProfile() = authentication.fetchProfile()

    override fun close() = client.close()
}
