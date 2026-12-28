package com.melanoxy.noteelus.app.drive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.DrawerValue
import androidx.compose.material.ModalDrawer
import androidx.compose.material.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.app.mainScreen.ExplorerContent
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.ContainerBranch
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.database.model.SpaceBranch
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ExplorerPullToSyncTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private fun sampleSpacesTree(): SpacesTree {
        val space = SpaceEntity(id = 1L, uuid = "space-1", name = "Personnel")
        val container = ContainerEntity(id = 1L, uuid = "c-1", name = "Noteelus", spaceId = 1L)
        val tree = NotesTree(containers = listOf(ContainerBranch(container = container, folders = emptyList(), notes = emptyList())))
        return SpacesTree(
            spaces = listOf(SpaceBranch(space = space, tree = tree)),
            activeSpaceId = 1L,
        )
    }

    private fun multiSpacesTree(activeSpaceId: Long = 1L): SpacesTree {
        val s1 = SpaceEntity(id = 1L, uuid = "space-1", name = "Personnel")
        val c1 = ContainerEntity(id = 1L, uuid = "c-1", name = "Noteelus", spaceId = 1L)
        val s2 = SpaceEntity(id = 2L, uuid = "space-2", name = "Work")
        val c2 = ContainerEntity(id = 2L, uuid = "c-2", name = "Roadmap", spaceId = 2L)
        val s3 = SpaceEntity(id = 3L, uuid = "space-3", name = "LAN")
        val c3 = ContainerEntity(id = 3L, uuid = "c-3", name = "Shared", spaceId = 3L)
        return SpacesTree(
            spaces = listOf(
                SpaceBranch(space = s1, tree = NotesTree(containers = listOf(ContainerBranch(c1, emptyList(), emptyList())))),
                SpaceBranch(space = s2, tree = NotesTree(containers = listOf(ContainerBranch(c2, emptyList(), emptyList())))),
                SpaceBranch(space = s3, tree = NotesTree(containers = listOf(ContainerBranch(c3, emptyList(), emptyList())))),
            ),
            activeSpaceId = activeSpaceId,
        )
    }

    private fun TestScene.swipeTouch(from: Offset, to: Offset, steps: Int = 8, frameStepMs: Long = 16L) {
        touchDown(from, isLongPress = false)
        var prev = from
        for (step in 1..steps) {
            clockMillis += frameStepMs
            val next = from + (to - from) * (step.toFloat() / steps)
            touchMove(prev, next, steps = 1)
            prev = next
        }
        clockMillis += frameStepMs
        touchUp(to)
    }

    private fun TestScene.settle(frames: Int = 40, frameStepMs: Long = 16L) {
        repeat(frames) {
            clockMillis += frameStepMs
            renderFrame()
        }
    }

    private fun runExplorerGesture(
        isTouch: Boolean,
        driveAvailable: Boolean,
    ): Int {
        val syncCalls = AtomicInteger(0)
        val isSyncing = MutableStateFlow(false)
        val uiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = { action ->
                if (action == ActionBarAction.SyncDriveNow) {
                    syncCalls.incrementAndGet()
                    isSyncing.value = true
                }
            },
            explorerEventSharedFlow = MutableSharedFlow(),
            spacesTreeStateFlow = MutableStateFlow(sampleSpacesTree()),
            isDriveSyncAvailableStateFlow = MutableStateFlow(driveAvailable),
            isDriveSyncingStateFlow = isSyncing,
        )

        TestScene(width = 360, height = 720) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalPaneIsTouch provides isTouch) {
                    Box(Modifier.size(width = 360.dp, height = 720.dp)) {
                        ExplorerContent(actionBarUiState = uiState)
                    }
                }
            }
        }.use { scene ->
            scene.renderFrame()
            // Drag down inside the empty area below the single container row
            scene.touch(
                points = listOf(Offset(180f, 360f), Offset(180f, 640f)),
                steps = 16,
            )
            repeat(5) { scene.renderFrame() }
        }
        return syncCalls.get()
    }

    @Test
    fun touchPullDownInEmptySpaceTriggersDriveSyncWhenConnected() = runBlocking {
        assertEquals(1, runExplorerGesture(isTouch = true, driveAvailable = true))
    }

    @Test
    fun touchPullDownDoesNothingWhenDriveIsDisconnected() = runBlocking {
        assertEquals(0, runExplorerGesture(isTouch = true, driveAvailable = false))
    }

    @Test
    fun desktopDragDownDoesNotTriggerDriveSync() = runBlocking {
        assertEquals(0, runExplorerGesture(isTouch = false, driveAvailable = true))
    }

    @Test
    fun touchHorizontalSwipeSwitchesSpacesWithoutTriggeringDriveSync() = runBlocking {
        val syncCalls = AtomicInteger(0)
        val spacesTree = MutableStateFlow(multiSpacesTree(activeSpaceId = 1L))
        val isSyncing = MutableStateFlow(false)
        val uiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = { action ->
                when (action) {
                    is ActionBarAction.SelectSpace -> {
                        spacesTree.value = spacesTree.value.copy(activeSpaceId = action.spaceId)
                    }
                    ActionBarAction.SyncDriveNow -> {
                        syncCalls.incrementAndGet()
                        isSyncing.value = true
                    }
                    else -> Unit
                }
            },
            explorerEventSharedFlow = MutableSharedFlow(),
            spacesTreeStateFlow = spacesTree,
            isDriveSyncAvailableStateFlow = MutableStateFlow(true),
            isDriveSyncingStateFlow = isSyncing,
        )

        TestScene(width = 360, height = 720) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    Box(Modifier.size(width = 360.dp, height = 720.dp)) {
                        ExplorerContent(actionBarUiState = uiState)
                    }
                }
            }
        }.use { scene ->
            scene.settle(10)
            assertEquals(1L, spacesTree.value.activeSpaceId)

            // Fast horizontal flick left (~40% width) from Space 1 -> Space 2
            scene.swipeTouch(from = Offset(260f, 360f), to = Offset(116f, 360f), steps = 6)
            scene.settle(50)
            assertEquals(2L, spacesTree.value.activeSpaceId, "Fast left flick should switch from Space 1 to Space 2")

            // Slightly diagonal thumb swipe left from Space 2 -> Space 3
            scene.swipeTouch(from = Offset(265f, 360f), to = Offset(115f, 378f), steps = 6)
            scene.settle(50)
            assertEquals(3L, spacesTree.value.activeSpaceId, "Slightly diagonal left swipe should switch from Space 2 to Space 3")

            // Swipe right back from Space 3 -> Space 2
            scene.swipeTouch(from = Offset(100f, 360f), to = Offset(250f, 360f), steps = 6)
            scene.settle(50)
            assertEquals(2L, spacesTree.value.activeSpaceId, "Right swipe should switch back from Space 3 to Space 2")

            assertEquals(0, syncCalls.get(), "Horizontal Space swipes must not trigger Drive sync")
        }
    }

    @Test
    fun touchHorizontalSwipeInsideOpenModalDrawerSwitchesSpaces() = runBlocking {
        val syncCalls = AtomicInteger(0)
        val spacesTree = MutableStateFlow(multiSpacesTree(activeSpaceId = 1L))
        val isSyncing = MutableStateFlow(false)
        val uiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = { action ->
                when (action) {
                    is ActionBarAction.SelectSpace -> {
                        spacesTree.value = spacesTree.value.copy(activeSpaceId = action.spaceId)
                    }
                    ActionBarAction.SyncDriveNow -> {
                        syncCalls.incrementAndGet()
                        isSyncing.value = true
                    }
                    else -> Unit
                }
            },
            explorerEventSharedFlow = MutableSharedFlow(),
            spacesTreeStateFlow = spacesTree,
            isDriveSyncAvailableStateFlow = MutableStateFlow(true),
            isDriveSyncingStateFlow = isSyncing,
        )
        var drawerOpenAtEnd = false

        TestScene(width = 360, height = 720) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    val drawerState = rememberDrawerState(DrawerValue.Open)
                    drawerOpenAtEnd = drawerState.isOpen
                    ModalDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = true,
                        drawerContent = {
                            Box(Modifier.fillMaxSize()) {
                                ExplorerContent(actionBarUiState = uiState)
                            }
                        },
                        content = { Box(Modifier.fillMaxSize()) },
                    )
                }
            }
        }.use { scene ->
            scene.settle(10)
            assertEquals(1L, spacesTree.value.activeSpaceId)

            scene.swipeTouch(from = Offset(260f, 360f), to = Offset(110f, 360f), steps = 6)
            scene.settle(50)
            assertEquals(2L, spacesTree.value.activeSpaceId, "Left swipe inside open ModalDrawer should switch from Space 1 to Space 2")
            assertEquals(true, drawerOpenAtEnd, "ModalDrawer should stay open when switching Spaces")
            assertEquals(0, syncCalls.get(), "Horizontal swipe inside ModalDrawer must not trigger Drive sync")
        }
    }

    @Test
    fun multiSpaceTouchPullDownTriggersDriveSyncOnActiveSpaceAfterSwipe() = runBlocking {
        val syncCalls = AtomicInteger(0)
        val spacesTree = MutableStateFlow(multiSpacesTree(activeSpaceId = 1L))
        val isSyncing = MutableStateFlow(false)
        val uiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = { action ->
                when (action) {
                    is ActionBarAction.SelectSpace -> {
                        spacesTree.value = spacesTree.value.copy(activeSpaceId = action.spaceId)
                    }
                    ActionBarAction.SyncDriveNow -> {
                        syncCalls.incrementAndGet()
                        isSyncing.value = true
                    }
                    else -> Unit
                }
            },
            explorerEventSharedFlow = MutableSharedFlow(),
            spacesTreeStateFlow = spacesTree,
            isDriveSyncAvailableStateFlow = MutableStateFlow(true),
            isDriveSyncingStateFlow = isSyncing,
        )

        TestScene(width = 360, height = 720) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                CompositionLocalProvider(LocalPaneIsTouch provides true) {
                    Box(Modifier.size(width = 360.dp, height = 720.dp)) {
                        ExplorerContent(actionBarUiState = uiState)
                    }
                }
            }
        }.use { scene ->
            scene.settle(10)
            // Pull down on Space 1
            scene.touch(points = listOf(Offset(180f, 360f), Offset(180f, 640f)), steps = 16)
            scene.settle(5)
            assertEquals(1, syncCalls.get(), "Pull down on Space 1 should trigger Drive sync")

            // Reset syncing state & wait for indicator reset delay (350ms wall-clock delay in LaunchedEffect)
            isSyncing.value = false
            Thread.sleep(450L)
            scene.settle(35, frameStepMs = 20L)

            // Swipe to Space 2
            scene.swipeTouch(from = Offset(260f, 360f), to = Offset(110f, 360f), steps = 6)
            scene.settle(50)
            assertEquals(2L, spacesTree.value.activeSpaceId, "Should switch to Space 2 before second pull-down")

            // Pull down on Space 2
            scene.touch(points = listOf(Offset(180f, 360f), Offset(180f, 640f)), steps = 16)
            scene.settle(5)
            assertEquals(2, syncCalls.get(), "Pull down on Space 2 should trigger Drive sync")
        }
    }
}
