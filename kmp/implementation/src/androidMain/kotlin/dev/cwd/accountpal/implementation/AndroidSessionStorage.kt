package dev.cwd.accountpal.implementation

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.cwd.accountpal.implementation.auth.SessionCredentials
import dev.cwd.accountpal.implementation.auth.SessionStorage
import dev.cwd.accountpal.implementation.networking.ApiConfig
import java.security.KeyStore
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun androidAppDependencies(context: Context, config: ApiConfig): AppDependencies =
    AppDependencies(config, AndroidSessionStorage(context.applicationContext))

internal class AndroidSessionStorage(private val context: Context) : SessionStorage {
    private val preferences by lazy { context.getSharedPreferences("accountpal-native-session", Context.MODE_PRIVATE) }
    private val alias = "accountpal-native-session"

    override suspend fun read(): SessionCredentials? = withContext(Dispatchers.IO) {
        removeLegacyLogin()
        val saved = preferences.getString("credentials", null) ?: return@withContext null
        val credentials = try {
            decrypt(saved)
        } catch (_: BadPaddingException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: KeyPermanentlyInvalidatedException) {
            keyStore().deleteEntry(alias)
            null
        }
        if (credentials == null) clear()
        credentials
    }

    private fun removeLegacyLogin() {
        // RN's key also protects the Inbox and learning data. Leave it intact.
        val legacy = context.getSharedPreferences("ledger-session", Context.MODE_PRIVATE)
        if (legacy.contains("cookie") || legacy.contains("refresh")) {
            check(legacy.edit().remove("cookie").remove("refresh").commit())
        }
    }

    override suspend fun save(credentials: SessionCredentials) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        val plaintext = credentials.cookie + "\n" + credentials.refreshToken
        val bytes = cipher.iv + cipher.doFinal(plaintext.toByteArray())
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        check(preferences.edit().putString("credentials", encoded).commit())
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        check(preferences.edit().remove("credentials").commit())
    }

    private fun decrypt(saved: String): SessionCredentials? {
        val bytes = Base64.decode(saved, Base64.NO_WRAP)
        if (bytes.size <= 12 + 16) return null
        val key = existingKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        val plaintext = cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
        val parts = plaintext.split('\n')
        if (parts.size != 2 || parts.any { it.isBlank() }) return null
        return SessionCredentials(parts[0], parts[1])
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun existingKey() = keyStore().getKey(alias, null) as SecretKey?

    private fun createKey(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(alias, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }.generateKey()
    }
}
