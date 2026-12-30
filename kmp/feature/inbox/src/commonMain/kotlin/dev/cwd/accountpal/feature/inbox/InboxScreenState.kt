package dev.cwd.accountpal.feature.inbox

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.inbox.*

enum class InboxSection { PENDING, MAPPINGS }

sealed interface InboxAction {
    data class Ignore(val draft: ExpenseDraft) : InboxAction
    data class Retry(val draft: ExpenseDraft) : InboxAction
    data class Forget(val mapping: AccountMapping) : InboxAction
    data class Change(val mapping: AccountMapping, val accountId: String) : InboxAction
}

data class InboxScreenState(
    val selectedSection: InboxSection = InboxSection.PENDING,
    val selectedMappingSide: MappingType = MappingType.MERCHANT,
    val contents: InboxContents? = null,
    val accounts: List<Account> = emptyList(),
    val pendingUploadCount: Int = 0,
    val notice: UploadNotice? = null,
    val isRefreshing: Boolean = false,
    val error: CommonError? = null,
    val accountsError: CommonError? = null,
    val actionError: InboxError? = null,
    val activeAction: InboxAction? = null,
    val confirmation: InboxAction? = null,
) {
    val drafts get() = contents?.drafts.orEmpty()
    val mappings get() = contents?.mappings.orEmpty()
    val isLoading get() = contents == null && error == null
    val processing get() = drafts.any { !it.readyForReview }
    val caughtUp get() = contents != null && drafts.isEmpty() && pendingUploadCount == 0 && error == null
    val visibleMappings get() = mappings.filter { it.type == selectedMappingSide }
    val eligibleAccounts get() = accounts.filter(selectedMappingSide::allows)
    val actionsEnabled get() = activeAction == null && confirmation == null
}
