package dev.cwd.accountpal.feature.transactions.form

import dev.cwd.accountpal.api.common.parsePaisa
import dev.cwd.accountpal.api.common.toRupeeDecimal
import dev.cwd.accountpal.api.transactions.Transaction
import kotlinx.datetime.LocalDate

data class TransactionFormData(
    val amount: String = "",
    val date: LocalDate?,
    val creditAccountId: String? = null,
    val debitAccountId: String? = null,
    val description: String = "",
) {
    fun hasChangesComparedTo(initial: TransactionFormData): Boolean =
        date != initial.date ||
            creditAccountId != initial.creditAccountId ||
            debitAccountId != initial.debitAccountId ||
            description.trim() != initial.description.trim() ||
            amountChanged(initial.amount)

    private fun amountChanged(initial: String): Boolean {
        if (amount == initial) return false
        val paisa = parsePaisa(amount) ?: return true
        return paisa != parsePaisa(initial)
    }

    companion object {
        fun from(original: Transaction) = TransactionFormData(
            amount = original.amountInPaisa.toRupeeDecimal(),
            date = original.date,
            creditAccountId = original.creditAccountId,
            debitAccountId = original.debitAccountId,
            description = original.description,
        )
    }
}
