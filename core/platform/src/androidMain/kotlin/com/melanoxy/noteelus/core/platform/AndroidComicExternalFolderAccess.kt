package com.melanoxy.noteelus.core.platform

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.compose.ui.graphics.asImageBitmap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.filekit.core.FileKit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.buffer
import okio.sink
import okio.source
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Clock

private const val MAX_SAF_SCAN_DEPTH = 12
private const val MAX_SAF_PDF_RENDER_PX = 2048

private val SAF_PROJECTION = arrayOf(
    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
    DocumentsContract.Document.COLUMN_MIME_TYPE,
    DocumentsContract.Document.COLUMN_SIZE,
    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
)

class AndroidComicExternalFolderAccess(
    private val context: Context,
) : ComicExternalFolderAccess {
    override val isSupported: Boolean = true

    override suspend fun pickFolder(): ComicExternalSource? {
        val picked = runCatching { FileKit.pickDirectory() }.getOrNull() ?: return null
        val treeUri = picked.uri
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        val uriString = treeUri.toString()
        val displayName = withContext(Dispatchers.IO) {
            resolveTreeDisplayName(treeUri)
        } ?: "Comics"
        return ComicExternalSource(
            id = externalComicSourceId(uriString),
            displayName = displayName,
            path = uriString,
            addedAtMillis = Clock.System.now().toEpochMilliseconds(),
        )
    }

    override suspend fun probeAccessible(source: ComicExternalSource): Boolean = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return@withContext false
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext false
        val docUri = runCatching { DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId) }.getOrNull()
            ?: return@withContext false
        try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                cursor.moveToFirst()
            } == true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun scanFolder(
        source: ComicExternalSource,
    ): ComicExternalScanResult = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull()
            ?: return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)

        val entries = mutableListOf<ComicExternalFileEntry>()
        val accessible = runCatching {
            scanDirectory(
                sourceId = source.id,
                treeUri = treeUri,
                parentDocId = rootDocId,
                relativePrefix = "",
                depth = 0,
                out = entries,
            )
        }.getOrDefault(false)

        if (!accessible) {
            return@withContext ComicExternalScanResult(emptyList(), isAccessible = false)
        }
        entries.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.relativePath, b.relativePath) }
        ComicExternalScanResult(
            entries = entries,
            isAccessible = true,
            resolvedDisplayName = resolveTreeDisplayName(treeUri) ?: source.displayName,
        )
    }

    private fun scanDirectory(
        sourceId: String,
        treeUri: Uri,
        parentDocId: String,
        relativePrefix: String,
        depth: Int,
        out: MutableList<ComicExternalFileEntry>,
    ): Boolean {
        if (depth > MAX_SAF_SCAN_DEPTH) return true
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val cursor = try {
            context.contentResolver.query(childrenUri, SAF_PROJECTION, null, null, null)
        } catch (_: SecurityException) {
            return false
        } catch (_: Exception) {
            return false
        } ?: return false

        val subDirs = mutableListOf<Pair<String, String>>()
        cursor.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idIdx < 0 || nameIdx < 0) return false

            while (c.moveToNext()) {
                val docId = c.getString(idIdx) ?: continue
                val name = c.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
                if (name.startsWith('.')) continue
                val mime = if (mimeIdx >= 0) c.getString(mimeIdx) else null
                val relPath = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    subDirs += docId to relPath
                } else {
                    val format = ComicFormat.fromFileName(name) ?: continue
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).takeIf { it >= 0L } else null
                    val mod = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    out += ComicExternalFileEntry(
                        sourceId = sourceId,
                        relativePath = relPath,
                        uriOrPath = docUri.toString(),
                        fileName = name,
                        format = format,
                        sizeBytes = size,
                        lastModifiedMillis = mod,
                    )
                }
            }
        }
        for ((childDocId, childRelPrefix) in subDirs) {
            scanDirectory(sourceId, treeUri, childDocId, childRelPrefix, depth + 1, out)
        }
        return true
    }

    override suspend fun openRandomAccess(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
    ): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        val docUri = runCatching { Uri.parse(entry.uriOrPath) }.getOrNull() ?: return@withContext null
        val pfd = runCatching { context.contentResolver.openFileDescriptor(docUri, "r") }.getOrNull() ?: return@withContext null
        runCatching {
            val stream = FileInputStream(pfd.fileDescriptor)
            val channel = stream.channel
            if (channel.size() <= 0L) {
                stream.close()
                pfd.close()
                return@runCatching null
            }
            AndroidPfdByteSource(pfd, stream, channel)
        }.onFailure {
            runCatching { pfd.close() }
        }.getOrNull()
    }

    override suspend fun openComicSession(
        entry: ComicExternalFileEntry,
        source: ComicExternalSource,
        opener: ComicBookOpener,
    ): ComicBookSession? = withContext(Dispatchers.IO) {
        if (entry.format == ComicFormat.PDF) {
            val docUri = runCatching { Uri.parse(entry.uriOrPath) }.getOrNull() ?: return@withContext null
            val pfd = runCatching { context.contentResolver.openFileDescriptor(docUri, "r") }.getOrNull() ?: return@withContext null
            return@withContext runCatching {
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    null
                } else {
                    PfdPdfComicBookSession(pfd, renderer)
                }
            }.onFailure {
                runCatching { pfd.close() }
            }.getOrNull()
        }
        val byteSource = openRandomAccess(entry, source) ?: return@withContext null
        val session = opener.openSource(byteSource, entry.format, entry.fileName)
        if (session == null) {
            runCatching { byteSource.close() }
        }
        session
    }

    override suspend fun releaseFolder(source: ComicExternalSource) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(source.path),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    override fun formatDisplayPath(source: ComicExternalSource): String {
        val uri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return source.path
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return source.displayName
        return if (docId.startsWith("primary:", ignoreCase = true)) {
            docId.substringAfter(':').ifBlank { source.displayName }
        } else {
            docId.replace(':', '/')
        }
    }

    private fun resolveTreeDisplayName(treeUri: Uri): String? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val queried = runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
        if (queried != null) return queried
        return docId.substringAfterLast(':').substringAfterLast('/').takeIf { it.isNotBlank() }
    }

    private fun findSafChild(treeUri: Uri, parentDocId: String, targetName: String): Pair<String, Long?>? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idIdx < 0 || nameIdx < 0) return@use null
                while (c.moveToNext()) {
                    val name = c.getString(nameIdx) ?: continue
                    if (name == targetName) {
                        val id = c.getString(idIdx) ?: continue
                        val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else null
                        return@use id to size
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun ensureSafChild(treeUri: Uri, parentDocId: String, targetName: String, mimeType: String): String? {
        findSafChild(treeUri, parentDocId, targetName)?.first?.let { return it }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val createdUri = runCatching {
            DocumentsContract.createDocument(context.contentResolver, parentUri, mimeType, targetName)
        }.getOrNull() ?: return null
        return runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull()
    }

    override suspend fun readPortableIndexBytes(source: ComicExternalSource): ByteArray? = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return@withContext null
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return@withContext null
        val cacheDirId = findSafChild(treeUri, rootDocId, PORTABLE_COMIC_CACHE_DIR)?.first ?: return@withContext null
        val (indexDocId, size) = findSafChild(treeUri, cacheDirId, PORTABLE_COMIC_INDEX_FILE) ?: return@withContext null
        if (size != null && (size <= 0L || size > MAX_PORTABLE_INDEX_BYTES)) return@withContext null
        val indexUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, indexDocId)
        runCatching {
            context.contentResolver.openInputStream(indexUri)?.source()?.buffer()?.use { buffered ->
                val bytes = buffered.readByteArray()
                if (bytes.isEmpty() || bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) null else bytes
            }
        }.getOrNull()
    }

    override suspend fun writePortableIndexBytes(source: ComicExternalSource, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (bytes.size.toLong() > MAX_PORTABLE_INDEX_BYTES) return@withContext false
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return@withContext false
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return@withContext false
        val cacheDirId = ensureSafChild(treeUri, rootDocId, PORTABLE_COMIC_CACHE_DIR, DocumentsContract.Document.MIME_TYPE_DIR)
            ?: return@withContext false
        val indexDocId = ensureSafChild(treeUri, cacheDirId, PORTABLE_COMIC_INDEX_FILE, "application/json")
            ?: return@withContext false
        val indexUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, indexDocId)
        runCatching {
            context.contentResolver.openOutputStream(indexUri, "wt")?.sink()?.buffer()?.use { buffered ->
                buffered.write(bytes)
                buffered.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    override suspend fun streamPortableCovers(
        source: ComicExternalSource,
        shouldDecode: (key: String) -> Boolean,
        onCover: suspend (key: String, jpegBytes: ByteArray) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return@withContext 0
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return@withContext 0
        val cacheDirId = findSafChild(treeUri, rootDocId, PORTABLE_COMIC_CACHE_DIR)?.first ?: return@withContext 0
        val coversDocId = findSafChild(treeUri, cacheDirId, PORTABLE_COMIC_COVERS_FILE)?.first ?: return@withContext 0
        val coversUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, coversDocId)
        runCatching {
            context.contentResolver.openInputStream(coversUri)?.source()?.buffer()?.use { buffered ->
                readPortableCoversStream(buffered, shouldDecode, onCover)
            } ?: 0
        }.getOrDefault(0)
    }

    override suspend fun writePortableCovers(
        source: ComicExternalSource,
        keys: List<String>,
        readCoverBytes: suspend (key: String) -> ByteArray?,
    ): Boolean = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(source.path) }.getOrNull() ?: return@withContext false
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return@withContext false
        val cacheDirId = ensureSafChild(treeUri, rootDocId, PORTABLE_COMIC_CACHE_DIR, DocumentsContract.Document.MIME_TYPE_DIR)
            ?: return@withContext false
        val coversDocId = ensureSafChild(treeUri, cacheDirId, PORTABLE_COMIC_COVERS_FILE, "application/octet-stream")
            ?: return@withContext false
        val coversUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, coversDocId)
        runCatching {
            context.contentResolver.openOutputStream(coversUri, "wt")?.sink()?.buffer()?.use { buffered ->
                writePortableCoversStream(buffered, keys, readCoverBytes)
                true
            } ?: false
        }.getOrDefault(false)
    }
}

private class AndroidPfdByteSource(
    private val pfd: ParcelFileDescriptor,
    private val stream: FileInputStream,
    private val channel: FileChannel,
) : RandomAccessByteSource {
    override val size: Long = channel.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0 || position < 0L || position >= size) return 0
        val bb = ByteBuffer.wrap(buffer, offset, length)
        val n = channel.read(bb, position)
        return if (n < 0) 0 else n
    }

    override fun close() {
        runCatching { channel.close() }
        runCatching { stream.close() }
        runCatching { pfd.close() }
    }
}

private class PfdPdfComicBookSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : ComicBookSession {
    override val format: ComicFormat = ComicFormat.PDF
    override val pageCount: Int = renderer.pageCount
    override val metadata: ComicBookMetadata? = null
    override val pages: List<ComicPageEntry> = List(pageCount) { idx ->
        ComicPageEntry(
            index = idx,
            entryName = "page_${idx + 1}.pdf",
            pageType = if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY,
        )
    }

    private val mutex = Mutex()
    private val probed = mutableMapOf<Int, Pair<Int, Int>>()

    override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null

    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? = withContext(Dispatchers.IO) {
        if (pageIndex !in 0 until pageCount) return@withContext null
        mutex.withLock {
            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    val rawW = page.width
                    val rawH = page.height
                    if (rawW <= 0 || rawH <= 0) return@runCatching null
                    val targetMax = (if (maxWidthPx > 0) maxWidthPx else MAX_SAF_PDF_RENDER_PX)
                        .coerceIn(64, MAX_SAF_PDF_RENDER_PX)
                    val scale = (targetMax.toFloat() / max(rawW, rawH).toFloat()).coerceIn(0.15f, 4f)
                    val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
                    val outH = (rawH * scale).roundToInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    probed[pageIndex] = outW to outH
                    ComicPageImage(bitmap.asImageBitmap(), outW, outH)
                }
            }.getOrNull()
        }
    }

    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        if (pageIndex !in 0 until pageCount) return@withContext null
        mutex.withLock {
            probed[pageIndex]?.let { return@withLock it }
            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    if (page.width > 0 && page.height > 0) {
                        (page.width to page.height).also { probed[pageIndex] = it }
                    } else null
                }
            }.getOrNull()
        }
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}
