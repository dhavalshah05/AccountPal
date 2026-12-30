package dev.cwd.accountpal.api.common

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class DateRangeTest {
    private val before = LocalDate.parse("2024-02-28")
    private val start = LocalDate.parse("2024-02-29")
    private val middle = LocalDate.parse("2024-03-01")
    private val end = LocalDate.parse("2024-03-02")
    private val after = LocalDate.parse("2024-03-03")

    @Test
    fun defaultRangeIncludesAllDates() {
        val range = DateRange()
        assertTrue(range.isValid())
        assertTrue(range.includes(before))
        assertTrue(range.includes(after))
    }

    @Test
    fun startOnlyIncludesStartAndLaterDates() {
        val range = DateRange(start = start)
        assertTrue(range.isValid())
        assertFalse(range.includes(before))
        assertTrue(range.includes(start))
        assertTrue(range.includes(after))
    }

    @Test
    fun endOnlyIncludesEndAndEarlierDates() {
        val range = DateRange(end = end)
        assertTrue(range.isValid())
        assertTrue(range.includes(before))
        assertTrue(range.includes(end))
        assertFalse(range.includes(after))
    }

    @Test
    fun includesBothBoundariesAcrossMonths() {
        val range = DateRange(start, end)
        assertTrue(range.isValid())
        assertFalse(range.includes(before))
        assertTrue(range.includes(start))
        assertTrue(range.includes(middle))
        assertTrue(range.includes(end))
        assertFalse(range.includes(after))
    }

    @Test
    fun sameStartAndEndSelectsOneDate() {
        val range = DateRange(middle, middle)
        assertTrue(range.isValid())
        assertFalse(range.includes(start))
        assertTrue(range.includes(middle))
        assertFalse(range.includes(end))
    }

    @Test
    fun reversedRangeIsInvalidAndIncludesNoDates() {
        val range = DateRange(end, start)
        assertFalse(range.isValid())
        assertFalse(range.includes(start))
        assertFalse(range.includes(middle))
        assertFalse(range.includes(end))
    }
}
