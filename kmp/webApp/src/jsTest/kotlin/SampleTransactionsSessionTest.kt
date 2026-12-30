import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class SampleTransactionsSessionTest {
    private val date = LocalDate.parse("2026-12-01")

    @Test
    fun accountsAndTransactionsShareOneSessionAndResetTogether() = runTest {
        val session = SampleTransactionsSession(startEmpty = true)
        val accounts = session.accountsRepository
        val transactions = session.transactionsRepository
        accounts.createAccount(CreateAccount("Cash", AccountType.ASSET))
        val cash = assertIs<RepositoryResult.Success<List<Account>>>(accounts.getAccounts()).data.single()
        val input = TransactionInput(date, 100L, cash.id, cash.id)
        assertEquals(RepositoryResult.Success(Unit), transactions.createTransaction(input))

        accounts.updateAccount(cash.id, UpdateAccount(cash.accountType, cash.accountType, false, cash.usage))
        assertEquals(
            RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT),
            transactions.createTransaction(input),
        )
        val saved = assertIs<RepositoryResult.Success<List<Transaction>>>(transactions.getTransactions()).data.single()
        assertEquals(cash.name, saved.creditAccountName)

        val reset = SampleTransactionsSession(startEmpty = true)
        assertTrue(assertIs<RepositoryResult.Success<List<Account>>>(reset.accountsRepository.getAccounts()).data.isEmpty())
        val empty = reset.transactionsRepository.getTransactions()
        assertTrue(assertIs<RepositoryResult.Success<List<Transaction>>>(empty).data.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun savingThroughTheFormRefreshesOnlyTheListingInTheSameSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val listing = SampleTransactionsSession().createTransactionsStore()
        val otherListing = SampleTransactionsSession().createTransactionsStore()
        val form = listing.actions.createTransactionStore()
        try {
            advanceUntilIdle()
            assertEquals(0, transactionCount(listing))
            form.actions.onAmountChanged("10.50")
            form.actions.onDateChanged(date.toString())
            form.actions.onCreditAccountSelected("1")
            form.actions.onDebitAccountSelected("2")
            form.actions.save()
            advanceUntilIdle()

            assertEquals(WebTransactionFormStatus.SAVED, form.getSnapshot().status)
            assertEquals(1, transactionCount(listing))
            otherListing.actions.refresh()
            advanceUntilIdle()
            assertEquals(0, transactionCount(otherListing))
        } finally {
            form.close()
            listing.close()
            otherListing.close()
            Dispatchers.resetMain()
        }
    }

    private fun transactionCount(store: TransactionsStore): Int =
        assertIs<WebTransactionsContent.Loaded>(store.getSnapshot().content).count

    @Test
    fun transactionValidationDoesNotConsumeTheSimulatedAccountLoadFailure() = runTest {
        val session = SampleTransactionsSession(failFirstLoad = true)
        val input = TransactionInput(date, 500L, "1", "2")
        assertEquals(RepositoryResult.Success(Unit), session.transactionsRepository.createTransaction(input))
        assertEquals(
            RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE),
            session.accountsRepository.getAccounts(),
        )
    }
}
