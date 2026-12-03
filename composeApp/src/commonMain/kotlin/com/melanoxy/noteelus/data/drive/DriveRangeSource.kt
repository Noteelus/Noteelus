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
private const val DEFAULT_PREFETCH_BLOCKS = 4 // 4 MiB sequential read-ahead buffer
private const val DEFAULT_MAX_PREFETCH_CONCURRENCY = 2
private const val SEQUENTIAL_GAP_TOLERANCE_BYTES = 256 * 1024L
private const val DEFAULT_SEALED_PREFETCH_CHUNKS = 8 // 512 KiB pre-decryption read-ahead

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
    private var lastReadEnd = -1L
    private var lastReadBlock = -1L
    private var sequentialBytes = 0L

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
            if (lastReadEnd >= 0L && position in lastReadEnd..(lastReadEnd + SEQUENTIAL_GAP_TOLERANCE_BYTES)) {
                sequentialBytes += want
            } else {
                sequentialBytes = want
            }
            val shouldPrefetch = sequentialBytes >= blockBytes / 4 || (lastReadBlock >= 0L && startBlock == lastReadBlock + 1L)
            lastReadEnd = position + want
            lastReadBlock = endBlock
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
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var prefetchJob: Job? = null
    private var lastReadEnd = -1L
    private var lastChunk = -1L
    private var sequentialBytes = 0L
    private var prefetchCursor = 0L
    private var prefetchTargetChunk = -1L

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
                    if (lastReadEnd >= 0L && position in lastReadEnd..(lastReadEnd + SEQUENTIAL_GAP_TOLERANCE_BYTES)) {
                        sequentialBytes += read
                    } else {
                        sequentialBytes = read.toLong()
                        prefetchTargetChunk = -1L
                    }
                    val shouldPrefetch = sequentialBytes >= 2L * CHUNK_BYTES || (lastChunk >= 0L && startChunk == lastChunk + 1L)
                    lastReadEnd = position + read
                    lastChunk = endChunk
                    if (shouldPrefetch) {
                        val nextStart = endChunk + 1L
                        val target = endChunk + prefetchChunks
                        if (prefetchCursor < nextStart || prefetchTargetChunk < nextStart) {
                            prefetchCursor = nextStart
                        }
                        prefetchTargetChunk = maxOf(prefetchTargetChunk, target)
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
                if (closed || prefetchCursor > prefetchTargetChunk) return@launch
                val next = prefetchCursor
                prefetchCursor = next + 1L
                next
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
                prefetchTargetChunk = -1L
                onClose()
            }
        }
    }
}

private const val RANGE_TRANSIENT_RETRIES = 2

internal fun SealedFileReader.asThreadSafeSource(
    prefetchChunks: Int = DEFAULT_SEALED_PREFETCH_CHUNKS,
): RandomAccessByteSource =
    ThreadSafeRandomAccessSource(
        size = size,
        onReadAt = ::readAt,
        onClose = ::close,
        onAbort = ::abortSource,
        onPrefetchChunk = ::prefetchChunk,
        prefetchChunks = prefetchChunks,
    )
