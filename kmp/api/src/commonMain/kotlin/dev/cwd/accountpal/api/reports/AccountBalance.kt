package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.ReportAmount

enum class BalanceSide { CREDIT, DEBIT, SETTLED }

data class AccountBalance(val name: String, val net: ReportAmount) {
    val side: BalanceSide get() = net.balanceSide
}

val ReportAmount.balanceSide: BalanceSide
    get() = when {
        isNegative -> BalanceSide.CREDIT
        isPositive -> BalanceSide.DEBIT
        else -> BalanceSide.SETTLED
    }
