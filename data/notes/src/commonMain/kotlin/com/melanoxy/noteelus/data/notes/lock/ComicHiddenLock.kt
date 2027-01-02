package com.melanoxy.noteelus.data.notes.lock

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.lock.LOCK_ITERATIONS
import com.melanoxy.noteelus.core.crypto.lock.PasswordHash
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.canKeepKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

const val COMIC_HIDDEN_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.comic_hidden_lock"

private const val COMIC_HIDDEN_ITEM = "comic_hidden_lock"
private const val FIRST_WAIT_MILLIS = 1_000L
private const val LONGEST_WAIT_MILLIS = 30_000L

data class ComicHiddenLockState(
    val isUnlocked: Boolean = false,
    val hasPassword: Boolean = false,
    val systemUnlockEnabled: Boolean = true,
    val retryAtMillis: Long = 0L,
)

/**
 * Local authentication gate for revealing hidden (« Masqués ») items in the Comic Library.
 * - Independent of global [AppLock]: uses OS biometrics immediately when available without
 *   requiring global app locking or a password upfront.
 * - Supports an optional dedicated password stored as a salted [PasswordHash] in [store]
 *   (required on devices without biometrics such as Linux).
 * - Never persists `isUnlocked = true` across app restarts, and re-locks automatically whenever
 *   global [AppLock] locks.
 */
class ComicHiddenLock(
    private val store: NoteeKeyStore,
    private val scope: CoroutineScope,
    private val appLock: AppLock? = null,
    private val iterations: Int = LOCK_ITERATIONS,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val system: SystemUnlock = UnavailableSystemUnlock,
) {
    private var hash: PasswordHash?
    private val stateFlow: MutableStateFlow<ComicHiddenLockState>
    val state: StateFlow<ComicHiddenLockState>

    private var failures = 0
    private val checking = Mutex()

    init {
        val record = store.keyOf(COMIC_HIDDEN_ITEM)?.secret?.let(::parseRecord) ?: emptyMap()
        hash = record["hash"]?.let(PasswordHash::decode)
        val hasPassword = hash != null
        val storedSystem = record["system"]
        val systemUnlockEnabled = when (storedSystem) {
            "0" -> !hasPassword
            else -> true
        }
        stateFlow = MutableStateFlow(
            ComicHiddenLockState(
                isUnlocked = false,
                hasPassword = hasPassword,
                systemUnlockEnabled = systemUnlockEnabled,
            )
        )
        state = stateFlow.asStateFlow()
        if (appLock != null) {
            scope.launch {
                appLock.state.collect { lockState ->
                    if (lockState.isLocked && stateFlow.value.isUnlocked) {
                        lock()
                    }
                }
            }
        }
    }

    fun availableSystemKind(): SystemUnlockKind? = system.kind()

    val canUseSystemUnlock: Boolean get() = system.kind() != null

    val canStorePassword: Boolean get() = store.canKeepKeys

    val isSystemUnlockActive: Boolean
        get() = canUseSystemUnlock && stateFlow.value.systemUnlockEnabled

    val needsPasswordSetup: Boolean
        get() = !stateFlow.value.hasPassword && !isSystemUnlockActive

    fun millisUntilRetry(): Long = (stateFlow.value.retryAtMillis - now()).coerceAtLeast(0)

    fun lock() {
        if (!stateFlow.value.isUnlocked) return
        stateFlow.update { it.copy(isUnlocked = false) }
    }

    suspend fun unlockWithSystem(reason: String): SystemAnswer {
        if (!withContext(IoDispatcher) { isSystemUnlockActive }) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified) {
            checking.withLock {
                resetBackoff()
                stateFlow.update { it.copy(isUnlocked = true) }
            }
        }
        return answer
    }

    suspend fun checkPassword(password: String): PasswordCheck = checking.withLock {
        val kept = hash ?: return if (withContext(IoDispatcher) { isSystemUnlockActive }) {
            PasswordCheck.Wrong(0)
        } else {
            PasswordCheck.Right
        }
        val retryAt = stateFlow.value.retryAtMillis
        if (now() < retryAt) return PasswordCheck.Waiting(retryAt)
        if (withContext(Dispatchers.Default) { kept.matches(password) }) {
            resetBackoff()
            PasswordCheck.Right
        } else {
            failures++
            val wait = (FIRST_WAIT_MILLIS shl (failures - 1).coerceAtMost(5)).coerceAtMost(LONGEST_WAIT_MILLIS)
            val next = now() + wait
            stateFlow.update { it.copy(retryAtMillis = next) }
            PasswordCheck.Wrong(next)
        }
    }

    suspend fun unlockWithPassword(password: String): PasswordCheck {
        val result = checkPassword(password)
        if (result == PasswordCheck.Right) {
            stateFlow.update { it.copy(isUnlocked = true) }
        }
        return result
    }

    suspend fun setPassword(password: String): Boolean {
        if (hash != null || password.isEmpty()) return false
        if (!withContext(IoDispatcher) { canStorePassword }) return false
        val made = withContext(Dispatchers.Default) { PasswordHash.of(password, iterations) }
        hash = made
        val next = stateFlow.value.copy(hasPassword = true)
        if (!withContext(IoDispatcher) { persist(next) }) {
            hash = null
            return false
        }
        stateFlow.value = next
        return true
    }

    suspend fun changePassword(current: String, nextPassword: String): PasswordCheck {
        if (nextPassword.isEmpty()) return PasswordCheck.Wrong(0)
        val result = checkPassword(current)
        if (result != PasswordCheck.Right) return result
        val before = hash
        val made = withContext(Dispatchers.Default) { PasswordHash.of(nextPassword, iterations) }
        hash = made
        if (!withContext(IoDispatcher) { persist(stateFlow.value) }) {
            hash = before
            return PasswordCheck.Wrong(0)
        }
        return PasswordCheck.Right
    }

    suspend fun removePassword(current: String): PasswordCheck {
        val result = checkPassword(current)
        if (result != PasswordCheck.Right) return result
        val beforeHash = hash
        val beforeState = stateFlow.value
        val systemAvailable = withContext(IoDispatcher) { canUseSystemUnlock }
        hash = null
        val nextState = beforeState.copy(
            hasPassword = false,
            systemUnlockEnabled = if (systemAvailable) true else beforeState.systemUnlockEnabled,
        )
        if (nextState.systemUnlockEnabled && hash == null && !systemAvailable) {
            withContext(IoDispatcher) { store.delete(COMIC_HIDDEN_ITEM) }
            stateFlow.value = nextState
            return PasswordCheck.Right
        }
        if (!withContext(IoDispatcher) { persist(nextState) }) {
            hash = beforeHash
            return PasswordCheck.Wrong(0)
        }
        stateFlow.value = nextState
        return PasswordCheck.Right
    }

    suspend fun setSystemUnlockEnabled(enabled: Boolean, reason: String): SystemAnswer {
        if (!enabled) {
            if (!stateFlow.value.hasPassword) return SystemAnswer.Unavailable
            val next = stateFlow.value.copy(systemUnlockEnabled = false)
            if (!withContext(IoDispatcher) { persist(next) }) return SystemAnswer.Unavailable
            stateFlow.value = next
            return SystemAnswer.Verified
        }
        if (!withContext(IoDispatcher) { canUseSystemUnlock }) return SystemAnswer.Unavailable
        val answer = system.verify(reason)
        if (answer == SystemAnswer.Verified) {
            val next = stateFlow.value.copy(systemUnlockEnabled = true)
            if (!withContext(IoDispatcher) { persist(next) }) return SystemAnswer.Unavailable
            stateFlow.value = next
        }
        return answer
    }

    private fun resetBackoff() {
        failures = 0
        stateFlow.update { it.copy(retryAtMillis = 0L) }
    }

    private fun persist(state: ComicHiddenLockState): Boolean {
        if (hash == null && state.systemUnlockEnabled) {
            store.delete(COMIC_HIDDEN_ITEM)
            return true
        }
        val record = buildMap {
            hash?.let { put("hash", it.encoded()) }
            put("system", if (state.systemUnlockEnabled) "1" else "0")
        }
        return store.save(
            COMIC_HIDDEN_ITEM,
            NoteeKey(
                host = COMIC_HIDDEN_ITEM,
                secret = record.entries.joinToString("\n") { "${it.key}=${it.value}" },
            ),
        )
    }

    private fun parseRecord(text: String): Map<String, String> =
        text.lines().mapNotNull { line ->
            val at = line.indexOf('=')
            if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
        }.toMap()
}
