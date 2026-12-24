package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingPdfPageJump(
    val noteId: Long,
    val storedName: String,
    val pageIndexZeroBased: Int,
)

/**
 * Lightweight bridge allowing DeepSearch (`⌘P` / Explorer) to request opening a specific PDF
 * attachment directly at its matching page once the target note's composition entries mount.
 */
object PendingPdfJumpBridge {
    private val _pending = MutableStateFlow<PendingPdfPageJump?>(null)
    val pending: StateFlow<PendingPdfPageJump?> = _pending.asStateFlow()

    fun request(noteId: Long, storedName: String, pageNumberOneBased: Int) {
        _pending.value = PendingPdfPageJump(
            noteId = noteId,
            storedName = storedName,
            pageIndexZeroBased = (pageNumberOneBased - 1).coerceAtLeast(0),
        )
    }

    fun consume(target: PendingPdfPageJump) {
        if (_pending.value == target) {
            _pending.value = null
        }
    }

    fun clear() {
        _pending.value = null
    }
}
