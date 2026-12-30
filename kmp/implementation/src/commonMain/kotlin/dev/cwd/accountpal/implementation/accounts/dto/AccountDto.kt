package dev.cwd.accountpal.implementation.accounts.dto

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import kotlinx.serialization.Serializable

@Serializable
internal data class AccountDto(
    val id: String,
    val name: String,
    val accountType: String,
    val enabled: Boolean,
    val usage: String,
)

internal fun AccountDto.toDomain(): Account? {
    if (id.isBlank() || name.isBlank()) return null
    val type = AccountType.entries.firstOrNull { it.name == accountType } ?: return null
    val allowedUsage = AccountUsage.entries.firstOrNull { it.name == usage } ?: return null
    return Account(id, name, type, enabled, allowedUsage)
}
