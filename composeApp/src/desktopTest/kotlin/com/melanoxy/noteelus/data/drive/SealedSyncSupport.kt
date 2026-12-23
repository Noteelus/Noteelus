package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRuleIn
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// What the tests of lot K5 share: two devices or more on one fake Drive, each with its vault, a
// container encrypted on one of them, and what Drive holds of it read back. Never a real service

internal const val CONTAINER_PASSWORD = "mot de passe"

internal fun SyncDevice.vaultHere() = checkNotNull(vault)

internal suspend fun SyncDevice.containerNamed(name: String): ContainerEntity = containers().single { it.name == name }

// The sync first, as K3's dialog asks it, then the encryption here. Its recovery key
internal suspend fun SyncDevice.encrypt(containerId: Long, password: String = CONTAINER_PASSWORD): RecoveryKey {
    synced()
    return assertIs<Encryption.Encrypted>(vaultHere().encrypt(containerId, password.toCharArray())).recoveryKey
}

internal suspend fun SyncDevice.unlock(containerId: Long, password: String = CONTAINER_PASSWORD) {
    assertEquals(VaultAnswer.Done, vaultHere().unlock(containerId, password.toCharArray()))
    // What waited for the key, settled as the app does at each unlock
    sync.settleNow(checkNotNull(database.sealedDao().container(containerId)).uuid)
}

internal suspend fun SyncDevice.lock(containerId: Long) = assertTrue(vaultHere().lock(containerId), "the lock was not made")

// The notes of an open container, opened: uuid to title and text
internal suspend fun SyncDevice.texts(containerId: Long): Map<String, Pair<String, String>> =
    checkNotNull(vaultHere().openedRowsOf(containerId)) { "the container is not open" }.second.associate { it.uuid to (it.title to it.content) }

// Their sealed bytes as Drive's files hold them: uuid to the .nnote text
internal suspend fun SyncDevice.sealedNotes(containerId: Long): Map<String, String> =
    database.sealedDao().notesOfContainer(containerId).filter { !it.waitsForSeal }
        .associate { it.uuid to sealedNoteFile(checkNotNull(it.sealedHead), checkNotNull(it.sealedBody)) }

internal suspend fun SyncDevice.noteIdOf(uuid: String): Long = checkNotNull(database.sealedDao().noteByUuid(uuid)).id

// A sealed note's text written as the owner types it: opened in the editor, the text replaced, saved
// Never into anything else: a note of the Corbeille does not open, and the keys would make a draft
internal suspend fun SyncDevice.type(noteId: Long, text: String) {
    session.openNote(noteId)
    assertEquals(noteId, session.editorStateFlow.value.noteId, "the note did not open")
    session.edit(session.editorStateFlow.value.bufferId) { it.copy(text = text) }
    session.flush()
}

// The uuids of the live notes of a container, kept aside ones apart
internal suspend fun SyncDevice.liveUuids(containerId: Long): List<String> =
    database.sealedDao().notesOfContainer(containerId).filter { it.deletedAt == null && !it.waitsForSeal }.map { it.uuid }.sorted()

internal suspend fun SyncDevice.newSealedNote(containerId: Long, title: String, text: String): Long =
    repository.createNote(NotePlace.Container(containerId), title, text, kotlin.uuid.Uuid.random().toString())

internal suspend fun SyncDevice.rowsBreakingTheRule() = rowsBreakingTheRuleIn(database)

// What the fake Drive holds, read as a stranger with the account would
internal fun FakeDrive.holds(text: String) = holding(text).isNotEmpty()

// The files that hold it, named for a failing test
// Every field the fake keeps, any other metadata it was sent, and every Base64 run of a content
// decoded (a sealed file is Base64: a field put there unsealed would hide in it)
internal fun FakeDrive.holding(text: String): List<String> = files.values.filter { file ->
    text in file.name || text in file.content || file.appProperties.any { (key, value) -> text in key || text in value } ||
        text in file.otherMetadata || inBase64(file.content, text) ||
        file.bytes?.let { String(it, Charsets.ISO_8859_1).contains(text) || it.decodeToString().contains(text) || inBase64(it.decodeToString(), text) } == true
}.map { "${it.id} ${it.name} ${it.appProperties} parents ${it.parents} trashed ${isTrashed(it)}" }

private val base64Run = Regex("[A-Za-z0-9+/_-]{12,}={0,2}")

private fun inBase64(content: String, text: String): Boolean = base64Run.findAll(content).any { run ->
    listOf(java.util.Base64.getDecoder(), java.util.Base64.getUrlDecoder()).any { decoder ->
        runCatching { decoder.decode(run.value.padEnd((run.value.length + 3) / 4 * 4, '=')).decodeToString() }.getOrNull()?.contains(text) == true
    }
}

internal fun FakeDrive.ofKind(kind: String) = files.values.filter { it.appProperties[DRIVE_KIND] == kind }

// The sealed notes on Drive: uuid to their .nnote text
internal fun FakeDrive.sealedNotes(): Map<String, String> =
    ofKind(DRIVE_KIND_SEALED_NOTE).associate { it.appProperties.getValue(DRIVE_UUID) to it.content }

// Every plain file in a folder of Drive, at any depth
internal fun FakeDrive.plainUnder(folderId: String): List<FakeDrive.File> = files.values.filter { folderId in it.parents }.flatMap { child ->
    val kind = child.appProperties[DRIVE_KIND]
    (if (kind == DRIVE_KIND_NOTE || kind == DRIVE_KIND_FOLDER) listOf(child) else emptyList()) + (if (child.isFolder) plainUnder(child.id) else emptyList())
}

// The ids the requests deleted for good, and those they changed
internal fun FakeDrive.deletedIds(): Set<String> = requests.filter { it.startsWith("DELETE ") }.map { it.substringAfterLast('/') }.toSet()

internal fun FakeDrive.patchedIds(): Set<String> = requests.filter { it.startsWith("PATCH ") }.map { it.substringAfterLast('/') }.toSet()

// No two files of one kind and uuid among the sealed ones: a cut never leaves a copy behind
internal fun FakeDrive.sealedDuplicates(): List<String> = files.values
    .filter { it.appProperties[DRIVE_KIND] in setOf(DRIVE_KIND_SEALED_CONTAINER, DRIVE_KIND_CONTAINER_KEY, DRIVE_KIND_SEALED_FOLDER, DRIVE_KIND_SEALED_NOTE) }
    .groupBy { it.appProperties[DRIVE_KIND] + "/" + it.appProperties[DRIVE_UUID] }
    .filter { it.value.size > 1 }.keys.toList()
