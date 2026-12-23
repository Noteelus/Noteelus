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
import androidx.compose.ui.graphics.Color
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
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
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

    // Short settle: finishes fade-in / color / scroll animations while staying inside the 1s hold window
    private suspend fun settleActive() {
        repeat(2) {
            delay(40)
            screen.clockMillis += 400
            screen.renderFrame()
        }
    }

    // Idle settle: waits past the 1s auto-hide hold delay and finishes the 300ms fade-out animation
    private suspend fun settleIdle() {
        delay(1200)
        repeat(3) {
            delay(50)
            screen.clockMillis += 500
            screen.renderFrame()
        }
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Dossier", "Note" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("pane rendered") { app.renderedItems.isNotEmpty() }
        settleActive()
    }

    private fun scrollerBounds(isEditor: Boolean) = checkNotNull(
        screen.allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.config.getOrNull(SemanticsActions.ScrollBy) != null
        }.firstOrNull { (it.center.x < 400f) == isEditor }
    ) { "No scroller for isEditor=$isEditor" }

    private fun renderedThumbSpan(columnX: Int, trackTop: Int, trackBottom: Int): IntRange? {
        val pixels = Image.makeFromEncoded(screen.pngAtTheClock()).toComposeImageBitmap().toPixelMap()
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

    private fun renderedPixel(x: Int, y: Int): Color {
        val pixels = Image.makeFromEncoded(screen.pngAtTheClock()).toComposeImageBitmap().toPixelMap()
        return pixels[x, y]
    }

    private fun assertColorNear(actual: Color, expected: Color, label: String) {
        val diff = abs(actual.red - expected.red) + abs(actual.green - expected.green) + abs(actual.blue - expected.blue)
        assertTrue(diff < 0.12f, "$label: expected $expected, got $actual (diff=$diff)")
    }

    private fun IntRange.spanHeight(): Int = last - first + 1

    @Test
    fun scrollbarsHideWhenIdleAndHighlightInAccentColorOnHover() = runBlocking {
        openNote(heterogeneousNote)
        val editor = scrollerBounds(isEditor = true)
        val pane = scrollerBounds(isEditor = false)
        val editorX = 389
        val paneX = 789
        val editorTop = editor.top.toInt()
        val editorBottom = editor.bottom.toInt()
        val paneTop = pane.top.toInt() + 4
        val paneBottom = pane.bottom.toInt() - 4

        // Idle at rest: both scrollbars are hidden
        assertNull(renderedThumbSpan(editorX, editorTop, editorBottom), "Editor scrollbar must be hidden at rest")
        assertNull(renderedThumbSpan(paneX, paneTop, paneBottom), "Pane scrollbar must be hidden at rest")

        // Hover over Editor scrollbar: appears and uses the theme's accent color (Coral)
        screen.hoverAt(editorX.toFloat(), editorTop + 30f)
        settleActive()
        val editorSpan = assertNotNull(renderedThumbSpan(editorX, editorTop, editorBottom), "Editor scrollbar must appear on hover")
        assertColorNear(
            renderedPixel(editorX, (editorSpan.first + editorSpan.last) / 2),
            CoralOrangeColor,
            "Editor scrollbar hover color"
        )

        // Move away from Editor scrollbar and hover over Pretty view scrollbar
        screen.hoverAt(paneX.toFloat(), paneTop + 30f)
        settleActive()
        val paneSpan = assertNotNull(renderedThumbSpan(paneX, paneTop, paneBottom), "Pane scrollbar must appear on hover")
        assertColorNear(
            renderedPixel(paneX, (paneSpan.first + paneSpan.last) / 2),
            CoralOrangeColor,
            "Pane scrollbar hover color"
        )

        // Move away from both scrollbars and wait past idle delay: both disappear
        screen.hoverAt(200f, 200f)
        settleIdle()
        assertNull(renderedThumbSpan(editorX, editorTop, editorBottom), "Editor scrollbar must disappear after idle")
        assertNull(renderedThumbSpan(paneX, paneTop, paneBottom), "Pane scrollbar must disappear after idle")
    }

    @Test
    fun prettyViewScrollbarThumbStaysStableAndMonotonicWhileScrolling() = runBlocking {
        app.userPreferencesRepository.setScrollSync(false)
        openNote(heterogeneousNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        // Scroll steadily down to the bottom: scrollbar appears on scroll and never vanishes mid-scroll
        val firstPassSpans = mutableListOf<IntRange>()
        repeat(24) {
            screen.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null &&
                    node.boundsInRoot.center.x >= 400f
            }, 400f)
            settleActive()
            val span = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb must stay visible while scrolling (step $it)")
            firstPassSpans += span
        }

        // At the bottom, the thumb must reach the bottom of the track
        val bottomSpan = firstPassSpans.last()
        assertTrue(bottomSpan.last >= trackBottom - 4, "Thumb should reach track bottom ($trackBottom), got $bottomSpan")

        // Scroll back up once heights are cached: thumb height stays stable and position is monotonic
        val upSpans = mutableListOf<IntRange>()
        repeat(24) {
            screen.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null &&
                    node.boundsInRoot.center.x >= 400f
            }, -400f)
            settleActive()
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

        // Once scrolling stops, the scrollbar fades out completely
        settleIdle()
        assertNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane scrollbar must auto-hide after scrolling stops")
    }

    @Test
    fun prettyViewScrollbarDragLocksToCursorWithAccentColorAndLeavesEditorStill() = runBlocking {
        openNote(heterogeneousNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        // Hover to reveal thumb, then grab and drag
        screen.hoverAt(thumbX.toFloat(), trackTop + 20f)
        settleActive()
        val initialSpan = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Pane thumb must appear on hover")
        val initialHeight = initialSpan.spanHeight()
        val startY = (initialSpan.first + initialSpan.last) / 2f
        val grabOffset = startY - initialSpan.first

        screen.press(Offset(thumbX.toFloat(), startY))
        settleActive()

        val targetEndY = trackBottom - (initialHeight - grabOffset)
        val steps = 16
        var prevY = startY
        for (step in 1..steps) {
            val y = startY + (targetEndY - startY) * (step.toFloat() / steps)
            screen.moveHeld(Offset(thumbX.toFloat(), prevY), Offset(thumbX.toFloat(), y), steps = 2)
            prevY = y
            settleActive()
            val span = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Thumb vanished during drag at step $step")
            val expectedTop = (y - grabOffset).toInt().coerceIn(trackTop, trackBottom - initialHeight + 1)
            assertTrue(
                abs(span.first - expectedTop) <= 3,
                "Thumb top (${span.first}) detached from cursor target ($expectedTop) at step $step"
            )
            assertTrue(
                abs(span.spanHeight() - initialHeight) <= 1,
                "Thumb height changed during drag: expected $initialHeight, got ${span.spanHeight()} at step $step"
            )
            assertColorNear(
                renderedPixel(thumbX, (span.first + span.last) / 2),
                CoralOrangeColor,
                "Pane thumb color while dragging (step $step)"
            )
        }
        screen.release(Offset(thumbX.toFloat(), targetEndY))
        settleActive()

        val endRow = screen.fullBoundsOf { node ->
            (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "r12-40" } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == "r12-40") &&
                node.boundsInRoot.center.x >= 400f
        }
        assertNotNull(endRow, "Dragging pane scrollbar to bottom should reveal last table row r12-40")

        val editor = scrollerBounds(isEditor = true)
        val line1 = screen.fullBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == " 1" } == true &&
                node.boundsInRoot.center.x < 400f
        }
        assertNotNull(line1, "Editor should remain at line 1 when dragging pane scrollbar")
        assertTrue(line1.top >= editor.top - 2f && line1.bottom <= editor.bottom, "Editor line 1 should stay visible at $line1 (editor $editor)")
    }

    @Test
    fun editorScrollbarDragLocksToCursorWithAccentColorAndLeavesPaneStill() = runBlocking {
        openNote(heterogeneousNote)

        val editor = scrollerBounds(isEditor = true)
        val thumbX = 389
        val trackTop = editor.top.toInt()
        val trackBottom = editor.bottom.toInt()

        screen.hoverAt(thumbX.toFloat(), trackTop + 20f)
        settleActive()
        val initialSpan = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Editor thumb must appear on hover")
        val initialHeight = initialSpan.spanHeight()
        val startY = (initialSpan.first + initialSpan.last) / 2f
        val grabOffset = startY - initialSpan.first

        screen.press(Offset(thumbX.toFloat(), startY))
        settleActive()

        val targetEndY = trackBottom - (initialHeight - grabOffset)
        val steps = 16
        var prevY = startY
        for (step in 1..steps) {
            val y = startY + (targetEndY - startY) * (step.toFloat() / steps)
            screen.moveHeld(Offset(thumbX.toFloat(), prevY), Offset(thumbX.toFloat(), y), steps = 2)
            prevY = y
            settleActive()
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
            assertColorNear(
                renderedPixel(thumbX, (span.first + span.last) / 2),
                CoralOrangeColor,
                "Editor thumb color while dragging (step $step)"
            )
        }
        screen.release(Offset(thumbX.toFloat(), targetEndY))
        settleActive()

        val pane = scrollerBounds(isEditor = false)
        val bloc1 = screen.fullBoundsOf { node ->
            (node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Bloc 1" } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == "Bloc 1") &&
                node.boundsInRoot.center.x >= 400f
        }
        assertNotNull(bloc1, "Dragging editor scrollbar should leave pane at Bloc 1")
        assertTrue(bloc1.top >= pane.top - 2f && bloc1.bottom <= pane.bottom, "Bloc 1 should remain visible at $bloc1 (pane $pane)")
        Unit
    }

    @Test
    fun shortNoteHidesBothScrollbarsEvenOnHover() = runBlocking {
        openNote("# Courte\n\nJuste deux lignes.")

        val editor = scrollerBounds(isEditor = true)
        val pane = scrollerBounds(isEditor = false)

        screen.hoverAt(389f, editor.top + 20f)
        settleActive()
        assertNull(renderedThumbSpan(389, editor.top.toInt(), editor.bottom.toInt()), "Short note should not show editor scrollbar")

        screen.hoverAt(789f, pane.top + 20f)
        settleActive()
        assertNull(renderedThumbSpan(789, pane.top.toInt() + 4, pane.bottom.toInt() - 4), "Short note should not show pane scrollbar")
    }

    @Test
    fun referenceNoteScrollbarStaysStableOnWheelAndDragReversal() = runBlocking {
        val referenceNote = java.io.File("../docs/notee1/final-reference-note.md").readText()
        app.userPreferencesRepository.setScrollSync(false)
        openNote(referenceNote)

        val pane = scrollerBounds(isEditor = false)
        val thumbX = 789
        val trackTop = pane.top.toInt() + 4
        val trackBottom = pane.bottom.toInt() - 4

        val firstPass = mutableListOf<IntRange>()
        repeat(20) {
            screen.wheelAt(pane.center.x, pane.center.y, deltaY = 5f)
            settleActive()
            firstPass += assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Reference note thumb must appear on wheel step $it")
        }

        val firstHeights = firstPass.map { it.spanHeight() }
        val ratio = firstHeights.max().toFloat() / firstHeights.min().coerceAtLeast(1)
        assertTrue(
            ratio <= 1.35f,
            "First-pass thumb height should not swing wildly on reference note: min=${firstHeights.min()} max=${firstHeights.max()} heights=$firstHeights"
        )

        val beforeDrag = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        val h = beforeDrag.spanHeight()
        val startY = (beforeDrag.first + beforeDrag.last) / 2f
        val grabOffset = startY - beforeDrag.first
        screen.press(Offset(thumbX.toFloat(), startY))
        settleActive()

        val downY = (trackBottom - h).toFloat().coerceAtLeast(startY + 40f)
        screen.moveHeld(Offset(thumbX.toFloat(), startY), Offset(thumbX.toFloat(), downY), steps = 8)
        settleActive()
        val atDown = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        assertTrue(abs(atDown.spanHeight() - h) <= 1, "Thumb height changed dragging down: expected $h got ${atDown.spanHeight()}")
        assertTrue(abs(atDown.first - (downY - grabOffset).toInt()) <= 3, "Thumb missed down target: $atDown vs ${(downY - grabOffset).toInt()}")

        val backUpY = trackTop + grabOffset + 20f
        screen.moveHeld(Offset(thumbX.toFloat(), downY), Offset(thumbX.toFloat(), backUpY), steps = 8)
        settleActive()
        val atUp = assertNotNull(renderedThumbSpan(thumbX, trackTop, trackBottom))
        assertTrue(abs(atUp.spanHeight() - h) <= 1, "Thumb height changed dragging back up: expected $h got ${atUp.spanHeight()}")
        assertTrue(abs(atUp.first - (backUpY - grabOffset).toInt()) <= 3, "Thumb missed back-up target: $atUp vs ${(backUpY - grabOffset).toInt()}")

        screen.release(Offset(thumbX.toFloat(), backUpY))
        screen.hoverAt(200f, 200f)
        settleIdle()
        assertNull(renderedThumbSpan(thumbX, trackTop, trackBottom), "Reference note scrollbar must auto-hide after drag finishes")
    }
}
