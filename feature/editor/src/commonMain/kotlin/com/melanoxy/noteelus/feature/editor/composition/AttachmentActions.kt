package com.melanoxy.noteelus.feature.editor.composition

import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.ComicBookInfo
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.common.platformIsWeb
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAudioState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteePlayback
import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.feature.pane.jpegOf
import com.melanoxy.noteelus.feature.pane.readArgb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_attachment_missing
import com.melanoxy.noteelus.core.resources.snackbar_attachment_open_failed
import org.jetbrains.compose.resources.StringResource

// How often a playing sound's position is shown again
private const val PLAYBACK_TICK_MILLIS = 80L

// How many first pictures of videos are kept, and the widths they are read at, in pixels
private const val POSTERS_KEPT = 8
private const val WAVEFORMS_KEPT = 32
private const val PDF_INFOS_KEPT = 64
private const val PDF_PAGES_KEPT = 24
private const val MAX_REMOTE_WAVEFORM_BYTES = 25L * 1024L * 1024L
private const val POSTER_WIDTH_STEP = 320
private const val MAX_POSTER_WIDTH = 1_920
private const val MAX_PDF_PAGE_WIDTH = 2_240

private fun isVideo(name: String) = FileType.fromExtension(name.substringAfterLast('.', "")) == FileType.VIDEO
private fun isAudio(name: String) = FileType.fromExtension(name.substringAfterLast('.', "")) == FileType.AUDIO

// Opens the files of the pane and plays its sounds and videos, one at a time. scope runs on the main thread,
// so that two taps never race and a platform player is only ever called from there. A file that is
// gone since the note was read says so instead of failing
internal class AttachmentActions(
    private val scope: CoroutineScope,
    private val storage: () -> FileStorageManager,
    private val opener: () -> FileOpener,
    private val player: () -> SoundPlayer,
    private val videos: () -> VideoPlayer,
    private val say: (StringResource) -> Unit,
    private val vault: () -> ContainerVault? = { null },
    private val onSealedPosterSaved: ((containerUuid: String, storedName: String, replace: Boolean) -> Unit)? = null,
    private val openStream: (suspend (storedName: String, sealedContainerUuid: String?) -> RandomAccessByteSource?)? = null,
    private val onStreamFallback: ((NoteeAttachedFile) -> Unit)? = null,
    private val currentSealedContainerUuid: suspend () -> String? = { null },
    private val onActiveMediaChanged: (String?) -> Unit = {},
    private val pdfRenderer: () -> PdfDocumentRenderer = { UnsupportedPdfDocumentRenderer },
    private val comicOpener: () -> ComicBookOpener = { UnsupportedComicBookOpener },
) {

    private val playbackFlow = MutableStateFlow<NoteePlayback?>(null)
    val playback: StateFlow<NoteePlayback?> = playbackFlow

    private val audioFlow = MutableStateFlow(NoteeAudioState())
    val audio: StateFlow<NoteeAudioState> = audioFlow
    private var lastNonZeroVolume = 1f

    private val posterVersionFlow = MutableStateFlow(0)
    val posterVersion: StateFlow<Int> = posterVersionFlow

    private val externalPosterVersionFlow = MutableStateFlow(0)
    val externalPosterVersion: StateFlow<Int> = externalPosterVersionFlow

    private val lastDiskPosterMillis = mutableMapOf<String, Long>()
    // Bridges the 1-frame window between commitPoster() and the note text re-parse updating file.look.posterMillis
    private val pendingCommittedPosterMillis = mutableMapOf<String, Long>()

    private var sound: Sound? = null
    private var ticker: Job? = null
    private var pausedByUser = false

    // Counts the taps on a play button and the stops: a load that waited for the disk while another
    // came gives up, so that two sounds never play
    private var request = 0

    // The first pictures of the last videos shown, so that the note read again at each key does not
    // read them again, the last one used at the end. Only touched on the main thread
    private val posters = mutableMapOf<String, VideoPoster?>()
    private val waveforms = mutableMapOf<String, AudioWaveform?>()
    private val pdfInfos = mutableMapOf<String, PdfDocumentInfo?>()
    private val pdfPages = mutableMapOf<String, PdfPageImage?>()
    private val comicInfos = mutableMapOf<String, ComicBookInfo?>()
    private val comicCovers = mutableMapOf<String, ComicPageImage?>()
    private val remoteWaveformPermits = Semaphore(1)
    private val failedRemoteWaveforms = mutableSetOf<String>()

    fun playsItself(name: String) = if (isVideo(name)) videos().playsItself(name) else player().playsItself(name)

    fun viewsPdfItself(): Boolean = pdfRenderer().isSupported

    fun viewsComicItself(fileName: String? = null): Boolean {
        val opener = comicOpener()
        val format = fileName?.let { ComicFormat.fromFileName(it) }
        return if (format != null) opener.supportsFormat(format) else opener.supportsFormat(ComicFormat.CBZ)
    }

    suspend fun comicInfoOf(file: NoteeAttachedFile): ComicBookInfo? {
        if (file.path.isEmpty()) return null
        val format = ComicFormat.fromFileName(file.name) ?: return null
        if (!comicOpener().supportsFormat(format)) return null
        val key = file.playbackKey
        if (key in comicInfos) return comicInfos.remove(key).also { comicInfos[key] = it }
        val exists = isSealedAttachment(file) || runCatching { storage().fileExists(file.path) }.getOrDefault(false)
        if (!exists) return null
        val info = try {
            comicOpener().infoOf(file.path, file.name)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val canCacheMissing = vault()?.let { v -> !v.isSealedPath(file.path) || v.isSealedFilePresent(file.path) } ?: true
        if (info != null || canCacheMissing) {
            comicInfos[key] = info
            if (comicInfos.size > PDF_INFOS_KEPT) comicInfos.remove(comicInfos.keys.first())
        }
        return info
    }

    suspend fun comicCoverOf(file: NoteeAttachedFile, maxWidthPx: Int): ComicPageImage? {
        if (file.path.isEmpty()) return null
        val format = ComicFormat.fromFileName(file.name) ?: return null
        if (!comicOpener().supportsFormat(format)) return null
        val width = roundedPdfWidth(maxWidthPx)
        val key = "${file.playbackKey}@$width"
        if (key in comicCovers) return comicCovers.remove(key).also { comicCovers[key] = it }
        val exists = isSealedAttachment(file) || runCatching { storage().fileExists(file.path) }.getOrDefault(false)
        if (!exists) return null
        val cover = try {
            comicOpener().renderCover(file.path, width, file.name)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val canCacheMissing = vault()?.let { v -> !v.isSealedPath(file.path) || v.isSealedFilePresent(file.path) } ?: true
        if (cover != null || canCacheMissing) {
            comicCovers[key] = cover
            if (comicCovers.size > PDF_PAGES_KEPT) comicCovers.remove(comicCovers.keys.first())
        }
        return cover
    }

    private fun roundedPdfWidth(maxWidthPx: Int): Int =
        ((maxWidthPx + POSTER_WIDTH_STEP - 1) / POSTER_WIDTH_STEP * POSTER_WIDTH_STEP).coerceIn(POSTER_WIDTH_STEP, MAX_PDF_PAGE_WIDTH)

    suspend fun pdfInfoOf(file: NoteeAttachedFile): PdfDocumentInfo? {
        if (!viewsPdfItself() || file.path.isEmpty()) return null
        val key = file.playbackKey
        if (key in pdfInfos) return pdfInfos.remove(key).also { pdfInfos[key] = it }
        val exists = isSealedAttachment(file) || runCatching { storage().fileExists(file.path) }.getOrDefault(false)
        if (!exists) return null
        val info = try {
            pdfRenderer().infoOf(file.path)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val canCacheMissing = vault()?.let { v -> !v.isSealedPath(file.path) || v.isSealedFilePresent(file.path) } ?: true
        if (info != null || canCacheMissing) {
            pdfInfos[key] = info
            if (pdfInfos.size > PDF_INFOS_KEPT) pdfInfos.remove(pdfInfos.keys.first())
        }
        return info
    }

    suspend fun pdfPageOf(file: NoteeAttachedFile, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        if (!viewsPdfItself() || file.path.isEmpty() || pageIndex < 0) return null
        val width = roundedPdfWidth(maxWidthPx)
        val key = "${file.playbackKey}@$pageIndex@$width"
        if (key in pdfPages) return pdfPages.remove(key).also { pdfPages[key] = it }
        val exists = isSealedAttachment(file) || runCatching { storage().fileExists(file.path) }.getOrDefault(false)
        if (!exists) return null
        val page = try {
            pdfRenderer().renderPage(file.path, pageIndex, width)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val canCacheMissing = vault()?.let { v -> !v.isSealedPath(file.path) || v.isSealedFilePresent(file.path) } ?: true
        if (page != null || canCacheMissing) {
            pdfPages[key] = page
            if (pdfPages.size > PDF_PAGES_KEPT) pdfPages.remove(pdfPages.keys.first())
        }
        return page
    }

    private fun roundedPosterWidth(maxWidth: Int): Int =
        ((maxWidth + POSTER_WIDTH_STEP - 1) / POSTER_WIDTH_STEP * POSTER_WIDTH_STEP).coerceIn(POSTER_WIDTH_STEP, MAX_POSTER_WIDTH)

    private class ActivePosterStream(val key: String, val source: RandomAccessByteSource, val generation: Int)

    private data class AcquiredPosterStream(val source: RandomAccessByteSource, val reused: Boolean)

    private class NonClosingByteSource(private val delegate: RandomAccessByteSource) : RandomAccessByteSource {
        override val size: Long get() = delegate.size
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
            delegate.readAt(position, buffer, offset, length)
        override fun close() = Unit
    }

    private val posterStreamMutex = Mutex()
    private val posterAtMutex = Mutex()
    private val cardPosterStreamPermits = Semaphore(2)
    private var activePosterStream: ActivePosterStream? = null
    @kotlin.concurrent.Volatile
    private var posterStreamGeneration = 0

    private suspend fun acquirePosterStream(file: NoteeAttachedFile): AcquiredPosterStream? {
        val sealedUuid = sealedContainerUuidOf(file)
        val key = "${file.playbackKey}@${sealedUuid ?: ""}"
        return posterStreamMutex.withLock {
            val gen = posterStreamGeneration
            val existing = activePosterStream
            if (existing != null && existing.key == key && existing.generation == gen) {
                return@withLock AcquiredPosterStream(existing.source, reused = true)
            }
            runCatching { existing?.source?.close() }
            activePosterStream = null
            val opened = withContext(IoDispatcher) {
                var created: RandomAccessByteSource? = null
                try {
                    val currentVault = vault()
                    val useRemoteStream = file.path.isEmpty() ||
                        (currentVault != null && currentVault.isSealedPath(file.path) && !currentVault.isSealedFilePresent(file.path))
                    created = if (useRemoteStream) {
                        if (platformIsWeb()) null else openStream?.invoke(file.name, sealedUuid)
                    } else {
                        currentVault?.openSealedFileReader(file.path)?.asThreadSafeSource()
                    }
                    if (created != null && !coroutineContext.isActive) {
                        withContext(NonCancellable) { runCatching { created.close() } }
                        return@withContext null
                    }
                    created
                } catch (e: CancellationException) {
                    withContext(NonCancellable) { runCatching { created?.close() } }
                    throw e
                } catch (_: Throwable) {
                    withContext(NonCancellable) { runCatching { created?.close() } }
                    null
                }
            } ?: return@withLock null
            try {
                if (posterStreamGeneration != gen) {
                    withContext(NonCancellable + IoDispatcher) { runCatching { opened.close() } }
                    return@withLock null
                }
                activePosterStream = ActivePosterStream(key, opened, gen)
                AcquiredPosterStream(opened, reused = false)
            } catch (e: CancellationException) {
                withContext(NonCancellable + IoDispatcher) { runCatching { opened.close() } }
                throw e
            }
        }
    }

    private suspend fun invalidatePosterStream(broken: RandomAccessByteSource) {
        posterStreamMutex.withLock {
            if (activePosterStream?.source === broken) {
                activePosterStream = null
            }
        }
        withContext(NonCancellable + IoDispatcher) {
            runCatching { broken.close() }
        }
    }

    fun closePosterSession() {
        val closingGen = ++posterStreamGeneration
        scope.launch(IoDispatcher) {
            posterStreamMutex.withLock {
                val existing = activePosterStream
                if (existing != null && existing.generation < closingGen) {
                    runCatching { existing.source.close() }
                    activePosterStream = null
                }
            }
        }
    }

    // Called when Drive or LAN sync updates local media/poster files on disk so video cards
    // invalidate cached bitmaps and Coil reloads the updated poster immediately.
    fun notifyExternalPosterChanged() {
        posters.clear()
        pdfInfos.clear()
        pdfPages.clear()
        lastDiskPosterMillis.clear()
        pendingCommittedPosterMillis.clear()
        externalPosterVersionFlow.value += 1
        posterVersionFlow.value += 1
    }

    private fun effectivePosterTargetMillis(file: NoteeAttachedFile): Long {
        val embedTarget = file.look.posterMillis ?: 0L
        val pending = pendingCommittedPosterMillis[file.name]
        if (pending != null) {
            if (pending == embedTarget) {
                pendingCommittedPosterMillis.remove(file.name)
            } else {
                return pending
            }
        }
        return embedTarget
    }

    // Returns true when the poster file already on disk matches the embed's target posterMillis,
    // avoiding redundant Drive HTTP Range streams and re-uploads on every note open.
    suspend fun isDiskPosterUpToDate(file: NoteeAttachedFile): Boolean {
        val target = effectivePosterTargetMillis(file)
        val currentVault = vault()
        val sealedUuid = sealedContainerUuidOf(file)
        if (sealedUuid != null && currentVault != null) {
            if (!currentVault.hasSealedPoster(sealedUuid, file.name)) return false
            val diskMs = currentVault.sealedPosterMillisOf(sealedUuid, file.name)
            return diskMs == target || (target == 0L && diskMs == null)
        }
        val store = storage()
        if (!runCatching { store.posterFileExists(file.name) }.getOrDefault(false)) return false
        val diskMs = store.posterMillisOf(file.name)
        return diskMs == target || (target == 0L && diskMs == null)
    }

    // O(1) RAM cache lookup for a poster already decoded or committed in this session (zero I/O or streaming).
    fun cachedPosterOf(file: NoteeAttachedFile, maxWidth: Int): VideoPoster? {
        val atMillis = effectivePosterTargetMillis(file)
        val width = roundedPosterWidth(maxWidth)
        return posters["${file.playbackKey}@$width@$atMillis"]
    }

    // Read at a width rounded up, so that a window being resized does not read it at each step
    suspend fun posterOf(file: NoteeAttachedFile, maxWidth: Int): VideoPoster? {
        val atMillis = effectivePosterTargetMillis(file)
        val width = roundedPosterWidth(maxWidth)
        val cacheKey = "${file.playbackKey}@$width@$atMillis"
        if (cacheKey in posters) return posters.remove(cacheKey).also { posters[cacheKey] = it }
        val poster = try {
            if (file.path.isEmpty()) {
                if (!canStream(file.name)) return null
                // Use a dedicated per-call stream bounded by a semaphore so multiple online videos
                // in the same note never close each other's stream mid-decode (reserving
                // activePosterStream for interactive scrubbing in the preview frame picker).
                cardPosterStreamPermits.withPermit {
                    val sealedUuid = sealedContainerUuidOf(file)
                    val oneShot = withContext(IoDispatcher) {
                        try {
                            openStream?.invoke(file.name, sealedUuid)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    } ?: return@withPermit null
                    videos().posterOfStream(file.name, oneShot, width, atMillis)
                }
            } else {
                val currentVault = vault()
                if (currentVault != null && currentVault.isSealedPath(file.path) && !currentVault.isSealedFilePresent(file.path)) {
                    null
                } else {
                    videos().posterOf(file.path, width, atMillis)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppDiagnostics.recordError(
                tag = "video",
                event = "poster_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} sealed=${isSealedAttachment(file)} online=${file.path.isEmpty()} maxWidth=$width atMillis=$atMillis",
                throwable = e,
            )
            // A video the device cannot read still shows, at the proportions of most videos, and
            // so it does when the player's native code does not load, an Error on the JVM
            null
        }
        val canCacheMissingPoster = if (file.path.isEmpty()) {
            false
        } else {
            vault()?.let { v ->
                !v.isSealedPath(file.path) || v.isSealedFilePresent(file.path)
            } ?: true
        }
        if (poster != null || canCacheMissingPoster) {
            posters[cacheKey] = poster
            if (posters.size > POSTERS_KEPT) posters.remove(posters.keys.first())
        }
        val picture = poster?.picture
        if (picture != null) {
            val lastKnown = lastDiskPosterMillis[file.name]
            val shouldCheckOrWrite = lastKnown != atMillis
            if (shouldCheckOrWrite) {
                lastDiskPosterMillis[file.name] = atMillis
                persistPosterPicture(file, picture, atMillis, lastKnown)
            }
        }
        return poster
    }

    // Decodes a video frame at atMillis for live scrubbing without touching the persisted disk poster
    suspend fun posterAt(file: NoteeAttachedFile, maxWidth: Int, atMillis: Long): VideoPoster? {
        val width = roundedPosterWidth(maxWidth)
        val target = atMillis.coerceAtLeast(0L)
        return posterAtMutex.withLock {
            val isOnline = file.path.isEmpty()
            val usesLocalSealedStream = !isOnline &&
                isSealedAttachment(file) &&
                videos().supportsStreaming &&
                videos().playsItself(file.name)
            val isSealed = isSealedAttachment(file) || sealedContainerUuidOf(file) != null
            try {
                if (isOnline && !canStream(file.name)) return@withLock null
                if (isOnline || usesLocalSealedStream) {
                    val first = acquirePosterStream(file) ?: return@withLock null
                    val firstResult = try {
                        videos().posterOfStream(file.name, NonClosingByteSource(first.source), width, target)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        invalidatePosterStream(first.source)
                        if (!first.reused) throw t
                        null
                    }
                    if (firstResult != null && firstResult.picture != null) {
                        return@withLock firstResult
                    }
                    invalidatePosterStream(first.source)
                    if (!first.reused) return@withLock firstResult
                    val retry = acquirePosterStream(file) ?: return@withLock firstResult
                    val retryResult = try {
                        videos().posterOfStream(file.name, NonClosingByteSource(retry.source), width, target)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        invalidatePosterStream(retry.source)
                        throw t
                    }
                    if (retryResult == null || retryResult.picture == null) {
                        invalidatePosterStream(retry.source)
                    }
                    retryResult
                } else {
                    videos().posterOf(file.path, width, target)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppDiagnostics.recordError(
                    tag = "video",
                    event = "poster_scrub_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} sealed=$isSealed online=$isOnline maxWidth=$width atMillis=$target",
                    throwable = e,
                )
                null
            }
        }
    }

    // Decodes evenly spaced thumbnails for the inline preview frame picker filmstrip
    suspend fun thumbnailsOf(file: NoteeAttachedFile, timestampsMillis: List<Long>, maxWidth: Int): List<ImageBitmap?> {
        if (timestampsMillis.isEmpty()) return emptyList()
        return try {
            val usesLocalSealedStream = file.path.isNotEmpty() &&
                isSealedAttachment(file) &&
                videos().supportsStreaming &&
                videos().playsItself(file.name)
            if (file.path.isEmpty()) {
                if (!canStream(file.name)) return emptyList()
                val stream = acquirePosterStream(file)?.source ?: return emptyList()
                videos().thumbnailsOfStream(file.name, NonClosingByteSource(stream), timestampsMillis, maxWidth)
            } else if (usesLocalSealedStream) {
                val stream = acquirePosterStream(file)?.source ?: return emptyList()
                videos().thumbnailsOfStream(file.name, NonClosingByteSource(stream), timestampsMillis, maxWidth)
            } else {
                videos().thumbnailsOf(file.path, timestampsMillis, maxWidth)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }

    // Commits a user-selected preview frame to in-memory cache, disk poster cache, and Drive sync
    fun commitPoster(file: NoteeAttachedFile, atMillis: Long, poster: VideoPoster?) {
        val target = atMillis.coerceAtLeast(0L)
        val prefix = "${file.playbackKey}@"
        posters.keys.filter { it.startsWith(prefix) }.forEach { posters.remove(it) }
        if (poster != null) {
            val width = roundedPosterWidth(poster.picture?.width ?: 640)
            posters["${file.playbackKey}@$width@$target"] = poster
            val cardWidth = roundedPosterWidth(640)
            if (cardWidth != width) posters["${file.playbackKey}@$cardWidth@$target"] = poster
            while (posters.size > POSTERS_KEPT) posters.remove(posters.keys.first())
        }
        lastDiskPosterMillis[file.name] = target
        pendingCommittedPosterMillis[file.name] = target
        posterVersionFlow.value += 1
        scope.launch {
            val resolved = withContext(Dispatchers.Default) {
                runCatching {
                    val sealedUuid = sealedContainerUuidOf(file)
                    val resolvedPoster = poster ?: runCatching {
                        if (file.path.isEmpty()) {
                            if (!canStream(file.name)) return@runCatching null
                            val oneShot = withContext(IoDispatcher) { openStream?.invoke(file.name, sealedUuid) }
                                ?: return@runCatching null
                            videos().posterOfStream(file.name, oneShot, 960, target)
                        } else {
                            videos().posterOf(file.path, 960, target)
                        }
                    }.getOrNull() ?: return@runCatching null
                    val picture = resolvedPoster.picture ?: return@runCatching null
                    val jpeg = picture.encodePosterJpeg() ?: return@runCatching null
                    val currentVault = vault()
                    if (sealedUuid != null && currentVault != null) {
                        if (currentVault.saveSealedPoster(sealedUuid, file.name, jpeg, markDirty = true, posterMillis = target) != null) {
                            onSealedPosterSaved?.invoke(sealedUuid, file.name, true)
                        }
                    } else {
                        storage().savePosterFile(file.name, jpeg, posterMillis = target)
                    }
                    resolvedPoster
                }.getOrNull()
            } ?: return@launch
            if (poster == null) {
                val cardWidth = roundedPosterWidth(640)
                posters["${file.playbackKey}@$cardWidth@$target"] = resolved
                while (posters.size > POSTERS_KEPT) posters.remove(posters.keys.first())
            }
            posterVersionFlow.value += 1
        }
    }

    private suspend fun sealedContainerUuidOf(file: NoteeAttachedFile): String? {
        file.sealedContainerUuid?.let { return it }
        val currentVault = vault() ?: return null
        return if (file.path.isNotEmpty() && currentVault.isSealedPath(file.path)) {
            currentVault.containerUuidOfShownPath(file.path)
        } else if (file.path.isEmpty()) {
            currentSealedContainerUuid()
        } else null
    }

    private fun isSealedAttachment(file: NoteeAttachedFile): Boolean =
        file.path.isNotEmpty() && vault()?.isSealedPath(file.path) == true

    private fun persistPosterPicture(
        file: NoteeAttachedFile,
        picture: ImageBitmap,
        atMillis: Long,
        lastKnown: Long?,
    ) {
        val currentVaultAtCall = vault()
        val pathWasSealed = isSealedAttachment(file)
        scope.launch(Dispatchers.Default) {
            runCatching {
                val currentVault = vault() ?: currentVaultAtCall
                val sealedUuid = sealedContainerUuidOf(file)
                val wasSealed = pathWasSealed || sealedUuid != null
                if (wasSealed) {
                    if (sealedUuid != null && currentVault != null) {
                        val existed = currentVault.hasSealedPoster(sealedUuid, file.name)
                        val diskMs = if (existed) currentVault.sealedPosterMillisOf(sealedUuid, file.name) else null
                        val alreadyUpToDate = existed && (diskMs == atMillis || (atMillis == 0L && diskMs == null && lastKnown == null))
                        if (!alreadyUpToDate) {
                            val replaceRemote = existed || atMillis > 0L
                            picture.encodePosterJpeg()?.let { jpeg ->
                                if (currentVault.saveSealedPoster(sealedUuid, file.name, jpeg, markDirty = replaceRemote, posterMillis = atMillis) != null) {
                                    onSealedPosterSaved?.invoke(sealedUuid, file.name, replaceRemote)
                                    if (existed) posterVersionFlow.value += 1
                                }
                            }
                        }
                    }
                } else {
                    val store = storage()
                    val existed = store.posterFileExists(file.name)
                    val diskMs = if (existed) store.posterMillisOf(file.name) else null
                    val alreadyUpToDate = existed && (diskMs == atMillis || (atMillis == 0L && diskMs == null && lastKnown == null))
                    if (!alreadyUpToDate) {
                        picture.encodePosterJpeg()?.let { jpeg ->
                            store.savePosterFile(file.name, jpeg, posterMillis = atMillis)
                            if (existed) posterVersionFlow.value += 1
                        }
                    }
                }
            }
        }
    }

    // The system's player shows the video full window: the one of the pane stops first
    fun openFullWindow(file: NoteeAttachedFile) {
        stop()
        open(file)
    }

    fun open(file: NoteeAttachedFile) {
        scope.launch { if (isOnTheDevice(file.path)) openOutside(file.path) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (clamped > 0f) {
            lastNonZeroVolume = clamped
            audioFlow.value = audioFlow.value.copy(volume = clamped, isMuted = false)
        } else {
            audioFlow.value = audioFlow.value.copy(volume = lastNonZeroVolume, isMuted = true)
        }
        sound?.let(::applyAudio)
    }

    fun toggleMute() {
        val currentAudio = audioFlow.value
        if (currentAudio.isMuted || currentAudio.volume <= 0f) {
            audioFlow.value = currentAudio.copy(volume = lastNonZeroVolume.coerceIn(0.05f, 1f), isMuted = false)
        } else {
            audioFlow.value = currentAudio.copy(isMuted = true)
        }
        sound?.let(::applyAudio)
    }

    fun toggleLoop() {
        val nextLoop = !audioFlow.value.isLooping
        audioFlow.value = audioFlow.value.copy(isLooping = nextLoop)
        sound?.let { target ->
            if (target !is Video) target.setLooping(nextLoop)
        }
    }

    fun seek(file: NoteeAttachedFile, positionMillis: Long) {
        val current = sound
        val played = playbackFlow.value?.takeIf { it.matches(file) }
        if (current != null && played != null) {
            val target = positionMillis.coerceIn(0L, current.durationMillis.coerceAtLeast(0L))
            current.seekTo(target)
            playbackFlow.value = played.copy(positionMillis = target)
            return
        }
        if (file.path.isNotEmpty()) loadAndPlay(file, seekToMillis = positionMillis)
    }

    fun pause() {
        val current = sound ?: return
        val played = playbackFlow.value ?: return
        if (played.isLoading) {
            stop()
            return
        }
        if (current.isPlaying) {
            pausedByUser = true
            current.pause()
            follow(played.path, played.storedName, current)
        }
    }

    fun pauseVideoOnly() {
        val current = sound
        val played = playbackFlow.value
        if (current is Video || played?.video != null || (played != null && isVideo(played.storedName))) {
            pause()
        }
    }

    fun pauseIfPlaying(file: NoteeAttachedFile) {
        val current = sound ?: return
        val played = playbackFlow.value?.takeIf { it.matches(file) } ?: return
        if (current.isPlaying) {
            pausedByUser = true
            current.pause()
            follow(played.path, played.storedName, current)
        }
    }

    fun playOrPause(file: NoteeAttachedFile) {
        val current = sound
        val played = playbackFlow.value?.takeIf { it.matches(file) }
        if (played != null && played.isLoading) return
        // One that played to its end seeks back to 0 and plays again without reloading
        if (current != null && played != null) {
            if (played.hasEnded) {
                pausedByUser = false
                current.seekTo(0L)
                current.play()
                follow(played.path, played.storedName, current)
                return
            } else {
                if (current.isPlaying) {
                    pausedByUser = true
                    current.pause()
                } else {
                    pausedByUser = false
                    current.play()
                }
                follow(played.path, played.storedName, current)
                return
            }
        }
        loadAndPlay(file)
    }

    fun canStream(name: String): Boolean = when {
        isVideo(name) -> videos().supportsStreaming && videos().playsItself(name) && openStream != null
        isAudio(name) -> player().supportsStreaming && player().playsItself(name) && openStream != null
        else -> false
    }

    suspend fun waveformOf(file: NoteeAttachedFile): AudioWaveform? {
        val key = file.playbackKey
        if (key in waveforms) return waveforms.remove(key).also { waveforms[key] = it }
        val isSealed = isSealedAttachment(file) || sealedContainerUuidOf(file) != null
        if (!isSealed) {
            val diskCached = runCatching { storage().readWaveformFile(file.name) }.getOrNull()
            if (diskCached != null) {
                waveforms[key] = diskCached
                if (waveforms.size > WAVEFORMS_KEPT) waveforms.remove(waveforms.keys.first())
                return diskCached
            }
        }
        if (file.path.isEmpty()) {
            if (platformIsWeb() || isSealed || openStream == null || !player().playsItself(file.name)) return null
            if (file.sizeBytes != null && file.sizeBytes!! > MAX_REMOTE_WAVEFORM_BYTES) return null
            if (file.name in failedRemoteWaveforms) return null
            return remoteWaveformPermits.withPermit {
                if (key in waveforms) return@withPermit waveforms.remove(key).also { waveforms[key] = it }
                val diskCached = runCatching { storage().readWaveformFile(file.name) }.getOrNull()
                if (diskCached != null) {
                    waveforms[key] = diskCached
                    if (waveforms.size > WAVEFORMS_KEPT) waveforms.remove(waveforms.keys.first())
                    return@withPermit diskCached
                }
                if (file.name in failedRemoteWaveforms) return@withPermit null
                val streamProvider = openStream
                var sourceMissing = false
                val extracted = withContext(IoDispatcher) {
                    val source = runCatching { streamProvider.invoke(file.name, null) }.getOrNull()
                    if (source == null) {
                        sourceMissing = true
                        return@withContext null
                    }
                    val tempPath = try {
                        storage().writeScratchMediaCopy(file.name, source, MAX_REMOTE_WAVEFORM_BYTES)
                    } finally {
                        withContext(NonCancellable) { runCatching { source.close() } }
                    } ?: return@withContext null
                    try {
                        runCatching { player().waveformOf(tempPath) }.getOrNull()?.also { wf ->
                            runCatching { storage().saveWaveformFile(file.name, wf) }
                        }
                    } finally {
                        withContext(NonCancellable) { runCatching { storage().deleteFile(tempPath) } }
                    }
                }
                if (extracted != null) {
                    waveforms[key] = extracted
                    if (waveforms.size > WAVEFORMS_KEPT) waveforms.remove(waveforms.keys.first())
                } else if (!sourceMissing) {
                    failedRemoteWaveforms += file.name
                }
                extracted
            }
        }
        val computed = withContext(IoDispatcher) {
            runCatching { player().waveformOf(file.path) }.getOrNull()
        }
        waveforms[key] = computed
        if (waveforms.size > WAVEFORMS_KEPT) waveforms.remove(waveforms.keys.first())
        if (computed != null && !isSealed) {
            scope.launch(IoDispatcher) {
                runCatching { storage().saveWaveformFile(file.name, computed) }
            }
        }
        return computed
    }

    fun playOrPauseStream(file: NoteeAttachedFile, sealedContainerUuid: String?) {
        val key = file.playbackKey
        val current = sound
        val played = playbackFlow.value?.takeIf { it.matches(file) }
        if (played != null && played.isLoading) return
        if (current != null && played != null) {
            if (played.hasEnded) {
                pausedByUser = false
                current.seekTo(0L)
                current.play()
                follow(played.path, played.storedName, current)
                return
            } else {
                if (current.isPlaying) {
                    pausedByUser = true
                    current.pause()
                } else {
                    pausedByUser = false
                    current.play()
                }
                follow(played.path, played.storedName, current)
                return
            }
        }
        stop()
        val mine = request
        if (!canStream(file.name)) {
            onStreamFallback?.invoke(file)
            return
        }
        onActiveMediaChanged(file.name)
        playbackFlow.value = NoteePlayback(key, isPlaying = false, positionMillis = 0, durationMillis = 0, isLoading = true, storedName = file.name)
        scope.launch {
            var openError: Throwable? = null
            val source = withContext(IoDispatcher) {
                try {
                    openStream?.invoke(file.name, sealedContainerUuid)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    openError = t
                    null
                }
            }
            if (mine != request) {
                runCatching { source?.close() }
                return@launch
            }
            if (source == null) {
                AppDiagnostics.recordError(
                    tag = "video",
                    event = "stream_open_null",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} sealed=${sealedContainerUuid != null}",
                    throwable = openError,
                )
                onActiveMediaChanged(null)
                playbackFlow.value = null
                val damaged = sealedContainerUuid != null && vault()?.let { v ->
                    val set = v.damagedFiles.value[sealedContainerUuid].orEmpty()
                    file.name in set || (uuidPartOf(file.name)?.let { it in set } == true)
                } == true
                if (damaged) {
                    say(Res.string.snackbar_attachment_open_failed)
                } else {
                    onStreamFallback?.invoke(file)
                }
                return@launch
            }
            val isSound = isAudio(file.name)
            val loaded = try {
                if (isSound) player().loadStream(file.name, source) else videos().loadStream(file.name, source)
            } catch (e: CancellationException) {
                runCatching { source.close() }
                throw e
            } catch (e: Throwable) {
                AppDiagnostics.recordError(
                    tag = if (isSound) "audio" else "video",
                    event = "stream_load_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} sealed=${sealedContainerUuid != null}",
                    throwable = e,
                )
                runCatching { source.close() }
                if (mine == request) {
                    onActiveMediaChanged(null)
                    playbackFlow.value = null
                    onStreamFallback?.invoke(file)
                }
                return@launch
            }
            if (mine != request) return@launch loaded.release()
            sound = loaded
            applyAudio(loaded)
            pausedByUser = false
            loaded.play()
            if (loaded is Video) {
                var posterDone = alreadyHasPoster(file.name, sealedContainerUuid)
                var captureTries = 0
                follow(key, file.name, loaded) {
                    if (!posterDone && captureTries++ < 20) {
                        posterDone = captureStreamPoster(file.name, sealedContainerUuid, loaded)
                    }
                }
            } else {
                follow(key, file.name, loaded)
            }
        }
    }

    private suspend fun alreadyHasPoster(storedName: String, sealedContainerUuid: String?): Boolean {
        if (sealedContainerUuid != null) {
            return vault()?.hasSealedPoster(sealedContainerUuid, storedName) == true
        }
        return runCatching { storage().posterFileExists(storedName) }.getOrDefault(false)
    }

    private suspend fun captureStreamPoster(
        storedName: String,
        sealedContainerUuid: String?,
        video: Video,
    ): Boolean {
        if (alreadyHasPoster(storedName, sealedContainerUuid)) return true
        val bitmap = runCatching { video.captureCurrentFrame() }.getOrNull() ?: return false
        scope.launch(Dispatchers.Default) {
            runCatching {
                val jpeg = bitmap.encodePosterJpeg() ?: return@runCatching
                if (sealedContainerUuid != null) {
                    val v = vault() ?: return@runCatching
                    if (!v.hasSealedPoster(sealedContainerUuid, storedName)) {
                        if (v.saveSealedPoster(sealedContainerUuid, storedName, jpeg) != null) {
                            onSealedPosterSaved?.invoke(sealedContainerUuid, storedName, false)
                        }
                    }
                } else {
                    val store = storage()
                    if (!store.posterFileExists(storedName)) {
                        store.savePosterFile(storedName, jpeg)
                    }
                }
            }
        }
        return true
    }

    private fun loadAndPlay(file: NoteeAttachedFile, seekToMillis: Long? = null) {
        stop()
        val mine = request
        scope.launch {
            if (!isOnTheDevice(file.path) || mine != request) return@launch
            if (!playsItself(file.name)) return@launch openOutside(file.path)
            val isSound = !isVideo(file.name)
            onActiveMediaChanged(file.name)
            playbackFlow.value = NoteePlayback(file.path, isPlaying = false, positionMillis = 0, durationMillis = 0, isLoading = true, storedName = file.name)
            val loaded = try {
                if (isSound) withContext(IoDispatcher) { player().load(file.path) } else videos().load(file.path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val damaged = damagedSealedFileOf(file.path)
                if (damaged != null) {
                    if (mine == request) {
                        onActiveMediaChanged(null)
                        playbackFlow.value = null
                        say(Res.string.snackbar_attachment_open_failed)
                    }
                    return@launch
                }
                AppDiagnostics.recordError(
                    tag = "media",
                    event = "load_failed_fallback_outside",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} isSound=$isSound sealed=${vault()?.isSealedPath(file.path) == true}",
                    throwable = e,
                )
                // A sound or a video the app cannot read may still play in the system's player,
                // unless the note was left or another file tapped while it tried. A player whose
                // native code does not load, as JavaFX's might on a computer it was never tried
                // on, throws an Error: the pane must not go down with it
                if (mine == request) {
                    onActiveMediaChanged(null)
                    playbackFlow.value = null
                    openOutside(file.path)
                }
                return@launch
            }
            if (mine != request) return@launch loaded.release()
            sound = loaded
            applyAudio(loaded)
            if (seekToMillis != null) {
                loaded.seekTo(seekToMillis.coerceIn(0L, loaded.durationMillis.coerceAtLeast(0L)))
            }
            pausedByUser = false
            loaded.play()
            follow(file.path, file.name, loaded)
        }
    }

    private fun applyAudio(target: Sound) {
        val state = audioFlow.value
        target.setVolume(perceptualVolumeGain(state.volume))
        target.setMuted(state.isMuted)
        target.setLooping(if (target is Video) false else state.isLooping)
    }

    // When its note is left, or the pane goes away
    fun stop() {
        pausedByUser = false
        request++
        ticker?.cancel()
        ticker = null
        sound?.release()
        sound = null
        onActiveMediaChanged(null)
        playbackFlow.value = null
        closePosterSession()
    }

    fun stopVideoOnly() {
        val played = playbackFlow.value
        if (sound is Video || played?.video != null || (played != null && isVideo(played.storedName))) {
            stop()
        }
    }

    // The pane was built again: the sound whose line is gone stops, while keeping playback alive
    // if the same attachment transitioned between stream and local disk during background sync
    fun stopUnlessIn(paths: Set<String>) {
        val playing = playbackFlow.value ?: return
        if (playing.path !in paths && (playing.storedName.isEmpty() || playing.storedName !in paths)) {
            stop()
        }
    }

    fun clearPosters() {
        posters.clear()
        pdfInfos.clear()
        pdfPages.clear()
        pendingCommittedPosterMillis.clear()
        closePosterSession()
    }

    // Shows where the sound is, again and again while it plays
    private fun follow(path: String, storedName: String, playing: Sound, onTick: (suspend () -> Unit)? = null) {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                // Read once: a sound that ends between two reads would stop the ticker with its
                // chip still shown playing
                val isPlaying = playing.isPlaying
                val pos = playing.positionMillis
                val dur = playing.durationMillis
                val endedNaturally = !isPlaying && !pausedByUser
                if (endedNaturally && playing !is Video && audioFlow.value.isLooping) {
                    playing.seekTo(0L)
                    playing.play()
                    playbackFlow.value = NoteePlayback(path, isPlaying = true, positionMillis = 0L, durationMillis = dur, video = null, storedName = storedName)
                    delay(PLAYBACK_TICK_MILLIS)
                    continue
                }
                playbackFlow.value = NoteePlayback(
                    path = path,
                    isPlaying = isPlaying,
                    positionMillis = if (endedNaturally && dur > 0L) dur else pos,
                    durationMillis = dur,
                    video = playing as? Video,
                    storedName = storedName,
                )
                onTick?.invoke()
                if (!isPlaying) break
                delay(PLAYBACK_TICK_MILLIS)
            }
        }
    }

    private suspend fun isOnTheDevice(path: String): Boolean {
        val exists = try {
            val currentVault = vault()
            if (currentVault != null && currentVault.isSealedPath(path)) {
                currentVault.isSealedFilePresent(path)
            } else {
                storage().fileExists(path)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!exists) {
            AppDiagnostics.recordError(
                tag = "media",
                event = "file_missing",
                details = "ext=${AppDiagnostics.safeExtensionOf(path)} sealed=${vault()?.isSealedPath(path) == true}",
            )
            say(Res.string.snackbar_attachment_missing)
        }
        return exists
    }

    private fun damagedSealedFileOf(path: String): Pair<String, String>? {
        val currentVault = vault() ?: return null
        if (!currentVault.isSealedPath(path)) return null
        val cUuid = currentVault.containerUuidOfShownPath(path) ?: return null
        val storedName = path.substringAfterLast('/').substringAfterLast('\\')
        val set = currentVault.damagedFiles.value[cUuid].orEmpty()
        val u = uuidPartOf(storedName)
        return if (storedName in set || (u != null && u in set)) cUuid to storedName else null
    }

    private suspend fun openOutside(path: String) {
        try {
            opener().open(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val currentVault = vault()
            val isSealed = currentVault?.isSealedPath(path) == true
            AppDiagnostics.recordError(
                tag = "opener",
                event = "open_outside_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(path)} sealed=$isSealed",
                throwable = e,
            )
            say(Res.string.snackbar_attachment_open_failed)
        }
    }
}

fun ImageBitmap.encodePosterJpeg(quality: Int = 82): ByteArray? {
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    readArgb(pixels, 0)
    return jpegOf(pixels, width, height, quality)
}

// Maps a 0..1 slider position to linear amplitude gain (x^2: ~-12 dB at 50%, -24 dB at 25%,
// -40 dB at 10%) so perceived loudness scales linearly along the slider instead of bunching
// up near 0%.
internal fun perceptualVolumeGain(slider: Float): Float {
    val clamped = slider.coerceIn(0f, 1f)
    return clamped * clamped
}
