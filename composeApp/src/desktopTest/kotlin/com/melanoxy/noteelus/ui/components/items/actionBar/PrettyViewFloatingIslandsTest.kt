package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.screens.composition.KeepsPaneCaretOverKeyboard
import com.melanoxy.noteelus.ui.screens.composition.PaneTouchCaretTracker
import com.melanoxy.noteelus.ui.screens.composition.paneTouchBringIntoViewMargin
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditorUiState
import com.melanoxy.noteelus.ui.screens.composition.PaneInsertKind
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PrettyViewFloatingIslandsTest {

    private fun hasTag(tag: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.TestTag) == tag
    }

    private fun TestScene.advanceFrames(steps: Int = 10, stepMillis: Long = 50L) {
        repeat(steps) {
            clockMillis += stepMillis
            renderFrame()
            Thread.sleep(20)
        }
    }

    private fun actionBarState(clicks: MutableList<ActionBarAction>) = ActionBarUiState(
        actionStateItems = emptyList(),
        explorerToolItem = emptyList(),
        onActionClick = { clicks += it },
        explorerEventSharedFlow = MutableSharedFlow(),
        explorerTreeStateFlow = MutableStateFlow(NotesTree()),
    )

    private fun searchState(visible: MutableStateFlow<Boolean> = MutableStateFlow(false)): SearchBarEditorUiState {
        val query = MutableStateFlow("")
        return SearchBarEditorUiState(
            isSearchBarEditorVisible = visible,
            searchBarUiState = NoteeSearchBarUiState(
                searchFieldValueStateFlow = query,
                onSearchBarTextFieldValueChange = { query.value = it },
            ),
            replaceBarUiState = NoteeSearchBarUiState(
                searchFieldValueStateFlow = MutableStateFlow(""),
                onSearchBarTextFieldValueChange = {},
            ),
            onNavigateToNextOrPreviousFoundItemClicked = {},
            onReplaceClicked = {},
            onReplaceAllClicked = {},
            onToggleSearchBar = { visible.value = !visible.value },
        )
    }

    @Test
    fun resolvePillReleaseSnapsAndStashesCorrectly() {
        val w = 360f
        val h = 700f
        val pillW = 58f
        val pillH = 46f
        val marginX = 14f
        val topLimit = 16f
        val bottomLimit = h - 14f - pillH
        val peek = 22f
        val whiteTopLimit = bottomLimit - 58f

        val snapRight = resolvePillRelease(
            x = 240f, y = 300f, velocityX = 0f,
            containerWidth = w, containerHeight = h,
            pillWidth = pillW, pillHeight = pillH,
            marginX = marginX, topLimit = topLimit, bottomLimit = bottomLimit,
            peekWidth = peek, stashThresholdPx = 8f, flickVelocityPxPerSec = 420f,
            whiteIslandVisible = true, whiteIslandTopLimit = whiteTopLimit,
        )
        assertEquals(PillEdgeSide.Right, snapRight.side)
        assertFalse(snapRight.isStashed)
        assertEquals(w - marginX - pillW, snapRight.targetX)
        assertEquals(300f, snapRight.targetY)

        val stashRightByPosition = resolvePillRelease(
            x = w - pillW + 12f, y = 320f, velocityX = 0f,
            containerWidth = w, containerHeight = h,
            pillWidth = pillW, pillHeight = pillH,
            marginX = marginX, topLimit = topLimit, bottomLimit = bottomLimit,
            peekWidth = peek, stashThresholdPx = 8f, flickVelocityPxPerSec = 420f,
            whiteIslandVisible = true, whiteIslandTopLimit = whiteTopLimit,
        )
        assertEquals(PillEdgeSide.Right, stashRightByPosition.side)
        assertTrue(stashRightByPosition.isStashed)
        assertEquals(w - peek, stashRightByPosition.targetX)

        val stashLeftByFlick = resolvePillRelease(
            x = 40f, y = 250f, velocityX = -600f,
            containerWidth = w, containerHeight = h,
            pillWidth = pillW, pillHeight = pillH,
            marginX = marginX, topLimit = topLimit, bottomLimit = bottomLimit,
            peekWidth = peek, stashThresholdPx = 8f, flickVelocityPxPerSec = 420f,
            whiteIslandVisible = true, whiteIslandTopLimit = whiteTopLimit,
        )
        assertEquals(PillEdgeSide.Left, stashLeftByFlick.side)
        assertTrue(stashLeftByFlick.isStashed)
        assertEquals(-(pillW - peek), stashLeftByFlick.targetX)

        val leftAvoidsWhiteIsland = resolvePillRelease(
            x = 20f, y = bottomLimit, velocityX = 0f,
            containerWidth = w, containerHeight = h,
            pillWidth = pillW, pillHeight = pillH,
            marginX = marginX, topLimit = topLimit, bottomLimit = bottomLimit,
            peekWidth = peek, stashThresholdPx = 8f, flickVelocityPxPerSec = 420f,
            whiteIslandVisible = true, whiteIslandTopLimit = whiteTopLimit,
        )
        assertEquals(PillEdgeSide.Left, leftAvoidsWhiteIsland.side)
        assertFalse(leftAvoidsWhiteIsland.isStashed)
        assertEquals(whiteTopLimit, leftAvoidsWhiteIsland.targetY)
    }

    @Test
    fun scrollDeltaHidesOnDownAndRevealsOnUpOrEdges() {
        val state = PrettyViewFloatingBarState()
        assertFalse(state.isWhiteHiddenByScroll)

        // Downward scroll past 28px threshold hides white island
        state.onScrollDelta(deltaY = -30f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isWhiteHiddenByScroll)

        // Upward scroll past 14px threshold reveals it
        state.onScrollDelta(deltaY = 16f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isWhiteHiddenByScroll)

        // Reaching top or bottom always reveals it
        state.onScrollDelta(deltaY = -30f, isAtTop = false, isAtBottom = false)
        assertTrue(state.isWhiteHiddenByScroll)
        state.onScrollDelta(deltaY = -10f, isAtTop = false, isAtBottom = true)
        assertFalse(state.isWhiteHiddenByScroll)

        // Expanded island never hides on scroll
        state.openInsert()
        state.onScrollDelta(deltaY = -80f, isAtTop = false, isAtBottom = false)
        assertFalse(state.isWhiteHiddenByScroll)
    }

    @Test
    fun compactIslandAndSwitchPillWorkAndVanishOnExpand() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        val inserted = mutableListOf<PaneInsertKind>()
        val formatted = mutableListOf<PrettyFormatTool>()
        val searchVisible = MutableStateFlow(false)
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            searchBarUiState = searchState(searchVisible)
            onInsertBlock = { inserted += it }
            onFormatTool = { formatted += it }
        }

        TestScene(360, 640) {
            NoteeTheme {
                PrettyViewFloatingIslands(
                    state = state,
                    actionBarUiState = actionBarState(clicks),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()

            // White island is enlarged for easy mobile tapping, and orange pill starts stashed on right edge
            val whiteBounds = assertNotNull(scene.boundsOf(hasTag("pretty_white_island")))
            assertTrue(whiteBounds.width >= 190f && whiteBounds.height >= 54f, "Expected enlarged white island, got $whiteBounds")
            val stashedPillBounds = assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
            assertTrue(stashedPillBounds.left >= 360f - 26f, "Expected pill stashed on right edge, got $stashedPillBounds")

            // Tap drawer button inside white island
            scene.clickOn(hasTag("pretty_island_drawer"))
            scene.advanceFrames(3)
            assertEquals(listOf(ActionBarAction.OnToggleDrawerButtonClicked), clicks.toList())
            clicks.clear()

            // First tap on stashed accent pill un-stashes it without switching views
            scene.clickAt(350f, stashedPillBounds.center.y)
            scene.advanceFrames(16)
            assertEquals(emptyList(), clicks.toList())
            val unstashedPillBounds = assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
            assertTrue(unstashedPillBounds.left < 360f - 58f, "Expected pill unstashed, got $unstashedPillBounds")

            // Second tap on unstashed accent pill switches view
            scene.clickOn(hasTag("pretty_accent_pill"))
            scene.advanceFrames(3)
            assertEquals(listOf(ActionBarAction.OnToggleSwitchViewButtonClicked), clicks.toList())
            clicks.clear()

            // Expand to Search: search bar becomes visible and accent pill disappears completely
            assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
            scene.clickOn(hasTag("pretty_island_search"))
            scene.advanceFrames(16)
            assertEquals(PrettyIslandMode.Search, state.islandMode)
            assertTrue(searchVisible.value)
            assertEquals(null, scene.boundsOf(hasTag("pretty_accent_pill")))

            // Close back to compact: accent pill returns
            scene.clickOn(hasTag("pretty_island_close"))
            scene.advanceFrames(16)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
            assertFalse(searchVisible.value)
            assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))

            // Expand to Insert: height grows to 2-row tools card and accent pill disappears
            scene.clickOn(hasTag("pretty_island_insert"))
            scene.advanceFrames(16)
            assertEquals(PrettyIslandMode.Insert, state.islandMode)
            assertEquals(null, scene.boundsOf(hasTag("pretty_accent_pill")))
            val expandedWhiteBounds = assertNotNull(scene.boundsOf(hasTag("pretty_white_island")))
            assertTrue(expandedWhiteBounds.height >= 100f, "Expected 2-row tools island height, got $expandedWhiteBounds")

            // Tap Bold format chip: invokes onFormatTool and keeps Insert tools open
            scene.clickOn(hasTag("pretty_format_chip_Bold"))
            scene.advanceFrames(4)
            assertEquals(listOf(PrettyFormatTool.Bold), formatted)
            assertEquals(PrettyIslandMode.Insert, state.islandMode)

            // Pick a block chip: invokes onInsertBlock and collapses back to compact
            scene.clickOn(hasTag("pretty_insert_chip_Heading2"))
            scene.advanceFrames(16)
            assertEquals(listOf(PaneInsertKind.Heading2), inserted)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
            assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
        }
    }

    @Test
    fun linkFormatToolInvokesCallbackAndCollapses() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        val formatted = mutableListOf<PrettyFormatTool>()
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            onFormatTool = { formatted += it }
        }

        TestScene(1200, 640) {
            NoteeTheme {
                PrettyViewFloatingIslands(
                    state = state,
                    actionBarUiState = actionBarState(clicks),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            scene.clickOn(hasTag("pretty_island_insert"))
            scene.advanceFrames(16)
            assertEquals(PrettyIslandMode.Insert, state.islandMode)

            scene.clickOn(hasTag("pretty_format_chip_Link"))
            scene.advanceFrames(16)
            assertEquals(listOf(PrettyFormatTool.Link), formatted)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
        }
    }

    @Test
    fun tappingInsertAndFormatChipPreservesTextFocus() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        val formatted = mutableListOf<PrettyFormatTool>()
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            onFormatTool = { formatted += it }
        }
        var isTextFocused = false
        var everLostFocusAfterGain = false
        var gainedOnce = false

        TestScene(360, 640) {
            NoteeTheme {
                Box(Modifier.fillMaxSize()) {
                    val focusRequester = remember { FocusRequester() }
                    var text by remember { mutableStateOf("Hello world") }
                    LaunchedEffect(Unit) { focusRequester.requestFocus() }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier
                            .focusRequester(focusRequester)
                            .onFocusChanged {
                                isTextFocused = it.isFocused
                                if (it.isFocused) gainedOnce = true
                                else if (gainedOnce) everLostFocusAfterGain = true
                            }
                            .semantics { testTag = "editor_field" },
                    )
                    PrettyViewFloatingIslands(
                        state = state,
                        actionBarUiState = actionBarState(clicks),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            scene.advanceFrames(4)
            assertTrue(isTextFocused, "Expected text field to start focused")

            scene.clickOn(hasTag("pretty_island_insert"))
            scene.advanceFrames(16)
            assertTrue(isTextFocused && !everLostFocusAfterGain, "Opening + tools must keep text focus")

            scene.clickOn(hasTag("pretty_format_chip_Bold"))
            scene.advanceFrames(4)
            assertEquals(listOf(PrettyFormatTool.Bold), formatted)
            assertTrue(isTextFocused && !everLostFocusAfterGain, "Tapping Bold chip must keep text focus")
        }
    }

    @Test
    fun dockedKeyboardBarIsSingleRowWithDirectFormattingAndPreservesFocus() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        val formatted = mutableListOf<PrettyFormatTool>()
        val inserted = mutableListOf<PaneInsertKind>()
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            onFormatTool = { formatted += it }
            onInsertBlock = { inserted += it }
        }
        var isTextFocused = false
        var everLostFocusAfterGain = false
        var gainedOnce = false

        TestScene(360, 420) {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val focusRequester = remember { FocusRequester() }
                        var text by remember { mutableStateOf("Hello world") }
                        LaunchedEffect(Unit) { focusRequester.requestFocus() }
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier
                                .focusRequester(focusRequester)
                                .onFocusChanged {
                                    isTextFocused = it.isFocused
                                    if (it.isFocused) gainedOnce = true
                                    else if (gainedOnce) everLostFocusAfterGain = true
                                }
                                .semantics { testTag = "docked_editor_field" },
                        )
                    }
                    PrettyViewDockedBar(
                        state = state,
                        actionBarUiState = actionBarState(clicks),
                        isSoftKeyboardOpen = true,
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            scene.advanceFrames(4)
            assertTrue(isTextFocused, "Expected text field to start focused")

            val compactBar = assertNotNull(scene.boundsOf(hasTag("pretty_docked_bar")))
            assertTrue(compactBar.height <= 56f, "Expected single-row docked keyboard bar, got $compactBar")

            // 1-tap formatting is directly available without opening +
            scene.clickOn(hasTag("pretty_format_chip_Bold"))
            scene.advanceFrames(4)
            assertEquals(listOf(PrettyFormatTool.Bold), formatted)
            assertTrue(isTextFocused && !everLostFocusAfterGain, "Tapping Bold in docked bar must keep text focus")

            // Tapping + switches the single row to block insert chips
            scene.clickOn(hasTag("pretty_island_insert"))
            scene.advanceFrames(4)
            assertEquals(PrettyIslandMode.Insert, state.islandMode)
            val insertBar = assertNotNull(scene.boundsOf(hasTag("pretty_docked_bar")))
            assertTrue(insertBar.height <= 56f, "Expected single-row docked block insert bar when keyboard is open, got $insertBar")

            scene.clickOn(hasTag("pretty_insert_chip_Heading2"))
            scene.advanceFrames(4)
            assertEquals(listOf(PaneInsertKind.Heading2), inserted)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
        }
    }

    @Test
    fun dockedBarWithoutKeyboardShowsTwoRowInsertTools() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        val formatted = mutableListOf<PrettyFormatTool>()
        val inserted = mutableListOf<PaneInsertKind>()
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            islandMode = PrettyIslandMode.Insert
            onFormatTool = { formatted += it }
            onInsertBlock = { inserted += it }
        }

        TestScene(360, 640) {
            NoteeTheme {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth())
                    PrettyViewDockedBar(
                        state = state,
                        actionBarUiState = actionBarState(clicks),
                        isSoftKeyboardOpen = false,
                    )
                }
            }
        }.use { scene ->
            scene.renderFrame()
            val bar = assertNotNull(scene.boundsOf(hasTag("pretty_docked_bar")))
            assertTrue(bar.height >= 96f, "Expected two-row docked tools bar without keyboard, got $bar")

            scene.clickOn(hasTag("pretty_format_chip_Bold"))
            scene.advanceFrames(3)
            assertEquals(listOf(PrettyFormatTool.Bold), formatted)

            scene.clickOn(hasTag("pretty_insert_chip_Heading2"))
            scene.advanceFrames(3)
            assertEquals(listOf(PaneInsertKind.Heading2), inserted)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
        }
    }

    @Test
    fun touchBringIntoViewMarginKeepsEditedLineClearOfBottomEdge() {
        var viewportHeight by mutableStateOf(500.dp)
        var triggerScroll by mutableStateOf(0)

        TestScene(360, 500) {
            NoteeTheme {
                Box(Modifier.fillMaxWidth().height(viewportHeight)) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item { Spacer(Modifier.height(210.dp)) }
                        item {
                            val req = remember { BringIntoViewRequester() }
                            var text by remember { mutableStateOf("Edited line near bottom") }
                            LaunchedEffect(triggerScroll) {
                                if (triggerScroll > 0) {
                                    withFrameNanos { }
                                    req.bringIntoView()
                                }
                            }
                            BasicTextField(
                                value = text,
                                onValueChange = { text = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .paneTouchBringIntoViewMargin(60f, 60f, 120f)
                                    .bringIntoViewRequester(req)
                                    .semantics { testTag = "margin_edited_field" },
                            )
                        }
                        item { Spacer(Modifier.height(140.dp)) }
                    }
                }
            }
        }.use { scene ->
            scene.renderFrame()
            // Simulate keyboard + docked bar shrinking the viewport to 260dp while field remains composed
            viewportHeight = 260.dp
            triggerScroll++
            scene.advanceFrames(10)

            val fieldBounds = assertNotNull(scene.boundsOf(hasTag("margin_edited_field")))
            assertTrue(
                fieldBounds.bottom <= 260f - 50f,
                "Expected edited line bottom (${fieldBounds.bottom}) to stay >=50px clear of shrunk viewport bottom (260f)",
            )
        }
    }

    @Test
    fun keepsPaneCaretOverKeyboardScrollsItemFromBelowShrunkViewport() {
        var viewportHeight by mutableStateOf(500.dp)
        val tracker = PaneTouchCaretTracker()

        TestScene(360, 500) {
            NoteeTheme {
                val scrollState = rememberLazyListState()
                KeepsPaneCaretOverKeyboard(
                    scrollState = scrollState,
                    tracker = tracker,
                    isTouch = true,
                    marginPx = 60f,
                )
                Box(Modifier.fillMaxWidth().height(viewportHeight)) {
                    LazyColumn(
                        state = scrollState,
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { tracker.listCoordinates = it },
                    ) {
                        item { Spacer(Modifier.height(340.dp)) }
                        item {
                            var text by remember { mutableStateOf("Lower paragraph") }
                            var fieldCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                            LaunchedEffect(fieldCoords) {
                                val listCoords = tracker.listCoordinates
                                val coords = fieldCoords
                                if (listCoords != null && listCoords.isAttached && coords != null && coords.isAttached) {
                                    tracker.recordCaret(listCoords.localPositionOf(coords, Offset(0f, coords.size.height.toFloat())).y)
                                }
                            }
                            BasicTextField(
                                value = text,
                                onValueChange = { text = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { fieldCoords = it }
                                    .semantics { testTag = "lower_edited_field" },
                            )
                        }
                        item { Spacer(Modifier.height(140.dp)) }
                    }
                }
            }
        }.use { scene ->
            scene.renderFrame()
            scene.advanceFrames(4)
            assertNotNull(scene.boundsOf(hasTag("lower_edited_field")))

            // Shrink viewport so y=340dp falls below the 260dp fold; KeepsPaneCaretOverKeyboard must scroll it up
            viewportHeight = 260.dp
            scene.advanceFrames(10)

            val fieldBounds = assertNotNull(scene.boundsOf(hasTag("lower_edited_field")))
            assertTrue(
                fieldBounds.bottom <= 260f - 50f,
                "Expected lower edited field bottom (${fieldBounds.bottom}) to stay >=50px clear of shrunk viewport bottom (260f)",
            )
        }
    }

    @Test
    fun rendersInLightAndDarkThemes() {
        val clicks = CopyOnWriteArrayList<ActionBarAction>()
        listOf(ThemeMode.Light, ThemeMode.Dark).forEach { themeMode ->
            TestScene(360, 640) {
                NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                    PrettyViewFloatingIslands(
                        state = PrettyViewFloatingBarState(),
                        actionBarUiState = actionBarState(clicks),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }.use { scene ->
                scene.renderFrame()
                val whiteBounds = assertNotNull(scene.boundsOf(hasTag("pretty_white_island")))
                val pillBounds = assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
                assertTrue(whiteBounds.width > 0f && pillBounds.width > 0f)
            }
        }
    }
}
