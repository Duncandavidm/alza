package app.monavi.features.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricLockTest {
    private class MemoryStore(var value: Boolean? = null) : BiometricLock.Store {
        override fun enabled() = value
        override fun setEnabled(value: Boolean) {
            this.value = value
        }
    }

    private var now = 0L
    private val reasons = mutableListOf<String>()

    private fun lock(stored: Boolean?, kind: BiometricLock.Kind = BiometricLock.Kind.Fingerprint, accept: Boolean = true): Pair<BiometricLock, MemoryStore> {
        val store = MemoryStore(stored)
        val lock = BiometricLock(store, { kind }, { now })
        lock.authenticator = BiometricLock.Authenticator { reason ->
            reasons += reason
            accept
        }
        return lock to store
    }

    @Test fun offByDefaultAndNeverWithoutAMethod() {
        assertFalse(lock(null).first.isEnabled)
        val (noMethod, _) = lock(true, BiometricLock.Kind.None)
        assertFalse(noMethod.isEnabled)
        assertFalse(noMethod.isLocked)
    }

    @Test fun enabledLocksOnLaunch() {
        val (lock, _) = lock(true)
        assertTrue(lock.isEnabled)
        assertTrue(lock.isLocked)
    }

    @Test fun enablingRequiresAuthentication() = runTest {
        val (refused, refusedStore) = lock(null, accept = false)
        assertFalse(refused.setEnabled(true))
        assertFalse(refused.isEnabled)
        assertEquals(null, refusedStore.value)

        val (lock, store) = lock(null)
        assertTrue(lock.setEnabled(true))
        assertTrue(lock.isEnabled)
        assertEquals(true, store.value)
        assertEquals("Activa el desbloqueo de MonAvi", reasons.last())
        // Recién activado no se bloquea en el momento.
        assertFalse(lock.isLocked)

        assertTrue(lock.setEnabled(false))
        assertEquals(false, store.value)
    }

    @Test fun locksWhenComingBackFromBackground() = runTest {
        val (lock, _) = lock(true)
        lock.clearAfterSignIn()
        assertFalse(lock.isLocked)
        lock.onForeground()
        assertFalse(lock.isLocked)
        lock.onBackground()
        now += 5_000
        lock.onForeground()
        assertTrue(lock.isLocked)
        lock.unlock()
        assertFalse(lock.isLocked)
        assertEquals("Desbloquea MonAvi", reasons.last())
    }

    @Test fun failedUnlockStaysLocked() = runTest {
        val (lock, _) = lock(true, accept = false)
        lock.unlock()
        assertTrue(lock.isLocked)
        assertFalse(lock.isAuthenticating)
    }

    @Test fun signInClearsPendingBackground() {
        val (lock, _) = lock(true)
        lock.onBackground()
        lock.clearAfterSignIn()
        lock.onForeground()
        assertFalse(lock.isLocked)
    }

    @Test fun methodNames() {
        assertEquals("tu huella", BiometricLock.methodName(BiometricLock.Kind.Fingerprint))
        assertEquals("tu rostro", BiometricLock.methodName(BiometricLock.Kind.Face))
        assertEquals("el bloqueo de pantalla", BiometricLock.methodName(BiometricLock.Kind.ScreenLock))
        assertEquals(0L, BiometricLock.GRACE_MS)
        assertEquals("monavi.biometricLock.enabled", BiometricLock.ENABLED_KEY)
    }
}
