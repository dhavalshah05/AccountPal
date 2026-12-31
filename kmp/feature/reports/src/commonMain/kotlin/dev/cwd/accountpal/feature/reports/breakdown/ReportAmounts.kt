package dev.cwd.accountpal.feature.reports.breakdown

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.reports.AccountActivity
import dev.cwd.accountpal.api.reports.FinancialMetric

fun AccountActivity.calculation(metric: FinancialMetric): String {
    val debited = "${formatMoney(debit)} debited"
    val credited = "${formatMoney(credit)} credited"
    return if (metric == FinancialMetric.INCOME) "$credited − $debited" else "$debited − $credited"
}

fun netWorthEquation(assets: ReportAmount, liabilities: ReportAmount): String {
    val amount = formatMoney(liabilities)
    val deduction = if (liabilities.isNegative) "($amount)" else amount
    return "${formatMoney(assets)} − $deduction"
}
