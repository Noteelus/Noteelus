package com.melanoxy.noteelus.data.capture

import com.melanoxy.noteelus.data.services.isWebUrl
import com.melanoxy.noteelus.notee.NoteeWebClipCrop
import com.melanoxy.noteelus.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.notee.NoteeWebClipMode
import com.melanoxy.noteelus.notee.extractDomainFromUrl
import com.melanoxy.noteelus.ui.capture.RegionSelectionResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.time.Instant

data class DetectedWebContext(
    val url: String,
    val title: String,
)

class DesktopWebClipService(
    private val platform: DesktopCapturePlatform,
    private val noteWriter: CaptureNoteWriter,
) {
    private val httpClient: HttpClient by lazy {
        HttpClient(Java) {
            followRedirects = true
        }
    }

    fun detectInitialWebContext(): DetectedWebContext {
        platform.getActiveBrowserTab()?.let { tab ->
            return DetectedWebContext(tab.url, tab.title)
        }
        val clipUrl = runCatching {
            val cb = Toolkit.getDefaultToolkit().systemClipboard
            if (cb.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                (cb.getData(DataFlavor.stringFlavor) as? String)?.trim()?.takeIf(::isWebUrl)
            } else null
        }.getOrNull()
        return DetectedWebContext(
            url = clipUrl.orEmpty(),
            title = clipUrl?.let(::extractDomainFromUrl).orEmpty(),
        )
    }

    suspend fun clipArticleOrBookmark(
        url: String,
        customTitle: String,
        mode: NoteeWebClipMode,
        destination: CaptureDestination,
    ): CaptureWriteResult = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeUrl(url)
        if (!isWebUrl(cleanUrl)) {
            return@withContext CaptureWriteResult.Error("URL invalide")
        }
        val html = fetchText(cleanUrl).getOrElse { err ->
            return@withContext CaptureWriteResult.Error(err.message ?: "Téléchargement de la page impossible")
        }
        val extracted = WebClipArticleExtractor.extract(html, cleanUrl)
        val finalTitle = customTitle.trim().ifEmpty { extracted.title }
        val nowIso = Instant.now().toString()

        val heroAtt = extracted.heroImageUrl?.let { imgUrl ->
            downloadImageAttachment(imgUrl, stem = "webclip-cover")
        }

        val extraImages = if (mode == NoteeWebClipMode.ARTICLE) {
            extracted.imageUrls
                .filter { it != extracted.heroImageUrl }
                .take(12)
                .mapIndexedNotNull { idx, imgUrl ->
                    downloadImageAttachment(imgUrl, stem = "webclip-img-$idx")?.let { imgUrl to it }
                }
        } else emptyList()

        val meta = NoteeWebClipMeta(
            title = finalTitle,
            url = cleanUrl,
            mode = mode,
            updatedIso = nowIso,
            domain = extracted.domain,
            excerpt = extracted.excerpt,
            faviconUrl = extracted.faviconUrl,
        )
        noteWriter.writeWebClip(
            destination = destination,
            meta = meta,
            imageAttachment = heroAtt,
            articleMarkdown = if (mode == NoteeWebClipMode.ARTICLE) extracted.markdownBody else null,
            extraImageAttachments = extraImages,
        )
    }

    suspend fun clipEaselRegion(
        url: String,
        customTitle: String,
        region: RegionSelectionResult,
        destination: CaptureDestination,
        preCapturedPngBytes: ByteArray? = null,
    ): CaptureWriteResult = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeUrl(url)
        val pngBytes = if (preCapturedPngBytes != null && preCapturedPngBytes.isNotEmpty()) {
            preCapturedPngBytes
        } else {
            val tmp = File.createTempFile("noteelus-easel-", ".png")
            try {
                val cap = platform.captureRectToPng(
                    x = region.x,
                    y = region.y,
                    w = region.width,
                    h = region.height,
                    windowId = region.windowId,
                    outPngPath = tmp.absolutePath,
                )
                if (cap.isFailure) {
                    return@withContext CaptureWriteResult.Error(cap.exceptionOrNull()?.message ?: "Capture visuelle impossible")
                }
                tmp.readBytes()
            } finally {
                runCatching { tmp.delete() }
            }
        }
        val db = region.displayBounds
        val cropL = ((region.x - db.x) / db.width.coerceAtLeast(1)).toFloat().coerceIn(0f, 0.95f)
        val cropT = ((region.y - db.y) / db.height.coerceAtLeast(1)).toFloat().coerceIn(0f, 0.95f)
        val cropW = (region.width / db.width.coerceAtLeast(1)).toFloat().coerceIn(0.05f, 1f - cropL)
        val cropH = (region.height / db.height.coerceAtLeast(1)).toFloat().coerceIn(0.05f, 1f - cropT)

        val finalTitle = customTitle.trim().ifEmpty { extractDomainFromUrl(cleanUrl) ?: "Carte web" }
        val meta = NoteeWebClipMeta(
            title = finalTitle,
            url = cleanUrl,
            mode = NoteeWebClipMode.EASEL,
            crop = NoteeWebClipCrop(cropL, cropT, cropW, cropH),
            viewportWidth = db.width.coerceIn(320, 4096),
            viewportHeight = db.height.coerceIn(240, 4096),
            scrollY = 0,
            updatedIso = Instant.now().toString(),
            domain = extractDomainFromUrl(cleanUrl),
        )
        noteWriter.writeWebClip(
            destination = destination,
            meta = meta,
            imageAttachment = CaptureAttachmentInput(
                fileName = "webclip-easel-${System.currentTimeMillis()}.png",
                extension = "png",
                bytes = pngBytes,
                caption = finalTitle,
            ),
        )
    }

    internal suspend fun fetchText(url: String): Result<String> = runCatching {
        val response = httpClient.get(url) {
            header(HttpHeaders.UserAgent, "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Noteelus/1.0")
        }
        response.bodyAsText()
    }

    internal suspend fun downloadImageAttachment(url: String, stem: String): CaptureAttachmentInput? = runCatching {
        val response = httpClient.get(url) {
            header(HttpHeaders.UserAgent, "Mozilla/5.0 Noteelus/1.0")
        }
        val bytes = response.readRawBytes()
        if (bytes.isEmpty() || bytes.size > 15 * 1024 * 1024) return@runCatching null
        val ct = response.contentType()?.contentSubtype?.lowercase().orEmpty()
        val ext = when {
            "png" in ct -> "png"
            "webp" in ct -> "webp"
            "gif" in ct -> "gif"
            "jpeg" in ct || "jpg" in ct -> "jpg"
            else -> url.substringAfterLast('.', "").substringBefore('?').lowercase()
                .takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif") } ?: "png"
        }
        CaptureAttachmentInput(
            fileName = "$stem-${System.currentTimeMillis()}.$ext",
            extension = ext,
            bytes = bytes,
        )
    }.getOrNull()

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) trimmed
        else "https://$trimmed"
    }
}
