package dev.cwd.accountpal.workspace

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AccountNavigationTest {
    private val model = WorkspaceViewModel()
    private val account = Account("bank", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)

    @Test
    fun accountsRootOpensFormsAndIgnoresRepeatedNavigation() {
        model.openAccountForm(null)
        assertEquals(1, model.backStack.size)
        model.selectTab(MainTab.ACCOUNTS)
        model.openProfile()
        model.openAccountForm(account)
        assertSame(Destination.Profile, model.backStack.last())
        model.back()
        model.openAccountForm(null)
        val form = assertIs<Destination.AccountForm>(model.backStack.last())
        assertNull(form.original)
        model.openAccountForm(account)
        model.selectTab(MainTab.TRANSACTIONS)
        model.back()
        assertSame(form, model.backStack.last())
        assertTrue(model.closeForm(form))
        assertEquals(MainTab.ACCOUNTS, model.selectedTab)
        assertSame(Destination.Tabs, model.backStack.single())
    }

    @Test
    fun balancesAllowsCreationOnlyAndReturnsToBalances() {
        model.selectTab(MainTab.BALANCES)
        model.openAccountForm(account)
        assertSame(Destination.Tabs, model.backStack.single())
        model.openAccountForm(null)
        val form = assertIs<Destination.AccountForm>(model.backStack.last())
        assertNull(form.original)
        assertTrue(model.closeForm(form))
        assertEquals(MainTab.BALANCES, model.selectedTab)
    }

    @Test
    fun reopeningTheSameAccountUsesAFreshDestinationAndIgnoresOldCallbacks() {
        model.selectTab(MainTab.ACCOUNTS)
        model.openAccountForm(account)
        val first = assertIs<Destination.AccountForm>(model.backStack.last())
        assertSame(account, first.original)
        assertTrue(model.closeForm(first))
        model.openAccountForm(account)
        assertFalse(model.closeForm(first))
        val next = assertIs<Destination.AccountForm>(model.backStack.last())
        assertSame(account, next.original)
        assertTrue(model.closeForm(next))
    }
}
