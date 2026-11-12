package com.melanoxy.noteelus.ui.window

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import com.melanoxy.noteelus.data.local.domain.model.WindowBounds
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals

// A kept window opens where it was when a screen is there now, never off the screens there are
class KeptWindowTest {

    private val laptop = Rectangle(0, 0, 1512, 982)
    // A second screen to the left of the laptop, as macOS numbers it
    private val leftScreen = Rectangle(-1920, -100, 1920, 1080)

    @Test
    fun aWindowOnAScreenThereNowOpensWhereItWas() {
        val place = placeOnScreens(WindowBounds(100, 80, 900, 700), listOf(laptop))
        assertEquals(WindowPlace(WindowPosition(100.dp, 80.dp), DpSize(900.dp, 700.dp)), place)
    }

    @Test
    fun aWindowOnTheSecondScreenOpensThereWhenItIsStillThere() {
        val place = placeOnScreens(WindowBounds(-1500, 50, 1000, 800), listOf(laptop, leftScreen))
        assertEquals(WindowPosition((-1500).dp, 50.dp), place.position)
    }

    // The second screen unplugged since: the system places the window on the screen there is
    @Test
    fun aWindowOnAScreenGoneOpensWhereTheSystemPutsANewOne() {
        val place = placeOnScreens(WindowBounds(-1500, 50, 1000, 800), listOf(laptop))
        assertEquals(WindowPosition.PlatformDefault, place.position)
        assertEquals(DpSize(1000.dp, 800.dp), place.size)
    }

    // Its title bar must be on a screen to be taken: a window kept with only a corner showing is placed again
    @Test
    fun aWindowWithItsTitleBarOffTheScreensIsPlacedAgain() {
        assertEquals(WindowPosition.PlatformDefault, placeOnScreens(WindowBounds(1490, 300, 800, 600), listOf(laptop)).position)
        assertEquals(WindowPosition.PlatformDefault, placeOnScreens(WindowBounds(200, 2000, 800, 600), listOf(laptop)).position)
    }

    @Test
    fun aWindowIsNeverLargerThanItsScreenNorSmallerThanTheCompactLayout() {
        assertEquals(DpSize(1512.dp, 982.dp), placeOnScreens(WindowBounds(0, 0, 2560, 1600), listOf(laptop)).size)
        assertEquals(DpSize(MIN_WINDOW_WIDTH.dp, MIN_WINDOW_HEIGHT.dp), placeOnScreens(WindowBounds(10, 10, 100, 100), listOf(laptop)).size)
    }
}
