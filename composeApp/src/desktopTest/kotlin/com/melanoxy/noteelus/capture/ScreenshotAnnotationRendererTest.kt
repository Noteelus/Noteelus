package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.ScreenshotAnnotation
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotationRenderer
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenshotAnnotationRendererTest {

    @Test
    fun rendersArrowsRectanglesHighlightsBlurAndTextToPng() {
        val surface = Surface.makeRasterN32Premul(200, 120)
        surface.canvas.drawRect(
            Rect.makeXYWH(0f, 0f, 200f, 120f),
            Paint().apply { color = 0xFFFFFFFF.toInt() },
        )
        val basePng = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes

        val annotations = listOf(
            ScreenshotAnnotation.Arrow(0.1f, 0.1f, 0.7f, 0.5f),
            ScreenshotAnnotation.Rectangle(0.2f, 0.2f, 0.8f, 0.8f),
            ScreenshotAnnotation.Highlight(0.1f, 0.8f, 0.9f, 0.9f),
            ScreenshotAnnotation.Blur(0.5f, 0.1f, 0.9f, 0.4f),
            ScreenshotAnnotation.TextLabel(0.15f, 0.35f, "Bug here"),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        assertTrue(outPng.isNotEmpty())
        assertFalse(basePng.contentEquals(outPng))

        val decoded = Image.makeFromEncoded(outPng)
        assertEquals(200, decoded.width)
        assertEquals(120, decoded.height)
    }
}
