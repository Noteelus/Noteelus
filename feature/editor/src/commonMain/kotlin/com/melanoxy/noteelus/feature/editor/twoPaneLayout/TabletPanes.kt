package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import com.melanoxy.noteelus.feature.shell.noteeTab.LocalTabsInBand
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.melanoxy.noteelus.core.common.CONTENT_ANIMATION_DURATION
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.common.window.TabletView
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.core.designsystem.theme.DustyGrayColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.TitaniumGrayColor
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.tablet_handle_editor_alone
import com.melanoxy.noteelus.core.resources.tablet_handle_note_alone
import com.melanoxy.noteelus.core.resources.tablet_handle_show_both
import com.melanoxy.noteelus.core.resources.window_control_button_maximize_minimize_composition_screen
import com.melanoxy.noteelus.feature.pane.LocalPaneAhead
import com.melanoxy.noteelus.feature.pane.LocalPaneInUseOfTwo
import com.melanoxy.noteelus.feature.pane.LocalPaneTouchBand
import com.melanoxy.noteelus.feature.pane.PaneAhead
import com.melanoxy.noteelus.feature.pane.PaneInUse
import com.melanoxy.noteelus.feature.pane.PaneTouchBand
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.PrettyViewDockedBar
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// A tablet's two panes (docs/design/tablet-ios.md): the desktop's arrangement, sized for a finger.
// The editor is on the left and the rendered note, with its floating island, on the right; between
// them the desktop's coral bar with its three grips. Dragged, the bar stops on a few notches;
// dragged to an edge it gives the whole window to one pane, in landscape as in portrait, and so do
// the three dots of the note's band, the desktop's: green for the note alone (and back to both
// panes while the note is alone), coral for the editor alone, amber for the note edge to edge.
// The editor alone keeps a tab on its right edge to bring the note back; the note alone has no
// left-edge tab and fills symmetrically to the margin. The panel's rail holds the window's left
// edge beside them, and opens the list of notes: no bottom bar

// The gap between the two cards, which the handle's bar stands in
internal val TabletPaneGap = 20.dp
// What is left around the cards: the window's own colour shows there
internal val TabletPaneMargin = MediumPadding
// A pane is never narrower than this while both show: under it, it slides out instead of shrinking
internal val TabletPaneMinWidth = 280.dp
// Where the handle may stop between the two edges, as the note's share of the width
private val TabletNotches = listOf(1f / 3f, 0.5f, 2f / 3f)
// A pane alone leaves, on the side the other went to, the gap the bar stood in: the tab stands there
private val TabletTabStrip = TabletPaneGap - TabletPaneMargin
// How wide the bar answers to a finger, along its whole height
private val BarTouchWidth = 32.dp
// The bar as the desktop draws it: half the height, wider while it is held
private val BarWidth = 8.dp
private val BarWidthHeld = 12.dp
private const val BarHeightShare = 0.5f
// The tab a pane alone keeps on its edge: what shows, and what answers to a finger
private val TabWidth = 16.dp
private val TabHeight = 72.dp
private val TabTouchWidth = 44.dp
private val TabTouchHeight = 96.dp
// The part of the way, from each edge, over which the bar turns into the tab
private const val EdgeReach = 0.12f
// One dot of the note's band: what shows, and how wide it answers
private val DotSize = 18.dp
private val DotTouchWidth = 40.dp

const val TabletHandleTag = "tablet_handle"
const val TabletHandleShowBothTag = "tablet_handle_show_both"
const val TabletDotNoteAloneTag = "tablet_dot_note_alone"
const val TabletDotEditorAloneTag = "tablet_dot_editor_alone"
const val TabletDotFullScreenTag = "tablet_dot_full_screen"
const val TabletNoteCardTag = "tablet_note_card"
const val TabletEditorCardTag = "tablet_editor_card"

// The handle's place: 0 gives the window to the editor, 1 to the rendered note, between the two
// both show and the value is the note's share of the width. The note is on the right: the more it
// has, the further left the handle stands
@Stable
internal class TabletPanesState(initialView: TabletView, initialSplit: Float) {
    var view by mutableStateOf(initialView)
        private set
    var split by mutableFloatStateOf(initialSplit)
        private set
    val position = Animatable(placeOf(initialView, initialSplit))
    var isDragging by mutableStateOf(false)

    // Counts the times a view was asked for: the handle then goes to its place even when the
    // place is the one it was let go from, which no change of [view] or [split] would tell
    var settles by mutableIntStateOf(0)
        private set

    // The note edge to edge, with nothing around it: the amber dot. Only while the note is alone,
    // and never kept: what this device remembers stays the view that showed before it
    var isFullScreen by mutableStateOf(false)
        private set
    private var viewBeforeFullScreen = TabletView.Both

    fun show(view: TabletView, split: Float = this.split) {
        this.split = split
        this.view = view
        if (view != TabletView.Rendered) isFullScreen = false
        settles++
    }

    fun showFullScreen() {
        if (!isFullScreen) viewBeforeFullScreen = view
        isFullScreen = true
        // The bar leaves with the frame: a finger that held it lets go of nothing
        isDragging = false
        show(TabletView.Rendered)
    }

    // Leaves the full screen for what showed before it: both panes, or the note alone
    fun leaveFullScreen() {
        isFullScreen = false
        show(if (viewBeforeFullScreen == TabletView.Both) TabletView.Both else TabletView.Rendered)
    }

    // The window turned to an orientation that keeps this view. Edge to edge the note stays so,
    // and leaving the full screen then goes to that view
    fun turnTo(view: TabletView, split: Float) {
        if (isFullScreen) {
            this.split = split
            viewBeforeFullScreen = view
        } else {
            show(view, split)
        }
    }

    companion object {
        fun placeOf(view: TabletView, split: Float): Float = when (view) {
            TabletView.Editor -> 0f
            TabletView.Rendered -> 1f
            TabletView.Both -> split
        }
    }
}

// The notches a window of this width has: those that leave each pane its least width, and the
// middle one whatever the width
internal fun tabletNotches(widthPx: Float, minPanePx: Float, gapPx: Float, marginPx: Float): List<Float> {
    val fits = TabletNotches.filter { share ->
        val bar = share * widthPx
        bar - gapPx / 2f - marginPx >= minPanePx && widthPx - marginPx - bar - gapPx / 2f >= minPanePx
    }
    return fits.ifEmpty { listOf(0.5f) }
}

// Where a handle let go at [place], moving at [velocity] (shares of the width a second), comes to
// rest: the nearest of the two edges and the notches to where it was heading
internal fun tabletRestingPlace(place: Float, velocity: Float, notches: List<Float>): Float {
    val heading = place + velocity * 0.15f
    return (listOf(0f) + notches + listOf(1f)).minBy { abs(it - heading) }
}

// What the two cards and the bar between them take of a window of [width], the handle at [place]:
// [framed] is 1 for the note in its card, 0 for the note edge to edge, which has neither the margin
// nor the tab's strip around it
internal class TabletPaneWidths(val margin: Int, val halfGap: Int, val bar: Int, val editor: Int, val rendered: Int)

internal fun tabletPaneWidths(
    width: Int,
    place: Float,
    framed: Float,
    gapPx: Float,
    marginPx: Float,
    stripPx: Float,
    minPanePx: Float,
): TabletPaneWidths {
    val margin = (marginPx * framed).roundToInt()
    val strip = (stripPx * framed).roundToInt()
    val halfGap = (gapPx / 2f).roundToInt()
    val widest = (width - 2 * margin).coerceAtLeast(0)
    val narrowest = minPanePx.roundToInt().coerceAtMost(widest)
    // The bar's centre runs from the middle of the right edge's gap (the editor alone, keeping
    // its right-edge tab strip) to the symmetric left margin when the note is alone (no left tab).
    val towardsLeft = ((place - (1f - EdgeReach)) / EdgeReach).coerceIn(0f, 1f)
    val leftStrip = (strip * (1f - towardsLeft)).roundToInt()
    val barMin = margin + leftStrip - halfGap
    val barMax = width - margin - strip + halfGap
    val bar = (barMax - (barMax - barMin) * place).roundToInt()
    // A pane too narrow keeps its least width and slides out of the window with the handle
    return TabletPaneWidths(
        margin = margin,
        halfGap = halfGap,
        bar = bar,
        editor = (bar - halfGap - margin).coerceIn(narrowest, widest),
        rendered = (width - margin - (bar + halfGap)).coerceIn(narrowest, widest),
    )
}

// What stands beside the panes takes of the window's width (a tablet's rail, and its list beside
// a pane alone), read while laying out: the two panes know from it the width they are going to
@Stable
internal class PanelBesideSpace(
    // What it takes now, on its way in or out too
    val now: () -> Int,
    // What it takes once the panes show one of them alone or both, the note edge to edge or not
    val there: (onePane: Boolean, edgeToEdge: Boolean) -> Int,
)

internal val NoPanelBeside = PanelBesideSpace(now = { 0 }, there = { _, _ -> 0 })

// The view the tablet opens on: the one this device left for this orientation, widened to both
// panes when it would hide the pane the user is in (paneIndex: 0 the editor, 1 the rendered note)
internal fun tabletViewToOpen(kept: TabletView, paneIndex: Int): TabletView =
    if (kept.hides(paneIndex)) TabletView.Both else kept

// Whether this view leaves the pane of [paneIndex] out of the window
internal fun TabletView.hides(paneIndex: Int): Boolean =
    (this == TabletView.Rendered && paneIndex == 0) || (this == TabletView.Editor && paneIndex == 1)

// What the layout needs to show a tablet's two panes: whether the window is a tablet's now, and
// what this device remembers of them
@Stable
internal class TabletLayout(val isTablet: Boolean, val settings: TabletSettings)

// The two panes with what this device remembers of them: the view and the handle's place for each
// orientation. The phone's pane index goes on saying which pane the user is in, so that a window
// made narrow again shows that one
@Composable
internal fun TabletTwoPanes(
    settings: TabletSettings,
    paneIndex: Int,
    onPaneIndexChange: (Int) -> Unit,
    actionBarUiState: ActionBarUiState,
    floatingBarState: PrettyViewFloatingBarState,
    hasRoomForBars: Boolean,
    editor: @Composable () -> Unit,
    rendered: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    // The app opens on a tablet: the view is the one it was left on, and the pane index follows it.
    // Otherwise the window has just turned from a phone's into a tablet's, and the pane the user
    // is in stays in the window
    opensAsLeft: Boolean = false,
    // The view in the window, both panes or one alone, and whether the note is edge to edge,
    // whenever either changes
    onViewShown: (TabletView, Boolean) -> Unit = { _, _ -> },
    // The width the rail and the list beside the panes take
    panel: PanelBesideSpace = NoPanelBeside,
) {
    val windowInfo = LocalWindowInfo.current
    val isLandscape by remember(windowInfo) {
        derivedStateOf { windowInfo.containerSize.let { it.width >= it.height } }
    }
    val state = remember(settings) {
        val kept = settings.view(isLandscape)
        TabletPanesState(if (opensAsLeft) kept else tabletViewToOpen(kept, paneIndex), settings.split(isLandscape))
    }
    var isOpeningAsLeft by remember(state) { mutableStateOf(opensAsLeft) }

    // The window turned: the view this device left for that orientation
    var shownLandscape by remember { mutableStateOf(isLandscape) }
    LaunchedEffect(isLandscape) {
        if (shownLandscape != isLandscape) {
            shownLandscape = isLandscape
            state.turnTo(tabletViewToOpen(settings.view(isLandscape), paneIndex), settings.split(isLandscape))
        }
    }
    // Whatever asks for the pane that is out of the window (« Modifier dans l'éditeur ») opens it
    // beside the other
    LaunchedEffect(paneIndex) {
        if (isOpeningAsLeft) {
            isOpeningAsLeft = false
            when (state.view) {
                TabletView.Editor -> if (paneIndex != 0) onPaneIndexChange(0)
                TabletView.Rendered -> if (paneIndex != 1) onPaneIndexChange(1)
                TabletView.Both -> Unit
            }
        } else if (state.view.hides(paneIndex)) {
            state.show(TabletView.Both)
            settings.setView(isLandscape, TabletView.Both)
        }
    }
    // The island's search and tools go with the note
    LaunchedEffect(state.view) {
        if (state.view == TabletView.Editor) floatingBarState.collapse()
    }
    val latestOnViewShown by rememberUpdatedState(onViewShown)
    LaunchedEffect(state.view, state.isFullScreen) { latestOnViewShown(state.view, state.isFullScreen) }
    // The search closed from elsewhere (the editor's own keys): the island folds with it
    floatingBarState.searchBarUiState?.let { search ->
        val isSearchOpen by search.isSearchBarEditorVisible.collectAsState()
        LaunchedEffect(isSearchOpen) {
            if (!isSearchOpen && floatingBarState.islandMode == PrettyIslandMode.Search) floatingBarState.collapse()
        }
    }

    TabletPanes(
        modifier = modifier,
        state = state,
        paneIndex = paneIndex,
        actionBarUiState = actionBarUiState,
        floatingBarState = floatingBarState,
        hasRoomForBars = hasRoomForBars,
        editor = editor,
        rendered = rendered,
        panel = panel,
        onViewChosen = { view, split ->
            settings.setView(isLandscape, view)
            when (view) {
                TabletView.Both -> settings.setSplit(isLandscape, split)
                TabletView.Rendered -> onPaneIndexChange(1)
                TabletView.Editor -> onPaneIndexChange(0)
            }
        },
        onPaneTouched = { index -> if (state.view == TabletView.Both) onPaneIndexChange(index) },
    )
}

private enum class TabletSlot { Rendered, Editor, Handle }

@Composable
internal fun TabletPanes(
    state: TabletPanesState,
    // The pane the user is in, 0 the editor, 1 the rendered note
    paneIndex: Int,
    actionBarUiState: ActionBarUiState,
    floatingBarState: PrettyViewFloatingBarState,
    hasRoomForBars: Boolean,
    editor: @Composable () -> Unit,
    rendered: @Composable () -> Unit,
    // The user moved the handle: what it shows now is his choice, to keep
    onViewChosen: (TabletView, Float) -> Unit,
    // The pane he last touched, 0 the editor, 1 the rendered note
    onPaneTouched: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // The width the rail and the list beside the panes take
    panel: PanelBesideSpace = NoPanelBeside,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { TabletPaneGap.toPx() }
    val marginPx = with(density) { TabletPaneMargin.toPx() }
    val stripPx = with(density) { TabletTabStrip.toPx() }
    val minPanePx = with(density) { TabletPaneMinWidth.toPx() }
    // The window's width, kept while it is measured: what lays out in that pass reads that pass's
    var widthPx by remember { mutableIntStateOf(0) }
    // That width with what stands beside the panes: the same all the way in or out of the rail
    // and of the list, so that nothing read from it changes while they move
    var widthWithPanelPx by remember { mutableIntStateOf(0) }

    // A pane the handle has pushed out of the window is not composed, as on the phone
    val isRenderedShown by remember(state) { derivedStateOf { state.position.value > 0.0005f } }
    val isEditorShown by remember(state) { derivedStateOf { state.position.value < 0.9995f } }

    // The width the panes are going to: the window's, less what stands beside them in the view
    // that is coming
    val widthThere = remember(state, panel) {
        { widthWithPanelPx - panel.there(state.view != TabletView.Both, state.isFullScreen) }
    }
    // The handle goes where the view says, unless a finger holds it. Between the panes that is
    // the notch nearest to where it was left, among those the width they are going to has
    val place by remember(state, widthThere, density) {
        derivedStateOf {
            when {
                state.view != TabletView.Both -> TabletPanesState.placeOf(state.view, state.split)
                widthWithPanelPx <= 0 -> state.split
                else -> tabletNotches(widthThere().toFloat(), minPanePx, gapPx, marginPx).minBy { abs(it - state.split) }
            }
        }
    }
    LaunchedEffect(state, place, state.settles) {
        if (state.isDragging) return@LaunchedEffect
        state.position.animateTo(place, spring(dampingRatio = 0.82f, stiffness = 380f))
    }

    val scope = rememberCoroutineScope()
    val latestOnViewChosen by rememberUpdatedState(onViewChosen)
    val latestOnPaneTouched by rememberUpdatedState(onPaneTouched)
    val choose = remember(state) {
        { place: Float ->
            val view = when (place) {
                0f -> TabletView.Editor
                1f -> TabletView.Rendered
                else -> TabletView.Both
            }
            val split = if (view == TabletView.Both) place else state.split
            state.show(view, split)
            latestOnViewChosen(view, split)
        }
    }
    // Back where the handle last was between the panes. The place itself is kept as it is: a
    // narrow window that has no notch there shows the nearest, and a wide one finds its own again
    val showBoth = remember(state) {
        {
            state.show(TabletView.Both)
            latestOnViewChosen(TabletView.Both, state.split)
        }
    }
    // The note's band ends with the layout's three dots. The full screen is not a view the device
    // keeps: it leaves what it remembers as it was
    val dotTouch = remember { DotTouch() }
    val band = remember(state) {
        PaneTouchBand {
            TabletBandDots(
                state = state,
                touch = dotTouch,
                onNoteAlone = { choose(1f) },
                onShowBoth = showBoth,
                onEditorAlone = { choose(0f) },
                onFullScreen = {
                    latestOnPaneTouched(1)
                    state.showFullScreen()
                },
                onLeaveFullScreen = { state.leaveFullScreen() },
            )
        }
    }
    // 0 the note in its card, 1 the note edge to edge
    val fullScreen = animateFloatAsState(
        targetValue = if (state.isFullScreen) 1f else 0f,
        animationSpec = tween(CONTENT_ANIMATION_DURATION),
        label = "note full screen",
    )
    // The notches a handle let go may stop on: those of the width the two panes will have
    fun notches() = tabletNotches(
        (widthWithPanelPx - panel.there(false, false)).toFloat(), minPanePx, gapPx, marginPx,
    )

    // Where each card is going, for what it shows to be laid out once for there and not on every
    // frame of the way (PaneAhead). The editor's card keeps its left edge, the note's its right one
    val aheads = remember(state, panel, density, widthThere) {
        val now = { tabletPaneWidths(widthPx, state.position.value, 1f - fullScreen.value, gapPx, marginPx, stripPx, minPanePx) }
        val there = {
            tabletPaneWidths(widthThere(), place, if (state.isFullScreen) 0f else 1f, gapPx, marginPx, stripPx, minPanePx)
        }
        val isHeld = { state.isDragging }
        PaneAhead(
            widthAhead = { there().editor - now().editor },
            isLeaving = { place == 1f },
            isHeld = isHeld,
            alignsEnd = { false },
        ) to PaneAhead(
            widthAhead = { there().rendered - now().rendered },
            isLeaving = { place == 0f },
            isHeld = isHeld,
            alignsEnd = { true },
        )
    }

    // The note's island docks into a bar while it is unfolded, or while the keyboard is up for the
    // note: typing in the editor beside it leaves the island where it floats
    var noteHasFocus by remember { mutableStateOf(false) }
    val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
    val isKeyboardForTheNote = isSoftKeyboardOpen && noteHasFocus
    val noteBarDocks = floatingBarState.islandMode != PrettyIslandMode.Compact || isKeyboardForTheNote

    // Side by side, each pane knows the other is there and which one the user is in: the note does
    // not take the caret from the editor, and the search shows once
    val paneInUse = when {
        !isRenderedShown || !isEditorShown -> null
        paneIndex == 0 -> PaneInUse.Editor
        else -> PaneInUse.Note
    }

    CompositionLocalProvider(LocalPaneInUseOfTwo provides paneInUse) {
    Layout(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Notee.colors.windowBg),
        content = {
            Box(Modifier.layoutId(TabletSlot.Editor)) {
                if (isEditorShown) PaneCard(
                    background = MaterialTheme.colorScheme.primaryContainer,
                    tag = TabletEditorCardTag,
                    onTouched = { onPaneTouched(0) },
                ) {
                    // Its tabs in a band the height and the colour of the note's. No bottom bar: the
                    // rail opens the list, and the handle's tab brings the note back
                    CompositionLocalProvider(LocalTabsInBand provides true, LocalPaneAhead provides aheads.first) {
                        editor()
                    }
                }
            }
            Box(Modifier.layoutId(TabletSlot.Rendered)) {
                if (isRenderedShown) PaneCard(
                    background = Notee.colors.cardBg,
                    tag = TabletNoteCardTag,
                    onTouched = { onPaneTouched(1) },
                    modifier = Modifier.onFocusChanged { noteHasFocus = it.hasFocus },
                    fullScreen = { fullScreen.value },
                    dotTouch = dotTouch,
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            CompositionLocalProvider(LocalPaneTouchBand provides band, LocalPaneAhead provides aheads.second) {
                                rendered()
                            }
                            if (hasRoomForBars && !noteBarDocks) PrettyViewFloatingIslands(
                                state = floatingBarState,
                                actionBarUiState = actionBarUiState,
                                // The handle stands in for the pill that switches views on the phone
                                hasSwitchPill = false,
                            )
                        }
                        if (hasRoomForBars && noteBarDocks) PrettyViewDockedBar(
                            state = floatingBarState,
                            actionBarUiState = actionBarUiState,
                            isSoftKeyboardOpen = isKeyboardForTheNote,
                        )
                    }
                }
            }
            TabletHandle(
                modifier = Modifier.layoutId(TabletSlot.Handle),
                state = state,
                // A finger going left gives the note, on the right, more of the width
                onDrag = { deltaPx ->
                    if (widthPx > 0) scope.launch {
                        state.position.snapTo((state.position.value - deltaPx / widthPx).coerceIn(0f, 1f))
                    }
                },
                onLetGo = { velocityPx ->
                    val velocity = if (widthPx > 0) -velocityPx / widthPx else 0f
                    choose(tabletRestingPlace(state.position.value, velocity, notches()))
                },
                fullScreen = { fullScreen.value },
                onShowBoth = showBoth,
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // Before the panes are measured: each lays its content out from it for where it is going
        widthPx = width
        widthWithPanelPx = width + panel.now()
        val panes = tabletPaneWidths(width, state.position.value, 1f - fullScreen.value, gapPx, marginPx, stripPx, minPanePx)
        val paneHeight = (height - panes.margin).coerceAtLeast(0)

        val renderedPlaceable = measurables.first { it.layoutId == TabletSlot.Rendered }
            .measure(Constraints.fixed(panes.rendered, paneHeight))
        val editorPlaceable = measurables.first { it.layoutId == TabletSlot.Editor }
            .measure(Constraints.fixed(panes.editor, paneHeight))
        val handlePlaceable = measurables.first { it.layoutId == TabletSlot.Handle }
            .measure(Constraints(maxWidth = width, minHeight = paneHeight, maxHeight = paneHeight))

        layout(width, height) {
            editorPlaceable.place(panes.bar - panes.halfGap - panes.editor, 0)
            renderedPlaceable.place(panes.bar + panes.halfGap, 0)
            handlePlaceable.place(panes.bar - handlePlaceable.width / 2, 0)
        }
    }
    }
}

// A pane as a card on the window's colour, as the desktop frames its own
@Composable
private fun PaneCard(
    background: Color,
    tag: String,
    onTouched: () -> Unit,
    modifier: Modifier = Modifier,
    // 0 a card, 1 the window itself: no corner, no border
    fullScreen: () -> Float = { 0f },
    dotTouch: DotTouch? = null,
    content: @Composable () -> Unit,
) {
    val framed = 1f - fullScreen()
    val shape = RoundedCornerShape(CornerShapeMaxSize * framed)
    val latestOnTouched by rememberUpdatedState(onTouched)
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { testTag = tag }
            .clip(shape)
            .background(background)
            .border(1.dp, Notee.colors.cardBorder.copy(alpha = Notee.colors.cardBorder.alpha * framed), shape)
            // Seen on its way down to the pane, never taken from it, and answered once the pane's
            // own controls have seen it: a touch on one of the band's dots is not a touch of the pane
            .pointerInput(dotTouch) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Whatever an earlier touch left: a second finger on a dot is never read here
                    dotTouch?.isOnDot = false
                    if (dotTouch != null) awaitPointerEvent(PointerEventPass.Final)
                    val isOnDot = dotTouch?.isOnDot == true
                    dotTouch?.isOnDot = false
                    if (!isOnDot) latestOnTouched()
                }
            },
    ) { content() }
}

// The bar, the desktop's: half the height, three grips, wider while a finger holds it. Sent to
// the right edge (editor alone) it turns into a tab that brings the note back with a tap or a
// drag. Sent to the left edge (note alone) it fades out instead of docking a tab: the note's top
// header dot brings both panes back. Edge to edge, the note has no handle either
@Composable
private fun TabletHandle(
    state: TabletPanesState,
    onDrag: (Float) -> Unit,
    onLetGo: (Float) -> Unit,
    onShowBoth: () -> Unit,
    fullScreen: () -> Float,
    modifier: Modifier = Modifier,
) {
    // 0 between the panes, 1 on that edge: the left one, where the note has the window, and the
    // right one, where the editor has it
    val towardsLeft by remember(state) {
        derivedStateOf { ((state.position.value - (1f - EdgeReach)) / EdgeReach).coerceIn(0f, 1f) }
    }
    val towardsRight by remember(state) {
        derivedStateOf { ((EdgeReach - state.position.value) / EdgeReach).coerceIn(0f, 1f) }
    }
    val isDockedRight = state.view == TabletView.Editor && !state.isDragging

    val draggableState = rememberDraggableState { onDrag(it) }
    val drag = Modifier.draggable(
        state = draggableState,
        orientation = Orientation.Horizontal,
        onDragStarted = { state.isDragging = true },
        onDragStopped = { velocity ->
            state.isDragging = false
            onLetGo(velocity)
        },
    )

    // A handle that leaves while a finger holds it never hears the finger lift
    DisposableEffect(state) { onDispose { state.isDragging = false } }

    val showBothLabel = stringResource(Res.string.tablet_handle_show_both)
    val barWidth by animateDpAsState(
        targetValue = if (state.isDragging) BarWidthHeld else BarWidth,
        animationSpec = tween(CONTENT_ANIMATION_DURATION),
        label = "bar width",
    )
    val barAlpha by animateFloatAsState(
        targetValue = if (state.isDragging || isDockedRight) 1f else 0.7f,
        animationSpec = tween(CONTENT_ANIMATION_DURATION),
        label = "bar colour",
    )

    BoxWithConstraints(
        modifier = modifier
            .width(TabTouchWidth)
            .fillMaxHeight()
            .semantics { testTag = TabletHandleTag }
            .graphicsLayer { alpha = (1f - fullScreen()) * (1f - towardsLeft) },
        contentAlignment = Alignment.Center,
    ) {
        if (state.isFullScreen || (state.view == TabletView.Rendered && !state.isDragging)) return@BoxWithConstraints

        // How far the bar has turned into the right-edge tab
        val docked = towardsRight
        val paneHeight = maxHeight
        // What answers: between the panes a strip along the whole height, which a finger drags; on
        // the right edge the tab's own reach, which a tap or a drag brings back
        Box(
            modifier = Modifier
                .size(
                    width = if (isDockedRight) TabTouchWidth else BarTouchWidth,
                    height = if (isDockedRight) TabTouchHeight else paneHeight,
                )
                .notSystemGestures(outset = 8.dp)
                .focusProperties { canFocus = false }
                .then(drag)
                .then(
                    if (isDockedRight) Modifier
                        .semantics {
                            testTag = TabletHandleShowBothTag
                            contentDescription = showBothLabel
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onShowBoth,
                        )
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // What shows: one shape, the bar with its grips or the right-edge tab with its arrow
            Box(
                modifier = Modifier
                    .size(
                        width = lerp(barWidth, TabWidth, docked),
                        height = lerp(paneHeight * BarHeightShare, TabHeight, docked),
                    )
                    .background(
                        Notee.colors.accent.copy(alpha = barAlpha),
                        RoundedCornerShape(lerp(4.dp, TabWidth / 2, docked)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.graphicsLayer { alpha = 1f - docked },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .size(width = 4.dp, height = 8.dp)
                                .background(Notee.colors.onAccent.copy(alpha = 0.9f), CircleShape),
                        )
                    }
                }
                // The arrow points left, where the folded note comes back from
                Icon(
                    imageVector = ActionbarIconPack.ChevronLeft,
                    contentDescription = null,
                    tint = Notee.colors.onAccent,
                    modifier = Modifier.size(14.dp).graphicsLayer { alpha = docked },
                )
            }
        }
    }
}

// A finger that came down on one of the band's dots: the dot says so on the touch's way up to the
// card, which then leaves the choice of the pane to the dot
private class DotTouch { var isOnDot = false }

// The three dots at the end of the note's band, the desktop's, each as wide as a finger: green
// gives the window to the note (and restores both panes while the note is alone), coral gives it
// to the editor, amber puts the note edge to edge. Full screen has one dot only, which leaves it
@Composable
private fun RowScope.TabletBandDots(
    state: TabletPanesState,
    touch: DotTouch,
    onNoteAlone: () -> Unit,
    onShowBoth: () -> Unit,
    onEditorAlone: () -> Unit,
    onFullScreen: () -> Unit,
    onLeaveFullScreen: () -> Unit,
) {
    val fullScreenLabel = stringResource(Res.string.window_control_button_maximize_minimize_composition_screen)
    if (state.isFullScreen) {
        BandDot(touch, TitaniumGrayColor, NoteeIconPack.MinimizeTraffic, fullScreenLabel, TabletDotFullScreenTag, onLeaveFullScreen)
        return
    }
    if (state.view == TabletView.Both) BandDot(
        touch = touch,
        color = ForestGreenColor,
        icon = NoteeIconPack.CaretLeft,
        label = stringResource(Res.string.tablet_handle_note_alone),
        tag = TabletDotNoteAloneTag,
        onClick = onNoteAlone,
    ) else if (state.view == TabletView.Rendered) BandDot(
        touch = touch,
        color = ForestGreenColor,
        icon = NoteeIconPack.CaretRight,
        label = stringResource(Res.string.tablet_handle_show_both),
        tag = TabletHandleShowBothTag,
        onClick = onShowBoth,
    )
    BandDot(
        touch = touch,
        color = CoralOrangeColor,
        icon = NoteeIconPack.CaretRight,
        label = stringResource(Res.string.tablet_handle_editor_alone),
        tag = TabletDotEditorAloneTag,
        onClick = onEditorAlone,
    )
    BandDot(touch, AmberGoldColor, NoteeIconPack.ExpandTraffic, fullScreenLabel, TabletDotFullScreenTag, onFullScreen)
}

// One dot. No pointer hovers on a tablet to reveal its sign, so the sign always shows
@Composable
private fun RowScope.BandDot(
    touch: DotTouch,
    color: Color,
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(DotTouchWidth)
            .semantics {
                testTag = tag
                contentDescription = label
            }
            .pointerInput(touch) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    touch.isOnDot = true
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = DustyGrayColor,
            modifier = Modifier
                .size(DotSize)
                .graphicsLayer {
                    val scale = if (isPressed) 0.86f else 1f
                    scaleX = scale
                    scaleY = scale
                }
                .background(color, CircleShape),
        )
    }
}
