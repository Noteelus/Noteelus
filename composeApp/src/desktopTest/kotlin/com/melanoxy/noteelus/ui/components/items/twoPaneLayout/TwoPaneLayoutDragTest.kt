package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.DrawerState
import androidx.compose.material.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.splitpane.ExperimentalSplitPaneApi
import org.jetbrains.compose.splitpane.SplitPaneState
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalSplitPaneApi::class)
class TwoPaneLayoutDragTest {

    private var screen: TestScene? = null

    @AfterTest
    fun tearDown() {
        screen?.close()
    }

    private fun createScene(
        initialPositionPercentage: Float = 0.5f,
        splitPaneState: SplitPaneState = SplitPaneState(initialPositionPercentage = initialPositionPercentage, moveEnabled = true)
    ): Pair<TestScene, SplitPaneState> {
        val uiState = TwoPaneLayoutUiState(
            twoPaneLayoutEventSharedFlow = MutableSharedFlow(),
            splitPosition = initialPositionPercentage,
            paneMinSize = 250.dp,
            isOnMinimalistVersionStateFlow = MutableStateFlow(false),
            isSecondScreenToFoldStateFlow = MutableStateFlow(false),
            onUnFoldSecondScreen = {},
            onSwipeDetected = {},
            paneIndexStateFlow = MutableStateFlow(0),
            drawerValueStateFlow = MutableStateFlow(DrawerState(DrawerValue.Closed)),
        )
        val actionBarUiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = {},
            explorerEventSharedFlow = MutableSharedFlow(),
            explorerTreeStateFlow = MutableStateFlow(NotesTree()),
        )
        val testScene = TestScene {
            MaterialTheme {
                TwoPaneLayout(
                    modifier = Modifier.fillMaxSize(),
                    twoPaneLayoutUiState = uiState,
                    actionBarUiState = actionBarUiState,
                    firstContent = { Box(Modifier.fillMaxSize()) },
                    secondContent = { Box(Modifier.fillMaxSize()) },
                    actionBar = {},
                    splitPaneState = splitPaneState
                )
            }
        }
        screen = testScene
        Thread.sleep(50)
        testScene.clockMillis += 1000
        Thread.sleep(50)
        return testScene to splitPaneState
    }

    @Test
    fun dragRightBy200px_barCentreEndsWithin2pxOfStartPlus200() {
        val (scene, _) = createScene(initialPositionPercentage = 0.15f)
        val initialBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        }) { "Handle not found on screen" }

        val start = initialBar.center
        val targetX = start.x + 200f
        scene.drag(start.x, start.y, targetX, start.y, steps = 10)

        val finalBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        })
        val delta = abs(finalBar.center.x - targetX)
        assertTrue(
            delta <= 2f,
            "Bar centre (${finalBar.center.x}) should end within 2 px of start plus 200 ($targetX), but was $delta px away"
        )
    }

    @Test
    fun dragFarLeftPastMinSizeThenRightWithoutReleasing_barCentreEndsWithin2pxOfMouse() {
        val (scene, _) = createScene()
        val initialBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        }) { "Handle not found on screen" }

        val start = initialBar.center
        val farLeft = start + Offset(-2000f, 0f)
        val limitX = 268f
        val targetMouseX = limitX + 100f
        val backInside = Offset(targetMouseX, start.y)

        scene.drag(listOf(start, farLeft, backInside), steps = 20)

        val finalBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        })
        val delta = abs(finalBar.center.x - targetMouseX)
        assertTrue(
            delta <= 2f,
            "Bar centre (${finalBar.center.x}) should end within 2 px of mouse ($targetMouseX), but was $delta px away"
        )
    }

    @Test
    fun dragFarLeft_barStopsAtLimit() {
        val (scene, _) = createScene()
        val initialBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        })

        val start = initialBar.center
        scene.drag(start.x, start.y, start.x - 2000f, start.y, steps = 10)

        val finalBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        })
        assertEquals(268f, finalBar.center.x, 2f, "Bar centre should stop at limit")
    }

    @Test
    fun afterDrag_positionPercentageMatchesBarPlace() {
        val (scene, state) = createScene()
        val initialBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        }) { "Handle not found on screen" }

        val start = initialBar.center
        val targetX = start.x + 50f
        scene.drag(start.x, start.y, targetX, start.y, steps = 10)

        val finalBar = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_splitter_handle"
        })

        val splitPane = checkNotNull(scene.boundsOf {
            it.config.getOrNull(SemanticsProperties.TestTag) == "two_pane_split_pane"
        })
        val minLimitX = splitPane.left + 250f + (finalBar.width / 2f)
        val maxLimitX = splitPane.right - 250f - (finalBar.width / 2f)
        val expectedPercentage = (finalBar.center.x - minLimitX) / (maxLimitX - minLimitX)

        val percentageDelta = abs(state.positionPercentage - expectedPercentage)
        assertTrue(
            percentageDelta <= 0.02f,
            "positionPercentage (${state.positionPercentage}) should match bar's place ($expectedPercentage), delta: $percentageDelta"
        )
    }
}
