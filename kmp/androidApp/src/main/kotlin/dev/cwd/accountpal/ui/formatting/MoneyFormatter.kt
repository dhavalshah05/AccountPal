package dev.cwd.accountpal.ui.formatting

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.toRupeeDecimal

internal fun formatMoney(paisa: Long): String = formatDecimal(paisa.toRupeeDecimal())

internal fun formatMoney(amount: ReportAmount): String = formatDecimal(amount.toRupeeDecimal())

internal fun formatMagnitude(amount: ReportAmount): String = formatDecimal(amount.toRupeeDecimal().removePrefix("-"))

private fun formatDecimal(decimal: String): String {
    val rupees = decimal.substringBefore('.').removePrefix("-")
    val fraction = decimal.substringAfter('.')
    val sign = if (decimal.startsWith("-")) "−" else ""
    return "${sign}₹${groupRupees(rupees)}.$fraction"
}

private fun groupRupees(digits: String): String {
    if (digits.length <= 3) return digits
    val leading = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$leading,${digits.takeLast(3)}"
}
