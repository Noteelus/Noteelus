package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_choose_preview
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_video_poster_picker
import noteelus.composeapp.generated.resources.composition_video_seek
import org.jetbrains.compose.resources.getString
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull

// The round play mark of a video, drawn by the app for the owner to look at (docs/design/video/):
// nothing over the picture while the pointer is elsewhere (hover-off), the mark under the pointer
// (hover-on), both in a wide pane and in both themes, and a phone's pane, where a finger has no
// hover and the mark stays. Written to build/video-pictures; this test asserts nothing but that
// the mark is there to be drawn
class VideoPicturesTest {

    private val app = EditorTestApp()
    private val out = File("build/video-pictures").apply { mkdirs() }
    private val handler = object : UriHandler { override fun openUri(uri: String) {} }

    private val note = listOf(
        "# Lisbonne",
        "",
        "Le tram 28 au coucher du soleil, depuis le belvédère de Santa Luzia.",
        "",
        "![Le tram 28](tram.mp4){w=66%}",
        "",
        "À refaire avec le pass du jour.",
    ).joinToString("\n")

    @AfterTest
    fun close() {
        app.close()
    }

    // A sky going down to the evening over the hills, varying sun height and sky warmth by time
    private fun sunset(atMillis: Long = 0L): BufferedImage {
        val width = 640
        val height = 360
        val t = (atMillis / 75_000f).coerceIn(0f, 1f)
        val topSky = Color(
            (0x6F - (0x45 * t).toInt()).coerceIn(0, 255),
            (0xA8 - (0x55 * t).toInt()).coerceIn(0, 255),
            (0xDC - (0x40 * t).toInt()).coerceIn(0, 255),
        )
        val lowSky = Color(
            (0xF7 - (0x10 * t).toInt()).coerceIn(0, 255),
            (0xC5 - (0x45 * t).toInt()).coerceIn(0, 255),
            (0x9F - (0x45 * t).toInt()).coerceIn(0, 255),
        )
        val sunY = 85f + 130f * t
        return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                paint = GradientPaint(0f, 0f, topSky, 0f, height * 0.75f, lowSky)
                fillRect(0, 0, width, height)
                color = Color(0xF29B38)
                fill(Ellipse2D.Float(390f, sunY, 84f, 84f))
                color = Color(0x3D5A4C)
                fill(Path2D.Float().apply {
                    moveTo(0.0, 270.0); curveTo(160.0, 200.0, 290.0, 310.0, 440.0, 250.0)
                    curveTo(530.0, 215.0, 590.0, 235.0, 640.0, 225.0); lineTo(640.0, 360.0); lineTo(0.0, 360.0); closePath()
                })
                color = Color(0x2C4237)
                fill(Path2D.Float().apply {
                    moveTo(0.0, 320.0); curveTo(210.0, 285.0, 400.0, 340.0, 640.0, 300.0); lineTo(640.0, 360.0); lineTo(0.0, 360.0); closePath()
                })
                dispose()
            }
        }
    }

    private suspend fun openNote() {
        app.videoPlayer.posterImage = sunset().toComposeImageBitmap()
        app.videoPlayer.posterAtMillis = { ms, _, _ -> sunset(ms).toComposeImageBitmap() }
        app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/tram.mp4"] = byteArrayOf(1)
        val (folder, notes) = app.folder("Voyages", "Lisbonne" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        app.waitUntil("the video is read") { app.renderedItems.any { it is CompositionItem.Attachment } }
    }

    private fun TestScene.save(name: String) = File(out, "$name.png").writeBytes(pngAtTheClock())

    private suspend fun TestScene.fades() = repeat(10) { clockMillis += 100; renderFrame(); delay(30) }

    // Where the middle of the picture is: the mark's place, whether or not it is drawn
    private fun TestScene.markAt(): Offset {
        val mark = allBoundsOf { SemanticsActions.OnClick in it.config }.firstOrNull { abs(it.width - 52f) < 1f }
        return assertNotNull(mark, "the play mark is not in the pane").center
    }

    private suspend fun pane(themeMode: ThemeMode, width: Int, height: Int, isTouch: Boolean, test: suspend (TestScene) -> Unit) {
        TestScene(width, height) {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                NoteeTheme(themeMode = themeMode) {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState, isTouch = isTouch)
                }
            }
        }.use { scene ->
            app.waitUntil("the pane shows the note") { scene.texts.any { it.first.startsWith("À refaire") } }
            app.settle()
            // The first picture is on the pane when the middle of it is not the colour of the pane
            app.waitUntil("the first picture is drawn") {
                scene.clockMillis += 100
                scene.renderFrame()
                val centre = scene.markAt()
                scene.colorAt(centre.x.toInt() - 60, centre.y.toInt()) != scene.colorAt(width - 20, height - 20)
            }
            scene.fades()
            test(scene)
        }
    }

    @Test
    fun theMarkUnderThePointerOnly() = runBlocking {
        openNote()
        for ((themeMode, theme) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            pane(themeMode, 800, 520, isTouch = false) { scene ->
                val centre = scene.markAt()
                // The pointer is elsewhere: the picture, nothing over it, and the bar's own play button
                scene.hoverAt(780f, 500f)
                scene.fades()
                scene.save("hover-off-$theme")
                // The pointer over the video: its mark, and the controls of the picture with it
                scene.hoverAt(centre.x, centre.y)
                scene.fades()
                scene.save("hover-on-$theme")
            }
            // A phone: a finger has no hover, so the mark stays, as it was
            pane(themeMode, 400, 520, isTouch = true) { scene ->
                scene.markAt()
                scene.save("phone-touch-$theme")
            }
        }
    }

    @Test
    fun thePosterPickerInLightAndDark() = runBlocking {
        openNote()
        val optionsLabel = getString(Res.string.composition_picture_options)
        val chooseLabel = getString(Res.string.composition_menu_choose_preview)
        val pickerLabel = getString(Res.string.composition_video_poster_picker)
        val seekLabel = getString(Res.string.composition_video_seek)
        for ((themeMode, theme) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
            pane(themeMode, 800, 640, isTouch = false) { scene ->
                val centre = scene.markAt()
                scene.hoverAt(centre.x, centre.y)
                scene.fades()
                scene.clickOn {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(optionsLabel) == true &&
                        !it.boundsInRoot.isEmpty
                }
                scene.renderFrame()
                app.waitUntil("choose preview shows") {
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == chooseLabel } == true } != null
                }
                scene.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == chooseLabel } == true }
                app.waitUntil("picker opens") {
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(pickerLabel) == true } != null &&
                        scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "0:00.0 / 1:15" } == true } != null
                }
                scene.setProgress(
                    { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(seekLabel) == true },
                    0.42f,
                )
                app.waitUntil("scrubbed frame shown") {
                    scene.boundsOf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "0:31.5 / 1:15" } == true } != null
                }
                scene.fades()
                scene.save("poster-picker-$theme")
            }
        }
    }
}
