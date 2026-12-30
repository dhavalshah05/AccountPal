package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.ReportAmount

data class MetricBreakdown(
    val metric: FinancialMetric,
    val total: ReportAmount,
    val sections: List<BreakdownSection>,
)

data class BreakdownSection(val accountType: AccountType, val accounts: List<BreakdownAccount>) {
    val total = accounts.fold(ReportAmount.ZERO) { sum, row -> sum + row.amount }
}

data class BreakdownAccount(
    val account: Account,
    val amount: ReportAmount,
    val activity: AccountActivity? = null,
)

data class AccountActivity(
    val debit: ReportAmount = ReportAmount.ZERO,
    val credit: ReportAmount = ReportAmount.ZERO,
)
