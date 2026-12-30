package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.implementation.transactions.dto.TransactionDeletionDto
import dev.cwd.accountpal.implementation.transactions.dto.TransactionDto
import dev.cwd.accountpal.implementation.transactions.dto.TransactionInputDto
import dev.cwd.accountpal.implementation.transactions.dto.toDomain
import dev.cwd.accountpal.implementation.transactions.dto.toDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class TransactionDtoTest {
    private val date = LocalDate(2026, 12, 1)
    private val row = TransactionDto("1", date, Long.MAX_VALUE, "2", "Cash", "3", "Travel", "  Taxi  ")

    @Test
    fun keepsAllOriginalFieldsIncludingWhitespaceAndExactPaisa() {
        val original = Transaction("1", date, Long.MAX_VALUE, "2", "Cash", "3", "Travel", "  Taxi  ")
        assertEquals(original, row.toDomain())
        assertEquals(row, original.toDto())
    }

    @Test
    fun rejectsMissingIdentitiesAndNonPositiveAmounts() {
        assertNull(row.copy(id = " ").toDomain())
        assertNull(row.copy(creditAccountId = "").toDomain())
        assertNull(row.copy(debitAccountId = "").toDomain())
        assertNull(row.copy(creditAccountName = "").toDomain())
        assertNull(row.copy(debitAccountName = "").toDomain())
        assertNull(row.copy(amountInPaisa = 0).toDomain())
    }

    @Test
    fun trimsDescriptionsOnlyForSubmittedInput() {
        val input = TransactionInput(date, 123L, "2", "3", "  Taxi  ")
        assertEquals(TransactionInputDto(date, 123L, "2", "3", "Taxi"), input.toDto())
    }

    @Test
    fun keepsTheExactReceiptForUndo() {
        val time = "2026-12-02T01:02:03.456789+05:30"
        val deletion = TransactionDeletion("1", time)
        assertEquals(deletion, TransactionDeletionDto(time).toDomain("1"))
        assertEquals(TransactionDeletionDto(time), deletion.toDto())
        assertNull(TransactionDeletionDto("").toDomain("1"))
    }
}
