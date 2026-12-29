@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.feature.accounts.edit.EditAccountScreenState
import dev.cwd.accountpal.feature.accounts.edit.EditAccountViewModel

@JsExport
enum class WebEditAccountStatus {
    EDITING, CONFIRM_TYPE_CHANGE, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED, CONFLICT
}

@JsExport
class EditAccountSnapshot internal constructor(state: EditAccountScreenState) {
    val name = state.original.name
    val originalType = WebAccountType.valueOf(state.original.accountType.name)
    val selectedType = WebAccountType.valueOf(state.selectedType.name)
    val usage = WebAccountUsage.valueOf(state.usage.name)
    val enabled = state.enabled
    val canSave = state.canSave
    val accountError = state.accountError?.let { WebAccountError.valueOf(it.name) }
    val submissionError = state.submissionError?.let { WebCommonError.valueOf(it.name) }
    val status = WebEditAccountStatus.valueOf(state.status.name)
}

@JsExport
typealias EditAccountStore = ScreenStore<EditAccountSnapshot, EditAccountActions>

internal fun editAccountStore(account: Account, repository: AccountsRepository): EditAccountStore {
    val viewModel = EditAccountViewModel(account, repository)
    return screenStore(
        state = viewModel.state,
        actions = EditAccountActions(viewModel),
        onClose = viewModel::close,
        toSnapshot = ::EditAccountSnapshot,
    )
}

@JsExport
class EditAccountActions internal constructor(private val viewModel: EditAccountViewModel) {
    fun onAccountTypeSelected(type: WebAccountType) = viewModel.onAccountTypeSelected(AccountType.valueOf(type.name))
    fun onUsageChanged(usage: WebAccountUsage) = viewModel.onUsageChanged(AccountUsage.valueOf(usage.name))
    fun onEnabledChanged(enabled: Boolean) = viewModel.onEnabledChanged(enabled)
    fun save() = viewModel.save()
    fun confirmTypeChange() = viewModel.confirmTypeChange()
    fun cancelTypeChange() = viewModel.cancelTypeChange()
    fun requestClose() = viewModel.requestClose()
    fun keepEditing() = viewModel.keepEditing()
    fun discardChanges() = viewModel.discardChanges()
}
