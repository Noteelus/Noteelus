@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterialApi::class)

package com.melanoxy.noteelus.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.MutableWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalDrawer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// How far the bottom bar slides down into the strip under a gesture bar, how far the drawer reaches
// down over it, and what the layout does with both. The scene is 800 by 600 at one pixel to the dp
class BarSlideTest {

    // The pure computation: the strip's height, what the system says is tappable in it, the keyboard

    @Test
    fun aGestureBarOfEveryHeightLeavesTheBarItsBottomOnTheHandleTop() {
        // The handle's top is 14 dp up, or the middle of a strip taller than 24 dp, plus 2: a strip
        // of 14 dp or less has no room to give
        assertEquals(0.dp, barSlide(navigationBottom = 8.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
        assertEquals(2.dp, barSlide(navigationBottom = 16.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
        assertEquals(10.dp, barSlide(navigationBottom = 24.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
        assertEquals(14.dp, barSlide(navigationBottom = 32.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
        assertEquals(22.dp, barSlide(navigationBottom = 48.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
    }

    @Test
    fun threeButtonsAreDrawnInTheStripSoTheBarStaysAboveThem() {
        // A strip as tall as a gesture bar, with buttons in it: the strip's height tells nothing
        listOf(24.dp, 32.dp, 48.dp).forEach { height ->
            assertEquals(0.dp, barSlide(navigationBottom = height, tappableBottom = height, imeBottom = 0.dp), "buttons $height")
        }
    }

    @Test
    fun withoutAStripThereIsNothingToSlideInto() {
        assertEquals(0.dp, barSlide(navigationBottom = 0.dp, tappableBottom = 0.dp, imeBottom = 0.dp))
        assertEquals(0.dp, barSlide(navigationBottom = 0.dp, tappableBottom = 0.dp, imeBottom = 300.dp))
    }

    @Test
    fun theKeyboardOpenTakesTheBarOnItsTopAsToday() {
        assertEquals(0.dp, barSlide(navigationBottom = 24.dp, tappableBottom = 0.dp, imeBottom = 300.dp))
        // Just as high as the strip: the bar is on it already
        assertEquals(0.dp, barSlide(navigationBottom = 24.dp, tappableBottom = 0.dp, imeBottom = 24.dp))
    }

    // The bar's bottom edge, as high above the screen's bottom as the strip or the keyboard puts it:
    // it must never jump while the keyboard opens and closes, whatever frame is drawn
    @Test
    fun theBarsBottomRisesWithTheKeyboardWithoutAJump() {
        listOf(16, 24, 32, 48).forEach { strip ->
            var previous = -1f
            for (keyboard in 0..400) {
                val navigation = strip.dp
                val ime = keyboard.dp
                val slide = barSlide(navigation, tappableBottom = 0.dp, imeBottom = ime)
                // What the window pads (the strip or the keyboard, the taller), less what the bar slides into
                val bottomEdge = (maxOf(navigation, ime) - slide).value
                assertTrue(bottomEdge >= previous, "the bar went down as the keyboard rose: strip $strip, keyboard $keyboard")
                assertTrue(previous < 0f || bottomEdge - previous <= 1f, "the bar jumped by ${bottomEdge - previous} dp: strip $strip, keyboard $keyboard")
                assertTrue(bottomEdge >= minOf(strip.toFloat(), handleTop(navigation).value), "the bar is over the handle: strip $strip, keyboard $keyboard")
                assertTrue(slide >= 0.dp && slide <= strip.dp)
                previous = bottomEdge
            }
        }
    }

    // The layout: the drawer's container with a note over the bottom bar in it, the way the screen
    // puts them, under the insets of a phone: the strip's, what is pressed in it, and the keyboard's,
    // the last one moved by the test as the system animates it. The scene is 800 by 600; the bar is
    // 50 dp tall

    private class Screen(strip: Int, tappable: Int = 0, keyboard: Int = 0, drawerIsOpen: Boolean = false) {
        // Réglages holding the strip over the bar
        var holdsTheStrip by mutableStateOf(false)
        var clicks = 0
        private val navigationBars = WindowInsets(bottom = strip.dp)
        private val ime = MutableWindowInsets(WindowInsets(bottom = keyboard.dp))
        private val backdrop = NavigationBarBackdrop(navigationBars, WindowInsets(bottom = tappable.dp), ime)
        private val drawerState = DrawerState(if (drawerIsOpen) DrawerValue.Open else DrawerValue.Closed)
        val scene = TestScene(width = 800, height = 600) {
            CompositionLocalProvider(LocalNavigationBarBackdrop provides backdrop) {
                BehindTheNavigationBar(Color.Black)
                if (holdsTheStrip) BehindTheNavigationBar(Color.White, layer = 1)
                // As App pads the screens by the strip or the keyboard, then the drawer's container
                Box(Modifier.fillMaxSize().windowInsetsPadding(navigationBars.union(ime))) {
                    ModalDrawer(
                        modifier = Modifier.fillMaxSize().reachingTheBottomEdge(backdrop).clipToBounds(),
                        drawerState = drawerState,
                        drawerContent = {
                            Box(Modifier.fillMaxSize().semantics { testTag = "panel" }) {
                                Box(Modifier.clearOfTheBottomEdge(backdrop).fillMaxSize().semantics { testTag = "explorer" })
                            }
                        },
                        content = {
                            Column(Modifier.slidingIntoTheNavigationStrip(backdrop)) {
                                Box(Modifier.weight(1f).fillMaxWidth().semantics { testTag = "pane" })
                                Box(Modifier.fillMaxWidth().height(50.dp).semantics { testTag = "bar" }.clickable { clicks++ })
                            }
                        },
                    )
                }
            }
        }

        fun keyboard(height: Int) {
            ime.insets = WindowInsets(bottom = height.dp)
        }

        private fun tagged(tag: String): (SemanticsNode) -> Boolean = { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

        private fun boundsOf(tag: String): Rect {
            scene.renderFrame()
            return scene.fullBoundsOf(tagged(tag))!!
        }

        fun pane() = boundsOf("pane")
        fun bar() = boundsOf("bar")
        fun panel() = boundsOf("panel")
        fun explorer() = boundsOf("explorer")

        // To the end of the fade the bar goes up and down with
        fun settle() {
            repeat(20) {
                scene.clockMillis += 50
                scene.renderFrame()
                Thread.sleep(10)
            }
        }
    }

    private fun on(strip: Int, tappable: Int = 0, keyboard: Int = 0, drawerIsOpen: Boolean = false, test: Screen.() -> Unit) {
        val screen = Screen(strip, tappable, keyboard, drawerIsOpen)
        screen.scene.use { screen.test() }
    }

    @Test
    fun withGesturesTheBarSitsOnTheHandleTopAndTheNoteTakesTheHeightWon() {
        // Today, and what three buttons give: the bar above a 24 dp strip
        var heightToday = 0f
        on(strip = 24, tappable = 24) {
            heightToday = pane().height
            assertEquals(600f - 24f, bar().bottom)
        }

        on(strip = 24) {
            assertEquals(600f - HandleTop.value, bar().bottom, "the bar's bottom edge is on the handle's top")
            assertEquals(50f, bar().height)
            assertEquals(heightToday + 10f, pane().height, "the note is taller by what the bar slid")
            assertEquals(pane().bottom, bar().top, "no gap between the note and the bar")
        }
    }

    @Test
    fun theBarIsPressedAtItsLowestRowEvenThoughItHangsOverTheStrip() {
        on(strip = 24) {
            scene.clickAt(400f, bar().bottom - 1f)
            assertEquals(1, clicks, "a press on the bar's lowest row is a click")
            scene.clickAt(400f, bar().top)
            assertEquals(2, clicks)
            // Below the bar, over the strip, nothing is pressed
            scene.clickAt(400f, bar().bottom + 2f)
            assertEquals(2, clicks)
        }
    }

    @Test
    fun withThreeButtonsNothingMoves() {
        on(strip = 48, tappable = 48) {
            assertEquals(600f - 48f, bar().bottom)
            assertEquals(600f - 48f - 50f, pane().height)
        }
    }

    @Test
    fun withTheKeyboardOpenTheBarRidesOnItAsToday() {
        on(strip = 24, keyboard = 300) {
            assertEquals(300f, 600f - bar().bottom)
            assertEquals(600f - 300f - 50f, pane().height)
        }
    }

    // The keyboard opens and closes by frames: the bar's bottom follows it, never jumping
    @Test
    fun theBarFollowsTheKeyboardFrameByFrame() {
        on(strip = 24) {
            var previous = 600f - bar().bottom
            assertEquals(HandleTop.value, previous)
            for (height in listOf(4, 12, 18, 22, 26, 60, 150, 300)) {
                keyboard(height)
                val raised = 600f - bar().bottom
                assertEquals(maxOf(height.toFloat(), HandleTop.value), raised, "the keyboard at $height")
                assertTrue(raised >= previous, "the bar went down as the keyboard rose")
                previous = raised
            }
            for (height in listOf(150, 60, 26, 22, 18, 12, 4, 0)) {
                keyboard(height)
                val lowered = 600f - bar().bottom
                assertEquals(maxOf(height.toFloat(), HandleTop.value), lowered, "the keyboard at $height")
                assertTrue(lowered <= previous, "the bar went up as the keyboard fell")
                previous = lowered
            }
            assertEquals(HandleTop.value, previous, "closed, the bar is back on the handle's top")
        }
    }

    @Test
    fun withoutAStripAtTheBottomNothingMoves() {
        on(strip = 0) { assertEquals(600f, bar().bottom) }
    }

    @Test
    fun whileRéglagesHoldsTheStripTheBarGoesBackUpAndComesBackDown() {
        on(strip = 24) {
            assertEquals(600f - HandleTop.value, bar().bottom)
            holdsTheStrip = true
            settle()
            assertEquals(600f - 24f, bar().bottom, "covered, the bar is where it was: the strip is Réglages's")
            holdsTheStrip = false
            settle()
            assertEquals(600f - HandleTop.value, bar().bottom)
        }
    }

    // Réglages is opened from the explorer's gear: it appears at once, over the screens but not over
    // the strip, while the drawer closes behind it. Neither the drawer nor the bar may be seen in the
    // strip under it, not for the time of a fade: here the clock stands still
    @Test
    fun réglagesOpenedFromTheDrawerHasNeitherTheDrawerNorTheBarUnderItInTheStrip() {
        on(strip = 24, drawerIsOpen = true) {
            assertEquals(600f, panel().bottom)
            holdsTheStrip = true
            repeat(3) { scene.renderFrame() }
            assertEquals(600f - 24f, panel().bottom, "the drawer goes down no further than the screens")
            assertEquals(600f - 24f, bar().bottom, "the bar is up")
            assertEquals(600f - 24f, explorer().bottom)
        }
        on(strip = 24) {
            holdsTheStrip = true
            repeat(3) { scene.renderFrame() }
            assertEquals(600f - 24f, bar().bottom, "up at once, with no fade")
        }
    }

    // The drawer and its scrim are layers over the bar: they reach down over the strip, so that the
    // strip goes on with them as it goes on with the bar. What the drawer shows ends where it did

    @Test
    fun theDrawerReachesTheScreensBottomEdgeAndShowsWhatItDid() {
        on(strip = 24, drawerIsOpen = true) {
            assertEquals(600f, panel().bottom, "the panel goes down to the screen's bottom edge")
            assertEquals(600f - 24f, explorer().bottom, "the explorer ends where it did")
        }
        // Three buttons, a taller strip: the same
        on(strip = 48, tappable = 48, drawerIsOpen = true) {
            assertEquals(600f, panel().bottom)
            assertEquals(600f - 48f, explorer().bottom)
        }
    }

    @Test
    fun theDrawerStopsOnTheKeyboardAsToday() {
        on(strip = 24, keyboard = 300, drawerIsOpen = true) {
            assertEquals(300f, panel().bottom)
            assertEquals(300f, explorer().bottom)
        }
        // While it rises or falls, the drawer's bottom is the keyboard's top
        on(strip = 24, drawerIsOpen = true) {
            for (height in listOf(0, 4, 12, 18, 24, 60, 300, 60, 18, 0)) {
                keyboard(height)
                assertEquals(600f - height, panel().bottom, "the keyboard at $height")
                assertEquals(600f - maxOf(24, height), explorer().bottom, "the keyboard at $height")
            }
        }
    }

    // Without a backdrop (the Mac, iOS) the modifiers do nothing at all
    @Test
    fun withoutABackdropNothingMoves() {
        TestScene(width = 800, height = 600) {
            Column(Modifier.fillMaxSize().reachingTheBottomEdge(null).clearOfTheBottomEdge(null).slidingIntoTheNavigationStrip(null)) {
                Box(Modifier.weight(1f).fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(50.dp).semantics { testTag = "bar" })
            }
        }.use {
            it.renderFrame()
            assertEquals(600f, it.fullBoundsOf { node -> node.config.getOrNull(SemanticsProperties.TestTag) == "bar" }!!.bottom)
        }
    }
}
