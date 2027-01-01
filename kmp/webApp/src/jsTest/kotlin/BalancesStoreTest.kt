import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.balances.BalancesEmptyReason
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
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

class BalancesStoreTest {
    @Test
    fun mirrorsSharedEnumsAndExposesExactUnsignedRupees() {
        assertEquals(BalanceSide.entries.map { it.name }, WebBalanceSide.entries.map { it.name })
        assertEquals(BalanceSortOrder.entries.map { it.name }, WebBalanceSortOrder.entries.map { it.name })
        assertEquals(BalancesEmptyReason.entries.map { it.name }, WebBalancesEmptyReason.entries.map { it.name })
        val amount = requireNotNull(ReportAmount.parse("-9223372036854775809"))
        val row = WebAccountBalance(AccountBalance("Loan", amount))
        assertEquals("₹92,23,37,20,36,85,47,758.09", row.amount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sharedPeriodAndBothRepositoryNotificationsReloadTheStore() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val calls = mutableListOf<LocalDate?>()
        val reports = object : ReportsRepository {
            override suspend fun getFinancialSummary(range: DateRange) = error("Unexpected summary request")

            override suspend fun getAccountLedger(
                accountName: String,
                range: DateRange,
                history: LedgerHistory,
            ): RepositoryResult<AccountLedger, LedgerError> = error("Unexpected ledger request")

            override suspend fun getBalances(range: DateRange): RepositoryResult<List<AccountBalance>, Nothing> {
                calls.add(range.end)
                return RepositoryResult.Success(emptyList())
            }
        }
        val session = SampleTransactionsSession()
        val periods = ReportPeriodState()
        val store = createBalancesStore(reports, session.accountsRepository, session.transactionsRepository, periods)
        try {
            advanceUntilIdle()
            assertSame(store.getSnapshot(), store.getSnapshot())
            val loaded = assertIs<WebBalancesContent.Loaded>(store.getSnapshot().content)
            assertEquals(WebBalancesEmptyReason.NO_ACCOUNTS, loaded.emptyReason)
            assertFalse(store.actions.applyCustomRange("", "2026-12-01"))
            assertFalse(store.actions.applyCustomRange("2026-02-30", "2026-12-01"))
            assertFalse(store.actions.applyCustomRange("2026-12-02", "2026-12-01"))
            periods.selectLifetime()
            advanceUntilIdle()
            assertEquals(WebReportPeriodKind.LIFETIME, store.getSnapshot().period.kind)
            assertTrue(store.actions.applyCustomRange("2026-12-01", "2026-12-02"))
            advanceUntilIdle()
            assertEquals("2026-12-01", store.getSnapshot().period.start)
            assertEquals("2026-12-02", store.getSnapshot().period.end)
            session.accountsRepository.createAccount(CreateAccount("New", AccountType.ASSET))
            advanceUntilIdle()
            val date = LocalDate(2026, 12, 2)
            session.transactionsRepository.createTransaction(TransactionInput(date, 100L, "1", "2"))
            advanceUntilIdle()
            assertEquals(5, calls.size)
            assertEquals(listOf(null, date, date, date), calls.drop(1))

            store.close()
            periods.selectLifetime()
            store.actions.refresh()
            advanceUntilIdle()
            assertEquals(5, calls.size)
            assertEquals("2026-12-02", store.getSnapshot().period.end)
        } finally {
            store.close()
            Dispatchers.resetMain()
        }
    }
}
