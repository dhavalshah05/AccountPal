import dev.cwd.accountpal.api.common.DateRange
import kotlinx.datetime.LocalDate

internal fun parseDateRange(start: String, end: String): DateRange? {
    val first = if (start.isEmpty()) null else LocalDate.Formats.ISO.parseOrNull(start) ?: return null
    val last = if (end.isEmpty()) null else LocalDate.Formats.ISO.parseOrNull(end) ?: return null
    return DateRange(first, last).takeIf { it.isValid() }
}
