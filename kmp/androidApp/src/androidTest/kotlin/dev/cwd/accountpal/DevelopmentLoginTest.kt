package dev.cwd.accountpal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.cwd.accountpal.api.auth.GoogleSignInError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.androidAppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevelopmentLoginTest {
    @Test
    fun springAcceptsAnonymousCsrfAndRejectsInvalidGoogleToken() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveDevelopment") == "true")
        check(BuildConfig.DEBUG && BuildConfig.API_BASE_URL == "https://localhost:8443/api/mobile/")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dependencies = androidAppDependencies(context, ApiConfig(BuildConfig.API_BASE_URL))
        try {
            val result = runBlocking { dependencies.googleSignInRepository.signIn("invalid-test-token") }
            assertEquals(RepositoryResult.Failure(GoogleSignInError.TOKEN_REJECTED), result)
        } finally {
            dependencies.close()
        }
    }
}
