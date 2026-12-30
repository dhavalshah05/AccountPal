package dev.cwd.accountpal.ui.lock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    private val changes = mutableListOf<Boolean>()
    private var now = 0L
    private val lock = AppLock(true, { now }) { changes.add(it) }

    @Test
    fun enablingRequiresConfirmationAndOnlyThePreferenceSurvivesRestart() {
        val first = AppLock(false) { changes.add(it) }
        first.updateDeviceSecurity(true)
        first.request("user", LockAction.ENABLE) {}
        first.complete(false)
        assertTrue(changes.isEmpty())
        first.request("user", LockAction.ENABLE) {}
        first.complete(true)
        assertEquals(listOf(true), changes)
        assertFalse(first.isLocked("user"))
        assertTrue(AppLock(changes.single()) {}.isLocked("user"))
    }

    @Test
    fun cancelledAndDuplicateRequestsCannotChangeSettings() {
        lock.updateDeviceSecurity(true)
        lock.request("user", LockAction.UNLOCK) {}
        lock.request("user", LockAction.DISABLE) { error("Unexpected second prompt") }
        lock.complete(false)
        lock.complete(true)
        assertTrue(lock.isLocked("user"))
        assertTrue(changes.isEmpty())
    }

    @Test
    fun unlockIsScopedToOneAccountAndClearedOnSignOut() {
        lock.updateDeviceSecurity(true)
        lock.request("user", LockAction.UNLOCK) {}
        lock.complete(true)
        assertFalse(lock.isLocked("user"))
        assertTrue(lock.isLocked("other"))
        lock.lock()
        assertTrue(lock.isLocked("user"))
    }

    @Test
    fun removingPhoneSecurityStillRequiresFreshSignIn() {
        lock.updateDeviceSecurity(false)
        lock.request("user", LockAction.DISABLE) { error("No device credential") }
        assertTrue(lock.isLocked("user"))
        lock.onGoogleSignIn("user")
        assertFalse(lock.isLocked("user"))
        lock.lock()
        assertTrue(lock.isLocked("user"))
        assertTrue(changes.isEmpty())
        lock.updateDeviceSecurity(true)
        lock.onGoogleSignIn("user")
        assertTrue(lock.isLocked("user"))
    }

    @Test
    fun cannotEnableWithoutScreenLock() {
        val first = AppLock(false) { changes.add(it) }
        first.updateDeviceSecurity(false)
        first.request("user", LockAction.ENABLE) { error("No device credential") }
        assertFalse(first.enabled)
        assertTrue(changes.isEmpty())
    }

    @Test
    fun onlyContinuousBackgroundTimeCounts() {
        lock.updateDeviceSecurity(true)
        lock.request("user", LockAction.UNLOCK) {}
        lock.complete(true)
        now += 600_000
        assertFalse(lock.isLocked("user"))
        repeat(2) {
            lock.onBackground()
            now += 299_999
            lock.onForeground()
            assertFalse(lock.isLocked("user"))
        }
        lock.onBackground()
        now += 300_000
        lock.onForeground()
        assertTrue(lock.isLocked("user"))
        assertTrue(lock.promptOnReturn)
    }

    @Test
    fun removingScreenSecurityRequiresFreshSignInEvenDuringGracePeriod() {
        lock.updateDeviceSecurity(true)
        lock.request("user", LockAction.UNLOCK) {}
        lock.complete(true)
        lock.onBackground()
        lock.updateDeviceSecurity(false)
        lock.onForeground()
        assertTrue(lock.isLocked("user"))
    }
}
