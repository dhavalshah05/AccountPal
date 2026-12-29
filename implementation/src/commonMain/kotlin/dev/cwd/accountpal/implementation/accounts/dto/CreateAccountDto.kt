package dev.cwd.accountpal.implementation.accounts.dto

import dev.cwd.accountpal.api.accounts.CreateAccount
import kotlinx.serialization.Serializable

@Serializable
internal data class CreateAccountDto(
    val name: String,
    val accountType: String,
    val enabled: Boolean,
    val usage: String,
)

internal fun CreateAccount.toDto() = CreateAccountDto(trimmedName, accountType.name, enabled, usage.name)
