package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.common.window.TabletView
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.theme.ActionBarSize
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import com.melanoxy.noteelus.core.designsystem.utils.notSystemGestures
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.tablet_handle_editor_alone
import com.melanoxy.noteelus.core.resources.tablet_handle_note_alone
import com.melanoxy.noteelus.core.resources.tablet_handle_show_both
import com.melanoxy.noteelus.feature.pane.LocalPaneInUseOfTwo
import com.melanoxy.noteelus.feature.pane.PaneInUse
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.PrettyViewDockedBar
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// A tablet's two panes, look B « Feuille » (docs/design/tablet-ios.md): the phone grown up. The
// rendered note comes first, on the left, with its floating island; the editor is on the right;
// between them the coral handle with its knob. Dragged, the handle stops on a few notches; dragged
// to an edge, or sent there by one of the knob's two arrows, it gives the whole window to one pane,
// in landscape as in portrait. The note alone keeps a half knob on its right edge, where the phone
// has its pill; the editor alone keeps the phone's bottom bar: either brings the other pane back

// The gap between the two cards, which the handle's bar stands in
internal val TabletPaneGap = 20.dp
// What is left around the cards: the window's own colour shows there
internal val TabletPaneMargin = MediumPadding
// A pane is never narrower than this while both show: under it, it slides out instead of shrinking
internal val TabletPaneMinWidth = 280.dp
// Where the handle may stop between the two edges, as the note's share of the width
private val TabletNotches = listOf(1f / 3f, 0.5f, 2f / 3f)
// How wide the bar answers to a finger, along its whole height
private val BarTouchWidth = 32.dp
private val KnobSize = 40.dp
private val KnobDockedSize = 52.dp
// What the knob answers to: as tall as a finger everywhere; between the panes no wider than this,
// so that a tap on the edge of a pane's text stays the pane's; docked, as wide as it is tall
private val KnobTouchSize = 72.dp
private val KnobTouchWidthBetween = 56.dp
// Where the half knob waits, measured up from the bottom of the note: the row of its island
private val KnobDockedFromBottom = 45.dp
// The part of the way, from each edge, over which the handle turns into what waits on that edge
private const val EdgeReach = 0.12f

const val TabletHandleTag = "tablet_handle"
const val TabletHandleEditorAloneTag = "tablet_handle_editor_alone"
const val TabletHandleNoteAloneTag = "tablet_handle_note_alone"
const val TabletHandleShowBothTag = "tablet_handle_show_both"
const val TabletNoteCardTag = "tablet_note_card"
const val TabletEditorCardTag = "tablet_editor_card"

// The handle's place: 0 gives the window to the editor, 1 to the rendered note, between the two
// both show and the value is the note's share of the width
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

    fun show(view: TabletView, split: Float = this.split) {
        this.split = split
        this.view = view
        settles++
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
    actionBar: @Composable (ActionBarUiState) -> Unit,
    modifier: Modifier = Modifier,
    // The app opens on a tablet: the view is the one it was left on, and the pane index follows it.
    // Otherwise the window has just turned from a phone's into a tablet's, and the pane the user
    // is in stays in the window
    opensAsLeft: Boolean = false,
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
            state.show(tabletViewToOpen(settings.view(isLandscape), paneIndex), settings.split(isLandscape))
        }
    }
    // Whatever asks for the pane that is out of the window (« Modifier dans l'éditeur », the
    // bottom bar's switch) opens it beside the other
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
        actionBar = actionBar,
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
    actionBar: @Composable (ActionBarUiState) -> Unit,
    // The user moved the handle: what it shows now is his choice, to keep
    onViewChosen: (TabletView, Float) -> Unit,
    // The pane he last touched, 0 the editor, 1 the rendered note
    onPaneTouched: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { TabletPaneGap.toPx() }
    val marginPx = with(density) { TabletPaneMargin.toPx() }
    val minPanePx = with(density) { TabletPaneMinWidth.toPx() }
    var widthPx by remember { mutableFloatStateOf(0f) }

    // A pane the handle has pushed out of the window is not composed, as on the phone
    val isRenderedShown by remember(state) { derivedStateOf { state.position.value > 0.0005f } }
    val isEditorShown by remember(state) { derivedStateOf { state.position.value < 0.9995f } }

    // The handle goes where the view says, unless a finger holds it. Between the panes that is
    // the notch nearest to where it was left, among those this width has
    LaunchedEffect(state, state.view, state.split, state.settles, widthPx) {
        if (state.isDragging) return@LaunchedEffect
        val place = when {
            state.view != TabletView.Both -> TabletPanesState.placeOf(state.view, state.split)
            widthPx <= 0f -> state.split
            else -> tabletNotches(widthPx, minPanePx, gapPx, marginPx).minBy { abs(it - state.split) }
        }
        state.position.animateTo(place, spring(dampingRatio = 0.82f, stiffness = 380f))
    }

    val scope = rememberCoroutineScope()
    val latestOnViewChosen by rememberUpdatedState(onViewChosen)
    fun choose(place: Float) {
        val view = when (place) {
            0f -> TabletView.Editor
            1f -> TabletView.Rendered
            else -> TabletView.Both
        }
        val split = if (view == TabletView.Both) place else state.split
        state.show(view, split)
        latestOnViewChosen(view, split)
    }
    fun notches() = tabletNotches(widthPx, minPanePx, gapPx, marginPx)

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
            .background(Notee.colors.windowBg)
            .onSizeChanged { widthPx = it.width.toFloat() },
        content = {
            Box(Modifier.layoutId(TabletSlot.Rendered)) {
                if (isRenderedShown) PaneCard(
                    background = Notee.colors.cardBg,
                    tag = TabletNoteCardTag,
                    onTouched = { onPaneTouched(1) },
                    modifier = Modifier.onFocusChanged { noteHasFocus = it.hasFocus },
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            rendered()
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
            Box(Modifier.layoutId(TabletSlot.Editor)) {
                if (isEditorShown) PaneCard(
                    background = MaterialTheme.colorScheme.primaryContainer,
                    tag = TabletEditorCardTag,
                    onTouched = { onPaneTouched(0) },
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { editor() }
                        // The phone's bottom bar, with the ways to the drawer and to the note, only
                        // where the editor is alone: beside the note, the island and the handle do
                        if (state.view == TabletView.Editor && hasRoomForBars) {
                            Box(Modifier.fillMaxWidth().height(ActionBarSize)) { actionBar(actionBarUiState) }
                        }
                    }
                }
            }
            TabletHandle(
                modifier = Modifier.layoutId(TabletSlot.Handle),
                state = state,
                // The docked bar takes the row the half knob waits in, as it takes the pill's; never
                // from under the finger that holds it
                isKnobHidden = noteBarDocks && state.view == TabletView.Rendered && !state.isDragging,
                onDrag = { deltaPx ->
                    if (widthPx > 0f) scope.launch {
                        state.position.snapTo((state.position.value + deltaPx / widthPx).coerceIn(0f, 1f))
                    }
                },
                onLetGo = { velocityPx ->
                    val velocity = if (widthPx > 0f) velocityPx / widthPx else 0f
                    choose(tabletRestingPlace(state.position.value, velocity, notches()))
                },
                onEditorAlone = { choose(0f) },
                onNoteAlone = { choose(1f) },
                // Back where the handle last was between the panes. The place itself is kept as it
                // is: a narrow window that has no notch there shows the nearest, and a wide one finds
                // its own again
                onShowBoth = {
                    state.show(TabletView.Both)
                    latestOnViewChosen(TabletView.Both, state.split)
                },
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = marginPx.roundToInt()
        val halfGap = (gapPx / 2f).roundToInt()
        val widest = (width - 2 * margin).coerceAtLeast(0)
        val narrowest = minPanePx.roundToInt().coerceAtMost(widest)
        // The bar's centre runs from just left of the window, the editor alone, to just right of it
        val barMin = margin - halfGap
        val barMax = width - margin + halfGap
        val bar = (barMin + (barMax - barMin) * state.position.value).roundToInt()
        val paneHeight = (height - margin).coerceAtLeast(0)

        // A pane too narrow keeps its least width and slides out of the window with the handle
        val renderedRight = bar - halfGap
        val renderedWidth = (renderedRight - margin).coerceIn(narrowest, widest)
        val editorLeft = bar + halfGap
        val editorWidth = (width - margin - editorLeft).coerceIn(narrowest, widest)

        val renderedPlaceable = measurables.first { it.layoutId == TabletSlot.Rendered }
            .measure(Constraints.fixed(renderedWidth, paneHeight))
        val editorPlaceable = measurables.first { it.layoutId == TabletSlot.Editor }
            .measure(Constraints.fixed(editorWidth, paneHeight))
        val handlePlaceable = measurables.first { it.layoutId == TabletSlot.Handle }
            .measure(Constraints(maxWidth = width, minHeight = paneHeight, maxHeight = paneHeight))

        layout(width, height) {
            renderedPlaceable.place(renderedRight - renderedWidth, 0)
            editorPlaceable.place(editorLeft, 0)
            handlePlaceable.place(bar - handlePlaceable.width / 2, 0)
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
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(CornerShapeMaxSize)
    val latestOnTouched by rememberUpdatedState(onTouched)
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { testTag = tag }
            .clip(shape)
            .background(background)
            .border(1.dp, Notee.colors.cardBorder, shape)
            // Seen on its way down to the pane, never taken from it
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    latestOnTouched()
                }
            },
    ) { content() }
}

// The coral bar and its knob. Between the panes the knob carries two arrows, one for each pane to
// take the window. On the right edge, the note alone, it is the half knob of the drawing, down in
// the row of the island, and brings the editor back. On the left edge, the editor alone, it is
// gone: the editor's bottom bar has the switch
@Composable
private fun TabletHandle(
    state: TabletPanesState,
    isKnobHidden: Boolean,
    onDrag: (Float) -> Unit,
    onLetGo: (Float) -> Unit,
    onEditorAlone: () -> Unit,
    onNoteAlone: () -> Unit,
    onShowBoth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 between the panes, 1 on that edge
    val towardsRight by remember(state) {
        derivedStateOf { ((state.position.value - (1f - EdgeReach)) / EdgeReach).coerceIn(0f, 1f) }
    }
    val towardsLeft by remember(state) {
        derivedStateOf { ((EdgeReach - state.position.value) / EdgeReach).coerceIn(0f, 1f) }
    }
    val isGone = (state.view == TabletView.Editor && !state.isDragging && towardsLeft >= 1f) || isKnobHidden
    val isDocked = state.view == TabletView.Rendered && !state.isDragging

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

    val editorAloneLabel = stringResource(Res.string.tablet_handle_editor_alone)
    val noteAloneLabel = stringResource(Res.string.tablet_handle_note_alone)
    val showBothLabel = stringResource(Res.string.tablet_handle_show_both)

    Box(
        modifier = modifier
            .width(KnobTouchSize)
            .fillMaxHeight()
            .semantics { testTag = TabletHandleTag },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (isGone) return@Box

        // The bar, and the strip a finger takes it by
        if (!isDocked) Box(
            modifier = Modifier.width(BarTouchWidth).fillMaxHeight().then(drag),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight(0.46f)
                    .graphicsLayer { alpha = (1f - maxOf(towardsLeft, towardsRight)).coerceIn(0f, 1f) }
                    .background(Notee.colors.accent.copy(alpha = 0.55f), CircleShape),
            )
        }

        Box(
            modifier = Modifier
                // At mid-height between the panes; down in the island's row as it docks on the right
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                    val height = constraints.maxHeight
                    layout(placeable.width, height) {
                        val centred = (height - placeable.height) / 2
                        val docked = height - KnobDockedFromBottom.roundToPx() - placeable.height / 2
                        val y = centred + ((docked - centred) * towardsRight).roundToInt()
                        placeable.place(0, y.coerceIn(0, (height - placeable.height).coerceAtLeast(0)))
                    }
                }
                .graphicsLayer {
                    // A little back into the window as it docks, so that half of it shows
                    translationX = -4.dp.toPx() * towardsRight
                    alpha = 1f - towardsLeft
                }
                .size(width = lerp(KnobTouchWidthBetween, KnobTouchSize, towardsRight), height = KnobTouchSize)
                .notSystemGestures(outset = 8.dp)
                .focusProperties { canFocus = false }
                .then(drag),
            contentAlignment = Alignment.Center,
        ) {
            // What shows: the coral disc and its arrows
            Row(
                modifier = Modifier
                    .size(lerp(KnobSize, KnobDockedSize, towardsRight))
                    .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(Notee.colors.accent),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = Notee.colors.onAccent
                Box(Modifier.weight(1f), contentAlignment = if (isDocked) Alignment.Center else Alignment.CenterEnd) {
                    Icon(ActionbarIconPack.ChevronLeft, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
                // Half out of the window, the knob shows its left half only
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (!isDocked) {
                        Icon(ActionbarIconPack.ChevronRight, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                }
            }
            // What answers: each arrow is a button as tall and as wide as a finger
            Row(Modifier.fillMaxSize()) {
                if (isDocked) {
                    KnobButton(showBothLabel, TabletHandleShowBothTag, onShowBoth, Modifier.weight(1f))
                } else {
                    KnobButton(editorAloneLabel, TabletHandleEditorAloneTag, onEditorAlone, Modifier.weight(1f))
                    KnobButton(noteAloneLabel, TabletHandleNoteAloneTag, onNoteAlone, Modifier.weight(1f))
                }
            }
        }
    }
}

// One arrow of the knob: nothing to see, the disc under it draws the arrow
@Composable
private fun KnobButton(label: String, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                testTag = tag
                contentDescription = label
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    )
}
