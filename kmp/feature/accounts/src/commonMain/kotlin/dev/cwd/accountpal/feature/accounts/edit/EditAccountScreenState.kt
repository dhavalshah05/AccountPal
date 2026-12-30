package dev.cwd.accountpal.feature.accounts.edit

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError

enum class EditAccountStatus {
    EDITING,
    CONFIRM_TYPE_CHANGE,
    CONFIRM_DISCARD,
    SAVING,
    SAVED,
    DISCARDED,
    CONFLICT,
}

data class EditAccountScreenState(
    val original: Account,
    val selectedType: AccountType = original.accountType,
    val usage: AccountUsage = original.usage,
    val enabled: Boolean = original.enabled,
    val accountError: AccountError? = null,
    val submissionError: CommonError? = null,
    val status: EditAccountStatus = EditAccountStatus.EDITING,
) {
    val hasTypeChanged: Boolean get() = selectedType != original.accountType
    val isDirty: Boolean get() = hasTypeChanged || usage != original.usage || enabled != original.enabled
    val canSave: Boolean get() = isDirty && status == EditAccountStatus.EDITING
}
