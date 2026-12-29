import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.delay

internal class SampleTransactionsRepository(
    private val transactions: TransactionsRepository,
    var failNextLoad: Boolean,
) : TransactionsRepository by transactions {
    var slowNextLoad = false

    override suspend fun getTransactions(range: DateRange): RepositoryResult<List<Transaction>, TransactionError> {
        val slow = slowNextLoad
        val fail = failNextLoad
        slowNextLoad = false
        failNextLoad = false
        delay(if (slow) 2500L else 350L)
        if (fail) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return transactions.getTransactions(range)
    }
}
