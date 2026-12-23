package com.melanoxy.noteelus.data.notes.lock

import com.melanoxy.noteelus.core.crypto.lock.LOCK_ITERATIONS
import com.melanoxy.noteelus.core.crypto.lock.PasswordHash
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.canKeepKeys
import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

// The key store service of the lock, apart from the api keys': no note can ask for its item, and
// the list of keys never shows it
const val LOCK_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.lock"

// The system property that keeps the lock in memory, never in the device's key store: "memory"
// for the self-test and the tests, so a lock set on the owner's machine never meets them
const val LOCK_STORE_SWITCH = "noteelus.lock"

// The delays Réglages offers to lock after the app was left, in minutes; 0 never locks. Four, so
// that each fits its segment in the Mac's narrow left panel
val LOCK_AWAY_MINUTES = listOf(0, 1, 5, 15)

// The one item of the lock's service: all it keeps, read at once when the app starts
private const val ITEM = "lock"

// A wrong password waits this long the first time, twice as long each time after, up to the most
private const val FIRST_WAIT_MILLIS = 1_000L
private const val LONGEST_WAIT_MILLIS = 30_000L

data class AppLockState(
    val hasPassword: Boolean = false,
    val isLocked: Boolean = false,
    val lockAtLaunch: Boolean = true,
    val awayMinutes: Int = 0,
    // The Google account a forgotten password is reset with: the one of the app while unlocked
    val accountEmail: String? = null,
    // Signed out to reset a forgotten password: the lock waits for this account to sign in again
    val resetEmail: String? = null,
    // After a wrong password, no other try before this time
    val retryAtMillis: Long = 0,
    // The padlock was clicked with no password yet, or Réglages asked: the app asks for one
    val isAskingForPassword: Boolean = false,
    // Asked by the padlock: the app locks once the password is set
    val locksOnceSet: Boolean = false,
    // The dialog of Réglages that is open. App shows it, out of Réglages' scrolling list
    val settingsDialog: LockSettingsDialog? = null,
    // The system's prompt is offered at the lock screen. Only an offer: what unlocks is the
    // system's answer to its own call, never this flag
    val systemUnlock: Boolean = false,
) {
    // Either a Noteelus password, or system authentication alone, or both
    val isEnabled: Boolean get() = hasPassword || systemUnlock
}

enum class LockSettingsDialog { Change, Remove }

sealed interface PasswordCheck {
    data object Right : PasswordCheck
    data class Wrong(val retryAtMillis: Long) : PasswordCheck
    data class Waiting(val retryAtMillis: Long) : PasswordCheck
}

sealed interface ResetOutcome {
    data object Reset : ResetOutcome // the same account came back: no password any more
    data class OtherAccount(val email: String) : ResetOutcome // signed out again, the lock stays
    data object NotSignedIn : ResetOutcome // the sign-in was cancelled or failed
}

// The app's privacy lock. While locked, the window shows only the lock screen. The password is kept
// as a slow salted hash in the device's key store, with the settings, in one item; the notes are
// never encrypted. A forgotten password is reset by signing in again with the same Google account
class AppLock(
    private val store: NoteeKeyStore,
    private val driveAuth: DriveAuth?,
    private val scope: CoroutineScope,
    private val iterations: Int = LOCK_ITERATIONS,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val system: SystemUnlock = UnavailableSystemUnlock,
) {
    // A device with no key store cannot keep a password: the padlock is not shown there
    val canLock: Boolean get() = store.canKeepKeys

    // For the self-test, which checks it never reaches the owner's key store
    val keepsItsPasswordInMemoryOnly: Boolean get() = store is InMemoryLockStore

    private var hash: PasswordHash?
    private val stateFlow: MutableStateFlow<AppLockState>
    val state: StateFlow<AppLockState>

    private var failures = 0
    private val checking = Mutex()
    private var awaySince: Long? = null
    private var awayJob: Job? = null

    init {
        val record = store.keyOf(ITEM)?.secret?.let(::readRecord) ?: emptyMap()
        hash = record["hash"]?.let(PasswordHash::decode)
        val hasPassword = hash != null
        val systemUnlock = record["system"] == "1"
        val isEnabled = hasPassword || systemUnlock
        val lockAtLaunch = record["launch"] != "0"
        stateFlow = MutableStateFlow(
            AppLockState(
                hasPassword = hasPassword,
                // Locked before the first frame: the notes never show while the item is read
                isLocked = isEnabled && (lockAtLaunch || record["locked"] == "1"),
                lockAtLaunch = lockAtLaunch,
                awayMinutes = record["away"]?.toIntOrNull()?.takeIf { it in LOCK_AWAY_MINUTES } ?: 0,
                accountEmail = record["account"]?.takeIf { it.isNotEmpty() },
                resetEmail = record["reset"]?.takeIf { it.isNotEmpty() && isEnabled },
                systemUnlock = systemUnlock,
            )
        )
        state = stateFlow.asStateFlow()
        // The account a forgotten password is reset with follows the app's, only while unlocked: a
        // sign-in made at the lock screen must not become the account that lifts it
        if (driveAuth != null) scope.launch {
            driveAuth.account.collect { account ->
                val email = account.email ?: return@collect
                val current = stateFlow.value
                if (!current.isLocked && current.resetEmail == null && !email.equals(current.accountEmail, ignoreCase = true)) {
                    change { it.copy(accountEmail = email) }
                }
            }
        }
    }

    // The padlock: locks at once, or asks how to lock the first time
    fun onPadlock() {
        if (!stateFlow.value.isEnabled) stateFlow.update { it.copy(isAskingForPassword = true, locksOnceSet = true) } else lock()
    }

    fun dismissPasswordRequest() = stateFlow.update { it.copy(isAskingForPassword = false, locksOnceSet = false) }

    // Réglages ask for the first password without locking after it
    fun askForPassword() = stateFlow.update { it.copy(isAskingForPassword = true, locksOnceSet = false) }

    // Drive does not sync while the lock waits for the account that resets it: any account that
    // signs in at the lock screen is held back until it is known to be that one
    val holdsSync: Boolean get() = stateFlow.value.resetEmail != null

    // The account a forgotten password would be reset with, if one is known
    val resetAccount: String? get() = stateFlow.value.accountEmail ?: driveAuth?.account?.value?.email

    // How long the next try still has to wait after a wrong one
    fun millisUntilRetry(): Long = (stateFlow.value.retryAtMillis - now()).coerceAtLeast(0)

    fun lock() {
        if (!stateFlow.value.isEnabled || stateFlow.value.isLocked) return
        cancelAway()
        change { it.copy(isLocked = true, settingsDialog = null) }
    }

    fun openSettingsDialog(dialog: LockSettingsDialog?) = stateFlow.update { it.copy(settingsDialog = dialog) }

    // The first password, or a new one after a reset. False when the key store did not keep it
    suspend fun setPassword(password: String, lockNow: Boolean): Boolean {
        if (hash != null || password.isEmpty()) return false
        val made = withContext(Dispatchers.Default) { PasswordHash.of(password, iterations) }
        hash = made
        val email = stateFlow.value.accountEmail ?: driveAuth?.account?.value?.email
        if (!change { it.copy(hasPassword = true, accountEmail = email, isAskingForPassword = false, locksOnceSet = false) }) {
            hash = null
            stateFlow.update { it.copy(hasPassword = false) }
            return false
        }
        if (lockNow) lock()
        return true
    }

    // Each wrong try makes the next wait longer; a right one starts the count again
    suspend fun check(password: String): PasswordCheck = checking.withLock {
        val kept = hash ?: return if (stateFlow.value.systemUnlock) PasswordCheck.Wrong(0) else PasswordCheck.Right
        val retryAt = stateFlow.value.retryAtMillis
        if (now() < retryAt) return PasswordCheck.Waiting(retryAt)
        if (withContext(Dispatchers.Default) { kept.matches(password) }) {
            startCountAgain()
            PasswordCheck.Right
        } else {
            failures++
            val wait = (FIRST_WAIT_MILLIS shl (failures - 1).coerceAtMost(5)).coerceAtMost(LONGEST_WAIT_MILLIS)
            val next = now() + wait
            stateFlow.update { it.copy(retryAtMillis = next) }
            PasswordCheck.Wrong(next)
        }
    }

    suspend fun unlock(password: String): PasswordCheck {
        val result = check(password)
        if (result == PasswordCheck.Right) opened()
        return result
    }

    private fun startCountAgain() {
        failures = 0
        stateFlow.update { it.copy(retryAtMillis = 0) }
    }

    // What a right password and a verified system prompt both do after them
    private fun opened() {
        change { it.copy(isLocked = false, resetEmail = null) }
    }

    // ---- THE SYSTEM'S PROMPT ----

    // What the system can verify the user with, regardless of whether a lock is already set up
    fun availableSystemKind(): SystemUnlockKind? = if (canLock) system.kind() else null

    // What the system can verify the user with, once a lock exists: Réglages' switch shows only then
    fun systemKind(): SystemUnlockKind? = if (!stateFlow.value.isEnabled) null else system.kind()

    // The lock screen's prompt. The app opens only on the answer of this very call: the prompt is
    // not held under the password's mutex, so the password can still be typed while it shows
    suspend fun unlockWithSystem(reason: String): SystemAnswer {
        if (!canAskSystemToUnlock()) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified) checking.withLock {
            if (canAskSystemToUnlock()) {
                startCountAgain()
                opened()
            }
        }
        return answer
    }

    private fun canAskSystemToUnlock() = stateFlow.value.isLocked && stateFlow.value.systemUnlock

    // Enables system-only lock (without requiring a Noteelus password), verified once right away
    suspend fun enableSystemLock(reason: String, lockNow: Boolean): SystemAnswer {
        if (!canLock || stateFlow.value.isLocked || system.kind() == null) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified && !stateFlow.value.isLocked) {
            val before = stateFlow.value
            val email = before.accountEmail ?: driveAuth?.account?.value?.email
            if (!change { it.copy(systemUnlock = true, accountEmail = email, isAskingForPassword = false, locksOnceSet = false) }) {
                stateFlow.value = before
                return SystemAnswer.Unavailable
            }
            if (lockNow) lock()
        }
        return answer
    }

    // Sets both a Noteelus password and OS biometric/system unlock together
    suspend fun setPasswordAndSystemLock(password: String, reason: String, lockNow: Boolean): SystemAnswer {
        if (!canLock || hash != null || password.isEmpty() || stateFlow.value.isLocked || system.kind() == null) {
            return SystemAnswer.Unavailable
        }
        val answer = system.verify(reason)
        if (answer != SystemAnswer.Verified || stateFlow.value.isLocked) return answer
        val made = withContext(Dispatchers.Default) { PasswordHash.of(password, iterations) }
        val before = stateFlow.value
        val email = before.accountEmail ?: driveAuth?.account?.value?.email
        hash = made
        if (!change { it.copy(hasPassword = true, systemUnlock = true, accountEmail = email, isAskingForPassword = false, locksOnceSet = false) }) {
            hash = null
            stateFlow.value = before
            return SystemAnswer.Unavailable
        }
        if (lockNow) lock()
        return SystemAnswer.Verified
    }

    // Réglages' switch when a password exists. Turned on only once the system has verified the user,
    // to prove it works here; turned off at once. Never while locked or without a backup password
    suspend fun setSystemUnlock(on: Boolean, reason: String): SystemAnswer {
        if (!canLock || hash == null || stateFlow.value.isLocked) return SystemAnswer.Unavailable
        if (!on) {
            change { it.copy(systemUnlock = false) }
            return SystemAnswer.Verified
        }
        if (system.kind() == null) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified && hash != null && !stateFlow.value.isLocked) change { it.copy(systemUnlock = true) }
        return answer
    }

    // Removes a lock (system-only or password+system) after verifying with the OS prompt
    suspend fun removeLockWithSystem(reason: String): SystemAnswer {
        if (!stateFlow.value.isEnabled || !stateFlow.value.systemUnlock || stateFlow.value.isLocked) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified && !stateFlow.value.isLocked) clear()
        return answer
    }

    suspend fun changePassword(current: String, new: String): PasswordCheck {
        if (new.isEmpty()) return PasswordCheck.Wrong(0)
        val result = check(current)
        if (result != PasswordCheck.Right) return result
        val before = hash
        hash = withContext(Dispatchers.Default) { PasswordHash.of(new, iterations) }
        if (!change { it }) hash = before
        return result
    }

    // No password any more: the app opens without one, and the padlock asks for a new one
    suspend fun removeLock(current: String): PasswordCheck {
        val result = check(current)
        if (result == PasswordCheck.Right) clear()
        return result
    }

    fun setLockAtLaunch(lockAtLaunch: Boolean) {
        change { it.copy(lockAtLaunch = lockAtLaunch) }
    }

    fun setAwayMinutes(minutes: Int) {
        if (minutes in LOCK_AWAY_MINUTES) change { it.copy(awayMinutes = minutes) }
    }

    // The app went to the background, or its window lost the focus: it locks once it has been
    // away that long, even while its window still shows on the desktop
    fun wentAway() {
        val minutes = stateFlow.value.awayMinutes
        if (!stateFlow.value.isEnabled || stateFlow.value.isLocked || minutes == 0) return
        cancelAway()
        awaySince = now()
        awayJob = scope.launch {
            delay(minutes * 60_000L)
            lock()
        }
    }

    // Back in the app. A phone may not run the delay while the app sleeps: the time away is
    // checked again here
    fun cameBack() {
        val since = awaySince
        cancelAway()
        val minutes = stateFlow.value.awayMinutes
        if (since != null && minutes > 0 && now() - since >= minutes * 60_000L) lock()
    }

    private fun cancelAway() {
        awayJob?.cancel()
        awayJob = null
        awaySince = null
    }

    // ---- A FORGOTTEN PASSWORD ----

    // « Se déconnecter » at the lock screen: the account the lock was set with is kept, so that its
    // sign-in, even after the app was closed, is the one that lifts the lock
    suspend fun signOutToReset() {
        val email = stateFlow.value.accountEmail ?: return
        val auth = driveAuth ?: return
        change { it.copy(resetEmail = email) }
        auth.signOut()
    }

    // The sign-in at the lock screen. Only the same account lifts the lock; another one is signed
    // out at once, so the notes are never synced to its Drive
    suspend fun signInToReset(): ResetOutcome {
        val expected = stateFlow.value.resetEmail ?: return ResetOutcome.NotSignedIn
        val auth = driveAuth ?: return ResetOutcome.NotSignedIn
        auth.signIn()
        val account = auth.account.value as? DriveAccount.SignedIn ?: return ResetOutcome.NotSignedIn
        if (!account.email.equals(expected, ignoreCase = true)) {
            auth.signOut()
            return ResetOutcome.OtherAccount(account.email)
        }
        clear(accountEmail = account.email)
        // The new password is asked for at once
        stateFlow.update { it.copy(isAskingForPassword = true) }
        return ResetOutcome.Reset
    }

    private fun clear(accountEmail: String? = stateFlow.value.accountEmail) {
        cancelAway()
        hash = null
        failures = 0
        store.delete(ITEM)
        stateFlow.value = AppLockState(accountEmail = accountEmail)
        // Without a password the item holds only the account, for the next one
        if (accountEmail != null) persist(stateFlow.value)
    }

    // Changes the state and writes it to the key store; false when the store did not keep it
    private fun change(transform: (AppLockState) -> AppLockState): Boolean {
        stateFlow.update(transform)
        return persist(stateFlow.value)
    }

    private fun persist(state: AppLockState): Boolean {
        val record = buildMap {
            hash?.let { put("hash", it.encoded()) }
            put("launch", if (state.lockAtLaunch) "1" else "0")
            put("away", state.awayMinutes.toString())
            put("locked", if (state.isLocked) "1" else "0")
            state.accountEmail?.let { put("account", it) }
            state.resetEmail?.let { put("reset", it) }
            if (state.systemUnlock) put("system", "1")
        }
        return store.save(ITEM, NoteeKey(host = ITEM, secret = record.entries.joinToString("\n") { "${it.key}=${it.value}" }))
    }
}

private fun readRecord(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val at = line.indexOf('=')
        if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
    }.toMap()

private val DriveAccount.email: String?
    get() = when (this) {
        is DriveAccount.SignedIn -> email
        is DriveAccount.MustReconnect -> email
        else -> null
    }

// The lock's store in memory: the self-test's and the tests', which never touch the device's own
class InMemoryLockStore : NoteeKeyStore {
    private val items = mutableMapOf<String, NoteeKey>()
    override fun keyOf(name: String): NoteeKey? = items[name.lowercase()]
    override fun keys() = items.map { com.melanoxy.noteelus.core.platform.NoteeKeyInfo(it.key, it.value.host) }
    override fun save(name: String, key: NoteeKey): Boolean {
        items[name.lowercase()] = key
        return true
    }
    override fun delete(name: String) {
        items.remove(name.lowercase())
    }

    // What the store holds, as the device's would: for the tests that look for the password in it
    fun rawSecrets(): List<String> = items.values.map { it.secret }
}

// Tells whether the window must be kept out of screenshots and the Recents screen: as long as a
// password exists, from its first value (so before the first frame), and again each time a
// password is created or removed. Runs until its scope ends. alsoWhile keeps it secure besides:
// while an encrypted container is open (docs/design/encrypted-containers.md, §3)
suspend fun AppLock.keepWindowSecure(alsoWhile: Flow<Boolean> = flowOf(false), secure: (Boolean) -> Unit) {
    var told: Boolean? = null
    fun tell(isSecure: Boolean) {
        if (isSecure != told) {
            told = isSecure
            secure(isSecure)
        }
    }
    // The first value at once, before the first frame: a state's flow gives its value without waiting
    tell(state.value.isEnabled || alsoWhile.first())
    combine(state.map { it.isEnabled }, alsoWhile) { isEnabled, also -> isEnabled || also }.collect(::tell)
}
