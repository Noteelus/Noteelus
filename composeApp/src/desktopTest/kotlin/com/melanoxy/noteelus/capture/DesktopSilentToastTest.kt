package com.melanoxy.noteelus.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.capture.CapturedArtifact
import com.melanoxy.noteelus.ui.capture.SilentCaptureToast
import com.melanoxy.noteelus.ui.capture.SilentCaptureToastCard
import com.melanoxy.noteelus.ui.capture.computeSilentToastPosition
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.awt.Insets
import java.awt.Rectangle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopSilentToastTest {

    private fun textEquals(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == expected } == true
    }

    private fun sampleThumbnail() = Surface.makeRasterN32Premul(120, 80).use { surf ->
        val canvas = surf.canvas
        canvas.clear(0xFFE8EEF5.toInt())
        val card = Paint().apply { color = 0xFFFFFFFF.toInt() }
        canvas.drawRect(Rect.makeXYWH(12f, 10f, 96f, 60f), card)
        val accent = Paint().apply { color = 0xFFFF876F.toInt() }
        canvas.drawRect(Rect.makeXYWH(22f, 22f, 44f, 12f), accent)
        val line = Paint().apply { color = 0xFFD0D6DE.toInt() }
        canvas.drawRect(Rect.makeXYWH(22f, 42f, 70f, 8f), line)
        surf.makeImageSnapshot().toComposeImageBitmap()
    }

    @Test
    fun clickingEditButtonOnScreenshotToastInvokesOnEditWithArtifact() {
        val artifact = CapturedArtifact.Image(
            pngBytes = byteArrayOf(1, 2, 3),
            width = 640,
            height = 400,
            fileName = "shot.png",
        )
        val toast = SilentCaptureToast(
            noteId = 42L,
            noteTitle = "Boîte de réception",
            summary = "Enregistré dans Boîte de réception",
            editableArtifact = artifact,
        )
        var edited: CapturedArtifact? = null
        var openedNoteId: Long? = null

        TestScene(width = 880, height = 200, density = 2f) {
            NoteeTheme(themeMode = ThemeMode.Light, accent = AccentColor.Coral) {
                SilentCaptureToastCard(
                    toast = toast,
                    thumbnail = sampleThumbnail(),
                    onOpenNote = { openedNoteId = it },
                    onEdit = { edited = it },
                    modifier = Modifier.width(404.dp).height(56.dp),
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertNotNull(scene.boundsOf(textEquals("Éditer")), "Éditer button should be visible")
            scene.clickOn(textEquals("Éditer"))
            scene.renderFrame()
            assertEquals(artifact, edited)

            scene.clickOn(textEquals("Ouvrir"))
            scene.renderFrame()
            assertEquals(42L, openedNoteId)
        }
    }

    @Test
    fun renderSilentToastLightAndDarkPreview() {
        val artifact = CapturedArtifact.Image(
            pngBytes = byteArrayOf(1, 2, 3),
            width = 640,
            height = 400,
            fileName = "shot.png",
        )
        val clipToast = SilentCaptureToast(
            noteId = -1L,
            noteTitle = "Presse-papiers",
            summary = "Copié dans le presse-papiers",
            editableArtifact = artifact,
        )
        val noteToast = SilentCaptureToast(
            noteId = 7L,
            noteTitle = "Boîte de réception",
            summary = "Enregistré dans Boîte de réception",
            editableArtifact = artifact,
        )
        val thumb = sampleThumbnail()
        val outPath = System.getenv("NOTEELUS_CAPTURE_TOAST_PREVIEW")

        TestScene(width = 1800, height = 360, density = 2f) {
            Row(modifier = Modifier.fillMaxSize()) {
                listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(Notee.colors.windowBg)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SilentCaptureToastCard(
                                toast = clipToast,
                                thumbnail = thumb,
                                modifier = Modifier.width(364.dp).height(56.dp),
                            )
                            SilentCaptureToastCard(
                                toast = noteToast,
                                thumbnail = thumb,
                                modifier = Modifier.width(404.dp).height(56.dp),
                            )
                        }
                    }
                }
            }
        }.use { scene ->
            val bytes = scene.png()
            assertTrue(bytes.isNotEmpty())
            if (!outPath.isNullOrBlank()) {
                File(outPath).apply { parentFile?.mkdirs() }.writeBytes(bytes)
            }
        }
    }

    @Test
    fun computeSilentToastPositionHonorsBottomInsetsAndMarginsAcrossDisplays() {
        val primary = Rectangle(0, 0, 1440, 900)
        // Null insets -> falls back to default margin = 20 and right = 4
        assertEquals(
            (1440 - 364 - 4) to (900 - 88 - 20),
            computeSilentToastPosition(primary, insets = null, windowWidth = 364, windowHeight = 88),
        )

        // Dock / Taskbar bottom inset larger than margin -> honors insets.bottom
        assertEquals(
            (1440 - 436 - 4) to (900 - 88 - 54),
            computeSilentToastPosition(
                primary,
                insets = Insets(25, 0, 54, 0),
                windowWidth = 436,
                windowHeight = 88,
                margin = 20,
            ),
        )

        // Bottom inset smaller than margin -> keeps margin; honors larger right inset on negative-origin display
        val leftDisplay = Rectangle(-1920, -1080, 1920, 1080)
        assertEquals(
            (-1920 + 1920 - 396 - 12) to (-1080 + 1080 - 88 - 20),
            computeSilentToastPosition(
                leftDisplay,
                insets = Insets(32, 0, 8, 12),
                windowWidth = 396,
                windowHeight = 88,
                margin = 20,
            ),
        )

        // Tiny display clamps to safe leftMin / topMin
        val tiny = Rectangle(100, 200, 200, 100)
        assertEquals(
            (100 + 10 + 8) to (200 + 40),
            computeSilentToastPosition(
                tiny,
                insets = Insets(40, 10, 48, 8),
                windowWidth = 396,
                windowHeight = 88,
                margin = 20,
            ),
        )
    }
}
