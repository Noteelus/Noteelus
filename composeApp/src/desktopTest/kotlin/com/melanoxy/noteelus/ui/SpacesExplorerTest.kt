@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.data.local.domain.model.spaceShortcutTarget
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.DesktopActionBar
import com.melanoxy.noteelus.ui.components.space.ExplorerSpaceStrip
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
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpacesExplorerTest {

    private val app = EditorTestApp(defaultSpaceName = null)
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
            assertTrue(space1Dots.right >= 340f, "Expected header menu dots at right edge of 360dp explorer, got $space1Dots")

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
            assertTrue(space2Dots.right >= 340f, "Expected header menu dots with email at right edge of 360dp explorer, got $space2Dots")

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
        // and its menu displays each Space's color dot in front of its name.
        val collapsedScene = TestScene(width = 360, height = 600, density = 1f) {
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

            collapsedScene.clickOn(described(switcherLabel))
            app.waitUntil("switcher menu opens with both spaces") {
                collapsedScene.clockMillis += 50
                collapsedScene.renderFrame()
                collapsedScene.popupCount == 1 &&
                    collapsedScene.popupTexts.any { it.first.startsWith("1  Personal") } &&
                    collapsedScene.popupTexts.any { it.first.startsWith("2  Work") }
            }
            collapsedScene.clockMillis += 1_000
            collapsedScene.renderFrame()
            val space1Bounds = collapsedScene.popupTexts.first { it.first.startsWith("1  Personal") }.second
            val space2Bounds = collapsedScene.popupTexts.first { it.first.startsWith("2  Work") }.second
            fun hasDotColor(bounds: Rect, matches: (Color) -> Boolean): Boolean {
                val y = bounds.center.y.toInt()
                return ((bounds.left.toInt() - 28).coerceAtLeast(0) until bounds.left.toInt()).any { x ->
                    matches(collapsedScene.colorAt(x, y))
                }
            }
            assertTrue(hasDotColor(space1Bounds) { it.red - it.blue > 0.2f }, "Space 1 switcher entry must show Coral dot before name")
            assertTrue(hasDotColor(space2Bounds) { it.blue - it.red > 0.15f }, "Space 2 switcher entry must show Blue dot before name")
        } finally {
            collapsedScene.close()
        }
    }

    @Test
    fun spaceChipIndicatorTranslatesSmoothlyBetweenSpaces() = runBlocking {
        repository.ensureDefaultSpace("Personal")
        repository.createSpace("Work", AccentColor.Blue, null)

        val scene = TestScene(width = 320, height = 100) {
            val spacesTree by viewModel.actionBarUiState.spacesTreeStateFlow.collectAsState()
            val spaces = spacesTree.spaces.map { it.space }
            NoteeTheme(ThemeMode.Light) {
                if (spaces.size >= 2) {
                    var activeSpaceId by remember { mutableStateOf(spaces[0].id) }
                    Box(Modifier.width(240.dp).background(Notee.colors.cardBg)) {
                        ExplorerSpaceStrip(
                            spaces = spaces,
                            activeSpaceId = activeSpaceId,
                            defaultAccent = AccentColor.Coral,
                            onSelectSpace = { activeSpaceId = it },
                            onCreateSpace = {},
                            onReorderSpaces = {},
                            onRenameSpace = {},
                            onSetAccentColor = { _, _ -> },
                            onSetDriveAccount = { _, _ -> },
                            onAddSecondaryDriveAccount = {},
                            onDownloadSpaceZip = {},
                            onDeleteSpace = {},
                        )
                    }
                }
            }
        }
        try {
            app.waitUntil("both space pills render") {
                scene.clockMillis += 16
                scene.renderFrame()
                scene.texts.any { it.first == "1" } && scene.texts.any { it.first == "2" }
            }
            scene.renderFrame()

            val chip1Bounds = scene.texts.first { it.first == "1" }.second
            val chip2Bounds = scene.texts.first { it.first == "2" }.second
            val sampleY = (chip1Bounds.top - 2f).toInt()

            val activeCardColor = scene.colorAt(chip1Bounds.center.x.toInt(), sampleY)
            val inactiveDockColor = scene.colorAt(chip2Bounds.center.x.toInt(), sampleY)
            val activeLuma = activeCardColor.red + activeCardColor.green + activeCardColor.blue
            val dockLuma = inactiveDockColor.red + inactiveDockColor.green + inactiveDockColor.blue
            assertTrue(activeLuma > dockLuma + 0.04f, "Active card should be brighter than dock insetBg ($activeLuma vs $dockLuma)")
            val threshold = (activeLuma + dockLuma) / 2f
            fun isChipPixel(x: Int): Boolean {
                val c = scene.colorAt(x, sampleY)
                return (c.red + c.green + c.blue) >= threshold
            }

            // Stay strictly inside the insetBg dock (exclude the white cardBg outside the dock).
            var chip1LeftEdge = chip1Bounds.center.x.toInt()
            while (chip1LeftEdge > 0 && isChipPixel(chip1LeftEdge - 1)) chip1LeftEdge--
            val scanLeft = (chip1LeftEdge - 1).coerceAtLeast(0)
            val scanRight = (chip2Bounds.right + 7f).toInt().coerceAtMost(239)

            fun chipCenterX(): Float {
                var bestStart = -1
                var bestEnd = -1
                var runStart = -1
                for (x in scanLeft..scanRight) {
                    if (isChipPixel(x)) {
                        if (runStart < 0) runStart = x
                        if (bestStart < 0 || (x - runStart) > (bestEnd - bestStart)) {
                            bestStart = runStart
                            bestEnd = x
                        }
                    } else {
                        runStart = -1
                    }
                }
                assertTrue(bestStart >= 0, "Expected contiguous active chip pixels at y=$sampleY in $scanLeft..$scanRight")
                return (bestStart + bestEnd) / 2f
            }

            val restX1 = chipCenterX()
            val deltaX = chip2Bounds.center.x - chip1Bounds.center.x
            val expectedRestX2 = restX1 + deltaX

            scene.clickAt(chip2Bounds.center.x, chip2Bounds.center.y)
            scene.clockMillis += 16
            scene.renderFrame()
            repeat(3) {
                scene.clockMillis += 16
                scene.renderFrame()
            }

            val midX = chipCenterX()
            assertTrue(
                midX > restX1 + 2f && midX < expectedRestX2 - 2f,
                "Active Space chip should slide smoothly mid-flight between $restX1 and $expectedRestX2, was at $midX",
            )

            repeat(30) {
                scene.clockMillis += 20
                scene.renderFrame()
            }

            val settledX2 = chipCenterX()
            assertTrue(
                abs(settledX2 - expectedRestX2) < 3f,
                "Active Space chip should settle cleanly on Space 2 near $expectedRestX2, was at $settledX2",
            )
        } finally {
            scene.close()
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

    @Test
    fun switchingSpaceThenClickingNewNoteCreatesNoteInTargetSpace(): Unit = runBlocking {
        val s1 = repository.ensureDefaultSpace("Personnel").id
        val f1Id = repository.createFolder(FolderEntity(name = "Perso"))
        val n1Id = repository.createNote(NotePlace.Folder(f1Id), "Note S1", "contenu s1", "u-s1-1")
        val c1Id = repository.createContainer("Box S1", ContainerColor.Coral)
        val c1 = repository.getAllContainersFlow().first().single { it.id == c1Id }

        val s2Empty = repository.createSpace("Vide", AccentColor.Green)
        val s3WithFolder = repository.createSpace("Travail", AccentColor.Blue)
        repository.selectSpace(s3WithFolder)
        val f3Id = repository.createFolder(FolderEntity(name = "Roadmap"))
        val s5ContainerOnly = repository.createSpace("Projet", AccentColor.Coral)
        repository.selectSpace(s5ContainerOnly)
        val c5Id = repository.createContainer("Box S5", ContainerColor.Blue)
        repository.selectSpace(s1)
        repository.noteEditorSession.openNote(n1Id)
        app.waitUntil("Note S1 open in Space 1") {
            repository.noteEditorSession.editorStateFlow.value.noteId == n1Id
        }

        // Highlight Space 1's container while Note S1 is open, switch to empty Space 2, then immediately click CreateNewNote
        app.ui {
            viewModel.onActionClick(
                ActionBarAction.ExplorerHighlightChanged(
                    ContainerElement(id = c1.id, name = c1.name, children = emptyList(), containerEntity = c1),
                ),
            )
            viewModel.onActionClick(ActionBarAction.SelectSpace(s2Empty))
            viewModel.onActionClick(ActionBarAction.CreateNewNote)
        }
        app.waitUntil("new note created in empty Space 2") {
            val s2Branch = repository.getSpacesTreeFlow().first().spaces.first { it.space.id == s2Empty }
            s2Branch.tree.allNotes().size == 1 && repository.noteEditorSession.editorStateFlow.value.noteId == s2Branch.tree.allNotes().single().id
        }
        val s1Branch = repository.getSpacesTreeFlow().first().spaces.first { it.space.id == s1 }
        assertEquals(listOf(n1Id), s1Branch.tree.allNotes().map { it.id }, "Space 1 must not receive Space 2's new note")

        // Switch to Space 3 (has Roadmap folder, no open note yet) and click CreateNewNote -> lands in Roadmap
        app.ui {
            viewModel.onActionClick(ActionBarAction.SelectSpace(s3WithFolder))
            viewModel.onActionClick(ActionBarAction.CreateNewNote)
        }
        app.waitUntil("new note created in Space 3's Roadmap folder") {
            val s3Branch = repository.getSpacesTreeFlow().first().spaces.first { it.space.id == s3WithFolder }
            s3Branch.tree.allNotes().singleOrNull()?.folderId == f3Id &&
                repository.noteEditorSession.editorStateFlow.value.noteId == s3Branch.tree.allNotes().single().id
        }

        // Switch to Space 5 (plain container only, no folders) and click CreateNewNote -> lands in Box S5
        app.ui {
            viewModel.onActionClick(ActionBarAction.SelectSpace(s5ContainerOnly))
            viewModel.onActionClick(ActionBarAction.CreateNewNote)
        }
        app.waitUntil("new note created in Space 5's plain container") {
            val s5Branch = repository.getSpacesTreeFlow().first().spaces.first { it.space.id == s5ContainerOnly }
            s5Branch.tree.allNotes().singleOrNull()?.containerId == c5Id &&
                repository.noteEditorSession.editorStateFlow.value.noteId == s5Branch.tree.allNotes().single().id
        }

        // Switch to a brand new empty Space 4 and click the tab bar '+' button -> creates note inside Space 4
        val s4Empty = repository.createSpace("Perso 2", AccentColor.Violet)
        app.ui { viewModel.onActionClick(ActionBarAction.SelectSpace(s4Empty)) }
        app.waitUntil("Space 4 active") { repository.activeSpaceIdFlow.value == s4Empty }
        app.ui {
            app.editorViewModel.editorUiState.noteeTabUiState.onAdditionalTabAction(
                com.melanoxy.noteelus.ui.components.items.noteeTab.AdditionalTabAction.OnNewNoteClicked,
            )
        }
        app.waitUntil("tab '+' creates note inside Space 4") {
            val s4Branch = repository.getSpacesTreeFlow().first().spaces.first { it.space.id == s4Empty }
            s4Branch.tree.allNotes().size == 1 && repository.noteEditorSession.editorStateFlow.value.noteId == s4Branch.tree.allNotes().single().id
        }
    }
}
