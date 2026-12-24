@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.notee.noteeEditorTablesOf
import com.melanoxy.noteelus.core.notee.NoteeFold
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.pane.EditorFolds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What the editor shows is never saved, and what is saved is never cut: through the real field, on a
// note with a table cut to the width, results, a link and files, every key, selection, paste and
// button next to an identifier folded or a result leaves the text a plain editor would hold, or
// takes the identifier whole. Each is one step of Annuler, and Rétablir gives the same text
class EditorKeepsTheNoteWholeTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    // The tests never touch the system's clipboard
    private val clipboard = object : Clipboard {
        @Volatile
        var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        var text: String?
            get() = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
            set(value) {
                entry = value?.let { ClipEntry(StringSelection(it)) }
            }
    }

    private val link = "e7f2880a-6950-4820-8328-3d3663528768"
    private val video = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"
    private val photo = "9b1c0e52-7d3a-4f61-a2c8-5e0f3b7d9a14"
    private val plan = "4a64d4e1-77aa-4b0b-9c1d-84bf9f36f831" // as the video's at both ends
    private val otherVideo = "4a64d4e1-0000-4000-8000-84bf9f36f831"
    private val otherLink = "e7f2880a-0000-4000-8000-3d3663528768"
    private val ids = listOf(link, video, photo, plan, otherVideo, otherLink)

    private val note = """
        # Chantier

        ::note[Projet Atlas : suivi]{suivi=$link}

        Table: Lots
        | Lot | Prévus | Passés | Reste | Photo | Remarque |
        |---|---|---|---|---|---|
        | Façade | 12 | 3 | =prévus - passés | ![façade]($photo.jpg) | une remarque très longue, qui dépasse de loin la largeur de cet éditeur |
        | Toiture | 20 | 4 | =prévus - passés | | zinc |

        Total : ${'$'}{sum(lots.reste)} jours.

        ![oui]($video.mp4){w=33%}
        ![plan]($plan.mp4)
        fin

        | Nom | Valeur | Autre remarque |
        |---|---|---|
        | a | =1 + 1 | une autre remarque très longue, elle aussi plus large que cet éditeur étroit, vraiment |
    """.trimIndent()

    private val names = MutableStateFlow(mapOf("$video.mp4" to "concert.mp4"))

    private fun foldsOf(text: String): List<NoteeFold> = noteeFoldsOf(text, { null }, NoteeFoldWords("image", "vidéo", "son", "fichier"))

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let { found = it to node.boundsInRoot }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private fun TestScene.shownText() = field().first.layoutInput.text.text

    private suspend fun TestScene.frames(times: Int = 3) = repeat(times) {
        renderFrame()
        delay(12)
    }

    private suspend fun open(width: Int = 640): TestScene {
        val scene = TestScene(width = width) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, 600.dp), LocalClipboard provides clipboard) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    editorResults = app.compositionViewModel.editorResultsStateFlow,
                    fileNames = names,
                )
            }
        }.also { screen = it }
        val (folder, notes) = app.folder("Dossier", "Chantier" to note)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(note)
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.waitUntil("the identifiers fold and the results show") {
            scene.renderFrame()
            runCatching { scene.shownText() }.getOrNull()?.let { shown -> ids.none { it in shown } && "→ 25" in shown } == true
        }
        // The editor's width settles in its first frames, and the tables are cut to it
        scene.frames(6)
        return scene
    }

    // What is wrong in a text of the note: a piece of an identifier, or something the editor only shows
    private fun problemsOf(text: String): List<String> {
        val problems = ArrayList<String>()
        var rest = text
        for (id in ids) rest = rest.replace(id, "§")
        for (id in ids) for (index in 0..id.length - 6) if (id.substring(index, index + 6) in rest) {
            problems += "a piece of an identifier, « ${id.substring(index, index + 6)} »"
            break
        }
        for (shown in listOf("concert.mp4", "image.jpg", "vidéo.mp4", "→")) if (shown in rest) problems += "« $shown », which the editor only shows"
        return problems
    }

    private val failures = ArrayList<String>()

    private fun String.near(at: Int) = substring((at - 12).coerceAtLeast(0), (at + 12).coerceAtMost(length)).replace("\n", "⏎")

    // The selection is never left inside an identifier
    private fun checkSelection(name: String) {
        val folds = foldsOf(app.editorText)
        for (end in listOf(app.selection.start, app.selection.end)) if (folds.any { end > it.start && end < it.end }) {
            failures += "$name: the selection ${app.selection} ends inside an identifier"
        }
    }

    private suspend fun TestScene.backToTheNote() {
        var tries = 0
        while (app.editorText != note && tries++ < 4) {
            pressKey(Key.Z, withCommandKey = true)
            frames()
        }
        if (app.editorText != note) {
            app.type(note)
            frames()
        }
    }

    // One thing done from a selection of the whole note, and what it must leave: one of the accepted
    // texts (any, when null), no identifier cut, nothing shown, the selection out of the identifiers;
    // then Annuler gives the note back and Rétablir the same text
    private suspend fun TestScene.attempt(name: String, from: TextRange, accepted: Set<String>?, act: suspend TestScene.() -> Unit): String {
        backToTheNote()
        app.select(from)
        frames()
        act()
        frames()
        val after = app.editorText
        val at = from.min
        for (problem in problemsOf(after)) failures += "$name at $at « ${note.near(at)} »: $problem"
        if (accepted != null && after !in accepted) {
            val first = after.indices.firstOrNull { it >= note.length || after[it] != note[it] } ?: after.length
            failures += "$name at $at « ${note.near(at)} »: the note holds « ${after.near(first)} »"
        }
        checkSelection("$name at $at")
        if (after != note) {
            pressKey(Key.Z, withCommandKey = true)
            frames()
            if (app.editorText != note) failures += "$name at $at: Annuler does not give the note back"
            else {
                app.ui { app.editorViewModel.onKeyShortcutPressed(KeyShortcut.REDO) }
                frames()
                if (app.editorText != after) failures += "$name at $at: Rétablir gives another text"
                checkSelection("$name at $at, after Rétablir")
            }
        }
        return after
    }

    private fun String.without(fold: NoteeFold) = removeRange(fold.start, fold.end)

    // The texts a plain editor or the guard may leave after a character is taken out at index
    private fun afterTaking(index: Int): Set<String> {
        if (index < 0 || index >= note.length) return setOf(note)
        val fold = foldsOf(note).firstOrNull { index >= it.start && index < it.end }
        val plain = note.removeRange(index, index + 1)
        return if (fold == null) setOf(plain) else setOf(note.without(fold)) + (if (index == fold.start || index == fold.end - 1) setOf(plain) else emptySet())
    }

    @Test
    fun keysNextToAnIdentifierAndAResult() = runBlocking { keys(open()) }


    private suspend fun keys(scene: TestScene) {
        val folds = foldsOf(note)
        assertEquals(4, folds.size)
        val places = sortedSetOf<Int>()
        for (fold in folds) places += listOf(fold.start - 1, fold.start, fold.start + 1, (fold.start + fold.end) / 2, fold.end - 1, fold.end, fold.end + 1)
        // The formulas and their ends, where the results are shown
        for (formula in listOf("=prévus - passés", "\${sum(lots.reste)}")) {
            var at = note.indexOf(formula)
            while (at >= 0) {
                places += listOf(at, at + formula.length - 1, at + formula.length, at + formula.length + 1)
                at = note.indexOf(formula, at + 1)
            }
        }
        for (place in places.filter { it in 0..note.length }) {
            val inside = folds.firstOrNull { place > it.start && place < it.end }
            // A letter: where the caret is, at an end of the identifier when the caret was put inside
            val typed = if (inside == null) setOf(note.replaceRange(place, place, "x"))
            else setOf(note.replaceRange(inside.end, inside.end, "x"), note.replaceRange(inside.start, inside.start, "x"))
            scene.attempt("a letter", TextRange(place), typed) { typeText("x") }
            // ⌫ and ⌦: a caret put inside an identifier is at one of its ends
            val backspace = if (inside == null) afterTaking(place - 1) else afterTaking(inside.start - 1) + afterTaking(inside.end - 1) + setOf(note.without(inside))
            scene.attempt("⌫", TextRange(place), backspace) { pressKey(Key.Backspace) }
            val delete = if (inside == null) afterTaking(place) else afterTaking(inside.start) + afterTaking(inside.end) + setOf(note.without(inside))
            scene.attempt("⌦", TextRange(place), delete) { pressKey(Key.Delete) }
            // In a table Tab goes to the next cell (row E): only the invariants are checked there
            val inATable = noteeEditorTablesOf(note).any { place >= it.start && place <= it.end }
            scene.attempt("Tab", TextRange(place), if (inATable) null else setOf(if (inside == null) note.replaceRange(place, place, "\t") else note.replaceRange(inside.end, inside.end, "\t"))) { pressKey(Key.Tab) }
            scene.attempt("Entrée", TextRange(place), null) { pressKey(Key.Enter) }
            // The word taken out by the editor's own keys: just after an identifier or just before
            // it, the identifier whole
            scene.attempt("⌥⌫", TextRange(place), folds.firstOrNull { it.end == place }?.let { setOf(note.without(it)) }) { pressKey(Key.Backspace, withAlt = true) }
            scene.attempt("⌥⌦", TextRange(place), folds.firstOrNull { it.start == place }?.let { setOf(note.without(it)) }) { pressKey(Key.Delete, withAlt = true) }
            scene.attempt("gras", TextRange(place), null) { pressKey(Key.B, withCommandKey = true) }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n", prefix = "${failures.size} failures\n"))
    }

    @Test
    fun selectionsCutCopyAndPasteAcrossAnIdentifier() = runBlocking {
        val scene = open()
        val folds = foldsOf(note)
        for (fold in folds) {
            // ⇧→ from two characters before it: over the identifier in one step
            scene.backToTheNote()
            app.select(TextRange(fold.start - 2))
            scene.frames()
            repeat(3) {
                scene.pressKey(Key.DirectionRight, withShift = true)
                scene.frames(2)
            }
            if (app.selection != TextRange(fold.start - 2, fold.end)) failures += "⇧→ over « ${note.near(fold.start)} »: ${app.selection}, not ${TextRange(fold.start - 2, fold.end)}"
            // Copied, then cut: the note's own text
            clipboard.text = null
            scene.pressKey(Key.C, withCommandKey = true)
            scene.frames()
            if (clipboard.text != note.substring(fold.start - 2, fold.end)) failures += "copy over « ${note.near(fold.start)} »: « ${clipboard.text} »"
            val cut = TextRange(fold.start - 2, fold.end)
            scene.attempt("Couper", cut, setOf(note.removeRange(cut.min, cut.max))) { pressKey(Key.X, withCommandKey = true) }
            if (clipboard.text != note.substring(cut.min, cut.max)) failures += "cut over « ${note.near(fold.start)} »: « ${clipboard.text} »"
            // ⇧← from two characters after it, where the line goes on
            if (fold.end + 2 <= note.length && '\n' !in note.substring(fold.end, fold.end + 2)) {
                scene.backToTheNote()
                app.select(TextRange(fold.end + 2))
                scene.frames()
                repeat(3) {
                    scene.pressKey(Key.DirectionLeft, withShift = true)
                    scene.frames(2)
                }
                if (app.selection != TextRange(fold.end + 2, fold.start)) failures += "⇧← over « ${note.near(fold.start)} »: ${app.selection}"
            }
            // A paste over a selection that starts or ends at the identifier, or inside it
            clipboard.text = "ZZ"
            for (selection in listOf(
                TextRange(fold.end, fold.end + 1), TextRange(fold.start - 2, fold.start), TextRange(fold.start, fold.end), TextRange(fold.start - 1, fold.end + 1),
            )) {
                scene.attempt("Coller", selection, setOf(note.replaceRange(selection.min, selection.max, "ZZ"))) { pressKey(Key.V, withCommandKey = true) }
                scene.attempt("a letter over a selection", selection, setOf(note.replaceRange(selection.min, selection.max, "x"))) { typeText("x") }
                scene.attempt("⌫ of a selection", selection, setOf(note.removeRange(selection.min, selection.max))) { pressKey(Key.Backspace) }
                scene.attempt("gras", selection, null) { pressKey(Key.B, withCommandKey = true) }
            }
            for (selection in listOf(TextRange(fold.start - 2, fold.start + 5), TextRange(fold.end - 5, fold.end + 1), TextRange(fold.start + 3, fold.end - 3))) {
                val whole = TextRange(minOf(selection.min, fold.start), maxOf(selection.max, fold.end))
                scene.attempt("Coller, the selection put inside", selection, setOf(note.replaceRange(whole.min, whole.max, "ZZ"))) { pressKey(Key.V, withCommandKey = true) }
                scene.attempt("gras, the selection put inside", selection, null) { pressKey(Key.B, withCommandKey = true) }
            }
        }

        // One file's line pasted over another's, their identifiers alike at both ends; the whole note
        // pasted over itself with another identifier; a file's target over another's
        val videoLine = "![oui]($video.mp4){w=33%}"
        val planLine = "![plan]($plan.mp4)"
        val videoAt = note.indexOf(videoLine)
        val planAt = note.indexOf(planLine)
        clipboard.text = planLine
        scene.attempt("a file's line pasted over another's", TextRange(videoAt, videoAt + videoLine.length), setOf(note.replaceRange(videoAt, videoAt + videoLine.length, planLine))) {
            pressKey(Key.V, withCommandKey = true)
        }
        clipboard.text = "![oui]($video.mp4)"
        scene.attempt("a file's line pasted over another's", TextRange(planAt, planAt + planLine.length), setOf(note.replaceRange(planAt, planAt + planLine.length, "![oui]($video.mp4)"))) {
            pressKey(Key.V, withCommandKey = true)
        }
        clipboard.text = "($plan.mp4)"
        val target = note.indexOf("($video.mp4)")
        scene.attempt("a target pasted over another's", TextRange(target, target + 42), setOf(note.replaceRange(target, target + 42, "($plan.mp4)"))) {
            pressKey(Key.V, withCommandKey = true)
        }
        val other = note.replace(video, otherVideo)
        clipboard.text = other
        scene.attempt("the note pasted over itself with another identifier", TextRange(0, note.length), setOf(other)) { pressKey(Key.V, withCommandKey = true) }
        val linked = note.replace(link, otherLink)
        clipboard.text = linked
        scene.attempt("the note pasted over itself with another link", TextRange(0, note.length), setOf(linked)) { pressKey(Key.V, withCommandKey = true) }

        // ⌘A, ⌘C: the whole note
        scene.backToTheNote()
        clipboard.text = null
        scene.pressKey(Key.A, withCommandKey = true)
        scene.frames()
        scene.pressKey(Key.C, withCommandKey = true)
        scene.frames()
        assertEquals(note, clipboard.text)
        assertTrue(failures.isEmpty(), failures.joinToString("\n", prefix = "${failures.size} failures\n"))
    }

    // The place of a character of the text shown, on the screen
    private fun TestScene.pointOf(shownIndex: Int, part: Float = 0.5f): Offset {
        val (layout, bounds) = field()
        val box = layout.getBoundingBox(shownIndex)
        return Offset(bounds.left + box.left + box.width * part, bounds.top + box.center.y)
    }

    @Test
    fun theMouseOnAnIdentifierATextBroughtFromElsewhereAndRechercher() = runBlocking {
        val scene = open()
        val shown = scene.shownText()
        val name = shown.indexOf("concert.mp4")
        val fold = foldsOf(note).single { note.startsWith("($video", it.start) }
        // A drag from the line's start into the name: the selection ends after the identifier
        run {
            val from = scene.pointOf(shown.indexOf("![oui]"), part = 0.1f)
            val into = scene.pointOf(name + 4)
            val steps = ArrayList<TextRange>()
            scene.press(from)
            scene.frames()
            steps += app.selection
            for (step in 1..4) {
                scene.moveHeld(from + (into - from) * ((step - 1) / 4f), from + (into - from) * (step / 4f), steps = 2)
                scene.frames(2)
                steps += app.selection
            }
            scene.release(into)
            scene.frames()
            checkSelection("a drag into the file's name")
            if (app.selection != TextRange(note.indexOf("![oui]"), fold.end)) failures += "a drag into the file's name selects ${app.selection}, by $steps"
            clipboard.text = null
            scene.pressKey(Key.C, withCommandKey = true)
            scene.frames()
            if (clipboard.text != "![oui]($video.mp4)") failures += "a drag into the name, copied: « ${clipboard.text} »"
        }
        // A click in the middle of a file's name shows its identifier again (the owner's « 1-a »), the
        // caret in it at the same column; Esc folds it again, the caret out of it
        for (index in name until name + 11) {
            val point = scene.pointOf(index)
            // A click of its own, never the second of a double click
            Thread.sleep(350)
            scene.clickAt(point.x, point.y)
            scene.frames()
            val caret = app.selection
            if (!caret.collapsed || caret.start !in fold.idStart..fold.idEnd || video !in scene.shownText()) failures += "a click on « concert.mp4 » at ${index - name}: $caret"
            scene.pressKey(Key.Escape)
            scene.frames()
            checkSelection("Esc after a click on the file's name")
            if (video in scene.shownText()) failures += "Esc after a click on « concert.mp4 » at ${index - name} leaves the identifier shown"
        }
        if (app.editorText != note) failures += "the clicks on the name changed the note"
        // A word double-clicked in it selects the identifier whole; a letter then takes it whole
        val word = scene.pointOf(name + 3)
        scene.doubleClickAt(word.x, word.y)
        scene.frames()
        if (app.selection != TextRange(fold.idStart, fold.idEnd)) failures += "a double click on the file's name selects ${app.selection}"
        scene.typeText("x")
        scene.frames()
        for (problem in problemsOf(app.editorText)) failures += "a letter over the name double-clicked: $problem"
        scene.backToTheNote()
        // Drive brings another text while the caret is where an identifier now is: the caret leaves
        // it, and what is typed or a button then goes outside
        scene.backToTheNote()
        val linkFold = foldsOf(note).first()
        val shorter = note.replace("# Chantier\n\n", "")
        val caret = linkFold.start + 10 - (note.length - shorter.length)
        for (act in listOf<suspend TestScene.() -> Unit>({ typeText("x") }, { pressKey(Key.B, withCommandKey = true) }, { pressKey(Key.Backspace) })) {
            app.select(TextRange(caret))
            scene.frames()
            val session = app.noteRepository.noteEditorSession
            assertTrue(session.holdForDrive { session.replaceOpenText(app.openNoteId!!, note, shorter) })
            scene.frames()
            checkSelection("a text from Drive under the caret")
            scene.act()
            scene.frames()
            for (problem in problemsOf(app.editorText)) failures += "after a text from Drive under the caret: $problem « ${app.editorText.lines()[0]} »"
            checkSelection("a key after a text from Drive")
            assertTrue(session.holdForDrive { session.replaceOpenText(app.openNoteId!!, app.editorText, note) })
            scene.frames()
        }
        // Drive brings the same note with another identifier, alike at both ends: taken as it is
        val session = app.noteRepository.noteEditorSession
        val other = note.replace(video, otherVideo)
        assertTrue(session.holdForDrive { session.replaceOpenText(app.openNoteId!!, note, other) })
        scene.frames()
        assertEquals(other, app.editorText)
        assertTrue(session.holdForDrive { session.replaceOpenText(app.openNoteId!!, other, note) })
        scene.frames()

        // Rechercher and « Tout remplacer »: nothing in an identifier, a name or a result
        for (needle in listOf("4a64", "concert", "25", "→", "image", "3d3663528768}", "=e7f2", "9c1d-84bf9f36f831.mp4")) {
            val before = app.selection
            app.search(needle)
            app.settle()
            if (app.selection != before) failures += "Rechercher « $needle » selects ${app.selection}"
            app.replaceBy("QQ")
            app.clickReplaceAll()
            app.settle()
            if (app.editorText != note) failures += "« Tout remplacer » of « $needle » changes the note: ${problemsOf(app.editorText)}"
            app.replaceBy("")
            app.search("")
            scene.backToTheNote()
        }
        // A needle that ends where an identifier starts is found, and replaced outside it
        app.search("suivi")
        app.replaceBy("etat")
        app.clickReplaceAll()
        app.settle()
        assertEquals(note.replace("suivi", "etat"), app.editorText)
        assertTrue(failures.isEmpty(), failures.joinToString("\n", prefix = "${failures.size} failures\n"))
    }

    // A table cut to the width and scrolled: a click lands on the character under the pointer, a
    // letter goes there and stays in sight, a drag past the cut edge scrolls and selects the note's
    // text, and the other table stays where it was
    @Test
    fun aClickAndADragInATableCutAndScrolled() = runBlocking {
        val scene = open()
        scene.frames(6)
        val before = scene.shownText()
        val second = before.lines().last()
        val row = scene.pointOf(before.indexOf("| Façade"), part = 0.5f)
        scene.wheelSidewaysAt(row.x + 100f, row.y, deltaX = 8f)
        app.waitUntil("the table scrolls") { scene.renderFrame(); "| Façade" !in scene.shownText() }
        val shown = scene.shownText()
        assertEquals(second, shown.lines().last(), "the other table moved")
        assertEquals(note, app.editorText)
        val word = shown.indexOf("remarque")
        assertTrue(word in 1 until shown.indexOf("Total"), shown)
        val inNote = note.indexOf("remarque")
        for (letter in 0 until 8) {
            for ((part, expected) in listOf(0.2f to inNote + letter, 0.8f to inNote + letter + 1)) {
                // A click near the cut edge scrolls the table, which then shows other characters
                val point = scene.pointOf(scene.shownText().indexOf("remarque") + letter, part)
                scene.clickAt(point.x, point.y)
                scene.frames()
                if (app.selection != TextRange(expected)) failures += "a click on letter $letter of « remarque » at $part: ${app.selection}, not $expected"
                scene.clockMillis += 1_000
            }
        }
        // A letter typed there is in the note at that place, and shows
        val at = scene.pointOf(scene.shownText().indexOf("remarque") + 3, 0.2f)
        scene.clickAt(at.x, at.y)
        scene.frames()
        scene.typeText("Z")
        scene.frames()
        assertEquals(note.replaceRange(inNote + 3, inNote + 3, "Z"), app.editorText)
        assertTrue("remZarque" in scene.shownText(), scene.shownText())
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        scene.frames()

        // A drag from a letter to past the right edge, held there: the table scrolls, the selection
        // grows from the same letter, and its copy is the note's text
        val (_, bounds) = scene.field()
        val shownNow = scene.shownText()
        val start = scene.pointOf(shownNow.indexOf("remarque") + 2, 0.2f)
        val edge = Offset(bounds.right - 3f, start.y)
        scene.press(start)
        scene.frames()
        scene.moveHeld(start, edge, steps = 6)
        scene.frames()
        val first = app.selection
        repeat(12) {
            scene.moveHeld(edge, edge.copy(x = edge.x - 1f), steps = 1)
            scene.moveHeld(edge.copy(x = edge.x - 1f), edge, steps = 1)
            scene.frames(2)
        }
        scene.release(edge)
        scene.frames()
        val selection = app.selection
        if (selection.start != inNote + 2) failures += "a drag past the cut edge starts at ${selection.start}, not ${inNote + 2}"
        if (selection.end <= first.end) failures += "a drag held past the cut edge does not go on: $first then $selection"
        if ('\n' in note.substring(selection.min, selection.max)) failures += "a drag along a cut row leaves its line: $selection"
        clipboard.text = null
        scene.pressKey(Key.C, withCommandKey = true)
        scene.frames()
        if (clipboard.text != note.substring(selection.min, selection.max)) failures += "a drag past the cut edge, copied: « ${clipboard.text} »"
        assertEquals(note, app.editorText)
        assertTrue(failures.isEmpty(), failures.joinToString("\n", prefix = "${failures.size} failures\n"))
    }

    // A phone's keyboard composing a word: its text and its selection are its own next to an
    // identifier, and a composed text that would cut one is not let through
    @Test
    fun aKeyboardComposingAWordNeverCutsAnIdentifier() {
        val folds = EditorFolds({ null }, NoteeFoldWords("image", "vidéo", "son", "fichier"))
        val text = "::note[x]{suivi=$link} et\n![oui]($video.mp4)"
        val linkFold = folds.of(text)[0]
        val fileFold = folds.of(text)[1]
        // « suivi » composed again as « suivis », just before the identifier: as the keyboard writes it
        val old = TextFieldValue(text, TextRange(linkFold.start))
        val composed = TextFieldValue(text.replaceRange(linkFold.start, linkFold.start, "s"), TextRange(linkFold.start + 1), TextRange(linkFold.start - 5, linkFold.start + 1))
        assertTrue(folds.guarded(old, composed) === composed)
        // The keyboard's selection left where it put it, the text being the same
        val moved = TextFieldValue(text, TextRange(linkFold.start + 4), TextRange(linkFold.start - 5, linkFold.start))
        assertTrue(folds.guarded(old, moved) === moved)
        // A composed text written over the end of an identifier, or a suggestion that replaces part of one
        for ((from, to) in listOf(linkFold.end - 3 to linkFold.end + 3, linkFold.start - 2 to linkFold.start + 6, fileFold.start + 5 to fileFold.start + 9, fileFold.end - 4 to fileFold.end)) {
            val cut = TextFieldValue(text.replaceRange(from, to, "mot"), TextRange(from + 3), TextRange(from, from + 3))
            val kept = folds.guarded(TextFieldValue(text, TextRange(to)), cut)
            assertTrue(link in kept.text || video in kept.text, kept.text)
            for (id in listOf(link, video)) assertTrue(id in kept.text || (0..30).none { id.substring(it, it + 6) in kept.text }, "a piece of $id is left: ${kept.text}")
            assertEquals(null, kept.composition)
            val ends = folds.of(kept.text)
            assertTrue(ends.none { kept.selection.start > it.start && kept.selection.start < it.end })
        }
    }

    // A screen reader hands the text shown back with its change: a change in a name, at an end of
    // it or across it cuts no identifier and writes no name, and a letter in a row cut to the width
    // goes into the note where it was typed
    @Test
    fun aScreenReaderWritingInWhatIsShownCutsNoIdentifier() = runBlocking {
        val scene = open()
        val early = scene.shownText()
        scene.frames(6)
        val shown = scene.shownText()
        fun write(text: String) {
            var action: ((AnnotatedString) -> Boolean)? = null
            scene.boundsOf { node ->
                if (node.config.getOrNull(SemanticsProperties.EditableText) != null) action = node.config.getOrNull(SemanticsActions.SetText)?.action
                action != null
            }
            app.ui { checkNotNull(action) { "the editor takes no text from a screen reader" }(AnnotatedString(text)) }
        }
        val changes = listOf(
            "concert.mp4" to "concer.mp4", "(concert.mp4)" to "(concert.mp4", "(concert.mp4)" to "concert.mp4)", "{suivi}" to "{suivi", "concert.mp4" to "conZcert.mp4",
            "![oui](concert" to "![cert", "mp4){w=33%}" to "mpw=33%}", "{suivi}" to "{suiv", "concert.mp4" to "",
        )
        for ((old, new) in changes) {
            assertTrue(old in shown, "« $old » is not shown")
            scene.backToTheNote()
            write(shown.replace(old, new))
            scene.frames()
            val after = app.editorText
            for (problem in problemsOf(after)) failures += "a screen reader writing « $new » over « $old »: $problem"
            for (id in listOf(link, video, photo, plan)) if (after.split(id).size > 2) failures += "a screen reader writing « $new » over « $old »: $id twice"
            checkSelection("a screen reader writing « $new » over « $old »")
        }
        scene.backToTheNote()
        write(shown.replace("une autre", "une Zautre"))
        scene.frames()
        assertEquals(note.replace("une autre", "une Zautre"), app.editorText)
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText(note)
        scene.frames()

        // A reader that read the text before it changed on the screen (a table scrolled since, a
        // result that came, the editor a column wider) and writes it back with its change: what was
        // only shown never goes into the note, and what is cut off never goes out of it
        val row = scene.pointOf(shown.indexOf("| Façade"), part = 0.5f)
        scene.wheelSidewaysAt(row.x + 100f, row.y, deltaX = 8f)
        app.waitUntil("the table scrolls") { scene.renderFrame(); "| Façade" !in scene.shownText() }
        val scrolled = scene.shownText()
        val stale = listOf(
            shown.replace("une autre", "une Zautre"), shown, shown.replace("Total", "Tout"), early.replace("fin", "fini"), early,
            scrolled.replace(" → 25", "").replace("fin", "fini"), scrolled.replace("→ 2 ", "").replace("Total", "Tout"), shown.replace("concert.mp4", "concert.mp4").replace(" → 9", ""),
        )
        for ((index, text) in stale.withIndex()) {
            write(text)
            scene.frames()
            val after = app.editorText
            for (problem in problemsOf(after)) failures += "a reader's text $index read before the screen changed: $problem"
            for (kept in listOf("=prévus - passés | ![façade]($photo.jpg) | une remarque très longue, qui dépasse de loin la largeur de cet éditeur |", "| Lot | Prévus | Passés | Reste | Photo | Remarque |")) {
                if (kept !in after) failures += "a reader's text $index read before the screen changed takes « ${kept.take(30)}… » out of the note"
            }
            if (after.length < note.length - 4 || after.length > note.length + 4) failures += "a reader's text $index read before the screen changed: ${after.length - note.length} characters"
            scene.backToTheNote()
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n", prefix = "${failures.size} failures\n"))
    }

    // The results of one note never show in another: a tab switched to shows its own results or none,
    // even when its formulas are at the same places
    @Test
    fun theResultsOfOneNoteNeverShowInAnother() = runBlocking {
        val scene = open()
        val other = note.replace("| 12 | 3 |", "| 15 | 2 |")
        val (folder, notes) = app.folder("Autre dossier", "Autre" to other)
        app.ui { app.clickNote(folder, notes.single()) }
        var frames = 0
        app.waitUntil("the other note shows its results") {
            scene.renderFrame()
            val shown = scene.shownText()
            if (app.editorText == other && Regex("Façade +\\| 15 ").containsMatchIn(shown)) {
                frames++
                assertTrue("→ 25" !in shown && "passés → 9 " !in shown, "the first note's results show in the second:\n$shown")
            }
            "→ 29" in shown && "passés → 13" in shown
        }
        assertTrue(frames > 0)
        assertEquals(other, app.editorText)
    }
}
