@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.EditorFoldWay
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The editor folds the identifiers of his note: the link to « Projet Atlas : suivi » and the video
// he dropped show their names, the note keeps its uuids. And the pictures of it, fold-*
class EditorFoldsTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private val clipboard = object : Clipboard {
        @Volatile
        var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        val text: String? get() = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private val link = "e7f2880a-6950-4820-8328-3d3663528768"
    private val video = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"
    private val photo = "9b1c0e52-7d3a-4f61-a2c8-5e0f3b7d9a14"
    private val note = """
        # Concert du 13

        ::note[Projet Atlas : suivi]{suivi=$link}

        Le son est bon :

        ![oui]($video.mp4){w=33%}

        | Salle | Photo |
        |---|---|
        | La Coopé | ![façade]($photo.jpg) |

        Il reste ${'$'}{suivi.reste} jours.
    """.trimIndent()

    private val names = MutableStateFlow(mapOf("$video.mp4" to "concert.mp4"))

    private fun open(width: Int, height: Int = 600, density: Float = 1f, theme: ThemeMode = ThemeMode.Light, way: EditorFoldWay = EditorFoldWay.Names) =
        TestScene(width = (width * density).toInt(), height = (height * density).toInt(), density = density) {
            NoteeTheme(themeMode = theme) {
                val colors = Notee.colors
                LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp), LocalClipboard provides clipboard) {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        editorResults = app.compositionViewModel.editorResultsStateFlow,
                        fileNames = names,
                        foldWay = way,
                    )
                }
            }
        }.also { screen = it }

    private fun TestScene.shownText(): String? {
        var text: String? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            text = layouts.firstOrNull()?.layoutInput?.text?.text
            text != null
        }
        return text
    }

    private var noteCount = 0

    private suspend fun openTheNote(scene: TestScene) {
        val (folder, notes) = app.folder("Dossier ${noteCount++}", "Concert" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.waitUntil("the identifiers fold") { scene.renderFrame(); scene.shownText()?.let { link !in it && video !in it } == true }
    }

    private fun TestScene.caretAt(selection: TextRange) {
        app.select(selection)
        renderFrame()
        renderFrame()
    }

    @Test
    fun theIdentifiersFoldAndTheNoteKeepsThem() = runBlocking {
        val screen = open(900)
        openTheNote(screen)
        val shown = screen.shownText()!!
        assertTrue("::note[Projet Atlas : suivi]{suivi}" in shown, shown)
        assertTrue("![oui](concert.mp4){w=33%}" in shown, shown)
        assertTrue("![façade](image.jpg)" in shown, shown)
        // The table lined up with the name
        val rows = shown.lines().filter { it.startsWith("|") }
        assertEquals(1, rows.map { it.length }.distinct().size, rows.joinToString("\n"))

        // → from just after « suivi »: one step over the fold, to after the }
        val linkFold = note.indexOf("=$link")
        val linkEnd = linkFold + 1 + 36 + 1
        screen.caretAt(TextRange(linkFold))
        screen.pressKey(Key.DirectionRight)
        app.waitUntil("one step over the fold") { screen.renderFrame(); app.cursor == linkEnd }
        screen.pressKey(Key.DirectionLeft)
        app.waitUntil("one step back") { screen.renderFrame(); app.cursor == linkFold }
        // A letter there goes into the name, never into the uuid
        screen.typeText("2")
        app.waitForEditorText(note.replace("{suivi=", "{suivi2="))
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)

        // A selection over the video's line, copied: the note's text, its uuid whole
        val lineStart = note.indexOf("![oui]")
        val lineEnd = note.indexOf('\n', lineStart)
        screen.caretAt(TextRange(lineStart, lineEnd))
        screen.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the line") { clipboard.text != null }
        assertEquals("![oui]($video.mp4){w=33%}", clipboard.text)

        // ⌫ just after the file's ): the fold goes whole, and Annuler brings it back
        val fileEnd = note.indexOf(".mp4)") + 5
        screen.caretAt(TextRange(fileEnd))
        screen.pressKey(Key.Backspace)
        app.waitForEditorText(note.replace("($video.mp4)", ""))
        screen.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, note)

        // Rechercher finds nothing in a folded uuid, and « Tout remplacer » changes nothing in it;
        // with the identifiers shown, Rechercher finds it
        val before = app.selection
        app.search("4a64")
        app.settle()
        assertEquals(before, app.selection)
        app.replaceBy("xxxx")
        app.clickReplaceAll()
        app.settle()
        assertEquals(note, app.editorText)
        app.replaceBy("")
        app.search("")
        app.userPreferencesRepository.setShowIdentifiers(true)
        app.waitUntil("the identifiers show") { screen.renderFrame(); screen.shownText()?.contains(video) == true }
        app.search("4a64")
        app.waitUntil("the search finds it") { app.selection == TextRange(note.indexOf("4a64"), note.indexOf("4a64") + 4) }
        app.search("")
        app.userPreferencesRepository.setShowIdentifiers(false)
    }

    @Test
    fun pictures() = runBlocking {
        val out = File("build/editor-tables").apply { mkdirs() }
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) for ((name, way) in listOf("chosen" to EditorFoldWay.Names, "alternative" to EditorFoldWay.Short)) {
            for ((size, width) in listOf("desktop" to 720, "phone" to 360)) {
                open(width, height = if (size == "phone") 640 else 420, density = 2f, theme = theme, way = way).use { scene ->
                    openTheNote(scene)
                    scene.caretAt(TextRange(note.indexOf("{w=33%}")))
                    app.settle()
                    scene.renderFrame()
                    File(out, "fold-$name-$size-${theme.name.lowercase()}.png").writeBytes(scene.png())
                }
                screen = null
            }
        }
    }
}
