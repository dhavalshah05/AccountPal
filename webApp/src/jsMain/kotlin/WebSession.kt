@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import dev.cwd.accountpal.implementation.transactions.FakeTransactionsRepository

@JsExport
class WebSession(startEmpty: Boolean = false, failFirstLoad: Boolean = false) {
    private val database = InMemoryDatabase(if (startEmpty) emptyList() else sampleAccounts)
    internal val accountsRepository = SampleAccountsRepository(FakeAccountsRepository(database), failFirstLoad)
    internal val transactionsRepository: TransactionsRepository = FakeTransactionsRepository(database)

    fun createAccountsStore(): AccountsStore = createAccountsStore(accountsRepository)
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
