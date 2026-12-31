package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class DateFormatterTest {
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
    fun singleDayRangesShowTheDateOnlyOnce() {
        val date = LocalDate(2024, 2, 29)
        assertEquals("29 Feb 2024", date.label())
        assertEquals("29 Feb 2024", DateRange(date, date).label())
    }

    @Test
    fun closingBalancesUseOnlyTheEndDate() {
        val date = LocalDate(2026, 9, 5)
        assertEquals("As of 5 Sep 2026", DateRange(end = date).closingDateLabel())
        assertEquals("All dates", DateRange(start = date).closingDateLabel())
    }
}
