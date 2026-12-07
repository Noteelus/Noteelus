package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.services.DesktopMediaEditorEngine
import com.melanoxy.noteelus.data.services.ImagePreviewData
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoCutTimeline
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.data.services.VideoSegment
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.toolbar_media
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class MediaEditorPicturesTest {

    private val out = File("../docs/design/media-editor").apply { mkdirs() }
    private val tempDir = createTempDirectory("media-editor-pics").toFile()
    private val locale = Locale.getDefault()
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val desktop = 1040 to 720
    private val phone = 360 to 780
    private val density = 2f

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun cleanup() {
        Locale.setDefault(locale)
        tempDir.deleteRecursively()
    }

    private fun TestScene.settled() = repeat(12) { clockMillis += 120; renderFrame(); Thread.sleep(60) }

    private fun TestScene.save(name: String) {
        settled()
        val image = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply { drawImage(image, 0, 0, null); dispose() }
        ImageIO.write(rgb, "png", File(out, "$name.png"))
    }

    @Composable
    private fun Themed(mode: ThemeMode, size: Pair<Int, Int>, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(size.first.dp, size.second.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    private fun scenicPhoto(): Pair<File, ImagePreviewData> {
        val w = 960
        val h = 640
        val surface = Surface.makeRasterN32Premul(w, h)
        val c = surface.canvas
        // Warm sunset gradient-like bands + mountain silhouette + sun
        c.drawRect(Rect.makeXYWH(0f, 0f, w.toFloat(), h * 0.65f), Paint().apply { color = Color(0xFF283E51).toArgb() })
        c.drawRect(Rect.makeXYWH(0f, h * 0.35f, w.toFloat(), h * 0.35f), Paint().apply { color = Color(0xFFDF7E56).toArgb() })
        c.drawRect(Rect.makeXYWH(0f, h * 0.65f, w.toFloat(), h * 0.35f), Paint().apply { color = Color(0xFF1E2B37).toArgb() })
        c.drawCircle(w * 0.66f, h * 0.42f, 68f, Paint().apply { color = Color(0xFFF6C667).toArgb() })
        val snapshot = surface.makeImageSnapshot()
        val bytes = snapshot.encodeToData(EncodedImageFormat.PNG)!!.bytes
        val file = File(tempDir, "lisbonne-coucher.png").apply { writeBytes(bytes) }
        val bmp = Bitmap.makeFromImage(snapshot).asComposeImageBitmap()
        return file to ImagePreviewData(bmp, w, h)
    }

    private fun previewThumb(hueColor: Color): ImageBitmap {
        val surface = Surface.makeRasterN32Premul(160, 90)
        surface.canvas.drawRect(Rect.makeXYWH(0f, 0f, 160f, 90f), Paint().apply { color = hueColor.toArgb() })
        return Bitmap.makeFromImage(surface.makeImageSnapshot()).asComposeImageBitmap()
    }

    @Test
    fun drawJoinDialogAndMediaEditorPreviews() = runBlocking {
        // 1. Join dialog with 3 actions in Light & Dark
        EditorTestApp().use { app ->
            app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
            app.waitUntil("join dialog") { app.noteeManager.dialogs.isNotEmpty() }
            val item = app.noteeManager.dialogs.last()
            for ((theme, mode) in themes) {
                TestScene((desktop.first * density).toInt(), (desktop.second * density).toInt(), density) {
                    Themed(mode, desktop) {
                        NoteeDialogBox(
                            topCenterImageVector = item.topCenterImageVector,
                            dialogTitleResourceId = item.dialogTitleResourceId,
                            dialogTitleArgument = item.dialogTitleArgument,
                            dialogTextResourceId = item.dialogTextResourceId,
                            dialogTextArgument = item.dialogTextArgument,
                            dismissTextResourceId = item.dismissTextResourceId,
                            onDismissRequest = {},
                            confirmTextResourceId = item.confirmTextResourceId,
                            onConfirmation = {},
                            additionalButtonTextResourceId = item.additionalButtonTextResourceId,
                            onAdditionalButtonClicked = {},
                            sideBySideAdditionalButton = item.sideBySideAdditionalButton,
                            showCloseButton = item.showCloseButton ?: (item.dismissTextResourceId != null),
                            maxWidth = item.maxWidth,
                            additionalContent = item.additionalContent,
                        )
                    }
                }.use { it.save("join-dialog-$theme") }
            }
        }

        // 2. Image Editor (Desktop + Phone, Light + Dark)
        val (photoFile, previewData) = scenicPhoto()
        val storage = InMemoryFileStorageManager()
        val engine: MediaEditorEngine = DesktopMediaEditorEngine()
        for ((theme, mode) in themes) {
            for ((kind, size) in listOf("desktop" to desktop, "phone" to phone)) {
                TestScene((size.first * density).toInt(), (size.second * density).toInt(), density) {
                    Themed(mode, size) {
                        MediaEditorDialog(
                            file = PlatformFile(photoFile),
                            engine = engine,
                            videoPlayer = null,
                            storage = storage,
                            legend = MutableStateFlow("Coucher de soleil sur le Tage"),
                            vaultState = null,
                            onBack = {},
                            onClose = {},
                            onConfirmImage = {},
                            onConfirmVideo = { _, _, _ -> },
                            hasAPointer = kind == "desktop",
                            initialPreviewImage = previewData,
                        )
                    }
                }.use { it.save("image-editor-$kind-$theme") }
            }
        }

        // 3. Video Editor (Desktop + Phone, Light + Dark)
        val videoFile = File(tempDir, "tramway-lisbonne.mp4").apply { writeBytes("VIDEO".encodeToByteArray()) }
        val previewPlayer = object : VideoPlayer {
            override fun playsItself(name: String) = false
            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster =
                VideoPoster(previewData.bitmap, 1280, 720, 42_000L)
            override suspend fun load(path: String): Video = error("unused")
            override suspend fun thumbnailsOf(path: String, timestampsMillis: List<Long>, maxWidth: Int): List<ImageBitmap?> {
                val palette = listOf(
                    Color(0xFF31485D), Color(0xFF425D73), Color(0xFF7D6257), Color(0xFFC87958), Color(0xFFDF9060),
                    Color(0xFF9F6A59), Color(0xFF535D6F), Color(0xFF2D3C4E), Color(0xFF23303E), Color(0xFF1A232D),
                )
                return timestampsMillis.indices.map { i -> previewThumb(palette[i % palette.size]) }
            }
        }
        val previewEngine = object : MediaEditorEngine by DesktopMediaEditorEngine() {
            override val supportsVideoExport: Boolean = true
            override fun supportsVideoExportFor(fileName: String): Boolean = true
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
        for ((theme, mode) in themes) {
            for ((kind, size) in listOf("desktop" to desktop, "phone" to phone)) {
                TestScene((size.first * density).toInt(), (size.second * density).toInt(), density) {
                    Themed(mode, size) {
                        MediaEditorDialog(
                            file = PlatformFile(videoFile),
                            engine = previewEngine,
                            videoPlayer = previewPlayer,
                            storage = storage,
                            legend = MutableStateFlow("Tramway 28"),
                            vaultState = null,
                            onBack = {},
                            onClose = {},
                            onConfirmImage = {},
                            onConfirmVideo = { _, _, _ -> },
                            hasAPointer = kind == "desktop",
                            initialVideoTimeline = cutTimeline,
                            initialVideoPositionMs = 18_000L,
                        )
                    }
                }.use { it.save("video-editor-$kind-$theme") }
            }
        }
    }
}
