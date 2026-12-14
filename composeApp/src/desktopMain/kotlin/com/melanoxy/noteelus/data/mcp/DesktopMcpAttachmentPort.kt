package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.drive.mimeTypeOf
import com.melanoxy.noteelus.data.importing.ImportRefused
import com.melanoxy.noteelus.data.importing.ImportVerbatim
import com.melanoxy.noteelus.data.importing.ImportedNote
import com.melanoxy.noteelus.data.importing.readImportedFile
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.NoteFiles
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.uuidPartOf
import com.melanoxy.noteelus.notee.noteeEscapedAlt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64

private const val MAX_ATTACH_FILE_BYTES = 50L * 1024 * 1024 // 50 MiB
private const val MAX_TEXT_EXTRACT_CHARS = 120_000
private const val MAX_IMAGE_EDGE_PX = 1600
private const val MAX_IMAGE_ENCODED_BYTES = 1_500_000

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val DOCUMENT_TEXT_EXTENSIONS = setOf(
    "pdf", "docx", "odt", "rtf", "html", "htm", "xhtml",
    "txt", "md", "markdown", "json", "csv", "tsv", "xml", "yaml", "yml",
    "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "css", "scss",
    "sql", "sh", "zsh", "bash", "toml", "ini", "properties", "log", "c", "h", "cpp", "rs", "go", "swift",
)

class DesktopMcpAttachmentPort(
    private val storage: FileStorageManager,
    private val noteFiles: NoteFiles,
    private val vault: ContainerVault?,
    private val sensitiveDirRoots: () -> List<File> = ::defaultSensitiveRoots,
) : McpAttachmentPort {

    override suspend fun sizeOfAttachment(storedName: String, encryptedContainerUuid: String?): Long? {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return null
            val uuid = uuidPartOf(storedName) ?: return null
            return v.sealedFilesHere(encryptedContainerUuid)[uuid]?.first
        }
        return storage.fileSize("${storage.getStoragePath()}/$storedName")
    }

    override suspend fun readAttachment(
        storedName: String,
        displayName: String,
        legend: String?,
        encryptedContainerUuid: String?,
    ): McpAttachmentReadResult = withContext(Dispatchers.IO) {
        val mime = mimeTypeOf(storedName)
        val ext = storedName.substringAfterLast('.', "").lowercase()
        val bytes = readAttachmentBytes(storedName, encryptedContainerUuid)
            ?: return@withContext McpAttachmentReadResult.Error("Attachment '$storedName' is not available locally or its container is locked.")

        val meta = McpAttachmentMeta(
            storedName = storedName,
            displayName = displayName,
            legend = legend,
            mimeType = mime,
            sizeBytes = bytes.size.toLong(),
            isEncrypted = encryptedContainerUuid != null,
        )

        if (ext in IMAGE_EXTENSIONS) {
            return@withContext encodeImageForMcp(meta, bytes, mime)
        }

        if (ext in DOCUMENT_TEXT_EXTENSIONS || mime.startsWith("text/")) {
            val extracted = extractTextFromBytes(bytes, displayName.ifBlank { storedName }, ext)
            if (extracted != null) {
                val truncated = extracted.length > MAX_TEXT_EXTRACT_CHARS
                val clipped = if (truncated) extracted.take(MAX_TEXT_EXTRACT_CHARS) else extracted
                return@withContext McpAttachmentReadResult.TextContent(
                    meta = meta,
                    extractedText = clipped,
                    truncated = truncated,
                )
            }
        }

        McpAttachmentReadResult.BinaryMetaOnly(
            meta = meta,
            note = "Binary attachment ($mime, ${bytes.size} bytes). Direct content preview is only supported for text, PDF/DOCX/ODT/RTF/HTML documents, and images.",
        )
    }

    override suspend fun attachLocalFile(
        noteId: Long,
        place: NotePlace,
        openText: String?,
        localPath: String,
        legend: String,
    ): McpAttachFileResult = withContext(Dispatchers.IO) {
        val file = try {
            File(localPath).canonicalFile
        } catch (e: Exception) {
            return@withContext McpAttachFileResult.Error("Invalid file path: ${e.message}")
        }
        if (!file.exists() || !file.isFile || !file.canRead()) {
            return@withContext McpAttachFileResult.Error("File does not exist or cannot be read: ${file.path}")
        }
        val blockedReason = checkSensitivePath(file, sensitiveDirRoots())
        if (blockedReason != null) {
            return@withContext McpAttachFileResult.Error("Refused by security policy: $blockedReason")
        }
        val size = file.length()
        if (size <= 0L) {
            return@withContext McpAttachFileResult.Error("File is empty: ${file.name}")
        }
        if (size > MAX_ATTACH_FILE_BYTES) {
            return@withContext McpAttachFileResult.Error("File exceeds 50 MiB limit (${size / (1024 * 1024)} MiB).")
        }

        val originalName = file.name
        val ext = originalName.substringAfterLast('.', "").lowercase()
        val batch = noteFiles.batch(noteId = noteId, draftPlace = place, openText = openText, legend = legend)
        val stored = try {
            batch.storeLocalFile(name = originalName, extension = ext, localPath = file.absolutePath)
        } catch (e: Exception) {
            return@withContext McpAttachFileResult.Error("Failed to store attachment: ${e.message}")
        }
        val effectiveAlt = legend.ifBlank { originalName }
        val embed = "![${noteeEscapedAlt(effectiveAlt)}](${stored.storedName})"
        McpAttachFileResult.Attached(
            storedName = stored.storedName,
            originalName = stored.originalName,
            markdownEmbed = embed,
        )
    }

    private suspend fun readAttachmentBytes(storedName: String, encryptedContainerUuid: String?): ByteArray? {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return null
            // Open directly via chunk reader without writing plaintext to disk or buffering > MAX_ATTACH_FILE_BYTES
            val reader = v.openSealedFileReader(shownPath) ?: return null
            return try {
                reader.use { r ->
                    if (r.size < 0L || r.size > MAX_ATTACH_FILE_BYTES) return null
                    val out = ByteArray(r.size.toInt())
                    var pos = 0
                    while (pos < out.size) {
                        val n = r.readAt(pos.toLong(), out, pos, minOf(65_536, out.size - pos))
                        if (n <= 0) break
                        pos += n
                    }
                    if (pos == out.size) out else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        return storage.readFile("${storage.getStoragePath()}/$storedName")
    }

    private fun extractTextFromBytes(bytes: ByteArray, fileName: String, ext: String): String? =
        extractAttachmentTextFromBytes(bytes, fileName, ext)

    private fun encodeImageForMcp(meta: McpAttachmentMeta, bytes: ByteArray, originalMime: String): McpAttachmentReadResult {
        val encoded = encodeSkiaImageForMcp(
            bytes = bytes,
            originalMime = originalMime,
            maxEdgePx = MAX_IMAGE_EDGE_PX,
            maxEncodedBytes = MAX_IMAGE_ENCODED_BYTES,
            preferPng = false,
        ) ?: return McpAttachmentReadResult.BinaryMetaOnly(meta, "Image could not be decoded for inline preview.")
        return McpAttachmentReadResult.ImageContent(
            meta = meta,
            base64Data = Base64.getEncoder().encodeToString(encoded.bytes),
            mimeType = encoded.mimeType,
            width = encoded.width,
            height = encoded.height,
        )
    }

    companion object {
        private val SENSITIVE_BASENAMES = setOf(
            ".env", ".netrc", ".npmrc", ".pypirc", ".git-credentials",
            "id_rsa", "id_ed25519", "id_ecdsa", "id_dsa",
            "credentials", "credentials.json", "shadow", "master.passwd",
        )

        internal fun defaultSensitiveRoots(): List<File> {
            val home = System.getProperty("user.home")?.let(::File)
            return buildList {
                runCatching { add(appDataDirectory().canonicalFile) }
                if (home != null) {
                    listOf(
                        ".ssh", ".gnupg", ".aws", ".kube", ".docker",
                        ".config/gh", ".config/gcloud",
                        "Library/Keychains",
                    ).forEach { rel ->
                        runCatching { add(File(home, rel).canonicalFile) }
                    }
                }
                listOf("/etc/shadow", "/etc/master.passwd", "/private/etc/master.passwd").forEach {
                    runCatching { add(File(it).canonicalFile) }
                }
            }
        }

        internal fun checkSensitivePath(canonicalFile: File, blockedRoots: List<File>): String? {
            val path = canonicalFile.toPath().normalize()
            val name = canonicalFile.name.lowercase()
            if (name in SENSITIVE_BASENAMES || name.startsWith(".env.")) {
                return "Access to credential/secret file '${canonicalFile.name}' is blocked."
            }
            for (root in blockedRoots) {
                val rootPath = runCatching { root.canonicalFile.toPath().normalize() }.getOrNull() ?: continue
                if (path == rootPath || path.startsWith(rootPath)) {
                    return "Access inside protected directory '${root.name}' is blocked."
                }
            }
            return null
        }
    }
}

internal data class EncodedMcpImage(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

private val PASSTHROUGH_IMAGE_MIMES = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

internal fun encodeSkiaImageForMcp(
    bytes: ByteArray,
    originalMime: String,
    maxEdgePx: Int,
    maxEncodedBytes: Int,
    preferPng: Boolean,
): EncodedMcpImage? = runCatching {
    Image.makeFromEncoded(bytes).use { image ->
        val w = image.width
        val h = image.height
        val needsResize = w > maxEdgePx || h > maxEdgePx
        if (!needsResize && bytes.size <= maxEncodedBytes && originalMime in PASSTHROUGH_IMAGE_MIMES) {
            return@use EncodedMcpImage(bytes = bytes, mimeType = originalMime, width = w, height = h)
        }
        val scale = minOf(1.0f, maxEdgePx.toFloat() / maxOf(w, h).coerceAtLeast(1))
        val outW = (w * scale).toInt().coerceAtLeast(1)
        val outH = (h * scale).toInt().coerceAtLeast(1)
        Surface.makeRasterN32Premul(outW, outH).use { surface ->
            Paint().use { paint ->
                surface.canvas.drawImageRect(
                    image = image,
                    src = Rect.makeWH(w.toFloat(), h.toFloat()),
                    dst = Rect.makeWH(outW.toFloat(), outH.toFloat()),
                    samplingMode = SamplingMode.LINEAR,
                    paint = paint,
                    strict = true,
                )
            }
            surface.makeImageSnapshot().use { resized ->
                val encodedPair = if (preferPng) {
                    resized.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes to "image/png" }
                        ?: resized.encodeToData(EncodedImageFormat.JPEG, 82)?.use { it.bytes to "image/jpeg" }
                } else {
                    resized.encodeToData(EncodedImageFormat.JPEG, 82)?.use { it.bytes to "image/jpeg" }
                        ?: resized.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes to "image/png" }
                }
                if (encodedPair != null) {
                    EncodedMcpImage(bytes = encodedPair.first, mimeType = encodedPair.second, width = outW, height = outH)
                } else {
                    EncodedMcpImage(bytes = bytes, mimeType = originalMime, width = w, height = h)
                }
            }
        }
    }
}.getOrNull()

internal fun extractAttachmentTextFromBytes(bytes: ByteArray, fileName: String, ext: String): String? {
    if (ext in setOf("pdf", "docx", "odt", "rtf", "html", "htm", "xhtml")) {
        return when (val outcome = readImportedFile(bytes, fileName)) {
            is ImportedNote -> outcome.document.text { null }
            is ImportVerbatim -> outcome.text
            is ImportRefused -> null
        }
    }
    return runCatching { bytes.toString(StandardCharsets.UTF_8) }.getOrNull()
}
