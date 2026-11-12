package com.melanoxy.noteelus.data.lock

import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.notee.NoteeKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The system's prompt in place of the real one: what it can verify with, what it answers, how
// often it was asked. A test can hold its answer back, as a prompt left open
class FakeSystemUnlock(
    var kind: SystemUnlockKind? = SystemUnlockKind.TouchId,
    var answer: SystemAnswer = SystemAnswer.Verified,
) : SystemUnlock {
    var asked = 0
        private set
    val reasons = mutableListOf<String>()
    var held: CompletableDeferred<SystemAnswer>? = null

    override fun kind() = kind

    override suspend fun verify(reason: String): SystemAnswer {
        asked++
        reasons += reason
        return held?.await() ?: answer
    }
}

// The lock with the system's prompt: each answer, the switch and its proof, and what turns it off
class SystemUnlockTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private fun lockOn(system: SystemUnlock, store: InMemoryLockStore = InMemoryLockStore(), auth: FakeDriveAuth? = null) =
        AppLock(store, auth, scope, iterations = 1_000, system = system)

    // A password, the switch turned on with a verified proof, then locked
    private suspend fun lockedWithTheSwitch(system: FakeSystemUnlock, store: InMemoryLockStore = InMemoryLockStore(), auth: FakeDriveAuth? = null): AppLock {
        val lock = lockOn(system, store, auth)
        assertTrue(lock.setPassword("secret", lockNow = false))
        system.answer = SystemAnswer.Verified
        assertEquals(SystemAnswer.Verified, lock.setSystemUnlock(true, "unlock your notes"))
        lock.lock()
        return lock
    }

    @Test
    fun onlyAVerifiedAnswerUnlocks() = runBlocking {
        for (answer in listOf(SystemAnswer.Refused, SystemAnswer.Cancelled, SystemAnswer.Unavailable)) {
            val system = FakeSystemUnlock()
            val lock = lockedWithTheSwitch(system)
            system.answer = answer
            assertEquals(answer, lock.unlockWithSystem("unlock your notes"))
            assertTrue(lock.state.value.isLocked, "$answer unlocked")
        }
        val system = FakeSystemUnlock()
        val lock = lockedWithTheSwitch(system)
        assertEquals(SystemAnswer.Verified, lock.unlockWithSystem("unlock your notes"))
        assertFalse(lock.state.value.isLocked)
        assertEquals(listOf("unlock your notes", "unlock your notes"), system.reasons)
    }

    @Test
    fun aVerifiedAnswerEndsTheWaitOfAWrongPassword() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = lockedWithTheSwitch(system)
        lock.unlock("wrong")
        assertTrue(lock.millisUntilRetry() > 0)
        lock.unlockWithSystem("unlock your notes")
        assertEquals(0, lock.state.value.retryAtMillis)
    }

    @Test
    fun theSwitchOffAsksNothingAndUnlocksNothing() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = lockOn(system)
        lock.setPassword("secret", lockNow = true)
        assertEquals(SystemAnswer.Unavailable, lock.unlockWithSystem("unlock your notes"))
        assertEquals(0, system.asked)
        assertTrue(lock.state.value.isLocked)
    }

    @Test
    fun aStoredFlagIsNeverTakenForTheSystemsAnswer() = runBlocking {
        // A record another process wrote with the switch on: the prompt is still asked, and its
        // refusal keeps the app locked
        val store = InMemoryLockStore()
        lockOn(UnavailableSystemUnlock, store).setPassword("secret", lockNow = true)
        val record = store.keyOf("lock")!!.secret
        store.save("lock", NoteeKey(host = "lock", secret = record + "\nsystem=1"))
        val system = FakeSystemUnlock(answer = SystemAnswer.Refused)
        val lock = lockOn(system, store)
        assertTrue(lock.state.value.systemUnlock)
        assertTrue(lock.state.value.isLocked)
        lock.unlockWithSystem("unlock your notes")
        assertTrue(lock.state.value.isLocked)
        assertEquals(1, system.asked)
    }

    @Test
    fun theSwitchIsOfferedOnlyWithAPasswordAndASystemThatCanVerify() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = lockOn(system)
        assertNull(lock.systemKind(), "offered with no password")
        assertEquals(SystemAnswer.Unavailable, lock.setSystemUnlock(true, "unlock your notes"))
        assertEquals(0, system.asked)
        lock.setPassword("secret", lockNow = false)
        assertEquals(SystemUnlockKind.TouchId, lock.systemKind())
        system.kind = null
        assertNull(lock.systemKind())
        assertNull(lockOn(UnavailableSystemUnlock).apply { setPassword("secret", lockNow = false) }.systemKind())
    }

    @Test
    fun turningItOnProvesItOnceAndARefusalLeavesItOff() = runBlocking {
        val system = FakeSystemUnlock(answer = SystemAnswer.Cancelled)
        val store = InMemoryLockStore()
        val lock = lockOn(system, store)
        lock.setPassword("secret", lockNow = false)
        assertEquals(SystemAnswer.Cancelled, lock.setSystemUnlock(true, "unlock your notes"))
        assertFalse(lock.state.value.systemUnlock)
        assertEquals(1, system.asked)

        system.answer = SystemAnswer.Verified
        assertEquals(SystemAnswer.Verified, lock.setSystemUnlock(true, "unlock your notes"))
        assertTrue(lock.state.value.systemUnlock)
        assertEquals(2, system.asked)
        assertTrue(lockOn(system, store).state.value.systemUnlock, "not kept for the next launch")

        // Turned off without a prompt
        lock.setSystemUnlock(false, "unlock your notes")
        assertFalse(lock.state.value.systemUnlock)
        assertEquals(2, system.asked)
    }

    @Test
    fun whileLockedTheSwitchCannotBeTurnedOn() = runBlocking {
        val system = FakeSystemUnlock()
        val lock = lockOn(system)
        lock.setPassword("secret", lockNow = true)
        assertEquals(SystemAnswer.Unavailable, lock.setSystemUnlock(true, "unlock your notes"))
        assertEquals(0, system.asked)
        assertFalse(lock.state.value.systemUnlock)
    }

    @Test
    fun thePasswordStillUnlocksWithTheSwitchOn() = runBlocking {
        val lock = lockedWithTheSwitch(FakeSystemUnlock())
        assertEquals(PasswordCheck.Right, lock.unlock("secret"))
        assertFalse(lock.state.value.isLocked)
    }

    @Test
    fun removingThePasswordTurnsTheSwitchOff() = runBlocking {
        val store = InMemoryLockStore()
        val system = FakeSystemUnlock()
        val lock = lockedWithTheSwitch(system, store)
        lock.unlock("secret")
        assertEquals(PasswordCheck.Right, lock.removeLock("secret"))
        assertFalse(lock.state.value.systemUnlock)
        // A new password starts with it off
        lock.setPassword("new", lockNow = true)
        assertFalse(lock.state.value.systemUnlock)
        assertEquals(SystemAnswer.Unavailable, lock.unlockWithSystem("unlock your notes"))
        assertTrue(lock.state.value.isLocked)
    }

    @Test
    fun aForgottenPasswordResetTurnsTheSwitchOff() = runBlocking {
        val auth = FakeDriveAuth()
        val lock = lockedWithTheSwitch(FakeSystemUnlock(), auth = auth)
        lock.signOutToReset()
        auth.signInEmail = "owner@example.com"
        assertEquals(ResetOutcome.Reset, lock.signInToReset())
        assertFalse(lock.state.value.hasPassword)
        assertFalse(lock.state.value.systemUnlock)
    }
}
