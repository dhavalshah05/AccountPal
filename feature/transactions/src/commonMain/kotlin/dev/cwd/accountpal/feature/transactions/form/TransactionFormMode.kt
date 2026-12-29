package dev.cwd.accountpal.feature.transactions.form

import dev.cwd.accountpal.api.transactions.Transaction
import kotlinx.datetime.LocalDate

sealed interface TransactionFormMode {
    val initialData: TransactionFormData

    data class Create(val initialDate: LocalDate) : TransactionFormMode {
        override val initialData = TransactionFormData(date = initialDate)
    }

    data class Edit(val original: Transaction) : TransactionFormMode {
        override val initialData = TransactionFormData.from(original)
    }
}
