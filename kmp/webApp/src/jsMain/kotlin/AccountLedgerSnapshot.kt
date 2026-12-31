@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.formatMagnitude
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import dev.cwd.accountpal.api.reports.balanceSide
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerContent
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenError
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenState
import dev.cwd.accountpal.feature.reports.ledger.LedgerDateGroup
import dev.cwd.accountpal.feature.reports.ledger.LedgerSummary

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

    class Report internal constructor(summary: LedgerSummary.Report) : WebLedgerSummary() {
        val debit = formatMagnitude(summary.debit)
        val credit = formatMagnitude(summary.credit)
        val opening = WebLedgerBalance(summary.opening)
        val closing = WebLedgerBalance(summary.closing)
    }
}

@JsExport
class WebLedgerEntry internal constructor(entry: AccountLedgerEntry) {
    val id = entry.id
    val otherAccount = entry.otherAccount
    val description = entry.description
    val debit = entry.debitInPaisa?.let { formatMoney(it) }
    val credit = entry.creditInPaisa?.let { formatMoney(it) }
}

@JsExport
class WebLedgerDateGroup internal constructor(group: LedgerDateGroup) {
    val date = group.date.toString()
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
    val canFilterTotals = state.mode == AccountLedgerMode.FullHistory
    val start = state.range.start?.toString()
    val end = state.range.end?.toString()
    val content = when (val value = state.content) {
        AccountLedgerContent.Loading -> WebLedgerContent.Loading
        is AccountLedgerContent.Error -> WebLedgerContent.Error(value)
        is AccountLedgerContent.Loaded -> WebLedgerContent.Loaded(value)
    }
}
