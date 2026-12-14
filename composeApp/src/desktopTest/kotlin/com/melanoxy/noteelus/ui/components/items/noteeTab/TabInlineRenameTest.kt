package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_field_empty
import org.koin.mp.KoinPlatform
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TabInlineRenameTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private lateinit var notes: List<NoteEntity>

    private suspend fun setupThreeNotes() {
        val (_, made) = app.folder("Dossier", "Un" to "texte un", "Deux" to "texte deux", "Trois" to "texte trois")
        notes = made
        app.noteRepository.noteEditorSession.openNote(made.first { it.title == "Un" }.id)
        app.settle()
    }

    private fun note(title: String) = notes.first { it.title == title }
    private val openNoteId get() = app.noteRepository.noteEditorSession.editorStateFlow.value.noteId

    private fun isText(words: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == words } == true
    }

    private val inlineRenameFieldMatcher: (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.TestTag) == "tab_note_rename_field"
    }

    private suspend fun TestScene.tabBounds(title: String) = run {
        app.waitUntil("tab '$title' is shown") { boundsOf(isText(title)) != null }
        boundsOf(isText(title))!!
    }

    private fun scene() = TestScene {
        NoteeTheme {
            NoteeTabContent(
                noteeTabUiState = app.tabs,
                withDriveWarning = false,
                onTabMenuAction = { noteId, action -> app.sharedComponentViewModel.onActionClick(action.forNote(noteId)) },
            )
        }
    }

    @Test
    fun doubleClickSelectedTabStartsInlineRenameAndEnterSaves() = runBlocking {
        setupThreeNotes()
        val un = note("Un")
        scene().use { scene ->
            val bounds = scene.tabBounds("Un")
            scene.doubleClickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("tab inline rename field opens with pre-selected title") {
                scene.boundsOf(inlineRenameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "Un".length)
            }

            scene.typeText("Premier")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Premier" }
            scene.pressKey(Key.Enter)

            app.waitUntil("tab inline rename closes and persists new title") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    app.liveNotes().first { it.id == un.id }.title == "Premier"
            }
            app.noteRepository.noteEditorSession.flush()
            assertEquals("texte un", app.databaseText(un.id))
        }
    }

    @Test
    fun doubleClickUnselectedTabSelectsItAndOpensInlineRename() = runBlocking {
        setupThreeNotes()
        val deux = note("Deux")
        scene().use { scene ->
            val bounds = scene.tabBounds("Deux")
            scene.doubleClickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("tab is selected and inline rename opens") {
                openNoteId == deux.id &&
                    scene.boundsOf(inlineRenameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "Deux".length)
            }

            scene.typeText("Second")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Second" }
            scene.pressKey(Key.Enter)

            app.waitUntil("tab inline rename saves unselected tab's note") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    app.liveNotes().first { it.id == deux.id }.title == "Second"
            }
            assertEquals(deux.id, openNoteId)
        }
    }

    @Test
    fun escapeCancelsTabInlineRenameWithoutSaving() = runBlocking {
        setupThreeNotes()
        val un = note("Un")
        scene().use { scene ->
            val bounds = scene.tabBounds("Un")
            scene.doubleClickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("inline rename field opens") { scene.boundsOf(inlineRenameFieldMatcher) != null }

            scene.typeText("Brouillon")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Brouillon" }
            scene.pressKey(Key.Escape)

            app.waitUntil("inline rename closes") { scene.boundsOf(inlineRenameFieldMatcher) == null }
            app.settle()
            assertEquals("Un", app.liveNotes().first { it.id == un.id }.title)
        }
    }

    @Test
    fun clickingAnotherTabCommitsDraftAndSwitchesTabs() = runBlocking {
        setupThreeNotes()
        val un = note("Un")
        val trois = note("Trois")
        scene().use { scene ->
            val unBounds = scene.tabBounds("Un")

            scene.doubleClickAt(unBounds.center.x, unBounds.center.y)
            app.waitUntil("inline rename opens on Un") { scene.boundsOf(inlineRenameFieldMatcher) != null }

            scene.typeText("Un renommé")
            app.waitUntil("draft updated") { scene.focusedFieldStyledText?.text == "Un renommé" }

            val troisBounds = scene.tabBounds("Trois")
            scene.clickAt(troisBounds.center.x, troisBounds.center.y)

            app.waitUntil("clicking another tab commits rename and switches to Trois") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    openNoteId == trois.id &&
                    app.liveNotes().first { it.id == un.id }.title == "Un renommé"
            }
        }
    }

    @Test
    fun enterWithBlankTextShowsEmptyFieldSnackbarAndKeepsTitle() = runBlocking {
        setupThreeNotes()
        val un = note("Un")
        scene().use { scene ->
            val bounds = scene.tabBounds("Un")
            scene.doubleClickAt(bounds.center.x, bounds.center.y)
            app.waitUntil("inline rename opens") { scene.boundsOf(inlineRenameFieldMatcher) != null }

            scene.typeText("   ")
            app.waitUntil("draft replaced with spaces") { scene.focusedFieldStyledText?.text == "   " }
            scene.pressKey(Key.Enter)

            app.waitUntil("empty field snackbar triggered and field closes") {
                scene.boundsOf(inlineRenameFieldMatcher) == null &&
                    app.noteeManager.snackbars.any {
                        it is NativeText.ResourceText && it.resourceId == Res.string.snackbar_field_empty
                    }
            }
            assertEquals("Un", app.liveNotes().first { it.id == un.id }.title)
        }
    }

    @Test
    fun doubleClickReadOnlyTabDoesNotOpenInlineRename() = runBlocking {
        var renameCalled = false
        val readOnlyUiState = NoteeTabUiState(
            tabListStateFlow = MutableStateFlow(
                listOf(
                    NoteTabStateItem(
                        index = 0,
                        noteId = 99L,
                        title = "Lecture seule",
                        selected = true,
                        isReadOnly = true,
                    ),
                ),
            ),
            onTabClick = {},
            onAdditionalTabAction = {},
            onRenameTab = { _, _, _ -> renameCalled = true },
        )
        TestScene {
            NoteeTheme {
                NoteeTabContent(
                    noteeTabUiState = readOnlyUiState,
                    withDriveWarning = false,
                )
            }
        }.use { scene ->
            val bounds = scene.tabBounds("Lecture seule")
            scene.doubleClickAt(bounds.center.x, bounds.center.y)
            app.settle()
            assertNull(scene.boundsOf(inlineRenameFieldMatcher))
            assertTrue(!renameCalled)
        }
        // Keep Koin clean via EditorTestApp tearDown
        assertTrue(KoinPlatform.getKoinOrNull() != null)
    }
}
