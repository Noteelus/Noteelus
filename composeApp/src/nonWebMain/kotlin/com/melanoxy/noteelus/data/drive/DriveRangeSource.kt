package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.CHUNK_BYTES
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.cipher.SealedFileReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlin.concurrent.Volatile

private const val DEFAULT_BLOCK_BYTES = 1024 * 1024 // 1 MiB per Drive Range request
private const val DEFAULT_MAX_CACHED_BLOCKS = 32 // 32 MiB bounded LRU cache
private const val DEFAULT_PREFETCH_BLOCKS = 8 // 8 MiB sequential read-ahead buffer
private const val DEFAULT_MAX_PREFETCH_CONCURRENCY = 3
private const val SEQUENTIAL_GAP_TOLERANCE_BYTES = 512 * 1024L
private const val BACKWARD_OVERLAP_TOLERANCE_BYTES = 64 * 1024L
private const val MAX_TRACK_CURSORS = 4 // tracks interleaved video/audio streams independently

// Tracks an independent sequential read stream (e.g. interleaved video & audio tracks in MP4)
// so jumping between tracks never resets sequential read-ahead.
private class ReadCursor(
    var lastEnd: Long,
    var lastIndex: Long,
    var sequentialBytes: Long,
)

private fun MutableList<ReadCursor>.recordRead(
    position: Long,
    want: Long,
    startIndex: Long,
    endIndex: Long,
    thresholdBytes: Long,
): Boolean {
    var bestIdx = -1
    var bestDist = Long.MAX_VALUE
    for (i in indices) {
        val c = this[i]
        val minPos = (c.lastEnd - BACKWARD_OVERLAP_TOLERANCE_BYTES).coerceAtLeast(0L)
        val maxPos = c.lastEnd + SEQUENTIAL_GAP_TOLERANCE_BYTES
        if (position in minPos..maxPos) {
            val dist = kotlin.math.abs(position - c.lastEnd)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
            }
        }
    }
    if (bestIdx >= 0) {
        val cursor = removeAt(bestIdx)
        val prevLastIndex = cursor.lastIndex
        val forward = (position + want - cursor.lastEnd).coerceAtLeast(0L)
        cursor.sequentialBytes += if (forward > 0L) forward else want
        if (position + want > cursor.lastEnd) cursor.lastEnd = position + want
        if (endIndex > cursor.lastIndex) cursor.lastIndex = endIndex
        add(cursor) // MRU at end
        return cursor.sequentialBytes >= thresholdBytes || (prevLastIndex >= 0L && startIndex == prevLastIndex + 1L)
    }
    if (size >= MAX_TRACK_CURSORS) removeAt(0)
    add(ReadCursor(lastEnd = position + want, lastIndex = endIndex, sequentialBytes = want))
    return want >= thresholdBytes
}

/**
 * Random-access reader backed by Google Drive HTTP Range requests, a bounded in-memory LRU cache,
 * and adaptive sequential read-ahead prefetching.
 * Concurrent reads for the same aligned block coalesce onto a single Drive request, and `close()`
 * immediately cancels any in-flight transfers and wipes cached buffers.
 */
class DriveRangeSource(
    private val drive: DriveClient,
    private val fileId: String,
    override val size: Long,
    private val blockBytes: Int = DEFAULT_BLOCK_BYTES,
    private val maxCachedBlocks: Int = DEFAULT_MAX_CACHED_BLOCKS,
    private val prefetchBlocks: Int = DEFAULT_PREFETCH_BLOCKS,
    private val maxPrefetchConcurrency: Int = DEFAULT_MAX_PREFETCH_CONCURRENCY,
) : RandomAccessByteSource {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val prefetchSemaphore = Semaphore(maxPrefetchConcurrency)
    private val cache = linkedMapOf<Long, ByteArray>()
    private val inflight = mutableMapOf<Long, Deferred<ByteArray>>()
    private val totalBlocks = if (size == 0L) 0L else (size - 1L) / blockBytes + 1L
    private val cursors = mutableListOf<ReadCursor>()

    @Volatile
    private var closed = false

    init {
        require(size >= 0L)
        require(blockBytes > 0)
        require(maxCachedBlocks > 0)
        require(prefetchBlocks >= 0)
        require(maxPrefetchConcurrency > 0)
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        require(position >= 0L && offset >= 0 && length >= 0 && offset + length <= buffer.size)
        if (closed) throw IOException("stream closed")
        if (length == 0) return 0
        if (position >= size) return -1

        val want = minOf(length.toLong(), size - position).toInt()
        val startBlock = position / blockBytes
        val endBlock = (position + want - 1L) / blockBytes
        runBlocking {
            scheduleSequentialPrefetch(position, want.toLong(), startBlock, endBlock)
        }
        var copied = 0
        while (copied < want) {
            if (closed) throw IOException("stream closed")
            val at = position + copied
            val blockIndex = at / blockBytes
            val inBlock = (at % blockBytes).toInt()
            val block = readBlockBlocking(blockIndex)
            val available = block.size - inBlock
            if (available <= 0) throw IOException("short Drive range response at $at")
            val take = minOf(want - copied, available)
            block.copyInto(buffer, offset + copied, inBlock, inBlock + take)
            copied += take
        }
        return copied
    }

    private suspend fun scheduleSequentialPrefetch(
        position: Long,
        want: Long,
        startBlock: Long,
        endBlock: Long,
    ) {
        if (prefetchBlocks <= 0 || totalBlocks <= 1L) return
        mutex.withLock {
            if (closed) return
            val shouldPrefetch = cursors.recordRead(
                position = position,
                want = want,
                startIndex = startBlock,
                endIndex = endBlock,
                thresholdBytes = (blockBytes / 4L).coerceAtLeast(1L),
            )
            if (!shouldPrefetch) return
            val lastPrefetch = minOf(totalBlocks - 1L, endBlock + prefetchBlocks)
            for (blockIndex in (endBlock + 1L)..lastPrefetch) {
                launchPrefetchLocked(blockIndex)
            }
        }
    }

    private fun launchPrefetchLocked(blockIndex: Long) {
        if (closed || blockIndex !in 0L until totalBlocks) return
        if (blockIndex in cache || blockIndex in inflight) return
        val deferred = scope.async {
            prefetchSemaphore.withPermit {
                fetchAlignedBlock(blockIndex)
            }
        }
        inflight[blockIndex] = deferred
        scope.launch {
            val bytes = try {
                deferred.await()
            } catch (_: Throwable) {
                withContext(NonCancellable) {
                    mutex.withLock {
                        if (inflight[blockIndex] === deferred) inflight.remove(blockIndex)
                    }
                }
                return@launch
            }
            mutex.withLock {
                if (inflight[blockIndex] === deferred) inflight.remove(blockIndex)
                if (closed) {
                    bytes.fill(0)
                } else {
                    cache.remove(blockIndex)
                    cache[blockIndex] = bytes
                    while (cache.size > maxCachedBlocks) {
                        val eldestKey = cache.keys.first()
                        cache.remove(eldestKey)?.fill(0)
                    }
                }
            }
        }
    }

    private fun readBlockBlocking(blockIndex: Long): ByteArray = runBlocking {
        getOrFetchBlock(blockIndex)
    }

    private suspend fun getOrFetchBlock(blockIndex: Long): ByteArray {
        val deferred = mutex.withLock {
            if (closed) throw IOException("stream closed")
            cache.remove(blockIndex)?.let { hit ->
                cache[blockIndex] = hit
                return hit
            }
            inflight.getOrPut(blockIndex) {
                scope.async { fetchAlignedBlock(blockIndex) }
            }
        }
        val bytes = try {
            deferred.await()
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                mutex.withLock {
                    if (inflight[blockIndex] === deferred) inflight.remove(blockIndex)
                }
            }
            throw if (t is CancellationException) IOException("stream cancelled") else t
        }
        mutex.withLock {
            if (inflight[blockIndex] === deferred) inflight.remove(blockIndex)
            if (closed) {
                bytes.fill(0)
                throw IOException("stream closed")
            }
            cache.remove(blockIndex)
            cache[blockIndex] = bytes
            while (cache.size > maxCachedBlocks) {
                val eldestKey = cache.keys.first()
                cache.remove(eldestKey)?.fill(0)
            }
        }
        return bytes
    }

    private suspend fun fetchAlignedBlock(blockIndex: Long): ByteArray {
        val start = blockIndex * blockBytes.toLong()
        val endInclusive = minOf(size - 1L, start + blockBytes.toLong() - 1L)
        var attempt = 0
        while (true) {
            try {
                return drive.downloadRange(fileId, start, endInclusive)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                val retryable = e is DriveException.Offline || e is IOException
                if (!retryable || closed || attempt >= RANGE_TRANSIENT_RETRIES) throw e
                attempt++
                delay(250L * attempt)
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        runBlocking {
            mutex.withLock {
                cache.values.forEach { it.fill(0) }
                cache.clear()
                inflight.values.forEach { it.cancel() }
                inflight.clear()
            }
        }
    }
}

/**
 * Serializes access to a stateful [RandomAccessByteSource] such as [SealedFileReader] across
 * concurrent player / local HTTP Range worker threads, with optional sequential pre-decryption
 * read-ahead.
 */
internal class ThreadSafeRandomAccessSource(
    override val size: Long,
    private val onReadAt: (position: Long, buffer: ByteArray, offset: Int, length: Int) -> Int,
    private val onClose: () -> Unit,
    private val onAbort: (() -> Unit)? = null,
    private val onPrefetchChunk: ((Long) -> Boolean)? = null,
    private val prefetchChunks: Int = 0,
) : RandomAccessByteSource {

    private val mutex = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefetchJob: Job? = null
    private val cursors = mutableListOf<ReadCursor>()
    private val prefetchQueue = ArrayDeque<Long>()

    @Volatile
    private var closed = false

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) throw IOException("stream closed")
        return runBlocking {
            mutex.withLock {
                if (closed) throw IOException("stream closed")
                val read = onReadAt(position, buffer, offset, length)
                if (read > 0 && onPrefetchChunk != null && prefetchChunks > 0) {
                    val startChunk = position / CHUNK_BYTES
                    val endChunk = (position + read - 1L) / CHUNK_BYTES
                    val shouldPrefetch = cursors.recordRead(
                        position = position,
                        want = read.toLong(),
                        startIndex = startChunk,
                        endIndex = endChunk,
                        thresholdBytes = 2L * CHUNK_BYTES,
                    )
                    if (shouldPrefetch) {
                        for (c in (endChunk + 1L)..(endChunk + prefetchChunks)) {
                            if (c !in prefetchQueue) prefetchQueue.addLast(c)
                        }
                        while (prefetchQueue.size > prefetchChunks * 2) prefetchQueue.removeFirst()
                        if (prefetchJob?.isActive != true) {
                            prefetchJob = launchPrefetchLoop()
                        }
                    }
                }
                read
            }
        }
    }

    private fun launchPrefetchLoop(): Job = prefetchScope.launch {
        while (!closed) {
            val chunkIndex = mutex.withLock {
                if (closed || prefetchQueue.isEmpty()) return@launch
                prefetchQueue.removeFirst()
            }
            val fetched = mutex.withLock {
                if (closed) return@launch
                runCatching { onPrefetchChunk?.invoke(chunkIndex) ?: false }.getOrDefault(false)
            }
            if (fetched) yield()
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        prefetchScope.cancel()
        // Abort the underlying source BEFORE waiting on mutex so a blocked Drive HTTP Range read
        // inside readAt() unwinds immediately instead of stalling close() until HTTP timeout.
        runCatching { onAbort?.invoke() }
        runBlocking {
            mutex.withLock {
                prefetchQueue.clear()
                onClose()
            }
        }
    }
}

/**
 * Lock-free concurrent wrapper around [SealedFileReader]: encrypted source reads and AES-GCM
 * decryption happen outside [mutex] on [Dispatchers.IO] with per-chunk coalescing, so background
 * pre-decryption and slow Drive HTTP Range fetches never stall active playback reads of cached or
 * concurrent chunks. Multi-cursor tracking preserves read-ahead across interleaved video/audio tracks.
 */
private class SealedThreadSafeSource(
    private val reader: SealedFileReader,
    private val prefetchChunks: Int,
) : RandomAccessByteSource {

    override val size: Long = reader.size

    private val mutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflightChunks = mutableMapOf<Long, Deferred<SealedFileReader.CachedChunk>>()
    private val cursors = mutableListOf<ReadCursor>()
    private val prefetchQueue = ArrayDeque<Long>()
    private var prefetchJob: Job? = null

    @Volatile
    private var closed = false

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        require(position >= 0L && offset >= 0 && length >= 0 && offset + length <= buffer.size)
        if (closed) throw IOException("stream closed")
        if (length == 0) return 0
        if (position >= size) return -1
        return runBlocking {
            val want = minOf(length.toLong(), size - position).toInt()
            var copied = 0
            while (copied < want) {
                if (closed) throw IOException("stream closed")
                val at = position + copied
                val remaining = want - copied
                val cachedRead = mutex.withLock {
                    if (closed) throw IOException("stream closed")
                    reader.copyFromCacheLocked(at, buffer, offset + copied, remaining)
                }
                if (cachedRead < 0) {
                    return@runBlocking if (copied > 0) copied else -1
                }
                if (cachedRead > 0) {
                    copied += cachedRead
                    continue
                }
                val chunkIndex = at / CHUNK_BYTES
                loadChunkCoalesced(chunkIndex)
                val loadedRead = mutex.withLock {
                    if (closed) throw IOException("stream closed")
                    reader.copyFromCacheLocked(at, buffer, offset + copied, remaining)
                }
                if (loadedRead < 0) {
                    return@runBlocking if (copied > 0) copied else -1
                }
                if (loadedRead > 0) {
                    copied += loadedRead
                }
            }
            if (copied > 0 && prefetchChunks > 0) {
                schedulePrefetch(position, copied.toLong())
            }
            copied
        }
    }

    private suspend fun loadChunkCoalesced(chunkIndex: Long): SealedFileReader.CachedChunk {
        val (deferred, isNew) = mutex.withLock {
            if (closed) throw IOException("stream closed")
            reader.getCachedChunkLocked(chunkIndex)?.let { return it }
            inflightChunks[chunkIndex]?.let { return@withLock it to false }
            val keyCopy = reader.snapshotKeyForChunkLocked(chunkIndex)
                ?: throw IOException("stream closed")
            val created = ioScope.async {
                val decrypted = try {
                    reader.fetchAndDecryptChunkLockFree(chunkIndex, keyCopy)
                } catch (e: com.melanoxy.noteelus.data.cipher.SealedFileDamagedException) {
                    withContext(NonCancellable) {
                        mutex.withLock { reader.invalidateCacheLocked() }
                    }
                    throw e
                }
                mutex.withLock {
                    reader.putDecryptedChunkLocked(chunkIndex, decrypted)
                }
            }
            inflightChunks[chunkIndex] = created
            created to true
        }
        return try {
            deferred.await()
        } catch (e: CancellationException) {
            throw if (closed) IOException("stream cancelled") else e
        } catch (e: IllegalStateException) {
            throw if (closed) IOException("stream closed") else e
        } finally {
            if (isNew) {
                withContext(NonCancellable) {
                    mutex.withLock {
                        if (inflightChunks[chunkIndex] === deferred) inflightChunks.remove(chunkIndex)
                    }
                }
            }
        }
    }

    private suspend fun schedulePrefetch(position: Long, read: Long) {
        val startChunk = position / CHUNK_BYTES
        val endChunk = (position + read - 1L) / CHUNK_BYTES
        mutex.withLock {
            if (closed) return
            val shouldPrefetch = cursors.recordRead(
                position = position,
                want = read,
                startIndex = startChunk,
                endIndex = endChunk,
                thresholdBytes = 2L * CHUNK_BYTES,
            )
            if (!shouldPrefetch) return
            for (c in (endChunk + 1L)..(endChunk + prefetchChunks)) {
                if (c !in prefetchQueue) prefetchQueue.addLast(c)
            }
            while (prefetchQueue.size > prefetchChunks * 2) prefetchQueue.removeFirst()
            if (prefetchJob?.isActive != true) {
                prefetchJob = launchPrefetchLoop()
            }
        }
    }

    private fun launchPrefetchLoop(): Job = ioScope.launch {
        while (!closed) {
            val chunkIndex = mutex.withLock {
                if (closed || prefetchQueue.isEmpty()) return@launch
                prefetchQueue.removeFirst()
            }
            val alreadyCachedOrInflight = mutex.withLock {
                if (closed) return@launch
                chunkIndex in inflightChunks || reader.snapshotKeyForChunkLocked(chunkIndex)?.also { it.fill(0) } == null
            }
            if (alreadyCachedOrInflight) continue
            runCatching { loadChunkCoalesced(chunkIndex) }
            yield()
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        ioScope.cancel()
        // Abort the underlying source BEFORE waiting on mutex so a blocked Drive HTTP Range read
        // inside readAt() unwinds immediately instead of stalling close() until HTTP timeout.
        runCatching { reader.abortSource() }
        runBlocking {
            mutex.withLock {
                prefetchQueue.clear()
                inflightChunks.values.forEach { it.cancel() }
                inflightChunks.clear()
                reader.close()
            }
        }
    }
}

private const val RANGE_TRANSIENT_RETRIES = 2

internal fun SealedFileReader.asThreadSafeSourceWithPrefetch(
    prefetchChunks: Int = DEFAULT_SEALED_PREFETCH_CHUNKS,
): RandomAccessByteSource =
    SealedThreadSafeSource(reader = this, prefetchChunks = prefetchChunks)
