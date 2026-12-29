package com.melanoxy.noteelus.feature.capture.data.clipboard

import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.feature.capture.data.copyPngToSystemClipboard
import com.melanoxy.noteelus.data.keychain.AutoTypePasteResult
import com.melanoxy.noteelus.data.keychain.DesktopAutoType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.awt.image.SinglePixelPackedSampleModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO

enum class ClipboardPasteResult {
    Pasted,
    CopiedNeedsAccessibility,
    CopiedOnly,
    Failed,
}

class ClipboardHistoryMonitor(
    private val platform: DesktopCapturePlatform,
    private val store: ClipboardHistoryStore,
    private val settings: DesktopCaptureSettings,
    private val noteWriter: CaptureNoteWriter,
    private val scope: CoroutineScope,
    private val shouldSkipNoteelusCopy: () -> Boolean = { false },
    private val readClipboardContents: () -> Transferable? = {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()
    },
) {
    private var pollJob: Job? = null
    private val stateLock = Any()
    private val ignoreNextChangeFlag = AtomicBoolean(false)

    @Volatile
    private var lastSeq: Long = Long.MIN_VALUE
    @Volatile
    private var lastHashSeen: String? = null
    @Volatile
    private var lastRawImageKey: String? = null
    @Volatile
    private var lastSkippedContentKey: String? = null
    @Volatile
    private var lastLinkedHash: String? = null

    fun start() {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        if (pollJob?.isActive == true) return
        pollJob = scope.launch(Dispatchers.IO) {
            synchronized(stateLock) {
                lastSeq = if (platform.hasClipboardSequenceNumber) {
                    runCatching { platform.getClipboardSequenceNumber() }.getOrDefault(0L)
                } else {
                    Long.MIN_VALUE
                }
            }
            while (isActive) {
                delay(500L)
                if (!settings.clipboardEnabled || settings.clipboardPaused) {
                    if (platform.hasClipboardSequenceNumber) {
                        synchronized(stateLock) {
                            lastSeq = runCatching { platform.getClipboardSequenceNumber() }.getOrDefault(lastSeq)
                        }
                    }
                    continue
                }
                runCatching { pollOnce() }
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }

    fun ignoreNextChange() {
        synchronized(stateLock) {
            ignoreNextChangeFlag.set(true)
        }
    }

    internal fun runInternalClipboardWrite(expectedHash: String?, write: () -> Boolean): Boolean {
        return synchronized(stateLock) {
            if (!platform.hasClipboardSequenceNumber) {
                ignoreNextChangeFlag.set(true)
                val ok = runCatching(write).getOrDefault(false)
                if (!ok) {
                    ignoreNextChangeFlag.set(false)
                    return@synchronized false
                }
                if (expectedHash != null) {
                    lastHashSeen = expectedHash
                    lastRawImageKey = null
                    lastSkippedContentKey = null
                    ignoreNextChangeFlag.set(false)
                } else if (syncSeenClipboardBaseline()) {
                    ignoreNextChangeFlag.set(false)
                }
                return@synchronized true
            }
            val seqBefore = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
            ignoreNextChangeFlag.set(true)
            val ok = runCatching(write).getOrDefault(false)
            val seqAfter = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
            val seqConfirm = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
            if (!ok) {
                if (seqAfter == null || seqBefore == null || seqAfter == seqBefore || seqAfter != seqConfirm) {
                    ignoreNextChangeFlag.set(false)
                }
                return@synchronized false
            }
            if (expectedHash != null) {
                lastHashSeen = expectedHash
                lastRawImageKey = null
                lastSkippedContentKey = null
            } else {
                lastHashSeen = null
                lastRawImageKey = null
                lastSkippedContentKey = null
            }
            if (seqAfter != null && seqConfirm != null && seqAfter == seqConfirm) {
                if (seqBefore != null && seqAfter != seqBefore) {
                    lastSeq = seqAfter
                    ignoreNextChangeFlag.set(false)
                } else if (expectedHash != null) {
                    // Hash deduplication already guards this write; don't risk swallowing a different copy.
                    ignoreNextChangeFlag.set(false)
                }
            } else if (expectedHash != null) {
                ignoreNextChangeFlag.set(false)
            }
            true
        }
    }

    fun restoreToClipboard(
        entry: ClipboardEntry,
        plainTextOnly: Boolean = false,
        pasteImmediately: Boolean = false,
    ): Boolean {
        val toolkit = Toolkit.getDefaultToolkit()
        val clipboard = toolkit.systemClipboard
        val restored = when (entry.kind) {
            ClipboardItemKind.TEXT, ClipboardItemKind.URL -> {
                val txt = entry.text.orEmpty()
                val hash = if (txt.isNotEmpty()) "txt:${txt.hashCode()}:${txt.length}" else null
                runInternalClipboardWrite(expectedHash = hash) {
                    runCatching { clipboard.setContents(StringSelection(txt), null) }.isSuccess
                }
            }
            ClipboardItemKind.IMAGE -> {
                if (plainTextOnly) {
                    val txt = entry.previewTitle
                    val hash = if (txt.isNotEmpty()) "txt:${txt.hashCode()}:${txt.length}" else null
                    runInternalClipboardWrite(expectedHash = hash) {
                        runCatching { clipboard.setContents(StringSelection(txt), null) }.isSuccess
                    }
                } else {
                    val imgFile = store.imageFileOf(entry) ?: return false
                    val pngBytes = runCatching { imgFile.readBytes() }.getOrNull() ?: return false
                    runInternalClipboardWrite(expectedHash = null) {
                        copyPngToSystemClipboard(platform, pngBytes)
                    }
                }
            }
            ClipboardItemKind.FILES -> {
                if (plainTextOnly) {
                    val txt = entry.filePaths.joinToString("\n")
                    val hash = if (txt.isNotEmpty()) "txt:${txt.hashCode()}:${txt.length}" else null
                    runInternalClipboardWrite(expectedHash = hash) {
                        runCatching { clipboard.setContents(StringSelection(txt), null) }.isSuccess
                    }
                } else {
                    val files = entry.filePaths.map(::File).filter { it.exists() }
                    if (files.isEmpty()) return false
                    val hash = "files:" + files.joinToString("\n") { it.absolutePath }
                    runInternalClipboardWrite(expectedHash = hash) {
                        runCatching { clipboard.setContents(FileListSelection(files), null) }.isSuccess
                    }
                }
            }
        }
        if (restored && pasteImmediately) {
            DesktopAutoType.pasteIntoPreviousTarget()
        }
        return restored
    }

    fun restoreAndPasteAtCursor(
        entry: ClipboardEntry,
        plainTextOnly: Boolean = false,
        pasteAction: () -> AutoTypePasteResult = DesktopAutoType::pasteIntoPreviousTargetDetailed,
    ): ClipboardPasteResult {
        val restored = restoreToClipboard(entry, plainTextOnly, pasteImmediately = false)
        if (!restored) return ClipboardPasteResult.Failed
        return when (pasteAction()) {
            AutoTypePasteResult.Pasted -> ClipboardPasteResult.Pasted
            AutoTypePasteResult.NeedsMacAccessibility -> ClipboardPasteResult.CopiedNeedsAccessibility
            AutoTypePasteResult.Failed -> ClipboardPasteResult.CopiedOnly
        }
    }

    fun recordFromCaptureImage(pngBytes: ByteArray, width: Int, height: Int) {
        if (!settings.clipboardEnabled || settings.clipboardPaused || pngBytes.isEmpty()) return
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val recorded = synchronized(stateLock) {
            lastHashSeen = "img:${pngBytes.contentHashCode()}:${w}x${h}"
            lastRawImageKey = if (!platform.hasClipboardSequenceNumber) {
                runCatching { ImageIO.read(pngBytes.inputStream())?.let(::rawImageFingerprint) }.getOrNull()
            } else {
                null
            }
            lastSkippedContentKey = null
            store.recordImage(
                pngBytes = pngBytes,
                width = w,
                height = h,
                sourceApp = "Noteelus",
                sourceBundleId = "com.melanoxy.noteelus",
            )
        } ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, pngBytes) }
        }
    }

    fun recordFromCaptureText(text: String) {
        if (!settings.clipboardEnabled || settings.clipboardPaused || text.isEmpty()) return
        val recorded = synchronized(stateLock) {
            lastHashSeen = "txt:${text.hashCode()}:${text.length}"
            lastRawImageKey = null
            lastSkippedContentKey = null
            store.recordText(
                rawText = text,
                sourceApp = "Noteelus",
                sourceBundleId = "com.melanoxy.noteelus",
            )
        } ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, null) }
        }
    }

    fun recordFromCaptureFiles(paths: List<String>) {
        if (!settings.clipboardEnabled || settings.clipboardPaused || paths.isEmpty()) return
        val recorded = synchronized(stateLock) {
            lastHashSeen = "files:" + paths.joinToString("\n")
            lastRawImageKey = null
            lastSkippedContentKey = null
            store.recordFiles(
                paths = paths,
                sourceApp = "Noteelus",
                sourceBundleId = "com.melanoxy.noteelus",
            )
        } ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, null) }
        }
    }

    internal suspend fun pollOnce() {
        val outcome = synchronized(stateLock) {
            if (platform.hasClipboardSequenceNumber) {
                val seq = platform.getClipboardSequenceNumber()
                if (seq == lastSeq) return@synchronized null
                lastSeq = seq
            }

            if (ignoreNextChangeFlag.compareAndSet(true, false)) {
                if (!platform.hasClipboardSequenceNumber) {
                    syncSeenClipboardBaseline()
                }
                return@synchronized null
            }
            if (platform.isClipboardConcealed()) return@synchronized null

            val contents = readClipboardContents() ?: return@synchronized null
            val payload = extractClipboardPayload(contents) ?: return@synchronized null
            val cheapKey = when (payload) {
                is ClipboardPayload.Files -> payload.key
                is ClipboardPayload.ImagePayload -> payload.rawKey
                is ClipboardPayload.Text -> payload.key
            }
            val alreadySeen = when (payload) {
                is ClipboardPayload.ImagePayload -> payload.rawKey == lastRawImageKey
                is ClipboardPayload.Files -> payload.key == lastHashSeen
                is ClipboardPayload.Text -> payload.key == lastHashSeen
            }
            if (alreadySeen || (!platform.hasClipboardSequenceNumber && cheapKey == lastSkippedContentKey)) {
                return@synchronized null
            }

            val appInfo = platform.getFrontmostAppInfo()
            val excluded = appInfo != null && isAppExcluded(appInfo.name, appInfo.identifier)
            val noteelusSkipped = appInfo != null &&
                shouldSkipNoteelusCopy() &&
                (appInfo.name.contains("noteelus", ignoreCase = true) || appInfo.identifier.contains("noteelus", ignoreCase = true))
            if (excluded || noteelusSkipped) {
                if (!platform.hasClipboardSequenceNumber) {
                    if (payload is ClipboardPayload.ImagePayload) {
                        lastSkippedContentKey = payload.rawKey
                        lastRawImageKey = payload.rawKey
                        lastHashSeen = null
                    } else {
                        lastSkippedContentKey = cheapKey
                        lastHashSeen = null
                        lastRawImageKey = null
                    }
                }
                return@synchronized null
            }

            lastSkippedContentKey = null

            var recorded: ClipboardEntry? = null
            var imagePngBytesForLink: ByteArray? = null

            when (payload) {
                is ClipboardPayload.Files -> {
                    lastHashSeen = payload.key
                    lastRawImageKey = null
                    recorded = store.recordFiles(payload.paths, appInfo?.name, appInfo?.identifier)
                }
                is ClipboardPayload.ImagePayload -> {
                    lastRawImageKey = payload.rawKey
                    val out = ByteArrayOutputStream()
                    if (ImageIO.write(payload.buffered, "png", out)) {
                        val png = out.toByteArray()
                        val hash = "img:${png.contentHashCode()}:${payload.buffered.width}x${payload.buffered.height}"
                        if (hash != lastHashSeen) {
                            lastHashSeen = hash
                            imagePngBytesForLink = png
                            recorded = store.recordImage(png, payload.buffered.width, payload.buffered.height, appInfo?.name, appInfo?.identifier)
                        }
                    }
                }
                is ClipboardPayload.Text -> {
                    lastHashSeen = payload.key
                    lastRawImageKey = null
                    recorded = store.recordText(payload.text, appInfo?.name, appInfo?.identifier)
                }
            }

            recorded?.let { it to imagePngBytesForLink }
        }

        if (outcome != null) {
            appendToLinkedNoteIfEnabled(outcome.first, outcome.second)
        }
    }

    private fun syncSeenClipboardBaseline(): Boolean {
        return when (val payload = readClipboardContents()?.let(::extractClipboardPayload)) {
            is ClipboardPayload.ImagePayload -> {
                lastRawImageKey = payload.rawKey
                lastHashSeen = null
                lastSkippedContentKey = null
                true
            }
            is ClipboardPayload.Files -> {
                lastHashSeen = payload.key
                lastRawImageKey = null
                lastSkippedContentKey = null
                true
            }
            is ClipboardPayload.Text -> {
                lastHashSeen = payload.key
                lastRawImageKey = null
                lastSkippedContentKey = null
                true
            }
            null -> {
                lastHashSeen = null
                lastRawImageKey = null
                lastSkippedContentKey = null
                false
            }
        }
    }

    private fun extractClipboardPayload(contents: Transferable): ClipboardPayload? {
        if (runCatching { contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor) }.getOrDefault(false)) {
            @Suppress("UNCHECKED_CAST")
            val files = runCatching { contents.getTransferData(DataFlavor.javaFileListFlavor) as? List<File> }.getOrNull()
            val paths = files.orEmpty().map { it.absolutePath }
            return if (paths.isNotEmpty()) {
                ClipboardPayload.Files(paths = paths, key = "files:" + paths.joinToString("\n"))
            } else {
                null
            }
        }
        if (runCatching { contents.isDataFlavorSupported(DataFlavor.imageFlavor) }.getOrDefault(false)) {
            val img = runCatching { contents.getTransferData(DataFlavor.imageFlavor) as? Image }.getOrNull() ?: return null
            val buffered = toBufferedImage(img)
            return ClipboardPayload.ImagePayload(buffered = buffered, rawKey = rawImageFingerprint(buffered))
        }
        if (runCatching { contents.isDataFlavorSupported(DataFlavor.stringFlavor) }.getOrDefault(false)) {
            val text = runCatching { contents.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull()
            return if (!text.isNullOrEmpty()) {
                ClipboardPayload.Text(text = text, key = "txt:${text.hashCode()}:${text.length}")
            } else {
                null
            }
        }
        return null
    }

    internal fun rawImageFingerprint(img: BufferedImage): String {
        val w = img.width
        val h = img.height
        var hash = -3750763034362895579L
        val prime = 1099511628211L
        fun mixInt(v: Int) {
            hash = (hash xor (v and 0xff).toLong()) * prime
            hash = (hash xor ((v ushr 8) and 0xff).toLong()) * prime
            hash = (hash xor ((v ushr 16) and 0xff).toLong()) * prime
            hash = (hash xor ((v ushr 24) and 0xff).toLong()) * prime
        }
        mixInt(w)
        mixInt(h)
        val db = img.raster.dataBuffer
        val sppsm = img.sampleModel as? SinglePixelPackedSampleModel
        val isDirectIntFastPath =
            (img.type == BufferedImage.TYPE_INT_ARGB ||
                img.type == BufferedImage.TYPE_INT_RGB ||
                img.type == BufferedImage.TYPE_INT_ARGB_PRE) &&
                db is DataBufferInt &&
                sppsm != null &&
                sppsm.scanlineStride == w &&
                db.offset == 0 &&
                db.data.size == w * h
        if (isDirectIntFastPath) {
            val data = db.data
            if (img.type == BufferedImage.TYPE_INT_RGB) {
                for (px in data) {
                    mixInt(px or -0x1000000)
                }
            } else {
                for (px in data) {
                    mixInt(px)
                }
            }
        } else {
            val row = IntArray(w)
            for (y in 0 until h) {
                img.getRGB(0, y, w, 1, row, 0, w)
                for (px in row) {
                    mixInt(px)
                }
            }
        }
        return "rawimg:${w}x${h}:${java.lang.Long.toUnsignedString(hash, 16)}"
    }

    private sealed class ClipboardPayload {
        data class Files(val paths: List<String>, val key: String) : ClipboardPayload()
        data class ImagePayload(val buffered: BufferedImage, val rawKey: String) : ClipboardPayload()
        data class Text(val text: String, val key: String) : ClipboardPayload()
    }

    private suspend fun appendToLinkedNoteIfEnabled(
        recorded: ClipboardEntry,
        imagePngBytesForLink: ByteArray?,
    ) {
        if (!settings.linkedNoteEnabled) return
        val targetNoteId = settings.linkedNoteId ?: return
        if (recorded.contentHash == lastLinkedHash) return
        lastLinkedHash = recorded.contentHash
        val linkedText = when (recorded.kind) {
            ClipboardItemKind.TEXT, ClipboardItemKind.URL -> recorded.text
            ClipboardItemKind.FILES -> recorded.filePaths.joinToString("\n")
            ClipboardItemKind.IMAGE -> if (settings.linkedNoteIncludeImages) null else return
        }
        noteWriter.appendClipboardJournalEntry(
            noteId = targetNoteId,
            text = linkedText,
            sourceApp = recorded.sourceApp,
            imageBytes = if (recorded.kind == ClipboardItemKind.IMAGE && settings.linkedNoteIncludeImages) imagePngBytesForLink else null,
            imageFileName = recorded.imageFileName,
            newestFirst = settings.linkedNoteNewestFirst,
            includeSourceApp = settings.linkedNoteIncludeSourceApp,
            includeImages = settings.linkedNoteIncludeImages,
        )
    }

    private fun isAppExcluded(name: String, identifier: String): Boolean {
        val raw = settings.clipboardExcludedApps.trim()
        if (raw.isEmpty()) return false
        val tokens = raw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val nameL = name.lowercase()
        val idL = identifier.lowercase()
        return tokens.any { tok -> tok in nameL || tok in idL }
    }

    private fun toBufferedImage(img: Image): BufferedImage {
        if (img is BufferedImage) return img
        val w = img.getWidth(null).coerceAtLeast(1)
        val h = img.getHeight(null).coerceAtLeast(1)
        val b = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = b.createGraphics()
        g.drawImage(img, 0, 0, null)
        g.dispose()
        return b
    }

    private class FileListSelection(private val files: List<File>) : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.javaFileListFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.javaFileListFlavor
        override fun getTransferData(flavor: DataFlavor): Any =
            if (flavor == DataFlavor.javaFileListFlavor) files else throw UnsupportedFlavorException(flavor)
    }
}
