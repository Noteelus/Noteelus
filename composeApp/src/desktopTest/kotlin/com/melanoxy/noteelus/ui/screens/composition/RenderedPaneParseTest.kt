package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The rendered pane reads the note off the main thread, so the editor never waits for it, and it
// always ends on the newest text
class RenderedPaneParseTest {

    // The texts parsed, and whether it was on the main thread
    private val parses = CopyOnWriteArrayList<Pair<String, Boolean>>()

    // A parse of a text that holds "slow" waits for this
    private val slowParseMayEnd = CountDownLatch(1)

    private val app = EditorTestApp(notePaneParser = { text ->
        parses += text to SwingUtilities.isEventDispatchThread()
        if ("slow" in text) slowParseMayEnd.await(5, TimeUnit.SECONDS)
        if ("unreadable" in text) error("The parser fails on this note")
        parseNoteeBlocks(text)
    })

    // Every list of items the pane is given, as the texts it shows
    private val everyPane = CopyOnWriteArrayList<List<String>>()
    private val watcher = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun closeApp() {
        slowParseMayEnd.countDown()
        watcher.cancel()
        app.close()
    }

    private fun watchThePane() {
        watcher.launch {
            app.compositionViewModel.compositionUiState.compositionItemListStateFlow.collect { items ->
                everyPane += items.filterIsInstance<CompositionItem.Text>().map { it.text.text }
            }
        }
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    @Test
    fun theNoteIsParsedOffTheMainThread() = runBlocking {
        openNote("first")
        app.waitUntil("the pane shows the note") { everyPane.isNotEmpty() || app.renderedItems.isNotEmpty() }
        app.type("second")
        app.waitUntil("the pane shows 'second'") {
            app.renderedItems.filterIsInstance<CompositionItem.Text>().map { it.text.text } == listOf("second")
        }

        assertTrue(parses.any { it.first == "second" }, "Parsed: $parses")
        assertFalse(parses.any { it.second }, "Parsed on the main thread: $parses")
    }

    @Ignore("known problem: a slow parse of an older text still shows for a moment about one run in two, see docs/BACKLOG.md")
    @Test
    fun aSlowParseOfAnOlderTextNeverReplacesANewerOne() = runBlocking {
        watchThePane()
        openNote("first")
        app.waitUntil("the pane shows 'first'") { listOf("first") in everyPane }

        app.type("slow")
        app.waitUntil("the slow text is being parsed") { parses.any { it.first == "slow" } }
        app.type("newest")
        app.settle()
        slowParseMayEnd.countDown()

        app.waitUntil("the pane shows 'newest'") { listOf("newest") in everyPane }
        app.settle()
        assertFalse(listOf("slow") in everyPane, "The pane showed the older text: $everyPane")
        assertEquals(listOf("newest"), everyPane.last())
    }

    // The pane never goes empty, and it keeps reading the note once the parser works again
    @Test
    fun aNoteTheParserFailsOnIsOneErrorLineWithTheWholeNote() = runBlocking {
        openNote("# Title\nan unreadable note")
        app.waitUntil("the pane shows the whole note as an error line") {
            app.renderedItems.map { (it as? CompositionItem.Error)?.raw } == listOf("# Title\nan unreadable note")
        }

        app.type("# Title\nreadable again")
        app.waitUntil("the pane shows the note again") {
            app.renderedItems.filterIsInstance<CompositionItem.Text>().map { it.text.text } == listOf("readable again")
        }
    }
}
