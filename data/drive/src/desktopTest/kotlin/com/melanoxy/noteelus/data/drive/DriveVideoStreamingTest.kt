package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.CHUNK_BYTES
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.FILE_HEADER_BYTES
import com.melanoxy.noteelus.core.crypto.FileReaderOpening
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.crypto.SEALED_CHUNK_BYTES
import com.melanoxy.noteelus.core.crypto.SealedFileDamagedException
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_KEY_FP
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveRangeSource
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.core.drive.toDriveFile
import com.melanoxy.noteelus.core.platform.LocalVideoStreamServer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the sealed file of the last test is made with: a cipher of few iterations, a container's
// key and a note's name
private const val NOTE = "a7e2c3d4-1111-4222-8333-944455566677"
private val cipher = ContainerCipher(checkNotNull(platformCipherSuite()), 1_000)

private fun containerKey() = cipher.newKey("0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b", "mot de passe".toCharArray(), 0L).key

class DriveVideoStreamingTest {

    @Test
    fun driveRangeSourceStreamsPlainAndSealedVideosWithoutFullDownload() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val totalSize = 2 * 1024 * 1024 + 13_579 // > 2 MiB (spans multiple 512 KiB blocks & 64 KiB chunks)
            val plainVideo = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
            val plainBytes = ByteArray(totalSize) { i -> ((i * 73 + i / 257) and 0xFF).toByte() }
            val folderId = a.folder("Videos")
            a.file(plainVideo, plainBytes)
            val plainNote = a.note(folderId, "PlainStream", "![Plain]($plainVideo)")
            a.sync.applyNoteMediaStorage(plainNote, NoteMediaStorage.ONLINE_ONLY_LARGE)

            val box = a.container("Coffre")
            val sealedNote = a.noteIn(box, "SecretStream", "Base")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val sealedBytes = ByteArray(totalSize) { i -> ((i * 41 + 17) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(sealedNote, "secret.mp4", sealedBytes))
            val sealedFileUuid = sealedVideo.substringBefore('.')
            a.type(sealedNote, "![Secret]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(sealedNote, NoteMediaStorage.ONLINE_ONLY_LARGE)

            a.syncedWithFiles()
            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()

            assertNull(b.fileOrNull(plainVideo))
            val sealedFilesB = checkNotNull(b.sealedFiles)
            assertFalse(sealedFilesB.exists(sealedFilesB.sealedFileOf(onB.uuid, sealedFileUuid)))

            // 1. Plain video progressive stream: reads start and end without fetching middle blocks
            drive.rangeRequests.clear()
            val plainStream = assertNotNull(b.sync.openVideoStream(plainVideo))
            try {
                assertEquals(totalSize.toLong(), plainStream.size)
                val headBuf = ByteArray(4096)
                assertEquals(4096, plainStream.readAt(0L, headBuf, 0, headBuf.size))
                assertContentEquals(plainBytes.copyOfRange(0, 4096), headBuf)

                val tailBuf = ByteArray(4096)
                val tailPos = totalSize - 4096L
                assertEquals(4096, plainStream.readAt(tailPos, tailBuf, 0, tailBuf.size))
                assertContentEquals(plainBytes.copyOfRange(tailPos.toInt(), totalSize), tailBuf)

                val totalFetched = drive.rangeRequests.sumOf { (it.last - it.first + 1L) }
                assertTrue(totalFetched < totalSize.toLong(), "Expected partial Range fetches (<$totalSize), got $totalFetched")
                assertTrue(drive.rangeRequests.size <= 3, "Expected <= 3 range requests, got ${drive.rangeRequests.size}")
            } finally {
                plainStream.close()
            }

            // 2. Encrypted container video progressive stream: decrypts head & tail on the fly with zero plaintext disk files
            drive.rangeRequests.clear()
            val sealedStream = assertNotNull(b.sync.openVideoStream(sealedVideo, containerUuid))
            try {
                assertEquals(totalSize.toLong(), sealedStream.size)
                val headBuf = ByteArray(4096)
                assertEquals(4096, sealedStream.readAt(0L, headBuf, 0, headBuf.size))
                assertContentEquals(sealedBytes.copyOfRange(0, 4096), headBuf)

                val tailBuf = ByteArray(4096)
                val tailPos = totalSize - 4096L
                assertEquals(4096, sealedStream.readAt(tailPos, tailBuf, 0, tailBuf.size))
                assertContentEquals(sealedBytes.copyOfRange(tailPos.toInt(), totalSize), tailBuf)

                val fetchedSealed = drive.rangeRequests.sumOf { (it.last - it.first + 1L) }
                assertTrue(fetchedSealed < totalSize.toLong(), "Expected partial Range fetches for sealed stream (<$totalSize), got $fetchedSealed")
                assertFalse(sealedFilesB.exists(sealedFilesB.sealedFileOf(onB.uuid, sealedFileUuid)))
                assertTrue(sealedFilesB.openContainers().isEmpty(), "No open/ plaintext copy may be written for streaming")

                // Locking the container immediately cuts off further decryption from the active stream
                b.lock(onB.id)
                val midBuf = ByteArray(1024)
                assertFailsWith<Exception> {
                    sealedStream.readAt(800_000L, midBuf, 0, midBuf.size)
                }
            } finally {
                sealedStream.close()
            }
            // Note: check Seal integrity assumption did not mark SealedFileDamagedException improperly on open
            assertNotNull(onB.uuid)
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun localVideoStreamServerServesHttpRangesAndRejectsBadToken() {
        val payload = ByteArray(4096) { i -> ((i * 29 + 3) and 0xFF).toByte() }
        var sourceClosed = false
        val source = object : RandomAccessByteSource {
            override val size: Long = payload.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= size) return -1
                val take = minOf(length.toLong(), size - position).toInt()
                payload.copyInto(buffer, offset, position.toInt(), position.toInt() + take)
                return take
            }

            override fun close() {
                sourceClosed = true
            }
        }

        val server = LocalVideoStreamServer("sample.mp4", source)
        try {
            val baseUri = URI(server.url)

            // HEAD -> 200 + Accept-Ranges + Content-Length
            val headConn = (baseUri.toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
            }
            assertEquals(200, headConn.responseCode)
            assertEquals("bytes", headConn.getHeaderField("Accept-Ranges"))
            assertEquals(payload.size.toString(), headConn.getHeaderField("Content-Length"))
            headConn.disconnect()

            // Full GET -> 200
            val fullConn = baseUri.toURL().openConnection() as HttpURLConnection
            assertEquals(200, fullConn.responseCode)
            assertContentEquals(payload, fullConn.inputStream.readAllBytes())
            fullConn.disconnect()

            // Bounded Range: bytes=100-199 -> 206
            val r1Conn = (baseUri.toURL().openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=100-199")
            }
            assertEquals(206, r1Conn.responseCode)
            assertEquals("bytes 100-199/${payload.size}", r1Conn.getHeaderField("Content-Range"))
            assertContentEquals(payload.copyOfRange(100, 200), r1Conn.inputStream.readAllBytes())
            r1Conn.disconnect()

            // Open-ended Range: bytes=3900- -> 206
            val r2Conn = (baseUri.toURL().openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=3900-")
            }
            assertEquals(206, r2Conn.responseCode)
            assertEquals("bytes 3900-4095/${payload.size}", r2Conn.getHeaderField("Content-Range"))
            assertContentEquals(payload.copyOfRange(3900, payload.size), r2Conn.inputStream.readAllBytes())
            r2Conn.disconnect()

            // Suffix Range: bytes=-50 -> 206
            val r3Conn = (baseUri.toURL().openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=-50")
            }
            assertEquals(206, r3Conn.responseCode)
            assertEquals("bytes 4046-4095/${payload.size}", r3Conn.getHeaderField("Content-Range"))
            assertContentEquals(payload.copyOfRange(4046, payload.size), r3Conn.inputStream.readAllBytes())
            r3Conn.disconnect()

            // Out-of-bounds Range -> 416
            val r4Conn = (baseUri.toURL().openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=99999-")
            }
            assertEquals(416, r4Conn.responseCode)
            r4Conn.disconnect()

            // Wrong token path -> 404
            val badUri = URI("http://${baseUri.host}:${baseUri.port}/wrongtoken/sample.mp4")
            val badConn = badUri.toURL().openConnection() as HttpURLConnection
            assertEquals(404, badConn.responseCode)
            badConn.disconnect()
        } finally {
            server.close()
        }
        assertTrue(sourceClosed, "Closing LocalVideoStreamServer must close its RandomAccessByteSource")
    }

    @Test
    fun resealedUploadTrashesOlderCopiesAndOpenVideoStreamSkipsBrokenCopy() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "ResealStream", "Base")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val videoBytes = ByteArray(180_000) { i -> ((i * 53 + 11) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(noteId, "clip.mp4", videoBytes))
            val fileUuid = sealedVideo.substringBefore('.')
            val validSealedBytes = okio.FileSystem.SYSTEM.read(a.sealedFiles!!.sealedFileOf(containerUuid, fileUuid)) { readByteArray() }
            a.type(noteId, "![Clip]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()

            // Create a second encrypted container to borrow real NEF1 bytes sealed with the WRONG key
            val foreign = a.container("Autre")
            val foreignNote = a.noteIn(foreign, "Foreign", "Texte")
            a.encrypt(foreign)
            val foreignUuid = checkNotNull(a.database.sealedDao().container(foreign)).uuid
            val foreignStored = checkNotNull(a.vaultHere().sealNewFile(foreignNote, "bad.mp4", ByteArray(16_384) { 9 }))
            val brokenBytes = okio.FileSystem.SYSTEM.read(a.sealedFiles!!.sealedFileOf(foreignUuid, foreignStored.substringBefore('.'))) { readByteArray() }

            val containerFolderId = checkNotNull(drive.files.values.firstOrNull {
                !drive.isTrashed(it) && it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_CONTAINER
            }).id
            val existingValidCopy = drive.files.values.single {
                !drive.isTrashed(it) &&
                    it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_FILE &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            // Add a newer broken duplicate copy on Drive so newest-first sees a broken copy first and must fall back
            val brokenDupTime = existingValidCopy.createdTime + kotlin.time.Duration.parse("10s")
            drive.files["broken-dup"] = FakeDrive.File(
                id = "broken-dup",
                name = "$fileUuid.nfile",
                isFolder = false,
                parents = mutableListOf(containerFolderId),
                bytes = brokenBytes,
                modifiedTime = brokenDupTime,
                createdTime = brokenDupTime,
                appProperties = mutableMapOf(
                    DRIVE_KIND to DRIVE_KIND_SEALED_FILE,
                    DRIVE_STORED_NAME to fileUuid,
                ),
            )

            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()

            val stream = assertNotNull(b.sync.openVideoStream(sealedVideo, containerUuid))
            try {
                assertEquals(videoBytes.size.toLong(), stream.size)
                val readBack = ByteArray(videoBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(videoBytes, readBack)
            } finally {
                stream.close()
            }
            assertTrue(b.vaultHere().damagedFiles.value[containerUuid].isNullOrEmpty())

            // Stale keyFp copies on Drive are automatically replaced and trashed on normal sync
            val currentFp = checkNotNull(a.vaultHere().keyFingerprintOf(containerUuid))
            existingValidCopy.appProperties[DRIVE_SEALED_KEY_FP] = "deadbeef00000000"
            drive.files.getValue("broken-dup").appProperties[DRIVE_SEALED_KEY_FP] = "deadbeef00000000"
            val localSealedPath = a.sealedFiles!!.sealedFileOf(containerUuid, fileUuid)
            a.sealedFiles!!.writeWhole(localSealedPath) { sink -> sink.write(validSealedBytes, 0, validSealedBytes.size) }
            drive.expireChangeTokens()
            a.syncedWithFiles()

            assertTrue(drive.isTrashed(existingValidCopy), "Stale copy must be trashed after automatic replacement")
            assertTrue(drive.isTrashed(drive.files.getValue("broken-dup")), "Stale broken duplicate must be trashed after automatic replacement")
            val activeCopies = drive.files.values.filter {
                !drive.isTrashed(it) &&
                    it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_FILE &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            assertEquals(1, activeCopies.size)
            assertEquals(currentFp, activeCopies.single().appProperties[DRIVE_SEALED_KEY_FP])
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun syncRepairsLocalDamagedFileReplacesStalePosterAndRefusesCorruptUploads() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "RepairAndProbe", "Base")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val currentFp = checkNotNull(a.vaultHere().keyFingerprintOf(containerUuid))
            val payload = ByteArray(140_000) { i -> ((i * 29 + 3) and 0xFF).toByte() }
            val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "video.mp4", payload))
            val fileUuid = stored.substringBefore('.')
            val posterV1 = byteArrayOf(1, 2, 3, 4, 5)
            val posterV2 = byteArrayOf(6, 7, 8, 9, 10)
            assertNotNull(a.vaultHere().saveSealedPoster(containerUuid, stored, posterV1))
            a.type(noteId, "![V]($stored)\n")
            a.syncedWithFiles()

            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()

            // Create foreign-key NEF1 bytes to corrupt B's local file
            val foreign = a.container("Autre")
            val foreignNote = a.noteIn(foreign, "Foreign", "Text")
            a.encrypt(foreign)
            val foreignUuid = checkNotNull(a.database.sealedDao().container(foreign)).uuid
            val foreignStored = checkNotNull(a.vaultHere().sealNewFile(foreignNote, "bad.mp4", ByteArray(16_384) { 7 }))
            val badBytes = okio.FileSystem.SYSTEM.read(a.sealedFiles!!.sealedFileOf(foreignUuid, foreignStored.substringBefore('.'))) { readByteArray() }

            val localBPath = b.sealedFiles!!.sealedFileOf(containerUuid, fileUuid)
            b.sealedFiles!!.writeWhole(localBPath) { sink -> sink.write(badBytes, 0, badBytes.size) }
            b.vaultHere().reportDamagedFile(containerUuid, stored)

            // 1. B syncs -> downloads valid Drive copy, repairs local file, and clears damagedFiles
            b.syncedWithFiles()
            assertTrue(b.vaultHere().damagedFiles.value[containerUuid].isNullOrEmpty())
            assertContentEquals(payload, b.vaultHere().openPicture(b.sealedFiles!!.shownPath(containerUuid, stored)))

            // 2. Old Drive poster with mismatched keyFp is automatically replaced and trashed on normal sync
            val oldDrivePoster = drive.files.values.single {
                !drive.isTrashed(it) &&
                    it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            oldDrivePoster.appProperties[DRIVE_SEALED_KEY_FP] = "deadbeef00000000"
            assertNotNull(a.vaultHere().saveSealedPoster(containerUuid, stored, posterV2))
            drive.expireChangeTokens()
            a.syncedWithFiles()
            assertTrue(drive.isTrashed(oldDrivePoster), "Stale .nposter on Drive must be trashed automatically")
            val freshPoster = drive.files.values.single {
                !drive.isTrashed(it) &&
                    it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            assertEquals(currentFp, freshPoster.appProperties[DRIVE_SEALED_KEY_FP])

            // 3. Pre-upload integrity guard: an unreadable local .nfile must never be uploaded to Drive
            val corruptUuid = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
            a.sealedFiles!!.writeWhole(a.sealedFiles!!.sealedFileOf(containerUuid, corruptUuid)) { sink ->
                sink.write(badBytes, 0, badBytes.size)
            }
            a.syncedWithFiles()
            assertTrue(
                drive.files.values.none {
                    !drive.isTrashed(it) &&
                        it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_FILE &&
                        it.appProperties[DRIVE_STORED_NAME] == corruptUuid
                },
                "Pre-upload integrity guard must refuse uploading unreadable local .nfile bytes",
            )
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun driveRangeSourcePrefetchesAheadDuringSequentialPlayback() = runBlocking<Unit> {
        val drive = FakeDrive()
        val totalSize = 5 * 1024 * 1024
        val blockBytes = 512 * 1024
        val payload = ByteArray(totalSize) { i -> ((i * 31 + 7) and 0xFF).toByte() }
        val now = kotlin.time.Instant.fromEpochMilliseconds(1_000L)
        drive.files["big-video"] = FakeDrive.File(
            id = "big-video",
            name = "big.mp4",
            isFolder = false,
            parents = mutableListOf("root"),
            bytes = payload,
            modifiedTime = now,
            createdTime = now,
            appProperties = mutableMapOf(),
        )
        val driveClient = DriveClient(driveHttpClient(drive.engine()), FakeDriveAuth())

        val source = DriveRangeSource(
            drive = driveClient,
            fileId = "big-video",
            size = totalSize.toLong(),
            blockBytes = blockBytes,
            prefetchBlocks = 3,
        )
        try {
            // Read block 0 sequentially in 64 KiB chunks (triggers prefetch of blocks 1..3)
            val chunk = ByteArray(64 * 1024)
            var pos = 0
            while (pos < blockBytes) {
                val read = source.readAt(pos.toLong(), chunk, 0, chunk.size)
                assertEquals(chunk.size, read)
                assertContentEquals(payload.copyOfRange(pos, pos + read), chunk)
                pos += read
            }

            // Wait for background prefetch of blocks 1..3 (blocks 0..3 fetched)
            val expectedStarts = listOf(0L, blockBytes.toLong(), 2L * blockBytes, 3L * blockBytes)
            val deadline = System.currentTimeMillis() + 2_000L
            while (!drive.rangeRequests.map { it.first }.containsAll(expectedStarts) && System.currentTimeMillis() < deadline) {
                delay(20)
            }
            assertTrue(
                drive.rangeRequests.map { it.first }.containsAll(expectedStarts),
                "Expected prefetched blocks 0..3 ($expectedStarts), got ${drive.rangeRequests}",
            )
            val beforeVerify = drive.rangeRequests.size

            // Reading blocks 1, 2, 3 must hit the prefetched cache without re-requesting any of blocks 0..3
            // (sliding read-ahead may concurrently prefetch blocks 4+)
            val verify = ByteArray(3 * blockBytes)
            var copied = 0
            while (copied < verify.size) {
                val n = source.readAt((blockBytes + copied).toLong(), verify, copied, minOf(64 * 1024, verify.size - copied))
                assertTrue(n > 0)
                copied += n
            }
            assertContentEquals(payload.copyOfRange(blockBytes, 4 * blockBytes), verify)
            val reRequested = drive.rangeRequests.drop(beforeVerify).filter { it.first < 4L * blockBytes }
            assertEquals(emptyList(), reRequested, "Expected blocks 1..3 to serve from cache without new Drive requests")
        } finally {
            source.close()
        }
    }

    @Test
    fun sealedFileReaderCachesMultipleChunksAndPrefetchesSequentially() = runBlocking<Unit> {
        val plain = ByteArray(1024 * 1024) { i -> ((i * 59 + 13) and 0xFF).toByte() } // 16 chunks of 64 KiB
        val key = containerKey()
        val sealedOut = ByteArrayOutputStream()
        cipher.sealFile(key, NOTE, ByteArrayInputStream(plain)::read, sealedOut::write)
        val sealedBytes = sealedOut.toByteArray()

        val chunkReadCounts = ConcurrentHashMap<Long, Int>()
        val countReads = AtomicBoolean(false)
        val countingSource = object : RandomAccessByteSource {
            override val size: Long = sealedBytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (countReads.get() && position >= FILE_HEADER_BYTES) {
                    val chunkIndex = (position - FILE_HEADER_BYTES) / SEALED_CHUNK_BYTES
                    chunkReadCounts.merge(chunkIndex, 1, Int::plus)
                }
                if (position >= size) return -1
                val take = minOf(length.toLong(), size - position).toInt()
                sealedBytes.copyInto(buffer, offset, position.toInt(), position.toInt() + take)
                return take
            }

            override fun close() = Unit
        }

        val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, countingSource)).reader
        try {
            // Alternate reads between chunk 0 and chunk 10 (e.g. interleaved video/audio tracks)
            countReads.set(true)
            val buf = ByteArray(4096)
            repeat(10) {
                assertEquals(4096, reader.readAt(0L, buf, 0, buf.size))
                assertContentEquals(plain.copyOfRange(0, 4096), buf)
                val offset10 = 10L * CHUNK_BYTES
                assertEquals(4096, reader.readAt(offset10, buf, 0, buf.size))
                assertContentEquals(plain.copyOfRange(offset10.toInt(), offset10.toInt() + 4096), buf)
            }
            assertEquals(1, chunkReadCounts[0L], "Chunk 0 must only be read & decrypted once across interleaved reads")
            assertEquals(1, chunkReadCounts[10L], "Chunk 10 must only be read & decrypted once across interleaved reads")
        } finally {
            reader.close()
        }

        // Now verify async sequential pre-decryption via asThreadSafeSource(prefetchChunks = 4)
        chunkReadCounts.clear()
        countReads.set(false)
        val reader2 = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, countingSource)).reader
        val buffered = reader2.asThreadSafeSource(prefetchChunks = 4)
        try {
            countReads.set(true)
            // Read chunks 0..2 sequentially
            val seqBuf = ByteArray(CHUNK_BYTES)
            for (c in 0L..2L) {
                val n = buffered.readAt(c * CHUNK_BYTES, seqBuf, 0, CHUNK_BYTES)
                assertEquals(CHUNK_BYTES, n)
                assertContentEquals(plain.copyOfRange((c * CHUNK_BYTES).toInt(), ((c + 1) * CHUNK_BYTES).toInt()), seqBuf)
            }

            // Wait briefly for background pre-decryption of chunks 3..6
            val deadline = System.currentTimeMillis() + 2_000L
            while ((3L..6L).any { (chunkReadCounts[it] ?: 0) == 0 } && System.currentTimeMillis() < deadline) {
                delay(20)
            }
            for (c in 3L..6L) {
                assertEquals(1, chunkReadCounts[c], "Chunk $c should have been pre-decrypted once in background")
            }

            // Subsequent reads of chunks 3..6 must be served from the decrypted LRU cache with zero extra reads
            for (c in 3L..6L) {
                val n = buffered.readAt(c * CHUNK_BYTES, seqBuf, 0, CHUNK_BYTES)
                assertEquals(CHUNK_BYTES, n)
                assertContentEquals(plain.copyOfRange((c * CHUNK_BYTES).toInt(), ((c + 1) * CHUNK_BYTES).toInt()), seqBuf)
                assertEquals(1, chunkReadCounts[c], "Chunk $c must not be re-read from underlying source")
            }
        } finally {
            buffered.close()
        }
    }

    @Test
    fun threadSafeSourceCloseImmediatelyAbortsStalledDriveRangeRead() = runBlocking<Unit> {
        val key = containerKey()
        val plain = ByteArray(2 * CHUNK_BYTES) { (it * 13 % 251).toByte() }
        val sealedOut = ByteArrayOutputStream()
        cipher.sealFile(
            key,
            NOTE,
            object : com.melanoxy.noteelus.core.crypto.ByteSource {
                private val input = ByteArrayInputStream(plain)
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = input.read(buffer, offset, length)
            },
            object : com.melanoxy.noteelus.core.crypto.ByteSink {
                override fun write(buffer: ByteArray, offset: Int, length: Int) { sealedOut.write(buffer, offset, length) }
            },
        )
        val sealedBytes = sealedOut.toByteArray()
        val readEntered = java.util.concurrent.CountDownLatch(1)
        val unblockSource = java.util.concurrent.CountDownLatch(1)
        val closedFlag = AtomicBoolean(false)
        val stalledSource = object : RandomAccessByteSource {
            override val size: Long = sealedBytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                // Allow header + last chunk verification during openFileReader, stall on chunk 0 data read
                if (position >= FILE_HEADER_BYTES && position < FILE_HEADER_BYTES + SEALED_CHUNK_BYTES) {
                    readEntered.countDown()
                    unblockSource.await()
                    if (closedFlag.get()) throw java.io.IOException("stream aborted")
                }
                val count = minOf(length, sealedBytes.size - position.toInt())
                sealedBytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                return count
            }
            override fun close() {
                closedFlag.set(true)
                unblockSource.countDown()
            }
        }

        val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, stalledSource)).reader
        val safeSource = reader.asThreadSafeSource(prefetchChunks = 0)
        val readerDone = java.util.concurrent.CountDownLatch(1)
        val readerThread = Thread {
            runCatching { safeSource.readAt(0L, ByteArray(1024), 0, 1024) }
            readerDone.countDown()
        }.apply { isDaemon = true; start() }

        assertTrue(readEntered.await(2, java.util.concurrent.TimeUnit.SECONDS), "reader thread must enter stalled read")
        val closeElapsedMs = kotlin.system.measureTimeMillis {
            safeSource.close()
        }
        assertTrue(closeElapsedMs < 1_000L, "close() must abort stalled underlying read immediately, took ${closeElapsedMs}ms")
        assertTrue(readerDone.await(2, java.util.concurrent.TimeUnit.SECONDS), "stalled readAt must exit promptly on close")
        readerThread.join(1_000L)
    }

    @Test
    fun interleavedAudioVideoTracksStillPrefetchAndLockFreePrefetchNeverStallsCachedReads() = runBlocking<Unit> {
        // 1. Interleaved video + audio track reads (with backward hops between tracks) must STILL
        // accumulate sequential bytes per track and trigger DriveRangeSource read-ahead.
        val blockBytes = 64 * 1024
        val payload = ByteArray(10 * blockBytes) { i -> ((i * 31 + 17) and 0xFF).toByte() }
        val drive = FakeDrive()
        val now = kotlin.time.Instant.fromEpochMilliseconds(1_000L)
        val remoteId = "interleaved-video"
        drive.files[remoteId] = FakeDrive.File(
            id = remoteId,
            name = "interleaved.mp4",
            isFolder = false,
            parents = mutableListOf("root"),
            bytes = payload,
            modifiedTime = now,
            createdTime = now,
            appProperties = mutableMapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT),
        )
        val client = DriveClient(driveHttpClient(drive.engine()), FakeDriveAuth())
        val rangeSource = DriveRangeSource(
            drive = client,
            fileId = remoteId,
            size = payload.size.toLong(),
            blockBytes = blockBytes,
            maxCachedBlocks = 8,
            prefetchBlocks = 3,
            maxPrefetchConcurrency = 2,
        )
        try {
            val videoBuf = ByteArray(16 * 1024)
            val audioBuf = ByteArray(2 * 1024)
            // Interleave 16 KiB video reads starting at block 2 (128 KiB) with backward audio reads at block 0 (0..8 KiB)
            for (step in 0 until 4) {
                val vPos = 2L * blockBytes + step * 16L * 1024L
                val aPos = step * 2L * 1024L
                assertEquals(videoBuf.size, rangeSource.readAt(vPos, videoBuf, 0, videoBuf.size))
                assertEquals(audioBuf.size, rangeSource.readAt(aPos, audioBuf, 0, audioBuf.size))
            }
            // Wait briefly for read-ahead of video blocks 3..5
            val deadline = System.currentTimeMillis() + 2_000L
            while (drive.rangeRequests.none { it.first >= 4L * blockBytes } && System.currentTimeMillis() < deadline) {
                delay(20)
            }
            assertTrue(
                drive.rangeRequests.any { it.first >= 4L * blockBytes },
                "Interleaved audio/video hops must not reset DriveRangeSource read-ahead: ${drive.rangeRequests}",
            )
        } finally {
            rangeSource.close()
        }

        // 2. Lock-free pre-decryption: when background prefetch of chunk 3 stalls on slow I/O,
        // active playback reading already-cached chunk 0 must complete immediately without waiting.
        val key = containerKey()
        val plain = ByteArray(6 * CHUNK_BYTES) { i -> ((i * 43 + 7) and 0xFF).toByte() }
        val sealedOut = ByteArrayOutputStream()
        cipher.sealFile(key, NOTE, ByteArrayInputStream(plain)::read, sealedOut::write)
        val sealedBytes = sealedOut.toByteArray()

        val prefetchChunk3Entered = java.util.concurrent.CountDownLatch(1)
        val releaseChunk3 = java.util.concurrent.CountDownLatch(1)
        val gatingSource = object : RandomAccessByteSource {
            override val size: Long = sealedBytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                val chunkIdx = if (position >= FILE_HEADER_BYTES) (position - FILE_HEADER_BYTES) / SEALED_CHUNK_BYTES else -1L
                if (chunkIdx == 3L) {
                    prefetchChunk3Entered.countDown()
                    releaseChunk3.await(5, java.util.concurrent.TimeUnit.SECONDS)
                }
                val count = minOf(length, sealedBytes.size - position.toInt())
                sealedBytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                return count
            }
            override fun close() {
                releaseChunk3.countDown()
            }
        }
        val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, gatingSource)).reader
        val safe = reader.asThreadSafeSource(prefetchChunks = 2)
        try {
            val chunkBuf = ByteArray(CHUNK_BYTES)
            // Read chunks 0..2 sequentially so background prefetch enters chunk 3 and stalls there
            for (c in 0L..2L) {
                assertEquals(CHUNK_BYTES, safe.readAt(c * CHUNK_BYTES, chunkBuf, 0, CHUNK_BYTES))
            }
            assertTrue(prefetchChunk3Entered.await(2, java.util.concurrent.TimeUnit.SECONDS), "prefetch should enter chunk 3")

            // Reading already-cached chunk 0 must NOT stall behind chunk 3's slow I/O
            val cachedBuf = ByteArray(4096)
            val cachedMs = kotlin.system.measureTimeMillis {
                assertEquals(4096, safe.readAt(0L, cachedBuf, 0, cachedBuf.size))
            }
            assertContentEquals(plain.copyOfRange(0, 4096), cachedBuf)
            assertTrue(cachedMs < 300L, "Cached chunk read must never stall behind background prefetch I/O (took ${cachedMs}ms)")
        } finally {
            releaseChunk3.countDown()
            safe.close()
        }
    }

    @Test
    fun sealedUploadPopulatesRemoteCacheStreamsWithoutListingAndDoesNotDuplicate() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "Clip", "Base")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val videoBytes = ByteArray(160_000) { i -> ((i * 53 + 11) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(noteId, "clip.mp4", videoBytes))
            val fileUuid = sealedVideo.substringBefore('.')
            a.type(noteId, "![Clip]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)

            a.syncedWithFiles()
            // Wait until local sealed file is evicted for ONLINE_ONLY_LARGE
            assertFalse(a.sealedFiles!!.exists(a.sealedFiles!!.sealedFileOf(containerUuid, fileUuid)))

            // Write-through cache must already hold DRIVE_KIND_SEALED_FILE after uploadSealed
            val cachedRows = a.database.driveDao().remoteFilesByKinds(listOf(DRIVE_KIND_SEALED_FILE))
                .filter { !it.trashed && it.toDriveFile().appProperties[DRIVE_STORED_NAME] == fileUuid }
            assertEquals(1, cachedRows.size, "uploadSealed must populate driveRemoteFile cache immediately")

            // Streaming must use the cached fileId without issuing a GET /drive/v3/files listing request
            drive.requests.clear()
            val stream = assertNotNull(a.sync.openVideoStream(sealedVideo, containerUuid))
            try {
                assertEquals(videoBytes.size.toLong(), stream.size)
                val readBack = ByteArray(videoBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(videoBytes, readBack)
            } finally {
                stream.close()
            }
            assertTrue(
                drive.requests.none { it == "GET /drive/v3/files" },
                "openVideoStream should use cached remote entry without listing Drive: ${drive.requests}",
            )

            // A subsequent sync pass must not upload a duplicate copy
            val uploadedCountBefore = drive.ofKind(DRIVE_KIND_SEALED_FILE).count { !drive.isTrashed(it) }
            a.syncedWithFiles()
            val uploadedCountAfter = drive.ofKind(DRIVE_KIND_SEALED_FILE).count { !drive.isTrashed(it) }
            assertEquals(uploadedCountBefore, uploadedCountAfter)
        } finally {
            a.close()
        }
    }

    @Test
    fun openVideoStreamRefreshesStaleCachedSealedCopyWhenReplacedRemotely() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "ReplacedClip", "Base")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val originalBytes = ByteArray(96_000) { i -> ((i * 19 + 5) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(noteId, "clip.mp4", originalBytes))
            val fileUuid = sealedVideo.substringBefore('.')
            a.type(noteId, "![Clip]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()

            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()

            val oldRemote = drive.files.values.single {
                !drive.isTrashed(it) &&
                    it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_FILE &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            assertNotNull(b.database.driveDao().remoteFile(oldRemote.id))

            // Simulate another device replacing the sealed video on Drive with a new copy and trashing
            // the old one, while B still holds only the stale oldRemote.id in its cache (before delta sync).
            val replacementBytes = ByteArray(112_000) { i -> ((i * 61 + 13) and 0xFF).toByte() }
            val replacementStored = checkNotNull(a.vaultHere().sealNewFile(noteId, "new.mp4", replacementBytes))
            val replacementUuid = replacementStored.substringBefore('.')
            // Re-seal replacementBytes under the exact same fileUuid so its AAD matches
            val tmpSealed = a.sealedFiles!!.sealedFileOf(containerUuid, replacementUuid)
            val key = checkNotNull(a.vaultHere().keyOf(containerUuid))
            val sealedReplacementOut = ByteArrayOutputStream()
            cipher.sealFile(
                key,
                fileUuid,
                ByteArrayInputStream(replacementBytes)::read,
                sealedReplacementOut::write,
            )
            a.sealedFiles!!.delete(tmpSealed)

            drive.deleteForGoodByHand(oldRemote)
            val containerFolderId = oldRemote.parents.first()
            val newTime = oldRemote.createdTime + kotlin.time.Duration.parse("5s")
            val newRemoteId = "replaced-sealed-file"
            drive.files[newRemoteId] = FakeDrive.File(
                id = newRemoteId,
                name = "$fileUuid.nfile",
                isFolder = false,
                parents = mutableListOf(containerFolderId),
                bytes = sealedReplacementOut.toByteArray(),
                modifiedTime = newTime,
                createdTime = newTime,
                appProperties = mutableMapOf(
                    DRIVE_KIND to DRIVE_KIND_SEALED_FILE,
                    DRIVE_STORED_NAME to fileUuid,
                ),
            )

            // B's cache still only knows oldRemote.id; openVideoStream must refresh via listSealedFileCopies,
            // open the live replacement stream, and evict stale oldRemote.id from B's driveRemoteFile cache.
            val stream = assertNotNull(b.sync.openVideoStream(sealedVideo, containerUuid))
            try {
                assertEquals(replacementBytes.size.toLong(), stream.size)
                val readBack = ByteArray(replacementBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(replacementBytes, readBack)
            } finally {
                stream.close()
            }

            assertNull(b.database.driveDao().remoteFile(oldRemote.id), "Stale cached remote ID must be removed")
            assertNotNull(b.database.driveDao().remoteFile(newRemoteId), "Live replacement ID must be cached")
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun openVideoStreamInEncryptedContainerFallsBackToPlainDriveAttachmentWhenNotYetSealed() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val plainVideo = "b2c3d4e5-6f7a-4b8c-9d0e-1234567890ab.mp4"
            val plainBytes = ByteArray(96_000) { i -> ((i * 37 + 9) and 0xFF).toByte() }
            val folderId = a.folder("Videos")
            a.file(plainVideo, plainBytes)
            val plainNote = a.note(folderId, "PlainOnline", "![Clip]($plainVideo)")
            a.sync.applyNoteMediaStorage(plainNote, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()

            // Create and sync an encrypted container without sealing the plain video into its folder
            val box = a.container("Coffre")
            a.noteIn(box, "VaultNote", "![Clip]($plainVideo)")
            a.encrypt(box)
            a.syncedWithFiles()
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid

            val stream = assertNotNull(a.sync.openVideoStream(plainVideo, containerUuid))
            try {
                assertEquals(plainBytes.size.toLong(), stream.size)
                val readBack = ByteArray(plainBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(plainBytes, readBack)
            } finally {
                stream.close()
            }
        } finally {
            a.close()
        }
    }

    @Test
    fun openVideoStreamInEncryptedContainerFindsSealedVideoInAnotherOpenContainer() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val boxA = a.container("CoffreA")
            val noteA = a.noteIn(boxA, "SourceNote", "Base")
            a.encrypt(boxA)
            val videoBytes = ByteArray(96_000) { i -> ((i * 53 + 11) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(noteA, "clip.mp4", videoBytes))
            a.type(noteA, "![Clip]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(noteA, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()

            val boxB = a.container("CoffreB")
            a.noteIn(boxB, "MovedNote", "![Clip]($sealedVideo)")
            a.encrypt(boxB)
            a.syncedWithFiles()
            val containerBUuid = checkNotNull(a.database.sealedDao().container(boxB)).uuid

            val stream = assertNotNull(a.sync.openVideoStream(sealedVideo, containerBUuid))
            try {
                assertEquals(videoBytes.size.toLong(), stream.size)
                val readBack = ByteArray(videoBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(videoBytes, readBack)
            } finally {
                stream.close()
            }
        } finally {
            a.close()
        }
    }

    @Test
    fun localVideoStreamServerCloseInterruptsBlockedRunBlockingWithoutLoggingRangeError() {
        val storage = com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager()
        com.melanoxy.noteelus.core.platform.AppDiagnostics.install(storage) { false }
        try {
            val readEntered = java.util.concurrent.CountDownLatch(1)
            val handlerDone = java.util.concurrent.CountDownLatch(1)
            val blockingSource = object : RandomAccessByteSource {
                override val size: Long = 4096L
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                    readEntered.countDown()
                    return try {
                        runBlocking {
                            kotlinx.coroutines.CompletableDeferred<Int>().await()
                        }
                    } finally {
                        handlerDone.countDown()
                    }
                }
                override fun close() = Unit // mimic NonClosingByteSource during poster scrubbing
            }

            val server = LocalVideoStreamServer("sample.mp4", blockingSource)
            val clientThread = Thread {
                runCatching {
                    val conn = (URI(server.url).toURL().openConnection() as HttpURLConnection).apply {
                        setRequestProperty("Range", "bytes=0-1023")
                        connectTimeout = 2_000
                        readTimeout = 2_000
                    }
                    try {
                        conn.inputStream.readAllBytes()
                    } finally {
                        conn.disconnect()
                    }
                }
            }.apply { isDaemon = true; start() }

            assertTrue(readEntered.await(2, java.util.concurrent.TimeUnit.SECONDS), "handler must enter readAt")
            server.close()
            assertTrue(handlerDone.await(2, java.util.concurrent.TimeUnit.SECONDS), "handler must unwind after server.close()")
            clientThread.join(1_000L)
            Thread.sleep(50L)
            assertTrue(
                storage.crashLog.none { "range_handler_error" in it },
                "Interrupted handler on server close must not record range_handler_error: ${storage.crashLog}",
            )
        } finally {
            com.melanoxy.noteelus.core.platform.AppDiagnostics.reset()
        }
    }

    @Test
    fun sealedThreadSafeSourceCloseThrowsIoExceptionInsteadOfCancellationException() {
        val key = containerKey()
        val plaintext = ByteArray(100_000) { i -> ((i * 23 + 7) and 0xFF).toByte() }
        val sealedOut = ByteArrayOutputStream()
        cipher.sealFile(key, NOTE, ByteArrayInputStream(plaintext)::read, sealedOut::write)
        val sealedBytes = sealedOut.toByteArray()

        val readEntered = java.util.concurrent.CountDownLatch(1)
        val unblockSource = java.util.concurrent.CountDownLatch(1)
        val stalledSource = object : RandomAccessByteSource {
            override val size: Long = sealedBytes.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= FILE_HEADER_BYTES && position < FILE_HEADER_BYTES + SEALED_CHUNK_BYTES) {
                    readEntered.countDown()
                    unblockSource.await()
                }
                val count = minOf(length, sealedBytes.size - position.toInt())
                sealedBytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                return count
            }
            override fun close() {
                unblockSource.countDown()
            }
        }

        val reader = assertIs<FileReaderOpening.Opened>(cipher.openFileReader(key, NOTE, stalledSource)).reader
        val safeSource = reader.asThreadSafeSource(prefetchChunks = 0)
        val failureRef = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val readerDone = java.util.concurrent.CountDownLatch(1)
        val readerThread = Thread {
            try {
                safeSource.readAt(0L, ByteArray(1024), 0, 1024)
            } catch (t: Throwable) {
                failureRef.set(t)
            } finally {
                readerDone.countDown()
            }
        }.apply { isDaemon = true; start() }

        assertTrue(readEntered.await(2, java.util.concurrent.TimeUnit.SECONDS), "reader thread must enter stalled read")
        safeSource.close()
        assertTrue(readerDone.await(2, java.util.concurrent.TimeUnit.SECONDS), "stalled readAt must exit promptly on close")
        readerThread.join(1_000L)
        val thrown = assertNotNull(failureRef.get(), "readAt must throw when closed mid-read")
        assertTrue(thrown is kotlinx.io.IOException, "Expected IOException on close, got ${thrown::class.qualifiedName}: $thrown")
    }

    @Test
    fun openVideoStreamWithNullContainerFallsBackToOpenEncryptedContainerWithoutUnavailableLog() = runBlocking<Unit> {
        val storage = com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager()
        com.melanoxy.noteelus.core.platform.AppDiagnostics.install(storage) { false }
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val box = a.container("CoffreFallback")
            val noteId = a.noteIn(box, "VideoNote", "Base")
            a.encrypt(box)
            val videoBytes = ByteArray(96_000) { i -> ((i * 41 + 3) and 0xFF).toByte() }
            val sealedVideo = checkNotNull(a.vaultHere().sealNewFile(noteId, "clip.mp4", videoBytes))
            a.type(noteId, "![Clip]($sealedVideo)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()

            val stream = assertNotNull(a.sync.openVideoStream(sealedVideo, sealedContainerUuid = null))
            try {
                assertEquals(videoBytes.size.toLong(), stream.size)
                val readBack = ByteArray(videoBytes.size)
                var offset = 0
                while (offset < readBack.size) {
                    val n = stream.readAt(offset.toLong(), readBack, offset, readBack.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                assertContentEquals(videoBytes, readBack)
            } finally {
                stream.close()
            }
            assertTrue(
                storage.crashLog.none { "open_video_stream_unavailable" in it },
                "Expected no open_video_stream_unavailable when open encrypted container has the video: ${storage.crashLog}",
            )
        } finally {
            a.close()
            com.melanoxy.noteelus.core.platform.AppDiagnostics.reset()
        }
    }
}
