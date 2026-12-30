package dev.cwd.accountpal.implementation.reports.dto

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.AccountBalance
import kotlinx.serialization.Serializable

@Serializable
internal data class AccountBalanceDto(val name: String, val net: String)

internal fun AccountBalanceDto.toDomain(): AccountBalance? {
    if (name.isBlank()) return null
    val amount = ReportAmount.parse(net) ?: return null
    return AccountBalance(name, amount)
}
