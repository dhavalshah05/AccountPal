package dev.cwd.accountpal.api.inbox

import kotlinx.coroutines.flow.Flow

enum class UploadNotice { ALREADY_RECEIVED, REJECTED, IMPORT_DISABLED, STORAGE_ERROR }
enum class UploadResult { DONE, RETRY, PAUSED }

interface PendingAlertsRepository {
    val pendingCount: Flow<Int>
    val notice: Flow<UploadNotice?>
    fun dismissNotice()
    suspend fun enqueue(text: String)
    suspend fun uploadPending(): UploadResult
}
