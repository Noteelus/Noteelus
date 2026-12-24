@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.app

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.AppLanguage
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.notes.services.GalleryNote
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.data.notes.services.galleryKindOf
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.core.notee.NoteeMapTransport
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.core.notee.NoteeMapWorldData
import com.melanoxy.noteelus.core.notee.computeNoteeMapStats
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.actionBar.DesktopTopBarSlot
import com.melanoxy.noteelus.feature.shell.actionBar.LocalDesktopTopBarSlot
import com.melanoxy.noteelus.feature.pane.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyViewFloatingIslands
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMap
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapStepUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.GalleryLibrary
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.NoteFilesGalleryDialog
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.feature.pane.LocalWindowTitleBarHostsMaximizedNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeader
import com.melanoxy.noteelus.feature.pane.PaneNoteHeaderController
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.feature.shell.window.MacTitleBar
import com.melanoxy.noteelus.feature.shell.window.MacTitleBarHeight
import com.melanoxy.noteelus.feature.shell.window.MacUnifiedTitleBarHeight
import com.melanoxy.noteelus.feature.shell.window.TitleBarExitFullScreenPretty
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.window_control_button_maximize_minimize_composition_screen
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import java.awt.Color as AwtColor

/**
 * Generates authentic Retina screenshots and animation frame sequences from Noteelus's live Compose UI
 * for the public showcase site (`https://noteelus.github.io/`) and GitHub README.
 *
 * Gated behind `NOTEELUS_CAPTURE_SHOWCASE=1` so normal `./gradlew :composeApp:desktopTest` runs
 * finish immediately without touching disk.
 */
class ShowcaseCaptureTest {

    private val previousLocale = Locale.getDefault()

    private fun shouldRun(): Boolean = System.getenv("NOTEELUS_CAPTURE_SHOWCASE") == "1"

    private val repoRoot: File get() = RepoPaths.root

    private val outRoot: File by lazy {
        File(repoRoot, "build/showcase-raw").apply { mkdirs() }
    }

    private val demoFilesDir: File by lazy {
        RepoPaths.composeResource("files/demo")
    }

    private val showcaseFilesDir: File by lazy {
        File(repoRoot, "composeApp/src/desktopTest/resources/showcase")
    }

    @BeforeTest
    fun setupLocale() {
        if (shouldRun()) {
            Locale.setDefault(Locale.US)
        }
    }

    @AfterTest
    fun restoreLocale() {
        if (shouldRun()) {
            Locale.setDefault(previousLocale)
        }
    }

    // ---- SAMPLE NOTES (ENGLISH SHOWCASE) ----

    private fun heroLisbonNote(nights: Int = 3, sunsetDone: Boolean = false): String = """
        # Lisbon Weekend

        ![Lisbon sunset](lisbon-sunset.png) ![Tram 28](tram-28.png)

        Tiled alleys in Alfama, yellow tram 28, and golden hour over the Tagus.

        ::var-edit-int[Nights]{nights=$nights}

        - [x] Morning pastéis de nata in Belém
        - [x] Ride yellow tram 28 through Alfama
        - [${if (sunsetDone) "x" else " "}] Sunset at Miradouro da Senhora do Monte

        > [!tip] Weekend stay
        > ${'$'}nights nights in Alfama · **${'$'}{nights * 115} €** total.
    """.trimIndent()

    private fun heroShowcaseNote(
        nights: Int = 3,
        sunsetDone: Boolean = false,
        packingUuid: String,
    ): String = """
        # Lisbon Weekend

        ![Lisbon sunset](lisbon-sunset.png) ![Tram 28](tram-28.png)

        Four sunny days in Alfama, yellow tram 28, and golden hour over the Tagus.

        ::var-edit-int[Nights]{nights=$nights}
        ::var[Flights booked]{flights=true}

        > [!tip] Weekend stay
        > ${'$'}nights nights in Alfama · **${'$'}{nights * 115} €** estimated hotel stay.

        ## Essentials

        - [x] Morning pastéis de nata in Belém
        - [x] Ride yellow tram 28 through Alfama
        - [${if (sunsetDone) "x" else " "}] Sunset at Miradouro da Senhora do Monte

        ## Plan

        | Day | Morning | Afternoon | Evening |
        |:----|:--------|:----------|:--------|
        | Fri | Arrive, tram 28 | Alfama & Castle {bg=blue} | Fado dinner |
        | Sat | Belém pastéis | Jerónimos Monastery | Bairro Alto |
        | Sun | LX Factory | Gulbenkian Museum {bg=green} | Sunset over the Tagus |

        ## Budget

        Table: Trip
        | Item | Amount |
        |:-----|-------:|
        | Hotel (${'$'}nights nights) | =nights * 115 |
        | Flights | 180 |
        | Food & tram | 140 |
        | **Total** | =sum(trip.amount) |

        ---

        ::note[Packing List]{packing=$packingUuid}
    """.trimIndent()

    private fun stageHeroPhotos(app: EditorTestApp): File {
        val tmpDir = Files.createTempDirectory("showcase-hero-photos").toFile()
        app.fileStorageManager.folder = tmpDir.path
        val pairs = listOf("lisbonne.png" to "lisbon-sunset.png", "tram.png" to "tram-28.png")
        for ((src, dst) in pairs) {
            val bytes = File(demoFilesDir, src).readBytes()
            File(tmpDir, dst).writeBytes(bytes)
            app.fileStorageManager.files["${tmpDir.path}/$dst"] = bytes
        }
        return tmpDir
    }

    private fun budgetNote(groceriesSpent: String = "378", income: String = "2200"): String = """
        # November Budget

        ::var[Monthly budget ($)]{budget=$income}

        Table: Costs
        | Item | Plan | Spent |
        |:-----|-----:|------:|
        | Rent | 1150 | 1150 |
        | Food | 420 | $groceriesSpent |
        | Live | 120 | 165 {bg=red} |
        | **Total** | =sum(costs.plan) | =sum(costs.spent) |

        Remaining: **${'$'}remaining USD** · on track for the month.
        ::var-hide{remaining=${'$'}{budget - sum(costs.spent)}}

        ```graph-bar Planned vs Spent ($) {height=148 colors=blue,orange}
        x: costs.item
        y: costs.plan
        y: costs.spent
        ```
    """.trimIndent()

    private val welcomeNote = """
        # Welcome to Noteelus

        Write naturally and organize daily plans, live budgets, offline travel maps, and locked folders on your own device.

        > [!tip] Quiet & local by default
        > Edit your note on the left and see tables, checklists, and charts update as you type.

        - [x] Spaces for Personal, Work & Travel
        - [x] Offline 3D globe & 2D travel maps
        - [ ] Lock sensitive notes in a private folder
    """.trimIndent()

    private val atlasRoadmapNote = """
        # Project Atlas

        ::var[Release status]{status="In review" options="Planned","In review","Shipped"}

        Table: Tasks
        | Task | Plan | Done |
        |:-----|-----:|-----:|
        | Design | 12 | 12 {bg=green} |
        | Sync | 22 | 19 |
        | Billing | 14 | 7 {bg=red} |
        | **Total** | =sum(tasks.plan) | =sum(tasks.done) |

        ```graph-bar Progress (days) {height=145 colors=blue,orange}
        x: tasks.task
        y: tasks.plan
        y: tasks.done
        ```
    """.trimIndent()

    private val japanTripNote = """
        # Japan & Korea · Spring

        Two weeks across Tokyo, Hakone, Kyoto and Seoul with routes, dates, and offline maps saved right inside the note.

        ```map-3d Japan 2026 {height=410 style=dots color=orange unit=km view=36.0,136.5,1.25}
        - Paris
          coords: 48.8566, 2.3522
          country: FR
          date: 2026-04-01
          mode: flight
          Evening departure from CDG
        - Tokyo
          coords: 35.6762, 139.6503
          country: JP
          date: 2026-04-02
          mode: land
          Yanaka walk & blossoms
        - Hakone
          coords: 35.2324, 139.1069
          country: JP
          date: 2026-04-05
          mode: land
          Ryokan facing Mt. Fuji
        - Kyoto
          coords: 35.0116, 135.7681
          country: JP
          date: 2026-04-07
          mode: land
          Fushimi Inari at sunrise
        - Seoul
          coords: 37.5665, 126.9780
          country: KR
          date: 2026-04-12
          mode: flight
          Bukchon Hanok village
        ```
    """.trimIndent()

    private val lisbonNote = """
        # Lisbon, March 12–15

        Three sunny days riding tram 28 along the Tagus, custard tarts in Belém and tiled alleys in Alfama.

        ::var[Departure]{flight="Thu Mar 12 · 07:05"}
        ::var[Travelers]{guests=2}

        - [x] Book Alfama guesthouse
        - [x] Load 24h transit card
        - [ ] Sunset at Miradouro da Senhora do Monte

        > [!tip] Offline ready
        > Every note, image and map works on the plane with zero connection.
    """.trimIndent()

    // ---- HELPERS ----

    private fun textStartsWith(prefix: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(prefix) } == true ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith(prefix) == true
    }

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

    /**
     * Composites a captured Compose window inside a crisp native-looking macOS window frame
     * (rounded corners, subtle 32px-equivalent header bar with traffic lights + title, soft ambient shadow).
     */
    private fun frameMacWindow(
        content: BufferedImage,
        isDark: Boolean,
        title: String = "Noteelus",
        backdropColor: AwtColor? = null,
        padX: Int = 56,
        padTop: Int = 44,
        padBottom: Int = 68,
        roundCorners: Boolean = true,
    ): BufferedImage {
        val scale = (content.width / 1160.0).coerceIn(1.0, 2.2)
        val barH = (32 * scale).roundToInt()
        val corner = if (roundCorners) (14 * scale).toFloat() else 0f
        val winW = content.width
        val winH = content.height + barH
        val outW = winW + padX * 2
        val outH = winH + padTop + padBottom
        val flush = padX == 0 && padTop == 0 && padBottom == 0 && !roundCorners

        val type = if (backdropColor != null || flush) BufferedImage.TYPE_INT_RGB else BufferedImage.TYPE_INT_ARGB
        val out = BufferedImage(outW, outH, type)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)

        if (backdropColor != null) {
            g.color = backdropColor
            g.fillRect(0, 0, outW, outH)
        }

        val x0 = padX.toFloat()
        val y0 = padTop.toFloat()

        if (!flush) {
            // Multi-layered ambient macOS shadow
            val shadowLayers = listOf(
                Triple(26 * scale, 16 * scale, if (isDark) 0.26f else 0.11f),
                Triple(12 * scale, 6 * scale, if (isDark) 0.16f else 0.07f),
                Triple(4 * scale, 2 * scale, if (isDark) 0.10f else 0.05f),
            )
            for ((spread, yOff, alpha) in shadowLayers) {
                val s = spread.toFloat()
                val yo = yOff.toFloat()
                for (step in 10 downTo 1) {
                    val frac = step / 10f
                    val grow = s * frac
                    val a = (alpha / 10f) * (1.25f - frac * 0.65f)
                    g.color = AwtColor(18, 22, 30, (a * 255).roundToInt().coerceIn(0, 255))
                    g.fill(
                        RoundRectangle2D.Float(
                            x0 - grow * 0.5f,
                            y0 + yo * frac - grow * 0.35f,
                            winW + grow,
                            winH + grow,
                            corner + grow * 0.5f,
                            corner + grow * 0.5f,
                        )
                    )
                }
            }
        }

        // Clip window body to rounded macOS corners when framed
        val windowShape = RoundRectangle2D.Float(x0, y0, winW.toFloat(), winH.toFloat(), corner, corner)
        val prevClip = g.clip
        if (!flush) g.clip = windowShape

        // Titlebar fill
        g.color = if (isDark) AwtColor(0x23, 0x25, 0x2A) else AwtColor(0xF5, 0xF5, 0xF7)
        g.fillRect(padX, padTop, winW, barH)

        // Subtle divider below titlebar
        g.color = if (isDark) AwtColor(255, 255, 255, 20) else AwtColor(0, 0, 0, 18)
        g.fillRect(padX, padTop + barH - 1, winW, 1)

        // Draw Compose scene below titlebar
        g.drawImage(content, padX, padTop + barH, null)

        // Traffic lights (top-left)
        val dotD = (11.5 * scale).toFloat()
        val dotGap = (8.0 * scale).toFloat()
        val dotX = x0 + (15 * scale).toFloat()
        val dotY = y0 + (barH - dotD) / 2f
        val lights = listOf(AwtColor(0xFF5F57), AwtColor(0xFEBC2E), AwtColor(0x28C840))
        lights.forEachIndexed { idx, c ->
            g.color = c
            g.fill(Ellipse2D.Float(dotX + idx * (dotD + dotGap), dotY, dotD, dotD))
        }

        // Centered window title
        val fontSize = (12.5 * scale).roundToInt()
        g.font = Font("SansSerif", Font.BOLD, fontSize)
        val fm = g.fontMetrics
        val tw = fm.stringWidth(title)
        g.color = if (isDark) AwtColor(232, 234, 240, 180) else AwtColor(48, 50, 56, 175)
        g.drawString(title, (x0 + (winW - tw) / 2f).roundToInt(), (y0 + (barH + fm.ascent - fm.descent) / 2f).roundToInt())

        if (!flush) {
            g.clip = prevClip
            // Crisp 1px window border
            g.stroke = BasicStroke(1.2f)
            g.color = if (isDark) AwtColor(255, 255, 255, 36) else AwtColor(0, 0, 0, 26)
            g.draw(windowShape)
        }

        g.dispose()
        return out
    }

    /**
     * Draws a soft studio backdrop (`1920x1160`) with archival paper warmth + subtle coral/blue glow
     * and places the framed hero window cleanly centered on top for GitHub README.
     */
    private fun makeReadmeStudioHero(framedWindow: BufferedImage): BufferedImage {
        val outW = 1920
        val outH = 1180
        val out = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        // Subtle warm paper gradient
        g.paint = GradientPaint(0f, 0f, AwtColor(0xF6, 0xF3, 0xED), outW.toFloat(), outH.toFloat(), AwtColor(0xEA, 0xED, 0xF3))
        g.fillRect(0, 0, outW, outH)

        // Soft ambient coral & sky-blue corner glows
        drawSoftGlow(g, outW * 0.16f, outH * 0.2f, 540f, AwtColor(0xFF, 0x81, 0x69, 34))
        drawSoftGlow(g, outW * 0.84f, outH * 0.8f, 620f, AwtColor(0x19, 0x85, 0xF6, 26))

        // Subtle blueprint dots
        g.color = AwtColor(31, 45, 64, 18)
        for (gx in 32 until outW step 36) {
            for (gy in 32 until outH step 36) {
                g.fillRect(gx, gy, 2, 2)
            }
        }

        // Fit framed window inside with generous margin
        val maxW = outW - 96
        val maxH = outH - 72
        val ratio = minOf(maxW.toDouble() / framedWindow.width, maxH.toDouble() / framedWindow.height)
        val drawW = (framedWindow.width * ratio).roundToInt()
        val drawH = (framedWindow.height * ratio).roundToInt()
        val dx = (outW - drawW) / 2
        val dy = (outH - drawH) / 2
        g.drawImage(framedWindow, dx, dy, drawW, drawH, null)
        g.dispose()
        return out
    }

    private fun drawSoftGlow(g: Graphics2D, cx: Float, cy: Float, radius: Float, color: AwtColor) {
        val steps = 16
        for (i in steps downTo 1) {
            val r = radius * (i / steps.toFloat())
            val alpha = ((color.alpha / steps.toFloat()) * (1f - (i - 1) / steps.toFloat())).roundToInt().coerceIn(0, 255)
            g.color = AwtColor(color.red, color.green, color.blue, alpha)
            g.fill(Ellipse2D.Float(cx - r, cy - r, r * 2f, r * 2f))
        }
    }

    private fun drawNoteelusMark(g: Graphics2D, x: Float, y: Float, size: Float) {
        // Dark rounded square icon matching branding/icon-square.svg
        val r = size * (185f / 824f)
        g.color = AwtColor(0x31, 0x31, 0x31)
        g.fill(RoundRectangle2D.Float(x, y, size, size, r, r))

        // Tilted paper sheet inside
        val savedTx = g.transform
        val cx = x + size * 0.5f
        val cy = y + size * 0.5f
        g.rotate(Math.toRadians(-8.0), cx.toDouble(), cy.toDouble())
        val pw = size * (76f / 120f)
        val ph = size * (88f / 120f)
        val px = x + size * (22f / 120f)
        val py = y + size * (16f / 120f)
        val pr = size * (9f / 120f)
        g.color = AwtColor(0x1C, 0x1C, 0x1E)
        g.fill(RoundRectangle2D.Float(px + size * 0.025f, py + size * 0.03f, pw, ph, pr, pr))
        g.color = AwtColor(0xF1, 0xF1, 0xF3)
        g.fill(RoundRectangle2D.Float(px, py, pw, ph, pr, pr))
        g.transform = savedTx

        // Coral hashtag with blue offset shadow (24x24 scaled)
        val hashScale = (size / 120f) * 3f
        val hx = x + size * (24f / 120f)
        val hy = y + size * (24f / 120f)
        val sw = 2.4f * hashScale
        g.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        fun drawHash(ox: Float, oy: Float, col: AwtColor) {
            g.color = col
            fun lx(v: Float) = hx + (v + ox) * hashScale
            fun ly(v: Float) = hy + (v + oy) * hashScale
            g.drawLine(lx(5f).roundToInt(), ly(9f).roundToInt(), lx(19f).roundToInt(), ly(9f).roundToInt())
            g.drawLine(lx(5f).roundToInt(), ly(15f).roundToInt(), lx(19f).roundToInt(), ly(15f).roundToInt())
            g.drawLine(lx(11f).roundToInt(), ly(4f).roundToInt(), lx(7f).roundToInt(), ly(20f).roundToInt())
            g.drawLine(lx(17f).roundToInt(), ly(4f).roundToInt(), lx(13f).roundToInt(), ly(20f).roundToInt())
        }
        drawHash(1.1f, 1.2f, AwtColor(0x19, 0x85, 0xF6))
        drawHash(0f, 0f, AwtColor(0xFF, 0x81, 0x69))
    }

    private fun makeOgCard(framedHero: BufferedImage): BufferedImage {
        val w = 1200
        val h = 630
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        g.paint = GradientPaint(0f, 0f, AwtColor(0xF8, 0xF7, 0xF3), w.toFloat(), h.toFloat(), AwtColor(0xEB, 0xEE, 0xF4))
        g.fillRect(0, 0, w, h)
        drawSoftGlow(g, 190f, 130f, 360f, AwtColor(0xFF, 0x81, 0x69, 36))
        drawSoftGlow(g, 1020f, 490f, 400f, AwtColor(0x19, 0x85, 0xF6, 26))

        // Subtle grid dots
        g.color = AwtColor(31, 45, 64, 16)
        for (gx in 24 until w step 28) {
            for (gy in 24 until h step 28) {
                g.fillRect(gx, gy, 2, 2)
            }
        }

        // Left editorial column
        val iconFile = File(repoRoot, "site/assets/icon-256.png")
        if (iconFile.isFile) {
            g.drawImage(ImageIO.read(iconFile), 76, 82, 72, 72, null)
        } else {
            drawNoteelusMark(g, 76f, 84f, 68f)
        }
        g.font = Font("SansSerif", Font.BOLD, 34)
        g.color = AwtColor(0x1C, 0x1C, 0x1E)
        g.drawString("Noteelus", 162, 130)

        g.font = Font("SansSerif", Font.BOLD, 40)
        g.drawString("Plain text, quietly", 76, 228)
        g.drawString("coming alive.", 76, 278)

        g.font = Font("SansSerif", Font.PLAIN, 21)
        g.color = AwtColor(0x55, 0x58, 0x63)
        g.drawString("Quiet, private notes, budgets,", 76, 344)
        g.drawString("travel maps & locked folders.", 76, 374)

        // Platform pills (two rows: desktop top, mobile/web bottom)
        val badgeRows = listOf(
            420f to listOf("macOS", "Windows", "Linux"),
            468f to listOf("Android", "Web"),
        )
        g.font = Font("SansSerif", Font.BOLD, 16)
        for ((rowY, rowBadges) in badgeRows) {
            var bx = 76
            for (badge in rowBadges) {
                val bw = g.fontMetrics.stringWidth(badge) + 28
                g.color = AwtColor(255, 255, 255, 220)
                g.fill(RoundRectangle2D.Float(bx.toFloat(), rowY, bw.toFloat(), 36f, 18f, 18f))
                g.color = AwtColor(28, 28, 30, 32)
                g.stroke = BasicStroke(1.2f)
                g.draw(RoundRectangle2D.Float(bx.toFloat(), rowY, bw.toFloat(), 36f, 18f, 18f))
                g.color = AwtColor(0x1C, 0x1C, 0x1E)
                g.drawString(badge, bx + 14, (rowY + 24f).toInt())
                bx += bw + 12
            }
        }

        g.font = Font("SansSerif", Font.PLAIN, 17)
        g.color = AwtColor(0xD9, 0x50, 0x38)
        g.drawString("noteelus.github.io", 76, 556)

        // Right cropped app window preview (shows Explorer + Markdown + Pretty View cleanly)
        val targetW = 612
        val targetH = (framedHero.height.toDouble() / framedHero.width * targetW).roundToInt()
        g.drawImage(framedHero, 560, 114, targetW, targetH, null)

        g.dispose()
        return out
    }

    private fun framePhoneWindow(
        screenImg: BufferedImage,
        backdrop: AwtColor = AwtColor(0xF2, 0xF0, 0xEA),
        statusInk: AwtColor = AwtColor(0x1C, 0x1C, 0x1E),
    ): BufferedImage {
        val scale = screenImg.width / 390.0
        val bezel = (14 * scale).roundToInt()
        val phoneW = screenImg.width + bezel * 2
        val phoneH = screenImg.height + bezel * 2
        val pad = (44 * scale).roundToInt()
        val outW = phoneW + pad * 2
        val outH = phoneH + pad * 2

        val out = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.color = backdrop
        g.fillRect(0, 0, outW, outH)

        val outerR = (44 * scale).toFloat()
        val innerR = (32 * scale).toFloat()
        val x0 = pad.toFloat()
        val y0 = pad.toFloat()

        // Drop shadow
        for (step in 8 downTo 1) {
            val grow = (26 * scale * (step / 8f)).toFloat()
            val alpha = (140 / 8f * (1.2f - step / 16f)).roundToInt().coerceIn(0, 255)
            g.color = AwtColor(20, 24, 34, alpha / 4)
            g.fill(RoundRectangle2D.Float(x0 - grow * 0.45f, y0 + grow * 0.4f, phoneW + grow, phoneH + grow, outerR + grow * 0.4f, outerR + grow * 0.4f))
        }

        // Titanium dark frame
        g.color = AwtColor(0x1E, 0x20, 0x24)
        g.fill(RoundRectangle2D.Float(x0, y0, phoneW.toFloat(), phoneH.toFloat(), outerR, outerR))
        g.stroke = BasicStroke((2.2 * scale).toFloat())
        g.color = AwtColor(255, 255, 255, 42)
        g.draw(RoundRectangle2D.Float(x0 + 1f, y0 + 1f, phoneW - 2f, phoneH - 2f, outerR, outerR))

        // Inner OLED screen clip
        val prevClip = g.clip
        val screenShape = RoundRectangle2D.Float(x0 + bezel, y0 + bezel, screenImg.width.toFloat(), screenImg.height.toFloat(), innerR, innerR)
        g.clip = screenShape
        g.drawImage(screenImg, pad + bezel, pad + bezel, null)

        // Subtle phone status bar (9:41 + dynamic pill + signal/battery)
        val pillW = (92 * scale).toFloat()
        val pillH = (22 * scale).toFloat()
        g.color = AwtColor(0x14, 0x15, 0x18)
        g.fill(RoundRectangle2D.Float(x0 + (phoneW - pillW) / 2f, y0 + bezel + (10 * scale).toFloat(), pillW, pillH, pillH, pillH))

        g.font = Font("SansSerif", Font.BOLD, (13 * scale).roundToInt())
        g.color = statusInk
        g.drawString("9:41", x0 + bezel + (26 * scale).toFloat(), y0 + bezel + (26 * scale).toFloat())

        // Battery outline + fill on top right
        val batX = x0 + bezel + screenImg.width - (46 * scale).toFloat()
        val batY = y0 + bezel + (16 * scale).toFloat()
        g.stroke = BasicStroke((1.5 * scale).toFloat())
        g.draw(RoundRectangle2D.Float(batX, batY, (22 * scale).toFloat(), (11 * scale).toFloat(), (3 * scale).toFloat(), (3 * scale).toFloat()))
        g.fill(RoundRectangle2D.Float(batX + (2 * scale).toFloat(), batY + (2 * scale).toFloat(), (16 * scale).toFloat(), (7 * scale).toFloat(), (1.5 * scale).toFloat(), (1.5 * scale).toFloat()))

        g.clip = prevClip
        g.dispose()
        return out
    }

    private fun savePng(img: BufferedImage, file: File) {
        file.parentFile?.mkdirs()
        ImageIO.write(img, "png", file)
    }

    // ---- 1. HERO WINDOW (SIMPLE MODE LIGHT + DARK) + README STUDIO HERO + OG CARD ----

    @Test
    fun captureHeroAndReadme() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureHeroVariant(themeMode: ThemeMode, darkBg: DarkBackground, title: String, suffix: String) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            val tmpDir = stageHeroPhotos(app)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val vault = checkNotNull(app.vault)

                val s1 = repo.ensureDefaultSpace("Personal").id
                val life = repo.createContainer("Life", ContainerColor.Coral)
                val daily = repo.createFolder(FolderEntity(name = "Daily", containerId = life))
                repo.createNote(NotePlace.Folder(daily), "Welcome", welcomeNote, "hero-welcome$suffix")
                val heroId = repo.createNote(NotePlace.Folder(daily), "Lisbon Weekend", heroLisbonNote(nights = 3, sunsetDone = false), "hero-lisbon$suffix", isFavorite = true)
                repo.createNote(NotePlace.Folder(daily), "November Budget", budgetNote(), "hero-budget$suffix")

                val vaultId = repo.createContainer("Private Vault", ContainerColor.Violet)
                repo.createNote(NotePlace.Container(vaultId), "Passports & Keys", "# Secrets", Uuid.random().toString())
                vault.encrypt(vaultId, "vault-pass-1".toCharArray())
                vault.lock(vaultId)

                val s2 = repo.createSpace("Work", AccentColor.Blue, "pro@studio.io")
                repo.selectSpace(s2, reopenLastNote = false)
                val clients = repo.createContainer("Clients", ContainerColor.Blue)
                val atlas = repo.createFolder(FolderEntity(name = "Atlas App", containerId = clients))
                repo.createNote(NotePlace.Folder(atlas), "Project Atlas", atlasRoadmapNote, "hero-atlas$suffix")

                val s3 = repo.createSpace("Travel", AccentColor.Violet)
                repo.selectSpace(s3, reopenLastNote = false)
                val trips = repo.createContainer("2026 Trips", ContainerColor.Violet)
                val asia = repo.createFolder(FolderEntity(name = "Asia", containerId = trips))
                repo.createNote(NotePlace.Folder(asia), "Japan & Korea", japanTripNote, "hero-japan$suffix")

                repo.selectSpace(s1, reopenLastNote = false)
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setLastOpenNoteId(heroId)
                repo.noteEditorSession.openNote(heroId)
                app.settle()

                TestScene(width = 2440, height = 1440, density = 2f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("hero lisbon renders ($suffix)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Lisbon Weekend" in it.first } && scene.texts.any { "Weekend stay" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(false)
                    }
                    scene.stepFrames(45, 24L)
                    app.settle()
                    scene.stepFrames(15, 24L)

                    val raw = decodePng(scene.pngAtTheClock())
                    val flushHero = frameMacWindow(
                        raw,
                        isDark = themeMode == ThemeMode.Dark,
                        title = title,
                        backdropColor = null,
                        padX = 0,
                        padTop = 0,
                        padBottom = 0,
                        roundCorners = false,
                    )
                    savePng(flushHero, File(outRoot, "hero-window$suffix.png"))
                    if (themeMode == ThemeMode.Light) {
                        val framed = frameMacWindow(raw, isDark = false, title = title)
                        savePng(makeReadmeStudioHero(framed), File(outRoot, "readme-hero.png"))
                        savePng(makeOgCard(framed), File(outRoot, "og.png"))
                    }
                }
            } finally {
                app.close()
                tmpDir.deleteRecursively()
            }
        }

        captureHeroVariant(ThemeMode.Light, DarkBackground.Graphite, "Noteelus · Lisbon Weekend", "")
        captureHeroVariant(ThemeMode.Dark, DarkBackground.Ink, "Noteelus · Lisbon Weekend", "-dark")
    }

    // ---- 2. SPACES ANIMATED SEQUENCE (PERSONAL -> WORK -> TRAVEL -> PERSONAL, LIGHT + DARK) ----

    @Test
    fun captureSpacesSequence() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureSpacesVariant(slug: String, themeMode: ThemeMode, darkBg: DarkBackground, backdrop: AwtColor) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val vault = checkNotNull(app.vault)

                val s1 = repo.ensureDefaultSpace("Personal").id
                repo.setSpaceDriveAccount(s1, "alex@gmail.com")
                val life = repo.createContainer("Life", ContainerColor.Coral)
                val daily = repo.createFolder(FolderEntity(name = "Daily", containerId = life))
                val budgetId = repo.createNote(NotePlace.Folder(daily), "November Budget", budgetNote(), "sp-budget-$slug", isFavorite = true)
                repo.createNote(NotePlace.Folder(daily), "Welcome", welcomeNote, "sp-welcome-$slug")
                val secretBox = repo.createContainer("Private Vault", ContainerColor.Violet)
                repo.createNote(NotePlace.Container(secretBox), "Keys", "# Keys", Uuid.random().toString())
                vault.encrypt(secretBox, "vault-pass-1".toCharArray())
                vault.lock(secretBox)

                val s2 = repo.createSpace("Work", AccentColor.Blue, "pro@studio.io")
                repo.selectSpace(s2, reopenLastNote = false)
                val clients = repo.createContainer("Clients", ContainerColor.Blue)
                val atlas = repo.createFolder(FolderEntity(name = "Atlas App", containerId = clients))
                val atlasId = repo.createNote(NotePlace.Folder(atlas), "Project Atlas", atlasRoadmapNote, "sp-atlas-$slug", isFavorite = true)
                repo.createNote(NotePlace.Container(clients), "Q4 Brief", "# Q4 Brief\n\nClient kickoff notes.", "sp-brief-$slug")

                val s3 = repo.createSpace("Travel", AccentColor.Violet)
                repo.selectSpace(s3, reopenLastNote = false)
                val trips = repo.createContainer("2026 Trips", ContainerColor.Violet)
                val asia = repo.createFolder(FolderEntity(name = "Routes", containerId = trips))
                val japanId = repo.createNote(NotePlace.Folder(asia), "Japan & Korea", japanTripNote, "sp-japan-$slug", isFavorite = true)
                repo.createNote(NotePlace.Folder(asia), "Lisbon Weekend", lisbonNote, "sp-lisbon-$slug")

                repo.selectSpace(s1, reopenLastNote = false)
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(daily, atlas, asia), setOf(life, clients, trips))
                app.userPreferencesRepository.setLastOpenNoteId(budgetId)
                repo.noteEditorSession.openNote(budgetId)
                app.settle()

                val framesDir = File(outRoot, "frames/$slug").apply { mkdirs() }
                var frameIdx = 0
                fun TestScene.snap(repeat: Int = 1) {
                    val raw = decodePng(pngAtTheClock())
                    val framed = frameMacWindow(
                        raw,
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Spaces",
                        backdropColor = null,
                        padX = 0,
                        padTop = 0,
                        padBottom = 0,
                        roundCorners = false,
                    )
                    repeat(repeat) {
                        savePng(framed, File(framesDir, "frame_${frameIdx.toString().padStart(3, '0')}.png"))
                        frameIdx++
                    }
                }

                TestScene(width = 1830, height = 1080, density = 1.5f) {
                    App(AppConfiguration(1220.dp, 720.dp))
                }.use { scene ->
                    app.waitUntil("spaces Space 1 ready ($slug)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "November Budget" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(true)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(38, 24L)
                    scene.snap(repeat = 14)

                    // Switch to Space 2 (Work · Blue)
                    app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(s2, atlasId)) }
                    app.waitUntil("Space 2 open ($slug)", 10_000) {
                        scene.clockMillis += 20
                        scene.renderFrame()
                        scene.texts.any { "Project Atlas" in it.first }
                    }
                    repeat(10) {
                        scene.clockMillis += 40
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 14)

                    // Switch to Space 3 (Travel · Violet + 3D Map)
                    app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(s3, japanId)) }
                    app.waitUntil("Space 3 open ($slug)", 10_000) {
                        scene.clockMillis += 20
                        scene.renderFrame()
                        scene.texts.any { "Japan 2026" in it.first }
                    }
                    repeat(12) {
                        scene.clockMillis += 40
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 16)

                    // Switch back to Space 1 (Personal) for clean loop
                    app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(s1, budgetId)) }
                    app.waitUntil("Back to Space 1 ($slug)", 10_000) {
                        scene.clockMillis += 20
                        scene.renderFrame()
                        scene.texts.any { "November Budget" in it.first }
                    }
                    repeat(8) {
                        scene.clockMillis += 40
                        scene.renderFrame()
                        scene.snap()
                    }
                }
            } finally {
                app.close()
            }
        }

        captureSpacesVariant("spaces", ThemeMode.Light, DarkBackground.Graphite, AwtColor(0xF2, 0xF0, 0xEA))
        captureSpacesVariant("spaces-dark", ThemeMode.Dark, DarkBackground.Ink, AwtColor(0x16, 0x1B, 0x23))
    }

    // ---- 3. SIMPLE -> LIVE SPLIT VIEW + FORMULAS & CHARTS (LIGHT + DARK) ----

    @Test
    fun captureSplitLiveSequence() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        suspend fun captureSplitVariant(slug: String, themeMode: ThemeMode, darkBg: DarkBackground, backdrop: AwtColor) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            val tmpDir = stageHeroPhotos(app)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Rendered)
                val repo = app.noteRepository
                val vault = checkNotNull(app.vault)

                // Space 1: Personal (with trips, daily life & locked vault for Explorer reveal)
                val s1 = repo.ensureDefaultSpace("Personal").id
                repo.setSpaceDriveAccount(s1, "alex@gmail.com")
                val trips = repo.createContainer("Trips", ContainerColor.Coral)
                val europe = repo.createFolder(FolderEntity(name = "Europe", containerId = trips))
                val packingUuid = Uuid.random().toString()
                val initialText = heroShowcaseNote(nights = 3, sunsetDone = false, packingUuid = packingUuid)
                val noteId = repo.createNote(NotePlace.Folder(europe), "Lisbon Weekend", initialText, "split-lisbon-$slug", isFavorite = true)
                repo.createNote(NotePlace.Folder(europe), "Amalfi Coast", "# Amalfi Coast\n\nPositano cliffside walk & ferry times.", "split-amalfi-$slug")
                repo.createNote(NotePlace.Container(trips), "Packing List", "# Packing List\n\n- [x] Passport\n- [x] Camera", packingUuid)

                val life = repo.createContainer("Life", ContainerColor.Blue)
                val daily = repo.createFolder(FolderEntity(name = "Daily", containerId = life))
                repo.createNote(NotePlace.Folder(daily), "Welcome", welcomeNote, "split-welcome-$slug")
                repo.createNote(NotePlace.Folder(daily), "Apple Tart", "# Apple Tart\n\nCaramelized apples & flaky pastry.", "split-tart-$slug")

                val vaultId = repo.createContainer("Private Vault", ContainerColor.Violet)
                repo.createNote(NotePlace.Container(vaultId), "Passports & Keys", "# Secrets", Uuid.random().toString())
                vault.encrypt(vaultId, "vault-pass-1".toCharArray())
                vault.lock(vaultId)

                // Space 2: Work
                val s2 = repo.createSpace("Work", AccentColor.Blue, "pro@studio.io")
                repo.selectSpace(s2, reopenLastNote = false)
                val studio = repo.createContainer("Studio", ContainerColor.Blue)
                repo.createNote(NotePlace.Container(studio), "Design Notes", "# Design Notes\n\nTypography & spacing tokens.", "split-design-$slug")

                // Space 3: Travel
                val s3 = repo.createSpace("Travel", AccentColor.Violet)
                repo.selectSpace(s3, reopenLastNote = false)
                val trips2026 = repo.createContainer("2026 Trips", ContainerColor.Violet)
                repo.createNote(NotePlace.Container(trips2026), "Japan & Korea", japanTripNote, "split-japan-$slug")

                repo.selectSpace(s1, reopenLastNote = false)
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(europe, daily), setOf(trips, life))
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                val framesDir = File(outRoot, "frames/$slug").apply {
                    deleteRecursively()
                    mkdirs()
                }
                var frameIdx = 0
                fun TestScene.snap(repeat: Int = 1) {
                    val bytes = pngAtTheClock()
                    repeat(repeat) {
                        File(framesDir, "frame_${frameIdx.toString().padStart(3, '0')}.png").writeBytes(bytes)
                        frameIdx++
                    }
                }

                val exitLabel = getString(Res.string.window_control_button_maximize_minimize_composition_screen)
                val exitDescriptions = setOf(
                    exitLabel,
                    "Maximize/Minimize Composition Screen",
                    "Agrandir/Réduire l'écran de composition",
                )

                TestScene(width = 1830, height = 1110, density = 1.5f) {
                    val scope = rememberCoroutineScope()
                    val headerController = remember {
                        PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
                    }
                    val isPaneMaximized by app.noteeManager.isCompositionScreenMaximizedStateFlow.collectAsState()
                    val topBarSlot = remember { DesktopTopBarSlot() }
                    val hostedTopBar = if (!isPaneMaximized) topBarSlot.content else null
                    val effectiveTitleBarHeight = if (hostedTopBar != null) MacUnifiedTitleBarHeight else MacTitleBarHeight

                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().padding(top = effectiveTitleBarHeight)) {
                            CompositionLocalProvider(
                                LocalWindowTitleBarHostsMaximizedNoteHeader provides true,
                                LocalDesktopTopBarSlot provides topBarSlot,
                            ) {
                                App(AppConfiguration(1220.dp, 740.dp))
                            }
                        }
                        NoteeTheme(
                            themeMode = themeMode,
                            darkBackground = darkBg,
                            accent = AccentColor.Coral,
                        ) {
                            MacTitleBar(
                                isAlwaysOnTop = false,
                                onTogglePin = {},
                                height = effectiveTitleBarHeight,
                                centerContent = hostedTopBar,
                                leftContent = {
                                    Row(
                                        modifier = Modifier.width(76.dp).padding(start = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(Modifier.size(12.dp).background(Color(0xFFFF5F57), CircleShape))
                                        Box(Modifier.size(12.dp).background(Color(0xFFFEBC2E), CircleShape))
                                        Box(Modifier.size(12.dp).background(Color(0xFF28C840), CircleShape))
                                    }
                                    if (isPaneMaximized) {
                                        PaneNoteHeader(headerController)
                                    }
                                },
                                beforePin = {
                                    if (isPaneMaximized) {
                                        TitleBarExitFullScreenPretty(onExit = app.noteeManager::toggleIsCompositionScreenMaximized)
                                        Spacer(Modifier.width(2.dp))
                                    }
                                },
                                onLock = {},
                            )
                        }
                    }
                }.use { scene ->
                    app.waitUntil("split note rendered ($slug)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        app.noteeManager.isLayoutRestored &&
                            app.noteeManager.isCompositionScreenMaximizedStateFlow.value &&
                            scene.texts.any { "Lisbon Weekend" in it.first } &&
                            scene.texts.any { "Weekend stay" in it.first }
                    }
                    // 1. Start in clean Full Screen Pretty View (frame_004 is the website poster)
                    scene.stepFrames(24, 24L)
                    scene.snap(repeat = 14)

                    // 2. Live interaction right in Full Screen Pretty View (tick sunset + step nights)
                    val edits = listOf(
                        heroShowcaseNote(nights = 3, sunsetDone = true, packingUuid = packingUuid),
                        heroShowcaseNote(nights = 4, sunsetDone = true, packingUuid = packingUuid),
                    )
                    for ((idx, txt) in edits.withIndex()) {
                        app.ui {
                            app.noteRepository.noteEditorSession.edit(app.bufferId) {
                                it.copy(text = txt)
                            }
                        }
                        app.settle()
                        repeat(4) {
                            scene.clockMillis += 40
                            scene.renderFrame()
                            scene.snap()
                        }
                        scene.snap(repeat = if (idx == 0) 8 else 10)
                    }

                    // 3. Smooth scroll down to show Plan table, live Budget table, and Packing List link, then scroll back up
                    val downWeights = List(16) { i ->
                        val t = (i + 1) / 16.0
                        val prev = i / 16.0
                        val easeT = t * t * (3.0 - 2.0 * t)
                        val easePrev = prev * prev * (3.0 - 2.0 * prev)
                        (easeT - easePrev).toFloat()
                    }
                    val totalWheelUnits = 52.0f
                    for (w in downWeights) {
                        scene.wheelAt(18f, 560f, deltaY = totalWheelUnits * w)
                        scene.clockMillis += 40
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 14)

                    val upWeights = List(12) { i ->
                        val t = (i + 1) / 12.0
                        val prev = i / 12.0
                        val easeT = t * t * (3.0 - 2.0 * t)
                        val easePrev = prev * prev * (3.0 - 2.0 * prev)
                        (easeT - easePrev).toFloat()
                    }
                    for (w in upWeights) {
                        scene.wheelAt(18f, 560f, deltaY = -56.0f * w)
                        scene.clockMillis += 40
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.hoverAt(10f, 10f)
                    scene.snap(repeat = 4)

                    // 4. Hover the title-bar exit button, then switch to Pretty View + Explorer sidebar
                    val exitBounds = scene.boundsOf { node ->
                        node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it in exitDescriptions } == true
                    }
                    if (exitBounds != null) {
                        scene.hoverAt(exitBounds.center.x, exitBounds.center.y)
                        repeat(5) {
                            scene.clockMillis += 40
                            scene.renderFrame()
                            scene.snap()
                        }
                        scene.hoverAt(10f, 10f)
                    }
                    app.ui {
                        app.noteeManager.setLayoutMode(LayoutMode.Advanced)
                        app.noteeManager.setFirstScreenToFold(true)
                        app.noteeManager.setExplorerOpen(false)
                    }
                    repeat(12) {
                        scene.clockMillis += 36
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 26)

                    // 5. Open Explorer tree briefly near the end
                    app.ui { app.noteeManager.setExplorerOpen(true) }
                    repeat(12) {
                        scene.clockMillis += 36
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 14)

                    // 6. Brief Editor / Split View peek at the very end
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(false)
                    }
                    repeat(12) {
                        scene.clockMillis += 36
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 12)

                    // 7. Reset note state and return smoothly to Full Screen Pretty View to close the loop
                    app.ui {
                        app.noteRepository.noteEditorSession.edit(app.bufferId) {
                            it.copy(text = heroShowcaseNote(nights = 3, sunsetDone = false, packingUuid = packingUuid))
                        }
                    }
                    app.settle()
                    app.ui { app.noteeManager.setLayoutMode(LayoutMode.Rendered) }
                    repeat(10) {
                        scene.clockMillis += 36
                        scene.renderFrame()
                        scene.snap()
                    }
                    scene.snap(repeat = 6)
                }
            } finally {
                app.close()
                tmpDir.deleteRecursively()
            }
        }

        captureSplitVariant("split", ThemeMode.Light, DarkBackground.Graphite, AwtColor(0xF2, 0xF0, 0xEA))
        captureSplitVariant("split-dark", ThemeMode.Dark, DarkBackground.Ink, AwtColor(0x16, 0x1B, 0x23))
    }

    // ---- 4. OFFLINE 3D GLOBE & 2D BLUEPRINT JOURNEY MAPS (LIGHT + DARK) ----

    @Test
    fun captureMapsAndStills() = runBlocking {
        if (!shouldRun()) return@runBlocking
        NoteeMapWorldData.load()

        val japanStops = listOf(
            NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-04-01", transport = NoteeMapTransport.Flight, note = "CDG evening flight", bodyLineIndex = 0),
            NoteeMapStop("Tokyo", 35.6762, 139.6503, iso = "JP", date = "2026-04-02", transport = NoteeMapTransport.Land, note = "Yanaka & blossoms", bodyLineIndex = 1),
            NoteeMapStop("Hakone", 35.2324, 139.1069, iso = "JP", date = "2026-04-05", transport = NoteeMapTransport.Land, note = "Ryokan facing Fuji", bodyLineIndex = 2),
            NoteeMapStop("Kyoto", 35.0116, 135.7681, iso = "JP", date = "2026-04-07", transport = NoteeMapTransport.Land, note = "Fushimi Inari dawn", bodyLineIndex = 3),
            NoteeMapStop("Seoul", 37.5665, 126.9780, iso = "KR", date = "2026-04-12", transport = NoteeMapTransport.Flight, note = "Bukchon Hanok", bodyLineIndex = 4),
        )
        val japanStats = computeNoteeMapStats(japanStops)
        val japanStepUis = japanStops.mapIndexed { i, s -> NoteeMapStepUiState(s, japanStats.cumulativeKm[i], japanStats.legKm[i], emptyList()) }

        val europeStops = listOf(
            NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-06-02", transport = NoteeMapTransport.Land, note = "Gare de Lyon TGV", bodyLineIndex = 0),
            NoteeMapStop("Zurich", 47.3769, 8.5417, iso = "CH", date = "2026-06-03", transport = NoteeMapTransport.Land, note = "Lake promenade", bodyLineIndex = 1),
            NoteeMapStop("Milan", 45.4642, 9.1900, iso = "IT", date = "2026-06-05", transport = NoteeMapTransport.Land, note = "Gotthard pass", bodyLineIndex = 2),
            NoteeMapStop("Rome", 41.9028, 12.4964, iso = "IT", date = "2026-06-08", transport = NoteeMapTransport.Land, note = "Forum golden hour", bodyLineIndex = 3),
            NoteeMapStop("Barcelona", 41.3874, 2.1686, iso = "ES", date = "2026-06-13", transport = NoteeMapTransport.Boat, note = "Overnight ferry", bodyLineIndex = 4),
        )
        val europeStats = computeNoteeMapStats(europeStops)
        val europeStepUis = europeStops.mapIndexed { i, s -> NoteeMapStepUiState(s, europeStats.cumulativeKm[i], europeStats.legKm[i], emptyList()) }

        fun captureMapsVariant(isDark: Boolean, framesSlug: String, still3dName: String, still2dName: String, backdrop: AwtColor) {
            val uiKind = mutableStateOf("3d")
            val uiTitle = mutableStateOf("Japan & Korea 2026")
            val uiSteps = mutableStateOf(japanStepUis)
            val uiStats = mutableStateOf(japanStats)
            val uiView = mutableStateOf<NoteeMapView?>(NoteeMapView(lat = 28f, lon = 48f, zoom = 0.96f))

            val framesDir = File(outRoot, "frames/$framesSlug").apply { mkdirs() }
            var frameIdx = 0

            TestScene(width = 1520, height = 880, density = 2f) {
                val kind = uiKind.value
                val view = uiView.value
                NoteeTheme(
                    themeMode = if (isDark) ThemeMode.Dark else ThemeMode.Light,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        NoteeMap(
                            uiState = NoteeMapUiState(
                                itemKey = "showcase-map-$kind-$isDark",
                                title = uiTitle.value,
                                kind = kind,
                                height = 376,
                                style = NoteeMapStyle.Dots,
                                accentColor = Color(0xFFFF8169),
                                unit = NoteeMapUnit.Km,
                                showTimeline = true,
                                timelineMode = NoteeMapTimelineMode.Minimal,
                                showRoute = true,
                                showVisited = true,
                                showGraticule = true,
                                showShadow = true,
                                savedView = view,
                                steps = uiSteps.value,
                                stats = uiStats.value,
                            ),
                        )
                    }
                }
            }.use { scene ->
                fun snap(repeat: Int = 1) {
                    val raw = decodePng(scene.pngAtTheClock())
                    repeat(repeat) {
                        savePng(raw, File(framesDir, "frame_${frameIdx.toString().padStart(3, '0')}.png"))
                        frameIdx++
                    }
                }

                // 3D globe in current theme
                scene.stepFrames(20, 24L)
                for (i in 0 until 32) {
                    val t = i / 31f
                    val smooth = (1f - cos(t * Math.PI.toFloat())) * 0.5f
                    uiView.value = NoteeMapView(
                        lat = 28f + 7f * smooth,
                        lon = 48f + 86f * smooth,
                        zoom = 0.96f + 0.16f * sin(t * Math.PI.toFloat() * 0.7f),
                    )
                    scene.stepFrames(3, 24L)
                    if (i == 24) {
                        savePng(decodePng(scene.pngAtTheClock()), File(outRoot, still3dName))
                    }
                    snap(repeat = if (i == 31) 10 else 1)
                }

                // Switch cleanly to 2D Blueprint in the same theme on Europe Rail
                uiKind.value = "2d"
                uiTitle.value = "Europe Rail 2026"
                uiSteps.value = europeStepUis
                uiStats.value = europeStats
                uiView.value = NoteeMapView(lat = 45.0f, lon = 5.5f, zoom = 3.4f)
                scene.stepFrames(24, 24L)

                for (i in 0 until 30) {
                    val t = i / 29f
                    val smooth = (1f - cos(t * Math.PI.toFloat())) * 0.5f
                    uiView.value = NoteeMapView(
                        lat = 45.0f - 1.2f * smooth,
                        lon = 5.5f + 2.5f * smooth,
                        zoom = 3.4f + 0.8f * smooth,
                    )
                    scene.stepFrames(3, 24L)
                    if (i == 18) {
                        savePng(decodePng(scene.pngAtTheClock()), File(outRoot, still2dName))
                    }
                    snap(repeat = if (i == 29) 10 else 1)
                }
            }
        }

        captureMapsVariant(false, "maps", "comp-map-3d.png", "comp-map-2d.png", AwtColor(0xF2, 0xF0, 0xEA))
        captureMapsVariant(true, "maps-dark", "comp-map-3d-dark.png", "comp-map-2d-dark.png", AwtColor(0x16, 0x1B, 0x23))
    }

    // ---- 5. ENCRYPTED VAULT & UNIFIED FILES GALLERY (LIGHT + DARK) ----

    @Test
    fun captureVaultAndGallery() = runBlocking {
        if (!shouldRun()) return@runBlocking

        suspend fun captureVaultVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)
            try {
                app.configureEnglish(themeMode, darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val vault = checkNotNull(app.vault)
                val s1 = repo.ensureDefaultSpace("Personal").id
                val travel = repo.createContainer("Travel", ContainerColor.Blue)
                val docs = repo.createFolder(FolderEntity(name = "Documents", containerId = travel))
                val specId = repo.createNote(NotePlace.Folder(docs), "Trip & Papers", "# Trip & Papers\n\nKeep passports, booking references, and personal notes safely locked on your device.", "v-arch-$outName")

                val finance = repo.createContainer("Finance", ContainerColor.Green)
                repo.createNote(NotePlace.Container(finance), "Tax Filing", "# Tax Filing\n\nAll receipts verified.", Uuid.random().toString())
                vault.encrypt(finance, "vault-pass-1".toCharArray())

                val secretId = repo.createContainer("Private Vault", ContainerColor.Violet)
                repo.createNote(NotePlace.Container(secretId), "Hidden Note", "# Secret", Uuid.random().toString())
                vault.encrypt(secretId, "vault-pass-1".toCharArray())
                vault.lock(secretId)

                val lockedEntity = checkNotNull(repo.getContainerById(secretId).first())
                app.userPreferencesRepository.setActiveSpaceId(s1)
                app.userPreferencesRepository.setExplorerOpenFolderIds(setOf(docs), setOf(travel, finance))
                app.userPreferencesRepository.setLastOpenNoteId(specId)
                repo.noteEditorSession.openNote(specId)
                app.settle()

                TestScene(width = 1920, height = 1240, density = 2f) {
                    App(AppConfiguration(960.dp, 620.dp))
                }.use { scene ->
                    app.waitUntil("vault note ready ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Trip & Papers" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(true)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(40, 24L)
                    app.containerDialogs?.unlock(lockedEntity)
                    app.waitUntil("unlock dialog shown ($outName)", 10_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.textFields.isNotEmpty()
                    }
                    scene.stepFrames(20, 24L)
                    val vaultImg = frameMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Private Lock",
                        backdropColor = null,
                        padX = 0,
                        padTop = 0,
                        padBottom = 0,
                        roundCorners = false,
                    )
                    savePng(vaultImg, File(outRoot, outName))
                }
            } finally {
                app.close()
            }
        }

        captureVaultVariant("comp-vault.png", ThemeMode.Light, DarkBackground.Graphite)
        captureVaultVariant("comp-vault-dark.png", ThemeMode.Dark, DarkBackground.Ink)

        fun captureGalleryVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground) {
            val tmpDir = Files.createTempDirectory("showcase-gallery").toFile()
            try {
                var ts = 1_763_000_000_000L
                fun copyFrom(dir: File, srcName: String, displayName: String, notes: Int, legend: String, sealed: Boolean = false): GalleryFile {
                    ts -= 3_600_000
                    val target = File(tmpDir, "${Uuid.random()}.${displayName.substringAfterLast('.')}")
                    File(dir, srcName).copyTo(target, overwrite = true)
                    return GalleryFile(
                        storedName = target.name,
                        path = target.path,
                        kind = galleryKindOf(target.name),
                        name = displayName,
                        description = null,
                        legends = listOf(legend),
                        size = target.length(),
                        noteCount = notes,
                        addedAtMillis = ts,
                        isSealed = sealed,
                        notes = List(notes) { i -> GalleryNote(i + 1L, listOf("Lisbon Weekend", "Apple Tart", "Japan & Korea", "November Budget")[i % 4]) },
                    )
                }

                fun synthMedia(name: String, sizeBytes: Long, notes: Int, legend: String): GalleryFile {
                    ts -= 3_600_000
                    val stored = "${Uuid.random()}.${name.substringAfterLast('.')}"
                    return GalleryFile(
                        storedName = stored, path = File(tmpDir, stored).path, kind = galleryKindOf(stored),
                        name = name, description = null, legends = listOf(legend),
                        size = sizeBytes, noteCount = notes, addedAtMillis = ts, isSealed = false,
                        notes = listOf(GalleryNote(20L, "Daily Notes")),
                    )
                }

                val videoPosterImg = ImageIO.read(File(showcaseFilesDir, "video-poster.jpg")).toComposeImageBitmap()

                val galleryFiles = listOf(
                    copyFrom(demoFilesDir, "lisbonne.png", "lisbon-sunset.png", 3, "Lisbon sunset over the Tagus"),
                    copyFrom(showcaseFilesDir, "alpine-lake.jpg", "alpine-lake.jpg", 2, "Alpine lake morning"),
                    copyFrom(demoFilesDir, "chargement.mp4", "ocean-waves.mp4", 2, "Ocean waves clip"),
                    copyFrom(demoFilesDir, "tarte.png", "apple-tart.png", 2, "Caramelized apple tart"),
                    copyFrom(demoFilesDir, "tram.gif", "yellow-tram.gif", 1, "Yellow tram arriving at station"),
                    copyFrom(demoFilesDir, "reservation-hotel.pdf", "hotel-booking.pdf", 4, "Alfama booking confirmation"),
                    copyFrom(showcaseFilesDir, "kyoto-torii.jpg", "kyoto-torii.jpg", 3, "Fushimi Inari trail"),
                    synthMedia("voice-memo.m4a", 2_450_000, 1, "Weekly voice memo"),
                    copyFrom(demoFilesDir, "tram.png", "tram-28-lisbon.png", 2, "Tram 28 in Lisbon"),
                )

                val state = NoteFilesGalleryState(
                    load = { GallerySide.Library(galleryFiles) },
                    legend = MutableStateFlow("All Files"),
                    poster = { _, _ -> VideoPoster(videoPosterImg, 640, 360, 3_000) },
                )
                val library = GalleryLibrary(onGoToNote = {}, openNote = GalleryLibrary.OpenNote(null))

                TestScene(width = 1920, height = 1280, density = 2f) {
                    CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(960.dp, 640.dp)) {
                        NoteeTheme(themeMode = themeMode, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                                NoteFilesGalleryDialog(
                                    state = remember { state },
                                    onBack = {}, onClose = {}, onAdd = {}, onNewFiles = {},
                                    hasAPointer = true,
                                    takesKeysAtOnce = true,
                                    library = library,
                                )
                            }
                        }
                    }
                }.use { scene ->
                    scene.stepFrames(24, 30L)
                    state.toggle(galleryFiles[0])
                    state.toggle(galleryFiles[5])
                    scene.stepFrames(20, 30L)
                    val framed = frameMacWindow(
                        decodePng(scene.pngAtTheClock()),
                        isDark = themeMode == ThemeMode.Dark,
                        title = "Noteelus · Media Gallery",
                        backdropColor = null,
                        padX = 0,
                        padTop = 0,
                        padBottom = 0,
                        roundCorners = false,
                    )
                    savePng(framed, File(outRoot, outName))
                }
            } finally {
                tmpDir.deleteRecursively()
            }
        }

        captureGalleryVariant("comp-files-gallery.png", ThemeMode.Light, DarkBackground.Graphite)
        captureGalleryVariant("comp-files-gallery-dark.png", ThemeMode.Dark, DarkBackground.Ink)
    }

    // ---- 6. LIGHT PAPER & DARK INK THEMES + MOBILE PHONE VIEW (LIGHT + DARK BACKDROPS) ----

    @Test
    fun captureThemesAndMobile() = runBlocking {
        if (!shouldRun()) return@runBlocking

        // A. Light Paper + Dark Ink 2-window comparison on Light Paper (#F2F0EA) and Dark Ink (#161B23) backdrops
        data class ThemeSpec(val label: String, val mode: ThemeMode, val darkBg: DarkBackground, val accent: AccentColor)
        val specs = listOf(
            ThemeSpec("Light", ThemeMode.Light, DarkBackground.Graphite, AccentColor.Coral),
            ThemeSpec("Dark · Ink", ThemeMode.Dark, DarkBackground.Ink, AccentColor.Coral),
        )
        val themeShots = mutableListOf<Pair<ThemeSpec, BufferedImage>>()
        for (spec in specs) {
            val app = EditorTestApp(autosaveDebounceMillis = 60_000)
            val tmpDir = stageHeroPhotos(app)
            try {
                app.configureEnglish(spec.mode, spec.darkBg, LayoutMode.Advanced)
                val repo = app.noteRepository
                val sId = repo.ensureDefaultSpace("Personal").id
                repo.setSpaceAccentColor(sId, spec.accent)
                val folder = repo.createFolder(FolderEntity(name = "Trips"))
                val noteId = repo.createNote(NotePlace.Folder(folder), "Lisbon Weekend", heroLisbonNote(nights = 3, sunsetDone = true), "th-${spec.label}")
                app.userPreferencesRepository.setActiveSpaceId(sId)
                app.userPreferencesRepository.setLastOpenNoteId(noteId)
                repo.noteEditorSession.openNote(noteId)
                app.settle()

                TestScene(width = 1640, height = 1260, density = 2f) {
                    App(AppConfiguration(820.dp, 630.dp))
                }.use { scene ->
                    app.waitUntil("theme ${spec.label} ready", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Lisbon Weekend" in it.first }
                    }
                    app.ui {
                        app.noteeManager.setExplorerOpen(false)
                        app.noteeManager.setFirstScreenToFold(true)
                    }
                    scene.stepFrames(28, 24L)
                    themeShots += spec to decodePng(scene.pngAtTheClock())
                }
            } finally {
                app.close()
                tmpDir.deleteRecursively()
            }
        }

        fun renderThemesPair(outName: String, backdrop: AwtColor) {
            val gridW = 1680
            val gridH = 1120
            val grid = BufferedImage(gridW, gridH, BufferedImage.TYPE_INT_RGB)
            val g = grid.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.color = backdrop
            g.fillRect(0, 0, gridW, gridH)

            val (lightSpec, lightImg) = themeShots[0]
            val (darkSpec, darkImg) = themeShots[1]
            val lightCard = frameMacWindow(lightImg, isDark = false, title = "Noteelus · ${lightSpec.label}", padX = 28, padTop = 20, padBottom = 34)
            val darkCard = frameMacWindow(darkImg, isDark = true, title = "Noteelus · ${darkSpec.label}", padX = 28, padTop = 20, padBottom = 34)
            val cardW = 980
            val cardH = (lightCard.height.toDouble() / lightCard.width * cardW).roundToInt()
            g.drawImage(lightCard, 36, 24, cardW, cardH, null)
            g.drawImage(darkCard, gridW - cardW - 36, gridH - cardH - 24, cardW, cardH, null)
            g.dispose()
            savePng(grid, File(outRoot, outName))
        }

        renderThemesPair("comp-themes.png", AwtColor(0xF2, 0xF0, 0xEA))
        renderThemesPair("comp-themes-dark.png", AwtColor(0x16, 0x1B, 0x23))

        // B. Mobile View (390x780 @ 2x density, Light + Dark Ink)
        suspend fun captureMobileVariant(outName: String, themeMode: ThemeMode, darkBg: DarkBackground, backdrop: AwtColor, statusInk: AwtColor) {
            val tmpMobDir = Files.createTempDirectory("showcase-mobile").toFile()
            val mApp = EditorTestApp(autosaveDebounceMillis = 60_000)
            try {
                mApp.configureEnglish(themeMode, darkBg)
                mApp.fileStorageManager.folder = tmpMobDir.path
                val repo = mApp.noteRepository
                val lisbonBytes = File(demoFilesDir, "lisbonne.png").readBytes()
                val imgUuid = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
                File(tmpMobDir, imgUuid).writeBytes(lisbonBytes)
                mApp.fileStorageManager.files["${tmpMobDir.path}/$imgUuid"] = lisbonBytes

                val mobileNote = """
                    # Lisbon Weekend

                    ![Lisbon sunset]($imgUuid){w=100%}

                    ::var[Departure]{flight="Thu Mar 12 · 07:05"}
                    ::var[Travelers]{guests=2}

                    - [x] Book Alfama guesthouse
                    - [x] Load 24h transit card
                    - [ ] Sunset at Miradouro
                """.trimIndent()

                val s1 = repo.ensureDefaultSpace("Personal").id
                val folder = repo.createFolder(FolderEntity(name = "Trips"))
                val noteId = repo.createNote(NotePlace.Folder(folder), "Lisbon Weekend", mobileNote, "mob-lisbon-$outName")
                mApp.userPreferencesRepository.setActiveSpaceId(s1)
                repo.noteEditorSession.openNote(noteId)
                mApp.settle()

                TestScene(width = 780, height = 1520, density = 2f) {
                    val floatingBarState = remember { PrettyViewFloatingBarState() }
                    CompositionLocalProvider(
                        LocalAppConfiguration provides AppConfiguration(390.dp, 760.dp),
                        LocalPaneIsTouch provides true,
                        LocalPrettyViewFloatingBarState provides floatingBarState,
                    ) {
                        NoteeTheme(themeMode = themeMode, darkBackground = darkBg) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                                Column(Modifier.fillMaxSize()) {
                                    Box(Modifier.fillMaxWidth().height(38.dp).background(Notee.colors.cardBg))
                                    Box(Modifier.weight(1f).fillMaxWidth()) {
                                        CompositionScreen(
                                            compositionUiState = mApp.compositionViewModel.compositionUiState.copy(
                                                windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
                                                noteHeader = null,
                                            ),
                                            isTouch = true,
                                        )
                                    }
                                }
                                PrettyViewFloatingIslands(
                                    state = floatingBarState,
                                    actionBarUiState = mApp.sharedComponentViewModel.actionBarUiState,
                                    modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
                                )
                            }
                        }
                    }
                }.use { scene ->
                    mApp.waitUntil("mobile lisbon renders ($outName)", 15_000) {
                        scene.clockMillis += 16
                        scene.renderFrame()
                        scene.texts.any { "Lisbon Weekend" in it.first }
                    }
                    scene.stepFrames(40, 28L)
                    mApp.settle()
                    scene.stepFrames(15, 24L)
                    val phoneFramed = framePhoneWindow(decodePng(scene.pngAtTheClock()), backdrop = backdrop, statusInk = statusInk)
                    savePng(phoneFramed, File(outRoot, outName))
                }
            } finally {
                mApp.close()
                tmpMobDir.deleteRecursively()
            }
        }

        captureMobileVariant("comp-mobile.png", ThemeMode.Light, DarkBackground.Graphite, AwtColor(0xF2, 0xF0, 0xEA), AwtColor(0x1C, 0x1C, 0x1E))
        captureMobileVariant("comp-mobile-dark.png", ThemeMode.Dark, DarkBackground.Ink, AwtColor(0x16, 0x1B, 0x23), AwtColor(0xEC, 0xEF, 0xF4))
    }
}
