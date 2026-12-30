package dev.cwd.accountpal.api.accounts

import kotlin.test.Test
import kotlin.test.assertEquals

class AccountEligibilityTest {
    private val cash = Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val groceries = Account("2", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)
    private val income = Account("3", "Income", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY)
    private val wallet = Account("4", "Wallet", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
    private val accounts = listOf(cash, groceries, income, wallet)

    @Test
    fun newTransactionsShowOnlyEligibleAccountsInListOrder() {
        assertEquals(listOf(cash, income), accounts.eligibleForCredit())
        assertEquals(listOf(cash, groceries), accounts.eligibleForDebit())
    }

    @Test
    fun editsCanRetainOnlyTheOriginalDisabledAccount() {
        val otherDisabled = wallet.copy(id = "5", name = "Old wallet")
        val choices = accounts + otherDisabled

        assertEquals(listOf(cash, income, wallet), choices.eligibleForCredit(wallet.id))
        assertEquals(listOf(cash, groceries, wallet), choices.eligibleForDebit(wallet.id))
    }

    @Test
    fun editsCanRetainAnAccountWhoseAllowedSideChanged() {
        assertEquals(listOf(cash, groceries, income), accounts.eligibleForCredit(groceries.id))
        assertEquals(listOf(cash, groceries, income), accounts.eligibleForDebit(income.id))
    }

    @Test
    fun eligibleOriginalAccountAppearsOnlyOnce() {
        assertEquals(listOf(cash, income), accounts.eligibleForCredit(cash.id))
        assertEquals(listOf(cash, groceries), accounts.eligibleForDebit(cash.id))
    }
}
