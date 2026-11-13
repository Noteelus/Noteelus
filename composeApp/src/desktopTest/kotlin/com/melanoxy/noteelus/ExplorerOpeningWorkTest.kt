@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WAIT = 15_000L
private const val BAR = "com.melanoxy.noteelus.ui.components.items.actionBar.DesktopActionBar"
private const val FRAMES = 30

// What each frame of the explorer's opening costs, with a long note open (docs/perf): the panel's
// width moves at every frame, and neither composes the left bar again nor reaches the editor's line
// numbers, each laid out on a width of its own. Counts on the test's own clock, never times
class ExplorerOpeningWorkTest {

    private val app = EditorTestApp()
    private val barCompositions = AtomicInteger()

    init {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (info.substringBefore(" (") == BAR) barCompositions.incrementAndGet()
            }
            override fun traceEventEnd() {}
        })
    }

    @AfterTest
    fun close() {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = false
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
            override fun traceEventEnd() {}
        })
        app.close()
    }

    private val isTheEditor = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("# Semaine chargée") == true
    }

    // The constraints each line number shown was last laid out with, by its text
    private fun TestScene.numberConstraints(): Map<String, Constraints> {
        val found = linkedMapOf<String, Constraints>()
        allBoundsOf { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text
            if (text != null && text.startsWith(" ") && text.trim().toIntOrNull() != null) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                layouts.firstOrNull()?.let { found[text] = it.layoutInput.constraints }
            }
            false
        }
        return found
    }

    // The long note open and at rest, then the three lines of the left bar clicked and thirty
    // frames of the opening drawn: what `during` reads at each of them
    private suspend fun open(atRest: (TestScene) -> Unit, during: (TestScene) -> Unit) {
        val note = AppWorkMeasureTest.richNote()
        val (projects, notes) = app.folder("Projets", "Semaine" to note)
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.ui { app.clickNote(projects, notes.single()) }
            app.waitForEditorText(note)
            app.waitUntil("the line numbers are drawn", WAIT) { screen.renderFrame(); screen.numberConstraints().size > 10 }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            screen.isDrawnByTheTestOnly = true
            screen.renderFrame()
            val widthAtRest = screen.boundsOf(isTheEditor)!!.width
            atRest(screen)
            screen.clickAt(21f, 24f)
            var narrowest = widthAtRest
            repeat(FRAMES) {
                screen.clockMillis += 16
                screen.renderFrame()
                narrowest = minOf(narrowest, screen.boundsOf(isTheEditor)!!.width)
                during(screen)
            }
            // The panel did open and push the editor: a click that missed would measure nothing
            assertTrue(narrowest < widthAtRest - 100, "the editor went from $widthAtRest to $narrowest px only")
        }
    }

    @Test
    fun theOpeningDoesNotComposeTheBarAgainAtEachFrame() = runBlocking {
        open(atRest = { barCompositions.set(0) }, during = {})
        // The click composes it (the panel's state changed), then no frame of the motion does:
        // read in composition, the width composed it at each of the thirty frames
        assertTrue(barCompositions.get() in 1..5, "the bar was composed ${barCompositions.get()} times over $FRAMES frames of its opening")
    }

    @Test
    fun theOpeningLaysOutNoLineNumberAgain() = runBlocking {
        var atRest = emptyMap<String, Constraints>()
        var frame = 0
        open(atRest = { atRest = it.numberConstraints() }, during = { screen ->
            frame++
            val now = screen.numberConstraints()
            // A number is laid out again when the width it is given changes: its own never does
            atRest.keys.intersect(now.keys).also { assertTrue(it.size > 5, "few numbers at frame $frame: ${now.keys}") }.forEach { number ->
                assertEquals(atRest[number], now[number], "line number «$number » was given another width at frame $frame")
            }
        })
    }
}
