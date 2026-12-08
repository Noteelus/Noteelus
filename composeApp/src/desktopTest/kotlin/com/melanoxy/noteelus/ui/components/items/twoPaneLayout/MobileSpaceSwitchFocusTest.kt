@file:OptIn(androidx.compose.material.ExperimentalMaterialApi::class)

package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_space_switch
import noteelus.composeapp.generated.resources.drawer_button_close
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WAIT = 10_000L

// On mobile, switching Spaces inside the open drawer must never let the hidden pane behind it
// auto-focus a blank note or grab fallback focus and pop up the soft keyboard over the drawer.
class MobileSpaceSwitchFocusTest {

    private val app = EditorTestApp(defaultSpaceName = null)
    private val repository = app.noteRepository
    private val viewModel = app.sharedComponentViewModel
    private val deviceLocale = Locale.getDefault()
    private val sentToEditor = CopyOnWriteArrayList<String>()
    private lateinit var focusManager: FocusManager

    @BeforeTest
    fun setFrenchLocale() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(deviceLocale)
    }

    private fun described(text: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true }

    private fun labeled(text: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { item -> item.text == text } == true }

    private fun mobileScene(): TestScene = TestScene(width = 400, height = 720, density = 1f) {
        focusManager = LocalFocusManager.current
        CompositionLocalProvider(
            LocalAppConfiguration provides AppConfiguration(400.dp, 720.dp),
            LocalPaneIsTouch provides true,
            LocalIsSoftKeyboardOpen provides false,
        ) {
            NoteeTheme {
                MobileTwoPaneLayout(
                    modifier = Modifier.fillMaxSize(),
                    twoPaneLayoutUiState = viewModel.twoPaneLayoutUiState,
                    actionBarUiState = viewModel.actionBarUiState.copy(
                        explorerContent = { state -> ExplorerContent(state) }
                    ),
                    firstContent = {
                        EditorScreen(
                            editorUiState = app.editorViewModel.editorUiState,
                            onEditorTextFieldValueChange = { bufferId, value ->
                                sentToEditor += value.text
                                app.editorViewModel.onEditorTextFieldValueChange(bufferId, value)
                            },
                            onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        )
                    },
                    secondContent = {
                        CompositionScreen(
                            compositionUiState = app.compositionViewModel.compositionUiState,
                            isTouch = true,
                        )
                    },
                    actionBar = { state ->
                        ActionBar(modifier = Modifier, actionBarUiState = state)
                    },
                    adaptToSoftKeyboard = true,
                )
            }
        }
    }

    private suspend fun openMobileDrawer(scene: TestScene, closeLabel: String) {
        app.ui { viewModel.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked) }
        app.settle()
        scene.renderFrame()
        scene.clockMillis += 1_000
        app.waitUntil("mobile drawer is open and settled", WAIT) {
            scene.clockMillis += 16
            scene.renderFrame()
            val first = scene.fullBoundsOf(described(closeLabel))
            scene.clockMillis += 16
            scene.renderFrame()
            val second = scene.fullBoundsOf(described(closeLabel))
            first != null && first.left >= 0f && first.width > 0f && first == second
        }
    }

    private suspend fun waitForDrawerClosed(scene: TestScene, closeLabel: String) {
        app.settle()
        scene.renderFrame()
        scene.clockMillis += 1_000
        var lastBounds: androidx.compose.ui.geometry.Rect? = null
        var lastFullBounds: androidx.compose.ui.geometry.Rect? = null
        try {
            app.waitUntil("mobile drawer is fully closed", WAIT) {
                scene.clockMillis += 16
                scene.renderFrame()
                lastBounds = scene.boundsOf(described(closeLabel))
                lastFullBounds = scene.fullBoundsOf(described(closeLabel))
                lastFullBounds == null || lastFullBounds!!.right <= 0f
            }
        } catch (e: AssertionError) {
            throw AssertionError("${e.message} (lastBounds=$lastBounds, lastFullBounds=$lastFullBounds)", e)
        }
    }

    @Test
    fun switchingToAnEmptyOrBlankSpaceInOpenMobileDrawerDoesNotFocusAnyTextField() = runBlocking<Unit> {
        val s1 = repository.ensureDefaultSpace("Perso").id
        val f1 = repository.createFolder(FolderEntity(name = "Notes", spaceId = s1))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Note 1", "alpha", "u1")
        val s2 = repository.createSpace("Travail")
        val s3 = repository.createSpace("Vide")
        val f3 = repository.createFolder(FolderEntity(name = "Brouillons", spaceId = s3))
        val n3Empty = repository.createNote(NotePlace.Folder(f3), "Note vide", "", "u3")

        repository.selectSpace(s1, reopenLastNote = false)
        app.noteRepository.noteEditorSession.openNote(n1)
        app.ui { viewModel.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked) }
        assertEquals(1, viewModel.twoPaneLayoutUiState.paneIndexStateFlow.value)

        val closeLabel = getString(Res.string.drawer_button_close)
        val workSwitchLabel = getString(Res.string.a11y_space_switch, "Travail")
        val emptySwitchLabel = getString(Res.string.a11y_space_switch, "Vide")
        val persoSwitchLabel = getString(Res.string.a11y_space_switch, "Perso")

        mobileScene().use { scene ->
            app.waitUntil("Pretty view renders Note 1", WAIT) {
                scene.renderFrame()
                scene.texts.any { it.first == "alpha" }
            }
            assertNull(scene.focusedFieldSelection)

            openMobileDrawer(scene, closeLabel)
            app.waitUntil("Space pills render", WAIT) {
                scene.renderFrame()
                scene.boundsOf(described(workSwitchLabel)) != null
            }

            // Switch to Space 2 (no lastOpenNoteId -> opens blank buffer behind the drawer)
            scene.clickOn(described(workSwitchLabel))
            app.waitUntil("Space 2 becomes active", WAIT) {
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s2 &&
                    app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.noteId == null
            }
            app.settle()
            scene.renderFrame()
            assertNull(scene.focusedFieldSelection, "Switching to an empty Space opened a focused field behind the drawer")
            assertNull(scene.focusedBounds, "Switching to an empty Space took focus behind the drawer")

            // Switch to Space 3 whose lastOpenNoteId is an empty note
            repository.noteEditorSession.openNote(n3Empty)
            app.settle()
            scene.clickOn(described(persoSwitchLabel))
            app.waitUntil("Space 1 becomes active again", WAIT) {
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s1
            }
            scene.clickOn(described(emptySwitchLabel))
            app.waitUntil("Space 3 becomes active", WAIT) {
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s3
            }
            app.settle()
            scene.renderFrame()
            assertNull(scene.focusedFieldSelection, "Switching to a Space with a blank note opened a focused field")
            assertNull(scene.focusedBounds, "Switching to a Space with a blank note took focus")

            sentToEditor.clear()
            scene.typeText("x")
            app.settle()
            assertEquals(emptyList(), sentToEditor)
            assertEquals("", app.databaseText(n3Empty))
        }
    }

    @Test
    fun switchingToEmptySpaceThenTappingNonEmptyNoteClosesDrawerWithoutFocusing() = runBlocking<Unit> {
        val s1 = repository.ensureDefaultSpace("Perso").id
        val f1 = repository.createFolder(FolderEntity(name = "Dossier 1", spaceId = s1))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Note 1", "alpha", "u1")
        val s2 = repository.createSpace("Travail")
        val f2 = repository.createFolder(FolderEntity(name = "Dossier 2", spaceId = s2))
        repository.createNote(NotePlace.Folder(f2), "Note 2", "contenu beta", "u2")

        repository.selectSpace(s1, reopenLastNote = false)
        app.noteRepository.noteEditorSession.openNote(n1)
        app.ui { viewModel.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked) }

        val closeLabel = getString(Res.string.drawer_button_close)
        val workSwitchLabel = getString(Res.string.a11y_space_switch, "Travail")

        mobileScene().use { scene ->
            app.waitUntil("Pretty view renders alpha", WAIT) {
                scene.renderFrame()
                scene.texts.any { it.first == "alpha" }
            }

            openMobileDrawer(scene, closeLabel)
            app.waitUntil("Space 2 pill renders", WAIT) {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.boundsOf(described(workSwitchLabel)) != null
            }
            scene.clickOn(described(workSwitchLabel))
            app.waitUntil("Space 2 folder renders", WAIT) {
                scene.clockMillis += 16
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s2 && scene.boundsOf(labeled("Dossier 2")) != null
            }
            scene.clockMillis += 500
            app.settle()
            scene.renderFrame()
            assertNull(scene.focusedFieldSelection)

            scene.clickOn(labeled("Dossier 2"))
            app.waitUntil("Note 2 appears in Space 2", WAIT) {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.boundsOf(labeled("Note 2")) != null
            }
            scene.clickOn(labeled("Note 2"))

            waitForDrawerClosed(scene, closeLabel)
            app.waitUntil("Pretty view renders Note 2", WAIT) {
                scene.renderFrame()
                scene.texts.any { it.first == "contenu beta" }
            }
            app.settle()
            scene.renderFrame()
            assertNull(scene.focusedFieldSelection, "Tapping a non-empty note after switching Spaces must not focus")
            assertNull(scene.focusedBounds)
        }
    }

    @Test
    fun creatingNewBlankNoteFromOpenMobileDrawerClosesDrawerAndFocusesNewNote() = runBlocking<Unit> {
        val s1 = repository.ensureDefaultSpace("Perso").id
        val f1 = repository.createFolder(FolderEntity(name = "Dossier", spaceId = s1))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Note 1", "alpha", "u1")

        repository.selectSpace(s1, reopenLastNote = false)
        app.noteRepository.noteEditorSession.openNote(n1)
        app.ui { viewModel.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked) }

        val closeLabel = getString(Res.string.drawer_button_close)

        mobileScene().use { scene ->
            app.waitUntil("Pretty view renders alpha", WAIT) {
                scene.renderFrame()
                scene.texts.any { it.first == "alpha" }
            }

            openMobileDrawer(scene, closeLabel)
            app.ui { viewModel.onActionClick(ActionBarAction.CreateNewNote) }
            waitForDrawerClosed(scene, closeLabel)

            app.waitUntil("New blank note focuses its first paragraph once drawer closes", WAIT) {
                scene.renderFrame()
                scene.textFields.isNotEmpty() && scene.focusedFieldSelection != null
            }
            assertNotNull(scene.focusedFieldSelection)
            scene.typeText("Bonjour")
            app.waitForEditorText("Bonjour")
        }
    }

    @Test
    fun openingAndClosingDrawerOverSameAlreadyOpenedBlankNoteDoesNotReFocus() = runBlocking<Unit> {
        val s1 = repository.ensureDefaultSpace("Perso").id
        val f1 = repository.createFolder(FolderEntity(name = "Dossier", spaceId = s1))
        val blankNote = repository.createNote(NotePlace.Folder(f1), "Vide", "", "u1")

        repository.selectSpace(s1, reopenLastNote = false)
        app.noteRepository.noteEditorSession.openNote(blankNote)
        app.ui { viewModel.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked) }

        val closeLabel = getString(Res.string.drawer_button_close)

        mobileScene().use { scene ->
            app.waitUntil("Blank note opens and focuses first paragraph initially", WAIT) {
                scene.renderFrame()
                scene.textFields.isNotEmpty() && scene.focusedFieldSelection != null
            }

            // Dismiss focus manually (simulating keyboard close)
            app.ui { focusManager.clearFocus() }
            app.waitUntil("Focus clears", WAIT) {
                scene.renderFrame()
                scene.focusedFieldSelection == null
            }

            // Open drawer, then close it over the same blank note
            openMobileDrawer(scene, closeLabel)
            scene.clickOn(described(closeLabel))
            waitForDrawerClosed(scene, closeLabel)
            app.settle()
            scene.renderFrame()

            assertNull(scene.focusedFieldSelection, "Closing drawer over same blank note must not re-focus it")
            assertNull(scene.focusedBounds)
        }
    }
}
