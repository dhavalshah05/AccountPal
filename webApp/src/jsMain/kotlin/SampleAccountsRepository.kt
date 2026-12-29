import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import kotlinx.coroutines.delay

internal class SampleAccountsRepository(
    private var seedAccounts: Boolean,
    var failNextLoad: Boolean,
    private val accounts: FakeAccountsRepository = FakeAccountsRepository(),
) : AccountsRepository by accounts {
    var slowNextLoad = false

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        val slow = slowNextLoad
        val fail = failNextLoad
        slowNextLoad = false
        failNextLoad = false
        delay(if (slow) 2500L else 350L)
        if (fail) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        if (seedAccounts) populate()
        return accounts.getAccounts()
    }

    private suspend fun populate() {
        accounts.createAccount(CreateAccount("Cash"))
        accounts.createAccount(CreateAccount("Groceries", usage = AccountUsage.DEBIT_ONLY))
        accounts.createAccount(CreateAccount("HDFC Bank"))
        accounts.createAccount(CreateAccount("Investments", usage = AccountUsage.DEBIT_ONLY))
        accounts.createAccount(CreateAccount("Old Wallet", enabled = false))
        accounts.createAccount(CreateAccount("Salary", usage = AccountUsage.CREDIT_ONLY))
        accounts.createAccount(CreateAccount("Travel", usage = AccountUsage.DEBIT_ONLY))
        seedAccounts = false
    }
}
