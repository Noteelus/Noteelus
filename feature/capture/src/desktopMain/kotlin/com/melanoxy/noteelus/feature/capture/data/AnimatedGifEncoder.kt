package com.melanoxy.noteelus.feature.capture.data

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadata
import javax.imageio.metadata.IIOMetadataNode
import javax.imageio.stream.MemoryCacheImageOutputStream

/**
 * Animated GIF writer built on Java ImageIO's standard GIF writer so short GIF recordings work
 * out of the box even when `ffmpeg` is not installed on the user's machine.
 */
object AnimatedGifEncoder {

    fun encodeFromBgraFrames(
        frames: List<BgraFrame>,
        delayMs: Int,
        outFile: File,
        maxWidth: Int = 720,
    ): Boolean {
        if (frames.isEmpty()) return false
        val out = ByteArrayOutputStream()
        val ok = encodeToStream(frames, delayMs, out, maxWidth)
        if (!ok) return false
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(out.toByteArray())
        return outFile.isFile && outFile.length() > 0L
    }

    private fun encodeToStream(
        frames: List<BgraFrame>,
        delayMs: Int,
        out: OutputStream,
        maxWidth: Int,
    ): Boolean = runCatching {
        val writers = ImageIO.getImageWritersBySuffix("gif")
        if (!writers.hasNext()) return false
        val writer = writers.next()
        val ios = MemoryCacheImageOutputStream(out)
        writer.output = ios
        val param = writer.defaultWriteParam
        val delayCs = (delayMs / 10).coerceIn(2, 500)

        try {
            writer.prepareWriteSequence(null)
            for (frame in frames) {
                val img = toScaledRgbImage(frame, maxWidth)
                val typeSpec = ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_INT_RGB)
                val meta = writer.getDefaultImageMetadata(typeSpec, param)
                configureGifMeta(meta, delayCs)
                writer.writeToSequence(IIOImage(img, null, meta), param)
            }
            writer.endWriteSequence()
            ios.flush()
            true
        } finally {
            runCatching { writer.dispose() }
            runCatching { ios.close() }
        }
    }.getOrDefault(false)

    private fun toScaledRgbImage(frame: BgraFrame, maxWidth: Int): BufferedImage {
        val src = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB)
        val pixels = IntArray(frame.width * frame.height)
        for (i in pixels.indices) {
            val o = i * 4
            val b = frame.bgra[o].toInt() and 0xFF
            val g = frame.bgra[o + 1].toInt() and 0xFF
            val r = frame.bgra[o + 2].toInt() and 0xFF
            pixels[i] = (r shl 16) or (g shl 8) or b
        }
        src.setRGB(0, 0, frame.width, frame.height, pixels, 0, frame.width)
        if (frame.width <= maxWidth) return src
        val ratio = maxWidth.toDouble() / frame.width.toDouble()
        val targetW = maxWidth
        val targetH = (frame.height * ratio).toInt().coerceAtLeast(1)
        val scaled = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB)
        val g2 = scaled.createGraphics()
        g2.drawImage(src.getScaledInstance(targetW, targetH, java.awt.Image.SCALE_SMOOTH), 0, 0, null)
        g2.dispose()
        return scaled
    }

    private fun configureGifMeta(meta: IIOMetadata, delayCs: Int) {
        val formatName = meta.nativeMetadataFormatName ?: return
        val root = meta.getAsTree(formatName) as? IIOMetadataNode ?: return
        val gce = findOrAddNode(root, "GraphicControlExtension")
        gce.setAttribute("disposalMethod", "none")
        gce.setAttribute("userInputFlag", "FALSE")
        gce.setAttribute("transparentColorFlag", "FALSE")
        gce.setAttribute("delayTime", delayCs.toString())
        gce.setAttribute("transparentColorIndex", "0")

        val appExtensions = findOrAddNode(root, "ApplicationExtensions")
        val appNode = IIOMetadataNode("ApplicationExtension")
        appNode.setAttribute("applicationID", "NETSCAPE")
        appNode.setAttribute("authenticationCode", "2.0")
        appNode.userObject = byteArrayOf(0x1, 0x0, 0x0)
        appExtensions.appendChild(appNode)
        meta.setFromTree(formatName, root)
    }

    private fun findOrAddNode(root: IIOMetadataNode, name: String): IIOMetadataNode {
        for (i in 0 until root.length) {
            val item = root.item(i)
            if (item.nodeName == name && item is IIOMetadataNode) return item
        }
        return IIOMetadataNode(name).also { root.appendChild(it) }
    }
}
