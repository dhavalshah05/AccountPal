package dev.cwd.accountpal.feature.reports.common

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.closingDateLabel
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.common.todayInIndia
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate

sealed class ReportPeriod(val range: DateRange) {
    val balanceCaption: String
        get() = when (this) {
            is Custom -> "${range.closingDateLabel()} · Ledger from ${start.label()}"
            else -> range.closingDateLabel()
        }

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
    private val selection = MutableStateFlow<ReportPeriod>(thisMonth())
    val period = selection.asStateFlow()

    private fun thisMonth() = ReportPeriod.ThisMonth(todayInIndia(clock))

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
