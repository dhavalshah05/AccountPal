package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportAmountTest {
    private fun amount(value: String) = requireNotNull(ReportAmount.parse(value))

    @Test
    fun formatsExactSignedPaisaWithoutRounding() {
        assertEquals("0.00", amount("-0000").toRupeeDecimal())
        assertEquals("0.01", amount("1").toRupeeDecimal())
        assertEquals("-0.05", amount("-05").toRupeeDecimal())
        assertEquals("1234.50", amount("123450").toRupeeDecimal())
        assertEquals("-92233720368547758.09", amount("-9223372036854775809").toRupeeDecimal())
        assertEquals("100000000000000000000000.11", amount("10000000000000000000000011").toRupeeDecimal())
    }

    @Test
    fun comparesMagnitudeByValueIncludingAmountsOutsideLongRange() {
        assertEquals(0, amount("-00099").compareMagnitude(amount("99")))
        assertTrue(amount("-100").compareMagnitude(amount("-99")) > 0)
        assertTrue(amount("9223372036854775808").compareMagnitude(amount("-9223372036854775809")) < 0)
        assertEquals(amount("0"), amount("-0"))
    }

    @Test
    fun signedArithmeticIsExactBeyondLongAndNormalizesZero() {
        val max = ReportAmount.fromPaisa(Long.MAX_VALUE)
        val beyond = max + amount("1")
        assertEquals("9223372036854775808", beyond.paisa)
        assertEquals(-beyond, ReportAmount.fromPaisa(Long.MIN_VALUE))
        assertEquals("18446744073709551616", (beyond - -beyond).paisa)
        assertEquals("0", (beyond + -beyond).paisa)
        assertEquals("0", (-ReportAmount.ZERO).paisa)
        assertTrue(-beyond < -max)
        assertTrue(-max < ReportAmount.ZERO)
        assertEquals("-0.05", (amount("5") - amount("10")).toRupeeDecimal())
    }

    @Test
    fun rejectsMalformedPaisa() {
        for (invalid in listOf("", "-", "+1", " 12", "12 ", "1.0", "--1", "1e2", "1,000", "₹50")) {
            assertNull(ReportAmount.parse(invalid), invalid)
        }
    }
}
