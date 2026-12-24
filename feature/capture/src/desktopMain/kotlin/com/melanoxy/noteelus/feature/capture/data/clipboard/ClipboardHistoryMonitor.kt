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
) {
    private var pollJob: Job? = null
    private val ignoreNextChangeFlag = AtomicBoolean(false)

    @Volatile
    private var lastSeq: Long = Long.MIN_VALUE
    @Volatile
    private var lastHashSeen: String? = null
    @Volatile
    private var lastLinkedHash: String? = null

    fun start() {
        if (GraphicsEnvironment.isHeadless() || System.getProperty("noteelus.keystore") == "memory") return
        if (pollJob?.isActive == true) return
        pollJob = scope.launch(Dispatchers.IO) {
            lastSeq = runCatching { platform.getClipboardSequenceNumber() }.getOrDefault(0L)
            while (isActive) {
                delay(500L)
                if (!settings.clipboardEnabled || settings.clipboardPaused) {
                    lastSeq = runCatching { platform.getClipboardSequenceNumber() }.getOrDefault(lastSeq)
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
        ignoreNextChangeFlag.set(true)
    }

    internal fun runInternalClipboardWrite(expectedHash: String?, write: () -> Boolean): Boolean {
        val seqBefore = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
        ignoreNextChangeFlag.set(true)
        val ok = runCatching(write).getOrDefault(false)
        val seqAfter = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
        val seqConfirm = runCatching { platform.getClipboardSequenceNumber() }.getOrNull()
        if (!ok) {
            if (seqAfter == null || seqBefore == null || seqAfter == seqBefore || seqAfter != seqConfirm) {
                ignoreNextChangeFlag.set(false)
            }
            return false
        }
        if (expectedHash != null) {
            lastHashSeen = expectedHash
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
        return true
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
        lastHashSeen = "img:${pngBytes.contentHashCode()}:${w}x${h}"
        val recorded = store.recordImage(
            pngBytes = pngBytes,
            width = w,
            height = h,
            sourceApp = "Noteelus",
            sourceBundleId = "com.melanoxy.noteelus",
        ) ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, pngBytes) }
        }
    }

    fun recordFromCaptureText(text: String) {
        if (!settings.clipboardEnabled || settings.clipboardPaused || text.isEmpty()) return
        lastHashSeen = "txt:${text.hashCode()}:${text.length}"
        val recorded = store.recordText(
            rawText = text,
            sourceApp = "Noteelus",
            sourceBundleId = "com.melanoxy.noteelus",
        ) ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, null) }
        }
    }

    fun recordFromCaptureFiles(paths: List<String>) {
        if (!settings.clipboardEnabled || settings.clipboardPaused || paths.isEmpty()) return
        lastHashSeen = "files:" + paths.joinToString("\n")
        val recorded = store.recordFiles(
            paths = paths,
            sourceApp = "Noteelus",
            sourceBundleId = "com.melanoxy.noteelus",
        ) ?: return
        if (settings.linkedNoteEnabled) {
            scope.launch(Dispatchers.IO) { appendToLinkedNoteIfEnabled(recorded, null) }
        }
    }

    internal suspend fun pollOnce() {
        val seq = platform.getClipboardSequenceNumber()
        if (seq == lastSeq) return
        lastSeq = seq

        if (ignoreNextChangeFlag.compareAndSet(true, false)) {
            return
        }
        if (platform.isClipboardConcealed()) return

        val appInfo = platform.getFrontmostAppInfo()
        if (appInfo != null && isAppExcluded(appInfo.name, appInfo.identifier)) return
        if (appInfo != null &&
            shouldSkipNoteelusCopy() &&
            (appInfo.name.contains("noteelus", ignoreCase = true) || appInfo.identifier?.contains("noteelus", ignoreCase = true) == true)
        ) return

        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val contents = runCatching { clipboard.getContents(null) }.getOrNull() ?: return

        var recorded: ClipboardEntry? = null
        var imagePngBytesForLink: ByteArray? = null

        if (contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            @Suppress("UNCHECKED_CAST")
            val files = runCatching { contents.getTransferData(DataFlavor.javaFileListFlavor) as? List<File> }.getOrNull()
            val paths = files.orEmpty().map { it.absolutePath }
            if (paths.isNotEmpty()) {
                val hash = "files:" + paths.joinToString("\n")
                if (hash != lastHashSeen) {
                    lastHashSeen = hash
                    recorded = store.recordFiles(paths, appInfo?.name, appInfo?.identifier)
                }
            }
        } else if (contents.isDataFlavorSupported(DataFlavor.imageFlavor)) {
            val img = runCatching { contents.getTransferData(DataFlavor.imageFlavor) as? Image }.getOrNull()
            if (img != null) {
                val buffered = toBufferedImage(img)
                val out = ByteArrayOutputStream()
                if (ImageIO.write(buffered, "png", out)) {
                    val png = out.toByteArray()
                    val hash = "img:${png.contentHashCode()}:${buffered.width}x${buffered.height}"
                    if (hash != lastHashSeen) {
                        lastHashSeen = hash
                        imagePngBytesForLink = png
                        recorded = store.recordImage(png, buffered.width, buffered.height, appInfo?.name, appInfo?.identifier)
                    }
                }
            }
        } else if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
            val text = runCatching { contents.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull()
            if (!text.isNullOrEmpty()) {
                val hash = "txt:${text.hashCode()}:${text.length}"
                if (hash != lastHashSeen) {
                    lastHashSeen = hash
                    recorded = store.recordText(text, appInfo?.name, appInfo?.identifier)
                }
            }
        }

        if (recorded != null) {
            appendToLinkedNoteIfEnabled(recorded, imagePngBytesForLink)
        }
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
