@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.formatMagnitude
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.reports.balanceSide
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerContent
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenError
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenState
import dev.cwd.accountpal.feature.reports.ledger.LedgerDateGroup
import dev.cwd.accountpal.feature.reports.ledger.LedgerEntryRow
import dev.cwd.accountpal.feature.reports.ledger.LedgerFilter
import dev.cwd.accountpal.feature.reports.ledger.LedgerSummary

@JsExport
enum class WebLedgerFilter {
    ALL, CREDIT, DEBIT;

    val label get() = LedgerFilter.valueOf(name).label
}

@JsExport
enum class WebLedgerError {
    NETWORK_UNAVAILABLE, TIMEOUT, UNAUTHORIZED, SERVER_ERROR, UNKNOWN,
    INVALID_DATE_RANGE, ACCOUNT_UNAVAILABLE,
}

private fun AccountLedgerScreenError.toWebError() = when (this) {
    is AccountLedgerScreenError.Common -> WebLedgerError.valueOf(error.name)
    is AccountLedgerScreenError.Ledger -> WebLedgerError.valueOf(error.name)
}

@JsExport
class WebLedgerBalance internal constructor(value: ReportAmount) {
    val amount = formatMagnitude(value)
    val side = WebBalanceSide.valueOf(value.balanceSide.name)
}

@JsExport
sealed class WebLedgerSummary {
    class Totals internal constructor(summary: LedgerSummary.Totals) : WebLedgerSummary() {
        val debit = formatMagnitude(summary.debit)
        val credit = formatMagnitude(summary.credit)
        val net = WebLedgerBalance(summary.net)
    }

    class Activity internal constructor(summary: LedgerSummary.Activity) : WebLedgerSummary() {
        val debit = formatMagnitude(summary.debit)
        val credit = formatMagnitude(summary.credit)
        val label = summary.label
        val net = formatMoney(summary.net)
    }

    class Report internal constructor(summary: LedgerSummary.Report) : WebLedgerSummary() {
        val debit = formatMagnitude(summary.debit)
        val credit = formatMagnitude(summary.credit)
        val opening = WebLedgerBalance(summary.opening)
        val closing = WebLedgerBalance(summary.closing)
    }
}

@JsExport
class WebLedgerEntry internal constructor(entry: LedgerEntryRow) {
    val id = entry.id
    val title = entry.title
    val subtitle = entry.subtitle
    val showSideLabels = entry.showSideLabels
    val debit = entry.debit
    val credit = entry.credit
}

@JsExport
class WebLedgerDateGroup internal constructor(group: LedgerDateGroup) {
    val date = group.date.toString()
    val dateLabel = group.date.label()
    val entries = group.entries.map(::WebLedgerEntry).asJsReadonlyArrayView()
}

@JsExport
sealed class WebLedgerContent {
    object Loading : WebLedgerContent()

    class Error internal constructor(content: AccountLedgerContent.Error) : WebLedgerContent() {
        val error = content.error.toWebError()
    }

    class Loaded internal constructor(content: AccountLedgerContent.Loaded) : WebLedgerContent() {
        val account = WebAccount(content.account)
        val summary = when (val value = content.summary) {
            is LedgerSummary.Totals -> WebLedgerSummary.Totals(value)
            is LedgerSummary.Activity -> WebLedgerSummary.Activity(value)
            is LedgerSummary.Report -> WebLedgerSummary.Report(value)
        }
        val groups = content.groups.map(::WebLedgerDateGroup).asJsReadonlyArrayView()
        val isRefreshing = content.isRefreshing
        val refreshError = content.refreshError?.toWebError()
    }
}

@JsExport
class AccountLedgerSnapshot internal constructor(state: AccountLedgerScreenState) {
    val accountName = state.accountName
    val filter = WebLedgerFilter.valueOf(state.filter.name)
    val canFilterTotals = state.mode == AccountLedgerMode.FullHistory
    val rangeLabel = state.range.label()
    val start = state.range.start?.toString()
    val end = state.range.end?.toString()
    val content = when (val value = state.content) {
        AccountLedgerContent.Loading -> WebLedgerContent.Loading
        is AccountLedgerContent.Error -> WebLedgerContent.Error(value)
        is AccountLedgerContent.Loaded -> WebLedgerContent.Loaded(value)
    }
}
