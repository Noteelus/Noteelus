@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus.app.mainScreen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.feature.pane.LocalWindowTitleBarHostsMaximizedNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeaderController
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.shell.window.MacTitleBar
import com.melanoxy.noteelus.feature.shell.window.MacTitleBarHeight
import com.melanoxy.noteelus.feature.shell.window.TitleBarExitFullScreenPretty
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.database.entities.userPreferences.keptDesktopLayout
import com.melanoxy.noteelus.core.database.entities.userPreferences.keptLayoutMode
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.DEFAULT_SPLIT_POSITION
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.data.notes.services.restoreLayoutFrom
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_delete
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_note
import com.melanoxy.noteelus.core.resources.lock_padlock
import com.melanoxy.noteelus.core.resources.lock_title
import com.melanoxy.noteelus.core.resources.pane_header_switch_note
import com.melanoxy.noteelus.core.resources.tab_bar_collapse_editor
import com.melanoxy.noteelus.core.resources.tab_bar_next_note
import com.melanoxy.noteelus.core.resources.tab_bar_previous_note
import com.melanoxy.noteelus.core.resources.top_bar_search_a11y
import com.melanoxy.noteelus.core.resources.two_pane_unfold_composition
import com.melanoxy.noteelus.core.resources.two_pane_unfold_editor
import com.melanoxy.noteelus.core.resources.window_control_button_collapse_composition_screen
import com.melanoxy.noteelus.core.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The desktop's three layouts: Minimal (the editor alone), Avancé (the explorer's bar, the editor and
// the pane), Rendu (the pane alone). The window opens in the one it was left in, with its split and
// its explorer, each change kept at once; a new installation opens on the pane alone. Each one is
// reached from each other by the controls the app always had, and no control was added (the owner,
// 12 November: « ne touche à rien, il y a déjà des touches pour alterner les modes »).
// LayoutKeptAcrossLaunchesTest closes and opens the real app
class LayoutModesTest {

    private var app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private val note = "# Courses\n\nalpha text\n\nbeta text"
    private val mode get() = app.noteeManager.layoutModeStateFlow.value

    private suspend fun keptMode() = app.userPreferencesRepository.userPreferencesFlow.first().keptLayoutMode
    private suspend fun keptLayout() = app.userPreferencesRepository.userPreferencesFlow.first().keptDesktopLayout

    private fun launch(
        width: Int,
        windowTitleBarHostsMaximizedNoteHeader: Boolean = false,
    ): TestScene = TestScene(width, 700) {
        CompositionLocalProvider(LocalWindowTitleBarHostsMaximizedNoteHeader provides windowTitleBarHostsMaximizedNoteHeader) {
            App(AppConfiguration(800.dp, 600.dp))
        }
    }.also { screen = it }

    // A note open, so that the editor and the pane both show it. Wide enough for the explorer's
    // panel beside a split that can still move
    private suspend fun launchOnTheNote(width: Int = 800): TestScene {
        val (folder, notes) = app.folder("Folder", "One" to note)
        val scene = launch(width)
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the note is open") { app.editorText == note }
        return scene
    }

    private fun withDescription(description: String): (SemanticsNode) -> Boolean = {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text == description } == true
    }

    private fun TestScene.has(matches: (SemanticsNode) -> Boolean) = boundsOf(matches) != null
    private fun TestScene.showsTheEditor() = has { it.config.getOrNull(SemanticsProperties.EditableText)?.text == note }
    private fun TestScene.showsThePane() = has { it.config.getOrNull(SemanticsProperties.Text)?.any { shown -> shown.text == "alpha text" } == true }
    private suspend fun TestScene.showsTheFoldLight() = has(withDescription(getString(Res.string.window_control_button_collapse_composition_screen)))
    private fun TestScene.showsTheExplorer() = has { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Noteelus" } == true }
    // The explorer's bar and the split's handle, which Minimal takes away
    private fun TestScene.showsTheSplit() = has(splitterHandle)

    // What each mode shows of the note: the editor alone, the editor and the pane, the pane alone.
    // Minimal keeps the pane composed at no width, as it always did
    private suspend fun TestScene.waitForTheScreenOf(mode: LayoutMode) = app.waitUntil("the screen of $mode") {
        when (mode) {
            LayoutMode.Minimal -> showsTheEditor() && !showsTheSplit()
            LayoutMode.Advanced -> showsTheEditor() && showsThePane() && showsTheFoldLight() && showsTheSplit()
            LayoutMode.Rendered -> !showsTheEditor() && showsThePane() && !showsTheFoldLight() && !showsTheSplit()
        }
    }

    private suspend fun showTheAnimationsToTheEnd() {
        app.settle()
        screen!!.clockMillis += 5_000
        app.settle()
    }

    private suspend fun keep(mode: LayoutMode, layout: DesktopLayout = DesktopLayout()) {
        app.userPreferencesRepository.setLayout(mode, layout)
    }

    // ---- OPENING IN THE MODE KEPT ----

    private fun opensAsKept(kept: LayoutMode) = runBlocking {
        keep(kept)
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(kept)
        assertEquals(kept, mode)
    }

    @Test
    fun minimalOpensAsItWasLeft() = opensAsKept(LayoutMode.Minimal)

    @Test
    fun avanceOpensAsItWasLeft() = opensAsKept(LayoutMode.Advanced)

    @Test
    fun thePaneAloneOpensAsItWasLeft() = opensAsKept(LayoutMode.Rendered)

    // No row yet, as at the first launch of a new installation: the pane alone
    @Test
    fun withNothingKeptTheAppOpensOnThePaneAlone() = runBlocking {
        app.database.useWriterConnection { connection -> connection.usePrepared("DELETE FROM userPreferences") { it.step() } }
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        assertEquals(LayoutMode.Rendered, mode)
    }

    // ---- KEPT AT ONCE ----

    @Test
    fun aChangeOfModeIsKeptAtOnce() = runBlocking {
        launchOnTheNote().waitForTheScreenOf(LayoutMode.Advanced)

        for (next in listOf(LayoutMode.Minimal, LayoutMode.Rendered, LayoutMode.Advanced)) {
            app.ui { app.noteeManager.setLayoutMode(next) }
            app.waitUntil("$next is kept", 1_000) { keptMode() == next }
        }
    }

    // The split dragged is kept as it changes, while the explorer's left panel is never saved and
    // always starts collapsed on a new launch
    @Test
    fun theExplorerAndTheSplitAreKeptAndComeBack() = runBlocking {
        val scene = launchOnTheNote(width = wideScene)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()

        scene.clickOn(withDescription("Ouvrir ou fermer l'explorateur"))
        app.waitUntil("the explorer's panel opens", 1_000) { app.noteeManager.isExplorerOpenStateFlow.value }
        showTheAnimationsToTheEnd()
        assertTrue(scene.showsTheExplorer())
        assertFalse(keptLayout().isExplorerOpen, "the explorer's panel state must never be saved")

        val handle = checkNotNull(scene.boundsOf(splitterHandle)) { "no handle" }
        scene.drag(handle.center.x, handle.center.y, handle.center.x - 60f, handle.center.y)
        app.waitUntil("the split is kept", 1_000) { abs(keptLayout().splitPosition - DEFAULT_SPLIT_POSITION) > 0.05f }
        assertEquals(app.noteeManager.splitPositionStateFlow.value, keptLayout().splitPosition, 0.001f)
        assertFalse(keptLayout().isExplorerOpen, "the explorer's panel state must never be saved")

        // A launch on that: the panel starts collapsed, the bar is where it was left
        val kept = keptLayout()
        screen!!.close().also { screen = null }
        app.close()
        app = EditorTestApp()
        keep(LayoutMode.Advanced, kept.copy(splitPosition = 0.35f, isExplorerOpen = true))
        val again = launchOnTheNote(width = wideScene)
        again.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()
        assertFalse(again.showsTheExplorer(), "the explorer's panel must always start collapsed when the app opens")
        assertEquals(0.35f, splitShownBy(again), 0.03f, "the split did not come back where it was left")
    }

    @Test
    fun collapsingTheEditorLetsThePaneTakeItsPlaceAndUnfoldsBack() = runBlocking {
        val scene = launchOnTheNote(width = wideScene)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()

        scene.clickOn(withDescription("Ouvrir ou fermer l'explorateur"))
        app.waitUntil("explorer opens", 1_000) { app.noteeManager.isExplorerOpenStateFlow.value }
        showTheAnimationsToTheEnd()
        assertTrue(scene.showsTheExplorer())

        val collapseEditor = getString(Res.string.tab_bar_collapse_editor)
        val unfoldEditor = getString(Res.string.two_pane_unfold_editor)
        val collapsePane = getString(Res.string.window_control_button_collapse_composition_screen)

        // Clicking `<` in Pretty view folds the Editor so Pretty view takes its space, keeping the Explorer
        val collapseEditorBounds = checkNotNull(scene.boundsOf(withDescription(collapseEditor)))
        assertTrue(
            scene.has { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "One" } == true &&
                    node.boundsInRoot.top < collapseEditorBounds.bottom
            },
            "Pretty view top bar should show the note's title",
        )
        scene.clickOn(withDescription(collapseEditor))
        app.waitUntil("editor is folded and kept", 2_000) {
            keptLayout().isEditorFolded && !keptLayout().isPaneFolded && !scene.showsTheEditor()
        }
        showTheAnimationsToTheEnd()
        assertFalse(scene.showsTheEditor())
        assertTrue(scene.showsThePane())
        assertTrue(scene.showsTheExplorer())
        assertTrue(
            scene.has { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "One" } == true &&
                    node.boundsInRoot.top < collapseEditorBounds.bottom
            },
            "Pretty view top bar should still show the note's title when Editor is folded",
        )

        // Mutual exclusion: while Editor is folded, clicking `>` in Pretty view folds the pane and brings Editor back
        scene.clickOn(withDescription(collapsePane))
        app.waitUntil("pane fold takes over from editor fold", 2_000) {
            keptLayout().isPaneFolded && !keptLayout().isEditorFolded && scene.showsTheEditor() && !scene.showsThePane()
        }
        showTheAnimationsToTheEnd()

        // Unfold Pretty view, fold Editor, unfold Editor with `<` / `>`, then re-fold Editor to check persistence
        val unfoldPane = getString(Res.string.two_pane_unfold_composition)
        scene.clickOn(withDescription(unfoldPane))
        app.waitUntil("pane unfolds", 2_000) { !keptLayout().isPaneFolded && scene.showsThePane() }
        showTheAnimationsToTheEnd()

        scene.clickOn(withDescription(collapseEditor))
        app.waitUntil("editor folds", 2_000) { keptLayout().isEditorFolded && !scene.showsTheEditor() }
        showTheAnimationsToTheEnd()

        // Clicking `>` on the left edge unfolds the Editor back alongside the Pretty view
        scene.clickOn(withDescription(unfoldEditor))
        app.waitUntil("editor unfolds", 2_000) { !keptLayout().isEditorFolded && scene.showsTheEditor() }
        showTheAnimationsToTheEnd()
        assertTrue(scene.showsTheEditor())
        assertTrue(scene.showsThePane())

        scene.clickOn(withDescription(collapseEditor))
        app.waitUntil("editor is folded before relaunch", 2_000) { keptLayout().isEditorFolded && !scene.showsTheEditor() }
        showTheAnimationsToTheEnd()

        // Relaunching with kept isEditorFolded restores the folded Editor cleanly
        val kept = keptLayout()
        screen!!.close().also { screen = null }
        app.close()
        app = EditorTestApp()
        keep(LayoutMode.Advanced, kept)
        val again = launchOnTheNote(width = wideScene)
        app.waitUntil("folded editor is restored with pane and unfold button", 2_000) {
            again.showsThePane() && !again.showsTheEditor() && again.has(withDescription(unfoldEditor))
        }
        showTheAnimationsToTheEnd()
        assertFalse(again.showsTheEditor(), "editor should remain folded across relaunch")
        assertTrue(again.showsThePane(), "pane should remain visible across relaunch")
        assertFalse(again.showsTheExplorer(), "explorer should start collapsed across relaunch")
    }

    @Test
    fun prettyTopBarNoteSwitcherDropdownAndDoubleClickRenames() = runBlocking {
        val (folder, notes) = app.folder(
            "Dossier",
            "Première" to "contenu un",
            "Deuxième" to "contenu deux",
            "Troisième" to "contenu trois",
        )
        val scene = launch(width = wideScene)
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("first note open") { app.editorText == "contenu un" }
        showTheAnimationsToTheEnd()

        val previousDesc = getString(Res.string.tab_bar_previous_note)
        val nextDesc = getString(Res.string.tab_bar_next_note)
        val switcherDesc = getString(Res.string.pane_header_switch_note)
        val deleteConfirmTitle = getString(Res.string.dialog_box_title_delete_note)
        val deleteConfirmButton = getString(Res.string.dialog_box_confirm_delete)
        val titleMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
        }
        val titleFieldMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title_field"
        }
        val switcherMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher"
        }
        val deleteMatcher: (Long) -> (SemanticsNode) -> Boolean = { noteId ->
            { node -> node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher_delete_$noteId" }
        }

        // At rest, title shows on the left while the chevron switcher stays hidden, and no < / > arrows exist
        val initialTitleBounds = checkNotNull(scene.boundsOf(titleMatcher)) { "no pretty top bar title" }
        assertFalse(scene.has(switcherMatcher), "chevron switcher should be hidden at rest")
        assertFalse(scene.has(withDescription(switcherDesc)))
        assertFalse(scene.has(withDescription(previousDesc)))
        assertFalse(scene.has(withDescription(nextDesc)))

        // Hovering near the title reveals the vertical chevron on its right, and does not bring back < or > arrows
        scene.hoverAt(initialTitleBounds.center.x, initialTitleBounds.center.y)
        showTheAnimationsToTheEnd()
        val initialSwitcherBounds = checkNotNull(scene.boundsOf(switcherMatcher)) { "no pretty top bar switcher on hover" }
        assertTrue(
            initialSwitcherBounds.left >= initialTitleBounds.right - 1f,
            "expected note switcher to the right of the note title (switcherLeft=${initialSwitcherBounds.left}, titleRight=${initialTitleBounds.right})",
        )
        assertTrue(scene.has(withDescription(switcherDesc)))
        assertFalse(scene.has(withDescription(previousDesc)))
        assertFalse(scene.has(withDescription(nextDesc)))

        // Leaving the header hides the chevron again
        scene.hoverAt(initialTitleBounds.center.x, 300f)
        showTheAnimationsToTheEnd()
        assertFalse(scene.has(switcherMatcher), "chevron switcher should hide when hover leaves")

        // Hover back and click the vertical chevron to open the list of all available notes in the folder
        scene.hoverAt(initialTitleBounds.center.x, initialTitleBounds.center.y)
        showTheAnimationsToTheEnd()
        scene.clickOn(switcherMatcher)
        app.waitUntil("notes dropdown lists all sibling notes", 2_000) {
            scene.popupTexts.map { it.first }.containsAll(listOf("Première", "Deuxième", "Troisième"))
        }
        val secondEntry = scene.popupTexts.first { it.first == "Deuxième" }.second.center
        scene.clickAt(secondEntry.x, secondEntry.y)
        app.waitUntil("switches to second note", 2_000) {
            app.editorText == "contenu deux" &&
                scene.has { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Deuxième" } == true && titleMatcher(it) }
        }
        showTheAnimationsToTheEnd()
        app.waitUntil("notes dropdown closes after selecting second note", 2_000) { scene.popupCount == 0 }

        // Hovering a dropdown item reveals a trailing trash icon to delete that hovered note without opening it
        val secondTitleBounds = checkNotNull(scene.boundsOf(titleMatcher))
        scene.hoverAt(secondTitleBounds.center.x, secondTitleBounds.center.y)
        showTheAnimationsToTheEnd()
        scene.clickOn(switcherMatcher)
        app.waitUntil("notes dropdown reopens for hover delete", 2_000) {
            scene.popupTexts.map { it.first }.containsAll(listOf("Première", "Deuxième", "Troisième"))
        }
        showTheAnimationsToTheEnd()
        val thirdNoteId = notes.first { it.title == "Troisième" }.id
        val firstNoteId = notes.first { it.title == "Première" }.id
        assertFalse(scene.has(deleteMatcher(firstNoteId)))
        assertFalse(scene.has(deleteMatcher(thirdNoteId)))

        val thirdEntry = scene.popupTexts.first { it.first == "Troisième" }.second.center
        scene.hoverAt(thirdEntry.x, thirdEntry.y)
        app.settle()
        app.waitUntil("hovering Troisième reveals its delete icon", 2_000) {
            scene.renderFrame()
            scene.has(deleteMatcher(thirdNoteId))
        }
        assertFalse(scene.has(deleteMatcher(firstNoteId)))
        assertTrue(scene.has(switcherMatcher), "chevron stays visible while dropdown is open")

        scene.clickOn(deleteMatcher(thirdNoteId))
        app.waitUntil("delete confirmation dialog opens for hovered note", 2_000) {
            scene.has { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == deleteConfirmTitle } == true }
        }
        assertEquals("contenu deux", app.editorText, "clicking trash icon must not open the hovered note")
        scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == deleteConfirmButton } == true }
        app.waitUntil("Troisième is soft-deleted while Deuxième stays open", 2_000) {
            app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().none { it.id == thirdNoteId } &&
                app.editorText == "contenu deux"
        }
        showTheAnimationsToTheEnd()

        // Reopen switcher and switch back to the first note; Troisième is gone
        val afterDeleteTitleBounds = checkNotNull(scene.boundsOf(titleMatcher))
        scene.hoverAt(afterDeleteTitleBounds.center.x, afterDeleteTitleBounds.center.y)
        showTheAnimationsToTheEnd()
        scene.clickOn(switcherMatcher)
        app.waitUntil("notes dropdown reopens without deleted note", 2_000) {
            val labels = scene.popupTexts.map { it.first }
            labels.containsAll(listOf("Première", "Deuxième")) && "Troisième" !in labels
        }
        val firstEntry = scene.popupTexts.first { it.first == "Première" }.second.center
        scene.clickAt(firstEntry.x, firstEntry.y)
        app.waitUntil("returns to first note", 2_000) {
            app.editorText == "contenu un" &&
                scene.has { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Première" } == true && titleMatcher(it) }
        }
        showTheAnimationsToTheEnd()
        app.waitUntil("notes dropdown closes after selecting first note", 2_000) { scene.popupCount == 0 }

        // Double-clicking the title in Pretty top bar edits and renames the note
        val currentBounds = checkNotNull(scene.boundsOf(titleMatcher))
        scene.clickAt(currentBounds.center.x, currentBounds.center.y)
        Thread.sleep(80)
        scene.clickAt(currentBounds.center.x, currentBounds.center.y)
        app.waitUntil("inline title field opens", 2_000) { scene.has(titleFieldMatcher) }
        scene.typeText("Renommée avec un titre beaucoup plus long")
        scene.pressKey(Key.Enter)
        app.waitUntil("note is renamed in UI and repository", 2_000) {
            app.noteRepository.getNoteById(notes[0].id).first()?.title == "Renommée avec un titre beaucoup plus long" &&
                scene.has {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Renommée avec un titre beaucoup plus long" } == true &&
                        titleMatcher(it)
                }
        }
        val renamedTitleBounds = checkNotNull(scene.boundsOf(titleMatcher))
        scene.hoverAt(renamedTitleBounds.center.x, renamedTitleBounds.center.y)
        showTheAnimationsToTheEnd()
        val switcherAfterRename = checkNotNull(scene.boundsOf(switcherMatcher))
        assertTrue(
            switcherAfterRename.left >= renamedTitleBounds.right - 1f,
            "expected note switcher to stay to the right of renamed title (switcherLeft=${switcherAfterRename.left}, titleRight=${renamedTitleBounds.right})",
        )

        // Clicking "New note" in the switcher dropdown creates and opens a new note in the same folder
        val newNoteLabel = getString(Res.string.action_item_new_note)
        val noteCountBefore = app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().size
        scene.clickOn(switcherMatcher)
        app.waitUntil("notes dropdown shows New note action", 2_000) {
            scene.popupTexts.any { it.first == newNoteLabel }
        }
        val newNoteEntry = scene.popupTexts.last { it.first == newNoteLabel }.second.center
        scene.clickAt(newNoteEntry.x, newNoteEntry.y)
        app.waitUntil("new note is created and opened from switcher dropdown", 2_000) {
            val folderNotes = app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first()
            val openNoteId = app.noteRepository.noteEditorSession.editorStateFlow.value.noteId
            folderNotes.size == noteCountBefore + 1 &&
                openNoteId != null &&
                openNoteId !in notes.map { it.id } &&
                app.editorText == ""
        }
        showTheAnimationsToTheEnd()
        app.waitUntil("notes dropdown closes after creating new note", 2_000) { scene.popupCount == 0 }
    }

    @Test
    fun maximizedPrettyHidesNoteTitleInWhitePaneWhenWindowTitleBarHostsIt() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Première" to note, "Deuxième" to "contenu deux")
        val scene = launch(width = wideScene, windowTitleBarHostsMaximizedNoteHeader = true)
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("first note open") { app.editorText == note }
        showTheAnimationsToTheEnd()

        val titleMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
        }
        val switcherMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher"
        }
        val headerBandMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "composition_desktop_header_band"
        }
        val maximizeLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))

        // In two-pane mode, the note title, hover switcher and header band still live in the composition pane
        app.waitUntil("title is in composition header in two-pane mode") {
            scene.has(titleMatcher) && scene.has(headerBandMatcher)
        }
        assertFalse(scene.has(switcherMatcher), "switcher is hidden at rest before hover")
        val advancedTitleCenter = checkNotNull(scene.boundsOf(titleMatcher)).center
        scene.hoverAt(advancedTitleCenter.x, advancedTitleCenter.y)
        showTheAnimationsToTheEnd()
        app.waitUntil("switcher appears on hover in composition header in two-pane mode") {
            scene.has(switcherMatcher)
        }
        val advancedFirstBlockTop = checkNotNull(scene.boundsOf(rendered("Courses"))).top

        // Maximizing Pretty view moves responsibility for the title/nav/exit button to the window top bar
        scene.clickOn(maximizeLight)
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        showTheAnimationsToTheEnd()
        val renderedFirstBlockTop = checkNotNull(scene.boundsOf(rendered("Courses"))).top
        assertTrue(
            renderedFirstBlockTop <= advancedFirstBlockTop - 16f,
            "maximized Pretty view should drop redundant top band (rendered=$renderedFirstBlockTop, advanced=$advancedFirstBlockTop)",
        )
        assertFalse(scene.has(headerBandMatcher), "redundant composition header band must be hidden when hosted in window title bar")
        assertFalse(scene.has(maximizeLight), "exit button must not remain in the white pane when hosted in window title bar")
        assertFalse(scene.has(titleMatcher), "white composition header must not duplicate title when maximized")
        assertFalse(scene.has(switcherMatcher), "white composition header must not duplicate switcher when maximized")

        // Exiting maximized Pretty view brings the header band, note title and hover switcher back
        app.ui { app.noteeManager.toggleIsCompositionScreenMaximized() }
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()
        app.waitUntil("title returns to composition header when unmaximized") {
            scene.has(titleMatcher) && scene.has(headerBandMatcher)
        }
        val returnedTitleCenter = checkNotNull(scene.boundsOf(titleMatcher)).center
        scene.hoverAt(returnedTitleCenter.x, returnedTitleCenter.y)
        showTheAnimationsToTheEnd()
        app.waitUntil("switcher returns on hover in composition header when unmaximized") {
            scene.has(switcherMatcher)
        }
    }

    @Test
    fun maximizedPrettyMovesExitButtonToMacTitleBarLeftOfPadlock() = runBlocking {
        val (folder, notes) = app.folder("Dossier", "Première" to note)
        val scene = TestScene(wideScene, 700) {
            val scope = rememberCoroutineScope()
            val headerController = remember {
                PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
            }
            val isPaneMaximized by app.noteeManager.isCompositionScreenMaximizedStateFlow.collectAsState()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(top = MacTitleBarHeight)) {
                    CompositionLocalProvider(LocalWindowTitleBarHostsMaximizedNoteHeader provides true) {
                        App(AppConfiguration(800.dp, 600.dp))
                    }
                }
                NoteeTheme {
                    MacTitleBar(
                        isAlwaysOnTop = false,
                        onTogglePin = {},
                        leftContent = {
                            if (isPaneMaximized) {
                                Spacer(Modifier.width(76.dp))
                                PaneNoteHeader(headerController)
                            }
                        },
                        beforePin = {
                            if (isPaneMaximized) {
                                TitleBarExitFullScreenPretty(onExit = app.noteeManager::toggleIsCompositionScreenMaximized)
                                Spacer(Modifier.width(2.dp))
                            }
                        },
                        onLock = {},
                    )
                }
            }
        }.also { screen = it }

        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("first note open") { app.editorText == note }
        showTheAnimationsToTheEnd()

        val headerBandMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "composition_desktop_header_band"
        }
        val maximizeLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))
        val padlockMatcher = withDescription(getString(Res.string.lock_padlock))

        app.waitUntil("header band and padlock present in two-pane mode") {
            scene.has(headerBandMatcher) && scene.has(padlockMatcher)
        }

        // Maximize Pretty view -> top band in pane disappears and exit button moves into MacTitleBar left of padlock
        scene.clickOn(maximizeLight)
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        showTheAnimationsToTheEnd()
        assertFalse(scene.has(headerBandMatcher), "composition_desktop_header_band should be removed in maximized Pretty view")

        val exitBounds = checkNotNull(scene.boundsOf(maximizeLight)) { "exit button should be present in MacTitleBar" }
        val padlockBounds = checkNotNull(scene.boundsOf(padlockMatcher))
        assertTrue(
            exitBounds.bottom <= MacTitleBarHeight.value + 4f,
            "exit button should live inside MacTitleBar (bottom=${exitBounds.bottom}, barHeight=${MacTitleBarHeight.value})",
        )
        assertTrue(
            exitBounds.right <= padlockBounds.left,
            "exit button should sit to the left of the padlock (exitRight=${exitBounds.right}, padlockLeft=${padlockBounds.left})",
        )

        // Clicking the exit button in MacTitleBar restores two-pane mode and its header band
        scene.clickOn(maximizeLight)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()
        app.waitUntil("header band returns after leaving maximized Pretty view") {
            scene.has(headerBandMatcher)
        }
    }

    private val wideScene = 1400

    private val splitterHandle = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle" }

    // The editor's share of the split as the bar shows it, between its two limits (TwoPaneLayoutDragTest)
    private fun splitShownBy(scene: TestScene): Float {
        val bar = checkNotNull(scene.boundsOf(splitterHandle)) { "no handle" }
        val pane = checkNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_split_pane" })
        val min = pane.left + 250f + bar.width / 2f
        val max = pane.right - 250f - bar.width / 2f
        return (bar.center.x - min) / (max - min)
    }

    // ---- FROM EACH MODE TO EACH OTHER ----

    // The tab bar's button between Avancé and Minimal; the pane's second light between Avancé and
    // the pane alone, which Esc and Back leave too. Between Minimal and the pane alone one goes
    // through Avancé, in two steps
    @Test
    fun eachModeIsReachedFromEachOtherByTheControlsTheAppAlwaysHad() = runBlocking {
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        val paneLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))
        val tabBarLayoutButton = withDescription("Agrandir ou réduire")

        suspend fun go(to: LayoutMode, by: () -> Unit) {
            showTheAnimationsToTheEnd()
            by()
            scene.waitForTheScreenOf(to)
            assertEquals(to, mode)
        }

        go(LayoutMode.Minimal) { scene.clickOn(tabBarLayoutButton) } // Avancé → Minimal
        go(LayoutMode.Advanced) { scene.clickOn(tabBarLayoutButton) } // Minimal → Avancé
        go(LayoutMode.Rendered) { scene.clickOn(paneLight) } // Avancé → Rendu
        go(LayoutMode.Advanced) { scene.clickOn(paneLight) } // Rendu → Avancé, the same light drawn to leave
        // Rendu → Minimal: Esc, then the tab bar's button
        go(LayoutMode.Rendered) { scene.clickOn(paneLight) }
        go(LayoutMode.Advanced) { scene.pressKey(Key.Escape) }
        go(LayoutMode.Minimal) { scene.clickOn(tabBarLayoutButton) }
        // Minimal → Rendu: the tab bar's button, then the pane's light
        go(LayoutMode.Advanced) { scene.clickOn(tabBarLayoutButton) }
        go(LayoutMode.Rendered) { scene.clickOn(paneLight) }
        go(LayoutMode.Advanced) { scene.back() } // and Back, as on a phone
    }

    // What a click acts on in the tab bar and on the pane, by the name a screen reader says, left
    // to right. Not the explorer's bar, left of the editor, nor the toolbar, whose buttons are named
    // by their icons
    private suspend fun TestScene.tabBarAndPaneControls(): List<String> {
        val editorLeft = boundsOf { it.config.getOrNull(SemanticsProperties.EditableText)?.text == note }?.left ?: 0f
        val topBarSearch = getString(Res.string.top_bar_search_a11y)
        val found = mutableListOf<Pair<Float, String>>()
        allBoundsOf { node ->
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            val bounds = node.boundsInRoot
            val isAControl = name != null && name != topBarSearch && node.config.getOrNull(SemanticsActions.OnClick) != null && !bounds.isEmpty
            if (isAControl && bounds.left >= editorLeft) found += bounds.left to name!!
            false
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    // The list of each mode as it was before the layout was kept: one button in the tab bar, the
    // pane's two lights beside the editor and one when it is alone
    @Test
    fun noControlWasAddedToTheTabBarNorToThePane() = runBlocking {
        val scene = launchOnTheNote()
        val collapseEditor = getString(Res.string.tab_bar_collapse_editor)
        val fold = getString(Res.string.window_control_button_collapse_composition_screen)
        val alone = getString(Res.string.window_control_button_maximize_minimize_composition_screen)
        val before = mapOf(
            LayoutMode.Advanced to listOf("Agrandir ou réduire", collapseEditor, fold, alone),
            LayoutMode.Minimal to listOf("Agrandir ou réduire"),
            LayoutMode.Rendered to listOf(alone),
        )
        for ((shown, controls) in before) {
            app.ui { app.noteeManager.setLayoutMode(shown) }
            scene.waitForTheScreenOf(shown)
            showTheAnimationsToTheEnd()
            assertEquals(controls, scene.tabBarAndPaneControls(), "the controls of $shown")
        }
    }

    // Réglages live in the explorer's panel, which Minimal and the pane alone do not show
    @Test
    fun reglagesLeaveMinimalAndThePaneAloneToShowTheirPanel() = runBlocking {
        for (from in listOf(LayoutMode.Minimal, LayoutMode.Rendered)) {
            app.ui { app.sharedComponentViewModel.closeSettings() }
            app.noteeManager.setLayoutMode(from)
            app.sharedComponentViewModel.openSettings()
            assertEquals(LayoutMode.Advanced, mode)
            assertTrue(app.sharedComponentViewModel.isSettingsOpenStateFlow.value)
        }
    }

    // Réglages left open in Avancé's panel, then the pane shown alone over them: its light and Esc
    // still leave it, and Réglages are where they were
    @Test
    fun thePaneAloneOverReglagesLeftOpenIsStillLeft() = runBlocking {
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        val alone = getString(Res.string.window_control_button_maximize_minimize_composition_screen)
        app.ui { app.sharedComponentViewModel.openSettings() }
        showTheAnimationsToTheEnd()

        scene.clickOn(withDescription(alone))
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        showTheAnimationsToTheEnd()
        assertEquals(listOf(alone), scene.tabBarAndPaneControls())
        scene.pressKey(Key.Escape)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        assertTrue(app.sharedComponentViewModel.isSettingsOpenStateFlow.value)
    }

    // The lock that falls in a mode gives that mode back once lifted, with its way out
    @Test
    fun theLockFallingInEachModeGivesTheModeBackWithItsWayOut() = runBlocking {
        val lockScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), lockScope, iterations = 1_000)
            loadKoinModules(module { single { lock } })
            assertTrue(lock.setPassword("bon", lockNow = false))
            val scene = launchOnTheNote()
            val lockTitle = getString(Res.string.lock_title)
            val paneLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))
            val tabBarLayoutButton = withDescription("Agrandir ou réduire")

            suspend fun lockAndUnlockIn(shown: LayoutMode) {
                app.ui { app.noteeManager.setLayoutMode(shown) }
                scene.waitForTheScreenOf(shown)
                showTheAnimationsToTheEnd()
                lock.lock()
                app.waitUntil("the lock screen over $shown", 15_000) { scene.texts.any { it.first == lockTitle } }
                assertFalse(scene.showsTheEditor() || scene.showsThePane(), "the note shows under the lock")
                assertEquals(PasswordCheck.Right, lock.unlock("bon"))
                scene.waitForTheScreenOf(shown)
                assertEquals(shown, mode)
                assertEquals(shown, keptMode())
                showTheAnimationsToTheEnd()
            }

            lockAndUnlockIn(LayoutMode.Rendered)
            scene.clickOn(paneLight)
            scene.waitForTheScreenOf(LayoutMode.Advanced)
            lockAndUnlockIn(LayoutMode.Minimal)
            scene.clickOn(tabBarLayoutButton)
            scene.waitForTheScreenOf(LayoutMode.Advanced)
            lockAndUnlockIn(LayoutMode.Advanced)
            scene.clickOn(paneLight)
            scene.waitForTheScreenOf(LayoutMode.Rendered)
        } finally {
            lockScope.cancel()
        }
    }

    // ---- THE PANE ALONE COMPOSES NOTHING OF THE EDITOR ----

    // Every composable function that runs, by name; those of the split and of the raw editor are
    // counted: the editor's screen, its field with the line numbers, its tabs, its toolbar. Not the
    // file picker, which the pane's pictures use too. Semantics would not tell: a split kept out of
    // sight can have none and still be composed
    private val editorCompositions = ConcurrentHashMap<String, AtomicInteger>()
    private val tracer = object : CompositionTracer {
        override fun isTraceInProgress() = true
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            val name = info.substringBefore(" (")
            val isEditor = name.startsWith("com.melanoxy.noteelus.feature.editor.EditorScreen") ||
                listOf("TextFieldWithLineCount", "NoteeTabContent", "ResponsiveToolbar", "TwoPaneLayout").any { name.substringAfterLast('.') == it }
            if (isEditor) editorCompositions.getOrPut(name) { AtomicInteger() }.incrementAndGet()
        }
        override fun traceEventEnd() {}
    }

    // The layout is read before the scene opens, as main() reads it before the window opens. The
    // scene's own read comes off the main thread, and on a loaded machine it can come after the
    // first frames, which are in Avancé until it does: the editor then composed once before the
    // pane took the screen, and the tracer, which counts what runs and not what stays on screen,
    // counted it (13 November, in the full suite; with the read held back 400 ms: TwoPaneLayout,
    // EditorScreen, the toolbar, the tab and the field). The tracer is the JVM's, and each test
    // class has a JVM of its own, so this test's own scene is the only one it can count
    @Test
    fun thePaneAloneComposesNothingOfTheEditorAndStillSavesWhatIsTypedInIt() = runBlocking {
        keep(LayoutMode.Rendered)
        app.noteeManager.restoreLayoutFrom(app.userPreferencesRepository)
        Composer.setTracer(tracer)
        try {
            val scene = launchOnTheNote()
            scene.waitForTheScreenOf(LayoutMode.Rendered)
            showTheAnimationsToTheEnd()

            // A paragraph of the pane edited there, and saved as always
            val paragraph = checkNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "alpha text" } == true })
            scene.clickAt(paragraph.right - 2f, paragraph.center.y)
            app.waitUntil("the paragraph has the focus") { scene.focusedFieldText == "alpha text" }
            scene.typeText("!")
            app.waitUntil("the note has the key") { app.editorText.contains("alpha text!") }
            // By the autosave, which no editor on the screen has to start
            app.waitUntil("the key is saved") { app.databaseText(app.openNoteId!!)!!.contains("alpha text!") }
            showTheAnimationsToTheEnd()

            assertEquals(emptyMap(), editorCompositions.mapValues { it.value.get() }, "the editor was composed under the pane alone")

            // Back to Avancé, the editor is composed again
            app.ui { app.noteeManager.setLayoutMode(LayoutMode.Advanced) }
            // The editor's field holds the whole note, where the pane's paragraph holds its own line
            app.waitUntil("the editor is back") { scene.has { it.config.getOrNull(SemanticsProperties.EditableText)?.text == app.editorText } }
            assertTrue(editorCompositions.isNotEmpty(), "the tracer counts nothing")
        } finally {
            Composer.setTracer(object : CompositionTracer {
                override fun isTraceInProgress() = false
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                override fun traceEventEnd() {}
            })
        }
    }

    // ---- NOTHING TYPED IS LOST ----

    private fun rendered(text: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { shown -> shown.text == text } == true
    }

    // With no editor composed: a key typed in the pane is undone by Cmd+Z there, the next one is
    // saved though the mode changes before the autosave, the editor that comes back holds it, and
    // what is typed there shows in the pane alone again. The editor's caret comes back
    // on the line last typed in the pane, and a change of mode takes the focus
    @Test
    fun whatIsTypedInThePaneAloneIsUndoneSavedAndKeptThroughTheOtherModes() = runBlocking {
        keep(LayoutMode.Rendered)
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        showTheAnimationsToTheEnd()
        val noteId = app.openNoteId!!
        val paneLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))

        val paragraph = checkNotNull(scene.boundsOf(rendered("alpha text")))
        scene.clickAt(paragraph.right - 2f, paragraph.center.y)
        app.waitUntil("the paragraph has the focus") { scene.focusedFieldText == "alpha text" }
        scene.typeText("!")
        app.waitUntil("the note has the key") { app.editorText == note.replace("alpha text", "alpha text!") }
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitUntil("Cmd+Z undid the key, the note is '${app.editorText}'") { app.editorText == note }

        app.waitUntil("the paragraph still has the focus") { scene.focusedFieldText == "alpha text" }
        // Once the pane is built again on the text Cmd+Z gave back: a key that comes in the few
        // milliseconds before goes nowhere, beside the editor as well as here, as it always did
        app.settle()
        scene.typeText("?")
        val typed = note.replace("alpha text", "alpha text?")
        app.waitUntil("the note has the second key") { app.editorText == typed }
        // To Avancé at once, before the autosave
        scene.clickOn(paneLight)
        app.waitUntil("the editor is back with the key") { scene.has { it.config.getOrNull(SemanticsProperties.EditableText)?.text == typed } }
        assertEquals(LayoutMode.Advanced, mode)
        app.waitForDatabaseText(noteId, typed)

        // The editor takes the keys where the pane's caret was, and the pane alone shows them
        showTheAnimationsToTheEnd()
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == typed }
        scene.typeText(" Mes")
        val again = typed.replace("alpha text?", "alpha text? Mes")
        app.waitUntil("the editor took the keys at the pane's caret, the note is '${app.editorText}'") { app.editorText == again }
        scene.clickOn(paneLight)
        scene.waitForTheScreenOfTheText(again)
        app.waitUntil("the pane alone shows the keys") { scene.has(rendered("alpha text? Mes")) }
        app.waitForDatabaseText(noteId, again)
    }

    private suspend fun TestScene.waitForTheScreenOfTheText(text: String) = app.waitUntil("the pane is alone") {
        !has { it.config.getOrNull(SemanticsProperties.EditableText)?.text == text } && mode == LayoutMode.Rendered
    }

    // The editor comes back from the pane alone where the user left it, its caret out of sight
    // (NotesScreenTest). The first key typed brings the caret back in sight: it is never lost
    @Test
    fun theEditorBackFromThePaneAloneFollowsItsCaretAtTheFirstKey() = runBlocking {
        val long = (1..300).joinToString("\n") { "line $it" }
        val (folder, notes) = app.folder("Folder", "Long" to long)
        val scene = launch(800)
        app.waitUntil("the layout is read") { app.noteeManager.isLayoutRestored }
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("the note is open") { app.editorText == long }
        val editor = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.EditableText)?.text?.endsWith("line 300") == true }
        app.waitUntil("the editor shows it") { scene.has(editor) }
        showTheAnimationsToTheEnd()
        assertEquals(0, app.cursor)
        val top = scene.fullBoundsOf(editor)!!.top
        scene.scrollBy(editor, 1_500f)
        showTheAnimationsToTheEnd()
        assertEquals(top - 1_500f, scene.fullBoundsOf(editor)!!.top)

        app.ui { app.noteeManager.setLayoutMode(LayoutMode.Rendered) }
        app.waitUntil("the pane is alone") { !scene.has(editor) }
        app.ui { app.noteeManager.setLayoutMode(LayoutMode.Advanced) }
        app.waitUntil("the editor is back") { scene.has(editor) }
        showTheAnimationsToTheEnd()
        assertEquals(top - 1_500f, scene.fullBoundsOf(editor)!!.top, "the editor did not come back where it was left")

        scene.requestFocus(editor)
        scene.typeText("x")
        app.waitUntil("the key went to the caret") { app.editorText == "x$long" }
        showTheAnimationsToTheEnd()
        assertEquals(top, scene.fullBoundsOf(editor)!!.top, "the editor did not follow its caret")
    }

    // ---- THE PHONE ----

    // Only the desktop restores a layout: until then the app is in Avancé, and a phone, which App
    // only gives the compact flag it always had, never takes the pane alone; nothing is written for it
    @Test
    fun theLayoutIsAvanceUntilTheDesktopRestoresIt() {
        val noteeManager = NoteeManagerImpl()
        assertEquals(LayoutMode.Advanced, noteeManager.layoutModeStateFlow.value)
        assertFalse(noteeManager.isCompositionScreenMaximizedStateFlow.value)
        assertFalse(noteeManager.isOnMinimalistVersionStateFlow.value)
        assertFalse(noteeManager.isLayoutRestored)

        noteeManager.restoreLayout(LayoutMode.Rendered, DesktopLayout(isExplorerOpen = true))
        noteeManager.restoreLayout(LayoutMode.Minimal, DesktopLayout()) // a second restore does nothing
        assertEquals(LayoutMode.Rendered, noteeManager.layoutModeStateFlow.value)
        assertTrue(noteeManager.isCompositionScreenMaximizedStateFlow.value)
        assertFalse(noteeManager.isExplorerOpenStateFlow.value)
    }

    @Test
    fun windowsHeaderTrafficLightButtonsStayStationaryAndClickOnOuterEdge() = runBlocking {
        keep(LayoutMode.Rendered)
        app.noteeManager.restoreLayoutFrom(app.userPreferencesRepository)
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Rendered)
        showTheAnimationsToTheEnd()

        val maximizeMatcher = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))
        val foldPaneMatcher = withDescription(getString(Res.string.window_control_button_collapse_composition_screen))
        val foldEditorMatcher = withDescription(getString(Res.string.tab_bar_collapse_editor))

        val exitBefore = checkNotNull(scene.boundsOf(maximizeMatcher)) { "exit button missing in Rendered mode" }
        scene.hoverAt(exitBefore.center.x, exitBefore.center.y)
        showTheAnimationsToTheEnd()
        val exitAfter = checkNotNull(scene.boundsOf(maximizeMatcher))
        assertEquals(exitBefore.left, exitAfter.left, "exit button left shifted on hover")
        assertEquals(exitBefore.width, exitAfter.width, "exit button width changed on hover")

        // Click near the outer top-left edge of the hovered slot, which previously missed the inner Icon
        scene.clickAt(exitAfter.left + 1f, exitAfter.top + 1f)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()

        val foldEditorBefore = checkNotNull(scene.boundsOf(foldEditorMatcher))
        val foldPaneBefore = checkNotNull(scene.boundsOf(foldPaneMatcher))
        val maximizeBefore = checkNotNull(scene.boundsOf(maximizeMatcher))
        scene.hoverAt(maximizeBefore.center.x, maximizeBefore.center.y)
        showTheAnimationsToTheEnd()
        val foldEditorAfter = checkNotNull(scene.boundsOf(foldEditorMatcher))
        val foldPaneAfter = checkNotNull(scene.boundsOf(foldPaneMatcher))
        val maximizeAfter = checkNotNull(scene.boundsOf(maximizeMatcher))
        assertEquals(foldEditorBefore.left, foldEditorAfter.left, "left sibling shifted when hovering maximize button")
        assertEquals(foldPaneBefore.left, foldPaneAfter.left, "middle sibling shifted when hovering maximize button")
        assertEquals(maximizeBefore.left, maximizeAfter.left, "maximize button shifted on hover")
        assertEquals(maximizeBefore.width, maximizeAfter.width, "maximize button width changed on hover")

        scene.clickAt(maximizeAfter.left + 1f, maximizeAfter.top + 1f)
        scene.waitForTheScreenOf(LayoutMode.Rendered)
    }
}
