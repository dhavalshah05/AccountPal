package dev.cwd.accountpal

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.inbox.InboxRepository
import dev.cwd.accountpal.api.inbox.PendingAlertsRepository
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.ui.auth.AuthScreen
import dev.cwd.accountpal.ui.auth.GoogleResult
import dev.cwd.accountpal.ui.auth.GoogleSignInClient
import dev.cwd.accountpal.ui.haptics.ProvideAppHaptics
import dev.cwd.accountpal.ui.lock.AppLock
import dev.cwd.accountpal.ui.lock.DeviceAuthentication
import dev.cwd.accountpal.ui.lock.LockAction
import dev.cwd.accountpal.ui.theme.AccountPalTheme
import dev.cwd.accountpal.ui.theme.Appearance
import dev.cwd.accountpal.workspace.Workspace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class MainActivity : ComponentActivity() {
    private val lock by viewModels<AppLock> {
        viewModelFactory { initializer { applicationContext.createAppLock() } }
    }
    private lateinit var authentication: DeviceAuthentication
    private val alerts get() = (application as AccountPalApplication).alerts
    private val dependencies get() = (application as AccountPalApplication).dependencies
    private val google by lazy { GoogleSignInClient(applicationContext) }
    private val auth by viewModels<AuthViewModel> {
        viewModelFactory {
            initializer {
                AuthViewModel(dependencies.authRepository, dependencies.googleSignInRepository, google::clear)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lock.updateDeviceSecurity(authentication.secure)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        alerts.receive(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        authentication = DeviceAuthentication(this, lock)
        if (savedInstanceState == null) alerts.receive(intent)

        setContent {
            AccountPalApp(
                auth = auth,
                lock = lock,
                authenticate = authentication::launch,
                requestToken = { google.requestToken(this) },
                accounts = dependencies.accountsRepository,
                transactions = dependencies.transactionsRepository,
                reports = dependencies.reportsRepository,
                inbox = dependencies.inboxRepository,
                pending = alerts::queue,
                sharedBy = alerts.sharedBy,
            )
        }
    }
}

private fun Context.createAppLock(): AppLock {
    val storage = getSharedPreferences("app_lock", Context.MODE_PRIVATE)
    return AppLock(storage.getBoolean("enabled", false)) { enabled ->
        storage.edit { putBoolean("enabled", enabled) }
    }
}

@Composable
internal fun ComponentActivity.AccountPalApp(
    auth: AuthViewModel,
    requestToken: suspend () -> GoogleResult,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    reports: ReportsRepository,
    inbox: InboxRepository,
    pending: (String) -> PendingAlertsRepository,
    sharedBy: Flow<String> = emptyFlow(),
    lock: AppLock = viewModel { applicationContext.createAppLock() },
    authenticate: (LockAction) -> Unit = { error("Missing device authentication") },
) {
    LifecycleStartEffect(lock) {
        lock.onForeground()
        onStopOrDispose {
            if (!isChangingConfigurations) lock.onBackground()
        }
    }
    val secure = lock.enabled
    SideEffect {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (secure) window.addFlags(flag) else window.clearFlags(flag)
    }
    val appearance = remember { Appearance(applicationContext) }
    val dark = appearance.selected.useDarkTheme(isSystemInDarkTheme())
    LaunchedEffect(dark) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
    ProvideAppHaptics {
        AccountPalTheme(dark) {
            AuthScreen(auth, requestToken, lock) { user, state ->
                val queue = remember(user.googleId) { pending(user.googleId) }
                Workspace(user, state, appearance, auth::logout, auth::dismissError, accounts, transactions, reports,
                    inbox, queue, sharedBy, lock, authenticate)
            }
        }
    }
}
