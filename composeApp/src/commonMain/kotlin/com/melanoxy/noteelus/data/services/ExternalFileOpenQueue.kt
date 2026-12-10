package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Queues files opened from the OS so Noteelus imports them once unlocked and ready. */
class ExternalFileOpenQueue {

    private val pendingFilesMutable = MutableStateFlow<List<PlatformFile>>(emptyList())
    val pendingFiles: StateFlow<List<PlatformFile>> = pendingFilesMutable.asStateFlow()

    private val focusRequestsMutable = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val focusRequests: SharedFlow<Unit> = focusRequestsMutable.asSharedFlow()

    fun enqueue(files: List<PlatformFile>) {
        if (files.isEmpty()) return
        pendingFilesMutable.update { existing ->
            val seenPaths = existing.mapNotNullTo(HashSet()) { it.path }
            val added = files.filter { file ->
                val path = file.path
                path == null || seenPaths.add(path)
            }
            if (added.isEmpty()) existing else existing + added
        }
        requestFocus()
    }

    fun removeBatch(batch: List<PlatformFile>) {
        if (batch.isEmpty()) return
        val consumedPaths = batch.mapNotNullTo(HashSet()) { it.path }
        pendingFilesMutable.update { existing ->
            existing.filterNot { candidate ->
                batch.any { it === candidate } || (candidate.path != null && candidate.path in consumedPaths)
            }
        }
    }

    fun requestFocus() {
        focusRequestsMutable.tryEmit(Unit)
    }
}
