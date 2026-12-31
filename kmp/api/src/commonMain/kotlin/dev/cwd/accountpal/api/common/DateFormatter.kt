package dev.cwd.accountpal.api.common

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

fun LocalDate.label(): String = displayDate.format(this)

fun DateRange.label(): String {
    val first = start
    val last = end
    return when {
        first != null && first == last -> first.label()
        first != null && last != null -> "${first.label()} – ${last.label()}"
        first != null -> "From ${first.label()}"
        last != null -> "Through ${last.label()}"
        else -> "All dates"
    }
}

fun DateRange.closingDateLabel(): String = end?.let { "As of ${it.label()}" } ?: "All dates"
