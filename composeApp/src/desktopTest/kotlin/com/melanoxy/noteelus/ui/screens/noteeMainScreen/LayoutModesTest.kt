@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptDesktopLayout
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.keptLayoutMode
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DEFAULT_SPLIT_POSITION
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.tab_bar_to_minimal
import noteelus.composeapp.generated.resources.tab_bar_to_rendered
import noteelus.composeapp.generated.resources.window_control_button_collapse_composition_screen
import noteelus.composeapp.generated.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.getString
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
// reached from each other by the controls on the screen. LayoutKeptAcrossLaunchesTest closes and
// opens the real app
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

    private fun launch(width: Int): TestScene = TestScene(width, 700) { App(AppConfiguration(800.dp, 600.dp)) }.also { screen = it }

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
    // Only Minimal has it, in its tab bar
    private suspend fun TestScene.showsTheWayToThePaneAlone() = has(withDescription(getString(Res.string.tab_bar_to_rendered)))

    // What each mode shows of the note: the editor alone, the editor and the pane, the pane alone.
    // Minimal keeps the pane composed at no width, as it always did
    private suspend fun TestScene.waitForTheScreenOf(mode: LayoutMode) = app.waitUntil("the screen of $mode") {
        when (mode) {
            LayoutMode.Minimal -> showsTheEditor() && showsTheWayToThePaneAlone()
            LayoutMode.Advanced -> showsTheEditor() && showsThePane() && showsTheFoldLight() && !showsTheWayToThePaneAlone()
            LayoutMode.Rendered -> !showsTheEditor() && showsThePane() && !showsTheFoldLight() && !showsTheWayToThePaneAlone()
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

    // The explorer's panel opened by its button and the split dragged are kept as they change, and
    // a launch on what was kept shows them so
    @Test
    fun theExplorerAndTheSplitAreKeptAndComeBack() = runBlocking {
        val scene = launchOnTheNote(width = wideScene)
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()

        scene.clickOn(withDescription("MENU"))
        app.waitUntil("the explorer's panel is kept open", 1_000) { keptLayout().isExplorerOpen }
        showTheAnimationsToTheEnd()
        assertTrue(scene.showsTheExplorer())

        val handle = checkNotNull(scene.boundsOf(splitterHandle)) { "no handle" }
        scene.drag(handle.center.x, handle.center.y, handle.center.x - 60f, handle.center.y)
        app.waitUntil("the split is kept", 1_000) { abs(keptLayout().splitPosition - DEFAULT_SPLIT_POSITION) > 0.05f }
        assertEquals(app.noteeManager.splitPositionStateFlow.value, keptLayout().splitPosition, 0.001f)

        // A launch on that: the panel open, the bar where it was left
        val kept = keptLayout()
        screen!!.close().also { screen = null }
        app.close()
        app = EditorTestApp()
        keep(LayoutMode.Advanced, kept.copy(splitPosition = 0.35f))
        val again = launchOnTheNote(width = wideScene)
        again.waitForTheScreenOf(LayoutMode.Advanced)
        showTheAnimationsToTheEnd()
        assertTrue(again.showsTheExplorer(), "the explorer's panel did not come back open")
        assertEquals(0.35f, splitShownBy(again), 0.03f, "the split did not come back where it was left")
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

    @Test
    fun eachModeIsReachedFromEachOtherByItsControls() = runBlocking {
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        val toMinimal = withDescription(getString(Res.string.tab_bar_to_minimal))
        val toRendered = withDescription(getString(Res.string.tab_bar_to_rendered))
        val paneLight = withDescription(getString(Res.string.window_control_button_maximize_minimize_composition_screen))
        val tabBarLayoutButton = withDescription("MAXIMIZE_MINIMIZE")

        suspend fun go(control: (SemanticsNode) -> Boolean, to: LayoutMode) {
            showTheAnimationsToTheEnd()
            scene.clickOn(control)
            scene.waitForTheScreenOf(to)
            assertEquals(to, mode)
        }

        go(tabBarLayoutButton, LayoutMode.Minimal) // Avancé → Minimal, the tab bar's button
        go(toRendered, LayoutMode.Rendered) // Minimal → Rendu, beside it in Minimal
        go(toMinimal, LayoutMode.Minimal) // Rendu → Minimal, the pane's first light
        go(tabBarLayoutButton, LayoutMode.Advanced) // Minimal → Avancé, the tab bar's button again
        go(paneLight, LayoutMode.Rendered) // Avancé → Rendu, the pane's second light
        go(paneLight, LayoutMode.Advanced) // Rendu → Avancé, the same light drawn to leave
    }

    // In Avancé the pane's own light goes to the pane alone: the tab bar has no second way there
    @Test
    fun theTabBarShowsTheWayToThePaneAloneInMinimalOnly() = runBlocking {
        val scene = launchOnTheNote()
        scene.waitForTheScreenOf(LayoutMode.Advanced)
        val toRendered = withDescription(getString(Res.string.tab_bar_to_rendered))
        assertFalse(scene.has(toRendered))

        app.ui { app.noteeManager.setLayoutMode(LayoutMode.Minimal) }
        scene.waitForTheScreenOf(LayoutMode.Minimal)
        assertTrue(scene.has(toRendered))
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
            val isEditor = name.startsWith("com.melanoxy.noteelus.ui.screens.editor.EditorScreen") ||
                listOf("TextFieldWithLineCount", "NoteeTabContent", "ResponsiveToolbar", "TwoPaneLayout").any { name.substringAfterLast('.') == it }
            if (isEditor) editorCompositions.getOrPut(name) { AtomicInteger() }.incrementAndGet()
        }
        override fun traceEventEnd() {}
    }

    @Test
    fun thePaneAloneComposesNothingOfTheEditorAndStillSavesWhatIsTypedInIt() = runBlocking {
        keep(LayoutMode.Rendered)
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
            app.noteRepository.noteEditorSession.flush()
            assertTrue(app.databaseText(app.openNoteId!!)!!.contains("alpha text!"))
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
        assertTrue(noteeManager.isExplorerOpenStateFlow.value)
    }
}
