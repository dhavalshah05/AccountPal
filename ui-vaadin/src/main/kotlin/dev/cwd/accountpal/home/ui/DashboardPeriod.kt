package dev.cwd.accountpal.home.ui

import com.vaadin.flow.router.QueryParameters
import dev.cwd.accountpal.accounts.LedgerDateRange
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

internal enum class DashboardPeriod(val label: String, val parameter: String) {
	THIS_MONTH("This month", "month"),
	LIFETIME("Lifetime", "lifetime"),
	CUSTOM("Custom range", "custom"),
}

internal data class DashboardSelection(val period: DashboardPeriod, val range: LedgerDateRange) {
	fun parameters(account: String? = null): QueryParameters {
		val values = mutableMapOf("period" to period.parameter)
		if (account != null) values["account"] = account
		if (period == DashboardPeriod.CUSTOM || account != null) {
			range.start?.let { values["start"] = it.toString() }
			range.end?.let { values["end"] = it.toString() }
		}
		return QueryParameters.simple(values)
	}

	companion object {
		fun thisMonth(today: LocalDate = LocalDate.now(ZoneId.of("Asia/Kolkata"))): DashboardSelection {
			return DashboardSelection(DashboardPeriod.THIS_MONTH, LedgerDateRange(today.withDayOfMonth(1), today))
		}

		fun read(query: QueryParameters): DashboardSelection? {
			val values = query.parameters
			val period = DashboardPeriod.entries.find { it.parameter == values["period"]?.singleOrNull() } ?: return null
			return when (period) {
				DashboardPeriod.LIFETIME -> DashboardSelection(period, LedgerDateRange())
				DashboardPeriod.THIS_MONTH -> if ("end" in values) datedSelection(period, values) else thisMonth()
				DashboardPeriod.CUSTOM -> if ("start" !in values && "end" !in values) {
					DashboardSelection(period, LedgerDateRange())
				} else {
					datedSelection(period, values)
				}
			}
		}

		private fun datedSelection(period: DashboardPeriod, values: Map<String, List<String>>): DashboardSelection? {
			val start = parseDate(values["start"]?.singleOrNull()) ?: return null
			val end = parseDate(values["end"]?.singleOrNull()) ?: return null
			if (start > end) return null
			return DashboardSelection(period, LedgerDateRange(start, end))
		}

		private fun parseDate(value: String?): LocalDate? {
			return try {
				value?.let(LocalDate::parse)
			} catch (_: DateTimeParseException) {
				null
			}
		}
	}
}
