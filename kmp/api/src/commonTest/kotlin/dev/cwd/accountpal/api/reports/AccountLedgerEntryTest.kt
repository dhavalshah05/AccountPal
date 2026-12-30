package dev.cwd.accountpal.api.reports

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class AccountLedgerEntryTest {
    private val entry = AccountLedgerEntry("1", LocalDate(2026, 12, 1), "Cash", "", 100, null)

    @Test
    fun acceptsBothDirectionsAndSameAccountTransfers() {
        assertTrue(entry.isValid())
        assertTrue(entry.copy(debitInPaisa = null, creditInPaisa = Long.MAX_VALUE).isValid())
        assertTrue(entry.copy(creditInPaisa = 100).isValid())
    }

    @Test
    fun rejectsMissingFieldsAndInvalidAmounts() {
        assertFalse(entry.copy(id = "").isValid())
        assertFalse(entry.copy(otherAccount = " ").isValid())
        assertFalse(entry.copy(debitInPaisa = null).isValid())
        assertFalse(entry.copy(debitInPaisa = 0).isValid())
        assertFalse(entry.copy(debitInPaisa = null, creditInPaisa = -1).isValid())
        assertFalse(entry.copy(creditInPaisa = 200).isValid())
    }
}
