package com.melanoxy.noteelus.feature.capture.data

import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.core.notee.NoteeWebClipCrop
import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta
import com.melanoxy.noteelus.core.notee.NoteeWebClipMode
import com.melanoxy.noteelus.core.notee.extractDomainFromUrl
import com.melanoxy.noteelus.feature.capture.ui.RegionSelectionResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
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
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 8_000L
                socketTimeoutMillis = 15_000L
                requestTimeoutMillis = 20_000L
            }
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
        val (bytes, _) = fetchPublicBytes(
            initialUrl = url,
            maxBytes = 2L * 1024 * 1024,
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Noteelus/1.0",
        ) ?: error("URL bloquée ou inaccessible")
        bytes.decodeToString()
    }

    internal suspend fun downloadImageAttachment(url: String, stem: String): CaptureAttachmentInput? = runCatching {
        val (bytes, ct) = fetchPublicBytes(
            initialUrl = url,
            maxBytes = 15L * 1024 * 1024,
            userAgent = "Mozilla/5.0 Noteelus/1.0",
        ) ?: return@runCatching null
        if (bytes.isEmpty() || !WebUrlGuard.hasValidImageMagic(bytes)) return@runCatching null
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

    private suspend fun fetchPublicBytes(
        initialUrl: String,
        maxBytes: Long,
        userAgent: String,
    ): Pair<ByteArray, String>? {
        var currentUrl = WebUrlGuard.validatePublicHttpUrl(initialUrl) ?: return null
        repeat(5) {
            var nextLocation: String? = null
            var result: Pair<ByteArray, String>? = null
            httpClient.prepareGet(currentUrl) {
                header(HttpHeaders.UserAgent, userAgent)
            }.execute { response ->
                val status = response.status.value
                if (status in 300..399) {
                    val loc = response.headers[HttpHeaders.Location] ?: return@execute
                    nextLocation = runCatching { java.net.URI(currentUrl).resolve(loc).toString() }.getOrNull()
                } else if (response.status.isSuccess()) {
                    val channel = response.bodyAsChannel()
                    val bytes = channel.readRemaining(maxBytes + 1).readByteArray()
                    channel.cancel(null)
                    if (bytes.size.toLong() <= maxBytes) {
                        result = bytes to response.contentType()?.contentSubtype?.lowercase().orEmpty()
                    }
                }
            }
            if (result != null) return result
            val next = nextLocation ?: return null
            currentUrl = WebUrlGuard.validatePublicHttpUrl(next) ?: return null
        }
        return null
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) trimmed
        else "https://$trimmed"
    }
}
