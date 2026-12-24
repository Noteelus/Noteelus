package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.common.window.TabletView
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FieldTag = "fake_field"

// The middle of the rail's first button, from the window's corner
private const val RailFirstButton = 28f

// The phone's layout given a tablet: one pane or two by the window's class, and panes that keep
// what they remember from one arrangement to the other
class MobileTwoPaneLayoutTabletTest {

    private val settings = TabletSettings(InMemoryDeviceSettings())
    private val paneIndex = MutableStateFlow(0)
    private val events = MutableSharedFlow<TwoPaneEvent>(extraBufferCapacity = 8)
    private val composed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var isTablet by mutableStateOf(false)

    // How many times the fake editor started anew, and what its remembered value holds
    private var editorStarts = 0
    private var held: (() -> Int)? = null
    private var hold: ((Int) -> Unit)? = null

    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
    }

    private fun mount(hasTablet: Boolean = true): TestScene = TestScene(width = 1194, height = 834) {
        NoteeTheme(themeMode = ThemeMode.Light) {
            MobileTwoPaneLayout(
                modifier = Modifier.fillMaxSize(),
                twoPaneLayoutUiState = remember {
                    TwoPaneLayoutUiState(
                        twoPaneLayoutEventSharedFlow = events,
                        isOnMinimalistVersionStateFlow = MutableStateFlow(false),
                        isSecondScreenToFoldStateFlow = MutableStateFlow(false),
                        onUnFoldSecondScreen = {},
                        paneIndexStateFlow = paneIndex,
                        onPaneIndexChange = { paneIndex.value = it },
                    )
                },
                actionBarUiState = remember {
                    // The rail's menu button asks for the list as the app does
                    emptyActionBarUiState().copy(
                        onActionClick = { action ->
                            if (action == ActionBarAction.OnToggleDrawerButtonClicked) events.tryEmit(TwoPaneEvent.ToggleDrawerOpening)
                        },
                    )
                },
                firstContent = {
                    FakePane(FakeEditorTag, composed) {
                        var number by remember { editorStarts++; mutableStateOf(0) }
                        var text by remember { mutableStateOf("") }
                        held = { number }
                        hold = { number = it }
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.semantics { testTag = FieldTag },
                        )
                    }
                },
                secondContent = { FakePane(FakeNoteTag, composed) { FakeBand() } },
                actionBar = {},
                adaptToSoftKeyboard = false,
                tablet = if (hasTablet) remember(isTablet) { TabletLayout(isTablet, settings) } else null,
            )
        }
    }.also { scene = it; it.settle() }

    private fun TestScene.become(tablet: Boolean) {
        onUi { isTablet = tablet }
        settle()
    }

    private fun TestScene.send(event: TwoPaneEvent) {
        check(events.tryEmit(event))
        settle()
    }

    private fun TestScene.editorLeft(): Float = checkNotNull(fullBoundsOf(tagged(FakeEditorTag))).left

    private fun TestScene.noteLeft(): Float = checkNotNull(fullBoundsOf(tagged(FakeNoteTag))).left

    // Whether a panel's card has some of its width in the window
    private fun TestScene.panelShows(): Boolean =
        allBoundsOf(tagged(TabletPanelTag)).any { it.width > 1f && it.right > 1f }

    private fun TestScene.fieldText(): String? {
        var text: String? = null
        fun matches(node: androidx.compose.ui.semantics.SemanticsNode): Boolean {
            if (node.config.getOrNull(SemanticsProperties.TestTag) != FieldTag) return false
            text = node.config.getOrNull(SemanticsProperties.EditableText)?.text
            return true
        }
        allBoundsOf(::matches)
        return text
    }

    @Test
    fun aPhonesWindowShowsOnePaneAndATabletsShowsBoth() {
        val scene = mount()
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))

        scene.become(tablet = true)
        assertEquals(setOf(FakeEditorTag, FakeNoteTag), composed.toSet())
        assertTrue(scene.isShown(TabletHandleTag))

        scene.become(tablet = false)
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))
    }

    @Test
    fun thePanesKeepWhatTheyRememberWhenTheWindowChangesClass() {
        val scene = mount()
        scene.become(tablet = true)
        val startsBefore = editorStarts
        onUi { hold!!(7) }
        scene.requestFocus(tagged(FieldTag))
        scene.settle()
        scene.typeText("kept")
        scene.settle()
        assertEquals("kept", scene.fieldText())

        scene.become(tablet = false)
        assertEquals(7, held!!())
        assertEquals("kept", scene.fieldText())

        scene.become(tablet = true)
        assertEquals(7, held!!())
        assertEquals("kept", scene.fieldText())
        assertEquals(startsBefore, editorStarts, "the editor was composed anew")
    }

    // A window made narrow shows the pane the user was in on the tablet
    @Test
    fun aNarrowedWindowShowsThePaneLastTouched() {
        val scene = mount()
        scene.become(tablet = true)
        scene.clickAt(1194 * 0.75f, 200f)
        scene.settle()
        scene.become(tablet = false)
        assertEquals(setOf(FakeNoteTag), composed.toSet())
    }

    // A tablet's panel, asked for and sent away like the drawer. Over the editor and the note it
    // moves neither and leaves when a note is chosen in it. Beside the note alone, the note makes
    // room, the panel stays when a note is chosen, and this device remembers it
    @Test
    fun aTabletsPanelComesOverTheTwoPanesAndStandsBesideOneAlone() {
        val scene = mount()
        scene.become(tablet = true)
        val editorLeft = scene.editorLeft()

        scene.send(TwoPaneEvent.ToggleDrawerOpening)
        assertEquals(editorLeft, scene.editorLeft(), 0.5f)
        assertTrue(scene.panelShows(), "the panel over the two panes")
        scene.send(TwoPaneEvent.CloseDrawer)
        assertFalse(scene.panelShows(), "a note chosen in it sends it away")
        assertFalse(settings.isPanelDocked())

        scene.clickTag(TabletDotNoteAloneTag)
        val noteLeft = scene.noteLeft()
        scene.send(TwoPaneEvent.ToggleDrawerOpening)
        assertTrue(scene.noteLeft() > noteLeft + 250f, "the note at ${scene.noteLeft()}")
        assertTrue(scene.panelShows())
        assertTrue(settings.isPanelDocked())
        scene.send(TwoPaneEvent.CloseDrawer)
        assertTrue(scene.panelShows(), "a note chosen in the panel leaves it beside the note")

        scene.send(TwoPaneEvent.ToggleDrawerOpening)
        assertEquals(noteLeft, scene.noteLeft(), 0.5f)
        assertFalse(scene.panelShows())
        assertFalse(settings.isPanelDocked())
    }

    // Edge to edge, the note has nothing beside it: a panel that stood beside it leaves, one asked
    // for comes over it, and the panel is back beside the note once the full screen is left
    @Test
    fun thePanelComesOverTheNoteEdgeToEdge() {
        val scene = mount()
        scene.become(tablet = true)
        scene.clickTag(TabletDotNoteAloneTag)
        scene.send(TwoPaneEvent.ToggleDrawerOpening)
        assertTrue(scene.noteLeft() > 300f, "the panel beside the note, at ${scene.noteLeft()}")

        scene.clickTag(TabletDotFullScreenTag)
        assertEquals(0f, scene.noteLeft(), 0.5f)
        assertFalse(scene.panelShows(), "nothing beside the note edge to edge")
        scene.send(TwoPaneEvent.OpenDrawer)
        assertTrue(scene.panelShows(), "the panel over the note")
        assertEquals(0f, scene.noteLeft(), 0.5f)
        scene.send(TwoPaneEvent.CloseDrawer)
        assertFalse(scene.panelShows())

        scene.clickTag(TabletDotFullScreenTag)
        assertTrue(scene.noteLeft() > 300f, "the panel beside the note again, at ${scene.noteLeft()}")
        assertTrue(settings.isPanelDocked())
    }

    // A tablet has no bottom bar: the rail stays at the window's edge with its list closed, and
    // its first button opens the list, then closes it
    @Test
    fun theRailsFirstButtonOpensTheListAndClosesIt() {
        settings.setView(isLandscape = true, view = TabletView.Editor)
        val scene = mount()
        scene.become(tablet = true)
        assertFalse(scene.panelShows())

        scene.clickAt(RailFirstButton, RailFirstButton)
        scene.settle()
        assertTrue(scene.panelShows(), "the list beside the editor")
        assertTrue(settings.isPanelDocked())

        scene.clickAt(RailFirstButton, RailFirstButton)
        scene.settle()
        assertFalse(scene.panelShows(), "the same button closes it")
    }

    // A note to reveal in the explorer asks for the panel: it opens one that is closed and never
    // closes one that is open. Over the two panes, a tap on the panel is the panel's and a tap
    // beside it sends it away
    @Test
    fun aPanelAskedForOpensAndNeverCloses() {
        val scene = mount()
        scene.become(tablet = true)

        scene.send(TwoPaneEvent.OpenDrawer)
        assertTrue(scene.panelShows(), "the panel over the two panes")
        scene.send(TwoPaneEvent.OpenDrawer)
        assertTrue(scene.panelShows(), "asked for again, it stays")
        scene.clickAt(250f, 500f)
        scene.settle()
        assertTrue(scene.panelShows(), "a tap on the panel leaves it there")
        scene.clickAt(900f, 500f)
        scene.settle()
        assertFalse(scene.panelShows(), "a tap beside it sends it away")

        scene.clickTag(TabletDotNoteAloneTag)
        scene.send(TwoPaneEvent.OpenDrawer)
        assertTrue(scene.panelShows() && settings.isPanelDocked(), "the panel beside the note")
        scene.send(TwoPaneEvent.OpenDrawer)
        assertTrue(scene.panelShows() && settings.isPanelDocked(), "asked for again, it stays")
    }

    // A phone's window with its drawer open that becomes a tablet's on the editor alone: the
    // panel takes over from the drawer, beside the editor
    @Test
    fun anOpenDrawerBecomesThePanelBesideTheOnePane() {
        settings.setView(isLandscape = true, view = TabletView.Editor)
        val scene = mount()
        scene.send(TwoPaneEvent.ToggleDrawerOpening)
        scene.become(tablet = true)
        assertTrue(scene.panelShows(), "the panel took over from the drawer")
        assertTrue(settings.isPanelDocked())
        assertTrue(scene.editorLeft() > 300f, "the editor at ${scene.editorLeft()}")
    }

    @Test
    fun withNoTabletTheLayoutIsThePhones() {
        isTablet = true
        val scene = mount(hasTablet = false)
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))

        onUi { paneIndex.value = 1 }
        scene.settle()
        assertEquals(setOf(FakeNoteTag), composed.toSet())
    }
}
