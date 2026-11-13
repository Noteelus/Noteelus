package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.LinkAnnotation
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.fileTree.folderKey
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabMenuAction
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.components.items.noteeTab.forNote
import com.melanoxy.noteelus.ui.components.items.noteeTab.noteTabMenuEntries
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_copy_suffix
import noteelus.composeapp.generated.resources.explorer_menu_duplicate
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_cut
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_paste
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.tab_menu_add_favourite
import noteelus.composeapp.generated.resources.tab_menu_duplicate
import noteelus.composeapp.generated.resources.tab_menu_remove_favourite
import noteelus.composeapp.generated.resources.tab_menu_reveal
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChallengerM1UiStressTest {

    private val app = EditorTestApp()

    @AfterTest
    fun tearDown() = app.close()

    private val rename = runBlocking { getString(Res.string.explorer_tool_rename) }
    private val addFavourite = runBlocking { getString(Res.string.tab_menu_add_favourite) }
    private val removeFavourite = runBlocking { getString(Res.string.tab_menu_remove_favourite) }
    private val reveal = runBlocking { getString(Res.string.tab_menu_reveal) }
    private val duplicateTab = runBlocking { getString(Res.string.tab_menu_duplicate) }
    private val duplicateExplorer = runBlocking { getString(Res.string.explorer_menu_duplicate) }
    private val delete = runBlocking { getString(Res.string.explorer_tool_delete) }
    private val copy = runBlocking { getString(Res.string.explorer_tool_copy) }
    private val cut = runBlocking { getString(Res.string.explorer_tool_cut) }
    private val paste = runBlocking { getString(Res.string.explorer_tool_paste) }

    // -------------------------------------------------------------------------
    // 1. TAB MENU STRUCTURE & METADATA VERIFICATION
    // -------------------------------------------------------------------------

    @Test
    fun tabMenuEntriesOrderingAndIconsForUnfavouritedNote() = runBlocking {
        val tab = NoteTabStateItem(index = 0, noteId = 42L, title = "Test Note", selected = true, isFavorite = false)
        var dispatchedAction: NoteTabMenuAction? = null
        val entries = mutableListOf<NoteeMenuEntry>()

        TestScene {
            entries.clear()
            entries.addAll(noteTabMenuEntries(tab) { dispatchedAction = it })
        }.use {
            // Must have 6 entries: 4 actions, 1 divider, 1 destructive action
            assertEquals(6, entries.size)

            val actions = entries.filterIsInstance<NoteeMenuEntry.Action>()
            assertEquals(5, actions.size)

            // 1. Rename
            assertEquals(rename, actions[0].label)
            assertEquals(ActionbarIconPack.Pencil, actions[0].icon)
            assertFalse(actions[0].isDestructive)

            // 2. Add Favourite
            assertEquals(addFavourite, actions[1].label)
            assertEquals(ActionbarIconPack.Bookmark, actions[1].icon)
            assertFalse(actions[1].isDestructive)

            // 3. Reveal
            assertEquals(reveal, actions[2].label)
            assertEquals(ActionbarIconPack.FolderSearch, actions[2].icon)
            assertFalse(actions[2].isDestructive)

            // 4. Duplicate
            assertEquals(duplicateTab, actions[3].label)
            assertEquals(ActionbarIconPack.Files, actions[3].icon)
            assertFalse(actions[3].isDestructive)

            // Divider at index 4
            assertTrue(entries[4] is NoteeMenuEntry.Divider)

            // 5. Delete
            assertEquals(delete, actions[4].label)
            assertEquals(ActionbarIconPack.Trash, actions[4].icon)
            assertTrue(actions[4].isDestructive)

            // Test dispatch triggers
            actions[3].onClick()
            assertEquals(NoteTabMenuAction.Duplicate, dispatchedAction)
        }
    }

    @Test
    fun tabMenuEntriesOrderingAndIconsForFavouritedNote() = runBlocking {
        val tab = NoteTabStateItem(index = 0, noteId = 42L, title = "Fav Note", selected = true, isFavorite = true)
        var dispatchedAction: NoteTabMenuAction? = null
        val entries = mutableListOf<NoteeMenuEntry>()

        TestScene {
            entries.clear()
            entries.addAll(noteTabMenuEntries(tab) { dispatchedAction = it })
        }.use {
            val actions = entries.filterIsInstance<NoteeMenuEntry.Action>()
            assertEquals(5, actions.size)

            // Second entry must be removeFavourite with BookmarkFilled icon
            assertEquals(removeFavourite, actions[1].label)
            assertEquals(ActionbarIconPack.BookmarkFilled, actions[1].icon)

            // Ordering is still strictly [rename, removeFavourite, reveal, duplicate, delete]
            assertEquals(listOf(rename, removeFavourite, reveal, duplicateTab, delete), actions.map { it.label })
        }
    }

    // -------------------------------------------------------------------------
    // 2. EXPLORER MENU STRUCTURE & METADATA FOR NOTE ELEMENT
    // -------------------------------------------------------------------------

    @Test
    fun explorerMenuEntriesOrderingAndActionsForNoteElement() = runBlocking {
        val folder = FolderEntity(id = 10L, name = "F", containerId = null, position = 0)
        val note = NoteEntity(id = 20L, folderId = 10L, containerId = null, title = "N", content = "", position = 0)
        val element = NoteElement(id = 20L, name = "N", folderEntity = folder, noteEntity = note)

        val actionsDispatched = mutableListOf<ActionBarAction>()
        val entries = mutableListOf<NoteeMenuEntry>()

        TestScene {
            entries.clear()
            entries.addAll(explorerMenuEntries(
                element = element,
                hasSomethingToPaste = true,
                onAction = { actionsDispatched.add(it) },
                onSelect = null,
            ))
        }.use {
            val actionEntries = entries.filterIsInstance<NoteeMenuEntry.Action>()
            val labels = actionEntries.map { it.label }

            // Expected order for NoteElement:
            // rename, duplicate, copy, cut, paste, delete
            assertEquals(listOf(rename, duplicateExplorer, copy, cut, paste, delete), labels)

            // Verify duplicate action properties
            val duplicateEntry = actionEntries.first { it.label == duplicateExplorer }
            assertEquals(ActionbarIconPack.Files, duplicateEntry.icon)
            assertFalse(duplicateEntry.isDestructive)

            // When clicked, should emit highlight change followed by DuplicateNote
            duplicateEntry.onClick()
            assertEquals(listOf(
                ActionBarAction.ExplorerHighlightChanged(element),
                ActionBarAction.DuplicateNote(element.id),
            ), actionsDispatched)
        }
    }

    // -------------------------------------------------------------------------
    // 3. THEME ADAPTATION STRESS TEST FOR COMPOSITION ATTACHMENT FALLBACK LINKS
    // -------------------------------------------------------------------------

    @Test
    fun attachmentFallbackLinksAdaptToAllDarkThemesAndReturnToLight() = runBlocking {
        // Create note with a web image fallback link
        val (_, notes) = app.folder("Dossier", "NoteWeb" to "![photo chat](https://example.com/chat.jpg)")
        val noteId = notes.single().id
        app.noteRepository.noteEditorSession.openNote(noteId)

        fun currentFallbackLinkColor() = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Text>().firstOrNull()
            ?.text?.getLinkAnnotations(0, Int.MAX_VALUE)?.firstOrNull()
            ?.let { (it.item as LinkAnnotation.Url).styles?.style?.color }

        // 1. Initial Light Theme
        app.waitUntil("laid out in light theme") { currentFallbackLinkColor() == SteelBlueColor }
        assertEquals(SteelBlueColor, currentFallbackLinkColor(), "Light theme must use SteelBlueColor")

        // 2. Switch to Dark Graphite
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        val graphiteExpected = darkNoteeColors(DarkBackground.Graphite).link
        app.waitUntil("color updates to Dark Graphite") { currentFallbackLinkColor() == graphiteExpected }
        assertEquals(graphiteExpected, currentFallbackLinkColor())

        // 3. Switch to Dark Ink
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Ink))
        val inkExpected = darkNoteeColors(DarkBackground.Ink).link
        app.waitUntil("color updates to Dark Ink") { currentFallbackLinkColor() == inkExpected }
        assertEquals(inkExpected, currentFallbackLinkColor())

        // 4. Switch to Dark Moka
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Moka))
        val mokaExpected = darkNoteeColors(DarkBackground.Moka).link
        app.waitUntil("color updates to Dark Moka") { currentFallbackLinkColor() == mokaExpected }
        assertEquals(mokaExpected, currentFallbackLinkColor())

        // 5. Switch back to Light Theme
        app.appearanceState.publish(lightNoteeColors())
        app.waitUntil("reverts back to Light SteelBlueColor") { currentFallbackLinkColor() == SteelBlueColor }
        assertEquals(SteelBlueColor, currentFallbackLinkColor())
    }

    @Test
    fun attachmentFallbackLinksWithEmptyAltUseDestAndKeepThemeColor() = runBlocking {
        val (_, notes) = app.folder("Dossier", "NoteNoAlt" to "![](https://images.org/sunset.png)")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)

        fun textItem() = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Text>().firstOrNull()

        app.waitUntil("text item rendered") { textItem() != null }
        val item = textItem()!!
        assertEquals("https://images.org/sunset.png", item.text.text)

        val linkColor = (item.text.getLinkAnnotations(0, Int.MAX_VALUE).first().item as LinkAnnotation.Url).styles?.style?.color
        assertEquals(SteelBlueColor, linkColor)

        // Switch to Dark
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        app.waitUntil("dark color applied to empty alt link") {
            (textItem()?.text?.getLinkAnnotations(0, Int.MAX_VALUE)?.firstOrNull()?.item as? LinkAnnotation.Url)?.styles?.style?.color == darkNoteeColors(DarkBackground.Graphite).link
        }
    }

    // -------------------------------------------------------------------------
    // 4. TAB ACTIONS REGRESSION SUITE (Rename, Reveal, Delete, Favourite, Duplicate)
    // -------------------------------------------------------------------------

    private fun isText(words: String) = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == words } == true }

    private suspend fun TestScene.tabBounds(title: String) = run {
        app.waitUntil("tab bounds for $title") { boundsOf(isText(title)) != null }
        boundsOf(isText(title))!!
    }

    private suspend fun TestScene.openTabMenu(title: String) {
        val tab = tabBounds(title)
        rightClickAt(tab.center.x, tab.center.y)
        app.waitUntil("menu for $title is open") { popupTexts.isNotEmpty() }
        repeat(3) { renderFrame(); clockMillis += 2_000 }
        renderFrame()
    }

    private suspend fun TestScene.selectMenuEntry(entry: String) {
        app.waitUntil("$entry is in popup") { popupTexts.any { it.first == entry } }
        clickOn(isText(entry))
        app.waitUntil("menu closed") { renderFrame(); clockMillis += 1_000; popupTexts.isEmpty() }
    }

    @Test
    fun tabMenuRightClickAndLongPressInteractionStress() = runBlocking {
        val (folder, notes) = app.folder("Folder", "A" to "content A", "B" to "content B", "C" to "content C")
        app.noteRepository.noteEditorSession.openNote(notes[2].id) // C is open
        app.settle()

        val scene = TestScene {
            NoteeTheme {
                NoteeTabContent(
                    noteeTabUiState = app.tabs,
                    withDriveWarning = false,
                    onTabMenuAction = { noteId, action -> app.sharedComponentViewModel.onActionClick(action.forNote(noteId)) },
                )
            }
        }

        scene.use { s ->
            // Stress 1: Right-click on unselected tab 'A' -> open note remains 'C'
            s.openTabMenu("A")
            assertEquals(listOf(rename, addFavourite, reveal, duplicateTab, delete), s.popupTexts.map { it.first })
            assertEquals(notes[2].id, app.noteRepository.noteEditorSession.editorStateFlow.value.noteId)

            // Close with Escape
            s.pressKey(Key.Escape)
            app.waitUntil("menu dismissed") { s.renderFrame(); s.clockMillis += 1_000; s.popupTexts.isEmpty() }

            // Stress 2: Long press on tab 'B' -> opens menu, does NOT select tab 'B'
            val tabB = s.tabBounds("B")
            s.touch(listOf(Offset(tabB.center.x, tabB.center.y)), isLongPress = true)
            app.waitUntil("long press opened menu") { s.renderFrame(); s.popupTexts.any { it.first == rename } }
            assertEquals(notes[2].id, app.noteRepository.noteEditorSession.editorStateFlow.value.noteId, "open note must remain C")

            // Stress 3: Choose Duplicate from the open menu on 'B'
            val copySuffix = getString(Res.string.explorer_copy_suffix)
            val expectedCopyTitle = "B $copySuffix"
            s.selectMenuEntry(duplicateTab)

            // Duplication must occur and automatically open the new copy
            app.waitUntil("duplicated note exists") {
                app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first().any { it.title == expectedCopyTitle }
            }
            val copyEntity = app.noteDao.getNotesAssociatedWithAFolderFlow(folder.id).first().first { it.title == expectedCopyTitle }
            app.waitUntil("copy is open") { app.noteRepository.noteEditorSession.editorStateFlow.value.noteId == copyEntity.id }
            assertEquals("content B", copyEntity.content)
            assertEquals(false, copyEntity.isFavorite)
        }
    }
}
