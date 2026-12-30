package dev.cwd.accountpal.api.common

/** Parses a positive rupee amount without rounding or passing through floating point. */
fun parsePaisa(input: String): Long? {
    val value = input.trim()
    val rupees = value.substringBefore('.')
    val fraction = value.substringAfter('.', "")
    if (rupees.isEmpty() && fraction.isEmpty()) return null
    if (fraction.length > 2) return null

    val digits = rupees + fraction.padEnd(2, '0')
    if (digits.any { it !in '0'..'9' }) return null
    return digits.toLongOrNull()?.takeIf { it > 0 }
}

fun Long.toRupeeDecimal(): String = toString().paisaToDecimal()

internal fun String.paisaToDecimal(): String {
    val sign = if (startsWith('-')) "-" else ""
    val digits = removePrefix("-").padStart(3, '0')
    return sign + digits.dropLast(2) + "." + digits.takeLast(2)
}
