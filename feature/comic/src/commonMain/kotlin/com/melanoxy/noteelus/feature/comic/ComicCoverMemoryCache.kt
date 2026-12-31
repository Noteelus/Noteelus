package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.platform.ComicPageImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.roundToInt

private const val DESKTOP_COVER_CACHE_MAX_BYTES = 64L * 1024L * 1024L
private const val DESKTOP_WASH_CACHE_MAX_BYTES = 8L * 1024L * 1024L
private const val MOBILE_COVER_CACHE_MAX_BYTES = 24L * 1024L * 1024L
private const val MOBILE_WASH_CACHE_MAX_BYTES = 4L * 1024L * 1024L

internal fun coverWidthBucket(widthPx: Int): Int = when {
    widthPx <= 0 -> 0
    widthPx <= 140 -> 140
    widthPx <= 260 -> 260
    widthPx <= 320 -> 320
    widthPx <= 360 -> 360
    else -> ((widthPx + 63) / 64) * 64
}

/**
 * Thread-safe bounded LRU cache for decoded comic covers and pre-blurred ambient washes,
 * paired with single-flight `Deferred` deduplication keyed by `(storedName, bucketWidth, sourcePath)`
 * so concurrent requests (e.g., folder banner backdrop wash + center fan cover) share a single
 * fetch/decode pass.
 */
@OptIn(ExperimentalAtomicApi::class)
class ComicCoverMemoryCache(
    maxCoverBytes: Long = if (platformIsDesktop()) DESKTOP_COVER_CACHE_MAX_BYTES else MOBILE_COVER_CACHE_MAX_BYTES,
    maxWashBytes: Long = if (platformIsDesktop()) DESKTOP_WASH_CACHE_MAX_BYTES else MOBILE_WASH_CACHE_MAX_BYTES,
) {
    data class CacheEntry(
        val image: ComicPageImage,
        val maxWidthRequestedPx: Int,
        val sourcePath: String?,
        val byteSize: Long = estimateBitmapBytes(image.width, image.height),
    )

    private data class InFlightKey(
        val storedName: String,
        val bucketWidth: Int,
        val sourcePath: String?,
    )

    private data class WashKey(
        val storedName: String,
        val radiusKey: Int,
        val aspectKey: Int,
        val sourcePath: String?,
    )

    private data class WashEntry(
        val bitmap: ImageBitmap,
        val byteSize: Long,
    )

    internal data class CacheStats(
        val coverCount: Int,
        val coverBytes: Long,
        val washCount: Int,
        val washBytes: Long,
    )

    val maxCoverBudgetBytes: Long = maxCoverBytes.coerceAtLeast(0L)
    val maxWashBudgetBytes: Long = maxWashBytes.coerceAtLeast(0L)

    private val lock = AtomicBoolean(false)
    private val cacheScope = CoroutineScope(SupervisorJob() + IoDispatcher)

    private val coverEntries = LinkedHashMap<String, CacheEntry>(64, 0.75f)
    private var coverBytes: Long = 0L

    private val washEntries = LinkedHashMap<WashKey, WashEntry>(32, 0.75f)
    private var washBytes: Long = 0L

    private val inFlight = HashMap<InFlightKey, Deferred<ComicPageImage?>>()

    private inline fun <T> withSpinLock(block: () -> T): T {
        while (!lock.compareAndSet(false, true)) {
            // Short O(1) critical section only; spin until released.
        }
        try {
            return block()
        } finally {
            lock.store(false)
        }
    }

    private fun isWidthSufficient(cachedMaxWidthPx: Int, requestedWidthPx: Int): Boolean = when {
        cachedMaxWidthPx <= 0 -> true
        requestedWidthPx <= 0 -> false
        else -> requestedWidthPx <= cachedMaxWidthPx
    }

    fun getIfSufficient(
        storedName: String,
        requestedWidthPx: Int,
        sourcePath: String?,
    ): ComicPageImage? = withSpinLock {
        val entry = coverEntries[storedName] ?: return@withSpinLock null
        if (entry.sourcePath != sourcePath) return@withSpinLock null
        if (!isWidthSufficient(entry.maxWidthRequestedPx, requestedWidthPx)) return@withSpinLock null
        coverEntries.remove(storedName)
        coverEntries[storedName] = entry
        entry.image
    }

    fun putCover(
        storedName: String,
        image: ComicPageImage,
        requestedWidthPx: Int,
        sourcePath: String?,
    ) {
        val byteSize = estimateBitmapBytes(image.width, image.height)
        if (byteSize > maxCoverBudgetBytes) return
        withSpinLock {
            val prev = coverEntries[storedName]
            val effectiveSourcePath = if (
                prev != null &&
                prev.sourcePath != null &&
                sourcePath == null &&
                (prev.image === image || isWidthSufficient(prev.maxWidthRequestedPx, requestedWidthPx))
            ) {
                prev.sourcePath
            } else {
                sourcePath
            }
            if (prev != null && prev.sourcePath == effectiveSourcePath) {
                val keepPrev = when {
                    prev.maxWidthRequestedPx <= 0 -> true
                    requestedWidthPx <= 0 -> false
                    prev.image === image -> requestedWidthPx <= prev.maxWidthRequestedPx
                    else -> requestedWidthPx < prev.maxWidthRequestedPx
                }
                if (keepPrev) {
                    coverEntries.remove(storedName)
                    coverEntries[storedName] = prev
                    return@withSpinLock
                }
            }
            if (prev != null) {
                coverEntries.remove(storedName)
                coverBytes -= prev.byteSize
            }
            val entry = CacheEntry(
                image = image,
                maxWidthRequestedPx = requestedWidthPx,
                sourcePath = effectiveSourcePath,
                byteSize = byteSize,
            )
            coverEntries[storedName] = entry
            coverBytes += byteSize
            trimCoversLocked()
        }
    }

    suspend fun getOrLoadCover(
        storedName: String,
        requestedWidthPx: Int,
        sourcePath: String?,
        loader: suspend (decodeWidthPx: Int) -> ComicPageImage?,
    ): ComicPageImage? = getOrLoadCoverWithSourcePath(
        storedName = storedName,
        requestedWidthPx = requestedWidthPx,
        sourcePath = sourcePath,
        loaderWidthPx = if (requestedWidthPx <= 0) 0 else coverWidthBucket(requestedWidthPx),
        loader = { decodeWidth ->
            val img = loader(decodeWidth) ?: return@getOrLoadCoverWithSourcePath null
            img to sourcePath
        },
    )

    suspend fun getOrLoadCoverWithSourcePath(
        storedName: String,
        requestedWidthPx: Int,
        sourcePath: String?,
        loaderWidthPx: Int = if (requestedWidthPx <= 0) 0 else coverWidthBucket(requestedWidthPx),
        loader: suspend (decodeWidthPx: Int) -> Pair<ComicPageImage, String?>?,
    ): ComicPageImage? {
        getIfSufficient(storedName, requestedWidthPx, sourcePath)?.let { return it }

        val bucket = coverWidthBucket(requestedWidthPx)
        val inFlightKey = InFlightKey(storedName = storedName, bucketWidth = bucket, sourcePath = sourcePath)
        val deferred = withSpinLock {
            // Re-check inside lock in case an entry landed concurrently.
            val existing = coverEntries[storedName]
            if (existing != null && existing.sourcePath == sourcePath) {
                val ok = when {
                    existing.maxWidthRequestedPx <= 0 -> true
                    requestedWidthPx <= 0 -> false
                    else -> requestedWidthPx <= existing.maxWidthRequestedPx
                }
                if (ok) {
                    coverEntries.remove(storedName)
                    coverEntries[storedName] = existing
                    return existing.image
                }
            }
            inFlight[inFlightKey] ?: cacheScope.async {
                try {
                    val result = loader(loaderWidthPx)
                    if (result != null) {
                        val (img, resolvedPath) = result
                        val effectiveMaxWidth = when {
                            requestedWidthPx <= 0 || loaderWidthPx <= 0 -> 0
                            else -> maxOf(requestedWidthPx, loaderWidthPx)
                        }
                        putCover(
                            storedName = storedName,
                            image = img,
                            requestedWidthPx = effectiveMaxWidth,
                            sourcePath = resolvedPath ?: sourcePath,
                        )
                        img
                    } else {
                        null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } finally {
                    withSpinLock {
                        inFlight.remove(inFlightKey)
                    }
                }
            }.also { inFlight[inFlightKey] = it }
        }
        return deferred.await()
    }

    fun getBlurredWash(
        storedName: String,
        radiusKey: Int,
        aspectKey: Int,
        sourcePath: String?,
    ): ImageBitmap? = withSpinLock {
        val key = WashKey(storedName, radiusKey, aspectKey, sourcePath)
        val entry = washEntries.remove(key) ?: return@withSpinLock null
        washEntries[key] = entry
        entry.bitmap
    }

    fun putBlurredWash(
        storedName: String,
        radiusKey: Int,
        aspectKey: Int,
        sourcePath: String?,
        bitmap: ImageBitmap,
    ) {
        val byteSize = estimateBitmapBytes(bitmap.width, bitmap.height)
        if (byteSize > maxWashBudgetBytes) return
        val key = WashKey(storedName, radiusKey, aspectKey, sourcePath)
        withSpinLock {
            val prev = washEntries.remove(key)
            if (prev != null) {
                washBytes -= prev.byteSize
            }
            washEntries[key] = WashEntry(bitmap = bitmap, byteSize = byteSize)
            washBytes += byteSize
            trimWashesLocked()
        }
    }

    fun evict(storedName: String) {
        withSpinLock {
            coverEntries.remove(storedName)?.let { coverBytes -= it.byteSize }
            val washIter = washEntries.entries.iterator()
            while (washIter.hasNext()) {
                val entry = washIter.next()
                if (entry.key.storedName == storedName) {
                    washBytes -= entry.value.byteSize
                    washIter.remove()
                }
            }
        }
    }

    fun clear() {
        withSpinLock {
            coverEntries.clear()
            coverBytes = 0L
            washEntries.clear()
            washBytes = 0L
        }
    }

    internal fun stats(): CacheStats = withSpinLock {
        CacheStats(
            coverCount = coverEntries.size,
            coverBytes = coverBytes,
            washCount = washEntries.size,
            washBytes = washBytes,
        )
    }

    private fun trimCoversLocked() {
        while (coverBytes > maxCoverBudgetBytes && coverEntries.isNotEmpty()) {
            val eldestKey = coverEntries.keys.first()
            val removed = coverEntries.remove(eldestKey) ?: break
            coverBytes -= removed.byteSize
        }
    }

    private fun trimWashesLocked() {
        while (washBytes > maxWashBudgetBytes && washEntries.isNotEmpty()) {
            val eldestKey = washEntries.keys.first()
            val removed = washEntries.remove(eldestKey) ?: break
            washBytes -= removed.byteSize
        }
    }

    companion object {
        fun blurRadiusKey(radiusPx: Float): Int = (radiusPx * 10f).roundToInt()
        fun blurAspectKey(targetAspect: Float): Int = (targetAspect * 100f).roundToInt()

        private fun estimateBitmapBytes(width: Int, height: Int): Long =
            width.toLong().coerceAtLeast(1L) * height.toLong().coerceAtLeast(1L) * 4L
    }
}
