import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import kotlinx.coroutines.delay

internal class SampleAccountsRepository(
    seedAccounts: Boolean,
    var failNextLoad: Boolean,
    private val accounts: FakeAccountsRepository = FakeAccountsRepository(
        if (seedAccounts) sampleAccounts else emptyList(),
    ),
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

private val sampleAccounts = listOf(
    Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("2", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
    Account("3", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("4", "Investments", AccountType.ASSET, true, AccountUsage.DEBIT_ONLY),
    Account("5", "Old Wallet", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT),
    Account("6", "Salary", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY),
    Account("7", "Travel", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
)
