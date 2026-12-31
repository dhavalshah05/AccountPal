package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyFormatterTest {
    @Test
    fun hidesZeroPaisaAndKeepsTwoDigitsForFractionalRupees() {
        assertEquals("₹0", formatMoney(0))
        assertEquals("₹0.03", formatMoney(3))
        assertEquals("₹999.99", formatMoney(99999))
        assertEquals("₹15,000", formatMoney(1500000))
        assertEquals("−₹15,000", formatMoney(-1500000))
        assertEquals("₹15,000.50", formatMoney(1500050))
        assertEquals("₹1,23,45,678.90", formatMoney(1234567890))
    }

    @Test
    fun preservesEveryPaisaAtLongLimits() {
        assertEquals("₹92,23,37,20,36,85,47,758.07", formatMoney(Long.MAX_VALUE))
        assertEquals("−₹92,23,37,20,36,85,47,758.08", formatMoney(Long.MIN_VALUE))
    }

    @Test
    fun formValuesStayEditableWithoutCurrencySymbolsOrGrouping() {
        assertEquals("15000", 1500000L.toRupeeInput())
        assertEquals("15000.50", 1500050L.toRupeeInput())
        assertEquals("0.01", 1L.toRupeeInput())
    }

    @Test
    fun handlesSignedAndUnsignedBalancesBeyondLong() {
        val amount = requireNotNull(ReportAmount.parse("-9223372036854775809"))
        assertEquals("−₹92,23,37,20,36,85,47,758.09", formatMoney(amount))
        assertEquals("₹92,23,37,20,36,85,47,758.09", formatMagnitude(amount))
        assertEquals("₹0", formatMoney(ReportAmount.ZERO))
    }
}
