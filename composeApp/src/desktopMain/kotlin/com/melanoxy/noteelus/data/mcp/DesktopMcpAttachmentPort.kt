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
import com.melanoxy.noteelus.data.services.memoryForAnImport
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
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Base64

private const val MAX_TEXT_EXTRACT_CHARS = 120_000
private const val MAX_PLAIN_TEXT_READ_BYTES = (MAX_TEXT_EXTRACT_CHARS + 1) * 4
private const val MAX_IMAGE_EDGE_PX = 1600
private const val MAX_IMAGE_ENCODED_BYTES = 1_500_000

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val STRUCTURED_DOCUMENT_EXTENSIONS = setOf("pdf", "docx", "odt", "rtf", "html", "htm", "xhtml")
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
        val isImage = ext in IMAGE_EXTENSIONS
        val isStructuredDoc = ext in STRUCTURED_DOCUMENT_EXTENSIONS
        val isPlainText = !isStructuredDoc && (ext in DOCUMENT_TEXT_EXTENSIONS || mime.startsWith("text/"))

        if (!isImage && !isStructuredDoc && !isPlainText) {
            val sizeBytes = openAttachmentSize(storedName, encryptedContainerUuid)
                ?: return@withContext McpAttachmentReadResult.Error(
                    "Attachment '$storedName' is not available locally or its container is locked."
                )
            val meta = McpAttachmentMeta(
                storedName = storedName,
                displayName = displayName,
                legend = legend,
                mimeType = mime,
                sizeBytes = sizeBytes,
                isEncrypted = encryptedContainerUuid != null,
            )
            return@withContext McpAttachmentReadResult.BinaryMetaOnly(
                meta = meta,
                note = "Binary attachment ($mime, $sizeBytes bytes). Direct content preview is only supported for text, PDF/DOCX/ODT/RTF/HTML documents, and images.",
            )
        }

        if (isPlainText) {
            val (totalSize, prefixBytes) = readAttachmentPrefix(storedName, encryptedContainerUuid, MAX_PLAIN_TEXT_READ_BYTES)
                ?: return@withContext McpAttachmentReadResult.Error(
                    "Attachment '$storedName' is not available locally or its container is locked."
                )
            val meta = McpAttachmentMeta(
                storedName = storedName,
                displayName = displayName,
                legend = legend,
                mimeType = mime,
                sizeBytes = totalSize,
                isEncrypted = encryptedContainerUuid != null,
            )
            val decoded = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
                .decode(ByteBuffer.wrap(prefixBytes))
                .toString()
            val truncated = totalSize > prefixBytes.size.toLong() || decoded.length > MAX_TEXT_EXTRACT_CHARS
            val clipped = if (decoded.length > MAX_TEXT_EXTRACT_CHARS) decoded.take(MAX_TEXT_EXTRACT_CHARS) else decoded
            return@withContext McpAttachmentReadResult.TextContent(
                meta = meta,
                extractedText = clipped,
                truncated = truncated,
            )
        }

        val sizeBytes = openAttachmentSize(storedName, encryptedContainerUuid)
            ?: return@withContext McpAttachmentReadResult.Error(
                "Attachment '$storedName' is not available locally or its container is locked."
            )
        val meta = McpAttachmentMeta(
            storedName = storedName,
            displayName = displayName,
            legend = legend,
            mimeType = mime,
            sizeBytes = sizeBytes,
            isEncrypted = encryptedContainerUuid != null,
        )
        val maxInMemoryBytes = minOf(memoryForAnImport() / 3L, Int.MAX_VALUE - 8L)
        if (sizeBytes > maxInMemoryBytes) {
            return@withContext McpAttachmentReadResult.BinaryMetaOnly(
                meta = meta,
                note = "Attachment ($mime, $sizeBytes bytes) exceeds available memory for inline decoding.",
            )
        }
        val bytes = readAttachmentBytes(storedName, encryptedContainerUuid, maxInMemoryBytes)
            ?: return@withContext McpAttachmentReadResult.Error(
                "Attachment '$storedName' is not available locally or its container is locked."
            )

        if (isImage) {
            return@withContext encodeImageForMcp(meta, bytes, mime)
        }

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
        if (size > 100L * 1024 * 1024) {
            return@withContext McpAttachFileResult.Error("File exceeds 100 MB limit: ${file.name}")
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

    private suspend fun openAttachmentSize(storedName: String, encryptedContainerUuid: String?): Long? {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return null
            val reader = v.openSealedFileReader(shownPath) ?: return null
            return try {
                reader.use { it.size.takeIf { s -> s >= 0L } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        return storage.fileSize("${storage.getStoragePath()}/$storedName")?.takeIf { it >= 0L }
    }

    private suspend fun readAttachmentPrefix(
        storedName: String,
        encryptedContainerUuid: String?,
        maxBytes: Int,
    ): Pair<Long, ByteArray>? {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return null
            val reader = v.openSealedFileReader(shownPath) ?: return null
            return try {
                reader.use { r ->
                    if (r.size < 0L) return null
                    val take = minOf(r.size, maxBytes.toLong()).toInt()
                    val out = ByteArray(take)
                    var pos = 0
                    while (pos < take) {
                        val n = r.readAt(pos.toLong(), out, pos, minOf(65_536, take - pos))
                        if (n <= 0) break
                        pos += n
                    }
                    if (pos == take) r.size to out else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val f = File("${storage.getStoragePath()}/$storedName")
        if (!f.isFile) return null
        val total = f.length()
        val take = minOf(total, maxBytes.toLong()).toInt()
        val out = ByteArray(take)
        var pos = 0
        return try {
            FileInputStream(f).use { stream ->
                while (pos < take) {
                    val n = stream.read(out, pos, take - pos)
                    if (n <= 0) break
                    pos += n
                }
            }
            if (pos == take) total to out else null
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun readAttachmentBytes(
        storedName: String,
        encryptedContainerUuid: String?,
        maxBytes: Long,
    ): ByteArray? {
        if (encryptedContainerUuid != null) {
            val v = vault ?: return null
            val shownPath = v.shownPathOf(encryptedContainerUuid, storedName) ?: return null
            // Open directly via chunk reader without writing plaintext to disk or exceeding maxBytes
            val reader = v.openSealedFileReader(shownPath) ?: return null
            return try {
                reader.use { r ->
                    if (r.size < 0L || r.size > maxBytes) return null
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
        val path = "${storage.getStoragePath()}/$storedName"
        val size = storage.fileSize(path) ?: return null
        if (size < 0L || size > maxBytes) return null
        return storage.readFile(path)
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
            ".env", ".netrc", ".npmrc", ".pypirc", ".git-credentials", ".gitconfig",
            ".zsh_history", ".bash_history", ".sh_history", ".pgpass", ".claude.json",
            "claude_desktop_config.json", "mcp.json", "local.properties",
            "id_rsa", "id_ed25519", "id_ecdsa", "id_dsa",
            "credentials", "credentials.json", "shadow", "master.passwd",
            "cookies", "login data", "logins.json", "key4.db",
        )

        private val SENSITIVE_EXTENSIONS = setOf("pem", "key", "p12", "pfx", "jks", "keystore", "kdbx")

        internal fun defaultSensitiveRoots(): List<File> {
            val home = System.getProperty("user.home")?.let(::File)
            return buildList {
                runCatching { add(appDataDirectory().canonicalFile) }
                if (home != null) {
                    listOf(
                        ".ssh", ".gnupg", ".aws", ".azure", ".kube", ".docker",
                        ".config/gh", ".config/gcloud", ".cursor", ".noteelus",
                        "Library/Keychains",
                        "Library/Application Support/Claude",
                        "Library/Application Support/Google/Chrome",
                        "Library/Application Support/Firefox",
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
            val ext = name.substringAfterLast('.', "")
            if (name in SENSITIVE_BASENAMES || name.startsWith(".env.") || ext in SENSITIVE_EXTENSIONS) {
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
