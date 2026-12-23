package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

private const val MAX_CLIPBOARD_IMAGE_EDGE = 1400
private const val MAX_CLIPBOARD_IMAGE_BYTES = 1_500_000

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

        val encoded = encodeSkiaImageForMcp(
            bytes = raw,
            originalMime = "image/png",
            maxEdgePx = MAX_CLIPBOARD_IMAGE_EDGE,
            maxEncodedBytes = MAX_CLIPBOARD_IMAGE_BYTES,
            preferPng = true,
        ) ?: return@withContext McpClipboardImageResult.Error("Failed to decode clipboard image.")
        McpClipboardImageResult.Image(
            base64Data = Base64.getEncoder().encodeToString(encoded.bytes),
            mimeType = encoded.mimeType,
            width = encoded.width,
            height = encoded.height,
        )
    }
}
