package com.melanoxy.noteelus.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.feature.editor.composition.AttachmentActions
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_attachment_open_failed
import org.jetbrains.compose.resources.StringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttachmentActionsTest {

    private class FakeSoundPlayer : SoundPlayer {
        override fun playsItself(name: String): Boolean = false
        override suspend fun load(path: String): Sound = error("unused")
    }

    @Test
    fun damagedSealedVideoShowsErrorWithoutOutsideFallbackOrNoise() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                val noteId = fixture.note(NotePlace.Container(containerId), "N", "T")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val storedName = checkNotNull(fixture.vault.sealNewFile(noteId, "video.mp4", ByteArray(1024) { 1 }))
                val fileUuid = storedName.substringBefore('.')
                val corrupted = ByteArray(128) { 0x55 }
                fixture.files.writeWhole(fixture.files.sealedFileOf(containerUuid, fileUuid)) { sink ->
                    sink.write(corrupted, 0, corrupted.size)
                }
                val shownPath = fixture.files.shownPath(containerUuid, storedName)

                val openerCalls = AtomicInteger(0)
                val saidResource = AtomicReference<StringResource?>(null)

                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = {
                        object : FileOpener {
                            override suspend fun open(path: String) {
                                openerCalls.incrementAndGet()
                            }
                        }
                    },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                            override suspend fun load(path: String): Video {
                                fixture.vault.openSealedFileReader(path)
                                    ?: throw IOException("sealed media cannot be opened")
                                error("expected damaged reader to fail")
                            }
                        }
                    },
                    say = { saidResource.set(it) },
                    vault = { fixture.vault },
                )

                actions.playOrPause(
                    NoteeAttachedFile(
                        alt = "vid",
                        name = storedName,
                        path = shownPath,
                        hasIgnoredAttributes = false,
                    )
                )

                withTimeout(5_000) {
                    while (saidResource.get() == null) delay(10)
                }

                assertEquals(Res.string.snackbar_attachment_open_failed, saidResource.get())
                assertEquals(0, openerCalls.get())
                assertNull(actions.playback.value)

                val log = storage.crashLog.joinToString("")
                assertTrue(log.contains("[vault] open_reader_damaged"), "Expected [vault] open_reader_damaged in:\n$log")
                assertFalse(log.contains("load_failed_fallback_outside"), "Unexpected load_failed_fallback_outside in:\n$log")
                assertFalse(log.contains("opened_copy_damaged"), "Unexpected opened_copy_damaged in:\n$log")
                assertFalse(log.contains("open_outside_failed"), "Unexpected open_outside_failed in:\n$log")
            }
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun undamagedVideoLoadFailureStillFallsBackToOpenOutside() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val path = "${storage.getStoragePath()}/clip.mp4"
            storage.files[path] = byteArrayOf(1, 2, 3)

            val openerCalls = AtomicInteger(0)
            val saidResource = AtomicReference<StringResource?>(null)

            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = {
                    object : FileOpener {
                        override suspend fun open(openPath: String) {
                            openerCalls.incrementAndGet()
                        }
                    }
                },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun load(loadPath: String): Video {
                            throw IOException("unsupported codec")
                        }
                    }
                },
                say = { saidResource.set(it) },
            )

            actions.playOrPause(
                NoteeAttachedFile(
                    alt = "clip",
                    name = "clip.mp4",
                    path = path,
                    hasIgnoredAttributes = false,
                )
            )

            withTimeout(5_000) {
                while (openerCalls.get() < 1) delay(10)
            }

            assertEquals(1, openerCalls.get())
            assertNull(saidResource.get())

            val log = storage.crashLog.joinToString("")
            assertTrue(log.contains("load_failed_fallback_outside"), "Expected load_failed_fallback_outside in:\n$log")
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun closePosterSessionDoesNotCloseNewlyOpenedPosterStream() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val openCount = AtomicInteger(0)
            val closedSources = CopyOnWriteArrayList<Int>()
            val onlineFile = NoteeAttachedFile(
                alt = "clip",
                name = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4",
                path = "",
                hasIgnoredAttributes = false,
            )

            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override val supportsStreaming: Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun posterOfStream(
                            name: String,
                            source: RandomAccessByteSource,
                            maxWidth: Int,
                            atMillis: Long,
                        ): VideoPoster {
                            val buf = ByteArray(1)
                            assertTrue(source.readAt(0L, buf, 0, 1) == 1)
                            source.close() // NonClosingByteSource must keep underlying stream alive
                            return VideoPoster(ImageBitmap(8, 8), 8, 8, 10_000L)
                        }
                        override suspend fun load(path: String): Video = error("unused")
                    }
                },
                say = {},
                openStream = { _, _ ->
                    val id = openCount.incrementAndGet()
                    val closed = AtomicBoolean(false)
                    object : RandomAccessByteSource {
                        override val size: Long = 16L
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                            check(!closed.get()) { "stream #$id was closed prematurely" }
                            buffer[offset] = 7
                            return 1
                        }
                        override fun close() {
                            if (closed.compareAndSet(false, true)) closedSources += id
                        }
                    }
                },
            )

            // Simulate stop() calling closePosterSession() immediately before picker mounts posterAt()
            actions.closePosterSession()
            val first = actions.posterAt(onlineFile, 640, 100L)
            assertTrue(first != null)
            delay(50) // let queued closePosterSession coroutine execute
            val second = actions.posterAt(onlineFile, 640, 200L)
            assertTrue(second != null)
            assertEquals(1, openCount.get(), "poster stream should be reused across scrub steps")
            assertTrue(closedSources.isEmpty(), "old closePosterSession must not close newly opened stream")

            actions.closePosterSession()
            withTimeout(2_000) {
                while (closedSources.isEmpty()) delay(10)
            }
            assertEquals(listOf(1), closedSources.toList())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun localSealedVideoScrubbingAndThumbnailsReuseSingleSealedStream() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                val noteId = fixture.note(NotePlace.Container(containerId), "N", "T")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val storedName = checkNotNull(fixture.vault.sealNewFile(noteId, "video.mp4", ByteArray(2048) { (it % 127).toByte() }))
                val shownPath = checkNotNull(fixture.vault.shownPathOf(containerUuid, storedName))
                val file = NoteeAttachedFile(alt = "vid", name = storedName, path = shownPath, hasIgnoredAttributes = false)

                val streamPosterCalls = AtomicInteger(0)
                val streamThumbCalls = AtomicInteger(0)
                val nonStreamPosterCalls = AtomicInteger(0)
                val seenStreamSizes = CopyOnWriteArrayList<Long>()

                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override val supportsStreaming: Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
                                nonStreamPosterCalls.incrementAndGet()
                                return null
                            }
                            override suspend fun posterOfStream(
                                name: String,
                                source: RandomAccessByteSource,
                                maxWidth: Int,
                                atMillis: Long,
                            ): VideoPoster {
                                streamPosterCalls.incrementAndGet()
                                seenStreamSizes += source.size
                                val buf = ByteArray(4)
                                assertTrue(source.readAt(0L, buf, 0, 4) == 4)
                                source.close()
                                return VideoPoster(ImageBitmap(8, 8), 8, 8, 5_000L)
                            }
                            override suspend fun thumbnailsOfStream(
                                name: String,
                                source: RandomAccessByteSource,
                                timestampsMillis: List<Long>,
                                maxWidth: Int,
                            ): List<ImageBitmap?> {
                                streamThumbCalls.incrementAndGet()
                                val buf = ByteArray(4)
                                assertTrue(source.readAt(128L, buf, 0, 4) == 4)
                                source.close()
                                return timestampsMillis.map { ImageBitmap(4, 4) }
                            }
                            override suspend fun load(path: String): Video = error("unused")
                        }
                    },
                    say = {},
                    vault = { fixture.vault },
                )

                assertTrue(actions.posterAt(file, 640, 0L) != null)
                assertTrue(actions.posterAt(file, 640, 1_000L) != null)
                val thumbs = actions.thumbnailsOf(file, listOf(0L, 1_000L, 2_000L), 160)
                assertEquals(3, thumbs.size)
                assertEquals(2, streamPosterCalls.get())
                assertEquals(1, streamThumbCalls.get())
                assertEquals(0, nonStreamPosterCalls.get())
                assertEquals(listOf(2048L, 2048L), seenStreamSizes.toList())
                assertTrue(fixture.files.openContainers().isEmpty(), "local sealed scrubbing must never write plaintext to open/")
                actions.closePosterSession()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun commitPosterOnSealedVideoWithoutLocalPosterStillSetsReplaceTrue() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                val noteId = fixture.note(NotePlace.Container(containerId), "N", "T")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val storedName = checkNotNull(fixture.vault.sealNewFile(noteId, "video.mp4", ByteArray(256) { 1 }))
                val shownPath = checkNotNull(fixture.vault.shownPathOf(containerUuid, storedName))
                assertFalse(fixture.vault.hasSealedPoster(containerUuid, storedName))

                val savedCalls = CopyOnWriteArrayList<Triple<String, String, Boolean>>()
                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                            override suspend fun load(path: String): Video = error("unused")
                        }
                    },
                    say = {},
                    vault = { fixture.vault },
                    onSealedPosterSaved = { cUuid, name, replace ->
                        savedCalls += Triple(cUuid, name, replace)
                    },
                )

                val file = NoteeAttachedFile(alt = "vid", name = storedName, path = shownPath, hasIgnoredAttributes = false)
                actions.commitPoster(file, 15_000L, VideoPoster(ImageBitmap(8, 8), 8, 8, 30_000L))

                withTimeout(2_000) {
                    while (savedCalls.isEmpty()) delay(10)
                }
                assertEquals(listOf(Triple(containerUuid, storedName, true)), savedCalls.toList())
                assertTrue(fixture.vault.hasSealedPoster(containerUuid, storedName))
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun posterAtInvalidatesBrokenCachedStreamAndRetriesOnce() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val openCount = AtomicInteger(0)
            val closedIds = CopyOnWriteArrayList<Int>()
            val onlineFile = NoteeAttachedFile(
                alt = "clip",
                name = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4",
                path = "",
                hasIgnoredAttributes = false,
            )

            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override val supportsStreaming: Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun posterOfStream(
                            name: String,
                            source: RandomAccessByteSource,
                            maxWidth: Int,
                            atMillis: Long,
                        ): VideoPoster {
                            val buf = ByteArray(1)
                            source.readAt(atMillis, buf, 0, 1)
                            return VideoPoster(ImageBitmap(8, 8), 8, 8, 10_000L)
                        }
                        override suspend fun load(path: String): Video = error("unused")
                    }
                },
                say = {},
                openStream = { _, _ ->
                    val id = openCount.incrementAndGet()
                    object : RandomAccessByteSource {
                        override val size: Long = 10_000L
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                            if (id == 1 && position >= 500L) throw IOException("stream #1 broke")
                            buffer[offset] = id.toByte()
                            return 1
                        }
                        override fun close() {
                            closedIds += id
                        }
                    }
                },
            )

            val first = actions.posterAt(onlineFile, 640, 100L)
            assertTrue(first?.picture != null)
            assertEquals(1, openCount.get())

            // Reused stream #1 fails at position 500 -> invalidated and retried once with fresh stream #2
            val second = actions.posterAt(onlineFile, 640, 500L)
            assertTrue(second?.picture != null)
            assertEquals(2, openCount.get())
            assertTrue(1 in closedIds, "broken cached stream #1 must be closed")

            actions.closePosterSession()
            withTimeout(2_000) {
                while (2 !in closedIds) delay(10)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun posterAtInvalidatesBrokenFreshStreamSoNextCallReopens() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val openCount = AtomicInteger(0)
            val closedIds = CopyOnWriteArrayList<Int>()
            val onlineFile = NoteeAttachedFile(
                alt = "clip",
                name = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4",
                path = "",
                hasIgnoredAttributes = false,
            )

            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override val supportsStreaming: Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun posterOfStream(
                            name: String,
                            source: RandomAccessByteSource,
                            maxWidth: Int,
                            atMillis: Long,
                        ): VideoPoster {
                            val buf = ByteArray(1)
                            source.readAt(0L, buf, 0, 1)
                            return VideoPoster(ImageBitmap(8, 8), 8, 8, 10_000L)
                        }
                        override suspend fun load(path: String): Video = error("unused")
                    }
                },
                say = {},
                openStream = { _, _ ->
                    val id = openCount.incrementAndGet()
                    object : RandomAccessByteSource {
                        override val size: Long = 10_000L
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                            if (id == 1) throw IOException("fresh stream #1 failed")
                            buffer[offset] = 7
                            return 1
                        }
                        override fun close() {
                            closedIds += id
                        }
                    }
                },
            )

            assertNull(actions.posterAt(onlineFile, 640, 0L))
            assertEquals(1, openCount.get())
            assertTrue(1 in closedIds, "broken fresh stream #1 must be invalidated and closed")

            val second = actions.posterAt(onlineFile, 640, 0L)
            assertTrue(second?.picture != null)
            assertEquals(2, openCount.get(), "next call must reopen instead of reusing broken stream #1")

            actions.closePosterSession()
            withTimeout(2_000) {
                while (2 !in closedIds) delay(10)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun posterAtLogsAnEncryptedVideoFailureWithNoDetails() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { true }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val onlineEncryptedFile = NoteeAttachedFile(
                    alt = "clip",
                    name = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4",
                    path = "",
                    hasIgnoredAttributes = false,
                )

                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override val supportsStreaming: Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                            override suspend fun posterOfStream(
                                name: String,
                                source: RandomAccessByteSource,
                                maxWidth: Int,
                                atMillis: Long,
                            ): VideoPoster = throw IOException("decode failed")
                            override suspend fun load(path: String): Video = error("unused")
                        }
                    },
                    say = {},
                    vault = { fixture.vault },
                    currentSealedContainerUuid = { containerUuid },
                    openStream = { _, _ ->
                        object : RandomAccessByteSource {
                            override val size: Long = 10_000L
                            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = 0
                            override fun close() = Unit
                        }
                    },
                )

                assertNull(actions.posterAt(onlineEncryptedFile, 640, 25_000L))
                assertTrue(
                    storage.crashLog.any {
                        "poster_scrub_failed" in it && "sealed=" !in it && "decode failed" !in it
                    },
                    "Expected poster_scrub_failed without its details nor its message, got: ${storage.crashLog}",
                )
            }
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun staleEvictedSealedVideoPathSkipsLocalPosterAndFallsBackToStreamOnScrubWithoutOpenReaderMissing() = runBlocking {
        val storage = InMemoryFileStorageManager()
        AppDiagnostics.install(storage) { false }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            VaultFixture().use { fixture ->
                val containerId = fixture.container("Vault")
                val noteId = fixture.note(NotePlace.Container(containerId), "N", "T")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid
                val storedName = checkNotNull(fixture.vault.sealNewFile(noteId, "clip.mp4", ByteArray(1024) { 3 }))
                val fileUuid = storedName.substringBefore('.')
                val staleShownPath = checkNotNull(fixture.vault.shownPathOf(containerUuid, storedName))

                // Evict the local sealed file to online-only while NoteeAttachedFile still holds staleShownPath
                fixture.files.markOnlineOnly(containerUuid, listOf(fileUuid))
                fixture.files.delete(fixture.files.sealedFileOf(containerUuid, fileUuid))

                val localPosterCalls = AtomicInteger(0)
                val remoteStreamOpens = AtomicInteger(0)
                val fakePicture = ImageBitmap(4, 4)

                val actions = AttachmentActions(
                    scope = scope,
                    storage = { storage },
                    opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                    player = { FakeSoundPlayer() },
                    videos = {
                        object : VideoPlayer {
                            override fun playsItself(name: String): Boolean = true
                            override val supportsStreaming: Boolean = true
                            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
                                localPosterCalls.incrementAndGet()
                                return null
                            }
                            override suspend fun posterOfStream(
                                name: String,
                                source: RandomAccessByteSource,
                                maxWidth: Int,
                                atMillis: Long,
                            ): VideoPoster = VideoPoster(fakePicture, 640, 360, 10_000L)
                            override suspend fun load(path: String): Video = error("unused")
                        }
                    },
                    say = {},
                    vault = { fixture.vault },
                    currentSealedContainerUuid = { containerUuid },
                    openStream = { _, _ ->
                        remoteStreamOpens.incrementAndGet()
                        object : RandomAccessByteSource {
                            override val size: Long = 1024L
                            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = -1
                            override fun close() = Unit
                        }
                    },
                )

                val staleFile = NoteeAttachedFile(
                    alt = "clip",
                    name = storedName,
                    path = staleShownPath,
                    hasIgnoredAttributes = false,
                )
                assertNull(actions.posterOf(staleFile, 640))
                assertEquals(0, localPosterCalls.get(), "Evicted sealed path must not invoke local posterOf")

                val scrubbed = actions.posterAt(staleFile, 640, 5_000L)
                assertEquals(640 to 360, scrubbed?.width to scrubbed?.height)
                assertEquals(1, remoteStreamOpens.get(), "posterAt on evicted sealed path must fall back to remote stream")
                assertTrue(
                    storage.crashLog.none { "open_reader_missing" in it },
                    "Evicted sealed video must not log open_reader_missing: ${storage.crashLog}",
                )
            }
        } finally {
            scope.cancel()
            AppDiagnostics.reset()
        }
    }

    @Test
    fun posterOfUsesAttachedFileSealedContainerUuidWhenCurrentNoteChanged() = runBlocking {
        val storage = InMemoryFileStorageManager()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val capturedContainerUuid = AtomicReference<String?>("UNSET")
            val fakePicture = ImageBitmap(4, 4)
            val actions = AttachmentActions(
                scope = scope,
                storage = { storage },
                opener = { object : FileOpener { override suspend fun open(path: String) {} } },
                player = { FakeSoundPlayer() },
                videos = {
                    object : VideoPlayer {
                        override fun playsItself(name: String): Boolean = true
                        override val supportsStreaming: Boolean = true
                        override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
                        override suspend fun posterOfStream(
                            name: String,
                            source: RandomAccessByteSource,
                            maxWidth: Int,
                            atMillis: Long,
                        ): VideoPoster = VideoPoster(fakePicture, 640, 360, 10_000L)
                        override suspend fun load(path: String): Video = error("unused")
                    }
                },
                say = {},
                vault = { null },
                currentSealedContainerUuid = { null }, // simulates note switch race
                openStream = { _, containerUuid ->
                    capturedContainerUuid.set(containerUuid)
                    object : RandomAccessByteSource {
                        override val size: Long = 1024L
                        override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = -1
                        override fun close() = Unit
                    }
                },
            )

            val file = NoteeAttachedFile(
                alt = "clip",
                name = "a7e29a01-9c12-432b-b4f2-9234567890ab.mp4",
                path = "",
                hasIgnoredAttributes = false,
                sealedContainerUuid = "container-uuid-123",
            )
            val poster = actions.posterOf(file, 640)
            assertEquals(640 to 360, poster?.width to poster?.height)
            assertEquals("container-uuid-123", capturedContainerUuid.get())
        } finally {
            scope.cancel()
        }
    }
}
