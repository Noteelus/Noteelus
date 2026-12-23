package com.melanoxy.noteelus.data.notes.vault

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SealedFilesConcurrencyTest {

    private fun testUuid(index: Int): String =
        "00000000-0000-4000-8000-%012x".format(index)

    private inline fun withTempFolder(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("sealed-files-concurrency").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun concurrentRememberSyncedPosterDriveIdNeverFailsOrDropsEntries() = runBlocking<Unit> {
        withTempFolder { dir ->
            val files = SealedFiles(dir.absolutePath, FileSystem.SYSTEM)
            val containerUuid = UUID.randomUUID().toString().lowercase()
            val expected = (0 until 200).associate { i -> testUuid(i) to "drive-$i" }
            val chunks = expected.entries.chunked(25)

            chunks.map { slice ->
                async(Dispatchers.IO) {
                    for ((uuid, driveId) in slice) {
                        files.rememberSyncedPosterDriveId(containerUuid, uuid, driveId)
                    }
                }
            }.awaitAll()

            val actual = files.syncedPosterDriveIdsOf(containerUuid)
            assertEquals(200, actual.size)
            assertEquals(expected, actual)

            val folder = File(dir, "sealed/$containerUuid")
            val leftoverParts = folder.listFiles().orEmpty().filter { it.name.endsWith(".part") }
            assertEquals(emptyList(), leftoverParts)
        }
    }

    @Test
    fun concurrentMixedMarkUpdatesPreserveAllEntries() = runBlocking<Unit> {
        withTempFolder { dir ->
            val files = SealedFiles(dir.absolutePath, FileSystem.SYSTEM)
            val containerUuid = UUID.randomUUID().toString().lowercase()
            val uuids = (0 until 120).map { testUuid(it) }

            val jobs = (0 until 6).map { worker ->
                async(Dispatchers.IO) {
                    val slice = uuids.subList(worker * 20, (worker + 1) * 20)
                    for ((offset, uuid) in slice.withIndex()) {
                        files.markPosterDirty(containerUuid, uuid)
                        files.rememberPosterMillis(containerUuid, uuid, (worker * 1000L) + offset)
                        files.markGone(containerUuid, listOf(uuid))
                        files.writeKeyFingerprint(containerUuid, "0123456789abcdef")
                        files.markOnlineOnly(containerUuid, listOf(uuid))
                    }
                }
            }
            jobs.awaitAll()

            val expectedSet = uuids.toSet()
            assertEquals(expectedSet, files.dirtyPosterUuidsOf(containerUuid))
            assertEquals(expectedSet, files.goneUuidsOf(containerUuid))
            assertEquals("0123456789abcdef", files.readKeyFingerprint(containerUuid))
            assertEquals(expectedSet, files.onlineOnlyUuidsOf(containerUuid))

            val millisMap = files.posterMillisMapOf(containerUuid)
            assertEquals(120, millisMap.size)
            for (worker in 0 until 6) {
                for (offset in 0 until 20) {
                    val uuid = uuids[worker * 20 + offset]
                    assertEquals((worker * 1000L) + offset, millisMap[uuid])
                }
            }
        }
    }

    @Test
    fun concurrentWriteWholeAndOpenedSinkOnSamePathNeverCollide() = runBlocking<Unit> {
        withTempFolder { dir ->
            val files = SealedFiles(dir.absolutePath, FileSystem.SYSTEM)
            val containerUuid = UUID.randomUUID().toString().lowercase()
            val fileUuid = UUID.randomUUID().toString().lowercase()
            val targetPath = files.sealedPosterOf(containerUuid, fileUuid)

            val payloads = (0 until 16).map { idx ->
                ByteArray(1024) { ((idx + 1) and 0xFF).toByte() }
            }

            payloads.mapIndexed { idx, bytes ->
                async(Dispatchers.IO) {
                    if (idx % 2 == 0) {
                        files.writeWhole(targetPath) { sink ->
                            sink.write(bytes, 0, bytes.size)
                        }
                    } else {
                        val sink = files.openedSink(targetPath)
                        sink.write(bytes, 0, bytes.size)
                        sink.putInPlace()
                    }
                }
            }.awaitAll()

            assertTrue(files.exists(targetPath))
            val finalBytes = files.readBytes(targetPath)
            assertTrue(payloads.any { it.contentEquals(finalBytes) }, "final file bytes must match one valid payload")

            val folder = File(dir, "sealed/$containerUuid")
            val leftoverParts = folder.listFiles().orEmpty().filter { it.name.endsWith(".part") }
            assertEquals(emptyList(), leftoverParts)
        }
    }
}
