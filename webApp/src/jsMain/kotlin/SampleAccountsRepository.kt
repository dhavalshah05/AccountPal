import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.delay

internal class SampleAccountsRepository(
    private val accounts: AccountsRepository,
    var failNextLoad: Boolean,
) : AccountsRepository by accounts {
    var slowNextLoad = false

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        val slow = slowNextLoad
        val fail = failNextLoad
        slowNextLoad = false
        failNextLoad = false
        delay(if (slow) 2500L else 350L)
        if (fail) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return accounts.getAccounts()
    }
}
