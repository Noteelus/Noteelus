@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.notee.NoteeFold
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.editor_fold_click_hint
import org.jetbrains.compose.resources.getString
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A click on a folded identifier shows it again, that one alone (the owner's « 1-a », 14 November):
// through the real field, with the mouse, the keys and a finger. Moving the caret shows nothing, and
// nothing a click or a key does that is not typing changes the note. And the pictures, fold-click-*
class EditorUnfoldTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        runCatching { screen?.close() }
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
    private val ids = listOf(link, video, photo)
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

    private fun foldsOf(text: String): List<NoteeFold> = noteeFoldsOf(text, { names.value[it] }, NoteeFoldWords("image", "vidéo", "son", "fichier"))
    private val linkFold get() = foldsOf(note).single { it.areaStart < it.start }
    private val videoFold get() = foldsOf(note).single { note.startsWith("($video", it.start) }
    private val photoFold get() = foldsOf(note).single { note.startsWith("($photo", it.start) }

    private fun scene(width: Int, height: Int = 600, density: Float = 1f, theme: ThemeMode = ThemeMode.Light) =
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
                    )
                }
            }
        }.also { screen = it }

    private var noteCount = 0

    private suspend fun open(width: Int = 900, height: Int = 600, density: Float = 1f, theme: ThemeMode = ThemeMode.Light, text: String = note): TestScene {
        val scene = scene(width, height, density, theme)
        val (folder, notes) = app.folder("Dossier ${noteCount++}", "Concert" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.waitUntil("the identifiers fold") { scene.renderFrame(); runCatching { scene.shownText() }.getOrNull()?.let { shown -> ids.none { it in shown } } == true }
        scene.frames(6)
        return scene
    }

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            // Where it is, scrolled or not: its bounds in the window are cut to what shows
            layouts.firstOrNull()?.let { found = it to Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat())) }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private fun TestScene.shownText() = field().first.layoutInput.text.text

    // The field's top, in the window: where the note is scrolled to
    private fun TestScene.fieldTop(): Float {
        var top = 0f
        boundsOf { node ->
            if (node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            top = node.positionInRoot.y
            true
        }
        return top
    }

    private suspend fun TestScene.frames(times: Int = 3) = repeat(times) {
        renderFrame()
        delay(12)
    }

    // The place of a character of the text shown, on the screen
    private fun TestScene.pointOf(shownIndex: Int, part: Float = 0.5f): Offset {
        val (layout, bounds) = field()
        val box = layout.getBoundingBox(shownIndex)
        return Offset(bounds.left + box.left + box.width * part, bounds.top + box.center.y)
    }

    // A click of its own, as a hand gives it: never the second of a double click
    private fun TestScene.click(at: Offset) {
        Thread.sleep(350)
        clickAt(at.x, at.y)
    }

    // Which identifiers the editor shows as the note holds them
    private fun TestScene.shownIds(): List<String> = shownText().let { shown -> ids.filter { it in shown } }

    private suspend fun TestScene.waitShown(what: String, expected: List<String>) =
        app.waitUntil("$what: ${expected.ifEmpty { listOf("nothing") }} shown") { frames(1); shownIds() == expected }

    private fun inside(fold: NoteeFold, offset: Int) = offset > fold.start && offset < fold.end

    @Test
    fun aClickShowsThatIdentifierAloneAndTheCaretWalksInIt() = runBlocking {
        val scene = open()
        val fold = videoFold
        val name = scene.shownText().indexOf("concert.mp4")
        // On the c of « conc », the caret before it: before the uuid's fourth character
        scene.click(scene.pointOf(name + 3, part = 0.2f))
        scene.waitShown("a click on the file's name", listOf(video))
        assertEquals(TextRange(fold.idStart + 3), app.selection)
        val shown = scene.shownText()
        assertTrue("![oui]($video.mp4){w=33%}" in shown, shown)
        assertTrue("::note[Projet Atlas : suivi]{suivi}" in shown && "![façade](image.jpg)" in shown, shown)
        assertEquals(note, app.editorText)
        // ← and → walk in it one character at a time
        scene.pressKey(Key.DirectionRight)
        app.waitUntil("one step on") { scene.frames(1); app.cursor == fold.idStart + 4 }
        repeat(2) { scene.pressKey(Key.DirectionLeft); scene.frames(2) }
        assertEquals(TextRange(fold.idStart + 2), app.selection)
        // ⇧→ selects a part of it, which copies as it is
        repeat(8) { scene.pressKey(Key.DirectionRight, withShift = true); scene.frames(1) }
        assertEquals(TextRange(fold.idStart + 2, fold.idStart + 10), app.selection)
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has the part") { clipboard.text != null }
        assertEquals(video.substring(2, 10), clipboard.text)
        assertEquals(listOf(video), scene.shownIds())
        // Esc folds it again, the selection out of it
        scene.pressKey(Key.Escape)
        scene.waitShown("after Esc", emptyList())
        app.waitUntil("the selection out of the fold") { scene.frames(1); !inside(fold, app.selection.start) && !inside(fold, app.selection.end) }
        // Another fold: the photo in the table, whose rows stay lined up with its uuid
        val photoName = scene.shownText().indexOf("image.jpg")
        scene.click(scene.pointOf(photoName, part = 0.2f))
        scene.waitShown("a click on the photo's name", listOf(photo))
        assertEquals(TextRange(photoFold.idStart), app.selection)
        val rows = scene.shownText().lines().filter { it.startsWith("|") }
        assertEquals(1, rows.map { it.length }.distinct().size, rows.joinToString("\n"))
        // A click on the other one: this one folds, that one shows
        val linkBrace = scene.shownText().indexOf("{suivi}") + "{suivi".length
        scene.click(scene.pointOf(linkBrace, part = 0.3f))
        scene.waitShown("a click on the link's }", listOf(link))
        // The } stood where the = is: the caret before it, where the pointer is
        assertEquals(TextRange(linkFold.start), app.selection)
        // The note never changed, in the editor nor in the database
        assertEquals(note, app.editorText)
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, note)
    }

    @Test
    fun theKeysAClickBesideItAndTypingNextToItShowNothing() = runBlocking {
        val scene = open()
        suspend fun folded(what: String) {
            scene.frames()
            assertEquals(emptyList(), scene.shownIds(), "$what shows an identifier")
        }
        // → onto and over each fold, ← back
        for (fold in foldsOf(note)) {
            app.select(TextRange(fold.start))
            folded("the caret before a fold")
            scene.pressKey(Key.DirectionRight)
            folded("→ over a fold")
            assertEquals(fold.end, app.cursor)
            scene.pressKey(Key.DirectionLeft)
            folded("← over a fold")
        }
        // Home and End, ⌘← and ⌘→ on the lines of the link and of the file
        for (line in listOf("::note", "![oui]")) {
            app.select(TextRange(note.indexOf(line) + 2))
            for ((key, command) in listOf(Key.MoveEnd to false, Key.MoveHome to false, Key.DirectionRight to true, Key.DirectionLeft to true)) {
                scene.pressKey(key, withCommandKey = command)
                folded("$key on « $line »")
            }
        }
        // ↓ through every line, ↑ back
        app.select(TextRange(0))
        repeat(14) { scene.pressKey(Key.DirectionDown); folded("↓") }
        repeat(14) { scene.pressKey(Key.DirectionUp); folded("↑") }
        // A click beside it on its line: on « ![oui] », on the link's label, past the end of the line
        val shown = scene.shownText()
        scene.click(scene.pointOf(shown.indexOf("![oui]") + 2))
        folded("a click on « ![oui] »")
        scene.click(scene.pointOf(shown.indexOf("Atlas")))
        folded("a click on the link's label")
        val end = scene.pointOf(shown.indexOf("{suivi}") + 6, part = 1f)
        scene.click(end.copy(x = end.x + 60f))
        folded("a click past the end of the link's line")
        assertEquals(linkFold.end, app.cursor)
        // Typing just after it, or at the start of its line (a letter just before its ( or its { breaks
        // the line, which then shows as typed, as before)
        val shownNote = scene.shownText()
        for (at in listOf(videoFold.end, note.indexOf("![oui]"), linkFold.end, note.indexOf("Projet"))) {
            app.select(TextRange(at))
            scene.frames()
            scene.typeText("x")
            app.waitForEditorText(note.replaceRange(at, at, "x"))
            folded("a letter typed at $at")
            scene.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(note)
            // The field shows it before the next click, which it reads on what it shows
            app.waitUntil("the field shows the note") { scene.frames(1); scene.shownText() == shownNote }
        }
        // A right click and a ⇧ click on it show nothing either
        val onName = scene.pointOf(scene.shownText().indexOf("concert.mp4") + 2)
        scene.shiftClickAt(onName.x, onName.y)
        folded("a ⇧ click on the name")
        app.select(TextRange(0))
        scene.rightClickAt(onName.x, onName.y)
        folded("a right click on the name")
        assertEquals(note, app.editorText)
    }

    @Test
    fun leavingFoldsAValidIdentifierAgainAndLeavesABrokenOneAsTyped() = runBlocking {
        val scene = open()
        val fold = linkFold
        val brace = scene.shownText().indexOf("{suivi}") + "{suivi".length
        scene.click(scene.pointOf(brace, part = 0.3f))
        scene.waitShown("a click on the link's }", listOf(link))
        // A click on another line folds it again
        scene.click(scene.pointOf(scene.shownText().indexOf("Le son")))
        scene.waitShown("a click on another line", emptyList())
        // End, out of it, folds it again too; → walks in it
        scene.click(scene.pointOf(scene.shownText().indexOf("{suivi}") + "{suivi".length, part = 0.3f))
        scene.waitShown("the } clicked again", listOf(link))
        scene.pressKey(Key.DirectionRight)
        scene.frames()
        assertEquals(listOf(link), scene.shownIds())
        assertEquals(fold.idStart, app.cursor)
        scene.pressKey(Key.DirectionRight, withCommandKey = true)
        scene.waitShown("⌘→, out of it", emptyList())
        assertEquals(fold.end, app.cursor)
        // Typed in knowingly: ⌦ takes the uuid's first character, and leaving leaves the line as typed
        scene.click(scene.pointOf(scene.shownText().indexOf("{suivi}") + "{suivi".length, part = 0.8f))
        scene.waitShown("the } clicked once more", listOf(link))
        assertEquals(fold.idStart, app.cursor)
        scene.pressKey(Key.Delete)
        val broken = note.removeRange(fold.idStart, fold.idStart + 1)
        app.waitForEditorText(broken)
        scene.pressKey(Key.DirectionDown)
        app.waitUntil("the broken link shows as typed") { scene.frames(1); "{suivi=${link.drop(1)}}" in scene.shownText() }
        // Annuler gives the note back, folded
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        scene.waitShown("after Annuler", emptyList())
        // A file's identifier edited, then left by a click elsewhere: as typed; a valid one folds again
        val name = scene.shownText().indexOf("concert.mp4")
        scene.click(scene.pointOf(name, part = 0.2f))
        scene.waitShown("a click on the file's name", listOf(video))
        scene.typeText("Z")
        app.waitForEditorText(note.replaceRange(videoFold.idStart, videoFold.idStart, "Z"))
        scene.click(scene.pointOf(scene.shownText().indexOf("Le son")))
        app.waitUntil("the broken file shows as typed") { scene.frames(1); "(Z$video.mp4)" in scene.shownText() }
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        scene.waitShown("after Annuler", emptyList())
        // A selection put elsewhere by the app (Rechercher, the pane) folds it again
        scene.click(scene.pointOf(scene.shownText().indexOf("concert.mp4"), part = 0.2f))
        scene.waitShown("a click on the file's name", listOf(video))
        app.select(TextRange(0))
        scene.waitShown("the caret put elsewhere", emptyList())
        app.settle()
        app.waitForDatabaseText(app.openNoteId!!, note)
    }

    @Test
    fun aDoubleClickSelectsTheWholeIdentifierAndALetterThenTakesItWhole() = runBlocking {
        val scene = open()
        val fold = videoFold
        val point = scene.pointOf(scene.shownText().indexOf("concert.mp4") + 3)
        scene.clickAt(point.x, point.y)
        scene.frames(1)
        scene.clickAt(point.x, point.y)
        app.waitUntil("the identifier selected") { scene.frames(1); app.selection == TextRange(fold.idStart, fold.idEnd) }
        assertEquals(listOf(video), scene.shownIds())
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("the clipboard has it") { clipboard.text != null }
        assertEquals("$video.mp4", clipboard.text)
        // Both clicks sent before a frame: the same
        scene.pressKey(Key.Escape)
        scene.waitShown("after Esc", emptyList())
        scene.doubleClickAt(point.x, point.y)
        app.waitUntil("the identifier selected at once") { scene.frames(1); app.selection == TextRange(fold.idStart, fold.idEnd) }
        // A letter typed over it takes it whole: nothing of it is left
        scene.typeText("x")
        app.waitForEditorText(note.replaceRange(fold.idStart, fold.idEnd, "x"))
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
    }

    @Test
    fun aFingerShowsItWithATapAndALongPressSelectsAsBefore() = runBlocking {
        val scene = open(width = 360)
        val fold = videoFold
        val point = scene.pointOf(scene.shownText().indexOf("concert.mp4") + 1, part = 0.2f)
        scene.touch(listOf(point))
        scene.waitShown("a tap on the file's name", listOf(video))
        assertEquals(TextRange(fold.idStart + 1), app.selection)
        scene.touch(listOf(scene.pointOf(scene.shownText().indexOf("Le son"))))
        scene.waitShown("a tap elsewhere", emptyList())
        // A long press: the system's selection, nothing shown again
        val again = scene.pointOf(scene.shownText().indexOf("concert.mp4") + 1)
        scene.touch(listOf(again), isLongPress = true)
        scene.frames()
        assertEquals(emptyList(), scene.shownIds())
        assertEquals(note, app.editorText)
    }

    @Test
    fun theLineGrowingScrollsNothingAndMovesNoOtherLine() = runBlocking {
        val long = (1..60).joinToString("\n\n") { "Ligne $it du concert." } + "\n\n" + note
        val scene = open(width = 520, height = 400, text = long)
        app.select(TextRange(long.length))
        // The scroll is animated, and the scene's clock moves only when the test moves it
        app.waitUntil("the end in sight") { scene.clockMillis += 200; scene.frames(1); scene.fieldTop() < -100f }
        repeat(10) { scene.clockMillis += 200; scene.frames(1) }
        val top = scene.fieldTop()
        val before = scene.shownText()
        val name = before.indexOf("concert.mp4")
        val above = scene.pointOf(before.indexOf("Le son"))
        scene.click(scene.pointOf(name, part = 0.2f))
        scene.waitShown("a click near the end of a long note", listOf(video))
        repeat(10) { scene.clockMillis += 200; scene.frames(1) }
        assertEquals(top, scene.fieldTop(), "the editor scrolled")
        val after = scene.shownText()
        assertEquals(before.substring(0, name), after.substring(0, name))
        assertEquals(above, scene.pointOf(after.indexOf("Le son")), "a line above moved")
        assertEquals(before.substringAfter("{w=33%}"), after.substringAfter("{w=33%}"))
    }

    @Test
    fun aFoldInATableCutToTheWidthComesIntoViewWhenShownAgain() = runBlocking {
        val wide = "| Salle | Remarque | Photo |\n|---|---|---|\n| La Coopé | une remarque très longue, qui dépasse de loin la largeur de cet éditeur | ![façade]($photo.jpg) |\n\nfin"
        val scene = open(width = 520, text = wide)
        val fold = foldsOf(wide).single()
        // Scrolled to the photo by the caret, then clicked
        app.select(TextRange(fold.end))
        app.waitUntil("the photo's name in sight") { scene.frames(1); "image.jpg" in scene.shownText() }
        scene.click(scene.pointOf(scene.shownText().indexOf("image.jpg") + 2, part = 0.2f))
        app.waitUntil("its identifier in sight") { scene.frames(1); app.selection == TextRange(fold.idStart + 2) && photo.substring(0, 4) in scene.shownText() }
        assertEquals(wide, app.editorText)
    }

    @Test
    fun theTooltipAndNothingWhenTheIdentifiersShow() = runBlocking {
        val scene = open()
        val hint = getString(Res.string.editor_fold_click_hint)
        val onName = scene.pointOf(scene.shownText().indexOf("concert.mp4") + 2)
        scene.hoverAt(onName.x, onName.y)
        app.waitUntil("the tooltip shows") { scene.frames(1); scene.popupTexts.any { it.first == hint } }
        val beside = scene.pointOf(scene.shownText().indexOf("Le son"))
        scene.hoverAt(beside.x, beside.y)
        app.waitUntil("the tooltip goes") { scene.frames(1); scene.popupTexts.none { it.first == hint } }
        // With Réglages « Afficher les identifiants » all show, and a click changes nothing
        app.userPreferencesRepository.setShowIdentifiers(true)
        app.waitUntil("the identifiers show") { scene.frames(1); scene.shownIds().size == 3 }
        val raw = scene.shownText()
        scene.click(scene.pointOf(raw.indexOf(video) + 3, part = 0.2f))
        scene.frames()
        assertEquals(TextRange(note.indexOf(video) + 3), app.selection)
        app.userPreferencesRepository.setShowIdentifiers(false)
        scene.waitShown("Réglages back", emptyList())
    }

    @Test
    fun pictures() = runBlocking {
        val out = File("build/editor-tables").apply { mkdirs() }
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) for ((size, width) in listOf("desktop" to 720, "phone" to 360)) {
            val suffix = "$size-${theme.name.lowercase()}"
            open(width, height = if (size == "phone") 640 else 420, density = 2f, theme = theme).use { scene ->
                val name = scene.shownText().indexOf("concert.mp4")
                val point = scene.pointOf(name + 3, part = 0.2f)
                if (size == "desktop") {
                    scene.hoverAt(point.x, point.y)
                    app.waitUntil("the tooltip shows") { scene.frames(1); scene.popupTexts.isNotEmpty() }
                    scene.clockMillis += 1_000
                    scene.frames()
                    File(out, "fold-click-hover-$suffix.png").writeBytes(scene.pngAtTheClock())
                } else {
                    File(out, "fold-click-folded-$suffix.png").writeBytes(scene.pngAtTheClock())
                }
                if (size == "desktop") scene.click(point) else scene.touch(listOf(point))
                scene.waitShown("the picture's click", listOf(video))
                scene.clockMillis += 1_000
                scene.frames()
                File(out, "fold-click-shown-$suffix.png").writeBytes(scene.pngAtTheClock())
                // Folded again: Esc on a desktop, a tap on another line on a phone
                if (size == "desktop") scene.pressKey(Key.Escape) else scene.touch(listOf(scene.pointOf(scene.shownText().indexOf("Le son"))))
                scene.waitShown("the picture's way out", emptyList())
                scene.clockMillis += 1_000
                scene.frames()
                File(out, "fold-click-again-$suffix.png").writeBytes(scene.pngAtTheClock())
            }
            screen = null
        }
    }
}
