package dev.cwd.accountpal

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate

internal class TestReports : ReportsRepository {
    val bank = Account("1", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    val card = bank.copy(id = "2", name = "Card", enabled = false)
    var ledgerAccounts = listOf(bank, card)
    var balances = listOf(
        AccountBalance("Card", ReportAmount.fromPaisa(-125000)),
        AccountBalance("Bank", ReportAmount.fromPaisa(-300)),
        AccountBalance("Rent", ReportAmount.fromPaisa(4100)),
        AccountBalance("Cash", ReportAmount.ZERO),
    )
    val dates = mutableListOf<LocalDate?>()
    val requests = mutableListOf<LedgerRequest>()
    var offline = false
    var gate: CompletableDeferred<Unit>? = null
    var ledgerError: LedgerError? = null
    var entries = listOf(
        AccountLedgerEntry("one", LocalDate(2026, 1, 2), "Shop", "Snacks", null, 500),
        AccountLedgerEntry("two", LocalDate(2026, 1, 2), "Refund", "", 200, null),
        AccountLedgerEntry("three", LocalDate(2026, 1, 1), "Bank", "Internal", 150, 150),
    )

    val summaryRequests = mutableListOf<DateRange>()
    var summary = FinancialSummary(
        income = ReportAmount.ZERO,
        expenses = ReportAmount.ZERO,
        savings = ReportAmount.ZERO,
        assets = ReportAmount.ZERO,
        liabilities = ReportAmount.ZERO,
        netWorth = ReportAmount.ZERO,
        expensesByAccount = emptyList(),
        balances = emptyList(),
    )

    override suspend fun getFinancialSummary(range: DateRange): RepositoryResult<FinancialSummary, Nothing> {
        summaryRequests.add(range)
        gate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return RepositoryResult.Success(summary)
    }

    override suspend fun getBalances(range: DateRange): RepositoryResult<List<AccountBalance>, Nothing> {
        dates.add(range.end)
        gate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return RepositoryResult.Success(balances)
    }

    override suspend fun getAccountLedger(
        accountName: String,
        range: DateRange,
        history: LedgerHistory,
    ): RepositoryResult<AccountLedger, LedgerError> {
        requests.add(LedgerRequest(accountName, range, history))
        gate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        ledgerError?.let { return RepositoryResult.Failure(it) }
        val ledger = AccountLedger(
            account = ledgerAccounts.find { it.name == accountName } ?: bank.copy(name = accountName),
            opening = ReportAmount.fromPaisa(100),
            debit = ReportAmount.fromPaisa(350),
            credit = ReportAmount.fromPaisa(650),
            net = ReportAmount.fromPaisa(-300),
            closing = ReportAmount.fromPaisa(-200),
            entries = entries,
        )
        return RepositoryResult.Success(ledger)
    }
}

internal data class LedgerRequest(val name: String, val range: DateRange, val history: LedgerHistory)
