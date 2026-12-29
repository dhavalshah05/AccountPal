package dev.cwd.accountpal.api.accounts

import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.Flow

interface AccountsRepository {
    /** Refresh after a successful write or a type conflict. Load the current list on first use. */
    val accountChanges: Flow<Unit>

    /** Lists the current user's accounts in name order, including disabled accounts. */
    suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing>

    /**
     * Saves the trimmed name. Rejects blank names with [AccountError.EMPTY_NAME].
     * Returns [AccountError.DUPLICATE_NAME] if any of this user's accounts,
     * including disabled ones, has the same name ignoring case.
     */
    suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError>

    /**
     * Returns [AccountError.ACCOUNT_NOT_FOUND] for an unknown account.
     * If the stored type differs from [UpdateAccount.previousType], leave all fields unchanged
     * and return [AccountError.ACCOUNT_CONFLICT].
     */
    suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError>
}
