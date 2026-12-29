package dev.cwd.accountpal.api.common

import kotlin.jvm.JvmInline

/** Spring sends aggregate paisa as signed integers that can exceed Long.MAX_VALUE. */
@JvmInline
value class ReportAmount private constructor(val paisa: String) {
    val isNegative: Boolean get() = paisa.startsWith('-')
    val isPositive: Boolean get() = !isNegative && paisa != "0"

    private val magnitude: String get() = paisa.removePrefix("-")

    fun compareMagnitude(other: ReportAmount): Int {
        val left = magnitude
        val right = other.magnitude
        if (left.length != right.length) return left.length.compareTo(right.length)
        return left.compareTo(right)
    }

    fun toRupeeDecimal(): String = paisa.paisaToDecimal()

    companion object {
        fun parse(value: String): ReportAmount? {
            val digits = value.removePrefix("-")
            if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return null
            val amount = digits.trimStart('0')
            if (amount.isEmpty()) return ReportAmount("0")
            return ReportAmount(if (value.startsWith('-')) "-$amount" else amount)
        }
    }
}
