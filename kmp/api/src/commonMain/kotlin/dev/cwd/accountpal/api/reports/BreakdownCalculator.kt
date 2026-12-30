package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.transactions.Transaction

object BreakdownCalculator {
    /** A missing balance or a section that disagrees with the selected summary needs a fresh Overview. */
    fun calculate(
        metric: FinancialMetric,
        summary: FinancialSummary,
        accounts: List<Account>,
        transactions: List<Transaction>,
    ): MetricBreakdown? {
        val sections = when (metric) {
            FinancialMetric.INCOME -> listOf(activity(AccountType.INCOME, accounts, transactions))
            FinancialMetric.EXPENSES -> listOf(activity(AccountType.EXPENSE, accounts, transactions))
            FinancialMetric.ASSETS -> listOf(position(AccountType.ASSET, accounts, summary) ?: return null)
            FinancialMetric.LIABILITIES -> listOf(position(AccountType.LIABILITY, accounts, summary) ?: return null)
            FinancialMetric.NET_WORTH -> netWorth(accounts, summary) ?: return null
        }
        val total = summary.total(metric)
        if (sections.size == 1 && sections.single().total != total) return null
        return MetricBreakdown(metric, total, sections)
    }

    private fun activity(
        type: AccountType,
        accounts: List<Account>,
        transactions: List<Transaction>,
    ): BreakdownSection {
        val selected = accounts.filter { it.accountType == type }
        val totals = selected.associate { it.id to AccountActivity() }.toMutableMap()
        for (transaction in transactions) {
            val amount = ReportAmount.fromPaisa(transaction.amountInPaisa)
            val debit = transaction.debitAccountId
            val credit = transaction.creditAccountId
            totals[debit]?.let { totals[debit] = it.copy(debit = it.debit + amount) }
            totals[credit]?.let { totals[credit] = it.copy(credit = it.credit + amount) }
        }
        val rows = selected.mapNotNull { account ->
            val activity = totals.getValue(account.id)
            if (activity.debit == ReportAmount.ZERO && activity.credit == ReportAmount.ZERO) return@mapNotNull null
            val amount = if (type == AccountType.INCOME) activity.credit - activity.debit
                else activity.debit - activity.credit
            BreakdownAccount(account, amount, activity)
        }
        return BreakdownSection(type, if (type == AccountType.EXPENSE) rows.sortedWith(expenseOrder) else rows)
    }

    private val expenseOrder = compareByDescending<BreakdownAccount> { it.amount }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.account.name }

    private fun position(type: AccountType, accounts: List<Account>, summary: FinancialSummary): BreakdownSection? {
        val balances = summary.balances.associateBy { it.name }
        val rows = accounts.filter { it.accountType == type }.map { account ->
            val net = balances[account.name]?.net ?: return null
            BreakdownAccount(account, if (type == AccountType.ASSET) net else -net)
        }
        return BreakdownSection(type, rows)
    }

    private fun netWorth(accounts: List<Account>, summary: FinancialSummary): List<BreakdownSection>? {
        val assets = position(AccountType.ASSET, accounts, summary) ?: return null
        val liabilities = position(AccountType.LIABILITY, accounts, summary) ?: return null
        if (assets.total != summary.assets || liabilities.total != summary.liabilities) return null
        if (assets.total - liabilities.total != summary.netWorth) return null
        return listOf(assets, liabilities)
    }
}
