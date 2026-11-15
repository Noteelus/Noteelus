package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_picture_large
import noteelus.composeapp.generated.resources.composition_picture_medium
import noteelus.composeapp.generated.resources.composition_picture_open_large
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_picture_resize
import noteelus.composeapp.generated.resources.composition_picture_small
import org.jetbrains.compose.resources.getString
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// The size pill never sits beside the picture (docs/design/pictures-large.md): narrow, tall and
// edge-aligned cases across desktop and phone, light and dark, saving their pictures and checking by
// pixels and bounds that the pill stays under or over the grip and never beside or clipped
class PillPlacePicturesTest {

    private val out = File("../docs/design/pictures-large").apply { mkdirs() }
    private val folder = Files.createTempDirectory("pill-place").toFile()
    private val locale = Locale.getDefault()
    private val app = EditorTestApp()
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

    private val pictureRgb = 0x2878C8

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.FRANCE)
        app.fileStorageManager.folder = folder.path
        writePng("narrow.png", 160, 320)
        writePng("tall.png", 180, 1400)
    }

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        app.close()
        folder.deleteRecursively()
    }

    private fun writePng(name: String, width: Int, height: Int) {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply {
                color = Color(pictureRgb)
                fillRect(0, 0, width, height)
                dispose()
            }
        }
        val file = File(folder, name)
        ImageIO.write(image, "png", file)
        app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
    }

    private var notes = 0

    private suspend fun open(note: String) {
        notes++
        val (explorer, opened) = app.folder("Dossier $notes", "Note $notes" to note)
        app.ui { app.clickNote(explorer, opened[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the picture is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private fun described(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(value) == true
    }

    private fun text(value: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
    }

    private fun TestScene.settled() = repeat(10) { clockMillis += 150; renderFrame(); Thread.sleep(60) }

    @Composable
    private fun Pane(mode: ThemeMode, isTouch: Boolean, window: WindowInfo) {
        CompositionLocalProvider(LocalUriHandler provides handler, LocalWindowInfo provides window) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch)
            }
        }
    }

    private suspend fun shootCase(
        note: String,
        mode: ThemeMode,
        width: Int,
        height: Int,
        isTouch: Boolean,
        setup: suspend TestScene.() -> Unit,
        check: suspend TestScene.(Rect, Rect) -> Unit,
        outName: String,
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
            scene.setup()
            scene.settled()
            val bytes = scene.pngAtTheClock()
            File(out, "$outName.png").writeBytes(bytes)
            val image = ImageIO.read(ByteArrayInputStream(bytes))
            val pictureBox = assertNotNull(boxOf(image, pictureRgb), "picture drawn in $outName")
            val small = assertNotNull(scene.boundsOf(text(getString(Res.string.composition_picture_small))), "small in $outName")
            val medium = assertNotNull(scene.boundsOf(text(getString(Res.string.composition_picture_medium))), "medium in $outName")
            val large = assertNotNull(scene.boundsOf(text(getString(Res.string.composition_picture_large))), "large in $outName")
            val pill = Rect(
                minOf(small.left, medium.left, large.left),
                minOf(small.top, medium.top, large.top),
                maxOf(small.right, medium.right, large.right),
                maxOf(small.bottom, medium.bottom, large.bottom),
            )
            assertTrue(pill.left >= -1f && pill.right <= width * density + 1f, "pill $pill clipped horizontally in $outName")
            assertTrue(pill.top >= -1f && pill.bottom <= height * density + 1f, "pill $pill clipped vertically in $outName")
            val isBeside = pill.top < pictureBox.bottom - 1f && pill.bottom > pictureBox.top + 1f &&
                (pill.right <= pictureBox.left + 1f || pill.left >= pictureBox.right - 1f)
            assertFalse(isBeside, "pill $pill sits beside picture $pictureBox in $outName")
            val grip = assertNotNull(scene.boundsOf(described(getString(Res.string.composition_picture_resize))), "grip in $outName")
            assertFalse(pill.overlaps(grip), "pill $pill overlaps grip $grip in $outName")
            scene.boundsOf(described(getString(Res.string.composition_picture_options)))?.let { options ->
                assertFalse(pill.overlaps(options), "pill $pill overlaps options $options in $outName")
            }
            scene.boundsOf(described(getString(Res.string.composition_picture_open_large)))?.let { open ->
                assertFalse(pill.overlaps(open), "pill $pill overlaps open $open in $outName")
            }
            scene.check(pictureBox, pill)
        }
    }

    private fun boxOf(frame: BufferedImage, colour: Int): Rect? {
        var box: Rect? = null
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val rgb = frame.getRGB(x, y)
            val isNear = (0..16 step 8).all { abs((rgb shr it and 0xFF) - (colour shr it and 0xFF)) < 20 }
            if (isNear) box = box?.let {
                Rect(minOf(it.left, x.toFloat()), minOf(it.top, y.toFloat()), maxOf(it.right, x + 1f), maxOf(it.bottom, y + 1f))
            } ?: Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f)
        }
        return box
    }

    private suspend fun TestScene.reveal(at: Offset, isTouch: Boolean) {
        if (isTouch) touch(listOf(at, at)) else hoverAt(at.x, at.y)
    }

    private data class Form(val name: String, val width: Int, val height: Int, val isTouch: Boolean, val wNarrow: String, val wTall: String)

    @Test
    fun pillPlacementPicturesNeverBeside() = runBlocking {
        val forms = listOf(
            Form("desktop", 900, 600, false, "18%", "20%"),
            Form("phone", 390, 760, true, "35%", "35%"),
        )
        for ((theme, mode) in themes) {
            for ((formName, width, height, touch, wNarrow, wTall) in forms) {

                // 1. Narrow picture: narrower than pill -> under, never beside
                shootCase(
                    note = "Avant.\n\n![Photo étroite](narrow.png){w=$wNarrow}\n\nAprès.",
                    mode = mode, width = width, height = height, isTouch = touch,
                    setup = {
                        val img = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
                        val box = assertNotNull(boxOf(img, pictureRgb))
                        reveal(box.center, touch)
                    },
                    check = { pictureBox, pill ->
                        assertTrue(pill.top >= pictureBox.bottom - 1f, "narrow pill $pill should be under $pictureBox")
                    },
                    outName = "pill-place-narrow-$formName-$theme",
                )

                // 2. Tall picture taller than window: scrolled until bottom sits near window bottom -> over grip, never beside
                shootCase(
                    note = "Avant.\n\n![Grande image](tall.png){w=$wTall}\n\nAprès.",
                    mode = mode, width = width, height = height, isTouch = touch,
                    setup = {
                        repeat(60) {
                            val img = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
                            val box = boxOf(img, pictureRgb)
                            val apres = texts.firstOrNull { it.first == "Après." }?.second
                            if (apres != null && box != null && box.bottom <= height * 2f - 4f) {
                                if (box.bottom < height * 2f - 45f) {
                                    scrollBy({ SemanticsActions.ScrollBy in it.config }, -(height * 2f - 25f - box.bottom))
                                    settled()
                                }
                                return@repeat
                            }
                            scrollBy({ SemanticsActions.ScrollBy in it.config }, 80f)
                            settled()
                        }
                        val img = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
                        val box = assertNotNull(boxOf(img, pictureRgb))
                        reveal(Offset(box.center.x, box.bottom - 100f), touch)
                    },
                    check = { pictureBox, pill ->
                        val grip = assertNotNull(boundsOf(described(getString(Res.string.composition_picture_resize))))
                        assertTrue(pill.bottom <= grip.top + 1f, "tall pill $pill should sit over grip $grip inside window ($pictureBox)")
                    },
                    outName = "pill-place-tall-$formName-$theme",
                )

                // 3. Edge-aligned narrow picture on the right edge -> under and clamped inside pane edge, never beside
                shootCase(
                    note = "Avant.\n\n![Au bord](narrow.png){w=$wNarrow align=right}\n\nAprès.",
                    mode = mode, width = width, height = height, isTouch = touch,
                    setup = {
                        val img = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
                        val box = assertNotNull(boxOf(img, pictureRgb))
                        reveal(box.center, touch)
                    },
                    check = { pictureBox, pill ->
                        assertTrue(pill.top >= pictureBox.bottom - 1f, "edge pill $pill should be under $pictureBox")
                    },
                    outName = "pill-place-edge-$formName-$theme",
                )
            }
        }
    }
}
