package dev.cwd.accountpal.inbox

import android.content.Context
import androidx.work.*
import dev.cwd.accountpal.AccountPalApplication
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.inbox.UploadResult
import dev.cwd.accountpal.implementation.inbox.AndroidPendingAlertsRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class AlertUploadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val owner = inputData.getString("owner") ?: return Result.failure()
        val app = applicationContext as AccountPalApplication
        val dependencies = app.dependencies
        return try {
            when (val profile = dependencies.uploadProfile()) {
                is AuthState.Error -> Result.retry()
                is AuthState.SignedIn -> {
                    if (profile.user.googleId != owner) return Result.success()
                    val pending = AndroidPendingAlertsRepository(app, owner, dependencies.inboxRepository) {
                        val current = dependencies.authRepository.authState.value
                        current == AuthState.Loading || (current is AuthState.SignedIn && current.user.googleId == owner)
                    }
                    if (pending.uploadPending() == UploadResult.RETRY) Result.retry() else Result.success()
                }
                else -> Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context, owner: String) {
            val request = OneTimeWorkRequestBuilder<AlertUploadWorker>()
                .setInputData(workDataOf("owner" to owner))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "accountpal-alerts-$owner", ExistingWorkPolicy.APPEND_OR_REPLACE, request,
            )
        }
    }
}
