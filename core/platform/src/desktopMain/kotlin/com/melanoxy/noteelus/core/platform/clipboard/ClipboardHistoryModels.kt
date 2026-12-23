package com.melanoxy.noteelus.core.platform.clipboard

import kotlinx.serialization.Serializable

@Serializable
enum class ClipboardItemKind {
    TEXT,
    URL,
    IMAGE,
    FILES,
}

@Serializable
data class ClipboardEntry(
    val id: String,
    val kind: ClipboardItemKind,
    val text: String? = null,
    val imageFileName: String? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val filePaths: List<String> = emptyList(),
    val sourceApp: String? = null,
    val sourceBundleId: String? = null,
    val createdAtMs: Long,
    val isPinned: Boolean = false,
    val contentHash: String,
) {
    val previewTitle: String
        get() = when (kind) {
            ClipboardItemKind.TEXT, ClipboardItemKind.URL ->
                text.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: text.orEmpty()
            ClipboardItemKind.IMAGE ->
                if (imageWidth > 0 && imageHeight > 0) "Image ${imageWidth}×${imageHeight}" else "Image"
            ClipboardItemKind.FILES ->
                if (filePaths.size == 1) filePaths.first().substringAfterLast('/').substringAfterLast('\\')
                else "${filePaths.size} fichiers"
        }
}
