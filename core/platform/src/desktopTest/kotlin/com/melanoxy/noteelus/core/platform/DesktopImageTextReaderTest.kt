package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

// The reader of the Mac, the real one, over a picture held in memory
class DesktopImageTextReaderTest {

    private fun picture(vararg lines: String): ByteArray {
        val image = BufferedImage(900, 120 + 90 * lines.size, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.color = Color.BLACK
        graphics.font = Font("Helvetica", Font.PLAIN, 48)
        lines.forEachIndexed { index, line -> graphics.drawString(line, 60, 100 + 90 * index) }
        graphics.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    @Test
    fun theLinesOfAPictureAreReadInTheirOrderAndAWhiteOneHoldsNone() = runBlocking {
        assumeTrue(PlatformUtil.current == Platform.MacOS)
        val reader = DesktopImageTextReader()
        assertEquals("Facture 118\nÀ régler avant le 12 mai", reader.read(picture("Facture 118", "À régler avant le 12 mai")))
        assertEquals("", reader.read(picture()))
        assertFails { reader.read(byteArrayOf(1, 2, 3)) }
        Unit
    }

    @Test
    fun tesseractIsAskedOnlyForTheLanguagesItHas() {
        assertEquals(listOf("rus", "eng"), tesseractLanguages("ru", setOf("eng", "osd", "rus")))
        assertEquals(listOf("fra", "eng"), tesseractLanguages("fr", setOf("eng", "fra")))
        assertEquals(emptyList(), tesseractLanguages("tr", setOf("osd")))
    }
}
