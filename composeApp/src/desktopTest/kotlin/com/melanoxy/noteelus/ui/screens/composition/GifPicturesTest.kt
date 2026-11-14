package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePicture
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeGifProbe
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.writeTestGif
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_large_view
import noteelus.composeapp.generated.resources.settings_animate_gifs
import org.jetbrains.compose.resources.getString
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test

// The play and pause of a gif, drawn by the app for the owner to look at (docs/design/gif/): under
// the pointer in a wide pane and after a tap at a phone's width, in both themes, close up, beside
// an alternative look that is not built (a disc in the middle of the picture, as a video's), and
// the switch of Réglages. Written to build/gif-pictures; this test asserts nothing
class GifPicturesTest {

    private val app = EditorTestApp()
    private val folder = Files.createTempDirectory("gif-pictures").toFile()
    private val out = File("build/gif-pictures").apply { mkdirs() }
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }
    private val shown = CopyOnWriteArrayList<Int>()

    private val note = listOf(
        "# Lisbonne",
        "",
        "Le tram 28 au coucher du soleil, depuis le belvédère de Santa Luzia.",
        "",
        "![Coucher de soleil](coucher.gif){w=66%}",
        "",
        "À refaire avec le pass du jour.",
    ).joinToString("\n")

    init {
        app.fileStorageManager.folder = folder.path
        val file = File(folder, "coucher.gif")
        writeTestGif(file, (0 until 4).map(::sunset), List(4) { 150 })
        app.fileStorageManager.files["${folder.path}/coucher.gif"] = file.readBytes()
        noteeGifProbe = object : NoteeGifProbe {
            override fun shown(path: String, frame: Int) { shown += frame }
        }
    }

    @AfterTest
    fun close() {
        noteeGifProbe = null
        app.close()
        folder.deleteRecursively()
    }

    // A sky going down to the evening, the sun lower at each frame, over the hills
    private fun sunset(frame: Int): BufferedImage {
        val width = 480
        val height = 270
        return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                paint = GradientPaint(0f, 0f, Color(0x6FA8DC), 0f, height * 0.75f, Color(0xF7C59F))
                fillRect(0, 0, width, height)
                color = Color(0xF29B38)
                fill(Ellipse2D.Float(300f, 70f + frame * 22f, 64f, 64f))
                color = Color(0x3D5A4C)
                fill(Path2D.Float().apply {
                    moveTo(0.0, 200.0); curveTo(120.0, 150.0, 220.0, 230.0, 330.0, 185.0)
                    curveTo(400.0, 160.0, 440.0, 175.0, 480.0, 170.0); lineTo(480.0, 270.0); lineTo(0.0, 270.0); closePath()
                })
                color = Color(0x2C4237)
                stroke = BasicStroke(1f)
                fill(Path2D.Float().apply {
                    moveTo(0.0, 240.0); curveTo(160.0, 215.0, 300.0, 255.0, 480.0, 225.0); lineTo(480.0, 270.0); lineTo(0.0, 270.0); closePath()
                })
                dispose()
            }
        }
    }

    private suspend fun openNote() {
        val (explorerFolder, notes) = app.folder("Voyages", "Lisbonne" to note)
        app.ui { app.clickNote(explorerFolder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the gif is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private fun TestScene.save(name: String) = File(out, "$name.png").writeBytes(png())

    private fun TestScene.top(text: String) = texts.first { it.first.startsWith(text) }.second

    // The frames' clock on until the gif shows that frame, and the fades at their end
    private suspend fun TestScene.showFrame(frame: Int) {
        app.waitUntil("the gif shows frame $frame", 5_000) {
            clockMillis += 30
            renderFrame()
            shown.lastOrNull() == frame
        }
    }

    private suspend fun TestScene.buttonShows() {
        val pause = getString(Res.string.composition_audio_pause)
        app.waitUntil("the button shows", 5_000) {
            renderFrame()
            allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(pause) == true }.isNotEmpty()
        }
    }

    private fun pane(themeMode: ThemeMode, width: Int, height: Int, isTouch: Boolean) = TestScene(width, height) {
        CompositionLocalProvider(LocalUriHandler provides handler) {
            NoteeTheme(themeMode = themeMode) {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch)
            }
        }
    }

    private suspend fun widePane(themeMode: ThemeMode, name: String) = pane(themeMode, 800, 520, isTouch = false).use { scene ->
        shown.clear()
        app.waitUntil("the pane shows the note") { scene.texts.any { it.first.startsWith("À refaire") } }
        app.settle()
        scene.showFrame(0)
        // Over the picture, between the line above and the line under it
        val above = scene.top("Le tram")
        val under = scene.top("À refaire")
        scene.hoverAt(180f, (above.bottom + under.top) / 2)
        scene.buttonShows()
        scene.showFrame(2)
        repeat(3) { scene.clockMillis += 400; scene.renderFrame() }
        scene.showFrame(2)
        scene.save(name)
    }

    private suspend fun phonePane(themeMode: ThemeMode, name: String) = pane(themeMode, 400, 520, isTouch = true).use { scene ->
        shown.clear()
        app.waitUntil("the pane shows the note") { scene.texts.any { it.first.startsWith("À refaire") } }
        app.settle()
        scene.showFrame(0)
        val above = scene.top("Le tram")
        val under = scene.top("À refaire")
        val at = androidx.compose.ui.geometry.Offset(120f, (above.bottom + under.top) / 2)
        scene.touch(listOf(at, at))
        // The tap opens it large (docs/design/pictures-large.md) and selects its block: Back, and the
        // pane shows its controls as a tap did before
        val large = getString(Res.string.composition_large_view)
        app.waitUntil("the large view opens") { scene.renderFrame(); scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(large) == true }.isNotEmpty() }
        scene.back()
        scene.buttonShows()
        scene.showFrame(2)
        repeat(3) { scene.clockMillis += 400; scene.renderFrame() }
        scene.showFrame(2)
        scene.save(name)
    }

    @Test
    fun theButtonInThePane() = runBlocking {
        openNote()
        widePane(ThemeMode.Light, "pane-light")
        widePane(ThemeMode.Dark, "pane-dark")
        phonePane(ThemeMode.Light, "phone-light")
        phonePane(ThemeMode.Dark, "phone-dark")
    }

    // The picture alone, at twice the density, with the chosen button under the pointer, then with
    // the alternative: a disc in its middle, as a video's play mark
    private fun closeUp(themeMode: ThemeMode, content: @Composable () -> Unit) = TestScene(width = 760, height = 470, density = 2f) {
        NoteeTheme(themeMode = themeMode) {
            Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(20.dp)) {
                Box(Modifier.width(340.dp).clip(RoundedCornerShape(CornerShapeInSize))) { content() }
            }
        }
    }

    @Test
    fun theChosenLookAndTheAlternativeCloseUp() = runBlocking {
        val path = "${folder.path}/coucher.gif"
        for ((themeMode, theme) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            shown.clear()
            closeUp(themeMode) { NoteePicture(path = path, look = NoteePictureLook(width = 1f), fill = false) }.use { scene ->
                scene.showFrame(0)
                scene.hoverAt(300f, 300f)
                scene.buttonShows()
                scene.showFrame(2)
                repeat(3) { scene.clockMillis += 400; scene.renderFrame() }
                // The frame the alternative shows, to compare them
                scene.showFrame(0)
                scene.save("chosen-$theme")
                // The pointer on the button itself: lit in the accent, as the « ··· » under the pointer
                val pause = getString(Res.string.composition_audio_pause)
                val button = scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(pause) == true }.first()
                scene.hoverAt(button.center.x, button.center.y)
                repeat(6) { scene.clockMillis += 100; scene.renderFrame(); kotlinx.coroutines.delay(30) }
                scene.showFrame(0)
                scene.save("chosen-hover-$theme")
            }
            closeUp(themeMode) {
                Box {
                    NoteePicture(path = path, look = NoteePictureLook(width = 1f), fill = false, animates = false)
                    AlternativeMark(Modifier.align(Alignment.Center))
                }
            }.use { scene ->
                repeat(20) { scene.clockMillis += 100; scene.renderFrame(); kotlinx.coroutines.delay(30) }
                scene.save("alternative-$theme")
            }
        }
    }

    // Not built: the pause in a disc in the middle of the picture, as the video's play mark
    @Composable
    private fun AlternativeMark(modifier: Modifier) {
        Box(
            modifier = modifier.size(BigIconSize).clip(CircleShape).background(Notee.colors.cardBg.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoteeIconPack.Pause, contentDescription = null, tint = Notee.colors.icon, modifier = Modifier.size(IconSize))
        }
    }

    @Test
    fun theSwitchInSettings() = runBlocking {
        val label = getString(Res.string.settings_animate_gifs)
        for ((themeMode, theme) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            // Réglages say which theme they show
            app.userPreferencesRepository.setThemeMode(themeMode)
            TestScene(400, 600) { NoteeTheme(themeMode = themeMode) { SettingsScreen(onClose = {}) } }.use { scene ->
                app.settle()
                val isLabel = { node: androidx.compose.ui.semantics.SemanticsNode -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
                // The card of Apparence whole, its last row, the switch, in the middle
                val row = requireNotNull(scene.fullBoundsOf(isLabel)) { "no row $label" }
                scene.scrollBy(isLabel, row.top - 380f)
                repeat(10) { scene.clockMillis += 500; scene.renderFrame(); kotlinx.coroutines.delay(30) }
                app.settle()
                scene.save("settings-$theme")
            }
        }
    }
}
