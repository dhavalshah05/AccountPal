package dev.cwd.accountpal.rn

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal class SplitwiseDate(isoDate: String) {
    private val target = parse(isoDate, "yyyy-MM-dd", Locale.US)
        ?: throw IllegalArgumentException("Invalid entry date")
    val day = target.get(Calendar.DAY_OF_MONTH)

    fun monthsFrom(heading: String): Int? {
        val shown = parse(heading, "MMMM yyyy", Locale.getDefault())
            ?: parse(heading, "MMMM yyyy", Locale.US)
            ?: return null
        val years = target.get(Calendar.YEAR) - shown.get(Calendar.YEAR)
        return years * 12 + target.get(Calendar.MONTH) - shown.get(Calendar.MONTH)
    }

    // The grid can include the same day number from both adjacent months.
    fun indexInGrid(days: List<Int>): Int? {
        val first = days.indexOf(1)
        if (first !in 0..6) return null
        val count = target.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (number in 1..count) {
            if (days.getOrNull(first + number - 1) != number) return null
        }
        return first + day - 1
    }

    private fun parse(text: String, pattern: String, locale: Locale): Calendar? {
        val format = SimpleDateFormat(pattern, locale)
        format.isLenient = false
        val date = format.parse(text, java.text.ParsePosition(0)) ?: return null
        if (!format.format(date).equals(text, ignoreCase = true)) return null
        return format.calendar
    }
}
