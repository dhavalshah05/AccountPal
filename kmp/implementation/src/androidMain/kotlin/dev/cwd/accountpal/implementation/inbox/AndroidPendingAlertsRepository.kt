package dev.cwd.accountpal.implementation.inbox

import android.content.Context
import android.content.SharedPreferences
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn

class AndroidPendingAlertsRepository(
    context: Context,
    owner: String,
    private val inbox: InboxRepository,
    private val canUpload: () -> Boolean = { true },
) : PendingAlertsRepository {
    private val storage = EncryptedAlertStorage(context, owner)
    private val notices = context.getSharedPreferences("upload-notice-$owner", Context.MODE_PRIVATE)

    override val pendingCount = storage.alerts.observe { all.size }
    override val notice = notices.observe {
        val name = getString("notice", null)
        UploadNotice.entries.find { it.name == name }
    }

    override fun dismissNotice() = notices.edit().remove("notice").apply()

    private fun show(value: UploadNotice) = notices.edit().putString("notice", value.name).apply()

    override suspend fun enqueue(text: String) = withContext(Dispatchers.IO) {
        require(text.isNotBlank())
        storage.add(text, Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()))
    }

    override suspend fun uploadPending(): UploadResult = withContext(Dispatchers.IO) {
        for (id in storage.alerts.all.keys) {
            val alert = try {
                storage.read(id)
            } catch (_: Exception) {
                show(UploadNotice.STORAGE_ERROR)
                continue
            }
            if (!canUpload()) return@withContext UploadResult.PAUSED
            val outcome = upload(alert)
            if (outcome != UploadResult.DONE) return@withContext outcome
            if (!storage.alerts.edit().remove(id).commit()) return@withContext UploadResult.RETRY
        }
        UploadResult.DONE
    }

    private suspend fun upload(alert: SharedAlert): UploadResult {
        return when (val result = inbox.submitAlert(alert)) {
            is RepositoryResult.Success -> {
                if (result.data == AlertReceipt.ALREADY_RECEIVED) show(UploadNotice.ALREADY_RECEIVED)
                UploadResult.DONE
            }
            is RepositoryResult.Failure -> rejected(result.error)
            is RepositoryResult.CommonFailure -> when (result.error) {
                CommonError.UNAUTHORIZED -> UploadResult.PAUSED
                else -> UploadResult.RETRY
            }
        }
    }

    private fun rejected(error: InboxError): UploadResult = when (error) {
        InboxError.SMS_IMPORT_DISABLED -> {
            show(UploadNotice.IMPORT_DISABLED)
            UploadResult.PAUSED
        }
        InboxError.INVALID_INPUT -> {
            show(UploadNotice.REJECTED)
            UploadResult.DONE
        }
        else -> UploadResult.PAUSED
    }
}

private fun <T> SharedPreferences.observe(read: SharedPreferences.() -> T) = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
    registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
}.distinctUntilChanged().flowOn(Dispatchers.IO)
