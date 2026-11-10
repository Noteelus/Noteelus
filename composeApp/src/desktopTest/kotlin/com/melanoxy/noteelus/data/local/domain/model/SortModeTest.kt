package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

// The order the explorer shows in each mode, which a move freezes into the manual order
class SortModeTest {

    private fun folder(id: Long, name: String, position: Int = 0, created: Long = 0) =
        FolderEntity(id = id, name = name, position = position, creationInstant = Instant.fromEpochMilliseconds(created))

    private fun note(id: Long, title: String, position: Int = 0, created: Long = 0) =
        NoteEntity(id = id, folderId = 1, title = title, content = "", position = position, creationInstant = Instant.fromEpochMilliseconds(created))

    @Test
    fun manualFollowsThePositionsThenTheIds() {
        val folders = listOf(folder(1, "a", position = 2), folder(2, "b", position = 0), folder(3, "c", position = 0))

        assertEquals(listOf(2L, 3L, 1L), folders.inExplorerOrder(SortMode.Manual).map { it.id })
    }

    @Test
    fun nameIgnoresCaseAndAccents() {
        val names = listOf("zoo", "Été", "abri", "Zèbre", "Œuvre", "eau", "Ça")
        val notes = names.mapIndexed { index, title -> note(index + 1L, title) }

        assertEquals(
            listOf("abri", "Ça", "eau", "Été", "Œuvre", "Zèbre", "zoo"),
            notes.inExplorerOrder(SortMode.Name).map { it.title },
        )
    }

    // Twins keep the order they were created in, whatever order they come in
    @Test
    fun twinsKeepTheirCreationOrder() {
        val notes = listOf(note(3, "note"), note(1, "Note"), note(2, "nôte"))

        assertEquals(listOf(1L, 2L, 3L), notes.inExplorerOrder(SortMode.Name).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), notes.inExplorerOrder(SortMode.Date).map { it.id })
    }

    @Test
    fun dateShowsTheNewestCreatedFirst() {
        val folders = listOf(folder(1, "old", created = 1000), folder(2, "new", created = 3000), folder(3, "mid", created = 2000))

        assertEquals(listOf("new", "mid", "old"), folders.inExplorerOrder(SortMode.Date).map { it.name })
    }

    @Test
    fun aRowSwapsWithItsNeighbour() {
        val rows = listOf("a", "b", "c")

        assertEquals(listOf("b", "a", "c"), rows.withNeighbourSwapped(1, MoveDirection.Up))
        assertEquals(listOf("a", "c", "b"), rows.withNeighbourSwapped(1, MoveDirection.Down))
    }

    @Test
    fun nothingMovesPastTheEnds() {
        val rows = listOf("a", "b")

        assertEquals(null, rows.withNeighbourSwapped(0, MoveDirection.Up))
        assertEquals(null, rows.withNeighbourSwapped(1, MoveDirection.Down))
        assertEquals(null, rows.withNeighbourSwapped(-1, MoveDirection.Down)) // a row not in the list
    }
}
