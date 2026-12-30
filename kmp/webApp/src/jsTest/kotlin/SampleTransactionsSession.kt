import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import dev.cwd.accountpal.implementation.transactions.FakeTransactionsRepository

internal class SampleTransactionsSession(
    startEmpty: Boolean = false,
    failFirstLoad: Boolean = false,
) {
    private val database = InMemoryDatabase(if (startEmpty) emptyList() else sampleAccounts)
    val accountsRepository: AccountsRepository = SampleAccountsRepository(FakeAccountsRepository(database), failFirstLoad)
    val transactionsRepository: TransactionsRepository = FakeTransactionsRepository(database)

    fun createTransactionsStore(): TransactionsStore = createTransactionsStore(transactionsRepository, accountsRepository)
}

private val sampleAccounts = listOf(
    Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("2", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
    Account("3", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("7", "Travel", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
)
