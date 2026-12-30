@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.data.agenda.AgendaCalendarEventView
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaDesktopViewMode
import com.melanoxy.noteelus.data.agenda.AgendaMagnetInstanceView
import com.melanoxy.noteelus.data.agenda.AgendaPinnedNoteView
import com.melanoxy.noteelus.data.agenda.AgendaScheduledSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaSubtaskView
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteSummary
import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettingsSnapshot
import com.melanoxy.noteelus.feature.capture.data.ShortcutSettingUi
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.data.update.install.PhoneInstallOffer
import com.melanoxy.noteelus.data.update.install.PhoneInstallSession
import com.melanoxy.noteelus.data.update.install.PhoneInstaller
import com.melanoxy.noteelus.data.notes.keychain.KeychainCustomField
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.mcp.DesktopMcpSettingsSnapshot
import com.melanoxy.noteelus.data.mcp.McpActivityEntry
import com.melanoxy.noteelus.data.mcp.McpClientApp
import com.melanoxy.noteelus.data.mcp.McpClientInstallStatus
import com.melanoxy.noteelus.data.mcp.McpServerRunState
import com.melanoxy.noteelus.data.mcp.McpSpaceChoice
import com.melanoxy.noteelus.data.mcp.McpToastNotification
import com.melanoxy.noteelus.core.designsystem.window.captureWindowShadow
import com.melanoxy.noteelus.app.mcp.McpToastCard
import com.melanoxy.noteelus.feature.settings.McpActivityCard
import com.melanoxy.noteelus.feature.settings.McpClientsCard
import com.melanoxy.noteelus.feature.settings.McpControlsCard
import com.melanoxy.noteelus.data.search.semantic.NotesMapChunkInfo
import com.melanoxy.noteelus.data.search.semantic.NotesMapCluster
import com.melanoxy.noteelus.data.search.semantic.NotesMapCoverage
import com.melanoxy.noteelus.data.search.semantic.NotesMapEdge
import com.melanoxy.noteelus.data.search.semantic.NotesMapEdgeKind
import com.melanoxy.noteelus.data.search.semantic.NotesMapGraph
import com.melanoxy.noteelus.data.search.semantic.NotesMapNode
import com.melanoxy.noteelus.data.search.semantic.NotesMapNodeKind
import com.melanoxy.noteelus.data.search.semantic.SemanticController
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticPackKind
import com.melanoxy.noteelus.data.search.semantic.SemanticPackState
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchService
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.feature.shell.actionBar.AgendaEntrySign
import com.melanoxy.noteelus.feature.shell.actionBar.FilesEntrySign
import com.melanoxy.noteelus.feature.shell.actionBar.NotesMapEntrySign
import com.melanoxy.noteelus.feature.notesmap.NotesMapContent
import com.melanoxy.noteelus.feature.notesmap.NotesMapFilterState
import com.melanoxy.noteelus.feature.notesmap.NotesMapLabels
import com.melanoxy.noteelus.feature.notesmap.NotesMapSpaceOption
import com.melanoxy.noteelus.feature.notesmap.NotesMapViewMode
import com.melanoxy.noteelus.feature.comic.ComicCardProgress
import com.melanoxy.noteelus.feature.comic.ComicLibraryItem
import com.melanoxy.noteelus.feature.comic.ComicLibraryScreen
import com.melanoxy.noteelus.feature.comic.ComicReadingDirection
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.feature.settings.SemanticSettingsSection
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetInstanceEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.AppLanguage
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.ImagePreviewData
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoAudioTrack
import com.melanoxy.noteelus.core.platform.VideoCutTimeline
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.platform.VideoSegment
import com.melanoxy.noteelus.data.notes.vault.KeychainCreation
import com.melanoxy.noteelus.data.notes.vault.KeychainPreparation
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.core.notee.NoteeMapTransport
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.core.notee.NoteeMapWorldData
import com.melanoxy.noteelus.core.notee.computeNoteeMapStats
import com.melanoxy.noteelus.feature.capture.ui.ClipboardHistoryListContent
import com.melanoxy.noteelus.feature.capture.ui.SmallActionChip
import com.melanoxy.noteelus.feature.capture.ui.TrayPopoverCardContent
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMap
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapPhotoUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapStepUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.feature.agenda.AgendaDesktopContent
import com.melanoxy.noteelus.feature.agenda.AgendaUiCallbacks
import com.melanoxy.noteelus.feature.pane.LocalPictureLoads
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.items.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.core.notee.whiteboard.BoardAnchorSide
import com.melanoxy.noteelus.core.notee.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardColor
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorBinding
import com.melanoxy.noteelus.core.notee.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardPoint
import com.melanoxy.noteelus.core.notee.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeStyle
import com.melanoxy.noteelus.core.notee.whiteboard.BoardStrokeWidth
import com.melanoxy.noteelus.core.notee.whiteboard.BoardTextSize
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardEditor
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardEditorState
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardRenderAssets
import com.melanoxy.noteelus.feature.whiteboard.cameraToFitBounds
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.feature.keychain.KeychainScreen
import com.melanoxy.noteelus.feature.settings.PhoneInstallDialog
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import java.awt.Color as AwtColor

/**
 * Generates authentic Retina Light & Dark Ink screenshots from Noteelus's live Compose UI
 * for the User Guide (`/guide/`).
 *
 * Gated behind `NOTEELUS_CAPTURE_GUIDE=1` so normal `./gradlew :composeApp:desktopTest` runs
 * finish immediately without touching disk.
 */
class GuideCaptureTest {

    private val previousLocale = Locale.getDefault()

    private fun shouldRun(): Boolean = System.getenv("NOTEELUS_CAPTURE_GUIDE") == "1"

    private val repoRoot: File get() = RepoPaths.root

    private val outRoot: File by lazy {
        File(repoRoot, "build/guide-raw").apply { mkdirs() }
    }

    private val demoFilesDir: File by lazy {
        RepoPaths.composeResource("files/demo")
    }

    @BeforeTest
    fun setupLocale() {
        if (!shouldRun()) return
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        if (!shouldRun()) return
        Locale.setDefault(previousLocale)
    }

    private fun stageDemoPhotos(app: EditorTestApp): File {
        val tmpDir = Files.createTempDirectory("guide-demo-photos").toFile()
        app.fileStorageManager.folder = tmpDir.path
        val pairs = listOf(
            "lisbonne.png" to "lisbon-sunset.png",
            "tram.png" to "tram-28.png",
            "tarte.png" to "apple-tart.png",
            "reservation-hotel.pdf" to "hotel-booking.pdf",
        )
        for ((src, dst) in pairs) {
            val bytes = File(demoFilesDir, src).readBytes()
            File(tmpDir, dst).writeBytes(bytes)
            app.fileStorageManager.files["${tmpDir.path}/$dst"] = bytes
        }
        return tmpDir
    }

    private fun loadDemoBitmap(fileName: String): Pair<ImageBitmap, Pair<Int, Int>> {
        val bytes = File(demoFilesDir, fileName).readBytes()
        val skia = SkiaImage.makeFromEncoded(bytes)
        return skia.toComposeImageBitmap() to (skia.width to skia.height)
    }

    private val smartBudgetNote = """
        # Monthly Budget

        ::var[Monthly budget ($)]{budget=2450}

        Table: Expenses
        | Item | Plan | Spent | Diff |
        |:-----|-----:|------:|-----:|
        | Rent | 1150 | 1150 | =plan - spent |
        | Food | 420 | 378 {bg=green} | =plan - spent |
        | Live | 120 | 165 {bg=red} | =plan - spent |
        | **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

        ::var-hide{remaining=${'$'}{budget - sum(expenses.spent)}}

        Remaining: **${'$'}remaining USD** left for the month.

        ```graph-bar Planned vs Spent ($) {height=165 colors=blue,orange}
        x: expenses.item
        y: expenses.plan
        y: expenses.spent
        ```
    """.trimIndent()

    private val travelTripNote = """
        # Lisbon Weekend · March 12–15

        ![Sunset over the Tagus](lisbon-sunset.png){w=34% align=center} ![Yellow Tram 28](tram-28.png){w=28% align=center}

        ::var[Neighborhood]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
        ::var-edit-int[Travelers]{guests=2}

        Four sunny days in **${'$'}area** for **${'$'}guests**. Hotel PDF, packing checklist, and offline map in one note.

        ## Day-by-Day Plan

        | Day | Morning | Afternoon | Evening |
        |:----|:--------|:----------|:--------|
        | Fri 12 | Arrive · Tram 28 | Alfama & São Jorge Castle {bg=blue} | Fado dinner |
        | Sat 13 | Belém custard tarts | Jerónimos Monastery {bg=green} | Bairro Alto |
        | Sun 14 | LX Factory market | Sunset at Miradouro | Return flight 19:40 {bg=red} |

        - [x] Book Alfama guesthouse & load transit card
        - [ ] Watch sunset from Miradouro da Senhora do Monte

        ![Alfama Hotel Confirmation](hotel-booking.pdf)

        :::details[Check-in & transfer notes]{open}
        - Metro Red Line from Airport to Alameda, then Green Line to Martim Moniz.
        - Early bag drop available from **10:30**; door code in confirmation PDF.
        :::
    """.trimIndent()

    private val appleTartNote = """
        # Grandma's Apple Tart

        ![Golden apple tart out of the oven](apple-tart.png){w=30% align=center}

        Change the number of servings below, and every ingredient updates automatically for your table.

        ::var-edit-int[How many servings?]{servings=6}
        ::var[Homemade pastry?]{homemade=true}

        ## Ingredients

        | Ingredient | For 8 | Unit | For your table |
        |:-----------|------:|:-----|---------------:|
        | Apples (Golden) | 6 | pcs | =for_8 * servings / 8 |
        | Flour | 200 | g | =for_8 * servings / 8 |
        | Unsalted butter | 100 | g | =for_8 * servings / 8 |
        | Sugar | 80 | g | =for_8 * servings / 8 |
        | Egg | 1 | pc | =for_8 * servings / 8 |

        > [!tip] Baker's note
        > ${'$'}{if(homemade, "Homemade pastry takes 10 minutes: mix flour, chilled butter, a pinch of salt, and cold water.", "Unroll a chilled store-bought crust straight into the tin.")}
    """.trimIndent()

    private val checklistNote = """
        # Weekend Reading List

        > [!tip] Highlight what matters
        > Use `:hl[text]` for highlights, `:green[text]` for notes, and interactive checkboxes.

        - [x] Finish design review for Split View
        - [x] Export travel itinerary as PDF
        - [ ] Try a 3D map with city names only
    """.trimIndent()

    private fun TestScene.stepFrames(count: Int, stepMs: Long = 16L) {
        repeat(count) {
            clockMillis += stepMs
            renderFrame()
        }
    }

    private suspend fun EditorTestApp.configureEnglish(
        themeMode: ThemeMode = ThemeMode.Light,
        darkBackground: DarkBackground = DarkBackground.Graphite,
        layoutMode: LayoutMode = LayoutMode.Advanced,
    ) {
        userPreferencesRepository.setLanguage(AppLanguage.English)
        userPreferencesRepository.setThemeMode(themeMode)
        userPreferencesRepository.setDarkBackground(darkBackground)
        userPreferencesRepository.setLayout(layoutMode, com.melanoxy.noteelus.core.database.model.DesktopLayout())
        appearanceState.publish(
            if (themeMode == ThemeMode.Dark) darkNoteeColors(darkBackground) else lightNoteeColors()
        )
    }

    private fun decodePng(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))

    private fun savePng(img: BufferedImage, file: File) {
        file.parentFile?.mkdirs()
        ImageIO.write(img, "PNG", file)
    }

    private fun frameFlushMacWindow(
        content: BufferedImage,
        isDark: Boolean,
        title: String,
    ): BufferedImage {
        val scale = (content.width / 1160.0).coerceIn(1.0, 2.2)
        val barH = (32 * scale).roundToInt()
        val winW = content.width
        val winH = content.height + barH

        val out = BufferedImage(winW, winH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        g.color = if (isDark) AwtColor(0x23, 0x25, 0x2A) else AwtColor(0xF5, 0xF5, 0xF7)
        g.fillRect(0, 0, winW, barH)

        g.color = if (isDark) AwtColor(255, 255, 255, 20) else AwtColor(0, 0, 0, 18)
        g.fillRect(0, barH - 1, winW, 1)

        g.drawImage(content, 0, barH, null)

        val dotD = (11.5 * scale).toFloat()
        val dotGap = (8.0 * scale).toFloat()
        val dotX = (15 * scale).toFloat()
        val dotY = (barH - dotD) / 2f
        listOf(AwtColor(0xFF5F57), AwtColor(0xFEBC2E), AwtColor(0x28C840)).forEachIndexed { idx, c ->
            g.color = c
            g.fill(Ellipse2D.Float(dotX + idx * (dotD + dotGap), dotY, dotD, dotD))
        }

        val fontSize = (12.5 * scale).roundToInt()
        g.font = Font("SansSerif", Font.BOLD, fontSize)
        val fm = g.fontMetrics
        val tw = fm.stringWidth(title)
        g.color = if (isDark) AwtColor(232, 234, 240, 180) else AwtColor(48, 50, 56, 175)
        g.drawString(title, ((winW - tw) / 2f).roundToInt(), ((barH + fm.ascent - fm.descent) / 2f).roundToInt())

        g.dispose()
        return out
    }

    @Test
    fun captureSmartNotes() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val finance = repo.createContainer("Home", ContainerColor.Coral)
                val budgets = repo.createFolder(FolderEntity(name = "Budgets", containerId = finance))
                val noteId = repo.createNote(NotePlace.Folder(budgets), "Monthly Budget", smartBudgetNote, "guide-budget-$outName", isFavorite = true)
                repo.setNoteIcon(noteId, NoteIcon.Wallet.wireValue, null)

                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("smart budget renders ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Monthly Budget" in it.first } && scene.texts.any { "Planned vs Spent" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(false)
                    }
                    scene.stepFrames(40, 24L)
                    app.settle()
                    scene.stepFrames(15, 24L)

                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Monthly Budget",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-smart-notes.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-smart-notes-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureTravelAndRecipeNotes() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureReadingNote(
            outName: String,
            noteTitle: String,
            noteBody: String,
            waitKeyword: String,
            windowTitle: String,
            icon: NoteIcon,
            themeMode: ThemeMode,
            darkBg: DarkBackground,
            sceneWidthDp: Int = 1080,
            sceneHeightDp: Int = 740,
        ) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            val tmpDir = stageDemoPhotos(app)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val container = repo.createContainer("Life", ContainerColor.Coral)
                val noteId = repo.createNote(NotePlace.Container(container), noteTitle, noteBody, "guide-everyday-$outName", isFavorite = true)
                repo.setNoteIcon(noteId, icon.wireValue, null)

                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                TestScene(width = sceneWidthDp * 2, height = sceneHeightDp * 2, density = 2f) {
                    App(AppConfiguration(sceneWidthDp.dp, sceneHeightDp.dp))
                }.use { scene ->
                    app.waitUntil("$outName renders", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { waitKeyword in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(45, 24L)
                    app.settle()
                    scene.stepFrames(20, 24L)

                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = windowTitle,
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
                tmpDir.deleteRecursively()
            }
        }

        captureReadingNote(
            outName = "guide-travel-trip.png",
            noteTitle = "Lisbon Weekend",
            noteBody = travelTripNote,
            waitKeyword = "Day-by-Day Plan",
            windowTitle = "Noteelus · Lisbon Weekend",
            icon = NoteIcon.Globe,
            themeMode = ThemeMode.Light,
            darkBg = DarkBackground.Graphite,
            sceneHeightDp = 960,
        )
        captureReadingNote(
            outName = "guide-travel-trip-dark.png",
            noteTitle = "Lisbon Weekend",
            noteBody = travelTripNote,
            waitKeyword = "Day-by-Day Plan",
            windowTitle = "Noteelus · Lisbon Weekend",
            icon = NoteIcon.Globe,
            themeMode = ThemeMode.Dark,
            darkBg = DarkBackground.Ink,
            sceneHeightDp = 960,
        )

        captureReadingNote(
            outName = "guide-recipe.png",
            noteTitle = "Grandma's Apple Tart",
            noteBody = appleTartNote,
            waitKeyword = "Ingredients",
            windowTitle = "Noteelus · Grandma's Apple Tart",
            icon = NoteIcon.Recipe,
            themeMode = ThemeMode.Light,
            darkBg = DarkBackground.Graphite,
        )
        captureReadingNote(
            outName = "guide-recipe-dark.png",
            noteTitle = "Grandma's Apple Tart",
            noteBody = appleTartNote,
            waitKeyword = "Ingredients",
            windowTitle = "Noteelus · Grandma's Apple Tart",
            icon = NoteIcon.Recipe,
            themeMode = ThemeMode.Dark,
            darkBg = DarkBackground.Ink,
        )
    }

    @Test
    fun captureMediaEditorsAndPhoneInstall() = runBlocking {
        if (!shouldRun()) return@runBlocking

        val tmpDir = Files.createTempDirectory("guide-media-editors").toFile()
        try {
            val (lisbonBmp, lisbonSize) = loadDemoBitmap("lisbonne.png")
            val (tramBmp, tramSize) = loadDemoBitmap("tram.png")
            val lisbonFile = File(tmpDir, "lisbon-sunset.png").apply {
                writeBytes(File(demoFilesDir, "lisbonne.png").readBytes())
            }
            val videoFile = File(tmpDir, "lisbon-tram-28.mp4").apply {
                writeBytes("VIDEO".encodeToByteArray())
            }

            val storage = InMemoryFileStorageManager()
            val previewData = ImagePreviewData(lisbonBmp, lisbonSize.first, lisbonSize.second)
            val previewPlayer = object : VideoPlayer {
                override fun playsItself(name: String) = false
                override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster =
                    VideoPoster(tramBmp, tramSize.first, tramSize.second, 42_000L)
                override suspend fun load(path: String): Video = error("unused")
                override suspend fun thumbnailsOf(path: String, timestampsMillis: List<Long>, maxWidth: Int): List<ImageBitmap?> {
                    val thumbs = listOf(tramBmp, lisbonBmp, tramBmp, tramBmp, lisbonBmp, tramBmp)
                    return timestampsMillis.indices.map { i -> thumbs[i % thumbs.size] }
                }
            }
            val previewEngine = object : MediaEditorEngine by DesktopMediaEditorEngine() {
                override val supportsVideoExport: Boolean = true
                override fun supportsVideoExportFor(fileName: String): Boolean = true
                override suspend fun probeVideoAudioTracks(sourcePath: String): List<VideoAudioTrack> = listOf(
                    VideoAudioTrack(index = 0, language = "en", title = "Original street sound"),
                    VideoAudioTrack(index = 1, language = "en", title = "Voiceover"),
                )
            }
            val cutTimeline = VideoCutTimeline(
                durationMs = 42_000L,
                segments = listOf(
                    VideoSegment(id = 1L, startMs = 0L, endMs = 14_000L, kept = true),
                    VideoSegment(id = 2L, startMs = 14_000L, endMs = 26_000L, kept = false),
                    VideoSegment(id = 3L, startMs = 26_000L, endMs = 42_000L, kept = true),
                ),
                nextId = 4L,
            )

            val fakeInstaller = object : PhoneInstaller {
                override fun open(): PhoneInstallSession = object : PhoneInstallSession {
                    override val offer: PhoneInstallOffer = PhoneInstallOffer.Serving("http://192.168.1.24:54321/noteelus")
                    override val isOpen: StateFlow<Boolean> = MutableStateFlow(true)
                    override fun close() = Unit
                }
            }

            listOf(
                Triple("", ThemeMode.Light, DarkBackground.Graphite),
                Triple("-dark", ThemeMode.Dark, DarkBackground.Ink),
            ).forEach { (suffix, mode, darkBg) ->
                // 1. Assisted Image Editor
                TestScene(width = 2080, height = 1360, density = 2f) {
                    CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(1040.dp, 680.dp)) {
                        NoteeTheme(themeMode = mode, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                                MediaEditorDialog(
                                    file = PlatformFile(lisbonFile),
                                    engine = previewEngine,
                                    videoPlayer = null,
                                    storage = storage,
                                    legend = MutableStateFlow("Sunset over the Tagus"),
                                    vaultState = null,
                                    onBack = {},
                                    onClose = {},
                                    onConfirmImage = {},
                                    onConfirmVideo = { _, _, _ -> },
                                    hasAPointer = true,
                                    initialPreviewImage = previewData,
                                )
                            }
                        }
                    }
                }.use { scene ->
                    repeat(15) { scene.clockMillis += 40; scene.renderFrame() }
                    savePng(
                        frameFlushMacWindow(decodePng(scene.pngAtTheClock()), isDark = mode == ThemeMode.Dark, title = "Noteelus · Edit Image"),
                        File(outRoot, "guide-image-editor$suffix.png"),
                    )
                }

                // 2. Assisted Video Editor
                TestScene(width = 2080, height = 1360, density = 2f) {
                    CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(1040.dp, 680.dp)) {
                        NoteeTheme(themeMode = mode, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                                MediaEditorDialog(
                                    file = PlatformFile(videoFile),
                                    engine = previewEngine,
                                    videoPlayer = previewPlayer,
                                    storage = storage,
                                    legend = MutableStateFlow("Lisbon Tram 28"),
                                    vaultState = null,
                                    onBack = {},
                                    onClose = {},
                                    onConfirmImage = {},
                                    onConfirmVideo = { _, _, _ -> },
                                    hasAPointer = true,
                                    initialVideoTimeline = cutTimeline,
                                    initialVideoPositionMs = 18_000L,
                                )
                            }
                        }
                    }
                }.use { scene ->
                    repeat(20) { scene.clockMillis += 50; scene.renderFrame(); Thread.sleep(25) }
                    savePng(
                        frameFlushMacWindow(decodePng(scene.pngAtTheClock()), isDark = mode == ThemeMode.Dark, title = "Noteelus · Edit Video"),
                        File(outRoot, "guide-video-editor$suffix.png"),
                    )
                }

                // 3. Install on my phone (QR Code)
                TestScene(width = 1680, height = 1280, density = 2f) {
                    CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(840.dp, 640.dp)) {
                        NoteeTheme(themeMode = mode, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                                PhoneInstallDialog(
                                    installer = fakeInstaller,
                                    driveConnected = true,
                                    onDismiss = {},
                                )
                            }
                        }
                    }
                }.use { scene ->
                    repeat(20) { scene.clockMillis += 50; scene.renderFrame(); Thread.sleep(25) }
                    savePng(
                        frameFlushMacWindow(decodePng(scene.pngAtTheClock()), isDark = mode == ThemeMode.Dark, title = "Noteelus · Install on My Phone"),
                        File(outRoot, "guide-phone-install$suffix.png"),
                    )
                }
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun captureQuickPaletteAndSettings() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureWorkspacePair(
            paletteOut: String,
            settingsOut: String,
            themeMode: ThemeMode,
            darkBg: DarkBackground,
        ) {
            val app = EditorTestApp(
                withVault = true,
                autosaveDebounceMillis = 60_000,
                driveAuth = FakeDriveAuth().apply { accountState.value = DriveAccount.SignedIn("alex@gmail.com") },
            )
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val home = repo.createContainer("Life", ContainerColor.Coral)
                val daily = repo.createFolder(FolderEntity(name = "Daily", containerId = home))
                val budgetId = repo.createNote(NotePlace.Folder(daily), "Monthly Budget", smartBudgetNote, Uuid.random().toString(), isFavorite = true)
                repo.setNoteIcon(budgetId, NoteIcon.Wallet.wireValue, null)
                val readId = repo.createNote(NotePlace.Folder(daily), "Weekend Reading List", checklistNote, Uuid.random().toString())
                repo.setNoteIcon(readId, NoteIcon.Checklist.wireValue, null)

                val s2 = repo.createSpace("Travel", AccentColor.Blue)
                repo.selectSpace(s2, reopenLastNote = false)
                val trips = repo.createContainer("Trips", ContainerColor.Blue)
                val tripId = repo.createNote(NotePlace.Container(trips), "Japan & Korea", "# Japan & Korea\n\nSpring itinerary.", Uuid.random().toString())
                repo.setNoteIcon(tripId, NoteIcon.Globe.wireValue, null)

                repo.selectSpace(s1, reopenLastNote = false)
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(daily), setOf(home))
                app.userPreferencesRepository.setLastOpenNoteId(readId)
                repo.noteEditorSession.openNote(readId)
                app.settle()

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("workspace renders ($paletteOut)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Weekend Reading List" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(true)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(35, 24L)

                    val isSearchBar: (SemanticsNode) -> Boolean = { node ->
                        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                        "Quick search" in desc
                    }
                    scene.clickOn(isSearchBar)
                    scene.stepFrames(30, 24L)

                    val paletteImg = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Quick Search",
                    )
                    savePng(paletteImg, File(outRoot, paletteOut))

                    app.noteeManager.requestSettings()
                    app.waitUntil("settings opened ($settingsOut)", 10_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        app.sharedComponentViewModel.isSettingsOpenStateFlow.value &&
                            scene.texts.any { "Appearance" in it.first || "Settings" in it.first }
                    }
                    scene.stepFrames(30, 24L)

                    val settingsImg = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Settings",
                    )
                    savePng(settingsImg, File(outRoot, settingsOut))
                }
            } finally {
                app.close()
            }
        }

        captureWorkspacePair("guide-quick-palette.png", "guide-settings.png", ThemeMode.Light, DarkBackground.Graphite)
        captureWorkspacePair("guide-quick-palette-dark.png", "guide-settings-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureKeychain() = runBlocking {
        if (!shouldRun()) return@runBlocking

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val vault = checkNotNull(app.vault)
                val kcRepo = KeychainRepository(vault = vault, noteRepository = app.noteRepository)

                val prep = vault.prepareKeychainCreation("Keychain", ContainerColor.Violet, null, "vault-pass-1".toCharArray())
                    as KeychainPreparation.Prepared
                val created = vault.commitKeychainCreation(prep.creation) as KeychainCreation.Created
                created.recoveryKey.wipe()
                val container = checkNotNull(app.database.sealedDao().container(created.containerId))

                val loginId = checkNotNull(
                    kcRepo.saveEntry(
                        containerId = container.id,
                        entry = KeychainEntry(
                            kind = KeychainEntryKind.LOGIN,
                            title = "Cloud Studio",
                            username = "alex@example.com",
                            password = "K9!mP2#vX8@qL4\$zR7",
                            urls = listOf("https://studio.example.com/login"),
                            totpSecret = "JBSWY3DPEHPK3PXP",
                            notes = "Team workspace · Backup recovery codes kept offline.",
                            customFields = listOf(
                                KeychainCustomField(id = "cf-1", label = "Workspace ID", value = "WS-4092", concealed = false),
                                KeychainCustomField(id = "cf-2", label = "API Token", value = "tok_live_example_token", concealed = true),
                            ),
                        ),
                    )
                )
                kcRepo.saveEntry(
                    containerId = container.id,
                    entry = KeychainEntry(
                        kind = KeychainEntryKind.CARD,
                        title = "Travel Card",
                        cardholderName = "ALEX MARTIN",
                        cardNumber = "4532 0198 7654 4242",
                        cardExpiryMonth = "08",
                        cardExpiryYear = "29",
                        cardCvv = "731",
                        notes = "Zero foreign transaction fees.",
                    ),
                )
                kcRepo.saveEntry(
                    containerId = container.id,
                    entry = KeychainEntry(
                        kind = KeychainEntryKind.SECURE_NOTE,
                        title = "Home Wi-Fi & Router",
                        secretValue = "StudioNet-5G · pass: Cedar-River-84",
                        notes = "Guest VLAN enabled on port 2.",
                    ),
                )

                TestScene(width = 1920, height = 1240, density = 2f) {
                    NoteeTheme(themeMode = themeMode, darkBackground = darkBg) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainScreen(
                                container = container,
                                selectedNoteId = loginId,
                                selectedFolderId = null,
                                isLocked = false,
                                keychainRepository = kcRepo,
                                vault = vault,
                                containerDialogs = app.containerDialogs,
                                clipboardController = null,
                            )
                        }
                    }
                }.use { scene ->
                    app.waitUntil("keychain screen renders ($outName)", 10_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Cloud Studio" in it.first } && scene.texts.any { "alex@example.com" in it.first }
                    }
                    scene.stepFrames(25, 24L)
                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Keychain",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-keychain.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-keychain-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureTrayAndClipboard() = runBlocking {
        if (!shouldRun()) return@runBlocking

        val tmpDir = Files.createTempDirectory("guide-tray-clip").toFile()
        try {
            val thumbFile = File(tmpDir, "clip-lisbon.png").apply {
                writeBytes(File(demoFilesDir, "lisbonne.png").readBytes())
            }
            val nowMs = System.currentTimeMillis()
            val demoEntries = listOf(
                ClipboardEntry(
                    id = "clip-1",
                    kind = ClipboardItemKind.URL,
                    text = "https://noteelus.github.io/guide/",
                    sourceApp = "Arc",
                    createdAtMs = nowMs - 2 * 60_000L,
                    isPinned = true,
                    contentHash = "h1",
                ),
                ClipboardEntry(
                    id = "clip-2",
                    kind = ClipboardItemKind.TEXT,
                    text = "Lisbon flight confirmation · TP 435 · Terminal 1",
                    sourceApp = "Mail",
                    createdAtMs = nowMs - 10_000L,
                    isPinned = false,
                    contentHash = "h2",
                ),
                ClipboardEntry(
                    id = "clip-3",
                    kind = ClipboardItemKind.IMAGE,
                    text = "Screenshot 1280×720",
                    imageFileName = thumbFile.name,
                    imageWidth = 1280,
                    imageHeight = 720,
                    sourceApp = "Preview",
                    createdAtMs = nowMs - 14 * 60_000L,
                    isPinned = false,
                    contentHash = "h3",
                ),
                ClipboardEntry(
                    id = "clip-4",
                    kind = ClipboardItemKind.TEXT,
                    text = "Ingredients: 4 apples, 80g butter, puff pastry",
                    sourceApp = "Notes",
                    createdAtMs = nowMs - 60 * 60_000L,
                    isPinned = false,
                    contentHash = "h4",
                ),
            )
            val snapshot = DesktopCaptureSettingsSnapshot(
                isAvailable = true,
                trayEnabled = true,
                closeToTray = true,
                defaultDestinationKind = CaptureDestinationKind.CLIPBOARD,
                linkedNoteEnabled = true,
                linkedNoteTitle = "Captures",
                shortcuts = listOf(
                    ShortcutSettingUi(CaptureShortcutAction.SCREENSHOT_AREA, true, 0, 0, "⌃⇧2"),
                    ShortcutSettingUi(CaptureShortcutAction.SCROLL_SCREENSHOT, true, 0, 0, "⌃⇧3"),
                    ShortcutSettingUi(CaptureShortcutAction.VIDEO_CAPTURE, true, 0, 0, "⌃⇧4"),
                    ShortcutSettingUi(CaptureShortcutAction.OCR_CAPTURE, true, 0, 0, "⌃⇧O"),
                    ShortcutSettingUi(CaptureShortcutAction.TEXT_CAPTURE, true, 0, 0, "⌃⇧N"),
                    ShortcutSettingUi(CaptureShortcutAction.WEBCLIP, true, 0, 0, "⌃⇧W"),
                    ShortcutSettingUi(CaptureShortcutAction.CLIPBOARD_HISTORY, true, 0, 0, "⌃⇧V"),
                ),
                availableNotes = listOf(CaptureNoteSummary(1L, "Captures")),
            )

            // 1. Menu Bar + Tray Popover (both Captures tab with Save-to dropdown & Clipboard tab)
            suspend fun captureTrayVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                val isDark = themeMode == ThemeMode.Dark
                val backdropBg = if (isDark) Color(0xFF0E131B) else Color(0xFFECEAE3)
                val barBg = if (isDark) Color(0xFF171D26) else Color(0xFFF6F5F0)
                val barLine = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
                val barText = if (isDark) Color(0xFFE3E7EE) else Color(0xFF1B1B1E)

                TestScene(width = 1640, height = 1140, density = 2f) {
                    NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                        Column(modifier = Modifier.fillMaxSize().background(backdropBg)) {
                            // Simulated macOS menu bar strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .background(barBg)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Noteelus", style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = barText))
                                    Text("File", style = NoteeStyle().copy(fontSize = 12.sp, color = barText.copy(alpha = 0.78f)))
                                    Text("Edit", style = NoteeStyle().copy(fontSize = 12.sp, color = barText.copy(alpha = 0.78f)))
                                    Text("View", style = NoteeStyle().copy(fontSize = 12.sp, color = barText.copy(alpha = 0.78f)))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(barText.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text("#", style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = barText))
                                    }
                                    Text("Wi-Fi", style = NoteeStyle().copy(fontSize = 11.5.sp, color = barText.copy(alpha = 0.72f)))
                                    Text("100%", style = NoteeStyle().copy(fontSize = 11.5.sp, color = barText.copy(alpha = 0.72f)))
                                    Text("Fri 09:41", style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = barText))
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(barLine))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 36.dp, vertical = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(56.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.Top,
                            ) {
                                // Captures tab with Save-to dropdown open
                                TrayPopoverCardContent(
                                    activeTab = 0,
                                    onActiveTabChange = {},
                                    isRecording = false,
                                    recordingSeconds = 0,
                                    isLockedHidden = false,
                                    settingsSnapshot = snapshot,
                                    allEntries = demoEntries,
                                    searchEntries = { _, l -> l },
                                    imageFileOf = { e -> if (e.imageFileName != null) thumbFile else null },
                                    onDismiss = {},
                                    onOpenMainWindow = {},
                                    onOpenSettings = {},
                                    onQuitApp = {},
                                    onSelectDestination = {},
                                    onTriggerAction = {},
                                    onTriggerOcr = {},
                                    onStopRecording = {},
                                    onCopyClipboard = { _, _ -> },
                                    onInsertClipboardAtCursor = { _, _ -> },
                                    onToggleClipboardPaused = {},
                                    onTogglePin = {},
                                    onDeleteEntry = {},
                                    onClearUnpinned = {},
                                    initialDestMenuOpen = true,
                                    autoFocusClipboardSearch = false,
                                    modifier = Modifier.width(288.dp).height(396.dp),
                                )

                                // Clipboard tab preview
                                TrayPopoverCardContent(
                                    activeTab = 1,
                                    onActiveTabChange = {},
                                    isRecording = false,
                                    recordingSeconds = 0,
                                    isLockedHidden = false,
                                    settingsSnapshot = snapshot,
                                    allEntries = demoEntries,
                                    searchEntries = { _, l -> l },
                                    imageFileOf = { e -> if (e.imageFileName != null) thumbFile else null },
                                    onDismiss = {},
                                    onOpenMainWindow = {},
                                    onOpenSettings = {},
                                    onQuitApp = {},
                                    onSelectDestination = {},
                                    onTriggerAction = {},
                                    onTriggerOcr = {},
                                    onStopRecording = {},
                                    onCopyClipboard = { _, _ -> },
                                    onInsertClipboardAtCursor = { _, _ -> },
                                    onToggleClipboardPaused = {},
                                    onTogglePin = {},
                                    onDeleteEntry = {},
                                    onClearUnpinned = {},
                                    initialDestMenuOpen = false,
                                    autoFocusClipboardSearch = false,
                                    modifier = Modifier.width(288.dp).height(400.dp),
                                )
                            }
                        }
                    }
                }.use { scene ->
                    scene.stepFrames(24, 24L)
                    savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
                }
            }

            captureTrayVariant("guide-tray-capture.png", ThemeMode.Light, DarkBackground.Graphite)
            captureTrayVariant("guide-tray-capture-dark.png", ThemeMode.Dark, DarkBackground.Ink)

            // 2. Clipboard History floating palette (⌃⇧V)
            suspend fun capturePaletteVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                val isDark = themeMode == ThemeMode.Dark
                val backdropBg = if (isDark) Color(0xFF0E131B) else Color(0xFFECEAE3)
                TestScene(width = 1520, height = 880, density = 2f) {
                    NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(backdropBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            val cardShape = RoundedCornerShape(14.dp)
                            Column(
                                modifier = Modifier
                                    .width(560.dp)
                                    .height(348.dp)
                                    .shadow(18.dp, cardShape)
                                    .clip(cardShape)
                                    .background(Notee.colors.cardBg)
                                    .border(1.dp, Notee.colors.borderSoft, cardShape)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ClipboardHistoryListContent(
                                    entries = demoEntries,
                                    query = "",
                                    onQueryChange = {},
                                    selectedIndex = 0,
                                    onSelectIndex = {},
                                    isPaused = false,
                                    linkedNoteTitle = "Daily Clips",
                                    imageFileOf = { e -> if (e.imageFileName != null) thumbFile else null },
                                    onCopyEntry = { _, _ -> },
                                    onInsertAtCursor = { _, _ -> },
                                    onTogglePin = {},
                                    onDeleteEntry = {},
                                    onTogglePaused = {},
                                    onClearUnpinned = {},
                                    autoFocusSearch = false,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Return: paste · Shift+Return: plain text · Cmd+Return: Noteelus",
                                        style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                                    )
                                    Text(
                                        text = "Cmd+P: pin · Esc",
                                        style = EditorStyle().copy(fontSize = 10.sp, color = Notee.colors.textFaded),
                                    )
                                }
                            }
                        }
                    }
                }.use { scene ->
                    scene.stepFrames(24, 24L)
                    savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
                }
            }

            capturePaletteVariant("guide-clipboard-palette.png", ThemeMode.Light, DarkBackground.Graphite)
            capturePaletteVariant("guide-clipboard-palette-dark.png", ThemeMode.Dark, DarkBackground.Ink)

            // 3. Webclip Visual Card (Arc Easel) + Bookmark inside a live Noteelus note
            val webclipNote = """
                # Weekend Inspiration

                Saved directly from the browser via **Webclip** without any extension.

                :::webclip[Pasteis de Belem · Local Bakery Guide]{url="https://lisbonfood.example/belem" mode="bookmark" domain="lisbonfood.example" excerpt="Open daily from 08:00 to 21:00 with fresh custard tarts every 20 minutes."}
                :::

                :::webclip[Alfama Miradouro Sunset View]{url="https://visitlisboa.example/miradouros" mode="easel" crop="0,0.22,1,0.52" vw=1280 vh=800 sy=0 updated="2026-12-11T09:15:00Z" domain="visitlisboa.example"}
                ![Alfama Miradouro Sunset View](lisbon-sunset.png)
                :::
            """.trimIndent()

            suspend fun captureWebclipVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
                val photosDir = stageDemoPhotos(app)
                try {
                    app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                    val repo = app.noteRepository
                    val s1 = repo.ensureDefaultSpace("Personal").id
                    val container = repo.createContainer("Life", ContainerColor.Coral)
                    val noteId = repo.createNote(NotePlace.Container(container), "Weekend Inspiration", webclipNote, "guide-webclip-$outName", isFavorite = true)
                    repo.setNoteIcon(noteId, NoteIcon.Bookmark.wireValue, null)

                    app.userPreferencesRepository.setActiveSpaceId(s1)
                    app.userPreferencesRepository.setLastOpenNoteId(noteId)
                    repo.noteEditorSession.openNote(noteId)
                    app.settle()

                    TestScene(width = 2160, height = 1480, density = 2f) {
                        App(AppConfiguration(1080.dp, 740.dp))
                    }.use { scene ->
                        app.waitUntil("$outName renders", 15_000) {
                            scene.clockMillis += 16
                            scene.renderFrame()
                            scene.texts.any { "Alfama Miradouro Sunset View" in it.first }
                        }
                        app.ui {
                            app.noteeManager.setExplorerOpen(false)
                            app.noteeManager.setFirstScreenToFold(true)
                        }
                        scene.stepFrames(40, 24L)
                        app.settle()
                        scene.stepFrames(15, 24L)

                        val framed = frameFlushMacWindow(
                            decodePng(scene.pngAtTheClock()),
                            isDark = themeMode == ThemeMode.Dark,
                            title = "Noteelus · Web Clips",
                        )
                        savePng(framed, File(outRoot, outName))
                    }
                } finally {
                    app.close()
                    photosDir.deleteRecursively()
                }
            }

            captureWebclipVariant("guide-webclip-easel.png", ThemeMode.Light, DarkBackground.Graphite)
            captureWebclipVariant("guide-webclip-easel-dark.png", ThemeMode.Dark, DarkBackground.Ink)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun captureTravelMapPhotos() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        val showcaseFilesDir = File(repoRoot, "composeApp/src/desktopTest/resources/showcase")
        val alpinePhoto = File(showcaseFilesDir, "alpine-lake.jpg").absolutePath
        val lisbonPhoto = File(demoFilesDir, "lisbonne.png").absolutePath
        val tramPhoto = File(demoFilesDir, "tram.png").absolutePath

        val stops = listOf(
            NoteeMapStop(
                name = "Paris",
                lat = 48.8566,
                lon = 2.3522,
                iso = "FR",
                date = "2026-06-02",
                transport = NoteeMapTransport.Land,
                note = "Morning TGV from Gare de Lyon heading toward the Alps.",
                bodyLineIndex = 0,
            ),
            NoteeMapStop(
                name = "Zurich",
                lat = 47.3769,
                lon = 8.5417,
                iso = "CH",
                date = "2026-06-04",
                transport = NoteeMapTransport.Land,
                note = "Afternoon walk along the lake after crossing the border.",
                bodyLineIndex = 1,
            ),
            NoteeMapStop(
                name = "Lisbon",
                lat = 38.7223,
                lon = -9.1393,
                iso = "PT",
                date = "2026-06-07",
                transport = NoteeMapTransport.Flight,
                note = "Golden hour over the Tagus and Tram 28 through Alfama.",
                bodyLineIndex = 2,
            ),
        )
        val stats = computeNoteeMapStats(stops)
        val stepUis = listOf(
            NoteeMapStepUiState(stops[0], stats.cumulativeKm[0], stats.legKm[0], emptyList()),
            NoteeMapStepUiState(
                stops[1],
                stats.cumulativeKm[1],
                stats.legKm[1],
                listOf(NoteeMapPhotoUiState(alt = "Alpine lake promenade", dest = "alpine-lake.jpg", path = alpinePhoto, viewerIndex = 0)),
            ),
            NoteeMapStepUiState(
                stops[2],
                stats.cumulativeKm[2],
                stats.legKm[2],
                listOf(
                    NoteeMapPhotoUiState(alt = "Tagus sunset", dest = "lisbonne.png", path = lisbonPhoto, viewerIndex = 1),
                    NoteeMapPhotoUiState(alt = "Tram 28", dest = "tram.png", path = tramPhoto, viewerIndex = 2),
                ),
            ),
        )

        fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val isDark = themeMode == ThemeMode.Dark
            val pictureLoads = MutableStateFlow(0)
            TestScene(width = 1520, height = 1600, density = 2f) {
                NoteeTheme(
                    themeMode = themeMode,
                    darkBackground = darkBg,
                    accent = AccentColor.Coral,
                ) {
                    CompositionLocalProvider(LocalPictureLoads provides pictureLoads) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Notee.colors.cardBg)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            NoteeMap(
                                uiState = NoteeMapUiState(
                                    itemKey = "guide-map-photos-$isDark",
                                    title = "Europe Rail & Coast 2026",
                                    kind = "2d",
                                    height = 300,
                                    style = NoteeMapStyle.Dots,
                                    accentColor = Color(0xFFFF8169),
                                    unit = NoteeMapUnit.Km,
                                    showTimeline = true,
                                    timelineMode = NoteeMapTimelineMode.Full,
                                    showRoute = true,
                                    showVisited = true,
                                    showGraticule = true,
                                    showShadow = true,
                                    savedView = NoteeMapView(lat = 44.2f, lon = 0.5f, zoom = 3.1f),
                                    steps = stepUis,
                                    stats = stats,
                                ),
                            )
                        }
                    }
                }
            }.use { scene ->
                scene.stepFrames(15, 24L)
                val deadline = System.currentTimeMillis() + 10_000L
                var iterations = 0
                while (System.currentTimeMillis() < deadline && (iterations < 15 || pictureLoads.value > 0)) {
                    Thread.sleep(40)
                    scene.clockMillis += 24
                    scene.renderFrame()
                    iterations++
                }
                scene.stepFrames(15, 24L)
                savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
            }
        }

        captureVariant("guide-map-2d-photos.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-map-2d-photos-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureAgendaBoard() {
        if (!shouldRun()) return

        val mon = AgendaDate(2026, 12, 7)
        val tue = AgendaDate(2026, 12, 8)
        val wed = AgendaDate(2026, 12, 9)
        val thu = AgendaDate(2026, 12, 10)
        val fri = AgendaDate(2026, 12, 11)
        val sat = AgendaDate(2026, 12, 12)
        val sun = AgendaDate(2026, 12, 13)
        val nowMs = thu.toLocalEpochMillis(10, 45)

        val templates = listOf(
            AgendaMagnetTemplateEntity("tpl-sport", 1L, "Workout", "run", ContainerColor.Green.name, 0),
            AgendaMagnetTemplateEntity("tpl-shop", 1L, "Groceries", "shopping_cart", ContainerColor.Gold.name, 1),
            AgendaMagnetTemplateEntity("tpl-remote", 1L, "Remote", "home", ContainerColor.Blue.name, 2),
            AgendaMagnetTemplateEntity("tpl-doctor", 1L, "Doctor", "stethoscope", ContainerColor.Coral.name, 3),
            AgendaMagnetTemplateEntity("tpl-laundry", 1L, "Laundry", "laundry", ContainerColor.Violet.name, 4),
            AgendaMagnetTemplateEntity("tpl-dinner", 1L, "Dinner", "utensils", ContainerColor.Coral.name, 5),
            AgendaMagnetTemplateEntity("tpl-focus", 1L, "Focus", "target", ContainerColor.Blue.name, 6),
        )
        val byUuid = templates.associateBy { it.uuid }
        fun mag(id: String, tplId: String, d: AgendaDate, done: Boolean = false, detail: String = "", repeat: Int = 1) =
            AgendaMagnetInstanceView(
                instance = AgendaMagnetInstanceEntity(id, 1L, tplId, d.toIso(), detail = detail, done = done, recurrenceMask = repeat),
                template = byUuid[tplId],
            )
        fun ev(
            id: String,
            title: String,
            d: AgendaDate,
            startH: Int,
            startM: Int,
            endH: Int,
            endM: Int,
            colorHex: String,
            allDay: Boolean = false,
            linkedTitle: String? = null,
        ) = AgendaCalendarEventView(
            event = AgendaCalendarEventCacheEntity(
                accountEmail = "alex@gmail.com",
                calendarId = "primary",
                eventId = id,
                spaceId = 1L,
                title = title,
                startEpochMs = d.toLocalEpochMillis(startH, startM),
                endEpochMs = d.toLocalEpochMillis(endH, endM),
                allDay = allDay,
                colorHex = colorHex,
            ),
            linkedNoteId = if (linkedTitle != null) 42L else null,
            linkedNoteTitle = linkedTitle,
        )

            val lisbonSubtasks = listOf(
                AgendaSubtask(id = "s1", title = "Book Alfama transfer", done = true),
                AgendaSubtask(id = "s2", title = "Print boarding passes", done = false, dueDateIso = thu.toIso()),
                AgendaSubtask(id = "s3", title = "Pack rain jacket", done = false),
            )
            val scheduledPassSubtask = AgendaScheduledSubtaskView(
                parentTaskUuid = "bt1",
                parentTaskTitle = "Prepare Lisbon trip",
                parentTaskPriority = true,
                parentTaskBoardStatus = AgendaBoardStatus.TODO.wire,
                subtaskView = AgendaSubtaskView(
                    subtask = lisbonSubtasks[1],
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            )

            val snapshot = AgendaWeekSnapshot(
            weekStart = mon,
            weekIso = mon.isoWeekKey(),
            templates = templates,
            magnetInstancesByDay = mapOf(
                mon.toIso() to listOf(
                    mag("m1", "tpl-remote", mon, done = true),
                    mag("m2", "tpl-sport", mon, done = true, detail = "5 km loop"),
                ),
                tue.toIso() to listOf(
                    mag("m3", "tpl-focus", tue, done = true),
                ),
                wed.toIso() to listOf(
                    mag("m4", "tpl-shop", wed, detail = "Market list"),
                ),
                thu.toIso() to listOf(
                    mag("m5", "tpl-remote", thu),
                    mag("m6", "tpl-dinner", thu, repeat = 0, detail = "Brasserie 20:00"),
                ),
                fri.toIso() to listOf(
                    mag("m7", "tpl-sport", fri),
                ),
                sat.toIso() to listOf(
                    mag("m8", "tpl-laundry", sat),
                ),
            ),
            dayTasksByDay = mapOf(
                mon.toIso() to listOf(
                    AgendaTaskView(
                        AgendaTaskEntity(
                            "t1",
                            1L,
                            dateIso = mon.toIso(),
                            title = "Send slides",
                            done = true,
                            boardStatus = AgendaBoardStatus.DONE.wire,
                        ),
                        null,
                        null,
                    ),
                ),
                thu.toIso() to listOf(
                    AgendaTaskView(
                        AgendaTaskEntity(
                            "t2",
                            1L,
                            dateIso = thu.toIso(),
                            title = "Pick up dry cleaning",
                            priority = true,
                            boardStatus = AgendaBoardStatus.TODO.wire,
                        ),
                        null,
                        null,
                    ),
                ),
                fri.toIso() to listOf(
                    AgendaTaskView(
                        AgendaTaskEntity(
                            "t3",
                            1L,
                            dateIso = fri.toIso(),
                            title = "Check-in flight",
                            boardStatus = AgendaBoardStatus.TODO.wire,
                        ),
                        42L,
                        "Lisbon Weekend",
                    ),
                ),
            ),
            daySubtasksByDay = mapOf(
                thu.toIso() to listOf(scheduledPassSubtask),
            ),
            boardTodoTasks = listOf(
                AgendaTaskView(
                    task = AgendaTaskEntity(
                        uuid = "bt1",
                        spaceId = 1L,
                        title = "Prepare Lisbon trip",
                        priority = true,
                        linkedNoteUuid = "note-lisbon",
                        boardStatus = AgendaBoardStatus.TODO.wire,
                        dueDateIso = fri.toIso(),
                        subtasksJson = AgendaSubtaskCodec.encode(lisbonSubtasks),
                    ),
                    linkedNoteId = 42L,
                    linkedNoteTitle = "Lisbon Weekend",
                    linkedNoteIcon = "compass",
                ),
                AgendaTaskView(
                    task = AgendaTaskEntity(
                        uuid = "bt2",
                        spaceId = 1L,
                        title = "Book train tickets for holidays",
                        boardStatus = AgendaBoardStatus.TODO.wire,
                        dueDateIso = sat.toIso(),
                    ),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            ),
            boardWaitingTasks = listOf(
                AgendaTaskView(
                    task = AgendaTaskEntity(
                        uuid = "bt3",
                        spaceId = 1L,
                        title = "Reply from hotel on late check-in",
                        boardStatus = AgendaBoardStatus.WAITING.wire,
                    ),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            ),
            boardDoneTasks = listOf(
                AgendaTaskView(
                    task = AgendaTaskEntity(
                        uuid = "bt4",
                        spaceId = 1L,
                        title = "Renew transit pass",
                        done = true,
                        boardStatus = AgendaBoardStatus.DONE.wire,
                    ),
                    linkedNoteId = null,
                    linkedNoteTitle = null,
                ),
            ),
            weeklyTasks = listOf(
                AgendaTaskView(AgendaTaskEntity("wt1", 1L, weekIso = mon.isoWeekKey(), title = "Renew transit pass", done = true), null, null),
                AgendaTaskView(AgendaTaskEntity("wt2", 1L, weekIso = mon.isoWeekKey(), title = "Book train tickets for holidays", priority = true), null, null),
                AgendaTaskView(AgendaTaskEntity("wt3", 1L, weekIso = mon.isoWeekKey(), title = "Clean up Downloads folder"), null, null),
            ),
            rolloverOpenTasks = emptyList(),
            rolloverDismissed = true,
            weeklyGoal = "Finish Q4 roadmap & prepare Lisbon trip",
            pinnedNotes = listOf(
                AgendaPinnedNoteView(AgendaPinnedNoteEntity("pn1", 1L, "note-groceries"), 10L, "Weekly Groceries", false, noteIcon = "shopping_cart"),
                AgendaPinnedNoteView(AgendaPinnedNoteEntity("pn2", 1L, "note-lisbon"), 42L, "Lisbon Weekend", false, noteIcon = "compass"),
            ),
            dayNotesByDay = mapOf(
                tue.toIso() to listOf(
                    AgendaPinnedNoteView(AgendaPinnedNoteEntity("dn1", 1L, "note-review", dateIso = tue.toIso()), 11L, "Project Notes", false, noteIcon = "sparkles"),
                ),
                thu.toIso() to listOf(
                    AgendaPinnedNoteView(AgendaPinnedNoteEntity("dn2", 1L, "note-pack", dateIso = thu.toIso()), 12L, "Packing List", false, noteIcon = "briefcase"),
                ),
            ),
            eventsByDay = mapOf(
                mon.toIso() to listOf(
                    ev("e1", "Design sync", mon, 10, 0, 11, 0, "#5A90CC"),
                    ev("e2", "Guitar lesson", mon, 18, 0, 19, 0, "#A594F0"),
                ),
                tue.toIso() to listOf(
                    ev("e3", "Dentist checkup", tue, 9, 0, 10, 0, "#FF8169"),
                    ev("e4", "Roadmap workshop", tue, 14, 0, 16, 0, "#5A90CC"),
                ),
                wed.toIso() to listOf(
                    ev("e5", "Product sprint review", wed, 11, 0, 12, 30, "#46A758"),
                ),
                thu.toIso() to listOf(
                    ev("e6", "Coffee with Sam", thu, 9, 30, 10, 15, "#E09132"),
                    ev("e7", "Architecture review", thu, 14, 30, 16, 0, "#5A90CC", linkedTitle = "Lisbon Weekend"),
                    ev("e8", "Dinner downtown", thu, 20, 0, 22, 0, "#FF8169"),
                ),
                fri.toIso() to listOf(
                    ev("e9", "Winter market", fri, 0, 0, 23, 59, "#A594F0", allDay = true),
                    ev("e10", "Team lunch", fri, 12, 30, 14, 0, "#46A758"),
                ),
                sat.toIso() to listOf(
                    ev("e11", "Weekend trip", sat, 9, 0, 12, 0, "#E09132", linkedTitle = "Lisbon Weekend"),
                ),
                sun.toIso() to emptyList(),
            ),
        )

        val callbacks = AgendaUiCallbacks(
            onClose = {},
            onShiftWeek = {},
            onResetToday = {},
            onSelectDay = {},
            onSetDesktopViewMode = {},
            onToggleStripOpen = {},
            onSyncCalendar = {},
            onOpenCalendarSettings = {},
            onOpenNewEvent = {},
            onEditEvent = {},
            onOpenAddDayTask = {},
            onOpenAddWeeklyTask = {},
            onToggleTaskDone = {},
            onToggleTaskPriority = {},
            onLinkNoteToTask = {},
            onUnlinkNoteFromTask = {},
            onDeleteTask = {},
            onPlaceMagnet = { _, _ -> },
            onToggleMagnetDone = {},
            onEditMagnetDetail = {},
            onToggleMagnetRepeat = {},
            onPromoteMagnetToEvent = {},
            onDeleteMagnetInstance = {},
            onOpenMagnetManager = {},
            onEditWeeklyGoal = {},
            onRolloverPreviousWeek = {},
            onDismissRollover = {},
            onOpenPinNotePicker = {},
            onUnpinNote = {},
            onOpenNote = {},
        )

        fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            TestScene(width = 2240, height = 1480, density = 2f) {
                NoteeTheme(
                    themeMode = themeMode,
                    darkBackground = darkBg,
                    accent = AccentColor.Coral,
                ) {
                    AgendaDesktopContent(
                        snapshot = snapshot,
                        today = thu,
                        selectedDateIso = thu.toIso(),
                        viewMode = AgendaDesktopViewMode.Columns,
                        stripOpen = true,
                        spaces = emptyList(),
                        activeSpace = null,
                        defaultAccent = AccentColor.Coral,
                        syncStatus = AgendaCalendarSyncStatus.Idle,
                        isCalendarConnected = true,
                        callbacks = callbacks,
                        nowMillis = nowMs,
                    )
                }
            }.use { scene ->
                scene.stepFrames(15, 24L)
                savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
            }
        }

        captureVariant("guide-agenda.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-agenda-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureMcpServerGuide() {
        if (!shouldRun()) return
        val prevLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
        try {
            val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
            val snapshot = DesktopMcpSettingsSnapshot(
                isAvailable = true,
                enabled = true,
                runState = McpServerRunState.LISTENING,
                writeEnabled = true,
                clipboardEnabled = false,
                showWriteToast = true,
                endpointUrl = "http://127.0.0.1:41731/mcp",
                activePort = 41731,
                maskedToken = "8f4a9c••••••d21e",
                spaces = listOf(
                    McpSpaceChoice(1L, "s-personal", "Personal", allowed = true),
                    McpSpaceChoice(2L, "s-work", "Work", allowed = true),
                    McpSpaceChoice(3L, "s-travel", "Travel", allowed = true),
                ),
                allSpacesAllowed = true,
                clients = listOf(
                    McpClientInstallStatus(McpClientApp.CLAUDE_DESKTOP, detected = true, installed = true),
                    McpClientInstallStatus(McpClientApp.CURSOR, detected = true, installed = false),
                    McpClientInstallStatus(McpClientApp.CLAUDE_CODE, detected = true, installed = true, needsUpdate = true),
                    McpClientInstallStatus(McpClientApp.ANTIGRAVITY, detected = true, installed = true),
                    McpClientInstallStatus(McpClientApp.GEMINI_CLI, detected = true, installed = false),
                ),
                recentActivity = listOf(
                    McpActivityEntry("a1", now - 12_000L, "append_table_row", "Added table row in \"Lisbon Budget\"", isWrite = true, success = true, noteId = 1L, noteTitle = "Lisbon Budget"),
                    McpActivityEntry("a2", now - 75_000L, "read_note", "Read \"Q4 Product Plan\"", isWrite = false, success = true, noteId = 2L, noteTitle = "Q4 Product Plan"),
                    McpActivityEntry("a4", now - 600_000L, "move_note", "Refused (encrypted border)", isWrite = true, success = false, errorMessage = "ENCRYPTED_BORDER"),
                ),
            )
            val toast = McpToastNotification(
                id = 1L,
                summary = "Added table row in \"Lisbon Budget\"",
                noteId = 1L,
                noteTitle = "Lisbon Budget",
            )

            fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                val isDark = themeMode == ThemeMode.Dark
                val backdropBg = if (isDark) Color(0xFF0E131B) else Color(0xFFECEAE3)
                TestScene(width = 1880, height = 1340, density = 2f) {
                    NoteeTheme(
                        themeMode = themeMode,
                        darkBackground = darkBg,
                        accent = AccentColor.Coral,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(backdropBg)
                                .padding(horizontal = 28.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Settings  /  AI Connector (MCP)",
                                    style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.text,
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Notee.colors.menuBg)
                                        .border(0.5.dp, Notee.colors.menuBorder, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "Local loopback only (127.0.0.1)",
                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            color = Notee.colors.textMuted,
                                        ),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                ) {
                                    McpControlsCard(state = snapshot)
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        McpToastCard(
                                            toast = toast,
                                            onOpenNote = {},
                                            onDismiss = {},
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .captureWindowShadow(
                                                    cornerRadius = 12.dp,
                                                    isDark = Notee.colors.isDark,
                                                    ambientSigma = 7.dp,
                                                    ambientOffsetY = 4.dp,
                                                    contactSigma = 2.5.dp,
                                                    contactOffsetY = 1.5.dp,
                                                ),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    McpClientsCard(
                                        state = snapshot,
                                        feedbackMessage = "Antigravity configured",
                                    )
                                    McpActivityCard(state = snapshot)
                                }
                            }
                        }
                    }
                }.use { scene ->
                    scene.stepFrames(15, 24L)
                    savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
                }
            }

            captureVariant("guide-mcp-server.png", ThemeMode.Light, DarkBackground.Graphite)
            captureVariant("guide-mcp-server-dark.png", ThemeMode.Dark, DarkBackground.Ink)
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun captureSemanticSearchGuide() {
        if (!shouldRun()) return
        val prevLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
        val demoSnapshot = SemanticSettingsSnapshot(
            isDesktopEngineSupported = true,
            enabled = true,
            visionEnabled = true,
            audioEnabled = false,
            driveSyncEnabled = true,
            installedVersion = "2026-10-06-q4",
            textPack = SemanticPackState.Installed("2026-10-06-q4", 206L * 1024L * 1024L),
            visionPack = SemanticPackState.Installed("2026-10-06-q4", 109L * 1024L * 1024L),
            audioPack = SemanticPackState.NotInstalled,
            isEngineWarm = false,
            indexedNoteVectors = 142,
            indexedFileVectors = 38,
            indexedSealedVectors = 12,
        )
        val mockService = object : SemanticSearchService {
            private val flow = kotlinx.coroutines.flow.MutableStateFlow(demoSnapshot)
            override val settingsFlow: kotlinx.coroutines.flow.StateFlow<SemanticSettingsSnapshot> = flow
        }
        val noopController = object : SemanticController {
            override fun setEnabled(enabled: Boolean) {}
            override fun setVisionEnabled(enabled: Boolean) {}
            override fun setAudioEnabled(enabled: Boolean) {}
            override fun setDriveSyncEnabled(enabled: Boolean) {}
            override fun setShowSimilarNotes(show: Boolean) {}
            override fun downloadPack(pack: SemanticPackKind) {}
            override fun cancelDownload(pack: SemanticPackKind) {}
            override fun removePack(pack: SemanticPackKind) {}
            override fun checkForModelUpdates() {}
            override fun updateModelNow() {}
            override fun dismissModelUpdate() {}
            override fun reindexNow() {}
        }
        SemanticSearchBridge.attach(mockService, noopController)
        try {
            fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                val isDark = themeMode == ThemeMode.Dark
                val backdropBg = if (isDark) Color(0xFF0E131B) else Color(0xFFECEAE3)
                TestScene(width = 1960, height = 1620, density = 2f) {
                    NoteeTheme(
                        themeMode = themeMode,
                        darkBackground = darkBg,
                        accent = AccentColor.Coral,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(backdropBg)
                                .padding(horizontal = 28.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Settings  /  Semantic search",
                                    style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Notee.colors.text,
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Notee.colors.menuBg)
                                        .border(0.5.dp, Notee.colors.menuBorder, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "100% local (EmbeddingGemma 2 Q4)",
                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            color = Notee.colors.textMuted,
                                        ),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1.12f)) {
                                    SemanticSettingsSection(showHeader = false)
                                }
                                Column(
                                    modifier = Modifier.weight(0.88f),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    val cardShape = RoundedCornerShape(12.dp)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(Notee.colors.cardBg)
                                            .border(1.dp, Notee.colors.cardBorder, cardShape)
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "Hybrid Quick Search",
                                                style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Notee.colors.text,
                                                ),
                                            )
                                            Text(
                                                text = "Cmd+P / Ctrl+P",
                                                style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                    fontSize = 10.5.sp,
                                                    color = Notee.colors.textMuted,
                                                ),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.insetBg)
                                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                        ) {
                                            Text(
                                                text = "mountain cabin lake view",
                                                style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                    fontSize = 12.5.sp,
                                                    color = Notee.colors.text,
                                                ),
                                            )
                                        }
                                        val demoRows = listOf(
                                            Triple("Dolomites Refuge Checklist", "Travel / Alps", "Semantic"),
                                            Triple("sunrise-lakeside.jpg", "Attached in \"Summer Trip\"", "Visual"),
                                            Triple("Aosta Valley Trail Notes", "Personal / Hiking", "Semantic"),
                                        )
                                        for ((title, subtitle, badge) in demoRows) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Notee.colors.insetBg)
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text(
                                                        text = title,
                                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = Notee.colors.text,
                                                        ),
                                                    )
                                                    Text(
                                                        text = subtitle,
                                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                            fontSize = 10.5.sp,
                                                            color = Notee.colors.textMuted,
                                                        ),
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Notee.colors.accent.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        text = badge,
                                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = Notee.colors.accent,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(Notee.colors.cardBg)
                                            .border(1.dp, Notee.colors.cardBorder, cardShape)
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = NotesMapEntrySign,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = Notee.colors.accent,
                                                )
                                                Text(
                                                    text = "Notes Map",
                                                    style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Notee.colors.text,
                                                    ),
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "142 / 150 indexed",
                                                    style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Notee.colors.accent,
                                                    ),
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val clusterBadges = listOf(
                                                "Travel · Lisbon" to Notee.colors.accent,
                                                "Work · ONNX" to Color(0xFF4A90E2),
                                                "Recipes" to Color(0xFF34A853),
                                            )
                                            for ((label, tint) in clusterBadges) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(tint.copy(alpha = if (Notee.colors.isDark) 0.16f else 0.11f))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = tint,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "Interactive 2D constellation from the side rail (Cmd+Shift+G / Ctrl+Shift+G), synced via Drive to phone.",
                                            style = com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle().copy(
                                                fontSize = 11.sp,
                                                color = Notee.colors.textMuted,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }.use { scene ->
                    scene.stepFrames(15, 24L)
                    savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
                }
            }

            captureVariant("guide-semantic-search.png", ThemeMode.Light, DarkBackground.Graphite)
            captureVariant("guide-semantic-search-dark.png", ThemeMode.Dark, DarkBackground.Ink)
        } finally {
            SemanticSearchBridge.detach(mockService)
            java.util.Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun captureNotesMapGuide() {
        if (!shouldRun()) return
        val prevLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
        fun spectrum64(seed: Int): List<Float> = List(64) { i ->
            val raw = kotlin.math.sin((i + 1) * (seed * 0.37 + 1.13)) +
                0.6 * kotlin.math.cos((i + 3) * (seed * 0.71 + 0.41)) -
                0.35 * kotlin.math.sin((i + 5) * 2.17)
            (raw / 1.95).toFloat().coerceIn(-1f, 1f)
        }
        val nodes = listOf(
            NotesMapNode("n1", NotesMapNodeKind.NOTE, 1L, "u1", "ONNX Architecture", "cpu", 1L, "Work", AccentColor.Blue, ContainerColor.Blue, "Projects / AI", "EmbeddingGemma 2 Q4 pipeline in 256 quantized int8 dimensions.", true, false, true, 4, 2, 3, -0.52f, -0.34f, spectrum64(1), listOf(NotesMapChunkInfo(3, "EmbeddingGemma 2 ONNX Runtime Q4 + Matryoshka 256D", SemanticModality.TEXT)), listOf("onnx", "embedding", "vectors", "runtime")),
            NotesMapNode("n2", NotesMapNodeKind.NOTE, 2L, "u2", "Drive Vector Sync", "cloud", 1L, "Work", AccentColor.Blue, ContainerColor.Blue, "Projects / AI", "Compact differential index synced to phone without local compute.", true, false, false, 3, 1, 2, -0.72f, -0.14f, spectrum64(2), emptyList(), listOf("drive", "android", "vectors")),
            NotesMapNode("n3", NotesMapNodeKind.NOTE, 3L, "u3", "Vault Encryption Notes", "lock", 1L, "Work", AccentColor.Blue, ContainerColor.Violet, "Vault / Security", "AES-GCM sealed vectors unlocked strictly in memory.", true, true, false, 2, 1, 2, -0.30f, -0.44f, spectrum64(3), emptyList(), listOf("aes-gcm", "vault", "cipher")),
            NotesMapNode("n4", NotesMapNodeKind.NOTE, 4L, "u4", "CPU Latency Benchmark", "chart", 1L, "Work", AccentColor.Blue, ContainerColor.Blue, "Projects / AI", "Sub-50 ms inference per query on desktop.", true, false, false, 2, 0, 2, -0.58f, -0.58f, spectrum64(4), emptyList(), listOf("benchmark", "latency", "cpu")),
            NotesMapNode(
                id = "n5",
                kind = NotesMapNodeKind.NOTE,
                noteId = 5L,
                noteUuid = "u5",
                title = "Lisbon Getaway",
                icon = "plane",
                spaceId = 2L,
                spaceName = "Personal",
                spaceAccentColor = AccentColor.Coral,
                containerColor = ContainerColor.Coral,
                pathLabel = "Travel / Europe",
                snippet = "Tram 28, Alfama at sunset, and warm pasteis de nata.",
                isIndexed = true,
                isEncryptedUnlocked = false,
                isFavorite = true,
                chunkCount = 4,
                explicitLinkCount = 2,
                semanticNeighborCount = 4,
                x = 0.44f,
                y = -0.18f,
                vectorFingerprint = spectrum64(5),
                chunks = listOf(
                    NotesMapChunkInfo(1, "Lisbon itinerary: arrive in Baixa, ride Tram 28 up to Alfama.", SemanticModality.TEXT),
                    NotesMapChunkInfo(14, "Sunset viewpoint at Santa Luzia and Belem waterfront.", SemanticModality.TEXT),
                    NotesMapChunkInfo(28, "Stops: Pasteis de Belem, A Brasileira cafe, evening fado.", SemanticModality.TEXT),
                    NotesMapChunkInfo(41, "Round-trip Porto coastal train tickets booked.", SemanticModality.TEXT),
                ),
                concepts = listOf("lisbon", "alfama", "tram", "portugal", "belem"),
            ),
            NotesMapNode("n6", NotesMapNodeKind.NOTE, 6L, "u6", "Alfama Hotels & Cafes", "coffee", 2L, "Personal", AccentColor.Coral, ContainerColor.Coral, "Travel / Europe", "Quiet miradouros and small boutique stays.", true, false, false, 2, 1, 2, 0.64f, -0.42f, spectrum64(6), emptyList(), listOf("alfama", "cafes", "hotels")),
            NotesMapNode("n7", NotesMapNodeKind.NOTE, 7L, "u7", "Porto October Notebook", "compass", 2L, "Personal", AccentColor.Coral, ContainerColor.Gold, "Travel / Europe", "Lello bookshop, Dom Luis bridge, and Douro valley.", true, false, false, 3, 1, 2, 0.72f, 0.04f, spectrum64(7), emptyList(), listOf("porto", "douro", "portugal")),
            NotesMapNode("n13", NotesMapNodeKind.NOTE, 13L, "u13", "Coastal Train Route", "train", 2L, "Personal", AccentColor.Coral, ContainerColor.Coral, "Travel / Europe", "Lisbon -> Sintra -> Cascais day transfers.", true, false, false, 2, 0, 2, 0.24f, 0.02f, spectrum64(13), emptyList(), listOf("train", "sintra", "lisbon")),
            NotesMapNode("f1", NotesMapNodeKind.IMAGE, 5L, "u5", "sunset-tagus.jpg", null, 2L, "Personal", AccentColor.Coral, ContainerColor.Coral, "Travel / Europe · Lisbon Getaway", "Golden light over the Tagus from Santa Luzia.", true, false, false, 1, 0, 1, 0.30f, -0.38f, spectrum64(15)),
            NotesMapNode("n8", NotesMapNodeKind.NOTE, 8L, "u8", "Caramelized Apple Tart", "recipe", 3L, "Home", AccentColor.Green, ContainerColor.Green, "Kitchen / Desserts", "Crisp pastry, Golden apples, and cinnamon.", true, false, false, 2, 1, 2, 0.06f, 0.50f, spectrum64(8), emptyList(), listOf("apples", "tart", "cinnamon")),
            NotesMapNode("n9", NotesMapNodeKind.NOTE, 9L, "u9", "Brittany Crepes", "utensils", 3L, "Home", AccentColor.Green, ContainerColor.Green, "Kitchen / Desserts", "1h batter rest and salted butter.", true, false, false, 2, 1, 2, -0.16f, 0.62f, spectrum64(9), emptyList(), listOf("crepes", "butter", "batter")),
            NotesMapNode("n10", NotesMapNodeKind.NOTE, 10L, "u10", "Saturday Dinner Menu", "book", 3L, "Home", AccentColor.Green, ContainerColor.Green, "Kitchen / Meals", "Light starter + apple tart dessert.", true, false, false, 1, 1, 2, 0.28f, 0.64f, spectrum64(10), emptyList(), listOf("menu", "dinner", "dessert")),
            NotesMapNode("n11", NotesMapNodeKind.NOTE, 11L, "u11", "Quick Scratch Ideas", "pencil", 1L, "Work", AccentColor.Blue, null, "Inbox", "To sort later", false, false, false, 0, 1, 0, -0.82f, 0.42f),
            NotesMapNode("n12", NotesMapNodeKind.NOTE, 12L, "u12", "Hardware Shopping List", "shopping_cart", 3L, "Home", AccentColor.Green, null, "Workshop", "Screws and matte varnish", false, false, false, 0, 0, 0, 0.78f, 0.56f),
        )
        val edges = listOf(
            NotesMapEdge("n1", "n2", NotesMapEdgeKind.SEMANTIC, 0.84f),
            NotesMapEdge("n1", "n3", NotesMapEdgeKind.SEMANTIC, 0.78f),
            NotesMapEdge("n1", "n4", NotesMapEdgeKind.SEMANTIC, 0.76f),
            NotesMapEdge("n2", "n4", NotesMapEdgeKind.SEMANTIC, 0.69f),
            NotesMapEdge("n1", "n2", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n1", "n11", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n5", "n6", NotesMapEdgeKind.SEMANTIC, 0.86f),
            NotesMapEdge("n5", "n13", NotesMapEdgeKind.SEMANTIC, 0.79f),
            NotesMapEdge("n5", "n7", NotesMapEdgeKind.SEMANTIC, 0.72f),
            NotesMapEdge("n6", "n7", NotesMapEdgeKind.SEMANTIC, 0.66f),
            NotesMapEdge("n5", "n6", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n5", "n13", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
            NotesMapEdge("n5", "f1", NotesMapEdgeKind.ATTACHMENT, 1f),
            NotesMapEdge("n6", "f1", NotesMapEdgeKind.SEMANTIC, 0.64f),
            NotesMapEdge("n8", "n9", NotesMapEdgeKind.SEMANTIC, 0.81f),
            NotesMapEdge("n8", "n10", NotesMapEdgeKind.SEMANTIC, 0.73f),
            NotesMapEdge("n8", "n10", NotesMapEdgeKind.EXPLICIT_LINK, 1f),
        )
        val clusters = listOf(
            NotesMapCluster("c0", "ONNX · Architecture", listOf("n1", "n2", "n3", "n4"), -0.53f, -0.37f, 0.34f, AccentColor.Blue, ContainerColor.Blue),
            NotesMapCluster("c1", "Travel · Lisbon", listOf("n5", "n6", "n7", "n13", "f1"), 0.47f, -0.18f, 0.36f, AccentColor.Coral, ContainerColor.Coral),
            NotesMapCluster("c2", "Kitchen · Desserts", listOf("n8", "n9", "n10"), 0.06f, 0.59f, 0.29f, AccentColor.Green, ContainerColor.Green),
        )
        val graph = NotesMapGraph(
            nodes = nodes,
            edges = edges,
            coverage = NotesMapCoverage(
                totalAccessibleNotes = 13,
                indexedNotes = 11,
                unindexedNotes = 2,
                indexedVectorRows = 31,
                indexedMediaNodes = 1,
                indexedSealedNotes = 1,
                lockedContainerCount = 1,
                modelVersion = "2026-10-06-q4",
                explicitLinkCount = 4,
                semanticEdgeCount = 12,
            ),
            clusters = clusters,
        )
        val spaces = listOf(
            NotesMapSpaceOption(1L, "Work", AccentColor.Blue),
            NotesMapSpaceOption(2L, "Personal", AccentColor.Coral),
            NotesMapSpaceOption(3L, "Home", AccentColor.Green),
        )
        val snapshot = SemanticSettingsSnapshot(
            isDesktopEngineSupported = true,
            enabled = true,
            installedVersion = "2026-10-06-q4",
            textPack = SemanticPackState.Installed("2026-10-06-q4", 206L * 1024 * 1024),
            indexedNoteVectors = 30,
            indexedFileVectors = 1,
            indexedSealedVectors = 2,
        )
        val labels = NotesMapLabels(
            title = "Notes Map",
            searchHint = "Highlight a note…",
            clearSearchA11y = "Clear search",
            modeGlobal = "All",
            modeLocal = "Local",
            allSpaces = "All spaces",
            filtersButton = "Filters",
            closeA11y = "Close Notes Map",
            coverageBadge = { i, t -> "$i / $t indexed" },
            coverageIndexingProgress = { d, t -> "Indexing $d / $t…" },
            diagTitle = "Indexing status",
            diagIndexedNotes = { i, t -> "$i of $t accessible notes indexed" },
            diagVectorsRow = { c -> "Stored vectors: $c" },
            diagMediaRow = { c -> "Indexed media: $c" },
            diagSealedRow = { c -> "Unlocked vault notes: $c" },
            diagLockedNotice = { c -> "$c locked encrypted container(s) hidden" },
            diagModelRow = { v -> "EmbeddingGemma 2 · $v" },
            diagModelNone = "No active vector index",
            diagReindexAction = "Re-index",
            diagOpenSettingsAction = "Enable semantic search",
            diagMobileSyncHint = "Synced automatically from your computer via Google Drive.",
            filterSimilarityLabel = { p -> "Similarity threshold: $p%" },
            filterSemanticEdges = "Semantic connections",
            filterExplicitLinks = "Explicit ::note links",
            filterMediaNodes = "Indexed attachments",
            filterUnindexedNotes = "Unindexed notes (outer ring)",
            inspectorIndexedChip = { c -> "Indexed · $c block(s)" },
            inspectorUnindexedChip = "Not indexed yet",
            inspectorMediaChip = "Indexed media",
            inspectorLinksStat = { e, s -> "$e ::note · $s semantic" },
            inspectorConceptsTitle = "Key concepts",
            inspectorVectorLabel = "256D vector fingerprint",
            inspectorNeighborsTitle = "Closest notes",
            inspectorChunksTitle = { c -> "Vectorized blocks ($c)" },
            inspectorChunksMore = { c -> "+$c more" },
            inspectorShowAll = "Show all",
            inspectorOpenNote = "Open note",
            inspectorCenterLocal = "Local view",
            inspectorEncryptedBadge = "Unlocked vault",
            legendIndexed = "Indexed",
            legendUnindexed = "Unindexed",
            legendSemantic = "Semantic",
            legendExplicit = "::note",
            zoomInA11y = "Zoom in",
            zoomOutA11y = "Zoom out",
            zoomFitA11y = "Reset view",
        )
        try {
            fun captureMapVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
                TestScene(width = 2560, height = 1600, density = 2f) {
                    NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                        Row(modifier = Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            Column(
                                modifier = Modifier
                                    .padding(start = 10.dp, end = 6.dp, top = 74.dp, bottom = 14.dp)
                                    .align(Alignment.Bottom),
                                verticalArrangement = Arrangement.Bottom,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val cardBg = if (Notee.colors.isDark) Notee.colors.menuBg else Notee.colors.cardBg
                                val idleTint = if (Notee.colors.isDark) Notee.colors.icon.copy(alpha = 0.88f) else Color(0xFF475569)
                                Column(
                                    modifier = Modifier
                                        .shadow(3.dp, RoundedCornerShape(10.dp), clip = false)
                                        .background(cardBg, RoundedCornerShape(10.dp))
                                        .border(0.75.dp, Notee.colors.border, RoundedCornerShape(10.dp))
                                        .padding(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                        Icon(AgendaEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = idleTint)
                                    }
                                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                        Icon(FilesEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = idleTint)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .background(Notee.colors.accent.copy(alpha = 0.14f), RoundedCornerShape(7.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(NotesMapEntrySign, contentDescription = null, modifier = Modifier.size(16.dp), tint = Notee.colors.accent)
                                    }
                                }
                            }
                            NotesMapContent(
                                graph = graph,
                                filterState = NotesMapFilterState(viewMode = NotesMapViewMode.GLOBAL),
                                onFilterChange = {},
                                spaces = spaces,
                                openNoteId = 1L,
                                selectedNodeId = "n5",
                                onSelectNode = {},
                                semanticSnapshot = snapshot,
                                defaultAccent = AccentColor.Coral,
                                labels = labels,
                                onOpenNote = {},
                                onOpenSettings = {},
                                onReindexNow = {},
                                onClose = {},
                                modifier = Modifier.weight(1f).fillMaxSize(),
                            )
                        }
                    }
                }.use { scene ->
                    scene.renderFrame()
                    savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
                }
            }
            captureMapVariant("guide-notes-map.png", ThemeMode.Light, DarkBackground.Graphite)
            captureMapVariant("guide-notes-map-dark.png", ThemeMode.Dark, DarkBackground.Graphite)
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun captureWhiteboardGuide() = runBlocking {
        if (!shouldRun()) return@runBlocking

        val doc = WhiteboardDocument(
            backdrop = BoardBackdrop.DOTS,
            elements = listOf(
                BoardElement.Frame(
                    id = "fr-1",
                    zIndex = 0,
                    x = 24f,
                    y = 18f,
                    width = 916f,
                    height = 486f,
                    title = "Q4 Launch Plan",
                    tintColor = BoardColor.DEFAULT,
                ),
                BoardElement.Shape(
                    id = "sh-research",
                    zIndex = 1,
                    kind = BoardShapeKind.ROUNDED_RECT,
                    x = 64f,
                    y = 84f,
                    width = 204f,
                    height = 76f,
                    strokeColor = BoardColor.BLUE,
                    fillColor = BoardColor.BLUE,
                    fillStyle = BoardFillStyle.TINT,
                    text = "Research",
                    textColor = BoardColor.DEFAULT,
                    textSize = BoardTextSize.M,
                ),
                BoardElement.Shape(
                    id = "sh-proto",
                    zIndex = 2,
                    kind = BoardShapeKind.ROUNDED_RECT,
                    x = 340f,
                    y = 84f,
                    width = 204f,
                    height = 76f,
                    strokeColor = BoardColor.CORAL,
                    fillColor = BoardColor.CORAL,
                    fillStyle = BoardFillStyle.TINT,
                    text = "Prototype",
                    textColor = BoardColor.DEFAULT,
                    textSize = BoardTextSize.M,
                ),
                BoardElement.Shape(
                    id = "sh-ready",
                    zIndex = 3,
                    kind = BoardShapeKind.DIAMOND,
                    x = 626f,
                    y = 64f,
                    width = 204f,
                    height = 116f,
                    strokeColor = BoardColor.VIOLET,
                    fillColor = BoardColor.VIOLET,
                    fillStyle = BoardFillStyle.TINT,
                    text = "Ready?",
                    textColor = BoardColor.DEFAULT,
                    textSize = BoardTextSize.M,
                ),
                BoardElement.Shape(
                    id = "sh-ship",
                    zIndex = 4,
                    kind = BoardShapeKind.PILL,
                    x = 626f,
                    y = 248f,
                    width = 204f,
                    height = 70f,
                    strokeColor = BoardColor.GREEN,
                    fillColor = BoardColor.GREEN,
                    fillStyle = BoardFillStyle.TINT,
                    text = "Ship v1.0",
                    textColor = BoardColor.DEFAULT,
                    textSize = BoardTextSize.M,
                ),
                BoardElement.Shape(
                    id = "sh-sync",
                    zIndex = 5,
                    kind = BoardShapeKind.ROUNDED_RECT,
                    x = 64f,
                    y = 242f,
                    width = 204f,
                    height = 76f,
                    strokeColor = BoardColor.TEAL,
                    fillColor = BoardColor.TEAL,
                    fillStyle = BoardFillStyle.TINT,
                    text = "Local Sync",
                    textColor = BoardColor.DEFAULT,
                    textSize = BoardTextSize.M,
                ),
                BoardElement.Connector(
                    id = "co-1",
                    zIndex = 6,
                    routing = BoardConnectorRouting.STRAIGHT,
                    start = BoardPoint(268f, 122f),
                    end = BoardPoint(340f, 122f),
                    startBinding = BoardConnectorBinding("sh-research", BoardAnchorSide.RIGHT, 0.5f),
                    endBinding = BoardConnectorBinding("sh-proto", BoardAnchorSide.LEFT, 0.5f),
                    endHead = BoardArrowHead.OPEN,
                    strokeColor = BoardColor.BLUE,
                ),
                BoardElement.Connector(
                    id = "co-2",
                    zIndex = 7,
                    routing = BoardConnectorRouting.STRAIGHT,
                    start = BoardPoint(544f, 122f),
                    end = BoardPoint(626f, 122f),
                    startBinding = BoardConnectorBinding("sh-proto", BoardAnchorSide.RIGHT, 0.5f),
                    endBinding = BoardConnectorBinding("sh-ready", BoardAnchorSide.LEFT, 0.5f),
                    endHead = BoardArrowHead.OPEN,
                    strokeColor = BoardColor.CORAL,
                ),
                BoardElement.Connector(
                    id = "co-3",
                    zIndex = 8,
                    routing = BoardConnectorRouting.STRAIGHT,
                    start = BoardPoint(728f, 180f),
                    end = BoardPoint(728f, 248f),
                    startBinding = BoardConnectorBinding("sh-ready", BoardAnchorSide.BOTTOM, 0.5f),
                    endBinding = BoardConnectorBinding("sh-ship", BoardAnchorSide.TOP, 0.5f),
                    endHead = BoardArrowHead.FILLED,
                    strokeColor = BoardColor.GREEN,
                    label = "Yes",
                ),
                BoardElement.Connector(
                    id = "co-4",
                    zIndex = 9,
                    routing = BoardConnectorRouting.CURVED,
                    start = BoardPoint(166f, 160f),
                    end = BoardPoint(166f, 242f),
                    startBinding = BoardConnectorBinding("sh-research", BoardAnchorSide.BOTTOM, 0.5f),
                    endBinding = BoardConnectorBinding("sh-sync", BoardAnchorSide.TOP, 0.5f),
                    endHead = BoardArrowHead.OPEN,
                    strokeColor = BoardColor.TEAL,
                    strokeStyle = BoardStrokeStyle.DASHED,
                    label = "Local",
                ),
                BoardElement.StickyNote(
                    id = "st-1",
                    zIndex = 10,
                    x = 340f,
                    y = 224f,
                    width = 216f,
                    height = 138f,
                    text = "Local-first files\n+ Drive sync",
                    color = BoardColor.GOLD,
                    textSize = BoardTextSize.S,
                ),
                BoardElement.NoteCard(
                    id = "nc-1",
                    zIndex = 11,
                    x = 64f,
                    y = 348f,
                    width = 304f,
                    height = 132f,
                    noteUuid = "5aa42d76-eed1-4a1a-b486-3589d8396fc1",
                    cachedTitle = "Lisbon Weekend",
                    cachedExcerpt = "Alfama, yellow tram 28 & Tagus.",
                ),
                BoardElement.Freehand(
                    id = "fh-1",
                    zIndex = 12,
                    points = listOf(
                        BoardPoint(622f, 352f),
                        BoardPoint(674f, 360f),
                        BoardPoint(746f, 354f),
                        BoardPoint(824f, 349f),
                    ),
                    strokeColor = BoardColor.CORAL,
                    strokeWidth = BoardStrokeWidth.MEDIUM,
                ),
            ),
        )

        val assets = WhiteboardRenderAssets(
            noteCardsByUuid = mapOf(
                "5aa42d76-eed1-4a1a-b486-3589d8396fc1" to WhiteboardNoteCardDisplay(
                    noteUuid = "5aa42d76-eed1-4a1a-b486-3589d8396fc1",
                    noteId = 1L,
                    title = "Lisbon Weekend",
                    excerpt = "Alfama, yellow tram 28 & Tagus.",
                    iconRaw = "compass",
                    containerColor = ContainerColor.Coral,
                ),
            ),
        )

        fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val state = WhiteboardEditorState(initialDocument = doc).apply {
                minimapOpen = true
            }
            TestScene(width = 2240, height = 1480, density = 2f) {
                NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                    WhiteboardEditor(
                        state = state,
                        title = "Q4 Launch Plan",
                        pickableNotes = emptyList(),
                        assets = assets,
                        hasSidePeek = true,
                        forceShowChrome = true,
                    )
                }
            }.use { scene ->
                scene.stepFrames(8, 24L)
                val bounds = WhiteboardGeometry.contentBoundsOf(doc.elements)
                state.updateCamera(
                    cameraToFitBounds(
                        bounds = bounds,
                        viewportWidthPx = 2240f,
                        viewportHeightPx = 1480f,
                        paddingPx = 190f,
                        minZoom = 0.25f,
                        maxZoom = 1.6f,
                    ),
                )
                scene.stepFrames(16, 24L)
                savePng(decodePng(scene.pngAtTheClock()), File(outRoot, outName))
            }
        }

        captureVariant("guide-whiteboard.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-whiteboard-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureApiBlocksGuide() = runBlocking {
        if (!shouldRun()) return@runBlocking

        val apiNote = """
            # Lisbon Weather · Live API

            ::var[Latitude]{lat=38.72}
            ::var[Longitude]{lon=-9.14}

            ```api lisbon
            GET https://api.open-meteo.com/v1/forecast?latitude=${'$'}{lat}&longitude=${'$'}{lon}&current=temperature_2m,wind_speed_10m
            ```

            Right now in Lisbon: **${'$'}{lisbon.current.temperature_2m} °C** with wind at **${'$'}{lisbon.current.wind_speed_10m} km/h**.

            :::details[Offline & API key safety]{open}
            - Runs only on demand when you tap refresh (↻).
            - Private keys stay in your local key store via `{{my_key}}` and never sync in note text.
            :::
        """.trimIndent()

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.apiFetcher.answers["api.open-meteo.com"] =
                    """{"current":{"time":"2026-12-18T11:30","interval":900,"temperature_2m":19.4,"wind_speed_10m":12.6}}"""
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val trips = repo.createContainer("Travel", ContainerColor.Coral)
                val noteId = repo.createNote(NotePlace.Container(trips), "Lisbon Weather", apiNote, "guide-api-$outName", isFavorite = true)
                repo.setNoteIcon(noteId, NoteIcon.Compass.wireValue, null)

                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                app.waitUntil("api item ready ($outName)", 10_000) {
                    app.renderedItems.any { it is CompositionItem.Api }
                }
                app.renderedItems.filterIsInstance<CompositionItem.Api>().forEach { item ->
                    app.ui { item.uiState.onRefresh() }
                }
                app.waitUntil("api answered ($outName)", 10_000) {
                    app.renderedItems.filterIsInstance<CompositionItem.Api>().all { it.uiState.status == NoteeApiStatus.Answered }
                }

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("api note renders ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "19.4" in it.first || "19,4" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(false)
                    }
                    scene.stepFrames(40, 24L)
                    app.settle()
                    scene.stepFrames(15, 24L)

                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Live API",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-api-blocks.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-api-blocks-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureChartsGuide() = runBlocking {
        if (!shouldRun()) return@runBlocking

        val chartsNote = """
            # Weekly Overview & Budget Split

            ```graph-line Weekly temperatures (°C) {height=175 colors=orange,blue}
            x: ["Mon", "Tue", "Wed", "Thu", "Fri"]
            y: [14, 17, 19, 16, 21]
            y: [7, 9, 11, 10, 12]
            ```

            ```graph-pie Monthly budget split ($) {height=220 colors=blue,green,orange,violet}
            x: ["Rent", "Groceries", "Travel", "Leisure"]
            y: [1150, 380, 420, 165]
            ```
        """.trimIndent()

        suspend fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val s1 = repo.ensureDefaultSpace("Personal").id
                val life = repo.createContainer("Life", ContainerColor.Coral)
                val noteId = repo.createNote(NotePlace.Container(life), "Weekly Overview & Budget Split", chartsNote, "guide-charts-$outName")
                repo.setNoteIcon(noteId, NoteIcon.Wallet.wireValue, null)

                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                TestScene(width = 2200, height = 1560, density = 2f) {
                    App(AppConfiguration(1100.dp, 780.dp))
                }.use { scene ->
                    app.waitUntil("charts note renders ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Weekly temperatures" in it.first } && scene.texts.any { "Monthly budget split" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(40, 24L)
                    app.settle()
                    scene.stepFrames(15, 24L)

                    val framed = frameFlushMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Live Charts",
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVariant("guide-charts.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVariant("guide-charts-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    @Test
    fun captureComicLibraryGuide() = runBlocking {
        if (!shouldRun()) return@runBlocking
        val outRoot = File("build/guide-raw").apply { mkdirs() }
        val tmpCovers = File(outRoot, "_comic_covers").apply { mkdirs() }

        fun makeRetroCover(
            fileName: String,
            topHex: Int,
            bottomHex: Int,
            accentHex: Int,
            masthead: String,
            subtitle: String,
            issueLabel: String,
            style: Int,
        ): Pair<File, ImageBitmap> {
            val w = 480
            val h = 720
            val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val top = AwtColor(topHex)
            val bottom = AwtColor(bottomHex)
            val accent = AwtColor(accentHex)
            g.paint = java.awt.GradientPaint(0f, 0f, top, 0f, h.toFloat(), bottom)
            g.fillRect(0, 0, w, h)

            // Layered retro comic poster artwork
            when (style % 4) {
                0 -> {
                    // Sun/planet + orbital rings + silhouette horizon
                    g.color = accent
                    g.fillOval(110, 195, 260, 260)
                    g.color = AwtColor(255, 248, 225, 190)
                    g.fillOval(155, 240, 170, 170)
                    g.stroke = java.awt.BasicStroke(6f)
                    g.color = AwtColor(255, 255, 255, 180)
                    g.drawOval(45, 290, 390, 88)
                    g.color = AwtColor(12, 16, 26, 235)
                    val poly = java.awt.Polygon(
                        intArrayOf(0, 95, 165, 250, 330, 410, 480, 480, 0),
                        intArrayOf(535, 450, 505, 430, 495, 445, 520, 720, 720),
                        9,
                    )
                    g.fillPolygon(poly)
                    g.color = accent
                    g.fillRect(228, 385, 24, 195)
                    g.fillPolygon(intArrayOf(222, 240, 258), intArrayOf(385, 345, 385), 3)
                }
                1 -> {
                    // Diagonal noir city towers + rain beams
                    g.color = AwtColor(255, 255, 255, 38)
                    g.stroke = java.awt.BasicStroke(3f)
                    for (i in -4..12) {
                        g.drawLine(i * 55, 0, i * 55 - 160, h)
                    }
                    g.color = accent
                    g.fillOval(305, 170, 110, 110)
                    g.color = AwtColor(14, 18, 28, 245)
                    val towers = listOf(
                        intArrayOf(0, 410, 92, 310),
                        intArrayOf(82, 350, 96, 370),
                        intArrayOf(172, 285, 110, 435),
                        intArrayOf(274, 380, 88, 340),
                        intArrayOf(355, 315, 125, 405),
                    )
                    for (t in towers) g.fillRect(t[0], t[1], t[2], t[3])
                    g.color = AwtColor(255, 214, 120, 215)
                    for (t in towers) {
                        for (wy in (t[1] + 24) until 680 step 34) {
                            for (wx in (t[0] + 16) until (t[0] + t[2] - 18) step 22) {
                                if ((wx + wy) % 3 == 0) g.fillRect(wx, wy, 10, 16)
                            }
                        }
                    }
                }
                2 -> {
                    // Desert dunes + twin moons + explorer silhouette
                    g.color = AwtColor(255, 240, 200, 210)
                    g.fillOval(285, 165, 120, 120)
                    g.color = AwtColor(accent.red, accent.green, accent.blue, 190)
                    g.fillOval(82, 215, 76, 76)
                    g.color = AwtColor(180, 72, 42, 225)
                    g.fillArc(-80, 420, 640, 380, 0, 180)
                    g.color = AwtColor(68, 24, 18, 245)
                    g.fillArc(90, 470, 560, 360, 0, 180)
                    g.fillRect(0, 575, w, 145)
                    g.color = AwtColor(255, 232, 185, 120)
                    g.stroke = java.awt.BasicStroke(4f)
                    g.drawArc(-80, 422, 640, 380, 20, 140)
                }
                else -> {
                    // Graphic sci-fi starburst + visor/circle motif
                    val cx = w / 2
                    val cy = 380
                    for (k in 0 until 16) {
                        val a0 = Math.toRadians(k * 22.5)
                        val a1 = Math.toRadians(k * 22.5 + 10.0)
                        g.color = if (k % 2 == 0) AwtColor(255, 255, 255, 28) else AwtColor(accent.red, accent.green, accent.blue, 55)
                        val tri = java.awt.Polygon(
                            intArrayOf(cx, (cx + Math.cos(a0) * 520).toInt(), (cx + Math.cos(a1) * 520).toInt()),
                            intArrayOf(cy, (cy + Math.sin(a0) * 520).toInt(), (cy + Math.sin(a1) * 520).toInt()),
                            3,
                        )
                        g.fillPolygon(tri)
                    }
                    g.color = accent
                    g.fillOval(115, 255, 250, 250)
                    g.color = AwtColor(18, 22, 34, 235)
                    g.fillRoundRect(150, 340, 180, 64, 32, 32)
                    g.color = AwtColor(255, 255, 255, 185)
                    g.fillRoundRect(168, 355, 92, 16, 8, 8)
                }
            }

            // Masthead banner
            g.color = AwtColor(10, 12, 18, 170)
            g.fillRect(0, 0, w, 152)
            g.color = accent
            g.fillRect(0, 146, w, 6)

            // Crisp issue pill
            g.color = accent
            g.fillRoundRect(24, 22, 72, 32, 10, 10)
            g.color = AwtColor(15, 18, 24)
            g.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 18)
            g.drawString(issueLabel, 38, 44)

            // Title & subtitle
            g.color = AwtColor.WHITE
            g.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 42)
            g.drawString(masthead, 24, 98)
            g.color = AwtColor(255, 255, 255, 215)
            g.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 16)
            g.drawString(subtitle, 26, 128)

            // Crisp inner print frame
            g.color = AwtColor(255, 255, 255, 70)
            g.stroke = java.awt.BasicStroke(4f)
            g.drawRect(8, 8, w - 16, h - 16)
            g.dispose()

            val file = File(tmpCovers, fileName)
            ImageIO.write(img, "png", file)
            return file to img.toComposeImageBitmap()
        }

        val covers = mapOf(
            "odyssey1" to makeRetroCover("odyssey1.png", 0x102542, 0x264B7A, 0xFF8C42, "STAR ODYSSEY", "INTO THE NEBULA", "#01", 0),
            "odyssey2" to makeRetroCover("odyssey2.png", 0x2B193D, 0x5C316E, 0xFFBE55, "STAR ODYSSEY", "RING OF ASH", "#02", 3),
            "odyssey3" to makeRetroCover("odyssey3.png", 0x0E3B43, 0x1E6F78, 0xF7B267, "STAR ODYSSEY", "SOLAR DRIFT", "#03", 0),
            "orbital1" to makeRetroCover("orbital1.png", 0x1B1F3B, 0x3D2C5E, 0xFF6B6B, "ORBITAL", "ZERO GRAVITY", "#01", 3),
            "orbital2" to makeRetroCover("orbital2.png", 0x0D2C54, 0x1A5276, 0x73D2DE, "ORBITAL", "SILENT DOCK", "#02", 1),
            "orbital3" to makeRetroCover("orbital3.png", 0x2C1627, 0x6B2D5C, 0xF4D35E, "ORBITAL", "RED HORIZON", "#03", 2),
            "noir1" to makeRetroCover("noir1.png", 0x181A22, 0x353B48, 0xF5B700, "NIGHTFALL", "RAIN ON 5TH", "#01", 1),
            "noir2" to makeRetroCover("noir2.png", 0x221E22, 0x4A3F55, 0xECA72C, "NIGHTFALL", "LAST METRO", "#02", 1),
            "dune1" to makeRetroCover("dune1.png", 0x5C2C16, 0xB85D32, 0xFFE082, "SANDS", "TWIN SUNS", "#01", 2),
            "dune2" to makeRetroCover("dune2.png", 0x3B1F2B, 0x8F403D, 0xFFC857, "SANDS", "SALT CITADEL", "#02", 2),
            "atlas" to makeRetroCover("atlas.png", 0x0F3D3E, 0x1B6B6B, 0xF2A65A, "DEEP ATLAS", "TRENCH SEVEN", "OS", 0),
            "ronin" to makeRetroCover("ronin.png", 0x2D142C, 0x801336, 0xEE4540, "NEON RONIN", "TOKYO 2099", "#04", 3),
        )
        val bitmapByPath = covers.values.associate { it.first.absolutePath to it.second }

        fun demoItem(
            key: String,
            coverKey: String,
            title: String,
            series: String?,
            issue: String?,
            relPath: String,
            page: Int,
            pages: Int,
            isRead: Boolean = false,
            isFav: Boolean = false,
            lastRead: Long = 0L,
            year: Int = 2024,
            isManga: Boolean = false,
        ): ComicLibraryItem {
            val coverFile = covers.getValue(coverKey).first
            return ComicLibraryItem(
                storedName = key,
                path = coverFile.absolutePath,
                fileName = relPath.substringAfterLast('/'),
                displayCaption = title,
                format = if (relPath.endsWith(".cbr")) ComicFormat.CBR else ComicFormat.CBZ,
                sizeBytes = 42_000_000L,
                isOnlineOnly = false,
                isSealed = false,
                sealedContainerUuid = null,
                originLabel = "Comics",
                noteTitleForGrouping = series,
                coverPosterPath = coverFile.absolutePath,
                progress = ComicCardProgress(
                    currentPage = page,
                    pageCount = pages,
                    isRead = isRead,
                    isFavorite = isFav,
                    titleOverride = title,
                    seriesOverride = series,
                    issueNumberOverride = issue,
                    readingDirectionOverride = if (isManga) ComicReadingDirection.RTL else ComicReadingDirection.LTR,
                    yearOverride = year,
                ),
                lastReadAt = lastRead,
                updatedAtMillis = lastRead.takeIf { it > 0L } ?: 1_735_000_000_000L,
                comicInfo = ComicBookMetadata(
                    title = title,
                    series = series,
                    number = issue,
                    year = year,
                    pageCount = pages,
                ),
                isExternal = true,
                externalSourceId = "demo-comics",
                externalRelativePath = relPath,
            )
        }

        val demoItems = listOf(
            // Subfolder 1: Sci-Fi Classics (2 nested folders -> 3D Collector Boxset tile)
            demoItem("fp_odyssey_1", "odyssey1", "Into the Nebula", "Star Odyssey", "1", "Sci-Fi Classics/Star Odyssey/Star Odyssey 01.cbz", page = 28, pages = 52, isFav = true, lastRead = 1_735_600_000_000L, year = 2023),
            demoItem("fp_odyssey_2", "odyssey2", "Ring of Ash", "Star Odyssey", "2", "Sci-Fi Classics/Star Odyssey/Star Odyssey 02.cbz", page = 0, pages = 48, year = 2024),
            demoItem("fp_odyssey_3", "odyssey3", "Solar Drift", "Star Odyssey", "3", "Sci-Fi Classics/Star Odyssey/Star Odyssey 03.cbz", page = 0, pages = 56, year = 2025),
            demoItem("fp_dune_1", "dune1", "Twin Suns", "Sands of Aurelia", "1", "Sci-Fi Classics/Sands/Sands 01.cbz", page = 19, pages = 64, lastRead = 1_735_550_000_000L, year = 2022),
            demoItem("fp_dune_2", "dune2", "Salt Citadel", "Sands of Aurelia", "2", "Sci-Fi Classics/Sands/Sands 02.cbz", page = 0, pages = 60, year = 2023),
            // Subfolder 2: Noir & Mystery (3D Collector Boxset tile)
            demoItem("fp_noir_1", "noir1", "Rain on 5th", "Nightfall", "1", "Noir & Mystery/Nightfall/Nightfall 01.cbr", page = 31, pages = 46, isFav = true, lastRead = 1_735_500_000_000L, year = 2021),
            demoItem("fp_noir_2", "noir2", "Last Metro", "Nightfall", "2", "Noir & Mystery/Nightfall/Nightfall 02.cbr", page = 0, pages = 48, year = 2022),
            // Root-level 3D Series Stack: Orbital
            demoItem("fp_orb_1", "orbital1", "Zero Gravity", "Orbital", "1", "Orbital/Orbital 01.cbz", page = 15, pages = 54, lastRead = 1_735_450_000_000L, year = 2024),
            demoItem("fp_orb_2", "orbital2", "Silent Dock", "Orbital", "2", "Orbital/Orbital 02.cbz", page = 0, pages = 50, year = 2024),
            demoItem("fp_orb_3", "orbital3", "Red Horizon", "Orbital", "3", "Orbital/Orbital 03.cbz", page = 0, pages = 52, year = 2025),
            // Root-level standalone albums & manga
            demoItem("fp_ronin_4", "ronin", "Neon Ronin #4", "Neon Ronin", "4", "Neon Ronin 04.cbz", page = 44, pages = 180, isFav = true, lastRead = 1_735_400_000_000L, year = 2025, isManga = true),
            demoItem("fp_atlas", "atlas", "Deep Atlas", null, null, "Deep Atlas.cbz", page = 71, pages = 72, isRead = true, isFav = true, lastRead = 1_735_300_000_000L, year = 2024),
        )

        fun captureVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            TestScene(width = 2400, height = 1600, density = 2f) {
                NoteeTheme(themeMode = themeMode, darkBackground = darkBg, accent = AccentColor.Coral) {
                    ComicLibraryScreen(
                        items = demoItems,
                        isLoading = false,
                        searchQuery = "",
                        onSearchQueryChange = {},
                        loadCover = { item, _ ->
                            bitmapByPath[item.path]?.let { bmp -> ComicPageImage(bmp, bmp.width, bmp.height) }
                        },
                        onOpenComic = { _, _ -> },
                        onEditMetadata = { _, _ -> },
                        onToggleFavorite = { _, _ -> },
                        onToggleRead = { _, _ -> },
                        onRemovePdfFromLibrary = {},
                        onImportComics = {},
                        onManageSources = {},
                        onClose = {},
                    )
                }
            }.use { scene ->
                // Let Coil load local cover PNGs and let the Continue Reading carousel settle
                Thread.sleep(600L)
                scene.stepFrames(35, 32L)
                Thread.sleep(300L)
                scene.stepFrames(25, 32L)
                val framed = frameFlushMacWindow(
                    decodePng(scene.pngAtTheClock()),
                    isDark = themeMode == ThemeMode.Dark,
                    title = "Noteelus · Library",
                )
                savePng(framed, File(outRoot, outName))
            }
        }

        try {
            captureVariant("guide-library.png", ThemeMode.Light, DarkBackground.Graphite)
            captureVariant("guide-library-dark.png", ThemeMode.Dark, DarkBackground.Ink)
        } finally {
            tmpCovers.deleteRecursively()
        }
    }
}
