package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FakeAccountsRepositoryTest {
    private val repository = FakeAccountsRepository()

    private suspend fun accounts(): List<Account> =
        assertIs<RepositoryResult.Success<List<Account>>>(repository.getAccounts()).data

    @Test
    fun rejectsDuplicatesAfterTrimmingAndIgnoringCase() = runTest {
        repository.createAccount(CreateAccount(" Cash ", usage = AccountUsage.CREDIT_ONLY))

        val result = repository.createAccount(CreateAccount("  cASH "))

        assertEquals(RepositoryResult.Failure(AccountError.DUPLICATE_NAME), result)
        val original = accounts().single()
        assertEquals("Cash", original.name)
        assertEquals(AccountUsage.CREDIT_ONLY, original.usage)
    }

    @Test
    fun disablingAnAccountDoesNotReleaseItsName() = runTest {
        repository.createAccount(CreateAccount("Wallet"))
        val original = accounts().single()
        val changes = UpdateAccount(enabled = false, usage = AccountUsage.DEBIT_ONLY)
        repository.updateAccount(original.id, changes)

        val result = repository.createAccount(CreateAccount("Wallet"))

        assertEquals(RepositoryResult.Failure(AccountError.DUPLICATE_NAME), result)
        assertEquals(original.copy(enabled = false, usage = AccountUsage.DEBIT_ONLY), accounts().single())
    }

    @Test
    fun acceptsDistinctNamesAndListsThemInOrder() = runTest {
        repository.createAccount(CreateAccount("Cash Box"))
        val result = repository.createAccount(CreateAccount("Cash"))

        assertEquals(RepositoryResult.Success(Unit), result)
        assertEquals(listOf("Cash", "Cash Box"), accounts().map { it.name })
    }

    @Test
    fun rejectsBlankNamesWithoutSavingThem() = runTest {
        val result = repository.createAccount(CreateAccount(" \t "))

        assertEquals(RepositoryResult.Failure(AccountError.EMPTY_NAME), result)
        assertTrue(accounts().isEmpty())
    }

    @Test
    fun separateSessionsCanUseTheSameName() = runTest {
        repository.createAccount(CreateAccount("Cash"))
        val otherSession = FakeAccountsRepository()

        assertEquals(RepositoryResult.Success(Unit), otherSession.createAccount(CreateAccount("Cash")))
    }

    @Test
    fun updatingAnUnknownAccountReturnsNotFound() = runTest {
        val changes = UpdateAccount(enabled = false, usage = AccountUsage.CREDIT_ONLY)
        val result = repository.updateAccount("missing", changes)

        assertEquals(RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND), result)
    }
}
