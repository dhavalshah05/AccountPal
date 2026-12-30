package dev.cwd.accountpal.feature.transactions.listing

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class TransactionsBrowserTest {
    @Test
    fun groupsTransactionsOnTheBrowserMainDispatcherWithoutLosingPaisa() = runTest {
        val date = LocalDate.parse("2026-12-15")
        val transaction = Transaction("1", date, Long.MAX_VALUE, "2", "Bank", "3", "Cash", "")
        val repository = TestTransactionsRepository()
        repository.load = { RepositoryResult.Success(listOf(transaction)) }
        val store = ViewModelStore()
        try {
            val viewModel = store.getOrCreate { TransactionsViewModel(repository) }
            val state = viewModel.state.first { it.content != TransactionsContent.Loading }
            val group = TransactionGroup(date, listOf(transaction))
            assertEquals(TransactionsContent.Loaded(listOf(group)), state.content)
        } finally {
            store.clear()
        }
    }
}
