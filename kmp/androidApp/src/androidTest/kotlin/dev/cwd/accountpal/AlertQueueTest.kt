package dev.cwd.accountpal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.implementation.inbox.AndroidPendingAlertsRepository
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AlertQueueTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val owner = "inbox-test-owner"
    private val inbox = TestInbox()
    private val records = app.getSharedPreferences("sms-$owner", Context.MODE_PRIVATE)
    private fun queue(id: String = owner) = AndroidPendingAlertsRepository(app, id, inbox)

    @After
    fun clean() {
        records.edit().clear().commit()
        queue().dismissNotice()
    }

    @Test
    fun encryptedAlertsSurviveRestartRetryAndExpiry() = runBlocking {
        queue().enqueue("private sample")
        assertFalse(records.all.values.single().toString().contains("private sample"))
        assertEquals(0, queue("other-test-owner").pendingCount.first())
        inbox.receipt = RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        assertEquals(UploadResult.RETRY, queue().uploadPending())
        inbox.receipt = RepositoryResult.CommonFailure(CommonError.UNAUTHORIZED)
        assertEquals(UploadResult.PAUSED, queue().uploadPending())
        assertEquals(1, queue().pendingCount.first())
        inbox.receipt = RepositoryResult.Success(AlertReceipt.ALREADY_RECEIVED)
        assertEquals(UploadResult.DONE, queue().uploadPending())
        assertEquals(UploadNotice.ALREADY_RECEIVED, queue().notice.first())
        assertEquals(0, queue().pendingCount.first())
    }

    @Test
    fun ownerMismatchIsRetainedAndDisabledImportDoesNotLoseData() = runBlocking {
        queue().enqueue("another sample")
        inbox.receipt = RepositoryResult.Failure(InboxError.OWNER_MISMATCH)
        assertEquals(UploadResult.PAUSED, queue().uploadPending())
        inbox.receipt = RepositoryResult.Failure(InboxError.SMS_IMPORT_DISABLED)
        assertEquals(UploadResult.PAUSED, queue().uploadPending())
        assertEquals(1, queue().pendingCount.first())
        assertEquals(UploadNotice.IMPORT_DISABLED, queue().notice.first())
    }

    @Test
    fun readsLegacyRecordAndKeepsUnreadableOrForeignRecords() = runBlocking {
        val valid = legacy("inbox-test-owner")
        val foreign = legacy("someone-else")
        records.edit().putString("one", valid).putString("other", foreign).putString("bad", "bad").commit()
        queue().uploadPending()
        val received = inbox.uploads.single()
        assertEquals(owner, received.owner)
        assertEquals("2026-01-02", received.received.toString())
        assertEquals("test alert", received.text)
        assertEquals(setOf("other", "bad"), records.all.keys)
        assertEquals(UploadNotice.STORAGE_ERROR, queue().notice.first())
    }

    private fun legacy(user: String): String {
        val alias = "accountpal-rn-session"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        val key = store.getKey(alias, null) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore")
            .apply { init(spec) }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val json = """{"owner":"$user","text":"test alert","received":"2026-01-02"}"""
        return Base64.encodeToString(cipher.iv + cipher.doFinal(json.toByteArray()), Base64.NO_WRAP)
    }
}
