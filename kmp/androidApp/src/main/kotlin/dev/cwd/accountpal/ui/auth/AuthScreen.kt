package dev.cwd.accountpal.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.feature.auth.AuthError
import dev.cwd.accountpal.feature.auth.AuthScreenState
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.ui.Brand
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.lock.AppLock
import dev.cwd.accountpal.ui.message
import kotlinx.coroutines.launch

@Composable
internal fun AuthScreen(
    viewModel: AuthViewModel,
    requestToken: suspend () -> GoogleResult,
    lock: AppLock,
    workspace: @Composable (User, AuthScreenState) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    var awaitingLogin by remember { mutableStateOf(false) }
    LaunchedEffect(state.authState, state.error) {
        if (state.authState == AuthState.SignedOut) lock.lock()
        if (!awaitingLogin || state.authState == AuthState.Loading) return@LaunchedEffect
        val signedIn = state.authState as? AuthState.SignedIn
        if (signedIn != null) {
            lock.onGoogleSignIn(signedIn.user.googleId)
            haptics.success()
        }
        awaitingLogin = false
    }
    when (val auth = state.authState) {
        AuthState.Loading -> AuthFrame { StartupScreen() }
        AuthState.SignedOut -> AuthFrame {
            LoginScreen(state, viewModel::dismissError, requestToken) { token ->
                awaitingLogin = true
                viewModel.signIn(token)
            }
        }
        is AuthState.Error -> AuthFrame { RetryScreen(auth.error, viewModel::retry) }
        AuthState.SetupRequired -> AuthFrame { SetupRequiredScreen(state, viewModel::retry, viewModel::logout) }
        is AuthState.SignedIn -> key(auth.user.googleId) { workspace(auth.user, state) }
    }
}

@Composable
private fun AuthFrame(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun StartupScreen() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Brand()
        CircularProgressIndicator(Modifier.size(28.dp))
    }
}

@Composable
private fun AuthCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        Column {
            Column(
                Modifier.fillMaxWidth().background(colors.primaryContainer).padding(20.dp),
            ) {
                Brand()
                Image(
                    painterResource(R.drawable.wallet),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun LoginScreen(
    state: AuthScreenState,
    dismissError: () -> Unit,
    requestToken: suspend () -> GoogleResult,
    signIn: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }

    AuthCard {
        Heading("Welcome back")
        Description("Sign in to manage your accounts and transactions.")
        ErrorMessage(pickerError ?: state.error?.message())
        if (picking || state.isSigningIn || state.isLoggingOut) {
            CircularProgressIndicator(Modifier.size(32.dp))
        } else {
            Image(
                painter = painterResource(R.drawable.google_sign_in),
                contentDescription = "Sign in with Google",
                modifier = Modifier.widthIn(max = 216.dp).fillMaxWidth().aspectRatio(4.5f)
                    .clip(CircleShape).clickable(role = Role.Button) {
                        if (picking) return@clickable
                        picking = true
                        dismissError()
                        pickerError = null
                        scope.launch {
                            try {
                                val result = requestToken()
                                if (result is GoogleResult.Token) signIn(result.value)
                                pickerError = result.message()
                            } finally {
                                picking = false
                            }
                        }
                    },
            )
        }
    }
}

@Composable
private fun RetryScreen(error: CommonError, retry: () -> Unit) {
    AuthCard {
        Heading("Couldn’t check your session")
        Description(error.message())
        Button(onClick = retry) { Text("Try again") }
    }
}

@Composable
private fun SetupRequiredScreen(state: AuthScreenState, retry: () -> Unit, logout: () -> Unit) {
    AuthCard {
        Heading("Finish account setup")
        Description("Assign a type to each account before continuing.")
        Button(onClick = retry, enabled = !state.isLoggingOut) { Text("Check again") }
        Logout(state, logout)
    }
}

@Composable
private fun Logout(state: AuthScreenState, logout: () -> Unit) {
    ErrorMessage(state.error?.message())
    TextButton(onClick = logout, enabled = !state.isLoggingOut) {
        Text(if (state.isLoggingOut) "Signing out…" else "Sign out")
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
}

@Composable
private fun Description(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun ErrorMessage(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
}

internal fun GoogleResult.message(): String? = when (this) {
    is GoogleResult.Token, GoogleResult.Cancelled -> null
    GoogleResult.NoAccount -> "Add a Google account to this device and try again."
    GoogleResult.MissingConfiguration -> "Google sign-in is not configured for this build."
    GoogleResult.Failed -> "Couldn’t sign in with Google. Please try again."
}

internal fun AuthError.message(): String = when (this) {
    AuthError.GoogleRejected -> "Google sign-in was rejected. Please sign in again."
    is AuthError.RequestFailed -> cause.message()
}
