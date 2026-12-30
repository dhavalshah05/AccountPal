package dev.cwd.accountpal.feature.reports.common

import dev.cwd.accountpal.api.common.DateRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class ReportPeriodStateTest {
    private var now = Instant.parse("2028-02-29T18:29:59Z")
    private val periods = ReportPeriodState(object : Clock {
        override fun now() = now
    })
    private val february = LocalDate(2028, 2, 1)
    private val leapDay = LocalDate(2028, 2, 29)
    private val march = LocalDate(2028, 3, 1)

    @Test
    fun defaultsToMonthThroughTodayAndRollsOverAtIndianMidnight() {
        assertEquals(DateRange(february, leapDay), periods.period.value.range)
        now = Instant.parse("2028-02-29T18:30:00Z")
        periods.updateToday()
        assertEquals(DateRange(march, march), periods.period.value.range)
    }

    @Test
    fun validatesCustomDatesAndPreservesTheSelectionUntilChanged() {
        assertTrue(periods.applyCustomRange(february, february))
        assertFalse(periods.applyCustomRange(leapDay, february))
        periods.updateToday()
        assertEquals(ReportPeriod.Custom(february, february), periods.period.value)
        periods.selectLifetime()
        periods.updateToday()
        assertEquals(DateRange(), periods.period.value.range)
        periods.selectThisMonth()
        assertEquals(ReportPeriod.ThisMonth(leapDay), periods.period.value)
    }
}
