package dev.cwd.accountpal.api.accounts

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountTest {
    @Test
    fun creditOnlyAccountAllowsOnlyCredit() {
        val account = Account("1", "Income", AccountType.INCOME, true, AccountUsage.CREDIT_ONLY)

        assertTrue(account.canCredit)
        assertFalse(account.canDebit)
    }

    @Test
    fun debitOnlyAccountAllowsOnlyDebit() {
        val account = Account("2", "Groceries", AccountType.EXPENSE, true, AccountUsage.DEBIT_ONLY)

        assertFalse(account.canCredit)
        assertTrue(account.canDebit)
    }

    @Test
    fun unrestrictedAccountAllowsBothSides() {
        val account = Account("3", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)

        assertTrue(account.canCredit)
        assertTrue(account.canDebit)
    }

    @Test
    fun accountTypeDoesNotRestrictUsage() {
        for (type in AccountType.entries) {
            val account = Account("1", "Example", type, true, AccountUsage.CREDIT_AND_DEBIT)
            assertTrue(account.canCredit)
            assertTrue(account.canDebit)
        }
    }

    @Test
    fun disabledAccountsAllowNeitherSideRegardlessOfUsage() {
        for (usage in AccountUsage.entries) {
            val account = Account("4", "Old account", AccountType.LIABILITY, false, usage)

            assertFalse(account.canCredit, usage.name)
            assertFalse(account.canDebit, usage.name)
        }
    }
}
