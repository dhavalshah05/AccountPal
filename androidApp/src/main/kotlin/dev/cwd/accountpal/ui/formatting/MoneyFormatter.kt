package dev.cwd.accountpal.ui.formatting

import dev.cwd.accountpal.api.common.toRupeeDecimal

internal fun formatMoney(paisa: Long): String {
    val decimal = paisa.toRupeeDecimal()
    val rupees = decimal.substringBefore('.').removePrefix("-")
    val fraction = decimal.substringAfter('.')
    val sign = if (paisa < 0) "−" else ""
    return "${sign}₹${groupRupees(rupees)}.$fraction"
}

private fun groupRupees(digits: String): String {
    if (digits.length <= 3) return digits
    val leading = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$leading,${digits.takeLast(3)}"
}
