import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.create.CreateTransactionStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class CreateTransactionStoreTest {
    private fun withForm(
        failFirstLoad: Boolean = false,
        test: suspend TestScope.(WebSession, CreateTransactionStore) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val session = WebSession(failFirstLoad = failFirstLoad)
        val listing = session.createTransactionsStore()
        listing.actions.applyDateRange("2026-12-01", "2026-12-12")
        val form = listing.actions.createTransactionStore()
        try {
            test(session, form)
        } finally {
            form.close()
            listing.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun statusesMatchSharedForm() {
        assertEquals(CreateTransactionStatus.entries.map { it.name }, WebCreateTransactionStatus.entries.map { it.name })
    }

    @Test
    fun retriesOnlyTheAccountLoadAndKeepsTheDraft() = withForm(failFirstLoad = true) { _, form ->
        assertTrue(form.getSnapshot().loadingAccounts)
        form.actions.onAmountChanged("123.")
        advanceUntilIdle()
        assertEquals(WebCommonError.NETWORK_UNAVAILABLE, form.getSnapshot().accountsError)
        assertFalse(form.getSnapshot().canSave)
        form.actions.retryAccounts()
        advanceUntilIdle()
        assertEquals("123.", form.getSnapshot().amount)
        assertTrue(form.getSnapshot().canSave)
        assertNull(form.getSnapshot().accountsError)
    }

    @Test
    fun checksInclusiveRangeAndClearsMalformedDates() = withForm { _, form ->
        advanceUntilIdle()
        form.actions.onDateChanged("2026-12-01")
        assertFalse(form.getSnapshot().outsideDateRange)
        form.actions.onDateChanged("2026-12-12")
        assertFalse(form.getSnapshot().outsideDateRange)
        form.actions.onDateChanged("2026-12-13")
        assertTrue(form.getSnapshot().outsideDateRange)
        form.actions.onDateChanged("2026-02-30")
        form.actions.save()
        assertEquals("", form.getSnapshot().date)
        assertTrue(form.getSnapshot().showDateRequiredError)
        assertEquals(WebTransactionError.INVALID_AMOUNT, form.getSnapshot().amountError)
    }

    @Test
    fun staleCreditIsRejectedOnSaveAndTheOtherFieldsSurviveReload() = withForm { session, form ->
        advanceUntilIdle()
        val actions = form.actions
        actions.onAmountChanged("92233720368547758.07")
        actions.onDateChanged("2026-12-01")
        actions.onCreditAccountSelected("1")
        actions.onDebitAccountSelected("2")
        actions.onDescriptionChanged("  Lunch  ")
        val disable = UpdateAccount(AccountType.ASSET, AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
        assertEquals(RepositoryResult.Success(Unit), session.accountsRepository.updateAccount("1", disable))
        advanceUntilIdle()
        assertEquals("1", form.getSnapshot().creditAccountId)
        actions.save()
        advanceUntilIdle()
        val draft = form.getSnapshot()
        assertEquals(WebCreateTransactionStatus.EDITING, draft.status)
        assertNull(draft.creditAccountId)
        assertEquals(WebTransactionError.INVALID_CREDIT_ACCOUNT, draft.creditAccountError)
        assertEquals("2", draft.debitAccountId)
        actions.onCreditAccountSelected("3")
        actions.save()
        advanceUntilIdle()
        assertEquals(WebCreateTransactionStatus.SAVED, form.getSnapshot().status)
        val result = session.transactionsRepository.getTransactions()
        val saved = assertIs<RepositoryResult.Success<List<Transaction>>>(result).data.single()
        assertEquals(Long.MAX_VALUE, saved.amountInPaisa)
        assertEquals("Lunch", saved.description)
        assertEquals("2026-12-01", saved.date.toString())
    }
}
