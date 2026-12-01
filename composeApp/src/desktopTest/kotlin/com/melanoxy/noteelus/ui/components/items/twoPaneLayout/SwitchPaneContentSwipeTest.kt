package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SwitchPaneContentSwipeTest {

    private var screen: TestScene? = null

    @AfterTest
    fun tearDown() {
        screen?.close()
    }

    private fun hasTag(tag: String) = { node: androidx.compose.ui.semantics.SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.TestTag) == tag
    }

    private fun advanceAnimation(scene: TestScene) {
        repeat(6) {
            scene.clockMillis += 100L
            scene.renderFrame()
            Thread.sleep(16)
        }
    }

    @Test
    fun horizontalSwipeDoesNotSwitchPaneAndDoesNotConsumeInnerDrag_whileProgrammaticSwitchWorks() {
        var paneIndex by mutableIntStateOf(0)
        var editorInnerDragTotal = 0f
        var prettyInnerDragTotal = 0f

        val scene = TestScene(width = 400, height = 800) {
            SwitchPaneContent(
                modifier = Modifier.fillMaxSize(),
                index = paneIndex,
                firstContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("editor_pane")
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    editorInnerDragTotal += dragAmount
                                }
                            },
                    )
                },
                secondContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pretty_pane")
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    prettyInnerDragTotal += dragAmount
                                }
                            },
                    )
                },
            )
        }
        screen = scene
        Thread.sleep(50)
        advanceAnimation(scene)

        // Initially on Editor (index == 0)
        assertNotNull(scene.boundsOf(hasTag("editor_pane")))
        assertNull(scene.boundsOf(hasTag("pretty_pane")))

        // Swipe left across > 1/3 of screen width (340 -> 80 on 400px width)
        scene.touch(listOf(Offset(340f, 400f), Offset(80f, 400f)), steps = 12)
        advanceAnimation(scene)

        assertEquals(0, paneIndex)
        assertNotNull(scene.boundsOf(hasTag("editor_pane")), "Editor should stay displayed after horizontal swipe")
        assertNull(scene.boundsOf(hasTag("pretty_pane")), "Pretty view must not open from horizontal swipe")
        assertTrue(editorInnerDragTotal < -100f, "Inner horizontal drag on editor should not be intercepted (got $editorInnerDragTotal)")

        // Programmatic switch (button toggle) to Pretty View (index == 1)
        paneIndex = 1
        advanceAnimation(scene)

        assertNull(scene.boundsOf(hasTag("editor_pane")))
        assertNotNull(scene.boundsOf(hasTag("pretty_pane")))

        // Swipe right across > 1/3 of screen width (60 -> 320 on 400px width)
        scene.touch(listOf(Offset(60f, 400f), Offset(320f, 400f)), steps = 12)
        advanceAnimation(scene)

        assertEquals(1, paneIndex)
        assertNotNull(scene.boundsOf(hasTag("pretty_pane")), "Pretty view should stay displayed after horizontal swipe")
        assertNull(scene.boundsOf(hasTag("editor_pane")), "Editor must not open from horizontal swipe")
        assertTrue(prettyInnerDragTotal > 100f, "Inner horizontal drag on pretty view should not be intercepted (got $prettyInnerDragTotal)")

        // Programmatic switch (button toggle) back to Editor (index == 0)
        paneIndex = 0
        advanceAnimation(scene)

        assertNotNull(scene.boundsOf(hasTag("editor_pane")))
        assertNull(scene.boundsOf(hasTag("pretty_pane")))
    }
}
