package dev.cwd.accountpal.navigation

import androidx.navigation3.runtime.NavKey
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode

internal sealed interface Destination : NavKey {
    data object Tabs : Destination
    data object Profile : Destination
    sealed interface Form : Destination
    class TransactionForm(val mode: TransactionFormMode, val range: DateRange) : Form
    class AccountForm(val original: Account?) : Form
}
