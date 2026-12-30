package dev.cwd.accountpal.api.common

import kotlinx.datetime.LocalDate

data class DateRange(
    val start: LocalDate? = null,
    val end: LocalDate? = null,
) {
    fun isValid(): Boolean = start == null || end == null || start <= end

    fun includes(date: LocalDate): Boolean =
        (start == null || date >= start) && (end == null || date <= end)
}
