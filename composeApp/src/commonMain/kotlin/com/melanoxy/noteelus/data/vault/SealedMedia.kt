package com.melanoxy.noteelus.data.vault

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.asThreadSafeSource
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.common.FileType

// The files of a note of an encrypted container, as the pane finds them (§3). A picture is given
// by its sealed path, which only Coil's sealed fetcher opens, in memory. On desktop, a video and a
// file for another app are given the same way and opened into open/ when they play or open, while a
// sound is opened into open/ as the pane is built. On Android (streamsMedia), sounds and videos are
// given by their sealed path and streamed chunk by chunk through MediaDataSource without writing
// plaintext copies into open/
class SealedNoteFiles(
    private val vault: ContainerVault,
    val containerUuid: String,
    private val opensMediaIntoFiles: Boolean,
    private val streamsMedia: Boolean = false,
) {
    suspend fun fileOf(storedName: String): PaneFile {
        val shown = vault.shownPathOf(containerUuid, storedName) ?: return PaneFile.NotSealedYet
        return when (FileType.fromExtension(storedName.substringAfterLast('.', ""))) {
            FileType.AUDIO -> when {
                streamsMedia -> PaneFile.At(shown)
                opensMediaIntoFiles -> vault.openedCopyOf(shown)?.let { PaneFile.At(it) } ?: PaneFile.Missing
                else -> PaneFile.Missing
            }
            FileType.VIDEO -> if (streamsMedia || opensMediaIntoFiles) PaneFile.At(shown) else PaneFile.Missing
            else -> PaneFile.At(shown)
        }
    }

    fun posterPathOf(storedName: String): String? = vault.shownPosterPathOf(containerUuid, storedName)

    fun sizeOf(storedName: String): Long? = uuidPartOf(storedName)?.let { uuid ->
        vault.sealedFiles?.let { sf -> sf.size(sf.sealedFileOf(containerUuid, uuid)) }
    }
}

sealed interface PaneFile {
    class At(val path: String) : PaneFile

    // Shown as a file not on this device
    data object Missing : PaneFile

    // The files' job has not sealed it yet: its plain copy serves meanwhile
    data object NotSealedYet : PaneFile
}

// « Ouvrir » in the system's app: a sealed file is opened into open/ first, for as long as its note
// stays open (§1 says what that copy does not protect against)
class SealedFileOpener(internal val opener: FileOpener, private val vault: () -> ContainerVault?) : FileOpener {
    override suspend fun open(path: String) {
        val vault = vault() ?: return opener.open(path)
        opener.open(vault.openedCopyOf(path) ?: throw IllegalStateException("the file does not open"))
    }
}

// The desktop's video player: streams sealed videos chunk by chunk when supported, or opens into open/
class SealedVideoPlayer(internal val player: VideoPlayer, private val vault: () -> ContainerVault?) : VideoPlayer {
    override fun playsItself(name: String) = player.playsItself(name)

    override val supportsStreaming: Boolean get() = player.supportsStreaming

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video =
        player.loadStream(name, source, sourcePath)

    override suspend fun posterOfStream(name: String, source: RandomAccessByteSource, maxWidth: Int, atMillis: Long): VideoPoster? =
        player.posterOfStream(name, source, maxWidth, atMillis)

    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        if (!playsItself(path)) return null
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (!targetVault.isSealedFilePresent(path)) return null
            if (player.supportsStreaming) {
                val reader = targetVault.openSealedFileReader(path) ?: return null
                val storedName = path.substringAfterLast('/').substringAfterLast('\\')
                return player.posterOfStream(storedName, reader.asThreadSafeSource(), maxWidth, atMillis)
            }
            val opened = targetVault.openedCopyOf(path) ?: return null
            return player.posterOf(opened, maxWidth, atMillis)
        }
        return player.posterOf(path, maxWidth, atMillis)
    }

    override suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> = player.thumbnailsOfStream(name, source, timestampsMillis, maxWidth)

    override suspend fun thumbnailsOf(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (!playsItself(path) || timestampsMillis.isEmpty()) return emptyList()
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (!targetVault.isSealedFilePresent(path)) return emptyList()
            if (player.supportsStreaming) {
                val reader = targetVault.openSealedFileReader(path) ?: return emptyList()
                val storedName = path.substringAfterLast('/').substringAfterLast('\\')
                return player.thumbnailsOfStream(storedName, reader.asThreadSafeSource(), timestampsMillis, maxWidth)
            }
            val opened = targetVault.openedCopyOf(path) ?: return emptyList()
            return player.thumbnailsOf(opened, timestampsMillis, maxWidth)
        }
        return player.thumbnailsOf(path, timestampsMillis, maxWidth)
    }

    override suspend fun load(path: String): Video {
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (player.supportsStreaming) {
                val reader = targetVault.openSealedFileReader(path)
                    ?: throw IllegalStateException("the video does not open")
                val storedName = path.substringAfterLast('/').substringAfterLast('\\')
                return player.loadStream(
                    name = storedName,
                    source = reader.asThreadSafeSource(),
                    sourcePath = targetVault.sealedFilePathOf(path),
                )
            }
            val opened = targetVault.openedCopyOf(path) ?: throw IllegalStateException("the video does not open")
            return player.load(opened)
        }
        return player.load(path)
    }
}

// Plays and analyzes sealed audio files: streams chunk-by-chunk when supported, or opens into open/
class SealedSoundPlayer(internal val player: SoundPlayer, private val vault: () -> ContainerVault?) : SoundPlayer {
    override fun playsItself(name: String) = player.playsItself(name)

    override val supportsStreaming: Boolean get() = player.supportsStreaming

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Sound =
        player.loadStream(name, source, sourcePath)

    override suspend fun load(path: String): Sound {
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            if (player.supportsStreaming) {
                val reader = targetVault.openSealedFileReader(path)
                    ?: throw IllegalStateException("the sound does not open")
                val storedName = path.substringAfterLast('/').substringAfterLast('\\')
                return player.loadStream(
                    name = storedName,
                    source = reader.asThreadSafeSource(),
                    sourcePath = targetVault.sealedFilePathOf(path),
                )
            }
            val opened = targetVault.openedCopyOf(path) ?: throw IllegalStateException("the sound does not open")
            return player.load(opened)
        }
        return player.load(path)
    }

    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? {
        if (!playsItself(path)) return null
        val targetVault = vault()
        if (targetVault != null && targetVault.isSealedPath(path)) {
            val opened = targetVault.openedCopyOf(path) ?: return null
            return player.waveformOf(opened, buckets)
        }
        return player.waveformOf(path, buckets)
    }
}
