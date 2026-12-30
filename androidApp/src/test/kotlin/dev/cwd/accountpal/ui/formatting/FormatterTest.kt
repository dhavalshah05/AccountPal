package dev.cwd.accountpal.ui.formatting

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.AccountActivity
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.ui.reports.balanceLabel
import dev.cwd.accountpal.ui.reports.calculation
import dev.cwd.accountpal.ui.reports.netWorthEquation
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatterTest {
    @Test
    fun formatsRupeesWithTwoDecimalPlacesAndIndianGrouping() {
        assertEquals("₹0.00", formatMoney(0))
        assertEquals("₹0.03", formatMoney(3))
        assertEquals("₹999.99", formatMoney(99999))
        assertEquals("₹1,000.00", formatMoney(100000))
        assertEquals("₹1,23,45,678.90", formatMoney(1234567890))
    }

    @Test
    fun preservesEveryPaisaAtLongLimits() {
        assertEquals("₹92,23,37,20,36,85,47,758.07", formatMoney(Long.MAX_VALUE))
        assertEquals("−₹92,23,37,20,36,85,47,758.08", formatMoney(Long.MIN_VALUE))
    }

    @Test
    fun reportBalancesKeepExactPaisaBeyondLongAndShowSideInsteadOfSign() {
        val value = requireNotNull(ReportAmount.parse("9223372036854775809"))
        val amount = "₹92,23,37,20,36,85,47,758.09"
        assertEquals(amount, formatMagnitude(-value))
        assertEquals("$amount Credit", (-value).balanceLabel())
        assertEquals("$amount Debit", value.balanceLabel())
        assertEquals("₹0.00", ReportAmount.ZERO.balanceLabel())
    }

    @Test
    fun signedReportsKeepRefundsAndNegativeLiabilitiesExact() {
        val amount = requireNotNull(ReportAmount.parse("9223372036854775809"))
        assertEquals("−₹92,23,37,20,36,85,47,758.09", formatMoney(-amount))
        assertEquals("₹0.00", formatMoney(ReportAmount.ZERO))
        val asset = ReportAmount.fromPaisa(123400)
        val liability = ReportAmount.fromPaisa(1234)
        assertEquals("₹1,234.00 − ₹12.34", netWorthEquation(asset, liability))
        assertEquals("₹1,234.00 − (−₹12.34)", netWorthEquation(asset, -liability))
    }

    @Test
    fun activityExplanationsUseTheCorrectOrder() {
        val activity = AccountActivity(ReportAmount.fromPaisa(301), ReportAmount.fromPaisa(102))
        assertEquals("₹3.01 debited − ₹1.02 credited", activity.calculation(FinancialMetric.EXPENSES))
        assertEquals("₹1.02 credited − ₹3.01 debited", activity.calculation(FinancialMetric.INCOME))
    }

    @Test
    fun labelsAllOpenAndClosedRanges() {
        val first = LocalDate(2026, 1, 2)
        val last = LocalDate(2026, 12, 28)
        assertEquals("All dates", DateRange().label())
        assertEquals("From 2 Jan 2026", DateRange(start = first).label())
        assertEquals("Through 28 Dec 2026", DateRange(end = last).label())
        assertEquals("2 Jan 2026 – 28 Dec 2026", DateRange(first, last).label())
    }

    @Test
    fun pickerUsesUtcCalendarDaysIncludingBeforeEpochAndLeapDays() {
        assertEquals(-86400000L, LocalDate(1969, 12, 31).pickerMillis())
        assertEquals(LocalDate(1970, 1, 1), dateFromPicker(0))
        val leapDay = LocalDate(2024, 2, 29)
        assertEquals(1709164800000L, leapDay.pickerMillis())
        assertEquals(leapDay, dateFromPicker(leapDay.pickerMillis()))
    }
}
