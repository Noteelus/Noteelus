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
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeHoldCueLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeHoldCueFixed
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeHoldCueLook
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_large_next
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.composition_picture_open_large
import org.jetbrains.compose.resources.getString
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// The large view in the look the owner chose on 15 November, drawn by the app in every state
// (docs/design/pictures-large.md, « The look of 15 November »).
// Both themes, a desktop's and a phone's width (360 dp), at a Retina density and in French, with the
// demo notes' pictures, gif and video, and a tall, a wide and a tiny one drawn here. Written to
// docs/design/pictures-large/redesign; asserts nothing
class PicturesLargeRedesignPicturesTest {

    private val out = File("../docs/design/pictures-large/redesign").apply { mkdirs() }
    private val demo = File("src/commonMain/composeResources/files/demo")
    private val folder = Files.createTempDirectory("pictures-large-redesign").toFile()
    private val locale = Locale.getDefault()
    private val app = EditorTestApp()
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)

    @BeforeTest
    fun french() {
        Locale.setDefault(Locale.FRANCE)
        app.fileStorageManager.folder = folder.path
        for (name in listOf("lisbonne.png", "tarte.png", "tram.png", "tram.gif")) {
            app.fileStorageManager.files["${folder.path}/$name"] = File(demo, name).copyTo(File(folder, name)).readBytes()
        }
        write("tour.jpg", portrait(900, 1500))
        write("cote.jpg", panorama(2400, 560))
        write("picto.png", sign(96, 96))
        app.fileStorageManager.files["${folder.path}/tram.mp4"] = byteArrayOf(1)
        // The fake player says 16:9: the tram's picture cut to it
        app.videoPlayer.posterImage = ImageIO.read(File(demo, "tram.png")).getSubimage(0, 30, 960, 540).toComposeImageBitmap()
    }

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        app.close()
        folder.deleteRecursively()
    }

    private fun write(name: String, image: BufferedImage) {
        val file = File(folder, name)
        ImageIO.write(image, name.substringAfterLast('.'), file)
        app.fileStorageManager.files["${folder.path}/$name"] = file.readBytes()
    }

    private fun canvas(width: Int, height: Int, draw: java.awt.Graphics2D.() -> Unit) = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            draw()
            dispose()
        }
    }

    // A tower against a morning sky, very tall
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

    // A tram's sign, tiny: 96 pixels a side
    private fun sign(width: Int, height: Int) = canvas(width, height) {
        color = Color(0xF4C430)
        fillRect(0, 0, width, height)
        color = Color(0x2B2B2B)
        fill(RoundRectangle2D.Float(width * 0.2f, height * 0.22f, width * 0.6f, height * 0.5f, 14f, 14f))
        color = Color(0xF4C430)
        fillRect((width * 0.28).toInt(), (height * 0.3).toInt(), (width * 0.44).toInt(), (height * 0.18).toInt())
        color = Color(0x2B2B2B)
        fillOval((width * 0.28).toInt(), (height * 0.7).toInt(), 12, 12)
        fillOval((width * 0.6).toInt(), (height * 0.7).toInt(), 12, 12)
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

    private suspend fun shoot(note: String, mode: ThemeMode, width: Int, height: Int, isTouch: Boolean = false, test: suspend TestScene.() -> Unit) {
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

    // The note's seven: one with no legend, a picture, a tall one, a wide one, a gif, a video, a last one
    private val tour = listOf(
        "Lisbonne : le programme.",
        "![](tarte.png)",
        "![Lisbonne au coucher du soleil, depuis le belvédère](lisbonne.png)",
        "![La tour de Belém au matin](tour.jpg)",
        "![La côte, vue du train de Cascais](cote.jpg)",
        "![Le tram 28 dans la montée](tram.gif)",
        "![Le tram, filmé du belvédère](tram.mp4)",
        "![Le tram 28, à l'arrêt](tram.png)",
    ).joinToString("\n\n")

    private fun alone(embed: String) = "Lisbonne : le programme.\n\n$embed"

    // In the first picture: under the line of text at the top
    private fun TestScene.onTheFirst(): Offset {
        val line = texts.first { it.first.startsWith("Lisbonne") }.second
        return Offset(line.left + 120f, line.bottom + 120f)
    }

    private suspend fun TestScene.openTheFirst(isTouch: Boolean) {
        val at = onTheFirst()
        if (isTouch) {
            // A phone: a tap shows the picture's controls, « Agrandir » among them opens it
            touch(listOf(at, at))
            val open = getString(Res.string.composition_picture_open_large)
            app.waitUntil("the button shows") { clockMillis += 100; renderFrame(); boundsOf(described(open)) != null }
            settled()
            val button = checkNotNull(boundsOf(described(open)))
            touch(listOf(button.center, button.center))
        } else {
            longPressAt(at.x, at.y)
        }
        val large = getString(Res.string.composition_large_view)
        app.waitUntil("the large view opens") { renderFrame(); boundsOf(described(large)) != null }
    }

    // The pointer moved, away from the picture: the round controls are there
    private fun TestScene.stir(width: Int, height: Int) {
        hoverAt(width * 2f - 60f, height * 2f - 24f)
        hoverAt(width * 2f - 56f, height * 2f - 24f)
    }

    @Test
    fun theLargeViewInEveryState() = runBlocking {
        for ((theme, mode) in themes) {
            for ((place, size, isTouch) in listOf(Triple("desktop", 900 to 600, false), Triple("phone", 360 to 740, true))) {
                val (width, height) = size
                shoot(tour, mode, width, height, isTouch) {
                    openTheFirst(isTouch)
                    for (name in listOf("nolegend", "picture", "tall", "wide", "gif", "video", "last")) {
                        if (name != "nolegend") pressKey(Key.DirectionRight)
                        stir(width, height)
                        save("$name-$place-$theme")
                    }
                }
                shoot(alone("![Lisbonne au coucher du soleil, depuis le belvédère](lisbonne.png)"), mode, width, height, isTouch) {
                    openTheFirst(isTouch)
                    stir(width, height)
                    save("single-$place-$theme")
                }
            }
            // A tiny picture is not blown up
            shoot(alone("![Le pictogramme du tram](picto.png)"), mode, 900, 600) {
                openTheFirst(false)
                stir(900, 600)
                save("tiny-desktop-$theme")
            }
            // The arrow under the pointer; then the pointer at rest: the controls gone
            shoot(tour, mode, 900, 600) {
                openTheFirst(false)
                pressKey(Key.DirectionRight)
                val next = checkNotNull(boundsOf(described(getString(Res.string.composition_large_next))))
                hoverAt(next.center.x - 2f, next.center.y)
                hoverAt(next.center.x, next.center.y)
                save("hover-desktop-$theme")
                stir(900, 600)
                Thread.sleep(2_900)
                save("rest-desktop-$theme")
                // Zoomed by the wheel: the picture goes under the controls, its line is gone
                wheelAt(1100f, 700f, deltaY = -6f)
                save("zoomed-desktop-$theme")
            }
        }
    }

    // ---- THE HELD PRESS ----

    // The cue of a press held on a picture, in its two looks (a the Frame, b the Ring), near the
    // start of the hold, at its half and at its end: a mouse on the left tile of two, a finger on a
    // picture alone. Written to docs/design/pictures-large/long-press
    @Test
    fun theCueOfAHeldPressInItsTwoLooks() = runBlocking {
        val hold = File("../docs/design/pictures-large/long-press").apply { mkdirs() }
        val look = noteeHoldCueLook
        val two = "Lisbonne : le programme.\n\n![Lisbonne au coucher du soleil](lisbonne.png) ![Le tram 28](tram.png)\n\nDeux photos du premier soir."
        val large = getString(Res.string.composition_large_view)
        try {
            for ((letter, which) in listOf("a" to NoteeHoldCueLook.Frame, "b" to NoteeHoldCueLook.Ring)) for ((theme, mode) in themes) {
                noteeHoldCueLook = which
                for ((place, size, isTouch) in listOf(Triple("desktop", 900 to 600, false), Triple("phone", 360 to 740, true))) {
                    val note = if (isTouch) alone("![Lisbonne au coucher du soleil](lisbonne.png)") + "\n\nLe premier soir, depuis le belvédère." else two
                    shoot(note, mode, size.first, size.second, isTouch) {
                        val line = texts.first { it.first.startsWith("Lisbonne") }.second
                        val at = Offset(line.left + (if (isTouch) 380f else 460f), line.bottom + (if (isTouch) 240f else 300f))
                        for ((name, part) in listOf("0" to 0.06f, "50" to 0.5f, "100" to 1f)) {
                            noteeHoldCueFixed = part
                            if (isTouch) touchDown(at, isLongPress = false) else press(at)
                            // Past the moment the cue waits before it shows
                            Thread.sleep(160)
                            renderFrame()
                            settled()
                            File(hold, "$letter-$name-$place-$theme.png").writeBytes(pngAtTheClock())
                            if (isTouch) touchUp(at) else release(at)
                            // A finger held past its time and lifted opened it large: closed again for the
                            // next one. A mouse's hold, kept where the picture wants it, opens nothing
                            if (isTouch) {
                                app.waitUntil("the large view opens") { renderFrame(); boundsOf(described(large)) != null }
                                pressKey(Key.Escape)
                                app.waitUntil("the large view closes") { renderFrame(); boundsOf(described(large)) == null }
                            }
                            settled()
                        }
                    }
                }
            }
        } finally {
            noteeHoldCueFixed = null
            noteeHoldCueLook = look
        }
    }
}
