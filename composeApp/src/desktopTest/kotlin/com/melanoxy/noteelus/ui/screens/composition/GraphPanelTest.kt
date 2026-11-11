package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphSettingsUiState
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_graph_color_violet
import noteelus.composeapp.generated.resources.composition_graph_edit_data
import noteelus.composeapp.generated.resources.composition_graph_kind_bar
import noteelus.composeapp.generated.resources.composition_graph_settings
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The settings panel of a graph: each control writes only its part of the fence line, in one step
// of Annuler, and the graph is drawn again with it. The data under the fence line is never touched
class GraphPanelTest {

    private val app = EditorTestApp()

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            ProvideNoteeContextMenus {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private val graphs get() = app.renderedItems.filterIsInstance<CompositionItem.Graph>()
    private val graph get() = graphs.single().uiState
    private val settings get() = graph.settings!!

    private var opened = 0

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId!!) }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the graph is rendered") { graphs.singleOrNull()?.key?.startsWith("${app.bufferId}:") == true }
        app.waitUntil("the pane is drawn") { scene.texts.any { it.first == graph.title } }
    }

    private val note = "Avant\n\n```graph-line Températures {sort=up height=200 #id}\nx: [1, 2]\ny: [10, 14]\ny: [8, 9]\n```\n\nAprès"

    // Runs the change, checks the note after it and after one Annuler
    // Each run has a note of its own: the pane could not tell two notes of the same text apart
    private suspend fun runs(change: NoteeGraphSettingsUiState.() -> Unit, sameExpected: String) {
        val own = note.replace("Après", "Après $opened")
        val expected = sameExpected.replace("Après", "Après $opened")
        openNote(own)
        val state = settings
        app.ui { state.change() }
        app.waitForEditorText(expected)
        undo()
        app.waitForEditorText(own)
    }

    @Test
    fun eachControlWritesOnlyItsPartOfTheFenceLineInOneStep() = runBlocking {
        runs({ onKind("bar") }, note.replace("```graph-line ", "```graph-bar "))
        runs({ onTitle("Météo") }, note.replace("Températures", "Météo"))
        runs({ onHeight(260, Any()) }, note.replace("height=200", "height=260"))
        runs({ onColor(1, "violet") }, note.replace("#id}", "#id colors=orange,violet}"))
    }

    @Test
    fun theGraphIsDrawnAgainAtOnceWithItsSettings() = runBlocking {
        openNote(note)
        assertEquals(200, graph.height)
        val before = graph.graphItems.map { it.color }
        app.ui { settings.onColor(0, "violet") }
        app.waitUntil("the first series is violet") { graph.settings?.series?.firstOrNull()?.color == "violet" }
        assertNotEquals(before[0], graph.graphItems[0].color)
        assertEquals(before[1], graph.graphItems[1].color)
        app.ui { settings.onHeight(320, Any()) }
        app.waitUntil("the graph is 320 high") { graph.height == 320 }
    }

    @Test
    fun aDragOfTheHeightIsOneStepAndTypingTheTitleToo() = runBlocking {
        openNote(note)
        val burst = Any()
        listOf(210, 220, 230).forEach { height ->
            app.ui { settings.onHeight(height, burst) }
            app.waitForEditorText(note.replace("height=200", "height=$height"))
        }
        // Keys typed one after the other, as the field writes them
        listOf("Température", "Températur").forEach { title ->
            app.ui { settings.onTitle(title) }
            app.waitForEditorText(note.replace("height=200", "height=230").replace("Températures", title))
        }
        undo()
        app.waitForEditorText(note.replace("height=200", "height=230"))
        undo()
        app.waitForEditorText(note)
    }

    @Test
    fun aNoteOfANewerVersionHasNoPanel() = runBlocking {
        openNote("::notee{v=99}\n```graph T\nx: [1]\ny: [2]\n```")
        assertNull(graph.settings)
    }

    @Test
    fun aClickOpensThePanelItsChoicesWriteAndEscClosesIt() = runBlocking {
        openNote(note)
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.clickAt(title.center.x, title.center.y + 60f)
        opens()

        scene.clickOn(isText(barLabel))
        app.waitForEditorText(note.replace("```graph-line ", "```graph-bar "))
        app.waitUntil("the panel shows the bars chosen") { isSelected(barLabel) }

        scene.clickOn(isDescribed(violetLabel))
        app.waitForEditorText(note.replace("```graph-line ", "```graph-bar ").replace("#id}", "#id colors=violet}"))

        scene.pressKey(Key.Escape)
        closes()
    }

    @Test
    fun theMenuOpensThePanelAndItsLinkGoesToTheFence() = runBlocking {
        openNote(note)
        app.select(TextRange(note.length))
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.rightClickAt(title.center.x, title.center.y)
        app.waitUntil("the item's menu offers the panel") { scene.popupTexts.any { it.first == settingsLabel } }
        scene.clickOn(isText(settingsLabel))
        opens()

        scene.clickOn(isText(editDataLabel))
        app.waitUntil("the cursor is on the fence line") { app.cursor == note.indexOf("```") }
        closes()
    }

    @Test
    fun theSliderAndTheTitleFieldWriteFromThePanel() = runBlocking {
        openNote(note)
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.clickAt(title.center.x, title.center.y + 60f)
        opens()
        scene.setProgress({ SemanticsProperties.ProgressBarRangeInfo in it.config }, 333f)
        app.waitForEditorText(note.replace("height=200", "height=330"))

        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Températures" }
        scene.typeText("!")
        app.waitForEditorText(note.replace("height=200", "height=330").replace("Températures", "Températures!"))
        undo()
        app.waitForEditorText(note.replace("height=200", "height=330"))
        undo()
        app.waitForEditorText(note)
    }

    // A drag of the slider's knob writes at each step it passes, and the whole drag is one step of
    // Annuler: a second drag is a step of its own
    @Test
    fun eachDragOfTheSliderIsOneStepOfAnnuler() = runBlocking {
        openNote(note)
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.clickAt(title.center.x, title.center.y + 60f)
        opens()
        val slider = scene.boundsOf { SemanticsProperties.ProgressBarRangeInfo in it.config }!!
        // The knob of 200 sits a sixth of the way along the track, 300 at a third, 400 past a half
        fun at(fraction: Float) = slider.left + slider.width * fraction
        scene.drag(at(1f / 6), slider.center.y, at(0.35f), slider.center.y)
        app.waitUntil("the first drag is written") { !app.editorText.contains("height=200") }
        val afterFirst = app.editorText
        scene.drag(at(0.35f), slider.center.y, at(0.6f), slider.center.y)
        app.waitUntil("the second drag is written") { app.editorText != afterFirst }
        undo()
        app.waitForEditorText(afterFirst)
        undo()
        app.waitForEditorText(note)
    }

    // A long press on a graph opens the item's menu alone: the panel waits for a click
    @Test
    fun aLongPressOpensTheMenuAndNotThePanel() = runBlocking {
        openNote(note)
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.longPressAt(title.center.x, title.center.y + 60f)
        app.waitUntil("the item's menu is open") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupTexts.any { it.first == settingsLabel }
        }
        assertEquals(1, scene.popupCount)
        assertTrue(scene.popupTexts.none { it.first == settingsLabel.uppercase() }, "no panel")
    }

    @Test
    fun aClickOutsideClosesThePanel() = runBlocking {
        openNote(note)
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.clickAt(title.center.x, title.center.y + 60f)
        opens()
        scene.clickAt(10f, 10f)
        closes()
        assertEquals(note, app.editorText)
    }

    // The panel and the menus fade in and out as the clock moves. Its heading is in capitals
    private suspend fun opens() {
        app.waitUntil("the panel alone is open") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 1 && scene.popupTexts.any { it.first == settingsLabel.uppercase() }
        }
    }

    private suspend fun closes() {
        app.waitUntil("the panel is closed") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupTexts.none { it.first == settingsLabel.uppercase() || it.first == editDataLabel }
        }
    }

    private val settingsLabel = runBlocking { getString(Res.string.composition_graph_settings) }
    private val editDataLabel = runBlocking { getString(Res.string.composition_graph_edit_data) }
    private val barLabel = runBlocking { getString(Res.string.composition_graph_kind_bar) }
    private val violetLabel = runBlocking { getString(Res.string.composition_graph_color_violet) }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private fun isSelected(label: String): Boolean {
        var found = false
        scene.allBoundsOf { node ->
            val isIt = node.config.getOrNull(SemanticsProperties.Selected) == true &&
                node.children.any { child -> child.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
            if (isIt) found = true
            isIt
        }
        return found
    }
}
