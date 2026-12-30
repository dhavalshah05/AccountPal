package dev.cwd.accountpal.ui.reports

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.AccountActivity
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import dev.cwd.accountpal.ui.formatting.formatMoney
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.message

internal fun DateRange.closingDateLabel(): String = end?.let { "As of ${it.label()}" } ?: "All dates"

internal fun FinancialMetric.label(): String = when (this) {
    FinancialMetric.INCOME -> "Income"
    FinancialMetric.EXPENSES -> "Expenses"
    FinancialMetric.ASSETS -> "Assets"
    FinancialMetric.LIABILITIES -> "Liabilities"
    FinancialMetric.NET_WORTH -> "Net worth"
}

internal fun FinancialMetric.explanation(): String = when (this) {
    FinancialMetric.INCOME -> "Income received minus reversals"
    FinancialMetric.EXPENSES -> "Spending minus refunds and contributions"
    FinancialMetric.ASSETS -> "Balances across asset accounts, including overdrafts"
    FinancialMetric.LIABILITIES -> "Outstanding balances minus overpayments"
    FinancialMetric.NET_WORTH -> "Assets minus liabilities"
}

internal fun AccountType.sectionTitle(): String = when (this) {
    AccountType.INCOME -> "Income by account"
    AccountType.EXPENSE -> "Expenses by account"
    AccountType.ASSET -> "Assets"
    AccountType.LIABILITY -> "Liabilities"
    AccountType.EQUITY -> "Equity"
}

internal fun AccountActivity.calculation(metric: FinancialMetric): String {
    val debited = "${formatMoney(debit)} debited"
    val credited = "${formatMoney(credit)} credited"
    return if (metric == FinancialMetric.INCOME) "$credited − $debited" else "$debited − $credited"
}

internal fun netWorthEquation(assets: ReportAmount, liabilities: ReportAmount): String {
    val amount = formatMoney(liabilities)
    val deduction = if (liabilities.isNegative) "($amount)" else amount
    return "${formatMoney(assets)} − $deduction"
}

internal fun ReportLoadError.message(): String = when (this) {
    is ReportLoadError.Common -> error.message()
    ReportLoadError.InvalidDateRange -> "End date must be on or after start date."
}
