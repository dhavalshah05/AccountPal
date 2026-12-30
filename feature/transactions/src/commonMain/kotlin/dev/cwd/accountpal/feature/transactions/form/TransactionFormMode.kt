package dev.cwd.accountpal.feature.transactions.form

import dev.cwd.accountpal.api.common.toRupeeDecimal
import dev.cwd.accountpal.api.inbox.ExpenseDraft
import dev.cwd.accountpal.api.transactions.Transaction
import kotlinx.datetime.LocalDate

sealed interface TransactionFormMode {
    val initialData: TransactionFormData

    data class Create(val initialDate: LocalDate) : TransactionFormMode {
        override val initialData = TransactionFormData(date = initialDate)
    }

    data class ReviewExpense(val draft: ExpenseDraft) : TransactionFormMode {
        init {
            require(draft.readyForReview)
        }

        override val initialData = TransactionFormData(
            amount = draft.amountInPaisa?.toRupeeDecimal().orEmpty(),
            date = draft.date,
            creditAccountId = draft.creditAccountId,
            debitAccountId = draft.debitAccountId,
            description = draft.merchant.orEmpty(),
        )
    }

    data class Edit(val original: Transaction) : TransactionFormMode {
        override val initialData = TransactionFormData.from(original)
    }
}
