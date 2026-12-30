package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.implementation.accounts.FakeAccountsRepository
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class FakeTransactionsRepositoryTest {
    private val bank = Account("1", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val food = Account("2", "Food", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val salary = Account("3", "Salary", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY)
    private val disabled = bank.copy(id = "4", name = "Old wallet", enabled = false)
    private val fixedClock = object : Clock {
        override fun now() = Instant.parse("2026-12-01T12:00:00Z")
    }
    private val database = InMemoryDatabase(listOf(bank, food, salary, disabled), fixedClock)
    private val accounts = FakeAccountsRepository(database)
    private val repository = FakeTransactionsRepository(database)
    private val date = LocalDate.parse("2026-12-01")
    private val input = TransactionInput(date, 12500L, bank.id, food.id, "Lunch")
    private val success = RepositoryResult.Success(Unit)

    private suspend fun transactions(range: DateRange = DateRange()): List<Transaction> =
        assertIs<RepositoryResult.Success<List<Transaction>>>(repository.getTransactions(range)).data

    private suspend fun createOne(): Transaction {
        assertEquals(success, repository.createTransaction(input))
        return transactions().single()
    }

    private suspend fun delete(transaction: Transaction): TransactionDeletion =
        assertIs<RepositoryResult.Success<TransactionDeletion>>(repository.deleteTransaction(transaction)).data

    @Test
    fun resolvesNewAccountsFromTheSameSessionAndPreservesExactAmounts() = runTest {
        accounts.createAccount(CreateAccount("Cash", AccountType.ASSET))
        val all = assertIs<RepositoryResult.Success<List<Account>>>(accounts.getAccounts()).data
        val cash = all.single { it.name == "Cash" }
        val entry = input.copy(creditAccountId = cash.id, amountInPaisa = Long.MAX_VALUE, description = "  Lunch  ")
        assertEquals(success, repository.createTransaction(entry))

        val saved = transactions().single()
        assertEquals(
            Transaction(saved.id, date, Long.MAX_VALUE, cash.id, "Cash", food.id, "Food", "Lunch"),
            saved,
        )
    }

    @Test
    fun rejectsNonPositiveAmountsOnCreateAndUpdate() = runTest {
        val invalid = input.copy(amountInPaisa = 0)
        val failure = RepositoryResult.Failure(TransactionError.INVALID_AMOUNT)
        assertEquals(failure, repository.createTransaction(invalid))
        val original = createOne()
        assertEquals(failure, repository.updateTransaction(original, invalid))
        assertEquals(original, transactions().single())
    }

    @Test
    fun rejectsMissingDisabledAndWrongSideAccounts() = runTest {
        for (id in listOf("", "missing", disabled.id, food.id)) {
            assertEquals(
                RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT),
                repository.createTransaction(input.copy(creditAccountId = id)),
            )
        }
        for (id in listOf(" ", "missing", disabled.id, salary.id)) {
            assertEquals(
                RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT),
                repository.createTransaction(input.copy(debitAccountId = id)),
            )
        }
        assertTrue(transactions().isEmpty())
    }

    @Test
    fun allowsTheSameEligibleAccountOnBothSides() = runTest {
        assertEquals(success, repository.createTransaction(input.copy(debitAccountId = bank.id)))
        val saved = transactions().single()
        assertEquals(bank.name, saved.creditAccountName)
        assertEquals(bank.name, saved.debitAccountName)
    }

    @Test
    fun accountChangesAffectNewSelectionsButExistingSidesCanBeRetained() = runTest {
        val original = createOne()
        val disableBank = UpdateAccount(bank.accountType, bank.accountType, false, bank.usage)
        val restrictFood = UpdateAccount(food.accountType, food.accountType, true, AccountUsage.CREDIT_ONLY)
        assertEquals(success, accounts.updateAccount(bank.id, disableBank))
        assertEquals(success, accounts.updateAccount(food.id, restrictFood))

        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT), repository.createTransaction(input))
        assertEquals(
            RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT),
            repository.createTransaction(input.copy(creditAccountId = salary.id)),
        )
        assertEquals(
            RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT),
            repository.updateTransaction(original, input.copy(debitAccountId = bank.id)),
        )
        assertEquals(
            RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT),
            repository.updateTransaction(original, input.copy(creditAccountId = disabled.id)),
        )
        assertEquals(success, repository.updateTransaction(original, input.copy(description = "  Dinner  ")))
        assertEquals(original.copy(description = "Dinner"), transactions().single())
    }

    @Test
    fun updateResolvesNewNamesAndPreservesIdentity() = runTest {
        val original = createOne()
        val nextDay = LocalDate.parse("2026-12-02")
        val changes = TransactionInput(nextDay, 999L, salary.id, bank.id)
        assertEquals(success, repository.updateTransaction(original, changes))
        assertEquals(
            Transaction(original.id, nextDay, 999L, salary.id, salary.name, bank.id, bank.name, ""),
            transactions().single(),
        )
    }

    @Test
    fun filtersInclusiveDatesAndKeepsCreationOrderAfterEditsAndRestores() = runTest {
        val earlier = LocalDate.parse("2026-11-30")
        val later = LocalDate.parse("2026-12-02")
        val first = createOne()
        repository.createTransaction(input.copy(date = later, description = "Later"))
        repository.createTransaction(input.copy(date = earlier, description = "Earlier"))
        repository.createTransaction(input.copy(description = "Second"))
        repository.updateTransaction(first, input.copy(description = "Edited"))
        val receipt = delete(transactions().single { it.id == first.id })
        repository.restoreTransaction(receipt)

        assertEquals(listOf("Later", "Second", "Edited", "Earlier"), transactions().map { it.description })
        assertEquals(listOf("Second", "Edited"), transactions(DateRange(date, date)).map { it.description })
        assertEquals(3, transactions(DateRange(start = date)).size)
        assertEquals(3, transactions(DateRange(end = date)).size)
        assertEquals(
            RepositoryResult.Failure(TransactionError.INVALID_DATE_RANGE),
            repository.getTransactions(DateRange(later, earlier)),
        )
    }

    @Test
    fun rejectsStaleEditsAndDeletesIncludingNameOnlyDifferences() = runTest {
        val original = createOne()
        val conflict = RepositoryResult.Failure(TransactionError.TRANSACTION_CONFLICT)
        assertEquals(conflict, repository.deleteTransaction(original.copy(creditAccountName = "Wallet")))
        assertEquals(conflict, repository.updateTransaction(original.copy(debitAccountName = "Other"), input))
        val changes = input.copy(amountInPaisa = 5000)
        assertEquals(success, repository.updateTransaction(original, changes))
        assertEquals(conflict, repository.updateTransaction(original, input))
        assertEquals(conflict, repository.deleteTransaction(original))
        assertEquals(original.copy(amountInPaisa = 5000), transactions().single())
    }

    @Test
    fun competingUpdatesCannotBothReplaceTheSameSnapshot() = runTest {
        val original = createOne()
        val first = async { repository.updateTransaction(original, input.copy(description = "First")) }
        val second = async { repository.updateTransaction(original, input.copy(description = "Second")) }
        val results = listOf(first.await(), second.await())
        assertEquals(1, results.count { it == success })
        assertEquals(1, results.count { it == RepositoryResult.Failure(TransactionError.TRANSACTION_CONFLICT) })
    }

    @Test
    fun undoMatchesOnlyTheLatestDeletionEvenWhenTheClockIsFrozen() = runTest {
        val original = createOne()
        val first = delete(original)
        assertEquals(original.id, first.transactionId)
        assertTrue(transactions().isEmpty())
        val missing = RepositoryResult.Failure(TransactionError.TRANSACTION_NOT_FOUND)
        assertEquals(missing, repository.updateTransaction(original, input))
        assertEquals(missing, repository.deleteTransaction(original))

        val unavailable = RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE)
        assertEquals(unavailable, repository.restoreTransaction(first.copy(transactionId = "missing")))
        assertEquals(unavailable, repository.restoreTransaction(first.copy(deletedAt = "wrong")))
        assertEquals(success, repository.restoreTransaction(first))
        assertEquals(original, transactions().single())
        assertEquals(unavailable, repository.restoreTransaction(first))

        val second = delete(original)
        assertNotEquals(first.deletedAt, second.deletedAt)
        assertEquals(unavailable, repository.restoreTransaction(first))
        assertTrue(transactions().isEmpty())
        assertEquals(success, repository.restoreTransaction(second))
        assertEquals(original, transactions().single())
    }

    @Test
    fun sessionsCannotReadEditDeleteOrRestoreEachOthersTransactions() = runTest {
        val original = createOne()
        val other = FakeTransactionsRepository(InMemoryDatabase(listOf(bank, food)))
        val missing = RepositoryResult.Failure(TransactionError.TRANSACTION_NOT_FOUND)
        assertTrue(assertIs<RepositoryResult.Success<List<Transaction>>>(other.getTransactions()).data.isEmpty())
        assertEquals(missing, other.updateTransaction(original, input))
        assertEquals(missing, other.deleteTransaction(original))
        val receipt = delete(original)
        assertEquals(RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE), other.restoreTransaction(receipt))
        assertTrue(transactions().isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun observersCanReadCommittedChangesAndOnlyReceiveRelevantNotifications() = runTest {
        val snapshots = mutableListOf<List<Transaction>>()
        val observer = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.transactionChanges.collect { snapshots.add(transactions()) }
        }
        accounts.createAccount(CreateAccount("Cash", AccountType.ASSET))
        repository.createTransaction(input.copy(amountInPaisa = 0))
        repository.createTransaction(input.copy(creditAccountId = disabled.id))
        assertTrue(snapshots.isEmpty())

        val original = createOne()
        val updated = original.copy(description = "Dinner")
        repository.updateTransaction(original, input.copy(description = updated.description))
        repository.deleteTransaction(original)
        val receipt = delete(updated)
        repository.deleteTransaction(updated)
        repository.restoreTransaction(receipt)
        repository.restoreTransaction(receipt)
        assertEquals(
            listOf(listOf(original), listOf(updated), listOf(updated), emptyList(), emptyList(), listOf(updated)),
            snapshots,
        )
        observer.cancel()
    }
}
