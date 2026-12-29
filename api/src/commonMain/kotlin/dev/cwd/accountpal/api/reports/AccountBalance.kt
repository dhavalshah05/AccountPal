package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.ReportAmount

enum class BalanceSide { CREDIT, DEBIT, SETTLED }

data class AccountBalance(val name: String, val net: ReportAmount) {
    val side: BalanceSide
        get() = when {
            net.isNegative -> BalanceSide.CREDIT
            net.isPositive -> BalanceSide.DEBIT
            else -> BalanceSide.SETTLED
        }
}
