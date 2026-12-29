import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

class AuthStoreTest {
    @Test
    fun startsLoadingAndKeepsTheSnapshotStable() {
        val app = WebApp()
        val store = app.auth
        try {
            assertSame(AuthSnapshot.Loading, store.getSnapshot())
            assertSame(store.getSnapshot(), store.getSnapshot())
        } finally {
            app.close()
        }
    }

    @Test
    fun signedOutAndSetupRequiredRemainDistinct() {
        assertSame(AuthSnapshot.SignedOut, AuthState.SignedOut.toSnapshot())
        assertSame(AuthSnapshot.SetupRequired, AuthState.SetupRequired.toSnapshot())
    }

    @Test
    fun exposesUserIdentityEvenWithoutAnEmail() {
        val state = AuthState.SignedIn(User("123", null))
        val snapshot = assertIs<AuthSnapshot.SignedIn>(state.toSnapshot())
        assertEquals("123", snapshot.googleId)
        assertNull(snapshot.email)
    }

    @Test
    fun mapsAllProfileErrors() {
        for (error in CommonError.entries) {
            val snapshot = assertIs<AuthSnapshot.Error>(AuthState.Error(error).toSnapshot())
            assertEquals(error.name, snapshot.error.name)
        }
    }
}
