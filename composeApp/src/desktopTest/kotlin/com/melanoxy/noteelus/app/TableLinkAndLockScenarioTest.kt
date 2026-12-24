package com.melanoxy.noteelus.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_color_red
import com.melanoxy.noteelus.core.resources.composition_table_colour
import com.melanoxy.noteelus.core.resources.lock_title
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Long enough for a busy machine: each wait ends as soon as what it waits for is there
private const val WAIT = 10_000L

// One sitting through the whole window, as the owner would have it: two cells of a table coloured
// in the rendered pane, a key typed in one of them, a link made from a word of a paragraph, the app
// locked and opened again with its password, then the link undone. The note's exact text is checked
// after each step, and nothing of the note is in the composition while the app is locked
class TableLinkAndLockScenarioTest {

    private val app = EditorTestApp()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val password = "pain-et-lait"

    // The links a click opened: none here, a click on the paragraph lands before its link
    private val opened = CopyOnWriteArrayList<String>()
    private val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private val note = "voir le site\n\n| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"

    private fun TestScene.cell(shown: String) = texts.first { it.first == shown }.second

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun isDescribed(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
    }

    // Every node of every layer, the popups' too, that holds the text in any of its properties. A
    // property's value can be an object with no text of its own, printed with numbers the JVM draws
    // at each run (« TextStringSimpleNode$$Lambda$1787/0x00000070014fd4f8@4dcfd4b6 »: 29 of them on
    // the lock screen): « 125 » was found in one of them now and then, once in five runs after K2
    // moved the lambdas' numbers (13 November). Those numbers are taken out before the text is looked for
    private fun TestScene.nodesHolding(text: String): Int = holdersOf(text).size

    private val identityNumbers = Regex("""\$\${'$'}Lambda\${'$'}?\d*(/0x[0-9a-f]+)?|@[0-9a-f]+""")

    // What holds the text, for the message of a failure: the property and its value
    private fun TestScene.holdersOf(text: String): List<String> {
        val holders = mutableListOf<String>()
        allBoundsOf { node ->
            node.config.forEach { (key, value) ->
                val shown = value.toString().replace(identityNumbers, "")
                if (shown.contains(text)) holders += "${key.name}=$shown"
            }
            false
        }
        return holders
    }

    // The menu fades out with the scene's clock, which only moves when a check moves it
    private suspend fun TestScene.waitForTheMenuToGo() {
        app.waitUntil("the menu is gone", WAIT) {
            clockMillis += 100
            popupCount == 0
        }
    }

    // The link field is a popup: it takes the keys, and the text under it keeps its own focus
    private val TestScene.linkField get() = topFocusedFieldText.takeIf { layerCount > 1 }

    @Test
    fun cellsColouredAKeyTypedALinkMadeTheAppLockedAndOpenedThenTheLinkUndone() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val (folder, notes) = app.folder("Projets", "Courses" to note)
        val noteId = notes.single().id

        TestScene {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                App(AppConfiguration(800.dp, 600.dp))
            }
        }.use { screen ->
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(note)
            app.waitUntil("the table is drawn in the pane", WAIT) { screen.texts.any { it.first == "Musée" } }
            app.settle()

            // Two cells selected in the pane, coloured red from the selection's menu, as one step
            screen.drag(screen.cell("Musée").center, screen.cell("12").center)
            app.waitUntil("the anchor has the focus, it shows '${screen.focusedFieldText}'", WAIT) { screen.focusedFieldText == "Musée" }
            app.settle()
            val colour = getString(Res.string.composition_table_colour)
            val red = getString(Res.string.composition_graph_color_red)
            val anchor = screen.textFields.first { it.first == "Musée" }.second
            screen.rightClickAt(anchor.x, anchor.y)
            app.waitUntil("the selection's menu is open", WAIT) { screen.popupTexts.any { it.first == colour } }
            screen.clickOn(isText(colour))
            app.waitUntil("the colours are open", WAIT) { screen.boundsOf(isDescribed(red)) != null }
            screen.clickOn(isDescribed(red))
            val coloured = note.replace("| Musée | 12 |", "| Musée {bg=red} | 12 {bg=red} |")
            app.waitForEditorText(coloured)
            screen.waitForTheMenuToGo()

            // A key typed in one of them keeps its colour
            screen.clickAt(screen.cell("12").center.x, screen.cell("12").center.y)
            app.waitUntil("the cell has the focus, it shows '${screen.focusedFieldText}'", WAIT) { screen.focusedFieldText == "12" }
            screen.typeText("5")
            val typed = coloured.replace("| 12 {bg=red} |", "| 125 {bg=red} |")
            app.waitForEditorText(typed)
            app.settle()

            // The word « site » of the paragraph, selected in the pane, becomes a link with Cmd+K
            val paragraph = screen.texts.first { it.first == "voir le site" }.second
            screen.clickAt(paragraph.right - 2, paragraph.bottom - 4)
            app.waitUntil("the paragraph has the focus, the focus shows '${screen.focusedFieldText}'", WAIT) {
                screen.focusedFieldText == "voir le site" && app.noteRepository.noteEditorSession.paneFocus != null
            }
            screen.selectInFocusedField(8, 12)
            screen.renderFrame()
            app.waitUntil("the pane selects « site »", WAIT) { screen.focusedFieldSelection == TextRange(8, 12) }
            app.settle()
            screen.pressKey(Key.K, withCommandKey = true)
            screen.renderFrame()
            app.waitUntil("the link field is open and empty, it shows '${screen.linkField}'", WAIT) { screen.linkField == "" }
            screen.typeText("example.com")
            app.waitUntil("the link field shows the address, it shows '${screen.linkField}'", WAIT) { screen.linkField == "example.com" }
            screen.pressKey(Key.Enter)
            val linked = typed.replace("voir le site", "voir le [site](https://example.com)")
            app.waitForEditorText(linked)
            app.waitUntil("the link field is closed", WAIT) { screen.layerCount == 1 }
            app.settle()

            // The padlock, once a password is set: the window is the lock screen alone, and the note
            // is saved as it is
            assertTrue(screen.nodesHolding("125") > 0, "the check below sees the note's text while it is on screen")
            assertTrue(lock.setPassword(password, lockNow = false))
            app.ui { lock.onPadlock() }
            val title = getString(Res.string.lock_title)
            app.waitUntil("the lock screen", WAIT) { screen.texts.any { it.first == title } }
            app.settle()
            for (part in listOf("voir le", "example.com", "Musée", "125", "Café", "Quoi", "Courses", "Projets")) {
                assertEquals(0, screen.nodesHolding(part), "« $part » is still composed under the lock: ${screen.holdersOf(part)}")
            }
            assertEquals(1, screen.textFields.size, "only the password field")
            app.waitForDatabaseText(noteId, linked)
            assertEquals(linked, app.editorText)

            // The password opens the app again on the same note, as it was
            val field = screen.textFields.single().second
            screen.clickAt(field.x, field.y)
            screen.typeText(password)
            app.waitUntil("the password is typed", WAIT) { screen.textFields.single().first.length == password.length }
            screen.pressKey(Key.Enter)
            app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
            app.waitUntil("the table is back in the pane", WAIT) { screen.texts.any { it.first == "Musée" } }
            assertEquals(linked, app.editorText)
            app.settle()

            // Annuler in the paragraph takes the link away, and only the link
            val back = screen.texts.first { it.first == "voir le site" }.second
            screen.clickAt(back.left + 3, back.center.y)
            app.waitUntil("the paragraph has the focus again, the focus shows '${screen.focusedFieldText}'", WAIT) {
                screen.focusedFieldText == "voir le site" && app.noteRepository.noteEditorSession.paneFocus != null
            }
            screen.pressKey(Key.Z, withCommandKey = true)
            app.waitForEditorText(typed)
            app.settle()
            assertEquals(typed, app.editorText)
            app.waitForDatabaseText(noteId, typed)
            assertEquals(emptyList<String>(), opened.toList(), "a click opened a link")
        }
    }
}
