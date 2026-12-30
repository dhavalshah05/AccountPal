package dev.cwd.accountpal.api.transactions

/** Keep the exact server timestamp so undo applies only to this deletion. */
data class TransactionDeletion(
    val transactionId: String,
    val deletedAt: String,
)
