package dev.cwd.accountpal.feature.transactions.listing

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.transactions.Transaction
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DailySpendingTest {
    private val date = LocalDate(2026, 12, 28)
    private val types = mapOf(
        "Bank" to AccountType.ASSET,
        "Card" to AccountType.LIABILITY,
        "Salary" to AccountType.INCOME,
        "Groceries" to AccountType.EXPENSE,
        "Lunch" to AccountType.EXPENSE,
    )

    private fun entry(credit: String, debit: String, paisa: Long) =
        Transaction("$credit-$debit", date, paisa, credit, credit, debit, debit, "")

    @Test
    fun countsExpensesLessRefundsAndExcludesTransfersAndIncome() {
        val entries = listOf(
            entry("Card", "Lunch", 1050),
            entry("Bank", "Groceries", 2500),
            entry("Groceries", "Bank", 501),
            entry("Groceries", "Lunch", 200),
            entry("Salary", "Bank", 500000),
            entry("Bank", "Card", 15000),
        )
        assertEquals(ReportAmount.fromPaisa(3049), TransactionGroup(date, entries).totalSpent(types))
    }

    @Test
    fun refundOnlyDayIsNegativeAndTransferOnlyDayIsZero() {
        val refund = TransactionGroup(date, listOf(entry("Lunch", "Bank", 1000)))
        val transfer = TransactionGroup(date, listOf(entry("Bank", "Card", 1000)))
        assertEquals(ReportAmount.fromPaisa(-1000), refund.totalSpent(types))
        assertEquals(ReportAmount.ZERO, transfer.totalSpent(types))
        assertEquals("Spent −₹10", refund.spendingLabel(types))
        assertEquals("Spent ₹0", transfer.spendingLabel(types))
    }

    @Test
    fun missingAccountsNeverProduceAPartialTotal() {
        val day = TransactionGroup(date, listOf(entry("Bank", "Lunch", 100), entry("Cash", "Lunch", 500)))
        assertNull(day.totalSpent(types))
        assertEquals("Spent —", day.spendingLabel(types))
    }

    @Test
    fun preservesPaisaWhenTheTotalExceedsLong() {
        val day = TransactionGroup(date, listOf(entry("Card", "Lunch", Long.MAX_VALUE), entry("Bank", "Lunch", 1)))
        assertEquals("9223372036854775808", day.totalSpent(types)?.paisa)
    }
}
