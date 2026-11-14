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

    // ---- THE WINDOWS, WHILE THE APP RUNS: ONE FOR AVANCÉ AND THE PANE ALONE, ONE FOR MINIMAL ----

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

    // The window opened in a mode, as main() opens it at the kept place of that mode's window.
    // `others` are windows kept for other modes: an old line could hold one for each mode
    private fun opened(mode: LayoutMode, at: WindowBounds, vararg others: Pair<LayoutMode, WindowBounds>): Pair<NoteeManagerImpl, WindowState> {
        val noteeManager = NoteeManagerImpl()
        noteeManager.restoreLayout(mode, DesktopLayout(windows = mapOf(mode to at) + others))
        val first = checkNotNull(noteeManager.keptWindowOf(mode))
        assertEquals(at, first, "the window main() opens at")
        return noteeManager to WindowState(position = WindowPosition(first.x.dp, first.y.dp), size = DpSize(first.width.dp, first.height.dp))
    }

    private val large = WindowBounds(50, 40, 1200, 800)
    // What the pane alone was left at some day, when each mode had a window of its own
    private val oldPaneAlone = WindowBounds(160, 130, 720, 660)
    private val oldAvance = WindowBounds(90, 100, 1000, 700)
    private val minimalWindow = WindowBounds(140, 120, 520, 640)

    private fun NoteeManagerImpl.go(mode: LayoutMode) = SwingUtilities.invokeAndWait { setLayoutMode(mode) }

    // The owner, 14 November: he enlarges the window in Avancé, presses the orange button, and the
    // window went to the size the pane alone had some day before. Now Avancé and the pane alone are
    // one window, whatever size was kept for the other one, each way, by any number of switches
    private fun theWindowNeverMovesBetweenAvanceAndThePaneAlone(opening: LayoutMode, other: LayoutMode) = runBlocking {
        val (noteeManager, window) = opened(opening, large, other to oldPaneAlone)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(opening) == large }
            repeat(3) {
                noteeManager.go(other)
                delay(300)
                assertEquals(large, window.bounds(), "the window after the switch to $other")
                noteeManager.go(opening)
                delay(300)
                assertEquals(large, window.bounds(), "the window after the switch back to $opening")
            }
            assertEquals(mapOf(LayoutMode.Advanced to large), noteeManager.windowBoundsStateFlow.value)
        }
    }

    @Test
    fun avanceEnlargedThenThePaneAloneAndBackNeverMovesNorResizesTheWindowWhateverWasKeptForThePane() =
        theWindowNeverMovesBetweenAvanceAndThePaneAlone(LayoutMode.Advanced, LayoutMode.Rendered)

    @Test
    fun thePaneAloneEnlargedThenAvanceAndBackNeverMovesNorResizesTheWindowWhateverWasKeptForAvance() =
        theWindowNeverMovesBetweenAvanceAndThePaneAlone(LayoutMode.Rendered, LayoutMode.Advanced)

    // What the user does to the window in one of the two is what the other opens with
    @Test
    fun aWindowResizedInThePaneAloneIsTheOneOfAvanceAndBack() = runBlocking {
        val (noteeManager, window) = opened(LayoutMode.Advanced, large, LayoutMode.Rendered to oldPaneAlone)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Advanced) == large }
            noteeManager.go(LayoutMode.Rendered)
            val smaller = WindowBounds(300, 200, 900, 640)
            window.put(smaller)
            waitUntil("the resize is the one window's") { noteeManager.keptWindowOf(LayoutMode.Rendered) == smaller }
            noteeManager.go(LayoutMode.Advanced)
            delay(300)
            assertEquals(smaller, window.bounds())
            assertEquals(smaller, noteeManager.keptWindowOf(LayoutMode.Advanced))

            val moved = WindowBounds(10, 30, 1000, 700)
            window.put(moved)
            waitUntil("the move in Avancé is the pane alone's too") { noteeManager.keptWindowOf(LayoutMode.Rendered) == moved }
            noteeManager.go(LayoutMode.Rendered)
            delay(300)
            assertEquals(moved, window.bounds())
            assertEquals(mapOf(LayoutMode.Advanced to moved), noteeManager.windowBoundsStateFlow.value)
        }
    }

    // Minimal, the compact layout, has a window of its own, and Avancé and the pane alone get theirs
    // back from it as it was when they were left, whichever of the two the user comes back to
    @Test
    fun minimalHasItsOwnWindowAndAvanceAndThePaneAloneGetTheirsBackFromIt() = runBlocking {
        val (noteeManager, window) = opened(LayoutMode.Advanced, large, LayoutMode.Minimal to minimalWindow)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Advanced) == large }

            noteeManager.go(LayoutMode.Minimal)
            waitUntil("Minimal takes its window") { window.bounds() == minimalWindow }
            // Made smaller in Minimal: Minimal's, and nobody else's
            val smallest = WindowBounds(200, 150, MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            window.put(smallest)
            waitUntil("the resize is Minimal's") { noteeManager.keptWindowOf(LayoutMode.Minimal) == smallest }
            assertEquals(large, noteeManager.keptWindowOf(LayoutMode.Advanced))

            // Back to the pane alone: the shared window as it was left
            noteeManager.go(LayoutMode.Rendered)
            waitUntil("the pane alone takes the shared window back") { window.bounds() == large }
            // Resized there, then to Minimal and back to Avancé: the new size, and Minimal's own in between
            val resizedInThePane = WindowBounds(20, 20, 1100, 760)
            window.put(resizedInThePane)
            waitUntil("the resize is the shared window's") { noteeManager.keptWindowOf(LayoutMode.Advanced) == resizedInThePane }
            noteeManager.go(LayoutMode.Minimal)
            waitUntil("Minimal takes its own window again") { window.bounds() == smallest }
            noteeManager.go(LayoutMode.Advanced)
            waitUntil("Avancé takes the shared window back") { window.bounds() == resizedInThePane }
            delay(200)
            assertEquals(
                mapOf(LayoutMode.Advanced to resizedInThePane, LayoutMode.Minimal to smallest),
                noteeManager.windowBoundsStateFlow.value,
            )
        }
    }

    // Minimal never seen: the window stays as it is, and is Minimal's from then on
    @Test
    fun minimalNeverSeenLeavesTheWindowWhereItIsAndThePaneAloneGetsTheSharedOneBack() = runBlocking {
        val (noteeManager, window) = opened(LayoutMode.Rendered, large)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Rendered) == large }
            noteeManager.go(LayoutMode.Minimal)
            waitUntil("Minimal starts with the window as it is") { noteeManager.keptWindowOf(LayoutMode.Minimal) == large }
            assertEquals(large, window.bounds())
            val small = WindowBounds(60, 60, 500, 600)
            window.put(small)
            waitUntil("the resize is Minimal's") { noteeManager.keptWindowOf(LayoutMode.Minimal) == small }
            noteeManager.go(LayoutMode.Rendered)
            waitUntil("the pane alone takes the shared window back") { window.bounds() == large }
            assertEquals(mapOf(LayoutMode.Advanced to large, LayoutMode.Minimal to small), noteeManager.windowBoundsStateFlow.value)
        }
    }

    // A window kept on a screen that is gone gives its size back, and the window stays on the screen
    // the user is on
    @Test
    fun aWindowLeftOnAScreenThatIsGoneTakesItsSizeBackWhereTheWindowIs() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(LayoutMode.Rendered, here, LayoutMode.Minimal to WindowBounds(-1500, 50, 1000, 700))
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Rendered) == here }
            noteeManager.go(LayoutMode.Minimal)
            waitUntil("Minimal takes its size back") { window.bounds() == WindowBounds(100, 80, 1000, 700) }
        }
    }

    // Full screen and a maximised window are the system's: a change of mode leaves them, and they
    // are no window's kept one
    @Test
    fun aMaximisedWindowIsNeitherResizedNorKeptByAChangeOfMode() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(LayoutMode.Rendered, here, LayoutMode.Minimal to minimalWindow)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Rendered) == here }
            SwingUtilities.invokeAndWait {
                window.placement = WindowPlacement.Maximized
                window.position = WindowPosition(0.dp, 25.dp)
                window.size = DpSize(1512.dp, 957.dp)
            }
            noteeManager.go(LayoutMode.Minimal)
            delay(300)
            assertEquals(WindowBounds(0, 25, 1512, 957), window.bounds())
            noteeManager.go(LayoutMode.Advanced)
            delay(300)
            assertEquals(WindowBounds(0, 25, 1512, 957), window.bounds())
            assertEquals(mapOf(LayoutMode.Advanced to here, LayoutMode.Minimal to minimalWindow), noteeManager.windowBoundsStateFlow.value)
        }
    }

    // The user dragging the window down to the smallest size keeps it: the minimum is a size like
    // another one for what is kept
    @Test
    fun aWindowTheUserMadeAsSmallAsAllowedIsKept() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(LayoutMode.Rendered, here)
        TestScene { KeepTheWindow(window, noteeManager) { listOf(laptop) } }.use {
            waitUntil("the window is followed") { noteeManager.keptWindowOf(LayoutMode.Rendered) == here }
            val smallest = WindowBounds(100, 80, MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            window.put(smallest)
            waitUntil("the smallest window is kept") { noteeManager.keptWindowOf(LayoutMode.Rendered) == smallest }
        }
    }

    // ---- WHAT IS KEPT: ONE WINDOW FOR AVANCÉ AND THE PANE ALONE, WHATEVER THE LINE HELD BEFORE ----

    // A line written when each mode had its window can hold two for Avancé and the pane alone: the mode
    // the app opens in decides, and the other's numbers are dropped, not kept for later. Opening in
    // Minimal, Avancé's is the one (Minimal goes back to Avancé)
    @Test
    fun anOldLineWithTwoWindowsForAvanceAndThePaneAloneKeepsTheOneOfTheModeTheAppOpensIn() {
        val line = DesktopLayout(
            windows = mapOf(
                LayoutMode.Advanced to oldAvance,
                LayoutMode.Rendered to oldPaneAlone,
                LayoutMode.Minimal to minimalWindow,
            ),
        ).encode()
        for ((opening, theOne) in listOf(
            LayoutMode.Rendered to oldPaneAlone,
            LayoutMode.Advanced to oldAvance,
            LayoutMode.Minimal to oldAvance,
        )) {
            val noteeManager = NoteeManagerImpl()
            noteeManager.restoreLayout(opening, DesktopLayout.decode(line))
            assertEquals(theOne, noteeManager.keptWindowOf(LayoutMode.Advanced), "opening in $opening")
            assertEquals(theOne, noteeManager.keptWindowOf(LayoutMode.Rendered), "opening in $opening")
            assertEquals(minimalWindow, noteeManager.keptWindowOf(LayoutMode.Minimal), "opening in $opening")
            // What is written next holds one window for the two, and Minimal's
            assertEquals(
                DesktopLayout(windows = mapOf(LayoutMode.Advanced to theOne, LayoutMode.Minimal to minimalWindow)).encode(),
                noteeManager.desktopLayout.encode(),
                "opening in $opening",
            )
        }
    }

    // A line that holds the window of one of the two only: that one, whichever the app opens in
    @Test
    fun aLineWithTheWindowOfOneOfTheTwoOnlyGivesItToBoth() {
        for (kept in listOf(LayoutMode.Advanced, LayoutMode.Rendered)) {
            for (opening in LayoutMode.entries) {
                val noteeManager = NoteeManagerImpl()
                noteeManager.restoreLayout(opening, DesktopLayout(windows = mapOf(kept to oldPaneAlone)))
                assertEquals(oldPaneAlone, noteeManager.keptWindowOf(LayoutMode.Advanced), "$kept kept, opening in $opening")
                assertEquals(oldPaneAlone, noteeManager.keptWindowOf(LayoutMode.Rendered), "$kept kept, opening in $opening")
                assertEquals(mapOf(LayoutMode.Advanced to oldPaneAlone), noteeManager.windowBoundsStateFlow.value)
            }
        }
        // Nothing kept, nothing invented
        val none = NoteeManagerImpl().also { it.restoreLayout(LayoutMode.Rendered, DesktopLayout()) }
        assertEquals(null, none.keptWindowOf(LayoutMode.Rendered))
        assertEquals(emptyMap(), none.windowBoundsStateFlow.value)
    }

    // The window is kept under the one of the two, whichever mode the app is in when it is moved
    @Test
    fun aWindowKeptInThePaneAloneIsWrittenAsAvancesWindow() {
        val noteeManager = NoteeManagerImpl()
        noteeManager.restoreLayout(LayoutMode.Rendered, DesktopLayout())
        noteeManager.keepWindowBounds(LayoutMode.Rendered, large)
        assertEquals(large, noteeManager.keptWindowOf(LayoutMode.Advanced))
        assertEquals("split=800;explorer=0;folded=0;window0=50,40,1200,800", noteeManager.desktopLayout.encode())
        noteeManager.keepWindowBounds(LayoutMode.Minimal, minimalWindow)
        assertEquals(large, noteeManager.keptWindowOf(LayoutMode.Rendered))
        assertEquals(minimalWindow, noteeManager.keptWindowOf(LayoutMode.Minimal))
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
