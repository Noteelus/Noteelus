package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileHandle
import okio.Path.Companion.toPath

private const val MAX_COMIC_INFO_READ_BYTES = 2L shl 20

/**
 * Default multi-platform [ComicBookOpener] handling `.cbz` (ZIP/ZIP64), `.cbt` (TAR), `.pdf`
 * (via [PdfDocumentRenderer]), and delegating `.cbr` / `.cb7` to [nativeDriver].
 *
 * Magic-byte sniffing automatically recovers misnamed archives (e.g. a ZIP renamed `.cbr` or a
 * RAR renamed `.cbz`), just like YACReader.
 */
class DefaultComicBookOpener(
    private val pdfRenderer: () -> PdfDocumentRenderer = { UnsupportedPdfDocumentRenderer },
    private val nativeDriver: NativeComicArchiveDriver = createNativeComicArchiveDriver(),
) : ComicBookOpener {

    override fun supportsFormat(format: ComicFormat): Boolean = when (format) {
        ComicFormat.CBZ, ComicFormat.CBT -> true
        ComicFormat.PDF -> pdfRenderer().isSupported
        ComicFormat.CBR, ComicFormat.CB7 -> nativeDriver.supportsFormat(format)
    }

    override suspend fun infoOf(path: String, fileName: String?): ComicBookInfo? {
        if (path.isBlank()) return null
        val formatHint = ComicFormat.fromFileName(fileName ?: path)
        if (formatHint == ComicFormat.PDF) {
            val info = pdfRenderer().infoOf(path) ?: return null
            return ComicBookInfo(
                format = ComicFormat.PDF,
                pageCount = info.pageCount,
                firstPageAspectRatio = info.firstPageAspectRatio,
                metadata = null,
            )
        }
        return open(path, fileName)?.use { session ->
            val firstDim = if (session.pageCount > 0) session.probePageDimensions(0) else null
            val ratio = firstDim?.let { (w, h) -> if (w > 0 && h > 0) w / h.toFloat() else null }
            ComicBookInfo(
                format = session.format,
                pageCount = session.pageCount,
                firstPageAspectRatio = ratio,
                metadata = session.metadata,
            )
        }
    }

    override suspend fun renderCover(path: String, maxWidthPx: Int, fileName: String?): ComicPageImage? {
        if (path.isBlank()) return null
        val formatHint = ComicFormat.fromFileName(fileName ?: path)
        if (formatHint == ComicFormat.PDF) {
            val page = pdfRenderer().renderPage(path, 0, maxWidthPx) ?: return null
            return ComicPageImage(page.picture, page.width, page.height)
        }
        return open(path, fileName)?.use { session ->
            if (session.pageCount <= 0) return@use null
            val coverIdx = session.pages.indexOfFirst { it.pageType == ComicPageType.FRONT_COVER }
                .takeIf { it >= 0 } ?: 0
            session.renderPage(coverIdx, maxWidthPx)
        }
    }

    override suspend fun open(path: String, fileName: String?): ComicBookSession? = withContext(Dispatchers.Default) {
        if (path.isBlank()) return@withContext null
        val hint = ComicFormat.fromFileName(fileName ?: path)
        if (hint == ComicFormat.PDF) {
            return@withContext openPdfPath(path)
        }

        val handle = runCatching { platformFileSystem.openReadOnly(path.toPath()) }.getOrNull() ?: return@withContext null
        val source = FileHandleRandomAccessSource(handle)
        val detected = sniffComicFormat(source) ?: hint
        when (detected) {
            ComicFormat.CBZ -> runCatching { openZipSession(source) }.onFailure { runCatching { source.close() } }.getOrNull()
            ComicFormat.CBT -> runCatching { openTarSession(source) }.onFailure { runCatching { source.close() } }.getOrNull()
            ComicFormat.PDF -> {
                runCatching { source.close() }
                openPdfPath(path)
            }
            ComicFormat.CBR, ComicFormat.CB7 -> {
                runCatching { source.close() }
                if (nativeDriver.supportsFormat(detected)) {
                    runCatching { nativeDriver.openPath(path, detected) }.getOrNull()
                } else null
            }
            null -> {
                runCatching { source.close() }
                null
            }
        }
    }

    override suspend fun openSource(
        source: RandomAccessByteSource,
        format: ComicFormat,
        fileName: String?,
    ): ComicBookSession? = withContext(Dispatchers.Default) {
        val detected = sniffComicFormat(source) ?: format
        when (detected) {
            ComicFormat.CBZ -> runCatching { openZipSession(source) }.getOrNull()
            ComicFormat.CBT -> runCatching { openTarSession(source) }.getOrNull()
            ComicFormat.CBR, ComicFormat.CB7 -> {
                if (!nativeDriver.supportsFormat(detected)) return@withContext null
                val direct = runCatching { nativeDriver.openSource(source, detected) }.getOrNull()
                if (direct != null) return@withContext direct
                val bytes = readSourceBytesBounded(source) ?: return@withContext null
                runCatching { nativeDriver.openBytes(bytes, detected) }.getOrNull()
            }
            ComicFormat.PDF -> {
                val renderer = pdfRenderer()
                if (!renderer.isSupported || !renderer.supportsBytes) return@withContext null
                val bytes = readSourceBytesBounded(source) ?: return@withContext null
                openPdfBytes(bytes, renderer)
            }
        }
    }

    private suspend fun openPdfPath(path: String): ComicBookSession? {
        val renderer = pdfRenderer()
        if (!renderer.isSupported) return null
        val info = renderer.infoOf(path) ?: return null
        if (info.pageCount <= 0) return null
        return PdfPathComicBookSession(renderer, path, info)
    }

    private suspend fun openPdfBytes(bytes: ByteArray, renderer: PdfDocumentRenderer): ComicBookSession? {
        val info = renderer.infoOfBytes(bytes) ?: return null
        if (info.pageCount <= 0) return null
        return PdfBytesComicBookSession(renderer, bytes, info)
    }

    private fun openZipSession(source: RandomAccessByteSource): ComicBookSession? {
        val archive = ComicZipArchive.open(source)
        val infoEntry = archive.entries.firstOrNull { isComicInfoXmlEntry(it.path) }
        val metadata = infoEntry?.let { entry ->
            runCatching { parseComicInfoXml(entry.readBytes(MAX_COMIC_INFO_READ_BYTES)) }.getOrNull()
        }
        val imageEntries = archive.entries
            .filter { isComicImageEntry(it.path) }
            .sortedWith { a, b -> ComicEntryNaturalComparator.compare(a.path, b.path) }
        if (imageEntries.isEmpty()) {
            runCatching { archive.close() }
            return null
        }
        val pages = buildComicPageEntries(imageEntries.map { it.path }, metadata)
        return EntryComicBookSession(
            format = ComicFormat.CBZ,
            pages = pages,
            metadata = metadata,
            readEntryBytes = { idx -> imageEntries[idx].readBytes() },
            closeArchive = { archive.close() },
        )
    }

    private fun openTarSession(source: RandomAccessByteSource): ComicBookSession? {
        val archive = ComicTarArchive.open(source)
        val infoEntry = archive.entries.firstOrNull { isComicInfoXmlEntry(it.path) }
        val metadata = infoEntry?.let { entry ->
            runCatching { parseComicInfoXml(entry.readBytes(MAX_COMIC_INFO_READ_BYTES)) }.getOrNull()
        }
        val imageEntries = archive.entries
            .filter { isComicImageEntry(it.path) }
            .sortedWith { a, b -> ComicEntryNaturalComparator.compare(a.path, b.path) }
        if (imageEntries.isEmpty()) {
            runCatching { archive.close() }
            return null
        }
        val pages = buildComicPageEntries(imageEntries.map { it.path }, metadata)
        return EntryComicBookSession(
            format = ComicFormat.CBT,
            pages = pages,
            metadata = metadata,
            readEntryBytes = { idx -> imageEntries[idx].readBytes() },
            closeArchive = { archive.close() },
        )
    }
}

fun buildComicPageEntries(
    sortedEntryNames: List<String>,
    metadata: ComicBookMetadata?,
): List<ComicPageEntry> {
    val byIndex = metadata?.pageMetadata?.associateBy { it.imageIndex }.orEmpty()
    return sortedEntryNames.mapIndexed { idx, name ->
        val meta = byIndex[idx]
        ComicPageEntry(
            index = idx,
            entryName = name,
            pageType = meta?.type ?: if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY,
            isDoublePage = meta?.isDoublePage == true,
            imageWidth = meta?.imageWidth,
            imageHeight = meta?.imageHeight,
        )
    }
}

/**
 * Shared thread-safe [ComicBookSession] implementation used by ZIP, TAR, and platform native
 * archive drivers (`.cbr`, `.cb7`).
 */
class EntryComicBookSession(
    override val format: ComicFormat,
    override val pages: List<ComicPageEntry>,
    override val metadata: ComicBookMetadata?,
    private val readEntryBytes: suspend (Int) -> ByteArray?,
    private val closeArchive: () -> Unit,
) : ComicBookSession {
    override val pageCount: Int get() = pages.size

    private val mutex = Mutex()
    private val probedDims = mutableMapOf<Int, Pair<Int, Int>>()

    override suspend fun readPageBytes(pageIndex: Int): ByteArray? {
        if (pageIndex !in pages.indices) return null
        return withContext(IoDispatcher) {
            mutex.withLock {
                runCatching { readEntryBytes(pageIndex) }.getOrNull()
            }
        }
    }

    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? {
        val bytes = readPageBytes(pageIndex) ?: return null
        return withContext(Dispatchers.Default) {
            decodeComicImageBitmap(bytes, maxWidthPx)?.also { img ->
                if (maxWidthPx <= 0) {
                    mutex.withLock { probedDims[pageIndex] = img.width to img.height }
                } else {
                    val page = pages[pageIndex]
                    val alreadyKnown = (page.imageWidth != null && page.imageHeight != null) ||
                        mutex.withLock { pageIndex in probedDims }
                    if (!alreadyKnown) {
                        probeComicImageSize(bytes)?.let { dims ->
                            mutex.withLock { probedDims[pageIndex] = dims }
                        }
                    }
                }
            }
        }
    }

    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? {
        if (pageIndex !in pages.indices) return null
        val page = pages[pageIndex]
        if (page.imageWidth != null && page.imageHeight != null) {
            return page.imageWidth to page.imageHeight
        }
        mutex.withLock { probedDims[pageIndex] }?.let { return it }
        val bytes = readPageBytes(pageIndex) ?: return null
        val dims = probeComicImageSize(bytes)
            ?: decodeComicImageBitmap(bytes, maxWidthPx = 128)?.let { it.width to it.height }
        if (dims != null) {
            mutex.withLock { probedDims[pageIndex] = dims }
        }
        return dims
    }

    override fun close() {
        runCatching { closeArchive() }
    }
}

private class PdfPathComicBookSession(
    private val renderer: PdfDocumentRenderer,
    private val path: String,
    private val info: PdfDocumentInfo,
) : ComicBookSession {
    override val format: ComicFormat = ComicFormat.PDF
    override val pageCount: Int = info.pageCount
    override val metadata: ComicBookMetadata? = null
    override val pages: List<ComicPageEntry> = List(info.pageCount) { idx ->
        ComicPageEntry(
            index = idx,
            entryName = "page_${idx + 1}.pdf",
            pageType = if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY,
        )
    }
    private val probed = mutableMapOf<Int, Pair<Int, Int>>()

    override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null

    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? {
        if (pageIndex !in 0 until pageCount) return null
        val targetW = if (maxWidthPx > 0) maxWidthPx else 2_000
        val img = renderer.renderPage(path, pageIndex, targetW) ?: return null
        probed[pageIndex] = img.width to img.height
        return ComicPageImage(img.picture, img.width, img.height)
    }

    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? {
        if (pageIndex !in 0 until pageCount) return null
        probed[pageIndex]?.let { return it }
        if (pageIndex == 0 && info.firstPageAspectRatio != null) {
            val h = 1000
            val w = (h * info.firstPageAspectRatio).toInt().coerceAtLeast(1)
            return w to h
        }
        val thumb = renderer.renderPage(path, pageIndex, 160) ?: return null
        return (thumb.width to thumb.height).also { probed[pageIndex] = it }
    }

    override fun close() = Unit
}

private class PdfBytesComicBookSession(
    private val renderer: PdfDocumentRenderer,
    private val bytes: ByteArray,
    private val info: PdfDocumentInfo,
) : ComicBookSession {
    override val format: ComicFormat = ComicFormat.PDF
    override val pageCount: Int = info.pageCount
    override val metadata: ComicBookMetadata? = null
    override val pages: List<ComicPageEntry> = List(info.pageCount) { idx ->
        ComicPageEntry(
            index = idx,
            entryName = "page_${idx + 1}.pdf",
            pageType = if (idx == 0) ComicPageType.FRONT_COVER else ComicPageType.STORY,
        )
    }
    private val probed = mutableMapOf<Int, Pair<Int, Int>>()

    override suspend fun readPageBytes(pageIndex: Int): ByteArray? = null

    override suspend fun renderPage(pageIndex: Int, maxWidthPx: Int): ComicPageImage? {
        if (pageIndex !in 0 until pageCount) return null
        val targetW = if (maxWidthPx > 0) maxWidthPx else 2_000
        val img = renderer.renderPageBytes(bytes, pageIndex, targetW) ?: return null
        probed[pageIndex] = img.width to img.height
        return ComicPageImage(img.picture, img.width, img.height)
    }

    override suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>? {
        if (pageIndex !in 0 until pageCount) return null
        probed[pageIndex]?.let { return it }
        if (pageIndex == 0 && info.firstPageAspectRatio != null) {
            val h = 1000
            val w = (h * info.firstPageAspectRatio).toInt().coerceAtLeast(1)
            return w to h
        }
        val thumb = renderer.renderPageBytes(bytes, pageIndex, 160) ?: return null
        return (thumb.width to thumb.height).also { probed[pageIndex] = it }
    }

    override fun close() = Unit
}

/**
 * Inspects the first 512 bytes of [source] to determine its true archive format regardless of
 * filename extension.
 */
fun sniffComicFormat(source: RandomAccessByteSource): ComicFormat? {
    if (source.size < 8L) return null
    val len = minOf(512L, source.size).toInt()
    val head = ByteArray(len)
    var got = 0
    while (got < len) {
        val n = source.readAt(got.toLong(), head, got, len - got)
        if (n <= 0) break
        got += n
    }
    if (got < 6) return null

    // ZIP: PK\x03\x04 or PK\x05\x06 or PK\x07\x08
    if (head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() &&
        ((head[2] == 0x03.toByte() && head[3] == 0x04.toByte()) ||
            (head[2] == 0x05.toByte() && head[3] == 0x06.toByte()) ||
            (head[2] == 0x07.toByte() && head[3] == 0x08.toByte()))
    ) {
        return ComicFormat.CBZ
    }
    // RAR4 / RAR5: Rar!\x1A\x07
    if (head[0] == 0x52.toByte() && head[1] == 0x61.toByte() && head[2] == 0x72.toByte() &&
        head[3] == 0x21.toByte() && head[4] == 0x1A.toByte() && head[5] == 0x07.toByte()
    ) {
        return ComicFormat.CBR
    }
    // 7z: 37 7A BC AF 27 1C
    if (head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() && head[2] == 0xBC.toByte() &&
        head[3] == 0xAF.toByte() && head[4] == 0x27.toByte() && head[5] == 0x1C.toByte()
    ) {
        return ComicFormat.CB7
    }
    // PDF: %PDF-
    if (head[0] == 0x25.toByte() && head[1] == 0x50.toByte() && head[2] == 0x44.toByte() &&
        head[3] == 0x46.toByte() && head[4] == 0x2D.toByte()
    ) {
        return ComicFormat.PDF
    }
    // TAR: "ustar" at offset 257
    if (got >= 262 &&
        head[257] == 'u'.code.toByte() && head[258] == 's'.code.toByte() &&
        head[259] == 't'.code.toByte() && head[260] == 'a'.code.toByte() &&
        head[261] == 'r'.code.toByte()
    ) {
        return ComicFormat.CBT
    }
    return null
}

private const val MAX_IN_MEMORY_NATIVE_ARCHIVE_BYTES = 512L shl 20 // 512 MiB safety cap

private fun readSourceBytesBounded(source: RandomAccessByteSource): ByteArray? {
    val sz = source.size
    if (sz <= 0L || sz > MAX_IN_MEMORY_NATIVE_ARCHIVE_BYTES) return null
    val out = ByteArray(sz.toInt())
    var got = 0
    while (got < out.size) {
        val n = source.readAt(got.toLong(), out, got, out.size - got)
        if (n <= 0) return null
        got += n
    }
    return out
}

class FileHandleRandomAccessSource(private val handle: FileHandle) : RandomAccessByteSource {
    override val size: Long = handle.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0 || position < 0L || position >= size) return 0
        val n = handle.read(position, buffer, offset, length)
        return if (n < 0) 0 else n
    }

    override fun close() = handle.close()
}
