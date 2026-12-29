package dev.cwd.accountpal.api.accounts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CreateAccountTest {
    @Test
    fun newAccountsDefaultToEnabledWithBothSidesAllowed() {
        val account = CreateAccount("Cash", AccountType.ASSET)

        assertTrue(account.enabled)
        assertEquals(AccountUsage.CREDIT_AND_DEBIT, account.usage)
    }

    @Test
    fun trimsOnlyOuterWhitespaceAndPreservesCase() {
        val account = CreateAccount("  HDFC  Bank\t", AccountType.ASSET)

        assertEquals("HDFC  Bank", account.trimmedName)
        assertNull(account.validate())
    }

    @Test
    fun rejectsEmptyAndWhitespaceOnlyNames() {
        assertEquals(AccountError.EMPTY_NAME, CreateAccount("", AccountType.ASSET).validate())
        assertEquals(AccountError.EMPTY_NAME, CreateAccount(" \t\n ", AccountType.ASSET).validate())
    }
}
