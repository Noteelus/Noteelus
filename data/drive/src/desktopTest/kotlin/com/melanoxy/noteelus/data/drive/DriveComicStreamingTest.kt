package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.DefaultComicBookOpener
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DriveComicStreamingTest {

    @Test
    fun onlineOnlyCbzStreamsPagesViaDriveRangeWithoutTempDownload() = runBlocking {
        val page1 = makePng(160, 240)
        val page2 = makePng(160, 240)
        val cbzBytes = buildZip(
            "01.png" to page1,
            "02.png" to page2,
            "ComicInfo.xml" to "<ComicInfo><Series>Cloud BD</Series></ComicInfo>".encodeToByteArray(),
        )
        var tempFetchCalled = false
        var streamOpened = false

        val fakeDriveSync = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: kotlinx.coroutines.flow.Flow<List<DriveConflict>> = MutableStateFlow(emptyList())
            override val attachments: StateFlow<Map<String, AttachmentTransfer>> = MutableStateFlow(emptyMap())
            override val tempTransfers: StateFlow<Map<String, AttachmentTransfer>> = MutableStateFlow(emptyMap())
            override val localMediaVersion: StateFlow<Long> = MutableStateFlow(0L)
            override val remoteAttachments: StateFlow<Map<String, DriveAttachmentInfo>> = MutableStateFlow(emptyMap())
            override fun start() = Unit
            override suspend fun syncNow() = Unit
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) = Unit
            override fun fetchAttachments(names: Set<String>) = Unit
            override fun fetchTempAttachments(names: Set<String>) { tempFetchCalled = true }
            override suspend fun openVideoStream(storedName: String, sealedContainerUuid: String?): RandomAccessByteSource? {
                streamOpened = true
                return ByteArrayRandomAccessSource(cbzBytes)
            }
        }

        val storage = InMemoryFileStorageManager()
        val session = openDriveAwareComicSession(
            localPath = "",
            storedName = "cloud_album.cbz",
            sealedContainerUuid = null,
            isOnlineOnly = true,
            comicOpener = DefaultComicBookOpener(),
            driveSync = fakeDriveSync,
            storage = storage,
        )

        assertNotNull(session)
        assertTrue(streamOpened, "Expected Drive HTTP Range stream to be opened for online-only CBZ")
        assertFalse(tempFetchCalled, "CBZ streaming must not fall back to full temporary download")
        session.use { s ->
            assertEquals(ComicFormat.CBZ, s.format)
            assertEquals(2, s.pageCount)
            assertEquals("Cloud BD", s.metadata?.series)
            val rendered = s.renderPage(0, maxWidthPx = 100)
            assertNotNull(rendered)
            assertEquals(100, rendered.width)
        }
    }

    private fun makePng(w: Int, h: Int): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    private fun buildZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
