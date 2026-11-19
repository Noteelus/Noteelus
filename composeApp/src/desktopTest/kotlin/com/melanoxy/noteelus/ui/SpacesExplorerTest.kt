@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.spaceShortcutTarget
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.DesktopActionBar
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.accentColorOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_space_menu
import noteelus.composeapp.generated.resources.a11y_space_switcher
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpacesExplorerTest {

    private val app = EditorTestApp()
    private val viewModel = app.sharedComponentViewModel
    private val repository = app.noteRepository
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(realLocale)
        app.close()
    }

    private fun described(name: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true }

    @Test
    fun singleSpaceShowsExplorerStripAndHidesCollapsedRailSwitcher() = runBlocking {
        repository.ensureDefaultSpace("Personal")
        val f1 = repository.createFolder(FolderEntity(name = "Notes"))
        repository.createNote(NotePlace.Folder(f1), "First note", "hello", "u1")

        val switcherLabel = getString(Res.string.a11y_space_switcher)
        val scene = TestScene(width = 620, height = 720, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Column(Modifier.fillMaxSize()) {
                    DesktopActionBar(
                        modifier = Modifier.weight(1f),
                        actionBarUiState = viewModel.actionBarUiState.copy(
                            explorerContent = { state -> ExplorerContent(state) }
                        ),
                    )
                }
            }
        }
        try {
            app.ui { app.noteeManager.setExplorerOpen(true) }
            app.waitUntil("first note renders") {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.texts.any { it.first == "Personal" } && scene.texts.any { it.first == "Notes" }
            }
            // Also verify collapsed rail hides Space switcher card when only 1 Space exists
            app.ui { app.noteeManager.setExplorerOpen(false) }
            app.waitUntil("explorer closes") {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.texts.none { it.first == "Notes" }
            }
            assertNull(scene.boundsOf(described(switcherLabel)))
        } finally {
            scene.close()
        }
    }

    @Test
    fun multiSpaceHeaderStripCollapsedRailDynamicAccentAndUnifiedSearch() = runBlocking {
        val s1 = repository.ensureDefaultSpace("Personal").id
        val f1 = repository.createFolder(FolderEntity(name = "Inbox"))
        val n1 = repository.createNote(NotePlace.Folder(f1), "Tax Receipt", "receipt", "u-tax")

        val s2 = repository.createSpace("Work", AccentColor.Blue, "pro@atelier.fr")
        repository.selectSpace(s2)
        val f2 = repository.createFolder(FolderEntity(name = "Roadmap"))
        val n2 = repository.createNote(NotePlace.Folder(f2), "Design Spec", "tax plan", "u-spec")
        repository.selectSpace(s1)

        var observedAccent = accentColorOf(AccentColor.Coral)
        val switcherLabel = getString(Res.string.a11y_space_switcher)
        val spaceMenuLabel = getString(Res.string.a11y_space_menu)
        val scene = TestScene(width = 420, height = 760, density = 1f) {
            val spacesTree by viewModel.actionBarUiState.spacesTreeStateFlow.collectAsState()
            val accent = spacesTree.activeBranch()?.space?.accentColor ?: AccentColor.Coral
            NoteeTheme(themeMode = ThemeMode.Light, accent = accent) {
                observedAccent = Notee.colors.accent
                Box(Modifier.width(360.dp)) {
                    ExplorerContent(viewModel.actionBarUiState)
                }
            }
        }
        try {
            app.waitUntil("Space 1 active in explorer") {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.texts.any { it.first == "Personal" } && scene.texts.any { it.first == "Inbox" }
            }
            assertEquals(accentColorOf(AccentColor.Coral), observedAccent)
            val space1Dots = checkNotNull(scene.boundsOf(described(spaceMenuLabel)))
            assertTrue(space1Dots.right >= 348f, "Expected header menu dots at right edge of 360dp explorer, got $space1Dots")

            // Switch to Space 2 ("Work") -> header updates with email and theme accent turns Blue
            app.ui { viewModel.onActionClick(ActionBarAction.SelectSpace(s2)) }
            app.waitUntil("Space 2 active in explorer with Blue accent") {
                scene.clockMillis += 50
                scene.renderFrame()
                scene.texts.any { it.first == "Work" } &&
                    scene.texts.any { it.first == "Roadmap" } &&
                    observedAccent == accentColorOf(AccentColor.Blue)
            }
            val space2Dots = checkNotNull(scene.boundsOf(described(spaceMenuLabel)))
            assertTrue(space2Dots.right >= 348f, "Expected header menu dots with email at right edge of 360dp explorer, got $space2Dots")

            // SelectSpaceAndOpenNote jumps across Spaces directly to n1 ("Tax Receipt")
            app.ui { viewModel.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(s1, n1)) }
            app.waitUntil("note across Space opened") {
                app.noteRepository.noteEditorSession.editorStateFlow.value.noteId == n1 &&
                    app.noteRepository.activeSpaceIdFlow.value == s1
            }

            val spacesTree = repository.getSpacesTreeFlow().first()
            assertEquals(2, spacesTree.spaces.size)
            assertNotNull(n2)
        } finally {
            scene.close()
        }

        // Verify collapsed DesktopActionBar DOES render Space switcher when >= 2 Spaces exist
        val collapsedScene = TestScene(width = 240, height = 600, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                DesktopActionBar(
                    modifier = Modifier.fillMaxSize(),
                    actionBarUiState = viewModel.actionBarUiState,
                )
            }
        }
        try {
            app.waitUntil("collapsed switcher button visible") {
                collapsedScene.clockMillis += 16
                collapsedScene.renderFrame()
                collapsedScene.boundsOf(described(switcherLabel)) != null
            }
            assertTrue(collapsedScene.texts.any { it.first == "1" })
        } finally {
            collapsedScene.close()
        }
    }

    @Test
    fun spaceShortcutsFollowOsConventionsAndWrapCycle() {
        val macCtrl2 = KeyEvent(Key.Two, KeyEventType.KeyDown, isCtrlPressed = true)
        assertEquals(1, spaceShortcutTarget(macCtrl2, PlatformOs.MAC, currentIndex = 0, spaceCount = 3))
        assertNull(spaceShortcutTarget(macCtrl2, PlatformOs.WINDOWS, currentIndex = 0, spaceCount = 3))

        val winAlt2 = KeyEvent(Key.Two, KeyEventType.KeyDown, isAltPressed = true)
        assertEquals(1, spaceShortcutTarget(winAlt2, PlatformOs.WINDOWS, currentIndex = 0, spaceCount = 3))

        val ctrlAltLeft = KeyEvent(Key.DirectionLeft, KeyEventType.KeyDown, isCtrlPressed = true, isAltPressed = true)
        assertEquals(2, spaceShortcutTarget(ctrlAltLeft, PlatformOs.MAC, currentIndex = 0, spaceCount = 3))

        val ctrlAltRight = KeyEvent(Key.DirectionRight, KeyEventType.KeyDown, isCtrlPressed = true, isAltPressed = true)
        assertEquals(0, spaceShortcutTarget(ctrlAltRight, PlatformOs.WINDOWS, currentIndex = 2, spaceCount = 3))
    }

    @Test
    fun trackpadHorizontalScrollSyncsActiveSpaceHeaderAndTree(): Unit = runBlocking {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        repository.createContainer("myNote", com.melanoxy.noteelus.data.local.domain.model.ContainerColor.Coral)
        val s2 = repository.createSpace("Work", AccentColor.Blue, "pro@atelier.fr")
        repository.selectSpace(s2)
        repository.createContainer("test", com.melanoxy.noteelus.data.local.domain.model.ContainerColor.Grey)
        repository.selectSpace(s1)

        val scene = TestScene(width = 620, height = 720, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Column(Modifier.fillMaxSize()) {
                    DesktopActionBar(
                        modifier = Modifier.weight(1f),
                        actionBarUiState = viewModel.actionBarUiState.copy(
                            explorerContent = { state -> ExplorerContent(state) }
                        ),
                    )
                }
            }
        }
        try {
            app.ui { app.noteeManager.setExplorerOpen(true) }
            app.waitUntil("Space 1 renders in opened DesktopActionBar") {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.texts.any { it.first == "Personnel" } &&
                    scene.texts.any { it.first == "myNote" } &&
                    scene.texts.none { it.first == "test" }
            }
            // Let DesktopActionBar's 0.dp -> 300.dp open animation settle before scrolling
            repeat(60) {
                scene.clockMillis += 16
                scene.renderFrame()
            }

            // Horizontal trackpad scroll right -> switches cleanly to Space 2 (header + tree + activeSpaceId)
            val myNoteBounds = checkNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "myNote" } == true }
            )
            repeat(15) {
                javax.swing.SwingUtilities.invokeAndWait {
                    scene.composeScene.sendPointerEvent(
                        androidx.compose.ui.input.pointer.PointerEventType.Scroll,
                        androidx.compose.ui.geometry.Offset(myNoteBounds.center.x, myNoteBounds.center.y),
                        scrollDelta = androidx.compose.ui.geometry.Offset(2f, 0f),
                    )
                }
                scene.clockMillis += 16
                scene.renderFrame()
            }
            app.waitUntil("trackpad horizontal scroll switches active Space to Work without desync") {
                scene.clockMillis += 16
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s2 &&
                    scene.texts.any { it.first == "Work" } &&
                    scene.texts.any { it.first == "test" } &&
                    scene.texts.none { it.first == "myNote" }
            }

            // Horizontal trackpad scroll back left -> switches cleanly back to Space 1
            val testBounds = checkNotNull(
                scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "test" } == true }
            )
            repeat(15) {
                javax.swing.SwingUtilities.invokeAndWait {
                    scene.composeScene.sendPointerEvent(
                        androidx.compose.ui.input.pointer.PointerEventType.Scroll,
                        androidx.compose.ui.geometry.Offset(testBounds.center.x, testBounds.center.y),
                        scrollDelta = androidx.compose.ui.geometry.Offset(-2f, 0f),
                    )
                }
                scene.clockMillis += 16
                scene.renderFrame()
            }
            app.waitUntil("trackpad horizontal scroll back switches active Space to Personnel") {
                scene.clockMillis += 16
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s1 &&
                    scene.texts.any { it.first == "Personnel" } &&
                    scene.texts.any { it.first == "myNote" } &&
                    scene.texts.none { it.first == "test" }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun switchingSpacesDuringPanelOpenAnimationAndWhileFilteredKeepsPagerAligned(): Unit = runBlocking {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        repository.createContainer("myNote", com.melanoxy.noteelus.data.local.domain.model.ContainerColor.Coral)
        val s2 = repository.createSpace("Work", AccentColor.Blue, "pro@atelier.fr")
        repository.selectSpace(s2)
        repository.createContainer("test", com.melanoxy.noteelus.data.local.domain.model.ContainerColor.Grey)

        val scene = TestScene(width = 620, height = 720, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                Column(Modifier.fillMaxSize()) {
                    DesktopActionBar(
                        modifier = Modifier.weight(1f),
                        actionBarUiState = viewModel.actionBarUiState.copy(
                            explorerContent = { state -> ExplorerContent(state) }
                        ),
                    )
                }
            }
        }
        try {
            app.waitUntil("spaces ready while collapsed") {
                scene.clockMillis += 16
                scene.renderFrame()
                viewModel.actionBarUiState.spacesTreeStateFlow.value.spaces.size == 2
            }
            // Open explorer panel (0.dp -> 300.dp animation) and immediately switch s2 -> s1 on frame 1
            app.ui { app.noteeManager.setExplorerOpen(true) }
            scene.clockMillis += 16
            scene.renderFrame()
            app.ui { viewModel.onActionClick(ActionBarAction.SelectSpace(s1)) }
            app.waitUntil("Space 1 renders cleanly after frame-1 switch during panel expansion") {
                scene.clockMillis += 16
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s1 &&
                    scene.texts.any { it.first == "Personnel" } &&
                    scene.texts.any { it.first == "myNote" } &&
                    scene.texts.none { it.first == "test" }
            }

            // Switch to Space 2 while favourites filter hides HorizontalPager, then clear filter
            app.ui { viewModel.actionBarUiState.onToggleFavouritesOnly() }
            repeat(10) { scene.clockMillis += 16; scene.renderFrame() }
            app.ui { viewModel.onActionClick(ActionBarAction.SelectSpace(s2)) }
            repeat(15) { scene.clockMillis += 16; scene.renderFrame() }
            app.ui { viewModel.actionBarUiState.onToggleFavouritesOnly() }
            app.waitUntil("Space 2 renders cleanly after switching Spaces while filtered") {
                scene.clockMillis += 16
                scene.renderFrame()
                repository.activeSpaceIdFlow.value == s2 &&
                    scene.texts.any { it.first == "Work" } &&
                    scene.texts.any { it.first == "test" } &&
                    scene.texts.none { it.first == "myNote" }
            }
        } finally {
            scene.close()
        }
    }
}
