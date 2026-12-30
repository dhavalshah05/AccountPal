package dev.cwd.accountpal.api.transactions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class TransactionInputTest {
    private val input = TransactionInput(
        date = LocalDate.parse("2026-12-01"),
        amountInPaisa = 12345L,
        creditAccountId = "bank",
        debitAccountId = "groceries",
    )

    @Test
    fun acceptsTheEntirePositivePaisaRange() {
        assertNull(input.copy(amountInPaisa = 1L).validate())
        assertNull(input.copy(amountInPaisa = Long.MAX_VALUE).validate())
    }

    @Test
    fun rejectsNonPositiveAmounts() {
        for (amount in listOf(0L, -1L, Long.MIN_VALUE)) {
            assertEquals(TransactionError.INVALID_AMOUNT, input.copy(amountInPaisa = amount).validate())
        }
    }

    @Test
    fun rejectsBlankAccountIdsOnTheirRespectiveSides() {
        for (id in listOf("", " \t\n")) {
            assertEquals(TransactionError.INVALID_CREDIT_ACCOUNT, input.copy(creditAccountId = id).validate())
            assertEquals(TransactionError.INVALID_DEBIT_ACCOUNT, input.copy(debitAccountId = id).validate())
        }
    }

    @Test
    fun allowsTheSameAccountOnBothSides() {
        assertNull(input.copy(debitAccountId = input.creditAccountId).validate())
    }

    @Test
    fun descriptionIsOptionalAndMayBeBlank() {
        assertEquals("", input.description)
        assertNull(input.validate())
        val blank = input.copy(description = "  \n")
        assertEquals("", blank.trimmedDescription)
        assertNull(blank.validate())
    }

    @Test
    fun trimsOnlyOuterWhitespaceFromDescription() {
        val transaction = input.copy(description = "  Monthly  Shop\nApples\t")
        assertEquals("Monthly  Shop\nApples", transaction.trimmedDescription)
    }
}
