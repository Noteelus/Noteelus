package com.melanoxy.noteelus.ui.components.fileTree

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_menu_details
import noteelus.composeapp.generated.resources.explorer_menu_duplicate
import noteelus.composeapp.generated.resources.explorer_menu_icon
import noteelus.composeapp.generated.resources.explorer_menu_select
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_cut
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_paste
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.share_by_email
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// The menu of a note's row of the explorer (docs/design/menus.md): Renommer, Dupliquer | Copier,
// Couper, Coller | Supprimer, and Sélectionner before Supprimer when a finger opened it
class ExplorerNoteMenuTest {

    private val folder = FolderEntity(id = 10L, name = "Dossier")
    private val note = NoteEntity(id = 20L, folderId = 10L, title = "Note", content = "")
    private val element = NoteElement(id = 20L, name = "Note", folderEntity = folder, noteEntity = note)

    private fun entriesOf(withSelect: Boolean, onAction: (ActionBarAction) -> Unit = {}): List<NoteeMenuEntry> {
        var entries = emptyList<NoteeMenuEntry>()
        TestScene {
            entries = explorerMenuEntries(element, hasSomethingToPaste = true, onAction = onAction, onSelect = if (withSelect) ({}) else null)
        }.use { it.renderFrame() }
        return entries
    }

    private fun shape(entries: List<NoteeMenuEntry>) = entries.map { if (it is NoteeMenuEntry.Divider) "|" else (it as NoteeMenuEntry.Action).label }

    @Test
    fun aNotesRowOffersDupliquerRightAfterRenommerAndWhatDestroysLast() = runBlocking {
        val rename = getString(Res.string.explorer_tool_rename)
        val icon = getString(Res.string.explorer_menu_icon)
        val duplicate = getString(Res.string.explorer_menu_duplicate)
        val details = getString(Res.string.explorer_menu_details)
        val clipboard = listOf(Res.string.explorer_tool_copy, Res.string.explorer_tool_cut, Res.string.explorer_tool_paste).map { getString(it) }
        val email = getString(Res.string.share_by_email)
        val delete = getString(Res.string.explorer_tool_delete)

        assertEquals(listOf(rename, icon, duplicate, details, "|") + clipboard + listOf("|", email, "|", delete), shape(entriesOf(withSelect = false)))
        assertEquals(
            listOf(rename, icon, duplicate, details, "|") + clipboard + listOf("|", email, "|", getString(Res.string.explorer_menu_select), "|", delete),
            shape(entriesOf(withSelect = true)),
        )

        val entries = entriesOf(withSelect = false).filterIsInstance<NoteeMenuEntry.Action>()
        assertTrue(entries.last().isDestructive)
        assertFalse(entries.first { it.label == duplicate }.isDestructive)
        // Dupliquer and Copier, one under the other, are not told apart by their words alone
        assertEquals(ActionbarIconPack.Files, entries.first { it.label == clipboard[0] }.icon)
        assertNotEquals(ActionbarIconPack.Files, entries.first { it.label == duplicate }.icon)
    }

    // The row the menu was opened on is highlighted first, whatever was before: the copy's row
    // then takes the highlight from it
    @Test
    fun dupliquerActsOnTheRowTheMenuWasOpenedOn() = runBlocking {
        val asked = mutableListOf<ActionBarAction>()
        val duplicate = getString(Res.string.explorer_menu_duplicate)

        entriesOf(withSelect = false) { asked += it }.filterIsInstance<NoteeMenuEntry.Action>().first { it.label == duplicate }.onClick()

        assertEquals(listOf(ActionBarAction.ExplorerHighlightChanged(element), ActionBarAction.DuplicateNote(20L)), asked)
    }
}
