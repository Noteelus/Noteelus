package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
        val searchVisible = MutableStateFlow(false)
        val state = PrettyViewFloatingBarState().apply {
            canInsertBlocks = true
            searchBarUiState = searchState(searchVisible)
            onInsertBlock = { inserted += it }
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

            // Tap drawer button inside white island
            scene.clickOn(hasTag("pretty_island_drawer"))
            scene.advanceFrames(3)
            assertEquals(listOf(ActionBarAction.OnToggleDrawerButtonClicked), clicks.toList())
            clicks.clear()

            // Tap accent pill in compact mode switches view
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

            // Expand to Insert and pick a chip
            scene.clickOn(hasTag("pretty_island_insert"))
            scene.advanceFrames(16)
            assertEquals(PrettyIslandMode.Insert, state.islandMode)
            assertEquals(null, scene.boundsOf(hasTag("pretty_accent_pill")))
            scene.clickOn(hasTag("pretty_insert_chip_Heading2"))
            scene.advanceFrames(16)
            assertEquals(listOf(PaneInsertKind.Heading2), inserted)
            assertEquals(PrettyIslandMode.Compact, state.islandMode)
            assertNotNull(scene.boundsOf(hasTag("pretty_accent_pill")))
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
