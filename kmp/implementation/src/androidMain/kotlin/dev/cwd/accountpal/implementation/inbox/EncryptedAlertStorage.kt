package dev.cwd.accountpal.implementation.inbox

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.cwd.accountpal.api.inbox.SharedAlert
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.datetime.LocalDate
import org.json.JSONObject

internal class EncryptedAlertStorage(context: Context, private val owner: String) {
    val alerts = context.getSharedPreferences("sms-$owner", Context.MODE_PRIVATE)

    fun add(text: String, date: LocalDate) {
        val json = JSONObject().put("owner", owner).put("received", date.toString()).put("text", text)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, nativeKey())
        val bytes = cipher.iv + cipher.doFinal(json.toString().encodeToByteArray())
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        check(alerts.edit().putString(UUID.randomUUID().toString(), "v2:$encoded").commit())
    }

    fun read(id: String): SharedAlert {
        val saved = checkNotNull(alerts.getString(id, null))
        // Unprefixed records use the RN key, also used by the legacy learning store.
        val alias = if (saved.startsWith("v2:")) NATIVE_KEY else "accountpal-rn-session"
        val key = checkNotNull(existingKey(alias))
        val bytes = Base64.decode(saved.removePrefix("v2:"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        val json = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
        check(json.getString("owner") == owner)
        return SharedAlert(owner, json.getString("text"), LocalDate.parse(json.getString("received")))
    }

    private companion object {
        const val NATIVE_KEY = "accountpal-native-alerts"

        fun existingKey(alias: String): SecretKey? = KeyStore.getInstance("AndroidKeyStore")
            .apply { load(null) }.getKey(alias, null) as SecretKey?

        @Synchronized
        fun nativeKey(): SecretKey {
            existingKey(NATIVE_KEY)?.let { return it }
            val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            val spec = KeyGenParameterSpec.Builder(NATIVE_KEY, purposes)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply { init(spec) }.generateKey()
        }
    }
}
