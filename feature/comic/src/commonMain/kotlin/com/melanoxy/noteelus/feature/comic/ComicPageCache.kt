package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicPageImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MAX_FULL_PAGES_CACHED = 10
private const val MAX_THUMBS_CACHED = 72
private const val THUMBNAIL_MAX_WIDTH_PX = 200
private const val FULL_PAGE_DEFAULT_MAX_WIDTH_PX = 2_400

/**
 * Bounded LRU bitmap cache + priority background prefetcher for [ComicBookSession].
 * Keeps full-resolution bitmaps strictly bounded so huge 200-page comic archives never blow RAM,
 * while making page turns instantaneous by preloading adjacent spreads in the background.
 */
class ComicPageCache(
    private val session: ComicBookSession,
    private val scope: CoroutineScope,
    private val onDimensionsKnown: (pageIndex: Int, dims: Pair<Int, Int>) -> Unit = { _, _ -> },
) {
    private val mutex = Mutex()
    private val fullCache = LinkedHashMap<Int, ComicPageImage>(16, 0.75f)
    private val thumbCache = LinkedHashMap<Int, ComicPageImage>(64, 0.75f)
    private val inFlightFull = mutableMapOf<Int, Deferred<ComicPageImage?>>()
    private val inFlightThumb = mutableMapOf<Int, Deferred<ComicPageImage?>>()
    private var prefetchJob: Job? = null

    suspend fun getFullPage(pageIndex: Int, maxWidthPx: Int = FULL_PAGE_DEFAULT_MAX_WIDTH_PX): ComicPageImage? {
        if (pageIndex !in 0 until session.pageCount) return null
        val existing = mutex.withLock {
            fullCache.remove(pageIndex)?.also { fullCache[pageIndex] = it }
        }
        if (existing != null) return existing

        val deferred = mutex.withLock {
            inFlightFull[pageIndex] ?: scope.async(Dispatchers.Default) {
                try {
                    val decoded = session.renderPage(pageIndex, maxWidthPx)
                    if (decoded != null) {
                        decoded.picture.prepareToDraw()
                        val declared = session.pages.getOrNull(pageIndex)?.let { p ->
                            val w = p.imageWidth
                            val h = p.imageHeight
                            if (w != null && h != null && w > 0 && h > 0) w to h else null
                        }
                        onDimensionsKnown(pageIndex, declared ?: (decoded.width to decoded.height))
                        mutex.withLock {
                            fullCache.remove(pageIndex)
                            fullCache[pageIndex] = decoded
                            while (fullCache.size > MAX_FULL_PAGES_CACHED) {
                                val oldest = fullCache.keys.firstOrNull() ?: break
                                fullCache.remove(oldest)
                            }
                        }
                    }
                    decoded
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } finally {
                    mutex.withLock { inFlightFull.remove(pageIndex) }
                }
            }.also { inFlightFull[pageIndex] = it }
        }
        return deferred.await()
    }

    suspend fun getThumbnail(pageIndex: Int): ComicPageImage? {
        if (pageIndex !in 0 until session.pageCount) return null
        val existing = mutex.withLock {
            thumbCache.remove(pageIndex)?.also { thumbCache[pageIndex] = it }
        }
        if (existing != null) return existing

        val deferred = mutex.withLock {
            inFlightThumb[pageIndex] ?: scope.async(Dispatchers.Default) {
                try {
                    val decoded = session.renderPage(pageIndex, THUMBNAIL_MAX_WIDTH_PX)
                    if (decoded != null) {
                        mutex.withLock {
                            thumbCache.remove(pageIndex)
                            thumbCache[pageIndex] = decoded
                            while (thumbCache.size > MAX_THUMBS_CACHED) {
                                val oldest = thumbCache.keys.firstOrNull() ?: break
                                thumbCache.remove(oldest)
                            }
                        }
                    }
                    decoded
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } finally {
                    mutex.withLock { inFlightThumb.remove(pageIndex) }
                }
            }.also { inFlightThumb[pageIndex] = it }
        }
        return deferred.await()
    }

    /**
     * Preloads pages around [anchorPage] in priority order (+1, +2, +3, -1, -2) and probes page
     * dimensions slightly ahead so smart double-page pairing knows wide spreads in advance.
     */
    fun prefetchAround(
        anchorPage: Int,
        maxWidthPx: Int = FULL_PAGE_DEFAULT_MAX_WIDTH_PX,
        probeAheadDimensions: Boolean = true,
    ) {
        val isDesktop = platformIsDesktop()
        val offsets = if (isDesktop) intArrayOf(1, 2, -1, 3, -2) else intArrayOf(1, -1, 2)
        val probeRange = if (isDesktop) 4..7 else 3..5
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.Default) {
            for (delta in offsets) {
                val target = anchorPage + delta
                if (target in 0 until session.pageCount) {
                    getFullPage(target, maxWidthPx)
                }
            }
            if (probeAheadDimensions) {
                // Probe dimensions for a few more upcoming pages so smart double-page spreads settle early
                for (ahead in probeRange) {
                    val target = anchorPage + ahead
                    if (target in 0 until session.pageCount) {
                        val page = session.pages.getOrNull(target)
                        val alreadyDeclared = page?.imageWidth != null && page.imageHeight != null &&
                            page.imageWidth!! > 0 && page.imageHeight!! > 0
                        if (!alreadyDeclared) {
                            val dims = runCatching { session.probePageDimensions(target) }.getOrNull()
                            if (dims != null) onDimensionsKnown(target, dims)
                        }
                    }
                }
            }
        }
    }

    suspend fun clear() {
        prefetchJob?.cancel()
        prefetchJob = null
        mutex.withLock {
            inFlightFull.values.forEach { it.cancel() }
            inFlightThumb.values.forEach { it.cancel() }
            inFlightFull.clear()
            inFlightThumb.clear()
            fullCache.clear()
            thumbCache.clear()
        }
    }
}
