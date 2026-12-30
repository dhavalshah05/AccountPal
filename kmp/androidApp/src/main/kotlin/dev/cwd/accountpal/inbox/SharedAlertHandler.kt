package dev.cwd.accountpal.inbox

import android.content.Context
import android.content.Intent
import android.widget.Toast
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.implementation.AppDependencies
import dev.cwd.accountpal.implementation.inbox.AndroidPendingAlertsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow

internal fun Intent.takeSharedText(): String? {
    if (action != Intent.ACTION_SEND || type != "text/plain") return null
    val text = getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
    removeExtra(Intent.EXTRA_TEXT)
    return text?.takeIf { it.isNotBlank() }
}

internal class SharedAlertHandler(private val context: Context, private val dependencies: AppDependencies) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val session = dependencies.authRepository.authState
    private val received = Channel<String>(Channel.CONFLATED)
    val sharedBy = received.receiveAsFlow()

    fun queue(owner: String) = AndroidPendingAlertsRepository(context, owner, dependencies.inboxRepository)

    init {
        scope.launch {
            session.collect { state ->
                if (state is AuthState.SignedIn) resumeUploads(state.user.googleId)
            }
        }
    }

    private suspend fun resumeUploads(owner: String) {
        if (queue(owner).pendingCount.first() > 0) AlertUploadWorker.schedule(context, owner)
    }

    fun receive(intent: Intent) {
        val text = intent.takeSharedText() ?: return
        scope.launch {
            val profile = session.first { it != AuthState.Loading }
            if (profile !is AuthState.SignedIn) {
                toast("Sign in to AccountPal, then share the alert again.")
                return@launch
            }
            val owner = profile.user.googleId
            try {
                queue(owner).enqueue(text)
                AlertUploadWorker.schedule(context, owner)
                received.send(owner)
                toast("Expense queued")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                toast("Couldn’t queue the alert. Please share it again.")
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
