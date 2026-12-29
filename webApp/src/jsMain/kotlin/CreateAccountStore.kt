@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.feature.accounts.create.CreateAccountScreenState
import dev.cwd.accountpal.feature.accounts.create.CreateAccountViewModel

@JsExport
enum class WebCreateAccountStatus { EDITING, CONFIRM_DISCARD, SAVING, SAVED, DISCARDED }

@JsExport
class CreateAccountSnapshot internal constructor(state: CreateAccountScreenState) {
    val name = state.name
    val selectedType = state.selectedType?.let { WebAccountType.valueOf(it.name) }
    val usage = WebAccountUsage.valueOf(state.usage.name)
    val enabled = state.enabled
    val nameError = state.nameError?.let { WebAccountError.valueOf(it.name) }
    val showTypeRequiredError = state.showTypeRequiredError
    val submissionError = state.submissionError?.let { WebCommonError.valueOf(it.name) }
    val status = WebCreateAccountStatus.valueOf(state.status.name)
}

@JsExport
typealias CreateAccountStore = ScreenStore<CreateAccountSnapshot, CreateAccountActions>

internal fun createAccountStore(repository: AccountsRepository): CreateAccountStore {
    val viewModel = CreateAccountViewModel(repository)
    return screenStore(
        state = viewModel.state,
        actions = CreateAccountActions(viewModel),
        onClose = viewModel::close,
        toSnapshot = ::CreateAccountSnapshot,
    )
}

@JsExport
class CreateAccountActions internal constructor(private val viewModel: CreateAccountViewModel) {
    fun onNameChanged(name: String) = viewModel.onNameChanged(name)
    fun onAccountTypeSelected(type: WebAccountType) = viewModel.onAccountTypeSelected(AccountType.valueOf(type.name))
    fun onUsageChanged(usage: WebAccountUsage) = viewModel.onUsageChanged(AccountUsage.valueOf(usage.name))
    fun onEnabledChanged(enabled: Boolean) = viewModel.onEnabledChanged(enabled)
    fun save() = viewModel.save()
    fun requestClose() = viewModel.requestClose()
    fun keepEditing() = viewModel.keepEditing()
    fun discardChanges() = viewModel.discardChanges()
}
