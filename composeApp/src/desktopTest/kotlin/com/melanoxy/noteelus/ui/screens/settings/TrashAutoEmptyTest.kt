package com.melanoxy.noteelus.ui.screens.settings

import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

// Réglages' switch: the notes in the Corbeille for more than 30 days go for good, as soon as it is
// on and at each launch; the others stay
class TrashAutoEmptyTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private suspend fun trashTitles() = app.noteRepository.getTrashFlow().first().map { it.title }.sorted()

    @Test
    fun turningTheSwitchOnDeletesOnlyTheNotesOlderThan30Days() = runBlocking {
        val (folder, _) = app.folder("Folder", "Live" to "1")
        val now = Clock.System.now()
        app.database.noteDao().insertLast(NoteEntity(folderId = folder.id, title = "31 days", content = "", deletedAt = now - 31.days))
        app.database.noteDao().insertLast(NoteEntity(folderId = folder.id, title = "29 days", content = "", deletedAt = now - 29.days))
        app.settle()
        assertEquals(listOf("29 days", "31 days"), trashTitles(), "off, nothing goes")

        app.userPreferencesRepository.setTrashAutoEmpty(true)

        app.waitUntil("the note of 31 days is gone") { trashTitles() == listOf("29 days") }
        assertEquals(listOf("Live"), app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().map { it.title })
    }
}
