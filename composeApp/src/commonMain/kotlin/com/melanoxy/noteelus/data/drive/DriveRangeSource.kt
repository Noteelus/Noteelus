package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.cipher.SealedFileReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlin.concurrent.Volatile

private const val DEFAULT_BLOCK_BYTES = 512 * 1024 // 512 KiB per Drive Range request
private const val DEFAULT_MAX_CACHED_BLOCKS = 32 // 16 MiB bounded LRU cache

/**
 * Random-access reader backed by Google Drive HTTP Range requests and a bounded in-memory LRU cache.
 * Concurrent reads for the same aligned block coalesce onto a single Drive request, and `close()`
 * immediately cancels any in-flight transfers and wipes cached buffers.
 */
class DriveRangeSource(
    private val drive: DriveClient,
    private val fileId: String,
    override val size: Long,
    private val blockBytes: Int = DEFAULT_BLOCK_BYTES,
    private val maxCachedBlocks: Int = DEFAULT_MAX_CACHED_BLOCKS,
) : RandomAccessByteSource {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val cache = linkedMapOf<Long, ByteArray>()
    private val inflight = mutableMapOf<Long, Deferred<ByteArray>>()

    @Volatile
    private var closed = false

    init {
        require(size >= 0L)
        require(blockBytes > 0)
        require(maxCachedBlocks > 0)
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        require(position >= 0L && offset >= 0 && length >= 0 && offset + length <= buffer.size)
        if (closed) throw IOException("stream closed")
        if (length == 0) return 0
        if (position >= size) return -1

        val want = minOf(length.toLong(), size - position).toInt()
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
        return drive.downloadRange(fileId, start, endInclusive)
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
 * concurrent player / local HTTP Range worker threads.
 */
internal class ThreadSafeRandomAccessSource(
    override val size: Long,
    private val onReadAt: (position: Long, buffer: ByteArray, offset: Int, length: Int) -> Int,
    private val onClose: () -> Unit,
) : RandomAccessByteSource {

    private val mutex = Mutex()

    @Volatile
    private var closed = false

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) throw IOException("stream closed")
        return runBlocking {
            mutex.withLock {
                if (closed) throw IOException("stream closed")
                onReadAt(position, buffer, offset, length)
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runBlocking {
            mutex.withLock {
                onClose()
            }
        }
    }
}

internal fun SealedFileReader.asThreadSafeSource(): RandomAccessByteSource =
    ThreadSafeRandomAccessSource(
        size = size,
        onReadAt = ::readAt,
        onClose = ::close,
    )
