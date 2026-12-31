package dev.cwd.accountpal.feature.transactions.listing

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.formatMoney

fun TransactionGroup.spendingLabel(accountTypes: Map<String, AccountType>): String {
    val spent = totalSpent(accountTypes) ?: return "Spent —"
    return "Spent ${formatMoney(spent)}"
}

internal fun TransactionGroup.totalSpent(accountTypes: Map<String, AccountType>): ReportAmount? {
    var spent = ReportAmount.ZERO
    for (transaction in transactions) {
        val debit = accountTypes[transaction.debitAccountId] ?: return null
        val credit = accountTypes[transaction.creditAccountId] ?: return null
        val amount = ReportAmount.fromPaisa(transaction.amountInPaisa)
        if (debit == AccountType.EXPENSE) spent += amount
        if (credit == AccountType.EXPENSE) spent -= amount
    }
    return spent
}
