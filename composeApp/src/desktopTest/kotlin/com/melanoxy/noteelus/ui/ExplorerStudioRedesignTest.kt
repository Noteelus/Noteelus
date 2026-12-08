package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.BonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ContainerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_space_menu
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.explorer_tool_new_container
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_show_open_note
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class ExplorerStudioRedesignTest {

    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setFrench() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun containerNoteCountShowsForPlainContainersAndIsOmittedWhenLocked(): Unit = runBlocking {
        val app = EditorTestApp(withVault = true)
        try {
            val plainId = app.noteRepository.createContainer("myNote", ContainerColor.Coral)
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Voyages", containerId = plainId))
            app.noteRepository.createNote(NotePlace.Folder(folderId), "Lisbonne", "day 1", Uuid.random().toString())
            app.noteRepository.createNote(NotePlace.Folder(folderId), "Japon", "day 2", Uuid.random().toString())
            app.noteRepository.createNote(NotePlace.Container(plainId), "Vrac", "note 3", Uuid.random().toString())

            val lockedId = app.noteRepository.createContainer("cypher", ContainerColor.Grey)
            app.noteRepository.createNote(NotePlace.Container(lockedId), "Secret", "hidden", Uuid.random().toString())
            val vault = checkNotNull(app.vault)
            vault.encrypt(lockedId, "pain-et-lait".toCharArray())
            vault.lock(lockedId)

            TestScene(width = 360, height = 600) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }.use { screen ->
                app.waitUntil("containers and count render") {
                    screen.renderFrame()
                    screen.texts.any { it.first == "myNote" } &&
                        screen.texts.any { it.first == "cypher" } &&
                        screen.texts.any { it.first == "3" }
                }
                assertFalse(screen.texts.any { it.first == "0" })
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun explorerToolbarAndSpaceHeaderRenderExpectedControls(): Unit = runBlocking {
        val app = EditorTestApp(defaultSpaceName = null)
        try {
            app.noteRepository.ensureDefaultSpace("Personnel")
            TestScene(width = 360, height = 600) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }.use { screen ->
                val expectedDescriptions = listOf(
                    getString(Res.string.explorer_tool_new_container),
                    getString(Res.string.explorer_tool_new_folder),
                    getString(Res.string.action_item_new_note),
                    getString(Res.string.explorer_tool_show_open_note),
                    getString(Res.string.a11y_space_menu),
                )
                app.waitUntil("toolbar icons and space header menu render") {
                    screen.renderFrame()
                    expectedDescriptions.all { desc ->
                        screen.boundsOf {
                            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true
                        } != null
                    }
                }
                assertTrue(screen.texts.any { it.first == "Personnel" })
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun altArrowKeysMoveHighlightedElementUpAndDown(): Unit = runBlocking {
        val app = EditorTestApp()
        try {
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Voyages"))
            val firstId = app.noteRepository.createNote(NotePlace.Folder(folderId), "Un", "a", Uuid.random().toString())
            val secondId = app.noteRepository.createNote(NotePlace.Folder(folderId), "Deux", "b", Uuid.random().toString())
            app.userPreferencesRepository.setExplorerOpenFolderIds(folderIds = setOf(folderId), containerIds = emptySet())

            lateinit var tree: Tree<ExplorerElement>
            TestScene(width = 360, height = 600) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState) { tree = it }
                    }
                }
            }.use { screen ->
                app.waitUntil("notes rendered") {
                    screen.renderFrame()
                    screen.texts.any { it.first == "Deux" }
                }
                screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Deux" } == true }
                app.waitUntil("Deux selected") {
                    var selected: String? = null
                    app.ui { selected = tree.selectedNodes.singleOrNull()?.name }
                    selected == "Deux"
                }

                screen.pressKey(Key.DirectionUp, withAlt = true)
                app.waitUntil("Deux moved above Un") {
                    app.database.noteDao().getNotesAssociatedWithAFolderFlow(folderId).first().map { it.id } == listOf(secondId, firstId)
                }

                screen.pressKey(Key.DirectionDown, withAlt = true)
                app.waitUntil("Deux moved back below Un") {
                    app.database.noteDao().getNotesAssociatedWithAFolderFlow(folderId).first().map { it.id } == listOf(firstId, secondId)
                }
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun renderRealLightAndDarkStudioExplorerPreviews(): Unit = runBlocking {
        val outDir = File("build").apply { mkdirs() }
        for ((name, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val app = EditorTestApp(withVault = true, defaultSpaceName = null)
            try {
                app.userPreferencesRepository.setThemeMode(mode)
                app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
                app.noteRepository.ensureDefaultSpace("Personnel")

                val myNoteId = app.noteRepository.createContainer("myNote", ContainerColor.Coral)
                app.noteRepository.createNote(NotePlace.Container(myNoteId), "Favoris web", "Liens utiles", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Container(myNoteId), "Idea Noteelus", "Studio C", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Container(myNoteId), "Tutoriel changement de joint", "Étapes", Uuid.random().toString())

                val cypherId = app.noteRepository.createContainer("cypher", ContainerColor.Grey)
                app.noteRepository.createNote(NotePlace.Container(cypherId), "Secrets", "chiffré", Uuid.random().toString())
                checkNotNull(app.vault).apply {
                    encrypt(cypherId, "pain-et-lait".toCharArray())
                    lock(cypherId)
                }

                val exemplesId = app.noteRepository.createContainer("Exemples", ContainerColor.Green)
                val startId = app.noteRepository.createFolder(FolderEntity(name = "Démarrer ici", containerId = exemplesId))
                app.noteRepository.createNote(NotePlace.Folder(startId), "Bienvenue", "texte", Uuid.random().toString())
                val maisonId = app.noteRepository.createFolder(FolderEntity(name = "Maison", containerId = exemplesId))
                app.noteRepository.createNote(NotePlace.Folder(maisonId), "Courses", "texte", Uuid.random().toString())
                val voyagesId = app.noteRepository.createFolder(FolderEntity(name = "Voyages", containerId = exemplesId))
                val lisbonneId = app.noteRepository.createNote(NotePlace.Folder(voyagesId), "Lisbonne : le programme", "Jour 1 : Alfama", Uuid.random().toString())
                app.noteRepository.setFavorite(lisbonneId, true)
                val japonId = app.noteRepository.createNote(
                    NotePlace.Folder(voyagesId),
                    "Carnet de voyage : Japon & Corée",
                    "# Japon & Corée\n\nTokyo -> Kyoto en Shinkansen, puis Séoul.",
                    Uuid.random().toString(),
                )
                app.noteRepository.createNote(NotePlace.Folder(voyagesId), "La valise", "Adaptateur type A", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Folder(voyagesId), "Budget du voyage", "Vols et hôtels", Uuid.random().toString())
                val travailId = app.noteRepository.createFolder(FolderEntity(name = "Travail", containerId = exemplesId))
                app.noteRepository.createNote(NotePlace.Folder(travailId), "Notes", "texte", Uuid.random().toString())
                app.noteRepository.createNote(NotePlace.Container(exemplesId), "Idées en vrac", "texte", Uuid.random().toString())

                app.userPreferencesRepository.setExplorerOpenFolderIds(
                    folderIds = setOf(voyagesId),
                    containerIds = setOf(myNoteId, exemplesId),
                )
                app.noteRepository.noteEditorSession.openNote(japonId)

                TestScene(width = 1600, height = 1380, density = 2f) {
                    App(AppConfiguration(800.dp, 690.dp))
                }.use { screen ->
                    app.waitUntil("menu button ready") {
                        screen.boundsOf {
                            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Ouvrir ou fermer l'explorateur") == true
                        } != null
                    }
                    screen.clickOn {
                        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Ouvrir ou fermer l'explorateur") == true
                    }
                    app.waitUntil("explorer open with notes") {
                        screen.clockMillis += 16
                        screen.renderFrame()
                        screen.texts.any { it.first == "Favoris web" && it.second.left < 600f } &&
                            screen.texts.any { it.first == "Lisbonne : le programme" && it.second.left < 600f } &&
                            screen.texts.any { it.first == "Carnet de voyage : Japon & Corée" && it.second.left < 600f }
                    }
                    repeat(45) {
                        screen.clockMillis += 16
                        screen.renderFrame()
                    }
                    // japonId is already open in the session: verify it is visible and rendered as active without clicking it
                    assertTrue(screen.texts.any { it.first == "Carnet de voyage : Japon & Corée" && it.second.left < 600f })
                    val pngBytes = screen.pngAtTheClock()
                    assertTrue(pngBytes.isNotEmpty())
                    val fullImage = ImageIO.read(ByteArrayInputStream(pngBytes))
                    val cropped = fullImage.getSubimage(0, 0, minOf(820, fullImage.width), minOf(1380, fullImage.height))
                    ImageIO.write(cropped, "png", File(outDir, "explorer-preview-$name.png"))
                }
            } finally {
                app.close()
            }
        }
    }

    @Test
    fun openNoteIsHighlightedInExplorerWithoutClickingIt(): Unit = runBlocking {
        val app = EditorTestApp(defaultSpaceName = null)
        try {
            app.userPreferencesRepository.setThemeMode(ThemeMode.Light)
            app.noteRepository.ensureDefaultSpace("Personnel")
            val containerId = app.noteRepository.createContainer("Inbox", ContainerColor.Blue)
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Travail", containerId = containerId))
            val alphaId = app.noteRepository.createNote(NotePlace.Folder(folderId), "AlphaNote", "one", Uuid.random().toString())
            val betaId = app.noteRepository.createNote(NotePlace.Folder(folderId), "BetaNote", "two", Uuid.random().toString())
            val rootFolderId = app.noteRepository.createFolder(FolderEntity(name = "HorsConteneur", containerId = null))
            val rootNoteId = app.noteRepository.createNote(NotePlace.Folder(rootFolderId), "RootNote", "outside", Uuid.random().toString())
            app.userPreferencesRepository.setExplorerOpenFolderIds(
                folderIds = setOf(folderId, rootFolderId),
                containerIds = setOf(containerId),
            )
            app.noteRepository.noteEditorSession.openNote(betaId)

            TestScene(width = 900, height = 600) {
                App(AppConfiguration(900.dp, 600.dp))
            }.use { screen ->
                app.waitUntil("menu button ready") {
                    screen.boundsOf {
                        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Ouvrir ou fermer l'explorateur") == true
                    } != null
                }
                screen.clickOn {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Ouvrir ou fermer l'explorateur") == true
                }
                app.waitUntil("all notes appear in explorer") {
                    screen.clockMillis += 16
                    screen.renderFrame()
                    screen.texts.any { it.first == "Travail" && it.second.left < 350f } &&
                        screen.texts.any { it.first == "AlphaNote" && it.second.left < 350f } &&
                        screen.texts.any { it.first == "BetaNote" && it.second.left < 350f } &&
                        screen.texts.any { it.first == "HorsConteneur" && it.second.left < 350f } &&
                        screen.texts.any { it.first == "RootNote" && it.second.left < 350f }
                }
                repeat(45) {
                    screen.clockMillis += 16
                    screen.renderFrame()
                }

                fun rowBounds(title: String) = screen.texts.first { it.first == title && it.second.left < 350f }.second
                val alphaBounds = rowBounds("AlphaNote")
                val containerBarRightX = (8 until alphaBounds.left.toInt()).last { x ->
                    val c = screen.colorAt(x, alphaBounds.center.y.toInt())
                    c.blue - c.red > 0.15f
                }
                fun hasBlueBarLeftOf(title: String): Boolean {
                    val b = rowBounds(title)
                    val y = b.center.y.toInt()
                    return (8..containerBarRightX).any { x ->
                        val c = screen.colorAt(x, y)
                        c.blue - c.red > 0.15f
                    }
                }
                fun hasBlueSelectionLeftOf(title: String): Boolean {
                    val b = rowBounds(title)
                    val y = b.center.y.toInt()
                    return ((containerBarRightX + 3) until b.left.toInt()).any { x ->
                        val c = screen.colorAt(x, y)
                        c.blue - c.red > 0.15f
                    }
                }
                fun hasCoralLeftOf(title: String): Boolean {
                    val b = rowBounds(title)
                    val y = b.center.y.toInt()
                    return (8 until b.left.toInt()).any { x ->
                        val c = screen.colorAt(x, y)
                        c.red - c.blue > 0.2f
                    }
                }
                fun rowBgColor(title: String) = rowBounds(title).let { b ->
                    screen.colorAt((b.right + 20f).toInt(), b.center.y.toInt())
                }

                app.waitUntil("BetaNote uses Blue container selection at launch without clicking") {
                    screen.renderFrame()
                    hasBlueSelectionLeftOf("BetaNote") && !hasCoralLeftOf("BetaNote") &&
                        !hasBlueSelectionLeftOf("AlphaNote") &&
                        rowBgColor("BetaNote") != rowBgColor("AlphaNote")
                }
                assertTrue(hasBlueBarLeftOf("Travail"), "Container vertical bar must run down Travail")
                assertTrue(hasBlueBarLeftOf("AlphaNote"), "Container vertical bar must run down AlphaNote")
                assertTrue(hasBlueBarLeftOf("BetaNote"), "Container vertical bar must run down BetaNote")
                assertNotEquals(rowBgColor("BetaNote"), rowBgColor("AlphaNote"))
                assertTrue(
                    rowBounds("AlphaNote").left > rowBounds("Travail").left + 6f,
                    "Notes inside a folder must indent past the folder title",
                )
                assertTrue(
                    rowBounds("RootNote").left > rowBounds("HorsConteneur").left + 6f,
                    "Notes inside a root folder must indent past the folder title",
                )

                // Collapse and re-expand Travail so Bonsai selects the folder row; only the active note
                // should stay visually highlighted (no double selection on folder/container).
                val travailCenter = rowBounds("Travail").center
                screen.clickAt(travailCenter.x, travailCenter.y)
                app.waitUntil("Travail collapsed") {
                    screen.renderFrame()
                    screen.texts.none { it.first == "BetaNote" && it.second.left < 350f }
                }
                screen.clickAt(travailCenter.x, travailCenter.y)
                app.waitUntil("Travail expanded") {
                    screen.renderFrame()
                    screen.texts.any { it.first == "BetaNote" && it.second.left < 350f }
                }
                screen.hoverAt(5f, 5f)
                repeat(5) {
                    screen.clockMillis += 200
                    screen.renderFrame()
                }
                assertFalse(hasBlueSelectionLeftOf("Travail"), "Folder row must never get container selection highlight on click")
                assertFalse(hasCoralLeftOf("Travail"), "Folder row must never get accent highlight on click")
                assertEquals(rowBgColor("AlphaNote"), rowBgColor("Travail"), "Folder row must stay unhighlighted")
                assertTrue(hasBlueSelectionLeftOf("BetaNote"))

                app.noteRepository.noteEditorSession.openNote(alphaId)
                app.waitUntil("highlight moves when open note switches to AlphaNote") {
                    screen.renderFrame()
                    hasBlueSelectionLeftOf("AlphaNote") && !hasCoralLeftOf("AlphaNote") &&
                        !hasBlueSelectionLeftOf("BetaNote") &&
                        hasBlueBarLeftOf("BetaNote") &&
                        rowBgColor("AlphaNote") != rowBgColor("BetaNote")
                }

                app.noteRepository.noteEditorSession.openNote(rootNoteId)
                app.waitUntil("RootNote outside container falls back to app coral accent") {
                    screen.renderFrame()
                    hasCoralLeftOf("RootNote") &&
                        !hasBlueSelectionLeftOf("AlphaNote") &&
                        rowBgColor("RootNote") != rowBgColor("AlphaNote")
                }
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun explorerHierarchyStepsContainerFolderAndNote(): Unit = runBlocking {
        val app = EditorTestApp()
        try {
            val containerId = app.noteRepository.createContainer("Inbox", ContainerColor.Blue)
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Work", containerId = containerId))
            app.noteRepository.createNote(NotePlace.Folder(folderId), "Spec", "body", Uuid.random().toString())
            app.userPreferencesRepository.setExplorerOpenFolderIds(
                folderIds = setOf(folderId),
                containerIds = setOf(containerId),
            )

            lateinit var tree: Tree<ExplorerElement>
            TestScene(width = 360, height = 600) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState) { tree = it }
                    }
                }
            }.use { screen ->
                app.waitUntil("container, folder, and note appear") {
                    screen.renderFrame()
                    var names = emptyList<String>()
                    app.ui { names = tree.nodes.map { it.name } }
                    names == listOf("Inbox", "Work", "Spec")
                }

                lateinit var style: BonsaiStyle<ExplorerElement>
                TestScene { NoteeTheme { style = ExplorerBonsaiStyle() } }.use { app.settle() }

                app.ui {
                    val containerNode = tree.nodes.first { it.content is ContainerElement }
                    val folderNode = tree.nodes.first { it.content is FolderElement }
                    val noteNode = tree.nodes.first { it.content is NoteElement }
                    assertTrue(style.nodeIconBadgeColor(containerNode) == null)
                    assertTrue(style.nodeIconSizeFor(containerNode) > style.nodeIconSizeFor(folderNode))
                    assertTrue(style.nodeIconSizeFor(folderNode) > style.nodeIconSizeFor(noteNode))
                    assertTrue(style.nodeRowHeightFor(containerNode) > style.nodeRowHeightFor(folderNode))
                    assertTrue(style.nodeRowHeightFor(folderNode) > style.nodeRowHeightFor(noteNode))
                }
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun hoveringTruncatedNoteNameShowsFullNameTooltipOnlyWhenEllipsized(): Unit = runBlocking {
        val app = EditorTestApp()
        try {
            val containerId = app.noteRepository.createContainer("Exemples", ContainerColor.Coral)
            val folderId = app.noteRepository.createFolder(FolderEntity(name = "Maison", containerId = containerId))
            val shortTitle = "Budget"
            val longTitle = "Notes sur « Le Comte de Monte-Cristo » et ses personnages"
            app.noteRepository.createNote(NotePlace.Folder(folderId), shortTitle, "body", Uuid.random().toString())
            app.noteRepository.createNote(NotePlace.Folder(folderId), longTitle, "body", Uuid.random().toString())
            app.userPreferencesRepository.setExplorerOpenFolderIds(
                folderIds = setOf(folderId),
                containerIds = setOf(containerId),
            )

            TestScene(width = 300, height = 600) {
                NoteeTheme {
                    Column(Modifier.fillMaxSize()) {
                        ExplorerContent(app.sharedComponentViewModel.actionBarUiState)
                    }
                }
            }.use { screen ->
                app.waitUntil("both notes render") {
                    screen.renderFrame()
                    screen.texts.any { it.first == shortTitle } &&
                        screen.texts.any { it.first == longTitle }
                }
                fun rowBounds(title: String) = screen.texts.first { it.first == title }.second

                // Non-truncated note never triggers a tooltip
                screen.hoverAt(rowBounds(shortTitle).center.x, rowBounds(shortTitle).center.y)
                repeat(12) {
                    Thread.sleep(50)
                    screen.clockMillis += 60
                    screen.renderFrame()
                }
                assertEquals(0, screen.popupCount, "Non-truncated note must not open a tooltip")

                // Truncated note shows full title after hover delay
                val longCenter = rowBounds(longTitle).center
                screen.hoverAt(longCenter.x, longCenter.y)
                app.waitUntil("full name tooltip appears for truncated note") {
                    Thread.sleep(50)
                    screen.clockMillis += 60
                    screen.renderFrame()
                    screen.popupCount == 1 && screen.popupTexts.any { it.first == longTitle }
                }

                // Clicking dismisses the tooltip immediately
                screen.clickAt(longCenter.x, longCenter.y)
                app.waitUntil("clicking dismisses tooltip") {
                    screen.clockMillis += 16
                    screen.renderFrame()
                    screen.popupCount == 0
                }

                // Leaving and hovering back re-shows the tooltip, and right-clicking replaces it with context menu
                screen.hoverAt(5f, 5f)
                screen.renderFrame()
                screen.hoverAt(longCenter.x, longCenter.y)
                app.waitUntil("tooltip reappears before right-click") {
                    Thread.sleep(50)
                    screen.clockMillis += 60
                    screen.renderFrame()
                    screen.popupCount == 1 && screen.popupTexts.any { it.first == longTitle }
                }
                screen.rightClickAt(longCenter.x, longCenter.y)
                app.waitUntil("right-click opens only the context menu without tooltip") {
                    screen.clockMillis += 16
                    screen.renderFrame()
                    screen.popupCount == 1 && screen.popupTexts.none { it.first == longTitle }
                }
            }
        } finally {
            app.close()
        }
    }
}
