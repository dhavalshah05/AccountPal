package dev.cwd.accountpal

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.GoogleSignInError
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.auth.AuthViewModel
import dev.cwd.accountpal.ui.auth.GoogleResult
import dev.cwd.accountpal.ui.lock.AppLock
import dev.cwd.accountpal.ui.lock.LockAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppLockScreenTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val user = User("123", "user@example.test")
    private val session = TestSession(user)
    private var now = 0L
    private val requests = mutableListOf<LockAction>()
    private val profile get() = ui.onNodeWithContentDescription("Open profile")
    private val toggle get() = ui.onNodeWithText("App Lock").performScrollTo()

    private fun leaveAndReturn(durationMillis: Long) {
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        now += durationMillis
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.waitForIdle()
    }

    private fun show(lock: AppLock, secure: Boolean) {
        val google = object : GoogleSignInRepository {
            override suspend fun signIn(idToken: String): RepositoryResult<Unit, GoogleSignInError> {
                session.authState.value = AuthState.SignedIn(user)
                return RepositoryResult.Success(Unit)
            }
        }
        val accounts = TestAccounts()
        val transactions = TestTransactions()
        val reports = TestReports()
        val inbox = TestInbox()
        ui.activityRule.scenario.onActivity { activity ->
            lock.updateDeviceSecurity(secure)
            activity.setContent {
                val auth = viewModel { AuthViewModel(session, google) {} }
                activity.AccountPalApp(
                    auth, { GoogleResult.Token("test") }, accounts, transactions, reports, inbox, { inbox },
                    lock = lock,
                    authenticate = {
                        assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)
                        assertTrue(activity.hasWindowFocus())
                        requests.add(it)
                    },
                )
            }
        }
        ui.waitForIdle()
    }

    @Test
    fun cancelledUnlockHidesTheWorkspaceAndRetryRestoresTheProfile() {
        val lock = AppLock(false, { now }) {}
        show(lock, secure = true)
        profile.performClick()
        toggle.assertIsOff().performClick()
        ui.runOnIdle { lock.complete(true) }
        toggle.assertIsOn()
        leaveAndReturn(299_999)
        toggle.assertIsOn()
        assertEquals(listOf(LockAction.ENABLE), requests)
        leaveAndReturn(300_000)
        ui.waitUntil { lock.authenticating }
        ui.onNodeWithText("Unlock").assertDoesNotExist()
        ui.onNodeWithText("Profile").assertDoesNotExist()
        ui.runOnIdle { lock.complete(false) }
        ui.onNodeWithText("Unlock").performClick()
        ui.runOnIdle { lock.complete(true) }
        toggle.assertIsOn().performClick()
        ui.runOnIdle { lock.complete(true) }
        toggle.assertIsOff()
        assertEquals(listOf(LockAction.ENABLE, LockAction.UNLOCK, LockAction.UNLOCK, LockAction.DISABLE), requests)
    }

    @Test
    fun returningWhileStillLockedPromptsOnceWithoutATap() {
        val lock = AppLock(true, { now }) {}
        show(lock, secure = true)
        ui.waitUntil { lock.authenticating }
        ui.runOnIdle { lock.complete(false) }
        ui.onNodeWithText("Unlock").assertIsDisplayed()
        leaveAndReturn(1_000)
        ui.waitUntil { lock.authenticating }
        assertEquals(listOf(LockAction.UNLOCK, LockAction.UNLOCK), requests)
    }

    @Test
    fun missingScreenLockRequiresGoogleSignInAgainAfterBackgrounding() {
        val lock = AppLock(true, { now }) {}
        show(lock, secure = false)
        profile.assertDoesNotExist()
        ui.onNodeWithText("Sign out to continue").performClick()
        ui.onNodeWithContentDescription("Sign in with Google").performClick()
        profile.assertIsDisplayed()
        leaveAndReturn(300_000)
        profile.assertDoesNotExist()
        ui.onNodeWithText("Sign out to continue").assertIsDisplayed()
        assertEquals(emptyList<LockAction>(), requests)
    }
}
