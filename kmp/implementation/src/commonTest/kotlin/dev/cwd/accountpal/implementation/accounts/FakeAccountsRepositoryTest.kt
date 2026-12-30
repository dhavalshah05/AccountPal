package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class FakeAccountsRepositoryTest {
    private val repository = FakeAccountsRepository(InMemoryDatabase())

    private suspend fun accounts(): List<Account> =
        assertIs<RepositoryResult.Success<List<Account>>>(repository.getAccounts()).data

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun notifiesActiveObserversAfterWritesButSkipsInvalidNamesAndUnknownAccounts() = runTest {
        repository.createAccount(CreateAccount("Cash", AccountType.ASSET))
        val snapshots = mutableListOf<List<Account>>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(dispatcher) {
            repository.accountChanges.collect { snapshots.add(accounts()) }
        }
        var otherObserverCount = 0
        backgroundScope.launch(dispatcher) {
            repository.accountChanges.collect { otherObserverCount++ }
        }

        val changes = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.DEBIT_ONLY)
        repository.createAccount(CreateAccount("Wallet", AccountType.ASSET))
        val created = accounts()
        repository.createAccount(CreateAccount("wallet", AccountType.EXPENSE))
        repository.createAccount(CreateAccount("  ", AccountType.ASSET))
        repository.updateAccount("missing", changes)
        repository.updateAccount(created.last().id, changes)
        assertEquals(listOf(created, accounts()), snapshots)
        assertEquals(2, otherObserverCount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun typeChangeAndConflictBothNotifyButOnlyTheFirstEditIsStored() = runTest {
        repository.createAccount(CreateAccount("Wallet", AccountType.ASSET))
        val original = accounts().single()
        val snapshots = mutableListOf<Account>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.accountChanges.collect { snapshots.add(accounts().single()) }
        }

        val edit = UpdateAccount(AccountType.EXPENSE, AccountType.ASSET, false, AccountUsage.DEBIT_ONLY)
        assertEquals(RepositoryResult.Success(Unit), repository.updateAccount(original.id, edit))
        val updated = original.copy(accountType = AccountType.EXPENSE, enabled = false, usage = AccountUsage.DEBIT_ONLY)
        assertEquals(updated, accounts().single())

        val stale = UpdateAccount(AccountType.INCOME, AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)
        val conflict = RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT)
        assertEquals(conflict, repository.updateAccount(original.id, stale))
        assertEquals(conflict, repository.updateAccount(original.id, stale.copy(accountType = AccountType.ASSET)))
        assertEquals(updated, accounts().single())
        assertEquals(listOf(updated, updated, updated), snapshots)
    }

    @Test
    fun listingRetainsTheTypeOfEveryCreatedAccount() = runTest {
        for (type in AccountType.entries) {
            repository.createAccount(CreateAccount(type.name, type))
        }

        assertEquals(AccountType.entries.toSet(), accounts().map { it.accountType }.toSet())
    }

    @Test
    fun rejectsDuplicatesAfterTrimmingAndIgnoringCase() = runTest {
        repository.createAccount(CreateAccount(" Cash ", AccountType.ASSET, usage = AccountUsage.CREDIT_ONLY))

        val result = repository.createAccount(CreateAccount("  cASH ", AccountType.ASSET))

        assertEquals(RepositoryResult.Failure(AccountError.DUPLICATE_NAME), result)
        val original = accounts().single()
        assertEquals("Cash", original.name)
        assertEquals(AccountUsage.CREDIT_ONLY, original.usage)
    }

    @Test
    fun disablingAnAccountDoesNotReleaseItsName() = runTest {
        repository.createAccount(CreateAccount("Wallet", AccountType.ASSET))
        val original = accounts().single()
        val changes = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.DEBIT_ONLY)
        repository.updateAccount(original.id, changes)

        val result = repository.createAccount(CreateAccount("Wallet", AccountType.ASSET))

        assertEquals(RepositoryResult.Failure(AccountError.DUPLICATE_NAME), result)
        assertEquals(original.copy(enabled = false, usage = AccountUsage.DEBIT_ONLY), accounts().single())
    }

    @Test
    fun acceptsDistinctNamesAndListsThemInOrder() = runTest {
        repository.createAccount(CreateAccount("Cash Box", AccountType.ASSET))
        val result = repository.createAccount(CreateAccount("Cash", AccountType.ASSET))

        assertEquals(RepositoryResult.Success(Unit), result)
        assertEquals(listOf("Cash", "Cash Box"), accounts().map { it.name })
    }

    @Test
    fun rejectsBlankNamesWithoutSavingThem() = runTest {
        val result = repository.createAccount(CreateAccount(" \t ", AccountType.ASSET))

        assertEquals(RepositoryResult.Failure(AccountError.EMPTY_NAME), result)
        assertTrue(accounts().isEmpty())
    }

    @Test
    fun separateSessionsCanUseTheSameName() = runTest {
        repository.createAccount(CreateAccount("Cash", AccountType.ASSET))
        val otherSession = FakeAccountsRepository(InMemoryDatabase())

        assertEquals(RepositoryResult.Success(Unit), otherSession.createAccount(CreateAccount("Cash", AccountType.ASSET)))
    }

    @Test
    fun updatingAnUnknownAccountReturnsNotFound() = runTest {
        val changes = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.CREDIT_ONLY)
        val result = repository.updateAccount("missing", changes)

        assertEquals(RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND), result)
    }
}
