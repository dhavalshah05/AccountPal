package dev.cwd.accountpal.feature.accounts.create

import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError

enum class CreateAccountStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

data class CreateAccountScreenState(
    val name: String = "",
    val selectedType: AccountType? = null,
    val usage: AccountUsage = AccountUsage.CREDIT_AND_DEBIT,
    val enabled: Boolean = true,
    val nameError: AccountError? = null,
    val showTypeRequiredError: Boolean = false,
    val submissionError: CommonError? = null,
    val status: CreateAccountStatus = CreateAccountStatus.EDITING,
) {
    val isDirty: Boolean
        get() = name.isNotEmpty() || selectedType != null || usage != AccountUsage.CREDIT_AND_DEBIT || !enabled
}
