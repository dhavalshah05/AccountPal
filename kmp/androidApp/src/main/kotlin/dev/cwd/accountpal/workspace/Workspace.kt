package dev.cwd.accountpal.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.inbox.InboxRepository
import dev.cwd.accountpal.api.inbox.PendingAlertsRepository
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.auth.AuthScreenState
import dev.cwd.accountpal.navigation.Destination
import dev.cwd.accountpal.navigation.MainTab
import dev.cwd.accountpal.navigation.slideBack
import dev.cwd.accountpal.navigation.slideForward
import dev.cwd.accountpal.ui.accounts.AccountFormRoute
import dev.cwd.accountpal.ui.accounts.AccountsRoute
import dev.cwd.accountpal.ui.auth.message
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.inbox.InboxRoute
import dev.cwd.accountpal.ui.lock.AppLock
import dev.cwd.accountpal.ui.lock.LockAction
import dev.cwd.accountpal.ui.lock.LockScreen
import dev.cwd.accountpal.ui.profile.ProfileScreen
import dev.cwd.accountpal.ui.reports.BalancesRoute
import dev.cwd.accountpal.ui.reports.LedgerRoute
import dev.cwd.accountpal.ui.reports.MetricBreakdownRoute
import dev.cwd.accountpal.ui.reports.OverviewRoute
import dev.cwd.accountpal.ui.theme.Appearance
import dev.cwd.accountpal.ui.transactions.TransactionsRoute
import dev.cwd.accountpal.ui.transactions.form.TransactionFormRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

internal fun saveMessage(date: LocalDate, range: DateRange): String =
    if (range.includes(date)) "Transaction saved" else "Transaction saved. It is outside the selected date range."

@Composable
internal fun Workspace(
    user: User,
    auth: AuthScreenState,
    appearance: Appearance,
    logout: () -> Unit,
    dismissError: () -> Unit,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    reports: ReportsRepository,
    inbox: InboxRepository,
    pending: PendingAlertsRepository,
    sharedBy: Flow<String>,
    lock: AppLock,
    authenticate: (LockAction) -> Unit,
) {
    // This owner outlives tab switches, but never a sign-out.
    val owner = rememberViewModelStoreOwner()
    val model = viewModel<WorkspaceViewModel>(owner) { WorkspaceViewModel() }
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val haptics = LocalAppHaptics.current
    LaunchedEffect(user.googleId, sharedBy, haptics) {
        sharedBy.collect { ownerId ->
            if (user.googleId == ownerId) {
                haptics.success()
                model.selectTab(MainTab.INBOX)
            }
        }
    }

    fun notifyUser(message: String) {
        messages.currentSnackbarData?.dismiss()
        scope.launch { messages.showSnackbar(message) }
    }

    fun openAccountForm(account: Account?) {
        messages.currentSnackbarData?.dismiss()
        model.openAccountForm(account)
    }

    fun openLedger(name: String) {
        messages.currentSnackbarData?.dismiss()
        model.openLedger(name)
    }

    fun closeProfile() {
        if (auth.isLoggingOut || model.backStack.last() != Destination.Profile) return
        messages.currentSnackbarData?.dismiss()
        dismissError()
        model.back()
    }

    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        val savedState = rememberSaveableStateHolderNavEntryDecorator<Destination>()
        val viewModels = rememberViewModelStoreNavEntryDecorator<Destination>()
        if (lock.isLocked(user.googleId)) {
            LockScreen(lock, auth, logout) { lock.request(user.googleId, LockAction.UNLOCK, authenticate) }
            return@CompositionLocalProvider
        }
        BackHandler(model.backStack.size == 1 && model.selectedTab != MainTab.TRANSACTIONS) {
            model.back()
        }
        Box(Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = model.backStack,
                transitionSpec = { slideForward() },
                popTransitionSpec = { slideBack() },
                predictivePopTransitionSpec = { slideBack() },
                onBack = {
                    if (model.backStack.last() == Destination.Profile) closeProfile() else model.back()
                },
                entryDecorators = listOf(savedState, viewModels),
                entryProvider = entryProvider {
                    entry<Destination.Tabs> {
                        MainTabs(model, user, messages) { tab ->
                            when (tab) {
                                MainTab.TRANSACTIONS -> TransactionsRoute(transactions, accounts) { mode, range ->
                                    messages.currentSnackbarData?.dismiss()
                                    model.openTransactionForm(mode, range)
                                }
                                MainTab.INBOX -> InboxRoute(inbox, pending, accounts, model::openReview)
                                MainTab.ACCOUNTS -> AccountsRoute(accounts, ::openAccountForm, ::openLedger)
                                MainTab.BALANCES -> BalancesRoute(
                                    reports, accounts, transactions, model.reportPeriods,
                                    onAddAccount = { openAccountForm(null) },
                                    onOpenLedger = ::openLedger,
                                )
                                MainTab.OVERVIEW -> OverviewRoute(
                                    reports, accounts, transactions, model.reportPeriods,
                                    consumeRefresh = model::consumeOverviewRefresh,
                                    onOpenBreakdown = { metric, summary, range ->
                                        messages.currentSnackbarData?.dismiss()
                                        model.openBreakdown(metric, summary, range)
                                    },
                                    onOpenLedger = ::openLedger,
                                )
                            }
                        }
                    }
                    entry<Destination.TransactionForm> { form ->
                        TransactionFormRoute(form.mode, accounts, transactions) { savedDate ->
                            val closed = model.closeForm(form)
                            if (closed && savedDate != null) notifyUser(saveMessage(savedDate, form.range))
                        }
                    }
                    entry<Destination.Review> { form ->
                        TransactionFormRoute(form.mode, accounts, transactions, inbox) { savedDate ->
                            if (model.closeForm(form) && savedDate != null) notifyUser("Expense approved")
                        }
                    }
                    entry<Destination.AccountForm> { form ->
                        AccountFormRoute(form.original, accounts) { saved ->
                            val closed = model.closeForm(form)
                            if (closed && saved) notifyUser("Account saved")
                        }
                    }
                    entry<Destination.MetricBreakdown> { page ->
                        MetricBreakdownRoute(
                            page.metric, page.summary, page.range, accounts, transactions,
                            onBack = { if (model.backStack.last() == page) model.back() },
                            onRefreshOverview = { model.refreshOverviewFrom(page) },
                            onOpenLedger = { name, range -> model.openBreakdownLedger(page, name, range) },
                        )
                    }
                    entry<Destination.AccountLedger> { ledger ->
                        LedgerRoute(ledger.name, ledger.mode, reports, model.ledgerTotalsRange) {
                            if (model.backStack.last() == ledger) model.back()
                        }
                    }
                    entry<Destination.Profile> {
                        ProfileScreen(
                            user = user,
                            lock = lock,
                            authenticate = authenticate,
                            selected = appearance.selected,
                            onSelect = { preference ->
                                appearance.select(preference)
                                notifyUser("Appearance set to ${preference.label}")
                            },
                            signingOut = auth.isLoggingOut,
                            error = auth.error?.message(),
                            onBack = ::closeProfile,
                            onLogout = logout,
                        )
                    }
                },
            )
            if (model.backStack.last() == Destination.Profile) {
                SnackbarHost(
                    hostState = messages,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp),
                )
            }
        }
    }
}
