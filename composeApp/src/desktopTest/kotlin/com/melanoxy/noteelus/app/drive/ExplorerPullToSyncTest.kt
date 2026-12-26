package com.melanoxy.noteelus.app.drive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import org.koin.compose.KoinApplication
import org.koin.core.context.GlobalContext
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
}
