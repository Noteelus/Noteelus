package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.asComposeImageBitmap
import com.melanoxy.noteelus.core.platform.EditedImageResult
import com.melanoxy.noteelus.core.platform.EmailComposeResult
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.EmailDraft
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.core.platform.ImagePreviewData
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.buildEmlDraft
import com.melanoxy.noteelus.core.platform.jsCreateBlobUrl
import com.melanoxy.noteelus.core.platform.jsRevokeBlobUrl
import com.melanoxy.noteelus.core.platform.mimeTypeForFileName
import com.melanoxy.noteelus.core.platform.sanitizeEmailFileName
import com.melanoxy.noteelus.core.platform.toJsUint8Array
import com.melanoxy.noteelus.core.platform.webInMemoryFileSystem
import com.melanoxy.noteelus.data.agenda.AgendaReminderBatch
import com.melanoxy.noteelus.data.agenda.AgendaReminderNotifier
import com.melanoxy.noteelus.core.filekit.core.triggerBrowserDownload
import io.ktor.http.encodeURLQueryComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js
import kotlin.math.roundToInt

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsOpenUrlInNewTab(url: String): Boolean = js(
    "(function() { try { var w = window.open(url, '_blank', 'noopener,noreferrer'); return !!w; } catch (e) { return false; } })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsOpenMailto(url: String): Unit = js(
    "(function() { try { window.location.href = url; } catch (e) {} })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsScheduleRevokeUrl(url: String, delayMs: Int): Unit = js(
    "(function() { setTimeout(function() { try { URL.revokeObjectURL(url); } catch (e) {} }, delayMs); })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsShowWebNotification(title: String, body: String): Unit = js(
    """
    (function() {
        try {
            if (typeof Notification === 'undefined') return;
            if (Notification.permission === 'granted') {
                new Notification(title, { body: body });
            } else if (Notification.permission === 'default') {
                Notification.requestPermission().then(function(p) {
                    if (p === 'granted') new Notification(title, { body: body });
                }).catch(function(){});
            }
        } catch (e) {}
    })()
    """
)

private val BROWSER_VIEWABLE_EXTENSIONS = setOf(
    "pdf", "png", "jpg", "jpeg", "gif", "webp", "txt", "md", "json", "csv",
    "mp3", "wav", "m4a", "ogg", "mp4", "webm",
)

class WebFileOpener : FileOpener {
    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun open(path: String) {
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath())
            ?: throw IllegalStateException("File not found in browser memory")
        val fileName = path.substringAfterLast('/')
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in BROWSER_VIEWABLE_EXTENSIONS) {
            val blobUrl = jsCreateBlobUrl(bytes.toJsUint8Array(), mimeTypeForFileName(fileName))
            val opened = jsOpenUrlInNewTab(blobUrl)
            if (opened) {
                jsScheduleRevokeUrl(blobUrl, 60_000)
                return
            }
            jsRevokeBlobUrl(blobUrl)
        }
        triggerBrowserDownload(fileName, bytes)
    }
}

class WebEmailComposer : EmailComposer {
    override suspend fun compose(draft: EmailDraft): EmailComposeResult {
        return try {
            if (draft.attachments.isNotEmpty() || !draft.htmlBody.isNullOrBlank()) {
                val eml = buildEmlDraft(draft)
                val safeName = sanitizeEmailFileName(draft.subject.ifBlank { "note" })
                triggerBrowserDownload("$safeName.eml", eml)
                EmailComposeResult.Opened
            } else {
                val subj = draft.subject.encodeURLQueryComponent()
                val body = draft.plainBody.orEmpty().encodeURLQueryComponent()
                jsOpenMailto("mailto:?subject=$subj&body=$body")
                EmailComposeResult.Opened
            }
        } catch (t: Throwable) {
            EmailComposeResult.Failed(t)
        }
    }
}

class WebAgendaReminderNotifier : AgendaReminderNotifier {
    override suspend fun notify(batch: AgendaReminderBatch, title: String, body: String) {
        jsShowWebNotification(title, body)
    }
}

class WebMediaEditorEngine : MediaEditorEngine {
    override val supportsVideoExport: Boolean = false

    override suspend fun probeImageSize(bytes: ByteArray): Pair<Int, Int>? = withContext(Dispatchers.Default) {
        runCatching {
            val img = Image.makeFromEncoded(bytes)
            try {
                img.width to img.height
            } finally {
                img.close()
            }
        }.getOrNull()
    }

    override suspend fun decodeImagePreview(bytes: ByteArray, maxDimensionPx: Int): ImagePreviewData? =
        withContext(Dispatchers.Default) {
            runCatching {
                val img = Image.makeFromEncoded(bytes)
                try {
                    val w = img.width
                    val h = img.height
                    if (w <= 0 || h <= 0) return@runCatching null
                    val scale = if (maxOf(w, h) > maxDimensionPx) maxDimensionPx.toFloat() / maxOf(w, h) else 1f
                    val tw = (w * scale).roundToInt().coerceAtLeast(1)
                    val th = (h * scale).roundToInt().coerceAtLeast(1)
                    val surface = Surface.makeRasterN32Premul(tw, th)
                    try {
                        surface.canvas.drawImageRect(
                            img,
                            Rect.makeWH(w.toFloat(), h.toFloat()),
                            Rect.makeWH(tw.toFloat(), th.toFloat()),
                            SamplingMode.LINEAR,
                            null,
                            true,
                        )
                        val snap = surface.makeImageSnapshot()
                        try {
                            val bmp = Bitmap.makeFromImage(snap).asComposeImageBitmap()
                            ImagePreviewData(bitmap = bmp, sourceWidth = w, sourceHeight = h)
                        } finally {
                            snap.close()
                        }
                    } finally {
                        surface.close()
                    }
                } finally {
                    img.close()
                }
            }.getOrNull()
        }

    override suspend fun applyImageEdit(
        bytes: ByteArray,
        originalName: String,
        spec: ImageEditSpec,
    ): EditedImageResult = throw UnsupportedOperationException("Image export editing is desktop/mobile only")

    override suspend fun exportVideoSegments(
        sourcePath: String,
        keptRanges: List<LongRange>,
        outputPath: String,
        selectedAudioTrackIndex: Int?,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Video export is not supported on Web"))
}
