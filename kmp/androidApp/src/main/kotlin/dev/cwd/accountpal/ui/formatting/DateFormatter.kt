package dev.cwd.accountpal.ui.formatting

import dev.cwd.accountpal.api.common.DateRange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char

private val displayDate = LocalDate.Format {
    day(Padding.NONE)
    char(' ')
    monthName(MonthNames.ENGLISH_ABBREVIATED)
    char(' ')
    year()
}

internal fun LocalDate.label(): String = displayDate.format(this)

internal fun DateRange.label(): String {
    val first = start
    val last = end
    return when {
        first != null && last != null -> "${first.label()} – ${last.label()}"
        first != null -> "From ${first.label()}"
        last != null -> "Through ${last.label()}"
        else -> "All dates"
    }
}

// Material date pickers represent calendar days at midnight UTC.
private const val MILLIS_PER_DAY = 86_400_000L

internal fun LocalDate.pickerMillis(): Long = toEpochDays() * MILLIS_PER_DAY

internal fun dateFromPicker(millis: Long): LocalDate = LocalDate.fromEpochDays(millis / MILLIS_PER_DAY)
