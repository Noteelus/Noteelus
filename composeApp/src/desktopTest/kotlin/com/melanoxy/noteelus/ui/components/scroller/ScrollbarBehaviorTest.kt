package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScrollbarBehaviorTest {

    private val app = EditorTestApp()

    private val screen = TestScene {
        NoteeTheme {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                val preferences by app.userPreferencesRepository.userPreferencesFlow.collectAsState(null)
                val sync = rememberScrollSync(isOn = preferences?.scrollSync ?: true)
                ScrollSyncEffect(sync)
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        EditorScreen(
                            editorUiState = app.editorViewModel.editorUiState,
                            onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                            onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                            scrollSync = sync,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        CompositionScreen(app.compositionViewModel.compositionUiState, scrollSync = sync)
                    }
                }
            }
        }
    }

    @AfterTest
    fun closeApp() {
        screen.close()
        app.close()
    }

    // Heterogeneous note: short titles, empty lines, paragraphs, 12- and 40-row tables, graphs, and pictures
    private val heterogeneousNote = (1..12).joinToString("\n\n") { block ->
        val tall = when (block % 3) {
            0 -> "| a | b |\n|---|---|\n" + (1..if (block == 12) 40 else 12).joinToString("\n") { "| r$block-$it | $it |" }
            1 -> "```graph-line Courbe $block\nx: [1, 2, 3, 4]\ny: [3, 1, 4, 2]\n```"
            else -> "![photo $block](absente-$block.png)"
        }
        "# Bloc $block\n\n\n\nTexte $block\n\n$tall"
    }

    private suspend fun settle() {
        repeat(3) {
            delay(80)
            screen.clockMillis += 1_000
            screen.renderFrame()
        }
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Dossier", "Note" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("pane rendered") { app.renderedItems.isNotEmpty() }
        settle()
    }

    private fun scrollerBounds(isEditor: Boolean) = checkNotNull(
        screen.allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.config.getOrNull(SemanticsActions.ScrollBy) != null
        }.firstOrNull { (it.center.x < 400f) == isEditor }
    ) { "No scroller for isEditor=$isEditor" }

    // Finds the vertical pixel span (topY..bottomY) of the rendered scrollbar thumb in the given x column
    // by comparing against the card background colour (SnowWhite #FCFCFD in Light theme).
    private fun renderedThumbSpan(columnX: Int, trackTop: Int, trackBottom: Int): IntRange? {
        val pixels = Image.makeFromEncoded(screen.pngAtTheClock()).toComposeImageBitmap().toPixelMap()
        // SnowWhite card background (#FCFCFD)
        val bgR = 0xfc / 255f
        val bgG = 0xfc / 255f
        val bgB = 0xfd / 255f
        var first = -1
        var last = -1
        for (y in trackTop..trackBottom) {
            val c = pixels[columnX, y]
            val diff = abs(c.red - bgR) + abs(c.green - bgG) + abs(c.blue - bgB)
            if (diff > 0.08f) {
                if (first < 0) first = y
                last = y
            }
        }
        return if (first >= 0) first..last else null
    }

    private fun IntRange.spanHeight(): Int = last - first + 1

    @Test
    fun prettyViewScrollbarThumbStaysStableAndMonotonicWhileScrolling() = runBlocking {
        app.userPreferencesRepository.setScrollSync(false)
        openNote(heterogeneousNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789 // center of the 6dp visual pill at right edge of Card (800 - 4 - 4 - 3)
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        val firstPassSpans = mutableListOf<IntRange>()
        val initialSpan = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb must be visible at top")
        assertTrue(initialSpan.first <= trackTop + 4, "Thumb should start at track top ($trackTop), got $initialSpan")
        firstPassSpans += initialSpan

        // Scroll steadily down to the bottom
        repeat(24) {
            screen.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null &&
                    node.boundsInRoot.center.x >= 400f
            }, 400f)
            settle()
            val span = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb vanished on step $it")
            firstPassSpans += span
        }

        // At the bottom, the thumb must reach the bottom of the track
        val bottomSpan = firstPassSpans.last()
        assertTrue(bottomSpan.last >= trackBottom - 4, "Thumb should reach track bottom ($trackBottom), got $bottomSpan")

        // Now scroll back up and down once heights are cached: thumb height must not oscillate
        // and thumb position must be strictly monotonic in the scroll direction.
        val upSpans = mutableListOf<IntRange>()
        repeat(24) {
            screen.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null &&
                    node.boundsInRoot.center.x >= 400f
            }, -400f)
            settle()
            upSpans += assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb vanished scrolling up at step $it")
        }

        val upHeights = upSpans.map { it.spanHeight() }
        val heightDelta = upHeights.max() - upHeights.min()
        assertTrue(
            heightDelta <= 3,
            "Cached pane thumb height must stay stable across heterogeneous blocks, got min=${upHeights.min()} max=${upHeights.max()} ($upHeights)"
        )
        for (i in 1 until upSpans.size) {
            assertTrue(
                upSpans[i].first <= upSpans[i - 1].first + 1,
                "Thumb jumped downwards while scrolling up: step ${i - 1}=${upSpans[i - 1]} -> step $i=${upSpans[i]}"
            )
        }
        assertTrue(upSpans.last().first <= trackTop + 4, "Thumb should return to track top ($trackTop), got ${upSpans.last()}")
    }

    @Test
    fun prettyViewScrollbarDragLocksToCursorWithConstantHeightAndSyncsEditor() = runBlocking {
        openNote(heterogeneousNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        val initialSpan = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb must be visible")
        val initialHeight = initialSpan.spanHeight()
        val startY = (initialSpan.first + initialSpan.last) / 2f
        val grabOffset = startY - initialSpan.first

        // Press on thumb and drag smoothly down to near the bottom of the track
        screen.press(Offset(thumbX.toFloat(), startY))
        settle()

        val dragSpans = mutableListOf<IntRange>()
        val targetEndY = trackBottom - (initialHeight - grabOffset)
        val steps = 16
        var prevY = startY
        for (step in 1..steps) {
            val y = startY + (targetEndY - startY) * (step.toFloat() / steps)
            screen.moveHeld(Offset(thumbX.toFloat(), prevY), Offset(thumbX.toFloat(), y), steps = 2)
            prevY = y
            settle()
            val span = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Thumb vanished during drag at step $step")
            dragSpans += span
            val expectedTop = (y - grabOffset).toInt().coerceIn(trackTop, trackBottom - initialHeight + 1)
            assertTrue(
                abs(span.first - expectedTop) <= 3,
                "Thumb top (${span.first}) detached from cursor target ($expectedTop) at step $step"
            )
            assertTrue(
                abs(span.spanHeight() - initialHeight) <= 1,
                "Thumb height changed during drag: expected $initialHeight, got ${span.spanHeight()} at step $step"
            )
        }
        screen.release(Offset(thumbX.toFloat(), targetEndY))
        settle()

        // Pane must have reached the end of the note, and editor must have followed
        val endRow = screen.fullBoundsOf { node ->
            (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "r12-40" } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == "r12-40") &&
                node.boundsInRoot.center.x >= 400f
        }
        assertNotNull(endRow, "Dragging pane scrollbar to bottom should reveal last table row r12-40")

        // Check editor followed down (line 1 is scrolled out above the editor top)
        val editor = scrollerBounds(isEditor = true)
        val line1 = screen.fullBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == " 1" } == true &&
                node.boundsInRoot.center.x < 400f
        }
        assertTrue(line1 == null || line1.bottom < editor.top, "Editor should have followed pane drag to the bottom")
    }

    @Test
    fun editorScrollbarDragLocksToCursorAndSyncsPane() = runBlocking {
        openNote(heterogeneousNote)

        val editor = scrollerBounds(isEditor = true)
        val thumbX = 393 // center of the 6dp visual pill at right edge of Editor (400 - 4 - 3)
        val trackTop = editor.top.toInt()
        val trackBottom = editor.bottom.toInt()

        val initialSpan = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Editor thumb must be visible")
        val initialHeight = initialSpan.spanHeight()
        val startY = (initialSpan.first + initialSpan.last) / 2f
        val grabOffset = startY - initialSpan.first

        screen.press(Offset(thumbX.toFloat(), startY))
        settle()

        val targetEndY = trackBottom - (initialHeight - grabOffset)
        val steps = 16
        var prevY = startY
        for (step in 1..steps) {
            val y = startY + (targetEndY - startY) * (step.toFloat() / steps)
            screen.moveHeld(Offset(thumbX.toFloat(), prevY), Offset(thumbX.toFloat(), y), steps = 2)
            prevY = y
            settle()
            val span = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Editor thumb vanished at step $step")
            val expectedTop = (y - grabOffset).toInt().coerceIn(trackTop, trackBottom - initialHeight + 1)
            assertTrue(
                abs(span.first - expectedTop) <= 3,
                "Editor thumb top (${span.first}) detached from cursor ($expectedTop) at step $step"
            )
            assertTrue(
                abs(span.spanHeight() - initialHeight) <= 1,
                "Editor thumb height changed during drag: expected $initialHeight, got ${span.spanHeight()}"
            )
        }
        screen.release(Offset(thumbX.toFloat(), targetEndY))
        settle()

        // Both Editor and Pretty view should be at the end
        val endRow = screen.fullBoundsOf { node ->
            (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "r12-40" } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == "r12-40") &&
                node.boundsInRoot.center.x >= 400f
        }
        assertNotNull(endRow, "Dragging editor scrollbar to bottom should sync pane to r12-40")
        Unit
    }

    @Test
    fun shortNoteHidesBothScrollbars() = runBlocking {
        openNote("# Courte\n\nJuste deux lignes.")

        val editor = scrollerBounds(isEditor = true)
        val pane = scrollerBounds(isEditor = false)

        assertNull(renderedThumbSpan(393, editor.top.toInt(), editor.bottom.toInt()), "Short note should not show editor scrollbar")
        assertNull(renderedThumbSpan(789, pane.top.toInt() + 4, pane.bottom.toInt() - 4), "Short note should not show pane scrollbar")
    }

    @Test
    fun referenceNoteScrollbarStaysStableOnFirstPassAndDragReversal() = runBlocking {
        val referenceNote = java.io.File("../docs/notee1/final-reference-note.md").readText()
        app.userPreferencesRepository.setScrollSync(false)
        openNote(referenceNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        val firstPass = mutableListOf<IntRange>()
        firstPass += assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Reference note pane thumb must be visible")

        repeat(20) {
            screen.wheelAt(pane.center.x, pane.center.y, deltaY = 5f)
            settle()
            firstPass += assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Reference note thumb vanished on wheel step $it")
        }

        val firstHeights = firstPass.map { it.spanHeight() }
        val ratio = firstHeights.max().toFloat() / firstHeights.min().coerceAtLeast(1)
        assertTrue(
            ratio <= 1.35f,
            "First-pass thumb height should not swing wildly on reference note: min=${firstHeights.min()} max=${firstHeights.max()} heights=$firstHeights"
        )

        // Grab thumb, drag down then back up without releasing: height must stay constant and thumb must follow cursor both ways
        val beforeDrag = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        val h = beforeDrag.spanHeight()
        val startY = (beforeDrag.first + beforeDrag.last) / 2f
        val grabOffset = startY - beforeDrag.first
        screen.press(Offset(thumbX.toFloat(), startY))
        settle()

        val downY = (trackBottom - h).toFloat().coerceAtLeast(startY + 40f)
        screen.moveHeld(Offset(thumbX.toFloat(), startY), Offset(thumbX.toFloat(), downY), steps = 8)
        settle()
        val atDown = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        assertTrue(abs(atDown.spanHeight() - h) <= 1, "Thumb height changed dragging down: expected $h got ${atDown.spanHeight()}")
        assertTrue(abs(atDown.first - (downY - grabOffset).toInt()) <= 3, "Thumb missed down target: $atDown vs ${(downY - grabOffset).toInt()}")

        val backUpY = trackTop + grabOffset + 20f
        screen.moveHeld(Offset(thumbX.toFloat(), downY), Offset(thumbX.toFloat(), backUpY), steps = 8)
        settle()
        val atUp = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        assertTrue(abs(atUp.spanHeight() - h) <= 1, "Thumb height changed dragging back up: expected $h got ${atUp.spanHeight()}")
        assertTrue(abs(atUp.first - (backUpY - grabOffset).toInt()) <= 3, "Thumb missed back-up target: $atUp vs ${(backUpY - grabOffset).toInt()}")

        screen.release(Offset(thumbX.toFloat(), backUpY))
        settle()
    }
}
