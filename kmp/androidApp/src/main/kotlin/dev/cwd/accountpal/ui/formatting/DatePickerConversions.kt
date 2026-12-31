package dev.cwd.accountpal.ui.formatting

import kotlinx.datetime.LocalDate

// Material date pickers represent calendar days at midnight UTC.
private const val MILLIS_PER_DAY = 86_400_000L

internal fun LocalDate.pickerMillis(): Long = toEpochDays() * MILLIS_PER_DAY

internal fun dateFromPicker(millis: Long): LocalDate = LocalDate.fromEpochDays(millis / MILLIS_PER_DAY)
