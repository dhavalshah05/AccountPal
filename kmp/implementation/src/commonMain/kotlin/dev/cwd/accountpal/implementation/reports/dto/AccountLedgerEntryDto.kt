package dev.cwd.accountpal.implementation.reports.dto

import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
internal data class AccountLedgerEntryDto(
    val id: String,
    val date: LocalDate,
    val otherAccount: String,
    val description: String,
    val debitInPaisa: Long? = null,
    val creditInPaisa: Long? = null,
)

internal fun AccountLedgerEntryDto.toDomain(): AccountLedgerEntry? =
    AccountLedgerEntry(id, date, otherAccount, description, debitInPaisa, creditInPaisa)
        .takeIf { it.isValid() }
