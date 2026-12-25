package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.ContainerKey
import com.melanoxy.noteelus.core.crypto.PieceKind
import com.melanoxy.noteelus.core.crypto.PieceOpening
import com.melanoxy.noteelus.core.crypto.SealedNoteBytes
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL

// A note of an encrypted container opened in memory: its head and its body
data class OpenedNote(
    val title: String,
    val text: String,
    val created: Long,
    val edited: Long,
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    val icon: String? = null,
    val iconColor: String? = null,
)

data class OpenedFolder(val name: String, val created: Long, val edited: Long)

// What Google Drive's sealed pass may do with an open container's key (lot K5): open what Drive
// brought to compare it, and seal what came in clear for it (a plain edit made while the container
// turned sealed, an old app's re-creation). Never the key's bytes. Given by the vault only while the
// container is open; a lock that comes meanwhile wipes the key, and every call then throws
class OpenContainer internal constructor(private val cipher: ContainerCipher, private val key: ContainerKey) {

    val containerUuid: String get() = key.containerUuid

    // null when a piece does not open: damaged, or of a newer Noteelus
    fun openNote(uuid: String, head: ByteArray, body: ByteArray): OpenedNote? {
        val opened = open(PieceKind.NoteHead, uuid, head)?.let(::noteHeadOf) ?: return null
        val text = open(PieceKind.NoteBody, uuid, body)?.let(::textOf) ?: return null
        return OpenedNote(opened.title, text, opened.created, opened.edited, opened.mediaStorage, opened.icon, opened.iconColor)
    }

    fun openFolder(uuid: String, head: ByteArray): OpenedFolder? =
        open(PieceKind.FolderHead, uuid, head)?.let(::folderHeadOf)?.let { OpenedFolder(it.name, it.created, it.edited) }

    fun sealNote(uuid: String, note: OpenedNote): SealedNoteBytes = SealedNoteBytes(
        cipher.seal(key, PieceKind.NoteHead, uuid, NoteHead(note.title, note.created, note.edited, note.mediaStorage, note.icon, note.iconColor).bytes()),
        cipher.seal(key, PieceKind.NoteBody, uuid, note.text.encodeToByteArray()),
    )

    fun sealFolder(uuid: String, folder: OpenedFolder): ByteArray =
        cipher.seal(key, PieceKind.FolderHead, uuid, FolderHead(folder.name, folder.created, folder.edited).bytes())

    fun sealAuxiliary(id: String, plaintext: ByteArray): ByteArray =
        cipher.seal(key, PieceKind.NoteBody, id, plaintext)

    fun openAuxiliary(id: String, ciphertext: ByteArray): ByteArray? =
        open(PieceKind.NoteBody, id, ciphertext)

    private fun open(kind: PieceKind, uuid: String, sealed: ByteArray): ByteArray? =
        (cipher.open(key, kind, uuid, sealed) as? PieceOpening.Opened)?.bytes

    override fun toString() = "OpenContainer($containerUuid)"
}
