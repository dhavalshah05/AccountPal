package dev.cwd.accountpal.implementation.reports.dto

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.ExpenseAccount
import dev.cwd.accountpal.api.reports.FinancialSummary
import kotlinx.serialization.Serializable

@Serializable
internal data class FinancialSummaryDto(
    val income: String,
    val expenses: String,
    val savings: String,
    val assets: String,
    val liabilities: String,
    val netWorth: String,
    val breakdown: List<ExpenseAccountDto>,
    val balances: List<AccountBalanceDto>,
)

@Serializable
internal data class ExpenseAccountDto(val id: String, val name: String, val amount: String)

internal fun ExpenseAccountDto.toDomain(): ExpenseAccount? {
    if (id.isBlank() || name.isBlank()) return null
    return ExpenseAccount(id, name, ReportAmount.parse(amount) ?: return null)
}

internal fun FinancialSummaryDto.toDomain(): FinancialSummary? {
    return FinancialSummary(
        income = ReportAmount.parse(income) ?: return null,
        expenses = ReportAmount.parse(expenses) ?: return null,
        savings = ReportAmount.parse(savings) ?: return null,
        assets = ReportAmount.parse(assets) ?: return null,
        liabilities = ReportAmount.parse(liabilities) ?: return null,
        netWorth = ReportAmount.parse(netWorth) ?: return null,
        expensesByAccount = breakdown.map { it.toDomain() ?: return null },
        balances = balances.map { it.toDomain() ?: return null },
    )
}
