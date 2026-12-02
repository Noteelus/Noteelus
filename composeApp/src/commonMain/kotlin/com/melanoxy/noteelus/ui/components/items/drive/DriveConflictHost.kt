package com.melanoxy.noteelus.ui.components.items.drive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.data.drive.DriveSync
import kotlinx.coroutines.launch

// The conflicts the owner put off with « Plus tard » or already answered, so that the dialog does
// not ask for the same note again. Réglages bring one back with reopen
class DriveConflictQueue {
    var putOff by mutableStateOf(setOf<String>())
        private set
    var preferApplyToAll by mutableStateOf(false)
        private set

    fun putOff(noteUuid: String) {
        putOff = putOff + noteUuid
    }

    fun putOffAll(noteUuids: Iterable<String>) {
        putOff = putOff + noteUuids
    }

    fun reopen(noteUuid: String) {
        preferApplyToAll = false
        putOff = putOff - noteUuid
    }

    fun reopenAll(noteUuids: Iterable<String>, applyToAll: Boolean = false) {
        preferApplyToAll = applyToAll
        putOff = putOff - noteUuids.toSet()
    }

    fun consumePreferApplyToAll() {
        preferApplyToAll = false
    }

    // A note settled and in conflict again later is a new question
    fun keepOnly(noteUuids: Set<String>) {
        if (!noteUuids.containsAll(putOff)) putOff = putOff intersect noteUuids
        if (noteUuids.size <= 1) preferApplyToAll = false
    }
}

val LocalDriveConflictQueue = compositionLocalOf { DriveConflictQueue() }

// Asks the conflicts one after the other, never two dialogs at once. Nothing is drawn without one
@Composable
fun DriveConflictHost(
    driveSync: DriveSync?,
    queue: DriveConflictQueue,
    suppressed: Boolean = false,
) {
    if (driveSync == null) return
    val conflicts by remember(driveSync) { driveSync.conflicts }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()

    LaunchedEffect(conflicts, suppressed) {
        if (!suppressed) queue.keepOnly(conflicts.map { it.noteUuid }.toSet())
    }

    if (suppressed) return

    // Those merged by hand are in the note already: the owner edits them, nothing to ask
    val pending = conflicts.filter { !it.mergingByHand && it.noteUuid !in queue.putOff }
    val next = pending.firstOrNull() ?: return
    DriveConflictDialog(
        conflict = next,
        onChoose = { choice ->
            queue.consumePreferApplyToAll()
            queue.putOff(next.noteUuid)
            scope.launch { driveSync.resolve(next, choice) }
        },
        onDismiss = {
            queue.consumePreferApplyToAll()
            queue.putOff(next.noteUuid)
        },
        conflictsCount = pending.size,
        initialApplyToAll = queue.preferApplyToAll,
        onChooseAll = { choice ->
            queue.consumePreferApplyToAll()
            queue.putOffAll(pending.map { it.noteUuid })
            scope.launch { driveSync.resolveAll(pending, choice) }
        },
        onDismissAll = {
            queue.consumePreferApplyToAll()
            queue.putOffAll(pending.map { it.noteUuid })
        },
    )
}

@Composable
fun ProvideDriveConflictQueue(queue: DriveConflictQueue, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDriveConflictQueue provides queue, content = content)
}
