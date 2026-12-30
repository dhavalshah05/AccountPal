package dev.cwd.accountpal.api.inbox

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.transactions.TransactionInput
import kotlinx.datetime.LocalDate

data class InboxContents(val drafts: List<ExpenseDraft>, val mappings: List<AccountMapping>)

enum class ExpenseDraftStatus { PROCESSING, RETRYING, READY_FOR_REVIEW }

data class ExpenseDraft(
    val id: String,
    val date: LocalDate,
    val amountInPaisa: Long?,
    val source: String?,
    val merchant: String?,
    val creditAccountId: String?,
    val debitAccountId: String?,
    val status: ExpenseDraftStatus,
    val possibleDuplicate: Boolean,
) {
    val readyForReview get() = status == ExpenseDraftStatus.READY_FOR_REVIEW
    val hasMappingLabels get() = !source.isNullOrBlank() || !merchant.isNullOrBlank()
}

enum class MappingType {
    MERCHANT, SOURCE;

    fun allows(account: Account) = when (this) {
        MERCHANT -> account.canDebit
        SOURCE -> account.canCredit
    }
}

data class AccountMapping(val id: String, val type: MappingType, val label: String, val accountId: String)

data class ExpenseApproval(val entry: TransactionInput, val remember: Boolean, val confirmDuplicate: Boolean)

class SharedAlert(val owner: String, val text: String, val received: LocalDate)
