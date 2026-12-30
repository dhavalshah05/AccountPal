package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyTest {
    @Test
    fun parsesWholeRupeesAndUpToTwoDecimalPlaces() {
        assertEquals(10000L, parsePaisa("100"))
        assertEquals(10000L, parsePaisa("100."))
        assertEquals(10050L, parsePaisa("100.5"))
        assertEquals(10050L, parsePaisa("  00100.50 "))
        assertEquals(50L, parsePaisa(".50"))
        assertEquals(5L, parsePaisa(".05"))
        assertEquals(1L, parsePaisa("0.01"))
    }

    @Test
    fun rejectsZeroAndNegativeAmounts() {
        for (input in listOf("0", "0.", ".00", "000.00", "-1", "-0.01")) {
            assertNull(parsePaisa(input), input)
        }
    }

    @Test
    fun rejectsMalformedAmountsAndExtraPrecisionWithoutRounding() {
        for (input in listOf("", "  ", ".", "..", "1..2", "1.2.3", "1.234", "1.000", "1 2", "1,000", "+1", "1e3", "abc")) {
            assertNull(parsePaisa(input), input)
        }
    }

    @Test
    fun rejectsOverflowEvenByOnePaisa() {
        assertEquals(Long.MAX_VALUE, parsePaisa("92233720368547758.07"))
        assertNull(parsePaisa("92233720368547758.08"))
        assertNull(parsePaisa("92233720368547759"))
        assertNull(parsePaisa("9".repeat(100)))
    }

    @Test
    fun formatsSignedValuesWithExactlyTwoPlaces() {
        assertEquals("0.00", 0L.toRupeeDecimal())
        assertEquals("0.01", 1L.toRupeeDecimal())
        assertEquals("1.00", 100L.toRupeeDecimal())
        assertEquals("12.30", 1230L.toRupeeDecimal())
        assertEquals("-0.01", (-1L).toRupeeDecimal())
        assertEquals("-92233720368547758.08", Long.MIN_VALUE.toRupeeDecimal())
        assertEquals("92233720368547758.07", Long.MAX_VALUE.toRupeeDecimal())
    }

    @Test
    fun roundTripsPositiveAmountsIncludingValuesBeyondJavaScriptNumberPrecision() {
        for (amount in listOf(1L, 99L, 100L, 12345L, 9007199254740993L, Long.MAX_VALUE)) {
            assertEquals(amount, parsePaisa(amount.toRupeeDecimal()))
        }
    }
}
