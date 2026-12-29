package dev.cwd.accountpal.navigation

import dev.cwd.accountpal.R

internal enum class MainTab(val label: String, val icon: Int, val description: String) {
    TRANSACTIONS("Transactions", R.drawable.ic_transactions, "Your income, expenses and transfers will appear here."),
    OVERVIEW("Overview", R.drawable.ic_overview, "See how your income, spending and net worth change over time."),
    BALANCES("Balances", R.drawable.ic_balances, "Compare the closing balances of your accounts for a selected period."),
    ACCOUNTS("Accounts", R.drawable.ic_accounts, "Your accounts will appear here."),
}
