package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.transactions.Transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class BreakdownCalculatorTest {
    private fun amount(value: Long) = ReportAmount.fromPaisa(value)
    private fun account(name: String, type: AccountType, enabled: Boolean = true) =
        Account(name, name, type, enabled, AccountUsage.CREDIT_AND_DEBIT)
    private fun transfer(credit: String, debit: String, paisa: Long) =
        Transaction("id", LocalDate(2026, 12, 1), paisa, credit, credit, debit, debit, "")

    private val accounts = listOf(
        account("Bank", AccountType.ASSET), account("Overdraft", AccountType.ASSET),
        account("Card", AccountType.LIABILITY), account("Overpaid", AccountType.LIABILITY),
        account("Salary", AccountType.INCOME), account("Trip", AccountType.EXPENSE),
        account("Food", AccountType.EXPENSE, false), account("Idle", AccountType.EXPENSE),
        account("Refund", AccountType.EXPENSE), account("Even", AccountType.EXPENSE),
        account("Opening", AccountType.EQUITY),
    )
    private val summary = FinancialSummary(
        amount(1000), amount(-300), amount(1300), amount(4500), amount(300), amount(4200), emptyList(),
        listOf(
            AccountBalance("Bank", amount(5000)), AccountBalance("Overdraft", amount(-500)),
            AccountBalance("Card", amount(-400)), AccountBalance("Overpaid", amount(100)),
        ),
    )
    private val entries = listOf(
        transfer("Salary", "Bank", 1100), transfer("Bank", "Salary", 100),
        transfer("Bank", "Trip", 100), transfer("Bank", "Food", 100),
        transfer("Refund", "Bank", 500), transfer("Even", "Even", 90),
    )
    private fun sections(metric: FinancialMetric) =
        requireNotNull(BreakdownCalculator.calculate(metric, summary, accounts, entries)).sections

    @Test
    fun incomeIncludesReversals() {
        val row = sections(FinancialMetric.INCOME).single().accounts.single()
        assertEquals(amount(1000), row.amount)
        assertEquals(AccountActivity(amount(100), amount(1100)), row.activity)
    }

    @Test
    fun expensesKeepDisabledAndNetZeroActivityButSkipIdleAccounts() {
        val rows = sections(FinancialMetric.EXPENSES).single().accounts
        assertEquals(listOf("Food", "Trip", "Even", "Refund"), rows.map { it.account.name })
        assertEquals(AccountActivity(amount(90), amount(90)), rows[2].activity)
        assertEquals(amount(-500), rows.last().amount)
    }

    @Test
    fun positionsPreserveOverdraftAndOverpaymentSignsAndExcludeEquity() {
        val assets = sections(FinancialMetric.ASSETS).single()
        val liabilities = sections(FinancialMetric.LIABILITIES).single()
        assertEquals(listOf(amount(5000), amount(-500)), assets.accounts.map { it.amount })
        assertEquals(listOf(amount(400), amount(-100)), liabilities.accounts.map { it.amount })
        assertEquals(listOf(assets, liabilities), sections(FinancialMetric.NET_WORTH))
    }

    @Test
    fun missingBalancesAndInconsistentSectionTotalsRejectTheWholeBreakdown() {
        val metric = FinancialMetric.NET_WORTH
        assertNull(BreakdownCalculator.calculate(metric, summary.copy(balances = emptyList()), accounts, entries))
        assertNull(BreakdownCalculator.calculate(metric, summary.copy(netWorth = amount(0)), accounts, entries))
        val shifted = summary.copy(assets = amount(4501), liabilities = amount(301))
        assertNull(BreakdownCalculator.calculate(metric, shifted, accounts, entries))
        assertNull(BreakdownCalculator.calculate(FinancialMetric.EXPENSES, summary, accounts, emptyList()))
    }

    @Test
    fun amountsLargerThanLongStayExact() {
        val big = requireNotNull(ReportAmount.parse("18446744073709551614"))
        val payments = List(2) { transfer("Bank", "Trip", Long.MAX_VALUE) }
        val result = BreakdownCalculator.calculate(FinancialMetric.EXPENSES, summary.copy(expenses = big), accounts, payments)
        assertEquals(big, result?.sections?.single()?.accounts?.single()?.amount)
    }

    @Test
    fun emptyGroupsAndZeroBalancesAreValid() {
        val empty = summary.copy(assets = amount(0), liabilities = amount(0), netWorth = amount(0))
        val result = BreakdownCalculator.calculate(FinancialMetric.NET_WORTH, empty, emptyList(), emptyList())
        assertEquals(2, result?.sections?.size)
        assertTrue(result!!.sections.all { it.accounts.isEmpty() })
        val zero = empty.copy(balances = listOf(AccountBalance("Bank", amount(0))))
        val assets = BreakdownCalculator.calculate(FinancialMetric.ASSETS, zero, accounts.take(1), emptyList())
        assertEquals(amount(0), assets?.sections?.single()?.accounts?.single()?.amount)
    }
}
