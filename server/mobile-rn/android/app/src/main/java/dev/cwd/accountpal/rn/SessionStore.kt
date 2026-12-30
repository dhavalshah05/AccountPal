package dev.cwd.accountpal.rn

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("ledger-session", Context.MODE_PRIVATE)
    private val alias = "accountpal-rn-session"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null) as SecretKey?
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    fun cookie() = prefs.getString("cookie", null)?.let(::decrypt)

    fun refreshToken() = prefs.getString("refresh", null)?.let(::decrypt)

    fun hasCredentials() = prefs.contains("cookie") || prefs.contains("refresh")

    fun decrypt(data: String): String {
        val bytes = Base64.decode(data, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun save(cookie: String?, refresh: String?) {
        if (cookie == null && refresh == null) return
        val edit = prefs.edit()
        if (cookie != null) edit.putString("cookie", encrypt(cookie))
        if (refresh != null) edit.putString("refresh", encrypt(refresh))
        check(edit.commit())
    }

    fun clear() {
        check(prefs.edit().clear().commit())
    }
}
