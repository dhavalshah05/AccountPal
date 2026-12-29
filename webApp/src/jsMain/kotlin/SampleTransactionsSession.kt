@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import dev.cwd.accountpal.implementation.transactions.FakeTransactionsRepository
import kotlinx.datetime.LocalDate

@JsExport
suspend fun createSampleTransactionsSession(startEmpty: Boolean, failTransactionsLoad: Boolean): SampleTransactionsSession {
    val session = SampleTransactionsSession(startEmpty, failTransactionsLoad = failTransactionsLoad)
    if (!startEmpty) {
        for (transaction in sampleTransactions) {
            check(session.transactionsRepository.createTransaction(transaction) is RepositoryResult.Success)
        }
        val disableWallet = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
        check(session.accountsRepository.updateAccount("5", disableWallet) is RepositoryResult.Success)
    }
    return session
}

@JsExport
class SampleTransactionsSession internal constructor(
    startEmpty: Boolean = false,
    failFirstLoad: Boolean = false,
    failTransactionsLoad: Boolean = false,
) {
    private val database = InMemoryDatabase(if (startEmpty) emptyList() else sampleAccounts)
    internal val accountsRepository = SampleAccountsRepository(FakeAccountsRepository(database), failFirstLoad)
    internal val transactionsRepository = SampleTransactionsRepository(FakeTransactionsRepository(database), failTransactionsLoad)

    fun createTransactionsStore(): TransactionsStore = createTransactionsStore(transactionsRepository, accountsRepository)
}

private val sampleAccounts = listOf(
    Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("2", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
    Account("3", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("4", "Investments", AccountType.ASSET, true, AccountUsage.DEBIT_ONLY),
    Account("5", "Old Wallet", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT),
    Account("6", "Salary", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY),
    Account("7", "Travel", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY),
)

private val sampleTransactions = listOf(
    TransactionInput(LocalDate(2026, 12, 1), 85_000_00L, "6", "3", "December salary"),
    TransactionInput(LocalDate(2026, 12, 1), 10_000_00L, "5", "4", "Monthly investment"),
    TransactionInput(LocalDate(2026, 12, 5), 3_000_00L, "3", "1", "ATM withdrawal"),
    TransactionInput(LocalDate(2026, 12, 9), 320_00L, "1", "2"),
    TransactionInput(LocalDate(2026, 12, 9), 1_860_00L, "3", "7", "Train tickets"),
    TransactionInput(LocalDate(2026, 12, 11), 500_00L, "3", "7", "Metro card"),
    TransactionInput(LocalDate(2026, 12, 12), 180_00L, "1", "7", "Taxi fare"),
    TransactionInput(LocalDate(2026, 12, 12), 1_245_50L, "3", "2", "Weekly groceries"),
)
