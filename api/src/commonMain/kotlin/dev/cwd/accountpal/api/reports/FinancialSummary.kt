package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.ReportAmount

data class FinancialSummary(
    val income: ReportAmount,
    val expenses: ReportAmount,
    val savings: ReportAmount,
    val assets: ReportAmount,
    val liabilities: ReportAmount,
    val netWorth: ReportAmount,
    val expensesByAccount: List<ExpenseAccount>,
    val balances: List<AccountBalance>,
) {
    fun total(metric: FinancialMetric): ReportAmount = when (metric) {
        FinancialMetric.INCOME -> income
        FinancialMetric.EXPENSES -> expenses
        FinancialMetric.ASSETS -> assets
        FinancialMetric.LIABILITIES -> liabilities
        FinancialMetric.NET_WORTH -> netWorth
    }
}

data class ExpenseAccount(val id: String, val name: String, val amount: ReportAmount)

enum class FinancialMetric {
    INCOME, EXPENSES, ASSETS, LIABILITIES, NET_WORTH;

    val isActivity: Boolean get() = this == INCOME || this == EXPENSES
}

enum class ReportError { INVALID_DATE_RANGE }
