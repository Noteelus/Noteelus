package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.writeColourGif
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_menu_rotate
import noteelus.composeapp.generated.resources.composition_picture_open_large
import noteelus.composeapp.generated.resources.composition_picture_small
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_ratio_original
import org.jetbrains.compose.resources.getString
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// The large view, the original proportions and the pill of the sizes, drawn by the app for the owner
// to look at (docs/design/pictures-large.md), in both themes, at a desktop's and a phone's width, at
// a Retina density and in French. Written to docs/design/pictures-large; asserts nothing
class PicturesLargePicturesTest {

    private val out = File("../docs/design/pictures-large").apply { mkdirs() }
    private val folder = Files.createTempDirectory("pictures-large").toFile()
    private val locale = Locale.getDefault()
    private val app = EditorTestApp()
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

    @BeforeTest
    fun french() {
        Locale.setDefault(Locale.FRANCE)
        app.fileStorageManager.folder = folder.path
        write("paysage.jpg", landscape(1600, 1000))
        write("tour.jpg", portrait(900, 1400))
        write("panorama.jpg", panorama(2400, 560))
        write("carre.jpg", landscape(1000, 1000))
        write("recu.jpg", receipt(900, 1200))
        val gif = File(folder, "tram.gif")
        writeColourGif(gif, width = 480, height = 270)
        app.fileStorageManager.files["${folder.path}/tram.gif"] = gif.readBytes()
        app.fileStorageManager.files["${folder.path}/tram.mp4"] = byteArrayOf(1)
        app.videoPlayer.posterImage = landscape(1280, 720).toComposeImageBitmap()
    }

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        app.close()
        folder.deleteRecursively()
    }

    private fun write(name: String, image: BufferedImage) {
        val file = File(folder, name)
        ImageIO.write(image, "jpg", file)
        app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
    }

    // ---- THE PICTURES THE NOTES SHOW ----

    private fun canvas(width: Int, height: Int, draw: java.awt.Graphics2D.() -> Unit) = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            draw()
            dispose()
        }
    }

    // An evening over the hills
    private fun landscape(width: Int, height: Int) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x6FA8DC), 0f, height * 0.75f, Color(0xF7C59F))
        fillRect(0, 0, width, height)
        color = Color(0xF29B38)
        fill(Ellipse2D.Float(width * 0.66f, height * 0.33f, width * 0.13f, width * 0.13f))
        color = Color(0x3D5A4C)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.75); curveTo(width * 0.25, height * 0.55, width * 0.45, height * 0.86, width * 0.69, height * 0.69)
            curveTo(width * 0.83, height * 0.6, width * 0.92, height * 0.65, width.toDouble(), height * 0.62); lineTo(width.toDouble(), height.toDouble()); lineTo(0.0, height.toDouble()); closePath()
        })
        color = Color(0x2C4237)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.89); curveTo(width * 0.33, height * 0.79, width * 0.62, height * 0.94, width.toDouble(), height * 0.83); lineTo(width.toDouble(), height.toDouble()); lineTo(0.0, height.toDouble()); closePath()
        })
    }

    // A tower against a morning sky
    private fun portrait(width: Int, height: Int) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x2E4A7D), 0f, height.toFloat(), Color(0xE9B87A))
        fillRect(0, 0, width, height)
        color = Color(0xD9CBB0)
        fillRect((width * 0.38).toInt(), (height * 0.22).toInt(), (width * 0.24).toInt(), height)
        color = Color(0xB8A88C)
        fill(Path2D.Float().apply { moveTo(width * 0.34, height * 0.23); lineTo(width * 0.5, height * 0.08); lineTo(width * 0.66, height * 0.23); closePath() })
        color = Color(0x5B4A3A)
        for (row in 0 until 6) fillRect((width * 0.47).toInt(), (height * (0.3 + row * 0.1)).toInt(), (width * 0.06).toInt(), (height * 0.05).toInt())
    }

    // The sea along a coast, very wide
    private fun panorama(width: Int, height: Int) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x9CC6E8), 0f, height * 0.55f, Color(0xFBE3C2))
        fillRect(0, 0, width, height)
        color = Color(0x3C7FA6)
        fillRect(0, (height * 0.6).toInt(), width, height)
        color = Color(0x6B8F5E)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.6); curveTo(width * 0.2, height * 0.4, width * 0.35, height * 0.55, width * 0.5, height * 0.6)
            lineTo(0.0, height * 0.6); closePath()
        })
    }

    // A white receipt, almost the colour of the light backdrop
    private fun receipt(width: Int, height: Int) = canvas(width, height) {
        color = Color(0xFDFDFC)
        fillRect(0, 0, width, height)
        color = Color(0xC9C9C6)
        for (row in 0 until 14) fillRect((width * 0.12).toInt(), (height * (0.12 + row * 0.055)).toInt(), (width * (if (row % 3 == 2) 0.4 else 0.7)).toInt(), (height * 0.012).toInt())
    }

    // ---- THE SCENES ----

    private var notes = 0

    private suspend fun open(note: String) {
        notes++
        val (explorer, opened) = app.folder("Dossier $notes", "Note $notes" to note)
        app.ui { app.clickNote(explorer, opened[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the pictures are read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun TestScene.settled() = repeat(10) { clockMillis += 150; renderFrame(); Thread.sleep(60) }

    private fun TestScene.save(name: String) {
        settled()
        File(out, "$name.png").writeBytes(pngAtTheClock())
    }

    private suspend fun shoot(
        note: String,
        mode: ThemeMode,
        width: Int,
        height: Int,
        isTouch: Boolean = false,
        test: suspend TestScene.() -> Unit,
    ) {
        open(note)
        val density = 2f
        val window = object : WindowInfo {
            override val isWindowFocused get() = true
            override val containerSize get() = IntSize((width * density).toInt(), (height * density).toInt())
        }
        TestScene((width * density).toInt(), (height * density).toInt(), density) {
            Pane(mode, isTouch, window)
        }.use { scene ->
            app.settle()
            scene.settled()
            scene.test()
        }
    }

    @Composable
    private fun Pane(mode: ThemeMode, isTouch: Boolean, window: WindowInfo) {
        CompositionLocalProvider(LocalUriHandler provides handler, LocalWindowInfo provides window) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch)
            }
        }
    }

    private val tour = listOf(
        "Lisbonne, le premier soir.",
        "",
        "![Le soir sur les collines de l'Alentejo](paysage.jpg)",
        "",
        "![La tour de Belém au matin](tour.jpg)",
        "",
        "![Le tram 28 dans la montée](tram.gif){w=66%}",
        "",
        "![Le tram, filmé du belvédère](tram.mp4){w=66%}",
    ).joinToString("\n")

    private suspend fun TestScene.openTheFirst(at: Offset) {
        clickAt(at.x, at.y)
        val large = getString(Res.string.composition_large_view)
        app.waitUntil("the large view opens") { renderFrame(); boundsOf(described(large)) != null }
    }

    // A phone: a tap on the picture shows its controls; the « Agrandir » button among them opens it large
    private suspend fun TestScene.tapAndOpenLarge(at: Offset) {
        touch(listOf(at, at))
        val open = getString(Res.string.composition_picture_open_large)
        app.waitUntil("the button shows") { clockMillis += 100; renderFrame(); boundsOf(described(open)) != null }
        settled()
        val button = checkNotNull(boundsOf(described(open)))
        touch(listOf(button.center, button.center))
        val large = getString(Res.string.composition_large_view)
        app.waitUntil("the large view opens") { renderFrame(); boundsOf(described(large)) != null }
    }

    // A tap or a click where the first picture is: under the line of text at the top
    private fun TestScene.onTheFirst(): Offset {
        val line = texts.first { it.first.startsWith("Lisbonne") }.second
        return Offset(line.left + 120f, line.bottom + 120f)
    }

    // ---- THE LARGE VIEW ----

    @Test
    fun theLargeViewOfALandscapeAPortraitAGifAndAVideo() = runBlocking {
        for ((theme, mode) in themes) {
            shoot(tour, mode, 900, 600) {
                openTheFirst(onTheFirst())
                save("large-landscape-first-$theme")
                pressKey(Key.DirectionRight)
                save("large-portrait-$theme")
                pressKey(Key.DirectionRight)
                hoverAt(450f * 2, 300f * 2)
                save("large-gif-$theme")
                pressKey(Key.DirectionRight)
                hoverAt(450f * 2, 300f * 2)
                save("large-video-last-$theme")
            }
            shoot(tour, mode, 390, 760, isTouch = true) {
                tapAndOpenLarge(onTheFirst())
                save("large-phone-landscape-$theme")
                pressKey(Key.DirectionRight)
                save("large-phone-portrait-$theme")
                pressKey(Key.DirectionRight)
                pressKey(Key.DirectionRight)
                save("large-phone-video-$theme")
            }
            // A white picture on the light backdrop must still read as a picture
            shoot("Lisbonne, le premier soir.\n\n![Le reçu du café](recu.jpg)", mode, 900, 600) {
                openTheFirst(onTheFirst())
                save("large-white-$theme")
            }
        }
    }

    // The controls a finger's tap shows on a phone, « Agrandir » among them
    @Test
    fun theControlsAFingersTapShowsOnAPhone() = runBlocking {
        val cases = listOf(
            "phone-controls-picture" to "![Le soir](paysage.jpg){w=66%}",
            "phone-controls-gif" to "![Le tram](tram.gif){w=40%}",
            "phone-controls-video" to "![Le tram](tram.mp4){w=66%}",
        )
        for ((theme, mode) in themes) {
            for ((name, embed) in cases) shoot(around(embed), mode, 390, 760, isTouch = true) {
                val line = texts.first { it.first.startsWith("Lisbonne") }.second
                val at = Offset(line.left + 60f, line.bottom + 220f)
                touch(listOf(at, at))
                val open = getString(Res.string.composition_picture_open_large)
                app.waitUntil("the button shows") { clockMillis += 100; renderFrame(); boundsOf(described(open)) != null }
                save("$name-$theme")
            }
        }
    }

    // ---- THE ORIGINAL PROPORTIONS ----

    private fun row(ratio: String) = listOf(
        "Lisbonne, le premier soir.",
        "",
        "![Le soir](paysage.jpg)$ratio ![La tour](tour.jpg) ![La côte](panorama.jpg)",
        "",
        "Trois photos de la même journée.",
    ).joinToString("\n")

    @Test
    fun aRowOfThreeCutAsTodayAndAtItsOriginalProportions() = runBlocking {
        for ((theme, mode) in themes) {
            for ((name, ratio) in listOf("row-mosaic" to "", "row-original" to "{ratio=original}")) {
                shoot(row(ratio), mode, 900, 600) { save("$name-$theme") }
                shoot(row(ratio), mode, 390, 760, isTouch = true) { save("$name-phone-$theme") }
            }
            // The menu with its new choice
            shoot(row(""), mode, 900, 600) {
                val at = onTheFirst()
                hoverAt(at.x, at.y)
                settled()
                clickOn(described(getString(Res.string.composition_picture_options)))
                app.waitUntil("the menu opens") { renderFrame(); texts.any { it.first == getString(Res.string.composition_picture_ratio_original) } }
                save("menu-original-$theme")
            }
        }
    }

    // ---- THE PILL OF THE SIZES ----

    private fun around(embed: String, before: Int = 0) = (List(before) { "Une ligne de texte avant l'image, pour la descendre." } + listOf(
        "Lisbonne, le premier soir.",
        "",
        embed,
        "",
        "Trois photos de la même journée.",
    )).joinToString("\n\n")

    @Test
    fun thePillByItsGripInEachCase() = runBlocking {
        val cases = listOf(
            Triple("pill-alone-wide", around("![Le soir](paysage.jpg)"), 900 to 600),
            Triple("pill-alone-two-thirds", around("![Le soir](paysage.jpg){w=66%}"), 900 to 600),
            Triple("pill-alone-third", around("![Le soir](paysage.jpg){w=33%}"), 900 to 600),
            Triple("pill-gallery-half", around("![Le soir](paysage.jpg){w=50%} ![Le carré](carre.jpg) ![La tour](tour.jpg)"), 900 to 600),
            Triple("pill-right-edge", around("![Le soir](paysage.jpg){w=40% align=right}"), 900 to 600),
            Triple("pill-window-bottom", around("![Le soir](paysage.jpg)", before = 2), 900 to 600),
            Triple("pill-narrow-pane", around("![Le soir](paysage.jpg){w=50%}"), 480 to 600),
            Triple("pill-video", around("![Le tram](tram.mp4){w=50%}"), 900 to 600),
            Triple("pill-gif", around("![Le tram](tram.gif){w=40%}"), 900 to 600),
        )
        for ((theme, mode) in themes) {
            for ((name, note, size) in cases) shoot(note, mode, size.first, size.second) {
                val line = texts.first { it.first.startsWith("Lisbonne") }.second
                val at = Offset(if (name == "pill-right-edge") size.first * 2f - 160f else line.left + 80f, line.bottom + 300f)
                hoverAt(at.x, at.y)
                save("$name-$theme")
            }
            // A phone: a tap selects the block and shows its controls, « Agrandir » and the pill with them
            for ((name, embed) in listOf("pill-phone-wide" to "![Le soir](paysage.jpg)", "pill-phone-small-gif" to "![Le tram](tram.gif){w=40%}")) {
                shoot(around(embed), mode, 390, 760, isTouch = true) {
                    val line = texts.first { it.first.startsWith("Lisbonne") }.second
                    val at = Offset(line.left + 60f, line.bottom + 220f)
                    touch(listOf(at, at))
                    save("$name-$theme")
                }
            }
            // The owner's phone (411 dp wide, 14 November): two, then three pictures in a row, the left one
            // long pressed, Back: the pill is under the row, never over the picture beside
            for ((name, embed) in listOf(
                "pill-phone-two-in-a-row" to "![Le soir](paysage.jpg) ![La tour](tour.jpg)",
                "pill-phone-three-in-a-row" to "![Le soir](paysage.jpg) ![La tour](tour.jpg) ![Le carré](carre.jpg)",
            )) {
                shoot(around(embed), mode, 411, 760, isTouch = true) {
                    val line = texts.first { it.first.startsWith("Lisbonne") }.second
                    val at = Offset(line.left + 60f, line.bottom + 220f)
                    touch(listOf(at, at), isLongPress = true)
                    val rotate = getString(Res.string.composition_menu_rotate)
                    val small = getString(Res.string.composition_picture_small)
                    app.waitUntil("the menu opens") { renderFrame(); texts.any { it.first == rotate } }
                    back()
                    app.waitUntil("the pill shows") { clockMillis += 100; renderFrame(); texts.none { it.first == rotate } && texts.any { it.first == small } }
                    save("$name-$theme")
                }
            }
        }
    }
}
