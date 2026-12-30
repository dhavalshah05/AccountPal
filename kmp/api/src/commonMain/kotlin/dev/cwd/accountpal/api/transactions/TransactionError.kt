package dev.cwd.accountpal.api.transactions

enum class TransactionError {
    INVALID_AMOUNT,
    INVALID_DATE_RANGE,
    INVALID_CREDIT_ACCOUNT,
    INVALID_DEBIT_ACCOUNT,
    TRANSACTION_NOT_FOUND,
    TRANSACTION_CONFLICT,
    RESTORE_UNAVAILABLE,
}
