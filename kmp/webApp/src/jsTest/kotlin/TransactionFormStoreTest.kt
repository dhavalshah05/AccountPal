import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.transactions.form.TransactionFormStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionFormStoreTest {
    private fun withForm(
        failFirstLoad: Boolean = false,
        original: TransactionInput? = null,
        test: suspend TestScope.(SampleTransactionsSession, TransactionFormStore) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val session = SampleTransactionsSession(failFirstLoad = failFirstLoad)
        val listing = session.createTransactionsStore()
        listing.actions.applyDateRange("2026-12-01", "2026-12-12")
        val form = if (original == null) {
            listing.actions.createTransactionStore()
        } else {
            assertEquals(RepositoryResult.Success(Unit), session.transactionsRepository.createTransaction(original))
            listing.actions.editTransactionStore(WebTransaction(singleTransaction(session)))
        }
        try {
            test(session, form)
        } finally {
            form.close()
            listing.close()
            Dispatchers.resetMain()
        }
    }

    private suspend fun singleTransaction(session: SampleTransactionsSession): Transaction {
        val result = session.transactionsRepository.getTransactions()
        return assertIs<RepositoryResult.Success<List<Transaction>>>(result).data.single()
    }

    @Test
    fun statusesMatchSharedForm() {
        assertEquals(TransactionFormStatus.entries.map { it.name }, WebTransactionFormStatus.entries.map { it.name })
    }

    @Test
    fun closingAFormCancelsItsAccountLoadAndLeavesTheListingActive() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val listing = SampleTransactionsSession().createTransactionsStore()
        val form = listing.actions.createTransactionStore()
        try {
            val loading = form.getSnapshot()
            assertTrue(loading.loadingAccounts)
            form.close()
            form.actions.onAmountChanged("10")
            listing.actions.applyDateRange("2026-12-01", "")
            advanceUntilIdle()
            assertSame(loading, form.getSnapshot())
            val filtered = listing.getSnapshot()
            assertEquals("2026-12-01", filtered.start)
            assertIs<WebTransactionsContent.Loaded>(filtered.content)

            listing.close()
            listing.actions.clearDateRange()
            advanceUntilIdle()
            assertSame(filtered, listing.getSnapshot())
        } finally {
            form.close()
            listing.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retriesOnlyTheAccountLoadAndKeepsTheDraft() = withForm(failFirstLoad = true) { _, form ->
        assertFalse(form.getSnapshot().isEditingExistingTransaction)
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
        assertEquals(WebTransactionFormStatus.EDITING, draft.status)
        assertNull(draft.creditAccountId)
        assertEquals(WebTransactionError.INVALID_CREDIT_ACCOUNT, draft.creditAccountError)
        assertEquals("2", draft.debitAccountId)
        actions.onCreditAccountSelected("3")
        actions.save()
        advanceUntilIdle()
        assertEquals(WebTransactionFormStatus.SAVED, form.getSnapshot().status)
        val saved = singleTransaction(session)
        assertEquals(Long.MAX_VALUE, saved.amountInPaisa)
        assertEquals("Lunch", saved.description)
        assertEquals("2026-12-01", saved.date.toString())
    }

    @Test
    fun editPreservesIdentityAndExactPaisaWhenMovingOutsideTheRange() = withForm(
        original = TransactionInput(LocalDate(2026, 12, 12), Long.MAX_VALUE, "3", "2", "Shopping"),
    ) { session, form ->
        advanceUntilIdle()
        val original = singleTransaction(session)
        val snapshot = form.getSnapshot()
        assertTrue(snapshot.isEditingExistingTransaction)
        assertEquals("92233720368547758.07", snapshot.amount)
        assertEquals("2026-12-12", snapshot.date)
        assertEquals("3", snapshot.creditAccountId)
        assertEquals("2", snapshot.debitAccountId)
        assertEquals("Shopping", snapshot.description)
        assertFalse(snapshot.canSave)
        assertFalse(snapshot.outsideDateRange)

        form.actions.onDateChanged("2026-12-13")
        assertTrue(form.getSnapshot().canSave)
        form.actions.save()
        advanceUntilIdle()
        assertEquals(WebTransactionFormStatus.SAVED, form.getSnapshot().status)
        assertTrue(form.getSnapshot().outsideDateRange)
        assertEquals(original.copy(date = LocalDate(2026, 12, 13)), singleTransaction(session))
    }

    @Test
    fun editKeepsOriginalSelectionsThroughAnAccountLoadRetry() = withForm(
        failFirstLoad = true,
        original = TransactionInput(LocalDate(2026, 12, 1), 100L, "1", "2"),
    ) { _, form ->
        advanceUntilIdle()
        assertEquals(WebCommonError.NETWORK_UNAVAILABLE, form.getSnapshot().accountsError)
        form.actions.onDescriptionChanged("Breakfast")
        assertFalse(form.getSnapshot().canSave)
        form.actions.retryAccounts()
        advanceUntilIdle()
        val draft = form.getSnapshot()
        assertEquals("1", draft.creditAccountId)
        assertEquals("2", draft.debitAccountId)
        assertEquals("Breakfast", draft.description)
        assertTrue(draft.canSave)
    }

    @Test
    fun discardedEditLeavesTheStoredTransactionUntouched() = withForm(
        original = TransactionInput(LocalDate(2026, 12, 11), 50000L, "3", "7", "Metro card"),
    ) { session, form ->
        advanceUntilIdle()
        val original = singleTransaction(session)
        form.actions.onAmountChanged("500")
        assertFalse(form.getSnapshot().canSave)
        form.actions.onAmountChanged("501")
        form.actions.requestClose()
        assertEquals(WebTransactionFormStatus.CONFIRM_DISCARD, form.getSnapshot().status)
        form.actions.discardChanges()
        assertEquals(WebTransactionFormStatus.DISCARDED, form.getSnapshot().status)
        assertEquals(original, singleTransaction(session))
    }
}
