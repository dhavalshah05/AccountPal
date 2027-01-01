import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportError
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class OverviewStoreTest {
    @Test
    fun matchesSharedEnums() {
        assertEquals(FinancialMetric.entries.map { it.name }, WebFinancialMetric.entries.map { it.name })
        val errors = CommonError.entries.map { it.name } + ReportError.entries.map { it.name }
        assertEquals(errors.toSet(), WebReportError.entries.map { it.name }.toSet())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun keepsSummaryInKotlinAndRefreshesAfterBothKindsOfWrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val calls = mutableListOf<DateRange>()
        val zero = ReportAmount.ZERO
        val big = requireNotNull(ReportAmount.parse("-9223372036854775809"))
        val summary = FinancialSummary(big, zero, big, zero, zero, zero, emptyList(), emptyList())
        val reports = object : ReportsRepository {
            override suspend fun getBalances(range: DateRange) = error("Unexpected balances request")
            override suspend fun getAccountLedger(accountName: String, range: DateRange, history: LedgerHistory) =
                error("Unexpected ledger request")

            override suspend fun getFinancialSummary(range: DateRange): RepositoryResult<FinancialSummary, ReportError> {
                calls.add(range)
                return RepositoryResult.Success(summary)
            }
        }
        val session = SampleTransactionsSession(startEmpty = true)
        val periods = ReportPeriodState(object : Clock {
            override fun now() = Instant.parse("2026-12-15T12:00:00Z")
        })
        val store = createOverviewStore(reports, session.accountsRepository, session.transactionsRepository, periods)
        try {
            assertNull(store.actions.createMetricBreakdownStore(WebFinancialMetric.INCOME))
            advanceUntilIdle()
            assertSame(store.getSnapshot(), store.getSnapshot())
            assertEquals("−₹92,23,37,20,36,85,47,758.09", assertIs<WebOverviewContent.Loaded>(store.getSnapshot().content).income)
            assertFalse(store.actions.applyCustomRange("", "2026-12-31"))
            assertTrue(store.actions.applyCustomRange("2026-12-01", "2026-12-31"))
            advanceUntilIdle()
            val storeForAssets = requireNotNull(store.actions.createMetricBreakdownStore(WebFinancialMetric.ASSETS))
            advanceUntilIdle()
            val snapshot = storeForAssets.getSnapshot()
            assertNull(snapshot.start)
            assertEquals("2026-12-31", snapshot.end)
            assertIs<WebBreakdownContent.Loaded>(snapshot.content)
            storeForAssets.close()
            storeForAssets.actions.retry()
            assertSame(snapshot, storeForAssets.getSnapshot())
            assertEquals(2, calls.size)
            session.accountsRepository.createAccount(CreateAccount("Bank", AccountType.ASSET))
            advanceUntilIdle()
            session.accountsRepository.createAccount(CreateAccount("Food", AccountType.EXPENSE))
            advanceUntilIdle()
            val accounts = assertIs<RepositoryResult.Success<List<Account>>>(session.accountsRepository.getAccounts()).data
            val bank = accounts.first()
            val food = accounts.last()
            session.transactionsRepository.createTransaction(TransactionInput(LocalDate(2026, 12, 1), 50, bank.id, food.id))
            advanceUntilIdle()
            assertEquals(5, calls.size)
            store.close()
            periods.selectLifetime()
            store.actions.refresh()
            advanceUntilIdle()
            assertEquals(5, calls.size)
        } finally {
            store.close()
            Dispatchers.resetMain()
        }
    }
}
