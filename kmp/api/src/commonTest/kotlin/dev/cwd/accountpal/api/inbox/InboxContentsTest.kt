package dev.cwd.accountpal.api.inbox

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import kotlin.test.*
import kotlinx.datetime.LocalDate

class InboxContentsTest {
    @Test
    fun mappingsRequireAnEnabledAccountForThatSide() {
        val bank = Account("a", "Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)
        assertTrue(MappingType.SOURCE.allows(bank))
        assertFalse(MappingType.MERCHANT.allows(bank))
        assertFalse(MappingType.SOURCE.allows(bank.copy(enabled = false)))
        assertTrue(MappingType.MERCHANT.allows(bank.copy(usage = AccountUsage.DEBIT_ONLY)))
    }

    @Test
    fun readinessDoesNotDependOnExtractionCompleteness() {
        val draft = ExpenseDraft("id", LocalDate(2026, 1, 1), null, null, null, null, null,
            ExpenseDraftStatus.READY_FOR_REVIEW, false)
        assertTrue(draft.readyForReview)
        assertFalse(draft.hasMappingLabels)
        assertTrue(draft.copy(source = "Bank").hasMappingLabels)
        assertFalse(draft.copy(status = ExpenseDraftStatus.PROCESSING, amountInPaisa = 42).readyForReview)
    }
}
