@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.insertNoteLink
import com.melanoxy.noteelus.notee.noteeValuesOf
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.components.items.editorSuggestions.noteLinkSuggestionsProbe
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.noteLinkChoicesOf
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.noteLinkMatches
import com.melanoxy.noteelus.ui.components.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.note_link_picker_none
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

// The notes offered while a ::note line is typed by hand in the real editor (the owner, 14
// November): which notes, in which order, what taking one writes, its keys, a container that locks,
// and where nothing is offered. And the pictures, link-suggest-*
class EditorLinkSuggestionsTest {

    private val app = EditorTestApp(withVault = true)
    private val vault = checkNotNull(app.vault)
    private val password = "pain-et-lait"
    private var screen: TestScene? = null

    @AfterTest
    fun close() {
        noteLinkSuggestionsProbe = null
        runCatching { screen?.close() }
        app.close()
    }

    private lateinit var open: NoteEntity
    private lateinit var atlas: NoteEntity
    private lateinit var oldAtlas: NoteEntity
    private lateinit var summer: NoteEntity
    private var coffre = 0L
    private val secret = Uuid.random().toString()

    // The open note « Projet du jour », two « Projet Atlas » in two folders, « Été à Paris », a note
    // in the Corbeille and one in an encrypted container, open
    private suspend fun theNotes(openText: String = "") {
        val (projets, inProjets) = app.folder("Projets", "Projet Atlas" to "::var[Reste]{reste=3}", "Projet du jour" to openText)
        val (_, inArchives) = app.folder("Archives", "Projet Atlas" to "ancien", "Été à Paris" to "")
        atlas = inProjets.single { it.title == "Projet Atlas" }
        open = inProjets.single { it.title == "Projet du jour" }
        oldAtlas = inArchives.single { it.title == "Projet Atlas" }
        summer = inArchives.single { it.title == "Été à Paris" }
        val thrown = app.noteRepository.createNote(NotePlace.Folder(inArchives.first().folderId!!), "Projet jeté", "", Uuid.random().toString())
        app.noteRepository.deleteNote(thrown)
        coffre = app.noteRepository.createContainer("Coffre")
        app.noteRepository.createNote(NotePlace.Container(coffre), "Projet secret", "1234", secret)
        vault.encrypt(coffre, password.toCharArray())
        app.ui { app.clickNote(projets, open) }
        app.waitForEditorText(openText)
    }

    private fun scene(width: Int = 800, height: Int = 600, density: Float = 1f, theme: ThemeMode = ThemeMode.Light, isKeyboardOpen: Boolean? = null) =
        TestScene(width = (width * density).toInt(), height = (height * density).toInt(), density = density) {
            NoteeTheme(themeMode = theme) {
                val colors = Notee.colors
                LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp), LocalIsSoftKeyboardOpen provides isKeyboardOpen) {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                    )
                }
            }
        }.also { screen = it }

    private suspend fun TestScene.focusAtTheEnd() {
        requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.select(TextRange(app.editorText.length))
        app.waitUntil("the field has the focus at the end") { renderFrame(); focusedFieldSelection == TextRange(app.editorText.length) }
    }

    private fun TestScene.labels() = popupTexts.map { it.first }

    private suspend fun TestScene.waitForTheList(what: String, condition: (List<String>) -> Boolean) {
        app.waitUntil("$what, the list shows ${labels()}") { renderFrame(); condition(labels()) }
        // The menu opens with an animation, which the scene's clock takes to its end
        clockMillis += 1_000
        app.settle()
        renderFrame()
    }

    private suspend fun TestScene.waitForNoList(what: String) =
        app.waitUntil("$what: no list, it shows ${labels()}") { renderFrame(); popupCount == 0 }

    // What the field shows, its identifiers folded
    private fun TestScene.shownText(): String {
        var text = ""
        boundsOf { node: SemanticsNode ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            text = layouts.firstOrNull()?.layoutInput?.text?.text.orEmpty()
            true
        }
        return text
    }

    // The line « Lier une note » writes for that note into this text, with the caret at its end
    private fun pickerLine(text: String, note: NoteLinkChoice): String =
        TextAndSelection(text, TextRange(text.length)).insertNoteLink(note.title, note.uuid, noteeValuesOf(parseNoteeBlocks(text))::defines).text

    private fun pickerLine(text: String, note: NoteEntity) = pickerLine(text, NoteLinkChoice(note.id, note.uuid, note.title, ""))

    @Test
    fun theNotesWhoseTitleHoldsWhatIsTypedAndEnterWritesThePickersLine() = runBlocking {
        theNotes()
        val scene = scene()
        scene.focusAtTheEnd()
        scene.typeText("::note[Proj")
        app.waitForEditorText("::note[Proj")
        scene.waitForTheList("the notes of « Proj »") { "Projet secret" in it }
        // The order and the places of « Lier une note », the open note and the Corbeille left out,
        // the open container's note in
        val expected = noteLinkChoicesOf(app.noteRepository.getNotesTreeFlow().first(), open.id).filter { noteLinkMatches(it.title, "Proj") }
        val titles = scene.labels().filter { label -> expected.any { it.title == label } }
        assertEquals(expected.map(NoteLinkChoice::title), titles)
        // The explorer's order: the containers first
        assertEquals(listOf("Projet secret", "Projet Atlas", "Projet Atlas"), titles)
        assertEquals(listOf(secret, atlas.uuid, oldAtlas.uuid), expected.map { it.uuid })
        val labels = scene.labels()
        assertTrue("Projets" in labels && "Archives" in labels && "Coffre" in labels, "$labels")
        assertTrue(labels.none { it == "Projet du jour" || it == "Projet jeté" }, "$labels")
        // Enter takes the first: the picker's line, which then folds to its name
        scene.pressKey(Key.Enter)
        app.waitForEditorText(pickerLine("", expected[0]))
        scene.waitForNoList("once taken")
        app.waitUntil("the line folds") { scene.renderFrame(); "::note[Projet secret]{projet_secret}" in scene.shownText() }
        // One step of Annuler gives what was typed back
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText("::note[Proj")
        // ↓ lights the second, Tab takes it
        scene.waitForTheList("the list again") { "Projet secret" in it }
        scene.pressKey(Key.DirectionDown)
        scene.renderFrame()
        scene.pressKey(Key.Tab)
        app.waitForEditorText(pickerLine("", atlas))
        scene.pressKey(Key.Z, withCommandKey = true)
        app.waitForEditorText("::note[Proj")
        // Typing goes on filtering; accents and case ignored; a click takes one
        scene.waitForTheList("the list once more") { "Projet secret" in it }
        repeat(4) { scene.pressKey(Key.Backspace) }
        scene.typeText("ETE")
        app.waitForEditorText("::note[ETE")
        scene.waitForTheList("the notes of « ETE »") { it.contains("Été à Paris") && "Projet Atlas" !in it }
        val row = scene.popupTexts.first { it.first == "Été à Paris" }.second
        scene.clickAt(row.center.x, row.center.y)
        app.waitForEditorText(pickerLine("", summer))
        assertTrue(app.editorText.startsWith("::note[Été à Paris]{") && "=${summer.uuid}}" in app.editorText, app.editorText)
        app.settle()
        app.waitForDatabaseText(open.id, app.editorText)
    }

    @Test
    fun escNothingMatchingAClosedLabelAParagraphAndANewerNotee() = runBlocking {
        theNotes(openText = "# Journal\n\n")
        val scene = scene()
        scene.focusAtTheEnd()
        // Esc: the text as typed, no list until the caret leaves the label
        scene.typeText("::note[Proj")
        scene.waitForTheList("the notes of « Proj »") { "Projet secret" in it }
        scene.pressKey(Key.Escape)
        scene.waitForNoList("after Esc")
        assertEquals("# Journal\n\n::note[Proj", app.editorText)
        scene.typeText("e")
        scene.renderFrame()
        app.settle()
        scene.waitForNoList("typing after Esc")
        // Nothing matches: said quietly, and Enter is a new line. The line emptied first: Esc keeps the
        // list closed while the caret is in its label
        repeat("::note[Proje".length) { scene.pressKey(Key.Backspace) }
        app.waitForEditorText("# Journal\n\n")
        scene.renderFrame()
        scene.typeText("::note[zinc")
        val none = getString(Res.string.note_link_picker_none)
        scene.waitForTheList("nothing matches") { none in it }
        scene.pressKey(Key.Enter)
        app.waitForEditorText("# Journal\n\n::note[zinc\n")
        scene.waitForNoList("on the next line")
        // Once ] is typed, nothing
        scene.typeText("::note[Proj]")
        app.waitForEditorText("# Journal\n\n::note[zinc\n::note[Proj]")
        scene.renderFrame()
        app.settle()
        scene.waitForNoList("after ]")
        // In the middle of a paragraph, nothing
        scene.pressKey(Key.Enter)
        scene.typeText("Voir ::note[Proj")
        app.waitForEditorText("# Journal\n\n::note[zinc\n::note[Proj]\nVoir ::note[Proj")
        app.settle()
        scene.waitForNoList("in a paragraph")
        // In a note of a newer Notee, nothing
        app.type("::notee{v=2}\n\n")
        scene.focusAtTheEnd()
        scene.typeText("::note[Proj")
        app.waitForEditorText("::notee{v=2}\n\n::note[Proj")
        app.settle()
        scene.waitForNoList("in a note of a newer Notee")
    }

    @Test
    fun aLockedContainersNotesAreNeverOfferedNorKeptOnceItLocks() = runBlocking {
        theNotes()
        val lists = ArrayList<List<NoteLinkChoice>?>()
        noteLinkSuggestionsProbe = { synchronized(lists) { lists += it } }
        val scene = scene()
        scene.focusAtTheEnd()
        scene.typeText("::note[Proj")
        scene.waitForTheList("the open container's note") { "Projet secret" in it }
        // It locks while the list shows: its note goes from the list and from what the list holds
        assertTrue(vault.lock(coffre))
        scene.waitForTheList("the locked container's note gone") { "Projet Atlas" in it && "Projet secret" !in it && "Coffre" !in it }
        app.waitUntil("the list held has none of it") { synchronized(lists) { lists.last() }?.none { it.uuid == secret || it.title == "Projet secret" } == true }
        // Locked from the start: never offered
        scene.pressKey(Key.Escape)
        repeat(11) { scene.pressKey(Key.Backspace) }
        app.waitForEditorText("")
        scene.waitForNoList("the line emptied")
        app.waitUntil("nothing held once the caret left the label") { synchronized(lists) { lists.last() } == null }
        scene.typeText("::note[")
        scene.waitForTheList("every note but the open one") { "Été à Paris" in it }
        assertTrue(scene.labels().none { it == "Projet secret" || it == "Coffre" }, "${scene.labels()}")
        assertTrue(synchronized(lists) { lists.last() }!!.none { it.uuid == secret })
    }

    @Test
    fun pictures() = runBlocking {
        theNotes()
        val out = File("build/editor-tables").apply { mkdirs() }
        val none = getString(Res.string.note_link_picker_none)
        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) for ((size, width) in listOf("desktop" to 720, "phone" to 360)) {
            val suffix = "$size-${theme.name.lowercase()}"
            val isPhone = size == "phone"
            app.type("")
            scene(width, height = if (isPhone) 640 else 420, density = 2f, theme = theme, isKeyboardOpen = if (isPhone) true else null).use { scene ->
                scene.focusAtTheEnd()
                scene.typeText("::note[Proj")
                app.waitForEditorText("::note[Proj")
                if (isPhone) app.waitUntil("the chips") { scene.renderFrame(); scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Projet secret" } == true } != null }
                else scene.waitForTheList("the notes of « Proj »") { "Projet secret" in it }
                scene.clockMillis += 1_000
                delay(100)
                scene.renderFrame()
                File(out, "link-suggest-proj-$suffix.png").writeBytes(scene.pngAtTheClock())
                scene.typeText("zinc")
                if (isPhone) app.waitUntil("no chip") { scene.renderFrame(); scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == none } == true } != null }
                else scene.waitForTheList("nothing matches") { none in it }
                scene.clockMillis += 1_000
                delay(100)
                scene.renderFrame()
                File(out, "link-suggest-empty-$suffix.png").writeBytes(scene.pngAtTheClock())
                scene.pressKey(Key.Escape)
            }
            screen = null
        }
    }
}
