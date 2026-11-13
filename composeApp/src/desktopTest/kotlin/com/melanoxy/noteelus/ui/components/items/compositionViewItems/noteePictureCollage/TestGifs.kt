package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadataNode

// The three frames of the tests' gif, a colour each, and how long each shows
val GIF_COLOURS = listOf(0xFFD03030.toInt(), 0xFF30A050.toInt(), 0xFF3060D0.toInt())
val GIF_DELAYS = listOf(100, 200, 300)

// Writes an animated gif of these frames, each shown for its delay in milliseconds (a multiple of
// ten, as a gif keeps hundredths). loops is the NETSCAPE loop count of the file: 0 for ever, n for
// n more times; null writes none, and the gif plays once
fun writeTestGif(file: File, frames: List<BufferedImage>, delaysMillis: List<Int>, loops: Int? = 0) {
    require(frames.size == delaysMillis.size)
    val writer = ImageIO.getImageWritersByFormatName("gif").next()
    ImageIO.createImageOutputStream(file).use { output ->
        writer.output = output
        writer.prepareWriteSequence(null)
        frames.forEachIndexed { index, image ->
            val parameters = writer.defaultWriteParam
            val metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), parameters)
            val format = metadata.nativeMetadataFormatName
            val root = metadata.getAsTree(format) as IIOMetadataNode
            childOf(root, "GraphicControlExtension").apply {
                setAttribute("disposalMethod", "none")
                setAttribute("userInputFlag", "FALSE")
                setAttribute("transparentColorFlag", "FALSE")
                setAttribute("delayTime", (delaysMillis[index] / 10).toString())
                setAttribute("transparentColorIndex", "0")
            }
            if (index == 0 && loops != null) {
                val loop = IIOMetadataNode("ApplicationExtension").apply {
                    setAttribute("applicationID", "NETSCAPE")
                    setAttribute("authenticationCode", "2.0")
                    userObject = byteArrayOf(1, (loops and 0xFF).toByte(), (loops shr 8 and 0xFF).toByte())
                }
                childOf(root, "ApplicationExtensions").appendChild(loop)
            }
            metadata.setFromTree(format, root)
            writer.writeToSequence(IIOImage(image, null, metadata), parameters)
        }
        writer.endWriteSequence()
    }
    writer.dispose()
}

// The tests' gif: a frame of each of GIF_COLOURS, at GIF_DELAYS
fun writeColourGif(file: File, width: Int = 160, height: Int = 90, loops: Int? = 0) = writeTestGif(
    file,
    GIF_COLOURS.map { colour ->
        BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply { color = java.awt.Color(colour); fillRect(0, 0, width, height); dispose() }
        }
    },
    GIF_DELAYS,
    loops,
)

private fun childOf(root: IIOMetadataNode, name: String): IIOMetadataNode {
    val found = (0 until root.length).map { root.item(it) }.firstOrNull { it.nodeName.equals(name, ignoreCase = true) } as? IIOMetadataNode
    return found ?: IIOMetadataNode(name).also { root.appendChild(it) }
}
