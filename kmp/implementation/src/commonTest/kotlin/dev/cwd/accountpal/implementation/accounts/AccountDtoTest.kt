package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.implementation.accounts.dto.AccountDto
import dev.cwd.accountpal.implementation.accounts.dto.CreateAccountDto
import dev.cwd.accountpal.implementation.accounts.dto.UpdateAccountDto
import dev.cwd.accountpal.implementation.accounts.dto.toDomain
import dev.cwd.accountpal.implementation.accounts.dto.toDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountDtoTest {
    private val dto = AccountDto("1", "Cash", "ASSET", false, "CREDIT_ONLY")

    @Test
    fun mapsEveryAccountTypeAndUsageWithoutEnablingDisabledAccounts() {
        for (type in AccountType.entries) {
            for (usage in AccountUsage.entries) {
                val response = dto.copy(accountType = type.name, usage = usage.name)
                assertEquals(Account("1", "Cash", type, false, usage), response.toDomain())
            }
        }
    }

    @Test
    fun rejectsInvalidIdentitiesAndUnknownSettings() {
        assertNull(dto.copy(id = "").toDomain())
        assertNull(dto.copy(name = " ").toDomain())
        assertNull(dto.copy(accountType = "UNKNOWN").toDomain())
        assertNull(dto.copy(usage = "UNKNOWN").toDomain())
    }

    @Test
    fun trimsNewNamesAndIncludesBothTypesWhenEditing() {
        val create = CreateAccount("  Cash ", AccountType.ASSET, false, AccountUsage.CREDIT_ONLY)
        assertEquals(CreateAccountDto("Cash", "ASSET", false, "CREDIT_ONLY"), create.toDto())
        val edit = UpdateAccount(AccountType.EXPENSE, AccountType.ASSET, true, AccountUsage.DEBIT_ONLY)
        assertEquals(UpdateAccountDto("EXPENSE", "ASSET", true, "DEBIT_ONLY"), edit.toDto())
    }
}
