package com.melanoxy.noteelus.ui.window

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.WindowBounds
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    // Kept on a large screen at the left, reaching over the laptop: that screen gone, the window is
    // cut to the laptop's width, and at its kept place nothing of it would be in sight
    @Test
    fun aWindowKeptAcrossTwoScreensIsNotOpenedOffTheOneThatIsLeft() {
        val place = placeOnScreens(WindowBounds(-2500, 50, 2600, 800), listOf(laptop))
        assertEquals(WindowPosition.PlatformDefault, place.position)
        assertEquals(DpSize(1512.dp, 800.dp), place.size)
    }

    // Numbers no window ever had, as a line written by hand or damaged could hold
    @Test
    fun numbersOfNoWindowStillGiveAWindowOnAScreen() {
        for (kept in listOf(
            WindowBounds(Int.MIN_VALUE, Int.MAX_VALUE, -5, 0),
            WindowBounds(-99_999, -99_999, 5, 5),
            WindowBounds(Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE),
            WindowBounds(100, -200, 900, 700), // above the screen
        )) {
            val place = placeOnScreens(kept, listOf(laptop))
            assertEquals(WindowPosition.PlatformDefault, place.position, "$kept")
            assertTrue(place.size.width in MIN_WINDOW_WIDTH.dp..1512.dp && place.size.height in MIN_WINDOW_HEIGHT.dp..982.dp, "$kept gives ${place.size}")
        }
        // Larger than everything but with its corner on the screen: there, at the screen's size
        assertEquals(
            WindowPlace(WindowPosition(0.dp, 0.dp), DpSize(1512.dp, 982.dp)),
            placeOnScreens(WindowBounds(0, 0, Int.MAX_VALUE, Int.MAX_VALUE), listOf(laptop)),
        )
    }

    // ---- THE WINDOW OF EACH MODE, WHILE THE APP RUNS ----

    private fun WindowState.bounds() = (position as? WindowPosition.Absolute)?.let {
        WindowBounds(it.x.value.roundToInt(), it.y.value.roundToInt(), size.width.value.roundToInt(), size.height.value.roundToInt())
    }

    private fun WindowState.put(bounds: WindowBounds) = SwingUtilities.invokeAndWait {
        position = WindowPosition(bounds.x.dp, bounds.y.dp)
        size = DpSize(bounds.width.dp, bounds.height.dp)
    }

    private suspend fun waitUntil(what: String, condition: () -> Boolean) {
        val met = withTimeoutOrNull(3_000) {
            while (!condition()) delay(10)
            true
        }
        assertTrue(met == true, "Timed out waiting until $what")
    }

    // The window opened in the pane alone, as main() opens it at that mode's kept place
    private fun opened(at: WindowBounds, vararg others: Pair<LayoutMode, WindowBounds>): Pair<NoteeManagerImpl, WindowState> {
        val noteeManager = NoteeManagerImpl()
        noteeManager.restoreLayout(LayoutMode.Rendered, DesktopLayout(windows = mapOf(LayoutMode.Rendered to at) + others))
        return noteeManager to WindowState(position = WindowPosition(at.x.dp, at.y.dp), size = DpSize(at.width.dp, at.height.dp))
    }

    // A change of mode never takes the window from where the user has just put it, unless the mode
    // he goes to has a window of its own: the one he left it with. His moves and resizes are those
    // of the mode he is in, and of no other
    @Test
    fun aModeNeverSeenLeavesTheWindowWhereItIsAndAModeSeenTakesItsOwnBack() = runBlocking {
        val (noteeManager, window) = opened(WindowBounds(100, 80, 800, 600))
        fun kept() = noteeManager.windowBoundsStateFlow.value
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            val moved = WindowBounds(300, 200, 800, 600)
            window.put(moved)
            waitUntil("the move is the pane alone's") { kept() == mapOf(LayoutMode.Rendered to moved) }

            // Avancé was never seen: the window stays where it was just put
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Advanced) }
            waitUntil("Avancé starts with the window as it is") { kept()[LayoutMode.Advanced] == moved }
            assertEquals(moved, window.bounds())

            // Made large for Avancé: the pane alone keeps its own
            val large = WindowBounds(50, 40, 1300, 850)
            window.put(large)
            waitUntil("the resize is Avancé's") { kept()[LayoutMode.Advanced] == large }
            assertEquals(moved, kept()[LayoutMode.Rendered])

            // Each mode gives its window back, and the switch itself changes neither
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Rendered) }
            waitUntil("the pane alone takes its window back") { window.bounds() == moved }
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Advanced) }
            waitUntil("Avancé takes its window back") { window.bounds() == large }
            delay(200)
            assertEquals(mapOf(LayoutMode.Rendered to moved, LayoutMode.Advanced to large), kept())

            // Minimal, never seen, starts from the window as it is
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Minimal) }
            waitUntil("Minimal starts with the window as it is") { kept()[LayoutMode.Minimal] == large }
            assertEquals(large, window.bounds())
        }
    }

    // A mode left on a screen that is gone gives its size back, and the window stays on the screen
    // the user is on
    @Test
    fun aModeLeftOnAScreenThatIsGoneTakesItsSizeBackWhereTheWindowIs() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(here, LayoutMode.Advanced to WindowBounds(-1500, 50, 1000, 700))
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value[LayoutMode.Rendered] == here }
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Advanced) }
            waitUntil("Avancé takes its size back") { window.bounds() == WindowBounds(100, 80, 1000, 700) }
        }
    }

    // Full screen and a maximised window are the system's: a change of mode leaves them, and they
    // are no mode's kept window
    @Test
    fun aMaximisedWindowIsNeitherResizedNorKeptByAChangeOfMode() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val advanced = WindowBounds(50, 40, 1300, 850)
        val (noteeManager, window) = opened(here, LayoutMode.Advanced to advanced)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value[LayoutMode.Rendered] == here }
            SwingUtilities.invokeAndWait {
                window.placement = WindowPlacement.Maximized
                window.position = WindowPosition(0.dp, 25.dp)
                window.size = DpSize(1512.dp, 957.dp)
            }
            SwingUtilities.invokeAndWait { noteeManager.setLayoutMode(LayoutMode.Advanced) }
            delay(300)
            assertEquals(WindowBounds(0, 25, 1512, 957), window.bounds())
            assertEquals(mapOf(LayoutMode.Rendered to here, LayoutMode.Advanced to advanced), noteeManager.windowBoundsStateFlow.value)
        }
    }

    // The user dragging the window down to the smallest size keeps it: the minimum is a size like
    // another one for what is kept
    @Test
    fun aWindowTheUserMadeAsSmallAsAllowedIsKept() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(here)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value[LayoutMode.Rendered] == here }
            val smallest = WindowBounds(100, 80, MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            window.put(smallest)
            waitUntil("the smallest window is kept") { noteeManager.windowBoundsStateFlow.value[LayoutMode.Rendered] == smallest }
        }
    }

    // ---- THE MINIMUM SIZE ----

    // A window that records each size it is given
    private class RecordingFrame : Frame() {
        // Null while the Frame's own constructor sets its first size
        private var recorded: MutableList<Pair<Int, Int>>? = null
        val sizes: MutableList<Pair<Int, Int>> get() = recorded ?: mutableListOf<Pair<Int, Int>>().also { recorded = it }

        @Suppress("DEPRECATION")
        override fun reshape(x: Int, y: Int, width: Int, height: Int) {
            recorded?.add(width to height)
            super.reshape(x, y, width, height)
        }
    }

    // The window is made small and takes its state's size later; setting the minimum on it at once
    // made it 440 by 480 first, and on the Mac the late notice of that step could undo the
    // state's size. It goes to the state's size in one step, and never to the minimum
    @Test
    fun theMinimumIsSetOnAWindowThatAlreadyHasTheSizeItWillKeep() {
        if (GraphicsEnvironment.isHeadless()) return
        val frame = RecordingFrame()
        try {
            frame.setSize(80, 32)
            frame.sizes.clear()
            setMinimumSizeKeepingTheSize(frame, WindowState(size = DpSize(720.dp, 660.dp)))
            assertEquals(listOf(720 to 660), frame.sizes)
            assertEquals(720 to 660, frame.width to frame.height)
            assertEquals(java.awt.Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT), frame.minimumSize)
        } finally {
            frame.dispose()
        }
    }

    // Kept smaller than the smallest window, or not a size yet: the minimum still holds
    @Test
    fun aStateSmallerThanTheMinimumOrWithNoSizeGivesTheMinimum() {
        if (GraphicsEnvironment.isHeadless()) return
        for (state in listOf(WindowState(size = DpSize(300.dp, 200.dp)), WindowState(size = DpSize.Unspecified))) {
            val frame = RecordingFrame()
            try {
                frame.setSize(80, 32)
                setMinimumSizeKeepingTheSize(frame, state)
                assertEquals(MIN_WINDOW_WIDTH to MIN_WINDOW_HEIGHT, frame.width to frame.height, "${state.size}")
                assertEquals(java.awt.Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT), frame.minimumSize)
            } finally {
                frame.dispose()
            }
        }
    }
}
