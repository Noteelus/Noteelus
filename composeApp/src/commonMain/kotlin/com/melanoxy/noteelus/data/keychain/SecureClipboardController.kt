package com.melanoxy.noteelus.data.keychain

import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SystemClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS = listOf(15, 30, 60, 0)
const val KEYCHAIN_CLIPBOARD_CLEAR_DEFAULT_SECONDS = 30
private const val CLIPBOARD_CLEAR_SETTING_KEY = "keychain.clipboardClearSeconds"

data class ClipboardClearStatus(
    val label: String,
    val remainingSeconds: Int,
    val totalSeconds: Int,
)

/**
 * Copies secrets using [SystemClipboard.copySensitive] and clears the clipboard automatically
 * after a configurable delay if the clipboard still holds the same secret.
 */
class SecureClipboardController(
    private val clipboard: SystemClipboard?,
    private val settings: DeviceSettings = InMemoryDeviceSettings(),
    private val scope: CoroutineScope,
    vault: ContainerVault? = null,
    appLock: AppLock? = null,
    private val tickMillis: Long = 1_000L,
) {
    private val statusMutableFlow = MutableStateFlow<ClipboardClearStatus?>(null)
    val statusFlow: StateFlow<ClipboardClearStatus?> = statusMutableFlow.asStateFlow()

    private val clearSecondsMutableFlow = MutableStateFlow(readClearSeconds())
    val clearSecondsFlow: StateFlow<Int> = clearSecondsMutableFlow.asStateFlow()

    private var clearJob: Job? = null
    private var activeSecretHash: String? = null
    private var previousOpenCount: Int = vault?.state?.value?.open?.size ?: 0

    init {
        if (vault != null) {
            scope.launch {
                vault.state.map { it.open.size }.distinctUntilChanged().collect { openCount ->
                    if (openCount < previousOpenCount) {
                        clearPendingIfMatches()
                    }
                    previousOpenCount = openCount
                }
            }
        }
        if (appLock != null) {
            scope.launch {
                appLock.state.map { it.isLocked }.distinctUntilChanged().collect { locked ->
                    if (locked) clearPendingIfMatches()
                }
            }
        }
    }

    private fun readClearSeconds(): Int {
        val stored = settings.int(CLIPBOARD_CLEAR_SETTING_KEY)
        return if (stored != null && stored in KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS) {
            stored
        } else {
            KEYCHAIN_CLIPBOARD_CLEAR_DEFAULT_SECONDS
        }
    }

    fun setClearSeconds(seconds: Int) {
        val valid = if (seconds in KEYCHAIN_CLIPBOARD_CLEAR_OPTIONS) seconds else KEYCHAIN_CLIPBOARD_CLEAR_DEFAULT_SECONDS
        settings.setInt(CLIPBOARD_CLEAR_SETTING_KEY, valid)
        clearSecondsMutableFlow.value = valid
    }

    fun copySecret(secret: String, label: String) {
        if (secret.isEmpty()) return
        val cb = clipboard ?: return
        cb.copySensitive(secret)
        clearJob?.cancel()
        val hash = sha256Hex(secret)
        activeSecretHash = hash
        val total = clearSecondsMutableFlow.value
        if (total <= 0) {
            statusMutableFlow.value = ClipboardClearStatus(label, 0, 0)
            clearJob = scope.launch {
                delay(2_500L)
                if (statusMutableFlow.value?.totalSeconds == 0) {
                    statusMutableFlow.value = null
                }
            }
            return
        }
        statusMutableFlow.value = ClipboardClearStatus(label, total, total)
        clearJob = scope.launch {
            var remaining = total
            while (remaining > 0) {
                delay(tickMillis)
                remaining--
                if (remaining > 0) {
                    statusMutableFlow.value = ClipboardClearStatus(label, remaining, total)
                }
            }
            clearIfHashMatches(hash)
        }
    }

    fun copyPublic(text: String, label: String) {
        if (text.isEmpty()) return
        clipboard?.copy(text)
    }

    fun clearPendingIfMatches() {
        clearJob?.cancel()
        clearJob = null
        val hash = activeSecretHash ?: return
        clearIfHashMatches(hash)
    }

    private fun clearIfHashMatches(expectedHash: String) {
        activeSecretHash = null
        statusMutableFlow.value = null
        val cb = clipboard ?: return
        val current = cb.text() ?: return
        if (sha256Hex(current) == expectedHash) {
            cb.clear()
        }
    }
}
