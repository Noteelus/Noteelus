package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.core.notee.NoteeMapWorldData
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_settings
import com.melanoxy.noteelus.core.resources.composition_map_delete
import com.melanoxy.noteelus.core.resources.composition_map_settings
import com.melanoxy.noteelus.core.resources.composition_menu_delete
import com.melanoxy.noteelus.core.resources.composition_menu_edit_in_editor
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaneWidgetDeleteTest {

    private val app = EditorTestApp()
    private var opened = 0

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    private val scene = TestScene(width = 900, height = 960) {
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

    private val deleteLabel = runBlocking { getString(Res.string.composition_menu_delete) }
    private val editInEditorLabel = runBlocking { getString(Res.string.composition_menu_edit_in_editor) }
    private val graphSettingsLabel = runBlocking { getString(Res.string.composition_graph_settings) }
    private val mapSettingsLabel = runBlocking { getString(Res.string.composition_map_settings) }
    private val mapDeleteLabel = runBlocking { getString(Res.string.composition_map_delete) }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    private suspend fun openNote(text: String, waitText: String) {
        val (folder, notes) = app.folder("Folder ${opened++}", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("pane displays '$waitText'") {
            scene.renderFrame()
            scene.texts.any { it.first == waitText }
        }
    }

    private fun undo() = app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }

    private suspend fun rightClickDeleteAndVerify(text: String, targetText: String, expectedAfter: String) {
        openNote(text, targetText)
        val bounds = scene.texts.first { it.first == targetText }.second
        scene.rightClickAt(bounds.center.x, bounds.center.y)
        app.waitUntil("context menu shows Delete for '$targetText'") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.popupCount == 1 && scene.popupTexts.any { it.first == deleteLabel }
        }
        scene.clickOn(isText(deleteLabel))
        app.waitForEditorText(expectedAfter)
        undo()
        app.waitForEditorText(text)
    }

    @Test
    fun rightClickDeleteWorksOnAllWidgetsWithSingleStepUndo() = runBlocking {
        NoteeMapWorldData.load()

        val mapNote = "Avant\n\n```map-2d Voyage\n- Paris\n- Kyoto\n```\n\nAprès"
        rightClickDeleteAndVerify(mapNote, "Voyage", "Avant\n\nAprès")

        val graphNote = "Avant\n\n```graph-line Températures\nx: [1, 2]\ny: [10, 14]\n```\n\nAprès"
        rightClickDeleteAndVerify(graphNote, "Températures", "Avant\n\nAprès")

        val varNote = "Avant\n\n::var[Budget]{budget=80}\n\nAprès"
        rightClickDeleteAndVerify(varNote, "BUDGET :", "Avant\n\nAprès")

        val apiNote = "Avant\n\n```api meteo\nGET https://example.com/api\n```\n\nAprès"
        rightClickDeleteAndVerify(apiNote, "meteo", "Avant\n\nAprès")

        val detailsNote = "Avant\n\n:::details[Section fermée]\ncontenu\n:::\n\nAprès"
        rightClickDeleteAndVerify(detailsNote, "Section fermée", "Avant\n\nAprès")

        val errorNote = "Avant\n\n::var[A]{bad-name=1}\n\nAprès"
        rightClickDeleteAndVerify(errorNote, "::var[A]{bad-name=1}", "Avant\n\nAprès")

        val (targetFolder, targetNotes) = app.folder("Target", "Note Cible" to "Contenu")
        val targetUuid = targetNotes[0].uuid
        val linkNote = "Avant\n\n::note[Note Cible]{id=$targetUuid}\n\nAprès"
        rightClickDeleteAndVerify(linkNote, "Note Cible", "Avant\n\nAprès")
        assertTrue(targetFolder.id >= 0)
    }

    @Test
    fun clickMapThenDeleteOrBackspaceDeletesItWhileLetterAndEscapeDoNot() = runBlocking {
        NoteeMapWorldData.load()
        val note = "Avant\n\n```map-2d Japon\n- Paris\n- Kyoto\n```\n\nAprès"
        openNote(note, "Japon")

        val title = scene.texts.first { it.first == "Japon" }.second
        // Click map header -> selects map block without deleting on letter press, Esc clears selection
        scene.clickAt(title.center.x, title.center.y)
        scene.renderFrame()
        scene.typeText("a")
        scene.renderFrame()
        assertEquals(note, app.editorText)

        scene.pressKey(Key.Escape)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        scene.renderFrame()
        assertEquals(note, app.editorText)

        // Click map then press Delete -> removes map, Cmd/Ctrl+Z restores it
        scene.clickAt(title.center.x, title.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Delete)
        app.waitForEditorText("Avant\n\nAprès")

        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)

        // Click map then press Backspace -> removes map
        app.waitUntil("map reappears") { scene.renderFrame(); scene.texts.any { it.first == "Japon" } }
        val titleAgain = scene.texts.first { it.first == "Japon" }.second
        scene.clickAt(titleAgain.center.x, titleAgain.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("Avant\n\nAprès")
    }

    @Test
    fun clickGraphAllowsDeleteKeyUnlessTitleFieldIsFocused() = runBlocking {
        val note = "Avant\n\n```graph-line Températures\nx: [1, 2]\ny: [10, 14]\n```\n\nAprès"
        openNote(note, "Températures")

        // Click graph -> opens settings panel; typing Backspace in TitleField edits title instead of deleting graph
        val title = scene.texts.first { it.first == "Températures" }.second
        scene.clickAt(title.center.x, title.center.y + 60f)
        app.waitUntil("graph panel opens") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 1 && scene.popupTexts.any { it.first == graphSettingsLabel.uppercase() }
        }

        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Températures" }
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText(note.replace("Températures", "Température"))

        // Close and re-open graph panel without focusing title field -> Delete removes the graph and closes panel
        scene.pressKey(Key.Escape)
        app.waitUntil("graph panel closes") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 0
        }
        val titleUpdated = scene.texts.first { it.first == "Température" }.second
        scene.clickAt(titleUpdated.center.x, titleUpdated.center.y + 60f)
        app.waitUntil("graph panel opens again") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 1 && scene.popupTexts.any { it.first == graphSettingsLabel.uppercase() }
        }
        scene.pressKey(Key.Delete)
        app.waitForEditorText("Avant\n\nAprès")
        app.waitUntil("graph panel closed after delete") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 0
        }
    }

    @Test
    fun settingsPanelsExposeDeleteButtonForGraphAndMap() = runBlocking {
        NoteeMapWorldData.load()
        val graphNote = "Avant\n\n```graph-line Courbe\nx: [1, 2]\ny: [10, 14]\n```\n\nAprès"
        openNote(graphNote, "Courbe")
        val gTitle = scene.texts.first { it.first == "Courbe" }.second
        scene.clickAt(gTitle.center.x, gTitle.center.y + 60f)
        app.waitUntil("graph panel opens") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupTexts.any { it.first == deleteLabel }
        }
        scene.clickOn(isText(deleteLabel))
        app.waitForEditorText("Avant\n\nAprès")

        val mapNote = "Avant\n\n```map-2d Carte\n- Paris\n- Kyoto\n```\n\nAprès"
        openNote(mapNote, "Carte")
        val mTitle = scene.texts.first { it.first == "Carte" }.second
        // Hover map to reveal settings button, click settings, then click Delete
        scene.hoverAt(mTitle.center.x, mTitle.center.y + 60f)
        app.waitUntil("map settings button visible") {
            scene.clockMillis += 300
            scene.renderFrame()
            scene.boundsOf(isDescribed(mapSettingsLabel)) != null
        }
        scene.clickOn(isDescribed(mapSettingsLabel))
        app.waitUntil("map settings panel shows Delete map") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupTexts.any { it.first == mapDeleteLabel }
        }
        scene.clickOn(isText(mapDeleteLabel))
        app.waitForEditorText("Avant\n\nAprès")
    }

    @Test
    fun clickNonTextWidgetsDeletesOnBackspaceWhileVariableTextFieldEditsValue() = runBlocking {
        val note = "Avant\n\n::var[Budget]{budget=80}\n\n```api meteo\nGET https://example.com/api\n```\n\nAprès"
        openNote(note, "BUDGET :")

        // Clicking inside Variable's TextField and pressing Backspace edits "80" -> "8", does NOT delete the widget
        val field = scene.textFields.first { it.first == "80" }.second
        scene.clickAt(field.x, field.y)
        app.waitUntil("variable field focused") { scene.renderFrame(); scene.focusedFieldText == "80" }
        scene.pressKey(Key.Backspace)
        app.waitForEditorText(note.replace("budget=80", "budget=8"))

        // Clicking Variable's label selects the widget; pressing Delete removes the variable widget
        val varLabel = scene.texts.first { it.first == "BUDGET :" }.second
        scene.clickAt(varLabel.center.x, varLabel.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Delete)
        val afterVarDeleted = "Avant\n\n```api meteo\nGET https://example.com/api\n```\n\nAprès"
        app.waitForEditorText(afterVarDeleted)

        // Clicking Api widget then pressing Backspace removes the Api widget
        app.waitUntil("api widget visible after variable removed") {
            scene.renderFrame()
            scene.texts.none { it.first == "BUDGET :" } && scene.texts.any { it.first == "meteo" }
        }
        val apiTitle = scene.texts.first { it.first == "meteo" }.second
        scene.clickAt(apiTitle.center.x, apiTitle.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("Avant\n\nAprès")

        // Clicking Error widget then pressing Delete removes it
        val errorNote = "Avant\n\n::var[A]{bad-name=1}\n\nAprès"
        openNote(errorNote, "::var[A]{bad-name=1}")
        val errBounds = scene.texts.first { it.first == "::var[A]{bad-name=1}" }.second
        scene.clickAt(errBounds.center.x, errBounds.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Delete)
        app.waitForEditorText("Avant\n\nAprès")

        // Clicking Divider line then pressing Backspace removes it
        val dividerNote = "Avant\n\n---\n\nAprès"
        openNote(dividerNote, "Avant")
        val avant = scene.texts.first { it.first == "Avant" }.second
        val apres = scene.texts.first { it.first == "Après" }.second
        scene.clickAt(avant.center.x, (avant.bottom + apres.top) / 2f)
        scene.renderFrame()
        scene.pressKey(Key.Backspace)
        app.waitForEditorText("Avant\n\nAprès")
    }

    @Test
    fun readOnlyNewerVersionNoteNeverShowsDeleteAndIgnoresDeleteKey() = runBlocking {
        NoteeMapWorldData.load()
        val note = "::notee{v=99}\n\n```map-2d Japon\n- Paris\n```\n\n::var[Age]{age=4}"
        openNote(note, "Japon")

        val title = scene.texts.first { it.first == "Japon" }.second
        scene.rightClickAt(title.center.x, title.center.y)
        app.waitUntil("menu shows only Edit in editor") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.popupCount == 1 && scene.popupTexts.any { it.first == editInEditorLabel }
        }
        assertTrue(scene.popupTexts.none { it.first == deleteLabel }, "Newer-version note must not offer Delete")

        scene.pressKey(Key.Escape)
        app.waitUntil("menu closes") {
            scene.clockMillis += 500
            scene.renderFrame()
            scene.popupCount == 0
        }

        scene.clickAt(title.center.x, title.center.y)
        scene.renderFrame()
        scene.pressKey(Key.Delete)
        scene.pressKey(Key.Backspace)
        scene.renderFrame()
        assertEquals(note, app.editorText)
    }

    @Test
    fun clickMapRemainsSelectedAfterViewUpdateAndDeletesInSplitView() = runBlocking {
        NoteeMapWorldData.load()
        val note = "Avant\n\n```map-2d Japon\n- Paris\n- Kyoto\n```\n\nAprès"
        openNote(note, "Japon")

        val title = scene.texts.first { it.first == "Japon" }.second
        scene.clickAt(title.center.x, title.center.y)
        scene.renderFrame()

        val mapSettings = app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!
        app.ui { mapSettings.onView(NoteeMapView(35.7f, 139.7f, 2.6f), null) }
        app.waitUntil("view= written to map fence") { "view=35.7,139.7,2.6" in app.editorText }
        app.settle()
        scene.renderFrame()

        scene.pressKey(Key.Delete)
        app.waitForEditorText("Avant\n\nAprès")

        // Split view: EditorScreen initially holds focus; clicking Map in CompositionScreen moves focus and Backspace deletes Map
        val splitNote = "Avant\n\n```map-2d Voyage\n- Paris\n```\n\nAprès"
        val (folder, notes) = app.folder("Split ${opened++}", "Note" to splitNote)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(splitNote)

        val splitScene = TestScene(width = 900, height = 760) {
            CompositionLocalProvider(
                LocalUriHandler provides platformUriHandler,
                LocalAppConfiguration provides AppConfiguration(900.dp, 760.dp),
            ) {
                ProvideNoteeContextMenus {
                    NoteeTheme {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().height(160.dp)) {
                                EditorScreen(
                                    editorUiState = app.editorViewModel.editorUiState,
                                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                                )
                            }
                            Box(Modifier.fillMaxSize()) {
                                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                            }
                        }
                    }
                }
            }
        }
        try {
            app.waitUntil("split view renders editor and map") {
                splitScene.renderFrame()
                splitScene.texts.any { it.first == "Voyage" } && splitScene.textFields.isNotEmpty()
            }
            val editorField = splitScene.textFields.first().second
            splitScene.clickAt(editorField.x, editorField.y)
            splitScene.renderFrame()
            assertTrue(splitScene.focusedFieldText != null, "Editor field should hold initial focus")

            val mapTitle = splitScene.texts.first { it.first == "Voyage" }.second
            splitScene.clickAt(mapTitle.center.x, mapTitle.center.y)
            splitScene.renderFrame()
            splitScene.pressKey(Key.Backspace)
            app.waitForEditorText("Avant\n\nAprès")
        } finally {
            splitScene.close()
        }
    }
}
