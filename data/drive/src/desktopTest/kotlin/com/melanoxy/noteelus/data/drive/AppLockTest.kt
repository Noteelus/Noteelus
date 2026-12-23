package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.lock.LOCK_ITERATIONS
import com.melanoxy.noteelus.core.crypto.lock.PasswordHash
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.LockSettingsDialog
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.ResetOutcome
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.data.SyncDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Each rule of the lock, on a store in memory and a clock the test moves
class AppLockTest {

    private var clock = 1_000_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    // Few iterations, so the tests run fast; one test below keeps the app's count
    private fun lockOn(store: InMemoryLockStore = InMemoryLockStore(), auth: FakeDriveAuth? = null, iterations: Int = 1_000) =
        AppLock(store, auth, scope, iterations = iterations, now = { clock })

    @Test
    fun theHashNeverEqualsThePasswordAndTwoDevicesGiveTwoHashes() = runBlocking {
        val password = "cheval correct pile agrafe"
        val mac = InMemoryLockStore()
        val phone = InMemoryLockStore()
        assertTrue(lockOn(mac, iterations = LOCK_ITERATIONS).setPassword(password, lockNow = false))
        assertTrue(lockOn(phone).setPassword(password, lockNow = false))

        val macRecord = mac.rawSecrets().single()
        val phoneRecord = phone.rawSecrets().single()
        assertFalse(password in macRecord, "the password is in the key store")
        val macHash = macRecord.lines().single { it.startsWith("hash=") }.removePrefix("hash=")
        val phoneHash = phoneRecord.lines().single { it.startsWith("hash=") }.removePrefix("hash=")
        assertNotEquals(password, macHash)
        assertTrue(macHash.startsWith("pbkdf2-sha256\$$LOCK_ITERATIONS\$"), macHash)
        // Salted on each device: the same password gives two different salts and hashes
        val (_, _, macSalt, macBytes) = macHash.split('$')
        val (_, _, phoneSalt, phoneBytes) = phoneHash.split('$')
        assertNotEquals(macSalt, phoneSalt)
        assertNotEquals(macBytes, phoneBytes)
        // And the right password still matches what was kept, the app's count included
        assertTrue(PasswordHash.decode(macHash)!!.matches(password))
        assertFalse(PasswordHash.decode(macHash)!!.matches("cheval correct pile agrafE"))
        assertFalse(password in PasswordHash.decode(macHash).toString())
    }

    @Test
    fun aHashThatDiffersInItsLastByteDoesNotMatch() {
        val kept = PasswordHash.of("secret", iterations = 1_000)
        val lastByteOff = kept.hash.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertTrue(kept.matches("secret"))
        assertFalse(PasswordHash(kept.iterations, kept.salt, lastByteOff).matches("secret"), "only part of the hash is compared")
    }

    @Test
    fun theRightPasswordAfterASignOutToResetLetsDriveSyncAgain() = runBlocking {
        val auth = FakeDriveAuth()
        val store = InMemoryLockStore()
        val lock = lockOn(store, auth)
        lock.setPassword("remembered", lockNow = true)
        lock.signOutToReset()
        assertTrue(lock.holdsSync)

        // The owner remembers it after all: Drive must not stay held for good
        assertEquals(PasswordCheck.Right, lock.unlock("remembered"))
        assertNull(lock.state.value.resetEmail)
        assertFalse(lock.holdsSync, "Drive would never sync again")
        assertNull(lockOn(store, auth).state.value.resetEmail, "the wait for the account came back at the next launch")
    }

    @Test
    fun aDialogOfReglagesOpenWhenTheAppLocksIsClosed() = runBlocking {
        val lock = lockOn()
        lock.setPassword("secret", lockNow = false)
        lock.openSettingsDialog(LockSettingsDialog.Change)
        lock.lock()
        assertEquals(PasswordCheck.Right, lock.unlock("secret"))
        assertNull(lock.state.value.settingsDialog, "the password dialog came back over the notes after the unlock")
    }

    @Test
    fun thePadlockAsksForAPasswordTheFirstTimeThenLocksAtOnce() = runBlocking {
        val lock = lockOn()
        lock.onPadlock()
        assertTrue(lock.state.value.isAskingForPassword)
        assertTrue(lock.state.value.locksOnceSet)
        assertFalse(lock.state.value.isLocked, "nothing to lock with yet")

        assertTrue(lock.setPassword("secret", lockNow = true))
        assertTrue(lock.state.value.isLocked)
        assertFalse(lock.state.value.isAskingForPassword)

        assertEquals(PasswordCheck.Right, lock.unlock("secret"))
        assertFalse(lock.state.value.isLocked)
        lock.onPadlock()
        assertTrue(lock.state.value.isLocked, "with a password the padlock locks at once")
        assertFalse(lock.state.value.isAskingForPassword)
    }

    @Test
    fun aPasswordAskedByReglagesDoesNotLock() = runBlocking {
        val lock = lockOn()
        lock.askForPassword()
        assertFalse(lock.state.value.locksOnceSet)
        assertTrue(lock.setPassword("secret", lockNow = lock.state.value.locksOnceSet))
        assertFalse(lock.state.value.isLocked)
        assertFalse(lock.setPassword("another", lockNow = false), "a second first password is refused")
    }

    @Test
    fun aWrongPasswordSaysSoAndWaitsALittleLongerEachTime() = runBlocking {
        val lock = lockOn()
        lock.setPassword("secret", lockNow = true)

        val waits = mutableListOf<Long>()
        repeat(4) {
            val wrong = assertIs<PasswordCheck.Wrong>(lock.unlock("nope"))
            waits += wrong.retryAtMillis - clock
            // Before the wait is over, even the right password is not tried
            assertIs<PasswordCheck.Waiting>(lock.unlock("secret"))
            assertTrue(lock.state.value.isLocked)
            clock += wrong.retryAtMillis - clock
        }
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L), waits)

        assertEquals(PasswordCheck.Right, lock.unlock("secret"))
        assertFalse(lock.state.value.isLocked)
        // A right one starts the count again
        lock.lock()
        val again = assertIs<PasswordCheck.Wrong>(lock.unlock("nope"))
        assertEquals(1_000L, again.retryAtMillis - clock)
    }

    @Test
    fun theLongestWaitIsHalfAMinute() = runBlocking {
        val lock = lockOn()
        lock.setPassword("secret", lockNow = true)
        var last = 0L
        repeat(9) {
            val wrong = assertIs<PasswordCheck.Wrong>(lock.unlock("nope"))
            last = wrong.retryAtMillis - clock
            clock = wrong.retryAtMillis
        }
        assertEquals(30_000L, last)
    }

    @Test
    fun changingOrRemovingThePasswordAsksForTheCurrentOneFirst() = runBlocking {
        val lock = lockOn()
        lock.setPassword("old", lockNow = false)

        assertIs<PasswordCheck.Wrong>(lock.changePassword(current = "wrong", new = "new"))
        clock += 1_000
        assertEquals(PasswordCheck.Right, lock.changePassword(current = "old", new = "new"))
        lock.lock()
        assertIs<PasswordCheck.Wrong>(lock.unlock("old"))
        clock += 1_000
        assertEquals(PasswordCheck.Right, lock.unlock("new"))

        assertIs<PasswordCheck.Wrong>(lock.removeLock("old"))
        assertTrue(lock.state.value.hasPassword)
        clock += 1_000
        assertEquals(PasswordCheck.Right, lock.removeLock("new"))
        assertFalse(lock.state.value.hasPassword)
        lock.onPadlock()
        assertFalse(lock.state.value.isLocked, "no password: the padlock asks for one again")
        assertTrue(lock.state.value.isAskingForPassword)
    }

    @Test
    fun lockAtLaunchAndALockLeftOnSurviveARestart() = runBlocking {
        val store = InMemoryLockStore()
        val first = lockOn(store)
        first.setPassword("secret", lockNow = false)
        assertTrue(lockOn(store).state.value.isLocked, "locks at launch by default")

        first.setLockAtLaunch(false)
        assertFalse(lockOn(store).state.value.isLocked)
        // Locked, then the app quit: it opens locked, lock at launch or not
        first.lock()
        assertTrue(lockOn(store).state.value.isLocked)

        val restarted = lockOn(store)
        assertEquals(PasswordCheck.Right, restarted.unlock("secret"))
        assertFalse(lockOn(store).state.value.isLocked)
        assertFalse(lockOn(InMemoryLockStore()).state.value.isLocked, "no password, no lock")
    }

    @Test
    fun itLocksAfterTheMinutesAwayAndNotBefore() = runBlocking {
        val lock = lockOn()
        lock.setPassword("secret", lockNow = false)
        lock.wentAway()
        clock += 60 * 60_000L
        lock.cameBack()
        assertFalse(lock.state.value.isLocked, "never by default")

        lock.setAwayMinutes(5)
        lock.wentAway()
        clock += 4 * 60_000L
        lock.cameBack()
        assertFalse(lock.state.value.isLocked)
        lock.wentAway()
        clock += 5 * 60_000L
        lock.cameBack()
        assertTrue(lock.state.value.isLocked, "the time away is checked on return")
    }

    @Test
    fun itLocksWhileStillAwayOnceTheTimeIsOver() = runTest {
        val lock = AppLock(InMemoryLockStore(), null, backgroundScope, iterations = 1_000, now = { clock })
        lock.setPassword("secret", lockNow = false)
        lock.setAwayMinutes(1)
        lock.wentAway()
        advanceTimeBy(59_000)
        runCurrent()
        assertFalse(lock.state.value.isLocked)
        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(lock.state.value.isLocked, "a window left on the screen locks by itself")
    }

    @Test
    fun aForgottenPasswordIsResetBySigningInAgainWithTheSameAccount() = runBlocking {
        val auth = FakeDriveAuth()
        val lock = lockOn(auth = auth)
        lock.setPassword("forgotten", lockNow = true)
        assertEquals("owner@example.com", lock.state.value.accountEmail)

        lock.signOutToReset()
        assertEquals(DriveAccount.SignedOut, auth.account.value)
        assertEquals("owner@example.com", lock.state.value.resetEmail)
        assertTrue(lock.state.value.isLocked, "signing out alone lifts nothing")

        auth.signInEmail = "OWNER@example.com"
        assertEquals(ResetOutcome.Reset, lock.signInToReset())
        val state = lock.state.value
        assertFalse(state.isLocked)
        assertFalse(state.hasPassword, "the password is cleared")
        assertTrue(state.isAskingForPassword, "a new one is asked for at once")
        assertTrue(lock.setPassword("new", lockNow = false))
    }

    @Test
    fun anotherAccountDoesNotLiftTheLockAndIsSignedOutAgain() = runBlocking {
        val auth = FakeDriveAuth()
        val store = InMemoryLockStore()
        val lock = lockOn(store, auth)
        lock.setPassword("forgotten", lockNow = true)
        lock.signOutToReset()

        auth.signInEmail = "someone.else@example.com"
        assertEquals(ResetOutcome.OtherAccount("someone.else@example.com"), lock.signInToReset())
        assertEquals(DriveAccount.SignedOut, auth.account.value, "its sync must never start")
        assertTrue(lock.state.value.isLocked)
        assertTrue(lock.state.value.hasPassword)
        // Nor does it become the account of the lock, even across a restart
        assertEquals("owner@example.com", lock.state.value.accountEmail)
        val restarted = lockOn(store, auth)
        assertEquals("owner@example.com", restarted.state.value.resetEmail)
        assertTrue(restarted.state.value.isLocked)

        auth.signInEmail = "owner@example.com"
        assertEquals(ResetOutcome.Reset, restarted.signInToReset())
        assertFalse(restarted.state.value.hasPassword)
    }

    @Test
    fun withoutAnAccountAForgottenPasswordCannotBeReset() = runBlocking {
        val auth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedOut }
        val lock = lockOn(auth = auth)
        assertNull(lock.resetAccount)
        lock.setPassword("forgotten", lockNow = true)
        lock.signOutToReset()
        assertNull(lock.state.value.resetEmail)
        assertEquals(ResetOutcome.NotSignedIn, lock.signInToReset())
        assertTrue(lock.state.value.isLocked)
    }

    @Test
    fun theAccountOfTheLockFollowsTheAppOnlyWhileUnlocked() = runBlocking {
        val auth = FakeDriveAuth()
        val lock = lockOn(auth = auth)
        lock.setPassword("secret", lockNow = false)
        auth.accountState.value = DriveAccount.SignedIn("new@example.com")
        assertEquals("new@example.com", lock.state.value.accountEmail)
        lock.lock()
        auth.accountState.value = DriveAccount.SignedIn("intruder@example.com")
        assertEquals("new@example.com", lock.state.value.accountEmail)
    }

    @Test
    fun anotherAccountSigningInAtTheLockScreenNeverSyncsTheNotes() = runBlocking {
        val drive = FakeDrive()
        var held: AppLock? = null
        // As the app's graph does it (di/AppModules.kt)
        SyncDevice(drive, syncHeld = { held?.holdsSync == true }).use { device ->
            device.note(device.folder("Projets"), "Courses", "du pain")
            val lock = AppLock(InMemoryLockStore(), device.auth, scope, iterations = 1_000, now = { clock })
            held = lock
            lock.setPassword("forgotten", lockNow = true)
            device.sync.start()
            withTimeout(10_000) { while (device.sync.state.value !is DriveSyncState.Synced) delay(20) }
            // As Google's revoke does, the sign-out takes a while
            device.auth.signOutDelayMillis = 300
            lock.signOutToReset()
            val before = drive.requests.size

            device.auth.signInEmail = "intruder@example.com"
            assertIs<ResetOutcome.OtherAccount>(lock.signInToReset())
            delay(500)
            assertEquals(before, drive.requests.size, "the notes went to another account's Drive")

            // The same account lifts the lock, and Drive syncs again
            device.auth.signInEmail = "owner@example.com"
            assertEquals(ResetOutcome.Reset, lock.signInToReset())
            device.synced()
        }
    }
}
