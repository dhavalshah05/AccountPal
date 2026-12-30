package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.ReportAmount

data class AccountLedger(
    val account: Account,
    val opening: ReportAmount,
    val debit: ReportAmount,
    val credit: ReportAmount,
    val net: ReportAmount,
    val closing: ReportAmount,
    val entries: List<AccountLedgerEntry>,
)

enum class LedgerHistory { ALL, WITHIN_RANGE }

enum class LedgerError { INVALID_DATE_RANGE, ACCOUNT_UNAVAILABLE }
