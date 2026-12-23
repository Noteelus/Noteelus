package com.melanoxy.noteelus.data.services

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.core.platform.letGoOfMacVideos
import com.melanoxy.noteelus.data.notes.vault.SealedVideoPlayer
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.testing.core.stored
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MacAvVideoPlayerTest {

    private val folder = Files.createTempDirectory("mac-av-videos").toFile()
    private val player = MacAvVideoPlayer()

    @AfterTest
    fun cleanUp() {
        letGoOfMacVideos()
        folder.deleteRecursively()
    }

    private fun copied(resource: String): File {
        val bytes = checkNotNull(MacAvVideoPlayerTest::class.java.getResourceAsStream("/$resource")) {
            "Missing resource /$resource"
        }.readBytes()
        return File(folder, File(resource).name).apply { writeBytes(bytes) }
    }

    private fun isBlue(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return b > 150 && r < 100 && g < 150
    }

    @Test
    fun nativeLibraryLoadsPosterDecodesPortraitAndStreamsEncrypted() = runBlocking<Unit> {
        if (PlatformUtil.current != Platform.MacOS) return@runBlocking
        assertTrue(MacAvVideoPlayer.isAvailable, "AVFoundation dylib must load on macOS")

        val videoFile = copied("selftest/video.mp4")
        val poster = assertNotNull(player.posterOf(videoFile.path, 64))
        assertEquals(64 to 36, poster.width to poster.height)
        assertTrue(poster.durationMillis in 900..1_100, "${poster.durationMillis} ms")
        val picMap = assertNotNull(poster.picture).toPixelMap()
        assertEquals(64 to 36, picMap.width to picMap.height)
        assertTrue(isBlue(picMap[32, 18].toArgb()))

        val portrait = copied("videos/portrait.mp4")
        val pPoster = assertNotNull(player.posterOf(portrait.path, 640))
        assertEquals(36 to 64, pPoster.width to pPoster.height)
        val pMap = assertNotNull(pPoster.picture).toPixelMap()
        assertEquals(36 to 64, pMap.width to pMap.height)
        assertTrue(pMap[18, 2].toArgb().let { (it and 0xFF) < 60 && (it shr 16 and 0xFF) < 60 }, "black at top")
        assertTrue(pMap[18, 62].toArgb().let { (it and 0xFF) > 190 && (it shr 16 and 0xFF) > 190 }, "white at bottom")

        val loaded = player.load(videoFile.path)
        try {
            assertFalse(loaded.isPlaying)
            assertEquals(64 to 36, loaded.width to loaded.height)
            loaded.play()
            assertTrue(loaded.isPlaying)
            var frame = loaded.captureCurrentFrame()
            var waited = 0
            while (frame == null && waited < 1_000) {
                delay(40)
                waited += 40
                frame = loaded.captureCurrentFrame()
            }
            val frameMap = assertNotNull(frame, "AVPlayerItemVideoOutput must produce frames during play").toPixelMap()
            assertTrue(isBlue(frameMap[frameMap.width / 2, frameMap.height / 2].toArgb()))
            loaded.seekTo(500L)
            assertTrue(loaded.positionMillis in 350L..700L, "seekTo(500) must report target position without snapping back: ${loaded.positionMillis}")
            loaded.pause()
            assertFalse(loaded.isPlaying)
            // Play to end and replay -> must seek to 0 before starting and play cleanly without resetting mid-loop
            loaded.seekTo(900L)
            loaded.play()
            var endWait = 0
            while (loaded.isPlaying && endWait < 1_500) {
                delay(30)
                endWait += 30
            }
            assertFalse(loaded.isPlaying, "video must stop at end")
            loaded.play()
            assertTrue(loaded.isPlaying, "replaying after end must report playing")
            delay(200)
            assertTrue(loaded.isPlaying, "video must continue playing cleanly after loop restart")
        } finally {
            loaded.release()
        }

        val portraitLoaded = player.load(portrait.path)
        try {
            assertEquals(36 to 64, portraitLoaded.width to portraitLoaded.height)
            portraitLoaded.play()
            var pFrame = portraitLoaded.captureCurrentFrame()
            var waited = 0
            while (pFrame == null && waited < 1_000) {
                delay(40)
                waited += 40
                pFrame = portraitLoaded.captureCurrentFrame()
            }
            val pfMap = assertNotNull(pFrame).toPixelMap()
            assertEquals(36 to 64, pfMap.width to pfMap.height)
            assertTrue(pfMap[18, 2].toArgb().let { (it and 0xFF) < 60 && (it shr 16 and 0xFF) < 60 }, "live frame black at top")
            assertTrue(pfMap[18, 62].toArgb().let { (it and 0xFF) > 190 && (it shr 16 and 0xFF) > 190 }, "live frame white at bottom")
        } finally {
            portraitLoaded.release()
        }

        // Progressive HTTP Range stream directly from RandomAccessByteSource + Encrypted SealedVideoPlayer
        val videoBytes = videoFile.readBytes()
        fun byteSource() = object : RandomAccessByteSource {
            override val size: Long = videoBytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= videoBytes.size || length <= 0) return -1
                val count = minOf(length, videoBytes.size - position.toInt())
                videoBytes.copyInto(buffer, destinationOffset = offset, startIndex = position.toInt(), endIndex = position.toInt() + count)
                return count
            }
            override fun close() {}
        }

        val streamPoster = assertNotNull(player.posterOfStream("video.mp4", byteSource(), 64))
        assertEquals(64 to 36, streamPoster.width to streamPoster.height)

        val streamVideo = player.loadStream("video.mp4", byteSource())
        try {
            assertEquals(64 to 36, streamVideo.width to streamVideo.height)
        } finally {
            streamVideo.release()
        }

        VaultFixture().use { app ->
            val boxId = app.container("Coffre")
            val noteId = app.note(NotePlace.Container(boxId), "VideoNote", "Clip")
            app.encrypt(boxId)
            val containerUuid = checkNotNull(app.database.sealedDao().container(boxId)).uuid
            val stored = checkNotNull(app.vault.sealNewFile(noteId, "clip.mp4", videoBytes))
            val shownPath = checkNotNull(app.vault.shownPathOf(containerUuid, stored))
            val sealedPlayer = SealedVideoPlayer(player) { app.vault }
            val sealedPoster = assertNotNull(sealedPlayer.posterOf(shownPath, 64))
            assertEquals(64 to 36, sealedPoster.width to sealedPoster.height)
            val sealedLoaded = sealedPlayer.load(shownPath)
            sealedLoaded.release()
            assertTrue(app.files.openContainers().isEmpty(), "SealedVideoPlayer(MacAvVideoPlayer) must never write to open/")
        }
    }

    @Test
    fun missingLocalFileReturnsNullPosterWithoutDiagnosticError() = runBlocking<Unit> {
        if (PlatformUtil.current != Platform.MacOS) return@runBlocking
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage)
        try {
            val missingPath = File(folder, "nonexistent.mp4").absolutePath
            assertNull(player.posterOf(missingPath, 64))
            assertTrue(player.thumbnailsOf(missingPath, listOf(0L, 500L), 64).isEmpty())
            assertTrue(
                storage.crashLog.none { "poster_failed" in it },
                "Missing local file must not record poster_failed: ${storage.crashLog}",
            )
        } finally {
            AppDiagnostics.reset()
        }
    }

    @Test
    fun delayedVideoTrackWithLeadingEmptyEditDecodesPosterOverFileAndStream() = runBlocking<Unit> {
        if (PlatformUtil.current != Platform.MacOS) return@runBlocking
        assertTrue(MacAvVideoPlayer.isAvailable, "AVFoundation dylib must load on macOS")
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        try {
            val delayedFile = copied("videos/delayed-start.mp4")
            val filePoster = assertNotNull(
                player.posterOf(delayedFile.path, 64, atMillis = 0L),
                "File poster must decode past leading empty edit without AVErrorNoImageAtTime",
            )
            assertEquals(64 to 36, filePoster.width to filePoster.height)
            val fileMap = assertNotNull(filePoster.picture).toPixelMap()
            assertTrue(isBlue(fileMap[fileMap.width / 2, fileMap.height / 2].toArgb()))

            val delayedBytes = delayedFile.readBytes()
            val streamSource = object : RandomAccessByteSource {
                override val size: Long = delayedBytes.size.toLong()
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                    if (position >= delayedBytes.size || length <= 0) return -1
                    val count = minOf(length, delayedBytes.size - position.toInt())
                    delayedBytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                    return count
                }
                override fun close() {}
            }
            val streamPoster = assertNotNull(
                player.posterOfStream("delayed-start.mp4", streamSource, 64, atMillis = 0L),
                "Stream poster must decode past leading empty edit without AVErrorNoImageAtTime",
            )
            assertEquals(64 to 36, streamPoster.width to streamPoster.height)
            val streamMap = assertNotNull(streamPoster.picture).toPixelMap()
            assertTrue(isBlue(streamMap[streamMap.width / 2, streamMap.height / 2].toArgb()))
            assertTrue(
                storage.crashLog.none { "poster_failed" in it },
                "Delayed-start MP4 must not record poster_failed: ${storage.crashLog}",
            )
        } finally {
            AppDiagnostics.reset()
        }
    }

    @Test
    fun onlineOnlyEvictedSealedVideoSkipsPosterWithoutOpenReaderMissing() = runBlocking<Unit> {
        if (PlatformUtil.current != Platform.MacOS) return@runBlocking
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        try {
            VaultFixture().use { app ->
                val boxId = app.container("Coffre")
                val noteId = app.note(NotePlace.Container(boxId), "VideoNote", "Clip")
                app.encrypt(boxId)
                val containerUuid = checkNotNull(app.database.sealedDao().container(boxId)).uuid
                val videoBytes = copied("selftest/video.mp4").readBytes()
                val stored = checkNotNull(app.vault.sealNewFile(noteId, "clip.mp4", videoBytes))
                val fileUuid = stored.substringBefore('.')
                val staleShownPath = checkNotNull(app.vault.shownPathOf(containerUuid, stored))

                // Simulate Drive eviction to online-only while UI still holds staleShownPath
                app.files.markOnlineOnly(containerUuid, listOf(fileUuid))
                app.files.delete(app.files.sealedFileOf(containerUuid, fileUuid))

                val sealedPlayer = SealedVideoPlayer(player) { app.vault }
                assertNull(sealedPlayer.posterOf(staleShownPath, 64))
                assertTrue(sealedPlayer.thumbnailsOf(staleShownPath, listOf(0L, 500L), 64).isEmpty())
                assertTrue(
                    storage.crashLog.none { "open_reader_missing" in it },
                    "Evicted online-only sealed video must not log open_reader_missing: ${storage.crashLog}",
                )
            }
        } finally {
            AppDiagnostics.reset()
        }
    }
}
