package dev.cwd.accountpal.api.common

import com.ionspin.kotlin.bignum.integer.BigInteger

/** Spring sends aggregate paisa as signed integers that can exceed Long.MAX_VALUE. */
class ReportAmount private constructor(private val value: BigInteger) : Comparable<ReportAmount> {
    val paisa: String get() = value.toString()
    val isNegative: Boolean get() = value < BigInteger.ZERO
    val isPositive: Boolean get() = value > BigInteger.ZERO

    operator fun plus(other: ReportAmount) = ReportAmount(value + other.value)
    operator fun minus(other: ReportAmount) = ReportAmount(value - other.value)
    operator fun unaryMinus() = ReportAmount(-value)

    override fun compareTo(other: ReportAmount): Int = value.compareTo(other.value)
    fun compareMagnitude(other: ReportAmount): Int = value.abs().compareTo(other.value.abs())

    override fun equals(other: Any?): Boolean = other is ReportAmount && value == other.value
    override fun hashCode(): Int = value.hashCode()
    override fun toString(): String = paisa
    fun toRupeeDecimal(): String = paisa.paisaToDecimal()

    companion object {
        val ZERO = ReportAmount(BigInteger.ZERO)

        fun fromPaisa(value: Long) = ReportAmount(BigInteger.fromLong(value))

        fun parse(value: String): ReportAmount? {
            val digits = value.removePrefix("-")
            if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return null
            if (digits.all { it == '0' }) return ZERO
            return ReportAmount(BigInteger.parseString(value, 10))
        }
    }
}
