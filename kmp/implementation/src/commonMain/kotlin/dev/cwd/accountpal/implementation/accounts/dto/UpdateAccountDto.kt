package dev.cwd.accountpal.implementation.accounts.dto

import dev.cwd.accountpal.api.accounts.UpdateAccount
import kotlinx.serialization.Serializable

@Serializable
internal data class UpdateAccountDto(
    val accountType: String,
    val previousType: String,
    val enabled: Boolean,
    val usage: String,
)

internal fun UpdateAccount.toDto() = UpdateAccountDto(accountType.name, previousType.name, enabled, usage.name)
