package dev.cwd.accountpal.ui.transactions.form

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.inbox.InboxRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormStatus
import dev.cwd.accountpal.feature.transactions.form.TransactionFormViewModel
import dev.cwd.accountpal.ui.components.DiscardChangesDialog
import dev.cwd.accountpal.ui.haptics.actionFeedback
import kotlin.time.Clock
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.todayIn

internal fun todayInIndia(clock: Clock = Clock.System): LocalDate =
    clock.todayIn(FixedOffsetTimeZone(UtcOffset(hours = 5, minutes = 30)))

@Composable
internal fun TransactionFormRoute(
    mode: TransactionFormMode,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    inbox: InboxRepository? = null,
    onClose: (savedDate: LocalDate?) -> Unit,
) {
    val model = viewModel { TransactionFormViewModel(mode, accounts, transactions, inbox) }
    val state by model.state.collectAsStateWithLifecycle()

    val submit = actionFeedback(model.state, busy = { it.status == TransactionFormStatus.SAVING }) {
        if (it.status == TransactionFormStatus.SAVED) success() else reject()
    }
    BackHandler { model.requestClose() }
    LaunchedEffect(state.status) {
        when (state.status) {
            TransactionFormStatus.SAVED -> onClose(checkNotNull(state.data.date))
            TransactionFormStatus.DISCARDED -> onClose(null)
            else -> Unit
        }
    }
    TransactionFormScreen(
        state = state,
        onBack = model::requestClose,
        onAmount = model::onAmountChanged,
        onDate = model::onDateChanged,
        onCredit = model::onCreditAccountSelected,
        onDebit = model::onDebitAccountSelected,
        onDescription = model::onDescriptionChanged,
        onRetryAccounts = model::retryAccounts,
        onSave = { submit(model::save) },
        onRemember = model::rememberChoices,
        onConfirmDuplicate = model::confirmDuplicate,
    )
    if (state.status == TransactionFormStatus.CONFIRM_DISCARD) {
        DiscardChangesDialog(model::keepEditing, model::discardChanges)
    }
}
