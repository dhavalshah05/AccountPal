import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.delay

internal class SampleAccountsRepository(
    private val accounts: AccountsRepository,
    private var failNextLoad: Boolean,
) : AccountsRepository by accounts {
    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        val fail = failNextLoad
        failNextLoad = false
        delay(350L)
        if (fail) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return accounts.getAccounts()
    }
}
