package com.melanoxy.noteelus.data.repository.noteRepository

import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace

// How the editor's session reads and writes the notes of encrypted containers (docs/design/
// encrypted-containers.md, §3 and §4). A sealed row read as stored has an empty title and text:
// opened as it is, the editor would show nothing and the first key typed would seal a body holding
// that key alone, over the real text. So every note the session opens or writes goes through here.
// The plain ones pass through untouched; the vault is the one implementation that seals
interface SealedNotes {

    // The note as the editor may hold it: a plain one as it is, a sealed one with the title, text
    // and dates of its head and body
    suspend fun opening(note: NoteEntity): NoteOpening = NoteOpening.Opened(note)

    // The notes of a place as the explorer lists them: a sealed one with its head opened and its
    // text not, which can never become the editor's text. Those of a locked container are left out
    suspend fun headsOf(notes: List<NoteEntity>): List<NoteEntity> = notes

    // The text of the open note written, sealed with its head for a sealed note. Plain: nothing
    // written here, the session writes it itself. Throws for a sealed note whose container is
    // locked: the text stays in the editor, never written in clear
    suspend fun writeText(noteId: Long, text: String, nowMillis: Long): Writing = Writing.Plain

    // A new note, sealed when its place is in an encrypted container
    suspend fun insert(note: NoteEntity): Insertion = Insertion.Plain

    // A place of a locked encrypted container: it never becomes the open place
    suspend fun isLocked(place: NotePlace): Boolean = false

    // A place inside a Keychain ("Trousseau") container: raw Markdown drafts/notes never land here
    suspend fun isKeychain(place: NotePlace): Boolean = false
}

// The session's own, for the notes of a device with no encrypted container (and the tests)
object PlainNotesOnly : SealedNotes

sealed interface NoteOpening {
    class Opened(val note: NoteEntity) : NoteOpening

    // Its container is locked, or locking: nothing of it opens
    data object Locked : NoteOpening

    // Its head or its body is damaged, or of a newer Noteelus: it never becomes the editor's text,
    // so that no key typed can seal over the only copy
    data object Unreadable : NoteOpening
}

sealed interface Writing {
    data object Plain : Writing
    data object Sealed : Writing
}

sealed interface Insertion {
    data object Plain : Insertion
    class Sealed(val id: Long) : Insertion
    data object Locked : Insertion
}

// A write that needs the key of a container that is locked: thrown rather than written in clear
class ContainerLockedException : IllegalStateException("the container is locked")
