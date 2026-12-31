package dev.cwd.accountpal.api.common

fun formatMoney(paisa: Long): String = formatDecimal(paisa.toRupeeDecimal())

fun formatMoney(amount: ReportAmount): String = formatDecimal(amount.toRupeeDecimal())

fun formatMagnitude(amount: ReportAmount): String = formatDecimal(amount.toRupeeDecimal().removePrefix("-"))

fun Long.toRupeeInput(): String = toRupeeDecimal().withoutZeroPaisa()

private fun String.withoutZeroPaisa() = removeSuffix(".00")

private fun formatDecimal(decimal: String): String {
    val rupees = decimal.substringBefore('.').removePrefix("-")
    val fraction = decimal.substringAfter('.')
    val sign = if (decimal.startsWith("-")) "−" else ""
    return "${sign}₹${groupRupees(rupees)}.$fraction".withoutZeroPaisa()
}

private fun groupRupees(digits: String): String {
    if (digits.length <= 3) return digits
    val leading = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$leading,${digits.takeLast(3)}"
}
