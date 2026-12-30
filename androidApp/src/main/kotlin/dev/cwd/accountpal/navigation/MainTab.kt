package dev.cwd.accountpal.navigation

import dev.cwd.accountpal.R

internal enum class MainTab(val label: String, val icon: Int) {
    TRANSACTIONS("Transactions", R.drawable.ic_transactions),
    OVERVIEW("Overview", R.drawable.ic_overview),
    BALANCES("Balances", R.drawable.ic_balances),
    ACCOUNTS("Accounts", R.drawable.ic_accounts),
    INBOX("Inbox", R.drawable.ic_inbox),
}
