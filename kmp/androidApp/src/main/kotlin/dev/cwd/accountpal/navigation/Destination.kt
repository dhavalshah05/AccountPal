package dev.cwd.accountpal.navigation

import androidx.navigation3.runtime.NavKey
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode

internal sealed interface Destination : NavKey {
    data object Tabs : Destination
    data object Profile : Destination
    class MetricBreakdown(val metric: FinancialMetric, val summary: FinancialSummary, val range: DateRange) : Destination
    class AccountLedger(val name: String, val mode: AccountLedgerMode) : Destination
    sealed interface Form : Destination
    class TransactionForm(val mode: TransactionFormMode, val range: DateRange) : Form
    class Review(val mode: TransactionFormMode.ReviewExpense) : Form
    class AccountForm(val original: Account?) : Form
}
