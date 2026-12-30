package dev.cwd.accountpal.feature.reports.common

import dev.cwd.accountpal.api.common.DateRange
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.todayIn

sealed class ReportPeriod(val range: DateRange) {
    data class ThisMonth(val today: LocalDate) : ReportPeriod(
        DateRange(LocalDate(today.year, today.month, 1), today),
    )

    data object Lifetime : ReportPeriod(DateRange())

    data class Custom(val start: LocalDate, val end: LocalDate) : ReportPeriod(DateRange(start, end)) {
        init {
            require(start <= end)
        }
    }
}

/** One selection per signed-in workspace, independent of the Transactions filter. */
class ReportPeriodState(private val clock: Clock = Clock.System) {
    private val india = FixedOffsetTimeZone(UtcOffset(hours = 5, minutes = 30))
    private val selection = MutableStateFlow<ReportPeriod>(thisMonth())
    val period = selection.asStateFlow()

    private fun thisMonth() = ReportPeriod.ThisMonth(clock.todayIn(india))

    fun selectThisMonth() {
        selection.value = thisMonth()
    }

    fun selectLifetime() {
        selection.value = ReportPeriod.Lifetime
    }

    fun applyCustomRange(start: LocalDate, end: LocalDate): Boolean {
        if (start > end) return false
        selection.value = ReportPeriod.Custom(start, end)
        return true
    }

    fun updateToday() {
        if (period.value is ReportPeriod.ThisMonth) selectThisMonth()
    }
}
