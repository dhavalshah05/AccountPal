package dev.cwd.accountpal.implementation.reports.dto

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.implementation.accounts.dto.AccountDto
import dev.cwd.accountpal.implementation.accounts.dto.toDomain
import kotlinx.serialization.Serializable

@Serializable
internal data class AccountLedgerDto(
    val account: AccountDto,
    val opening: String,
    val debit: String,
    val credit: String,
    val net: String,
    val closing: String,
    val entries: List<AccountLedgerEntryDto>,
)

internal fun AccountLedgerDto.toDomain(): AccountLedger? {
    return AccountLedger(
        account = account.toDomain() ?: return null,
        opening = ReportAmount.parse(opening) ?: return null,
        debit = ReportAmount.parse(debit)?.takeUnless { it.isNegative } ?: return null,
        credit = ReportAmount.parse(credit)?.takeUnless { it.isNegative } ?: return null,
        net = ReportAmount.parse(net) ?: return null,
        closing = ReportAmount.parse(closing) ?: return null,
        entries = entries.map { it.toDomain() ?: return null },
    )
}
