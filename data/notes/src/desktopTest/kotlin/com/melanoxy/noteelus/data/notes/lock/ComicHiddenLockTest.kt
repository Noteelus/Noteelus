package com.melanoxy.noteelus.data.notes.lock

import com.melanoxy.noteelus.testing.data.FakeSystemUnlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ComicHiddenLockTest {

    private val scopes = mutableListOf<CoroutineScope>()

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    @Test
    fun systemOnlyUnlockWorksWithNoPasswordAndNeverPersistsUnlocked() = runBlocking {
        val store = InMemoryLockStore()
        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val lock = ComicHiddenLock(store = store, scope = newScope(), iterations = 1_000, system = system)

        assertFalse(lock.state.value.isUnlocked)
        assertFalse(lock.state.value.hasPassword)
        assertTrue(lock.isSystemUnlockActive)
        assertFalse(lock.needsPasswordSetup)

        assertEquals(SystemAnswer.Verified, lock.unlockWithSystem("show hidden"))
        assertTrue(lock.state.value.isUnlocked)
        assertEquals(1, system.asked)

        // Fresh instance on the same store must always start locked
        val restarted = ComicHiddenLock(store = store, scope = newScope(), iterations = 1_000, system = system)
        assertFalse(restarted.state.value.isUnlocked)
    }

    @Test
    fun passwordSetupUnlockBackoffChangeAndRemoveWorkCorrectly() = runBlocking {
        val store = InMemoryLockStore()
        var nowMs = 10_000L
        val system = FakeSystemUnlock(kind = null, answer = SystemAnswer.Unavailable)
        val lock = ComicHiddenLock(
            store = store,
            scope = newScope(),
            iterations = 1_000,
            now = { nowMs },
            system = system,
        )

        assertTrue(lock.needsPasswordSetup)
        assertTrue(lock.setPassword("secret-123"))
        assertFalse(lock.needsPasswordSetup)
        assertTrue(lock.state.value.hasPassword)
        // Stored hashed, never plaintext
        assertTrue(store.rawSecrets().none { it.contains("secret-123") })

        val wrong = lock.unlockWithPassword("nope")
        assertIs<PasswordCheck.Wrong>(wrong)
        assertFalse(lock.state.value.isUnlocked)
        assertTrue(lock.millisUntilRetry() > 0L)

        val waiting = lock.unlockWithPassword("secret-123")
        assertIs<PasswordCheck.Waiting>(waiting)
        assertFalse(lock.state.value.isUnlocked)

        nowMs += 5_000L
        assertEquals(PasswordCheck.Right, lock.unlockWithPassword("secret-123"))
        assertTrue(lock.state.value.isUnlocked)

        lock.lock()
        assertFalse(lock.state.value.isUnlocked)

        assertIs<PasswordCheck.Wrong>(lock.changePassword("wrong", "next-456"))
        nowMs += 5_000L
        assertEquals(PasswordCheck.Right, lock.changePassword("secret-123", "next-456"))
        assertIs<PasswordCheck.Wrong>(lock.unlockWithPassword("secret-123"))
        nowMs += 5_000L
        assertEquals(PasswordCheck.Right, lock.unlockWithPassword("next-456"))
        assertTrue(lock.state.value.isUnlocked)

        // Cannot disable system unlock when no biometrics exist anyway; can remove password with valid current
        assertEquals(PasswordCheck.Right, lock.removePassword("next-456"))
        assertFalse(lock.state.value.hasPassword)
        assertTrue(lock.needsPasswordSetup)
    }

    @Test
    fun cannotDisableBiometricsWithoutPasswordAndReLocksWithAppLock() = runBlocking {
        val store = InMemoryLockStore()
        val appLockStore = InMemoryLockStore()
        val scope = newScope()
        val appLock = AppLock(store = appLockStore, driveAuth = null, scope = scope, iterations = 1_000)
        assertTrue(appLock.setPassword("app-pass", lockNow = false))

        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val hiddenLock = ComicHiddenLock(
            store = store,
            scope = scope,
            appLock = appLock,
            iterations = 1_000,
            system = system,
        )

        // Disabling biometrics without a password is refused
        assertEquals(SystemAnswer.Unavailable, hiddenLock.setSystemUnlockEnabled(false, "disable"))
        assertTrue(hiddenLock.state.value.systemUnlockEnabled)

        assertEquals(SystemAnswer.Verified, hiddenLock.unlockWithSystem("reveal"))
        assertTrue(hiddenLock.state.value.isUnlocked)

        // Locking global AppLock immediately re-locks hidden comics
        appLock.lock()
        delay(20L)
        assertFalse(hiddenLock.state.value.isUnlocked)
    }
}
