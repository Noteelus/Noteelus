@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.common.window.TabletView
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.testing.core.TestScene
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WIDE = 1194
private const val SHORT = 834

// A tablet's two panes with two fake panes in them: what is shown, what is kept, what is reported
class TabletTwoPanesTest {

    private val settings = TabletSettings(InMemoryDeviceSettings())
    private val scenes = mutableListOf<TestScene>()

    @AfterTest
    fun close() = scenes.forEach { it.close() }

    private inner class Tablet(
        width: Int,
        height: Int,
        firstPaneIndex: Int,
        turnable: Boolean = false,
        opensAsLeft: Boolean = false,
    ) {
        var paneIndex by mutableIntStateOf(firstPaneIndex)
        val reported = mutableListOf<Int>()
        val composed: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private var windowSize by mutableStateOf(IntSize(width, height))
        private val side = maxOf(width, height)

        val scene = TestScene(width = if (turnable) side else width, height = if (turnable) side else height) {
            val window = remember {
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize get() = windowSize
                }
            }
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NoteeTheme(themeMode = ThemeMode.Light) {
                    Box(Modifier.size(windowSize.width.dp, windowSize.height.dp)) {
                        TabletTwoPanes(
                            settings = settings,
                            paneIndex = paneIndex,
                            onPaneIndexChange = { reported += it; paneIndex = it },
                            actionBarUiState = remember { emptyActionBarUiState() },
                            floatingBarState = remember { PrettyViewFloatingBarState() },
                            hasRoomForBars = true,
                            editor = { FakePane(FakeEditorTag, composed) },
                            rendered = { FakePane(FakeNoteTag, composed) { FakeBand() } },
                            actionBar = { Box(Modifier.fillMaxSize().semantics { testTag = FakeActionBarTag }) },
                            opensAsLeft = opensAsLeft,
                        )
                    }
                }
            }
        }.also { scenes += it; it.settle() }

        fun turn() {
            onUi { windowSize = IntSize(windowSize.height, windowSize.width) }
            scene.settle()
        }

        fun askForPane(index: Int) {
            onUi { paneIndex = index }
            scene.settle()
        }

        fun assertShows(view: TabletView) {
            val expected = when (view) {
                TabletView.Both -> setOf(FakeEditorTag, FakeNoteTag)
                TabletView.Editor -> setOf(FakeEditorTag)
                TabletView.Rendered -> setOf(FakeNoteTag)
            }
            assertEquals(expected, composed.toSet(), "panes composed")
            assertEquals(FakeEditorTag in expected, scene.isShown(FakeEditorTag), "editor on screen")
            assertEquals(FakeNoteTag in expected, scene.isShown(FakeNoteTag), "note on screen")
        }

        // Where the handle stands, as the share of the width the note has on its right: its bar
        // runs from the middle of one edge's gap, 10 dp in, to the middle of the other's
        fun handlePlace(): Float {
            val handle = checkNotNull(scene.fullBoundsOf(tagged(TabletHandleTag)))
            return 1f - (handle.center.x - 10f) / (windowSize.width - 20f)
        }

        // A finger takes the bar, moves it to [toX], rests there so that nothing is thrown, lifts
        fun dragHandle(toX: Float) {
            val handle = checkNotNull(scene.fullBoundsOf(tagged(TabletHandleTag)))
            val from = Offset(handle.center.x, 120f)
            val to = Offset(toX, 120f)
            scene.touchDown(from, isLongPress = false)
            scene.touchMove(from, to, steps = 20)
            repeat(8) {
                Thread.sleep(30)
                scene.touchMove(to, to, steps = 1)
            }
            scene.touchUp(to)
            scene.settle()
        }
    }

    @Test
    fun aWideWindowOpensOnBothPanes() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        tablet.assertShows(TabletView.Both)
        assertFalse(tablet.scene.isShown(FakeActionBarTag), "no bottom bar beside the note")
    }

    @Test
    fun aTallWindowOpensOnTheNoteAlone() {
        Tablet(SHORT, WIDE, firstPaneIndex = 1).assertShows(TabletView.Rendered)
    }

    @Test
    fun aTallWindowWithTheEditorInUseOpensOnBothAndKeepsItsChoice() {
        Tablet(SHORT, WIDE, firstPaneIndex = 0).assertShows(TabletView.Both)
        assertEquals(TabletView.Rendered, settings.view(isLandscape = false))
    }

    @Test
    fun theDotsGiveTheWindowToOnePaneAndTheChoiceIsKeptAndReported() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)

        tablet.scene.clickTag(TabletDotEditorAloneTag)
        tablet.assertShows(TabletView.Editor)
        assertEquals(TabletView.Editor, settings.view(isLandscape = true))
        assertEquals(listOf(0), tablet.reported)
        assertTrue(tablet.scene.isShown(FakeActionBarTag), "the editor alone has the bottom bar")

        // The bottom bar's switch asks for the note
        tablet.askForPane(1)
        tablet.assertShows(TabletView.Both)
        assertEquals(TabletView.Both, settings.view(isLandscape = true))
        assertFalse(tablet.scene.isShown(FakeActionBarTag))

        tablet.scene.clickTag(TabletDotNoteAloneTag)
        tablet.assertShows(TabletView.Rendered)
        assertEquals(TabletView.Rendered, settings.view(isLandscape = true))
        assertEquals(listOf(0, 1), tablet.reported)

        tablet.scene.clickTag(TabletHandleShowBothTag)
        tablet.assertShows(TabletView.Both)
        assertEquals(TabletView.Both, settings.view(isLandscape = true))
        assertEquals(0.5f, settings.split(isLandscape = true), 0.001f)
        // The other orientation was never chosen
        assertEquals(TabletView.Rendered, settings.view(isLandscape = false))
    }

    @Test
    fun askingForThePaneTheNoteAloneHidesBringsBothBack() {
        val tablet = Tablet(SHORT, WIDE, firstPaneIndex = 1)
        tablet.askForPane(0)
        tablet.assertShows(TabletView.Both)
        assertEquals(TabletView.Both, settings.view(isLandscape = false))
        // The landscape's own choice is untouched
        assertEquals(TabletView.Both, settings.view(isLandscape = true))
    }

    @Test
    fun aNewTabletOpensWhereTheLastOneWasLeft() {
        val first = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        first.scene.clickTag(TabletDotEditorAloneTag)
        Tablet(WIDE, SHORT, firstPaneIndex = first.paneIndex).assertShows(TabletView.Editor)

        val second = Tablet(SHORT, WIDE, firstPaneIndex = 1)
        second.scene.clickTag(TabletHandleShowBothTag)
        Tablet(SHORT, WIDE, firstPaneIndex = second.paneIndex).assertShows(TabletView.Both)
    }

    // The app starts with its pane index on the note, whatever was left: the editor alone still
    // opens alone, and the pane index follows it
    @Test
    fun theAppOpenedAgainShowsTheEditorAloneAsItWasLeft() {
        val first = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        first.scene.clickTag(TabletDotEditorAloneTag)

        val again = Tablet(WIDE, SHORT, firstPaneIndex = 1, opensAsLeft = true)
        again.assertShows(TabletView.Editor)
        assertEquals(listOf(0), again.reported)

        // A phone's window that turns into a tablet's keeps the pane the user is in
        Tablet(WIDE, SHORT, firstPaneIndex = 1).assertShows(TabletView.Both)
    }

    @Test
    fun aTurnedWindowShowsTheViewOfItsOrientationWithoutHidingThePaneInUse() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1, turnable = true)
        tablet.turn()
        tablet.assertShows(TabletView.Rendered)
        tablet.turn()
        tablet.assertShows(TabletView.Both)

        tablet.scene.clickTag(TabletDotEditorAloneTag)
        tablet.turn()
        // Portrait was left on the note alone, and the editor is in use
        tablet.assertShows(TabletView.Both)
        tablet.turn()
        tablet.assertShows(TabletView.Editor)
    }

    @Test
    fun aDraggedHandleStopsOnANotchOrAnEdgeAndIsKept() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)

        // The editor is on the left: a handle left at a third of the width leaves the note two
        tablet.dragHandle(WIDE * 0.36f)
        tablet.assertShows(TabletView.Both)
        assertEquals(2f / 3f, settings.split(isLandscape = true), 0.001f)
        assertEquals(2f / 3f, tablet.handlePlace(), 0.005f)

        tablet.dragHandle(WIDE * 0.63f)
        assertEquals(1f / 3f, settings.split(isLandscape = true), 0.001f)
        assertEquals(1f / 3f, tablet.handlePlace(), 0.005f)

        tablet.dragHandle(2f)
        tablet.assertShows(TabletView.Rendered)
        assertEquals(TabletView.Rendered, settings.view(isLandscape = true))
        assertEquals(1, tablet.reported.last())
        // The place between the panes is remembered for when both come back
        assertEquals(1f / 3f, settings.split(isLandscape = true), 0.001f)
        tablet.scene.clickTag(TabletHandleShowBothTag)
        assertTrue(abs(tablet.handlePlace() - 1f / 3f) < 0.005f, "back at ${tablet.handlePlace()}")

        tablet.dragHandle(WIDE - 2f)
        tablet.assertShows(TabletView.Editor)
        assertEquals(TabletView.Editor, settings.view(isLandscape = true))
        assertEquals(0, tablet.reported.last())
    }

    // The amber dot puts the note edge to edge, and its one dot then brings back what showed
    // before. The full screen is not a view the device keeps
    @Test
    fun theAmberDotPutsTheNoteEdgeToEdgeAndBack() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        fun note() = checkNotNull(tablet.scene.fullBoundsOf(tagged(TabletNoteCardTag)))

        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.assertShows(TabletView.Rendered)
        assertEquals(0f, note().left, 0.5f)
        assertEquals(WIDE.toFloat(), note().width, 0.5f)
        assertEquals(SHORT.toFloat(), note().height, 0.5f)
        assertFalse(tablet.scene.isShown(TabletHandleShowBothTag), "no tab around the note edge to edge")
        assertFalse(tablet.scene.isShown(TabletDotEditorAloneTag), "one dot only")
        assertEquals(TabletView.Both, settings.view(isLandscape = true), "what the device keeps")
        assertEquals(listOf(1), tablet.reported, "the note is the pane in use")

        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.assertShows(TabletView.Both)
        assertEquals(TabletView.Both, settings.view(isLandscape = true))

        // From the note alone, it goes back to the note alone, in its card beside the tab
        tablet.scene.clickTag(TabletDotNoteAloneTag)
        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.assertShows(TabletView.Rendered)
        assertEquals(20f, note().left, 0.5f)
        assertTrue(tablet.scene.isShown(TabletHandleShowBothTag))
    }

    // Turned while the note is edge to edge, the window keeps it so, and leaving the full screen
    // goes to what that orientation keeps; the other orientation still has its own view
    @Test
    fun theFullScreenSurvivesATurnAndLeavesWhatEachOrientationKeeps() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1, turnable = true)
        tablet.assertShows(TabletView.Both)

        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.turn()
        tablet.assertShows(TabletView.Rendered)
        assertFalse(tablet.scene.isShown(TabletHandleShowBothTag), "still edge to edge, without its tab")

        // Upright, this device keeps the note alone
        tablet.scene.clickTag(TabletDotFullScreenTag)
        tablet.assertShows(TabletView.Rendered)
        assertTrue(tablet.scene.isShown(TabletHandleShowBothTag))
        assertEquals(TabletView.Rendered, settings.view(isLandscape = false))

        tablet.turn()
        tablet.assertShows(TabletView.Both)
        assertEquals(TabletView.Both, settings.view(isLandscape = true))
    }

    // The editor alone keeps a tab on the right edge, which brings the note back
    @Test
    fun theTabOfTheEditorAloneBringsTheNoteBack() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        tablet.scene.clickTag(TabletDotEditorAloneTag)
        tablet.assertShows(TabletView.Editor)
        val tab = checkNotNull(tablet.scene.fullBoundsOf(tagged(TabletHandleShowBothTag)))
        assertTrue(tab.center.x > WIDE - 20f, "the tab at ${tab.center.x}")
        tablet.scene.clickTag(TabletHandleShowBothTag)
        tablet.assertShows(TabletView.Both)
    }

    // A drag that ends where it began goes back to its notch, though nothing it shows changed
    @Test
    fun aHandleLetGoNearWhereItStoodGoesBackToItsNotch() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        tablet.dragHandle(WIDE * 0.55f)
        assertEquals(0.5f, tablet.handlePlace(), 0.005f)
    }

    @Test
    fun touchingAPaneSaysItIsTheOneInUse() {
        val tablet = Tablet(WIDE, SHORT, firstPaneIndex = 1)
        tablet.scene.clickAt(WIDE * 0.25f, 200f)
        tablet.scene.settle()
        assertEquals(0, tablet.paneIndex)
        tablet.scene.clickAt(WIDE * 0.75f, 200f)
        tablet.scene.settle()
        assertEquals(1, tablet.paneIndex)
        tablet.assertShows(TabletView.Both)
    }
}
