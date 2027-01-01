package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.core.database.model.NotePlace
import kotlinx.serialization.json.JsonObject

data class McpAttachmentMeta(
    val storedName: String,
    val displayName: String,
    val legend: String?,
    val mimeType: String,
    val sizeBytes: Long?,
    val isEncrypted: Boolean,
)

sealed interface McpAttachmentReadResult {
    data class TextContent(
        val meta: McpAttachmentMeta,
        val extractedText: String,
        val truncated: Boolean = false,
    ) : McpAttachmentReadResult

    data class ImageContent(
        val meta: McpAttachmentMeta,
        val base64Data: String,
        val mimeType: String,
        val width: Int? = null,
        val height: Int? = null,
    ) : McpAttachmentReadResult

    data class BinaryMetaOnly(
        val meta: McpAttachmentMeta,
        val note: String,
    ) : McpAttachmentReadResult

    data class Error(val message: String) : McpAttachmentReadResult
}

sealed interface McpAttachFileResult {
    data class Attached(
        val storedName: String,
        val originalName: String,
        val markdownEmbed: String,
    ) : McpAttachFileResult

    data class Error(val message: String) : McpAttachFileResult
}

interface McpAttachmentPort {
    suspend fun readAttachment(
        storedName: String,
        displayName: String,
        legend: String?,
        encryptedContainerUuid: String?,
    ): McpAttachmentReadResult

    suspend fun sizeOfAttachment(
        storedName: String,
        encryptedContainerUuid: String?,
    ): Long?

    suspend fun attachLocalFile(
        noteId: Long,
        place: NotePlace,
        openText: String?,
        localPath: String,
        legend: String,
    ): McpAttachFileResult
}

object UnavailableMcpAttachmentPort : McpAttachmentPort {
    override suspend fun readAttachment(
        storedName: String,
        displayName: String,
        legend: String?,
        encryptedContainerUuid: String?,
    ): McpAttachmentReadResult = McpAttachmentReadResult.Error("Attachment reading is not available on this platform.")

    override suspend fun sizeOfAttachment(storedName: String, encryptedContainerUuid: String?): Long? = null

    override suspend fun attachLocalFile(
        noteId: Long,
        place: NotePlace,
        openText: String?,
        localPath: String,
        legend: String,
    ): McpAttachFileResult = McpAttachFileResult.Error("Local file attachment is not available on this platform.")
}

data class McpClipboardItem(
    val id: String,
    val kind: String,
    val text: String?,
    val filePaths: List<String>,
    val imageWidth: Int?,
    val imageHeight: Int?,
    val sourceApp: String?,
    val createdAtMs: Long,
    val isPinned: Boolean,
)

sealed interface McpClipboardImageResult {
    data class Image(val base64Data: String, val mimeType: String, val width: Int?, val height: Int?) : McpClipboardImageResult
    data class Error(val message: String) : McpClipboardImageResult
}

interface McpClipboardPort {
    val isAvailable: Boolean
    suspend fun search(query: String?, kind: String?, pinnedOnly: Boolean, limit: Int): List<McpClipboardItem>
    suspend fun readImage(entryId: String): McpClipboardImageResult
}

object UnavailableMcpClipboardPort : McpClipboardPort {
    override val isAvailable: Boolean = false
    override suspend fun search(query: String?, kind: String?, pinnedOnly: Boolean, limit: Int): List<McpClipboardItem> = emptyList()
    override suspend fun readImage(entryId: String): McpClipboardImageResult =
        McpClipboardImageResult.Error("Clipboard history is not available on this platform.")
}

interface McpUiActionsPort {
    suspend fun openNote(noteId: Long, focusWindow: Boolean): Boolean
    fun onActivity(entry: McpActivityEntry)
}

object NoOpMcpUiActionsPort : McpUiActionsPort {
    override suspend fun openNote(noteId: Long, focusWindow: Boolean): Boolean = false
    override fun onActivity(entry: McpActivityEntry) = Unit
}

interface McpComicLibraryPort {
    val isAvailable: Boolean
    suspend fun getLibraryStatus(): McpToolCallResult
    suspend fun listCollections(folderPath: String?, includeItems: Boolean, limit: Int): McpToolCallResult
    suspend fun searchComics(query: String, mode: String, filter: String, limit: Int): McpToolCallResult
    suspend fun listReadingOrders(orderId: String?, includeEntries: Boolean): McpToolCallResult
    suspend fun syncLibrary(
        rescanSources: Boolean,
        sourceId: String?,
        syncDrive: Boolean,
        enrichMetadata: Boolean,
        resetCheckedMetadata: Boolean,
        indexSemantic: Boolean,
        includeInteriorPages: Boolean?,
        wait: Boolean,
    ): McpToolCallResult
    suspend fun upsertReadingOrder(args: JsonObject): McpToolCallResult
    suspend fun deleteReadingOrder(orderId: String): McpToolCallResult
    suspend fun updateComicMetadata(args: JsonObject): McpToolCallResult
}

object UnavailableMcpComicLibraryPort : McpComicLibraryPort {
    override val isAvailable: Boolean = false
    private fun unavailable(): McpToolCallResult =
        McpToolCallResult.error("Comic library is not available on this platform.", code = "COMIC_LIBRARY_UNAVAILABLE")

    override suspend fun getLibraryStatus(): McpToolCallResult = unavailable()
    override suspend fun listCollections(folderPath: String?, includeItems: Boolean, limit: Int): McpToolCallResult = unavailable()
    override suspend fun searchComics(query: String, mode: String, filter: String, limit: Int): McpToolCallResult = unavailable()
    override suspend fun listReadingOrders(orderId: String?, includeEntries: Boolean): McpToolCallResult = unavailable()
    override suspend fun syncLibrary(
        rescanSources: Boolean,
        sourceId: String?,
        syncDrive: Boolean,
        enrichMetadata: Boolean,
        resetCheckedMetadata: Boolean,
        indexSemantic: Boolean,
        includeInteriorPages: Boolean?,
        wait: Boolean,
    ): McpToolCallResult = unavailable()
    override suspend fun upsertReadingOrder(args: JsonObject): McpToolCallResult = unavailable()
    override suspend fun deleteReadingOrder(orderId: String): McpToolCallResult = unavailable()
    override suspend fun updateComicMetadata(args: JsonObject): McpToolCallResult = unavailable()
}
