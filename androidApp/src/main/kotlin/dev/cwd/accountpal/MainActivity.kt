package dev.cwd.accountpal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.navigation.MainTab
import dev.cwd.accountpal.ui.auth.AuthScreen
import dev.cwd.accountpal.ui.auth.GoogleResult
import dev.cwd.accountpal.ui.auth.GoogleSignInClient
import dev.cwd.accountpal.ui.theme.AccountPalTheme
import dev.cwd.accountpal.ui.theme.Appearance
import dev.cwd.accountpal.workspace.TabPlaceholder
import dev.cwd.accountpal.workspace.Workspace

class MainActivity : ComponentActivity() {
    private val dependencies get() = (application as AccountPalApplication).dependencies
    private val google by lazy { GoogleSignInClient(applicationContext) }
    private val auth by viewModels<AuthViewModel> {
        viewModelFactory {
            initializer {
                AuthViewModel(dependencies.authRepository, dependencies.googleSignInRepository, google::clear)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AccountPalApp(
                auth = auth,
                requestToken = { google.requestToken(this) },
                accounts = dependencies.accountsRepository,
                transactions = dependencies.transactionsRepository,
            )
        }
    }
}

@Composable
internal fun ComponentActivity.AccountPalApp(
    auth: AuthViewModel,
    requestToken: suspend () -> GoogleResult,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    otherTab: @Composable (MainTab) -> Unit = { TabPlaceholder(it) },
) {
    val appearance = remember { Appearance(applicationContext) }
    val dark = appearance.selected.useDarkTheme(isSystemInDarkTheme())
    LaunchedEffect(dark) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
    AccountPalTheme(dark) {
        AuthScreen(auth, requestToken) { user, state ->
            Workspace(user, state, appearance, auth::logout, auth::dismissError, accounts, transactions, otherTab)
        }
    }
}
