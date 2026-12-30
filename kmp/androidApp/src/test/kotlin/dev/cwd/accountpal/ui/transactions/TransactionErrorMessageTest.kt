package dev.cwd.accountpal.ui.transactions

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionActionError
import kotlin.test.Test
import kotlin.test.assertEquals

class TransactionErrorMessageTest {
    @Test
    fun explainsUnavailableUndoAndChangedTransactions() {
        val unavailable = TransactionActionError.Business(TransactionError.RESTORE_UNAVAILABLE)
        val conflict = TransactionActionError.Business(TransactionError.TRANSACTION_CONFLICT)
        assertEquals("This deletion is no longer available to undo.", unavailable.message())
        assertEquals("This transaction has changed. Review the latest details before deleting it.", conflict.message())
    }

    @Test
    fun suggestsRecoveryForConnectivityFailures() {
        val offline = TransactionActionError.Common(CommonError.NETWORK_UNAVAILABLE)
        assertEquals("Check your internet connection and try again.", offline.message())
    }
}
