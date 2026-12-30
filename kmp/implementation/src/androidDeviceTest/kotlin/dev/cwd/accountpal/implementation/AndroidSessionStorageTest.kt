package dev.cwd.accountpal.implementation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.cwd.accountpal.implementation.auth.SessionCredentials
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidSessionStorageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = AndroidSessionStorage(context)
    private val native = context.getSharedPreferences("accountpal-native-session", Context.MODE_PRIVATE)
    private val legacy = context.getSharedPreferences("ledger-session", Context.MODE_PRIVATE)

    @After
    fun reset() {
        native.edit().clear().commit()
        legacy.edit().clear().commit()
    }

    @Test
    fun persistsAnEncryptedPairAndClearsBoth() = runBlocking {
        storage.save(SessionCredentials("secret-cookie", "secret-refresh"))
        val encoded = requireNotNull(native.getString("credentials", null))
        assertFalse(encoded.contains("secret"))
        val restored = AndroidSessionStorage(context).read()
        assertEquals("secret-cookie", restored?.cookie)
        assertEquals("secret-refresh", restored?.refreshToken)
        storage.clear()
        assertNull(AndroidSessionStorage(context).read())
    }

    @Test
    fun freshSignInRemovesOnlyTheLegacyLogin() = runBlocking {
        legacy.edit().putString("cookie", "old").putString("refresh", "old").putString("other", "keep").commit()
        assertNull(storage.read())
        assertEquals(mapOf("other" to "keep"), legacy.all)
    }

    @Test
    fun unusableCredentialsAreDiscarded() = runBlocking {
        native.edit().putString("credentials", "invalid!").commit()
        assertNull(storage.read())
        assertFalse(native.contains("credentials"))
        storage.save(SessionCredentials("cookie", "refresh"))
        val encoded = requireNotNull(native.getString("credentials", null))
        val replacement = if (encoded.startsWith('a')) 'b' else 'a'
        native.edit().putString("credentials", replacement + encoded.drop(1)).commit()
        assertNull(storage.read())
        assertFalse(native.contains("credentials"))
    }
}
