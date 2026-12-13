package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.capture.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.util.Base64

private const val MAX_CLIPBOARD_IMAGE_EDGE = 1400

class DesktopMcpClipboardPort(
    private val storeProvider: () -> ClipboardHistoryStore?,
) : McpClipboardPort {

    override val isAvailable: Boolean get() = storeProvider() != null

    override suspend fun search(
        query: String?,
        kind: String?,
        pinnedOnly: Boolean,
        limit: Int,
    ): List<McpClipboardItem> = withContext(Dispatchers.IO) {
        val store = storeProvider() ?: return@withContext emptyList()
        val base = if (query.isNullOrBlank()) store.entriesFlow.value else store.search(query)
        val kindEnum = kind?.let { raw ->
            ClipboardItemKind.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
        base.asSequence()
            .filter { !pinnedOnly || it.isPinned }
            .filter { kindEnum == null || it.kind == kindEnum }
            .take(limit.coerceIn(1, 100))
            .map { e ->
                McpClipboardItem(
                    id = e.id,
                    kind = e.kind.name.lowercase(),
                    text = e.text,
                    filePaths = e.filePaths,
                    imageWidth = e.imageWidth.takeIf { it > 0 },
                    imageHeight = e.imageHeight.takeIf { it > 0 },
                    sourceApp = e.sourceApp,
                    createdAtMs = e.createdAtMs,
                    isPinned = e.isPinned,
                )
            }
            .toList()
    }

    override suspend fun readImage(entryId: String): McpClipboardImageResult = withContext(Dispatchers.IO) {
        val store = storeProvider()
            ?: return@withContext McpClipboardImageResult.Error("Clipboard history store is not available.")
        val entry = store.entriesFlow.value.firstOrNull { it.id == entryId }
            ?: return@withContext McpClipboardImageResult.Error("Clipboard entry '$entryId' not found.")
        if (entry.kind != ClipboardItemKind.IMAGE) {
            return@withContext McpClipboardImageResult.Error("Clipboard entry '$entryId' is not an image (kind=${entry.kind.name.lowercase()}).")
        }
        val file = store.imageFileOf(entry)
            ?: return@withContext McpClipboardImageResult.Error("Image file for clipboard entry '$entryId' is missing on disk.")
        val raw = runCatching { file.readBytes() }.getOrNull()
            ?: return@withContext McpClipboardImageResult.Error("Could not read clipboard image file.")

        try {
            val image = Image.makeFromEncoded(raw)
            val w = image.width
            val h = image.height
            val outBytes: ByteArray
            val outMime: String
            val outW: Int
            val outH: Int
            if (w <= MAX_CLIPBOARD_IMAGE_EDGE && h <= MAX_CLIPBOARD_IMAGE_EDGE && raw.size <= 1_500_000) {
                outBytes = raw
                outMime = "image/png"
                outW = w
                outH = h
            } else {
                val scale = minOf(1.0f, MAX_CLIPBOARD_IMAGE_EDGE.toFloat() / maxOf(w, h).coerceAtLeast(1))
                outW = (w * scale).toInt().coerceAtLeast(1)
                outH = (h * scale).toInt().coerceAtLeast(1)
                val surface = Surface.makeRasterN32Premul(outW, outH)
                surface.canvas.drawImageRect(
                    image = image,
                    src = Rect.makeWH(w.toFloat(), h.toFloat()),
                    dst = Rect.makeWH(outW.toFloat(), outH.toFloat()),
                    samplingMode = SamplingMode.LINEAR,
                    paint = Paint(),
                    strict = true,
                )
                val resized = surface.makeImageSnapshot()
                outBytes = resized.encodeToData(EncodedImageFormat.PNG)?.bytes ?: raw
                outMime = "image/png"
                surface.close()
                resized.close()
            }
            image.close()
            McpClipboardImageResult.Image(
                base64Data = Base64.getEncoder().encodeToString(outBytes),
                mimeType = outMime,
                width = outW,
                height = outH,
            )
        } catch (t: Throwable) {
            McpClipboardImageResult.Error("Failed to decode clipboard image: ${t.message}")
        }
    }
}
