import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsStoreTest {
    @Test
    fun resubscribingKeepsTheSameSearchAndSnapshot() {
        val store = createAccountsStore(SampleTransactionsSession().accountsRepository)
        try {
            val searches = mutableListOf<String>()
            val unsubscribe = store.subscribe { searches.add(store.getSnapshot().searchQuery) }
            store.actions.onSearchQueryChanged("Cash")
            unsubscribe()
            store.actions.onSearchQueryChanged("Bank")
            val snapshot = store.getSnapshot()

            store.subscribe { searches.add(store.getSnapshot().searchQuery) }

            assertSame(snapshot, store.getSnapshot())
            assertEquals(listOf("", "Cash", "Bank"), searches)
        } finally {
            store.close()
        }
    }

    @Test
    fun closingAccountFormsStopsEditsAndKeepsTheListingActive() {
        val account = Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
        val listing = createAccountsStore(SampleTransactionsSession().accountsRepository)
        val create = listing.actions.createAccountStore()
        val edit = listing.actions.editAccountStore(WebAccount(account))
        try {
            create.actions.onNameChanged("Wallet")
            create.close()
            create.actions.onNameChanged("Ignored")
            assertEquals("Wallet", create.getSnapshot().name)

            edit.actions.onEnabledChanged(false)
            edit.close()
            edit.actions.onEnabledChanged(true)
            assertEquals(false, edit.getSnapshot().enabled)

            listing.actions.onSearchQueryChanged("Cash")
            assertEquals("Cash", listing.getSnapshot().searchQuery)
        } finally {
            create.close()
            edit.close()
            listing.close()
        }
    }

    @Test
    fun closingOneStoreLeavesTheOtherSubscribed() = runTest {
        val repository = object : AccountsRepository by SampleTransactionsSession().accountsRepository {
            override val accountChanges = MutableSharedFlow<Unit>()
        }
        val subscriptions = repository.accountChanges.subscriptionCount
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val first = createAccountsStore(repository)
        val second = createAccountsStore(repository)
        try {
            testScheduler.runCurrent()
            assertEquals(2, subscriptions.value)
            val snapshot = first.getSnapshot()
            first.close()
            first.close()
            testScheduler.runCurrent()
            assertEquals(1, subscriptions.value)
            first.actions.onSearchQueryChanged("late")
            assertSame(snapshot, first.getSnapshot())
            second.actions.onSearchQueryChanged("Travel")
            assertEquals("Travel", second.getSnapshot().searchQuery)
        } finally {
            first.close()
            second.close()
            testScheduler.runCurrent()
            Dispatchers.resetMain()
        }
        assertEquals(0, subscriptions.value)
    }
}
