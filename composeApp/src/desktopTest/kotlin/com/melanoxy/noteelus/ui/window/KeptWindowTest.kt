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
import com.melanoxy.noteelus.data.services.keptLayout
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

    // ---- THE WINDOW, WHILE THE APP RUNS: ONE FOR THE THREE LAYOUTS ----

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

    private val large = WindowBounds(50, 40, 1200, 800)
    // What each layout was left at some day, when each had a window of its own: an old line holds them
    private val oldAvance = WindowBounds(90, 100, 1000, 700)
    private val oldPaneAlone = WindowBounds(160, 130, 720, 660)
    private val oldMinimal = WindowBounds(140, 120, 520, 640)
    private val oldOf = mapOf(LayoutMode.Advanced to oldAvance, LayoutMode.Rendered to oldPaneAlone, LayoutMode.Minimal to oldMinimal)

    // A line as the preferences keep it: window0 is Avancé's, window1 Minimal's, window2 the pane alone's
    private fun lineOf(vararg windows: Pair<LayoutMode, WindowBounds>) = "split=600;explorer=0;folded=0" +
        windows.joinToString("") { (mode, b) -> ";window${mode.stored}=${b.x},${b.y},${b.width},${b.height}" }
    private val lineOfThree = lineOf(LayoutMode.Advanced to oldAvance, LayoutMode.Minimal to oldMinimal, LayoutMode.Rendered to oldPaneAlone)

    // The window opened in a mode, as main() opens it: the kept line read for that mode, the window at
    // the kept place
    private fun opened(mode: LayoutMode, line: String): Pair<NoteeManagerImpl, WindowState> {
        val noteeManager = NoteeManagerImpl()
        noteeManager.restoreLayout(mode, DesktopLayout.decode(line, mode))
        val first = checkNotNull(noteeManager.windowBoundsStateFlow.value)
        return noteeManager to WindowState(position = WindowPosition(first.x.dp, first.y.dp), size = DpSize(first.width.dp, first.height.dp))
    }

    private fun NoteeManagerImpl.go(mode: LayoutMode) = SwingUtilities.invokeAndWait { setLayoutMode(mode) }

    // The owner, 14 November: « ça doit respecter les règles de l'app, l'utilisateur règle qu'une taille
    // d'app ». A line holds a different size for each layout; the app opens in one, and the three
    // layouts in turn, three round trips (the second backwards), never move nor resize the window
    private fun theWindowNeverMovesAcrossTheThreeLayouts(opening: LayoutMode) = runBlocking {
        val (noteeManager, window) = opened(opening, lineOfThree)
        val here = oldOf.getValue(opening)
        assertEquals(here, window.bounds(), "the window main() opens at, in $opening")
        TestScene { KeepTheWindow(window, noteeManager) }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == here }
            val inTurn = listOf(LayoutMode.Advanced, LayoutMode.Rendered, LayoutMode.Minimal)
            for ((round, layouts) in listOf(inTurn, inTurn.reversed(), inTurn).withIndex()) {
                for (mode in layouts) {
                    noteeManager.go(mode)
                    delay(300)
                    assertEquals(here, window.bounds(), "the window after the switch to $mode, round ${round + 1}, opened in $opening")
                    assertEquals(here, noteeManager.windowBoundsStateFlow.value, "the window kept after the switch to $mode")
                }
            }
            // What is written holds the one window, whatever the line held before
            assertEquals(lineOf(LayoutMode.Advanced to here), noteeManager.desktopLayout.encode())
        }
    }

    @Test
    fun openedInAvanceTheThreeLayoutsInTurnNeverMoveNorResizeTheWindow() = theWindowNeverMovesAcrossTheThreeLayouts(LayoutMode.Advanced)

    @Test
    fun openedInThePaneAloneTheThreeLayoutsInTurnNeverMoveNorResizeTheWindow() = theWindowNeverMovesAcrossTheThreeLayouts(LayoutMode.Rendered)

    @Test
    fun openedInMinimalTheThreeLayoutsInTurnNeverMoveNorResizeTheWindow() = theWindowNeverMovesAcrossTheThreeLayouts(LayoutMode.Minimal)

    // What the user does to the window in one layout is what the others have: a resize in Minimal is
    // what Avancé and the pane alone have, and the other way round
    @Test
    fun aMoveOrAResizeInAnyLayoutIsTheWindowTheOthersHave() = runBlocking {
        val (noteeManager, window) = opened(LayoutMode.Advanced, lineOf(LayoutMode.Advanced to large))
        TestScene { KeepTheWindow(window, noteeManager) }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == large }
            var expected = large
            for ((mode, next) in listOf(
                LayoutMode.Minimal to WindowBounds(200, 150, MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT),
                LayoutMode.Rendered to WindowBounds(300, 200, 900, 640),
                LayoutMode.Advanced to WindowBounds(10, 30, 1000, 700),
                LayoutMode.Minimal to WindowBounds(60, 60, 500, 600),
            )) {
                noteeManager.go(mode)
                delay(300)
                assertEquals(expected, window.bounds(), "the window after the switch to $mode")
                window.put(next)
                waitUntil("the change in $mode is the window's") { noteeManager.windowBoundsStateFlow.value == next }
                expected = next
            }
            // Every layout has the last one
            for (mode in listOf(LayoutMode.Advanced, LayoutMode.Rendered, LayoutMode.Minimal)) {
                noteeManager.go(mode)
                delay(300)
                assertEquals(expected, window.bounds(), "the window in $mode")
            }
            assertEquals(lineOf(LayoutMode.Advanced to expected), noteeManager.desktopLayout.encode())
        }
    }

    // Minimal chosen for the first time has no size of its own to take: the window stays as it is
    @Test
    fun minimalChosenForTheFirstTimeLeavesTheWindowWhereItIs() = runBlocking {
        val (noteeManager, window) = opened(LayoutMode.Rendered, lineOf(LayoutMode.Rendered to large))
        TestScene { KeepTheWindow(window, noteeManager) }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == large }
            noteeManager.go(LayoutMode.Minimal)
            delay(300)
            assertEquals(large, window.bounds())
            assertEquals(large, noteeManager.windowBoundsStateFlow.value)
        }
    }

    // Quit in any layout, open: the next launch opens in that layout, in the same window
    @Test
    fun quitInAnyLayoutTheNextLaunchOpensInTheSameWindow() = runBlocking {
        for (quitIn in LayoutMode.entries) {
            val (noteeManager, window) = opened(LayoutMode.Advanced, lineOfThree)
            TestScene { KeepTheWindow(window, noteeManager) }.use {
                waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == oldAvance }
                noteeManager.go(quitIn)
                val left = WindowBounds(30 + 10 * quitIn.stored, 20, 800 + 40 * quitIn.stored, 650)
                window.put(left)
                waitUntil("the window left in $quitIn is followed") { noteeManager.windowBoundsStateFlow.value == left }

                // What the app writes on its way out, and the launch that reads it
                val kept = noteeManager.keptLayout
                assertEquals(quitIn, kept.mode)
                val line = kept.layout.encode()
                assertEquals(lineOf(LayoutMode.Advanced to left), line)
                val (next, nextWindow) = opened(kept.mode, line)
                assertEquals(quitIn, next.layoutModeStateFlow.value)
                assertEquals(left, nextWindow.bounds(), "the window of the next launch, quit in $quitIn")
                assertEquals(left, next.windowBoundsStateFlow.value)
            }
        }
    }

    // A window kept on a screen that is gone opens on the screen there is, in any layout
    @Test
    fun aWindowLeftOnAScreenThatIsGoneOpensOnAScreenInAnyLayout() {
        val gone = WindowBounds(-1500, 50, 1000, 700)
        for (opening in LayoutMode.entries) {
            val noteeManager = NoteeManagerImpl()
            noteeManager.restoreLayout(opening, DesktopLayout.decode(lineOf(LayoutMode.Advanced to gone), opening))
            val place = placeOnScreens(checkNotNull(noteeManager.windowBoundsStateFlow.value), listOf(laptop))
            assertEquals(WindowPosition.PlatformDefault, place.position, "opening in $opening")
            assertEquals(DpSize(1000.dp, 700.dp), place.size, "opening in $opening")
        }
    }

    // Full screen and a maximised window are the system's: a change of layout leaves them, and they
    // are not the kept window
    @Test
    fun aMaximisedWindowIsNeitherResizedNorKeptByAChangeOfLayout() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(LayoutMode.Rendered, lineOf(LayoutMode.Advanced to here, LayoutMode.Minimal to oldMinimal))
        TestScene { KeepTheWindow(window, noteeManager) }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == here }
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
            assertEquals(here, noteeManager.windowBoundsStateFlow.value)
        }
    }

    // The user dragging the window down to the smallest size keeps it: the minimum is a size like
    // another one for what is kept
    @Test
    fun aWindowTheUserMadeAsSmallAsAllowedIsKept() = runBlocking {
        val here = WindowBounds(100, 80, 800, 600)
        val (noteeManager, window) = opened(LayoutMode.Rendered, lineOf(LayoutMode.Advanced to here))
        TestScene { KeepTheWindow(window, noteeManager) }.use {
            waitUntil("the window is followed") { noteeManager.windowBoundsStateFlow.value == here }
            val smallest = WindowBounds(100, 80, MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            window.put(smallest)
            waitUntil("the smallest window is kept") { noteeManager.windowBoundsStateFlow.value == smallest }
        }
    }

    // ---- WHAT IS KEPT: ONE WINDOW, WRITTEN AS window0, WHATEVER THE LINE HELD BEFORE ----

    // A line written when each layout had its window can hold up to three: the layout the app opens
    // in decides which numbers are the window, and the others are dropped, not kept for later
    @Test
    fun anOldLineWithThreeWindowsKeepsTheOneOfTheLayoutTheAppOpensIn() {
        for (opening in LayoutMode.entries) {
            val theOne = oldOf.getValue(opening)
            val noteeManager = NoteeManagerImpl()
            noteeManager.restoreLayout(opening, DesktopLayout.decode(lineOfThree, opening))
            assertEquals(theOne, noteeManager.windowBoundsStateFlow.value, "opening in $opening")
            // What is written next holds the one window, as window0
            assertEquals(lineOf(LayoutMode.Advanced to theOne), noteeManager.desktopLayout.encode(), "opening in $opening")
        }
    }

    // The line this morning's build wrote: Avancé's window0 for the pane alone and Avancé, and Minimal's window1
    @Test
    fun aLineWithAvancesWindowAndMinimalsKeepsTheOneOfTheLayoutTheAppOpensIn() {
        val line = lineOf(LayoutMode.Advanced to large, LayoutMode.Minimal to oldMinimal)
        for ((opening, theOne) in listOf(LayoutMode.Advanced to large, LayoutMode.Rendered to large, LayoutMode.Minimal to oldMinimal)) {
            val noteeManager = NoteeManagerImpl()
            noteeManager.restoreLayout(opening, DesktopLayout.decode(line, opening))
            assertEquals(theOne, noteeManager.windowBoundsStateFlow.value, "opening in $opening")
            assertEquals(lineOf(LayoutMode.Advanced to theOne), noteeManager.desktopLayout.encode(), "opening in $opening")
        }
    }

    // A line that holds the window of one layout only: that one, whichever the app opens in
    @Test
    fun aLineWithTheWindowOfOneLayoutOnlyGivesItToTheAppWhicheverLayoutItOpensIn() {
        for (kept in LayoutMode.entries) {
            for (opening in LayoutMode.entries) {
                val noteeManager = NoteeManagerImpl()
                noteeManager.restoreLayout(opening, DesktopLayout.decode(lineOf(kept to oldPaneAlone), opening))
                assertEquals(oldPaneAlone, noteeManager.windowBoundsStateFlow.value, "$kept kept, opening in $opening")
                assertEquals(lineOf(LayoutMode.Advanced to oldPaneAlone), noteeManager.desktopLayout.encode())
            }
        }
        // Nothing kept, nothing invented
        for (opening in LayoutMode.entries) {
            val none = NoteeManagerImpl().also { it.restoreLayout(opening, DesktopLayout()) }
            assertEquals(null, none.windowBoundsStateFlow.value)
            assertEquals("split=800;explorer=0;folded=0", none.desktopLayout.encode())
        }
    }

    // The window is kept as window0, whichever layout the app is in when it is moved
    @Test
    fun aWindowKeptInAnyLayoutIsWrittenAsWindow0Only() {
        for (mode in LayoutMode.entries) {
            val noteeManager = NoteeManagerImpl()
            noteeManager.restoreLayout(mode, DesktopLayout.decode(lineOfThree, mode))
            noteeManager.keepWindowBounds(large)
            assertEquals(large, noteeManager.windowBoundsStateFlow.value)
            assertEquals("split=600;explorer=0;folded=0;window0=50,40,1200,800", noteeManager.desktopLayout.encode(), "kept in $mode")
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
