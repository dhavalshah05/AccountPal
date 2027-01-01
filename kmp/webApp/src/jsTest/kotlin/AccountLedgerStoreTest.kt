import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class AccountLedgerStoreTest {
    private val account = Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT)
    private val zero = requireNotNull(ReportAmount.parse("0"))
    private val credit = requireNotNull(ReportAmount.parse("-9223372036854775809"))
    private val ledger = AccountLedger(account, credit, zero, zero, zero, credit, emptyList())

    @Test
    fun ledgerErrorsIncludeCommonAndDomainErrors() {
        val expected = CommonError.entries.map { it.name } + LedgerError.entries.map { it.name }
        assertEquals(expected.toSet(), WebLedgerError.entries.map { it.name }.toSet())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun mapsSummaryVariantsAndClosesBothStores() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val calls = mutableListOf<DateRange>()
        val reports = object : ReportsRepository {
            override suspend fun getFinancialSummary(range: DateRange) = error("Unexpected summary request")

            override suspend fun getBalances(range: DateRange) = error("Unexpected balances request")
            override suspend fun getAccountLedger(accountName: String, range: DateRange, history: LedgerHistory):
                RepositoryResult<AccountLedger, LedgerError> {
                calls.add(range)
                return RepositoryResult.Success(ledger)
            }
        }
        val totals = LedgerTotalsRange()
        val full = createLedgerStore("Cash", AccountLedgerMode.FullHistory, reports, totals)
        val report = createLedgerStore("Cash", AccountLedgerMode.Report(DateRange()), reports, totals)
        try {
            advanceUntilIdle()
            assertSame(full.getSnapshot(), full.getSnapshot())
            val fullData = assertIs<WebLedgerContent.Loaded>(full.getSnapshot().content)
            assertEquals(WebBalanceSide.SETTLED, assertIs<WebLedgerSummary.Totals>(fullData.summary).net.side)
            val reportData = assertIs<WebLedgerContent.Loaded>(report.getSnapshot().content)
            val summary = assertIs<WebLedgerSummary.Report>(reportData.summary)
            assertEquals("₹92,23,37,20,36,85,47,758.09", summary.closing.amount)
            assertEquals(WebBalanceSide.CREDIT, summary.closing.side)
            assertFalse(report.getSnapshot().canFilterTotals)
            assertFalse(report.actions.applyTotalsRange("", "2026-12-01"))
            assertFalse(full.actions.applyTotalsRange("2026-02-30", ""))
            assertFalse(full.actions.applyTotalsRange("2026-12-02", "2026-12-01"))
            assertTrue(full.actions.applyTotalsRange("2026-12-01", ""))
            advanceUntilIdle()
            assertEquals("2026-12-01", full.getSnapshot().start)
            assertEquals(DateRange(LocalDate(2026, 12, 1)), calls.last())
            full.close()
            report.close()
            full.actions.refresh()
            report.actions.refresh()
            advanceUntilIdle()
            assertEquals(3, calls.size)
        } finally {
            full.close()
            report.close()
            Dispatchers.resetMain()
        }
    }
}
