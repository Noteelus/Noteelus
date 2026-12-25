package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicArchiveEngineTest {

    @Test
    fun naturalSortOrdersPagesHumanStyleAndFiltersOsArtifacts() {
        val raw = listOf(
            "__MACOSX/._01.jpg",
            "Album/.DS_Store",
            "Album/Thumbs.db",
            "Album/page10.jpg",
            "Album/page2.jpg",
            "Album/page1.jpg",
            "Album/page02.jpg",
            "Album/page20.webp",
            "Album/notes.txt",
        )
        val filtered = raw.filter(::isComicImageEntry).sortedWith(ComicEntryNaturalComparator)
        assertEquals(
            listOf(
                "Album/page1.jpg",
                "Album/page2.jpg",
                "Album/page02.jpg",
                "Album/page10.jpg",
                "Album/page20.webp",
            ),
            filtered,
        )
    }

    @Test
    fun parsesComicInfoXmlWithPagesAndEntities() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <ComicInfo>
              <Title>Le Crystal des Elfes bleus</Title>
              <Series>Elfes &amp; Terres d&apos;Arran</Series>
              <Number>1</Number>
              <Volume>1</Volume>
              <Count>35</Count>
              <Summary>Lanawyn &lt;et&gt; Turin partent vers le Nord.</Summary>
              <Writer>Jean-Luc Istin</Writer>
              <Penciller>Kyko Duarte</Penciller>
              <Publisher>Soleil</Publisher>
              <Year>2013</Year>
              <Manga>YesAndRightToLeft</Manga>
              <PageCount>56</PageCount>
              <Pages>
                <Page Image="0" Type="FrontCover" ImageWidth="1200" ImageHeight="1680" />
                <Page Image="3" DoublePage="true" ImageWidth="2400" ImageHeight="1680" />
              </Pages>
            </ComicInfo>
        """.trimIndent()

        val meta = parseComicInfoXml(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + xml.encodeToByteArray())
        assertNotNull(meta)
        assertEquals("Le Crystal des Elfes bleus", meta.title)
        assertEquals("Elfes & Terres d'Arran", meta.series)
        assertEquals("1", meta.number)
        assertEquals(35, meta.count)
        assertEquals("Lanawyn <et> Turin partent vers le Nord.", meta.summary)
        assertEquals("Jean-Luc Istin, Kyko Duarte", meta.authorsLine)
        assertEquals(2013, meta.year)
        assertEquals(ComicMangaMode.YES_RIGHT_TO_LEFT, meta.manga)
        assertTrue(meta.manga.isRightToLeft)
        assertEquals(2, meta.pageMetadata.size)
        assertEquals(ComicPageType.FRONT_COVER, meta.pageMetadata[0].type)
        assertTrue(meta.pageMetadata[1].isDoublePage)
        assertEquals(2400, meta.pageMetadata[1].imageWidth)
    }

    @Test
    fun probesPngAndJpegDimensionsWithoutFullDecode() {
        val png = makeImageBytes(320, 480, "png")
        val jpg = makeImageBytes(640, 420, "jpg")
        assertEquals(320 to 480, probeComicImageSize(png))
        assertEquals(640 to 420, probeComicImageSize(jpg))
        assertNull(probeComicImageSize(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun opensCbzArchiveWithNaturalOrderComicInfoAndCoverRender() = runTest {
        val page1 = makeImageBytes(200, 300, "png")
        val page2 = makeImageBytes(400, 260, "jpg")
        val page10 = makeImageBytes(200, 300, "png")
        val infoXml = """<ComicInfo><Title>Test Album</Title><Series>Test Series</Series><Number>2</Number></ComicInfo>"""

        val cbzBytes = buildZipBytes(
            "__MACOSX/._page1.png" to byteArrayOf(0, 1, 2),
            "ch1/page10.png" to page10,
            "ch1/page2.jpg" to page2,
            "ch1/page1.png" to page1,
            "ComicInfo.xml" to infoXml.encodeToByteArray(),
            "../evil.png" to page1,
        )

        val opener = DefaultComicBookOpener()
        // Intentionally pass CBR format hint to verify magic-byte sniffing recovers ZIP-in-CBR!
        val session = opener.openSource(ByteArrayRandomAccessSource(cbzBytes), ComicFormat.CBR, "misnamed.cbr")
        assertNotNull(session)
        session.use { s ->
            assertEquals(ComicFormat.CBZ, s.format)
            assertEquals(3, s.pageCount)
            assertEquals(listOf("ch1/page1.png", "ch1/page2.jpg", "ch1/page10.png"), s.pages.map { it.entryName })
            assertEquals("Test Album", s.metadata?.title)
            assertEquals("Test Series", s.metadata?.series)
            assertEquals(200 to 300, s.probePageDimensions(0))
            assertEquals(400 to 260, s.probePageDimensions(1))

            val cover = s.renderPage(0, maxWidthPx = 100)
            assertNotNull(cover)
            assertEquals(100, cover.width)
            assertEquals(150, cover.height)
        }
    }

    @Test
    fun opensCbtTarArchiveWithLongNamesAndNaturalOrder() = runTest {
        val page1 = makeImageBytes(180, 240, "png")
        val page2 = makeImageBytes(180, 240, "png")
        val tarBytes = buildTarBytes(
            "pages/p10.png" to page2,
            "pages/p2.png" to page1,
            "ComicInfo.xml" to "<ComicInfo><Series>Tar Comic</Series></ComicInfo>".encodeToByteArray(),
        )
        val opener = DefaultComicBookOpener()
        val session = opener.openSource(ByteArrayRandomAccessSource(tarBytes), ComicFormat.CBT, "album.cbt")
        assertNotNull(session)
        session.use { s ->
            assertEquals(ComicFormat.CBT, s.format)
            assertEquals(2, s.pageCount)
            assertEquals(listOf("pages/p2.png", "pages/p10.png"), s.pages.map { it.entryName })
            assertEquals("Tar Comic", s.metadata?.series)
            val rendered = s.renderPage(0, maxWidthPx = 90)
            assertNotNull(rendered)
            assertEquals(90, rendered.width)
            assertEquals(120, rendered.height)
        }
    }

    @Test
    fun rejectsTraversalPaths() {
        assertNull(sanitizeComicEntryPath("../secret.png"))
        assertNull(sanitizeComicEntryPath("a/../../b.png"))
        assertEquals("a/b.png", sanitizeComicEntryPath("a\\./b.png"))
        assertFalse(isComicImageEntry("ComicInfo.xml"))
    }

    @Test
    fun opensCb7SevenZipArchiveWithLzma2NaturalOrderAndOutOfOrderReads() = runTest {
        val page1 = makeImageBytes(200, 300, "png")
        val page2 = makeImageBytes(360, 240, "jpg")
        val page10 = makeImageBytes(220, 310, "png")
        val infoXml = """<ComicInfo><Title>SevenZip Album</Title><Series>CB7 Saga</Series><Number>3</Number></ComicInfo>"""

        val tmpFile = Files.createTempFile("noteelus-test-", ".cb7").toFile()
        try {
            SevenZOutputFile(tmpFile).use { out ->
                out.setContentCompression(SevenZMethod.LZMA2)
                for ((name, bytes) in listOf(
                    "__MACOSX/._page1.png" to byteArrayOf(1, 2, 3),
                    "vol1/page10.png" to page10,
                    "vol1/page2.jpg" to page2,
                    "vol1/page1.png" to page1,
                    "ComicInfo.xml" to infoXml.encodeToByteArray(),
                )) {
                    val entry = SevenZArchiveEntry().apply {
                        this.name = name
                        this.size = bytes.size.toLong()
                    }
                    out.putArchiveEntry(entry)
                    out.write(bytes)
                    out.closeArchiveEntry()
                }
            }

            val opener = DefaultComicBookOpener()
            assertTrue(opener.supportsFormat(ComicFormat.CB7))

            // 1. Open from filesystem path
            val pathSession = opener.open(tmpFile.absolutePath, "album.cb7")
            assertNotNull(pathSession)
            pathSession.use { s ->
                assertEquals(ComicFormat.CB7, s.format)
                assertEquals(3, s.pageCount)
                assertEquals(listOf("vol1/page1.png", "vol1/page2.jpg", "vol1/page10.png"), s.pages.map { it.entryName })
                assertEquals("SevenZip Album", s.metadata?.title)
                assertEquals("CB7 Saga", s.metadata?.series)
                // Out-of-order random reads (page 2 -> page 0 -> page 1)
                assertContentEquals(page10, s.readPageBytes(2))
                assertContentEquals(page1, s.readPageBytes(0))
                assertContentEquals(page2, s.readPageBytes(1))
                val rendered = s.renderPage(0, maxWidthPx = 100)
                assertNotNull(rendered)
                assertEquals(100, rendered.width)
                assertEquals(150, rendered.height)
            }

            // 2. Open directly from RandomAccessByteSource (encrypted-vault streaming path)
            val cb7Bytes = tmpFile.readBytes()
            val streamSession = opener.openSource(ByteArrayRandomAccessSource(cb7Bytes), ComicFormat.CBZ, "misnamed.cbz")
            assertNotNull(streamSession)
            streamSession.use { s ->
                assertEquals(ComicFormat.CB7, s.format)
                assertEquals(3, s.pageCount)
                assertEquals(360 to 240, s.probePageDimensions(1))
            }
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun opensCbrRar4ArchiveWithComicInfoAndMagicSniffing() = runTest {
        val page1 = makeImageBytes(180, 270, "png")
        val page2 = makeImageBytes(300, 200, "jpg")
        val infoXml = """<ComicInfo><Title>Classic RAR4</Title><Series>Franco-Belge</Series><Number>1</Number></ComicInfo>"""

        val rar4Bytes = buildRar4StoreBytes(
            "Album/page10.jpg" to page2,
            "Album/page2.png" to page1,
            "ComicInfo.xml" to infoXml.encodeToByteArray(),
        )

        val opener = DefaultComicBookOpener()
        assertTrue(opener.supportsFormat(ComicFormat.CBR))

        // Open via RandomAccessByteSource with wrong hint to verify RAR4 magic sniffing
        val streamSession = opener.openSource(ByteArrayRandomAccessSource(rar4Bytes), ComicFormat.CBZ, "wrong.cbz")
        assertNotNull(streamSession)
        streamSession.use { s ->
            assertEquals(ComicFormat.CBR, s.format)
            assertEquals(2, s.pageCount)
            assertEquals(listOf("Album/page2.png", "Album/page10.jpg"), s.pages.map { it.entryName })
            assertEquals("Classic RAR4", s.metadata?.title)
            assertEquals("Franco-Belge", s.metadata?.series)
            assertContentEquals(page2, s.readPageBytes(1))
            assertContentEquals(page1, s.readPageBytes(0))
            val cover = s.renderPage(0, maxWidthPx = 90)
            assertNotNull(cover)
            assertEquals(90, cover.width)
            assertEquals(135, cover.height)
        }
    }

    @Test
    fun opensCbrRar5ArchiveWithComicInfoAndRandomAccess() = runTest {
        val page1 = makeImageBytes(240, 360, "png")
        val page2 = makeImageBytes(480, 300, "jpg")
        val infoXml = """<ComicInfo><Title>Modern RAR5</Title><Series>Manga Deluxe</Series><Manga>YesAndRightToLeft</Manga></ComicInfo>"""

        val rar5Bytes = buildRar5StoreBytes(
            "ch01/p10.jpg" to page2,
            "ch01/p2.png" to page1,
            "ComicInfo.xml" to infoXml.encodeToByteArray(),
        )

        val tmpFile = Files.createTempFile("noteelus-test-rar5-", ".cbr").toFile()
        try {
            tmpFile.writeBytes(rar5Bytes)
            val opener = DefaultComicBookOpener()

            // 1. Open from path
            val pathSession = opener.open(tmpFile.absolutePath, "manga.cbr")
            assertNotNull(pathSession)
            pathSession.use { s ->
                assertEquals(ComicFormat.CBR, s.format)
                assertEquals(2, s.pageCount)
                assertEquals(listOf("ch01/p2.png", "ch01/p10.jpg"), s.pages.map { it.entryName })
                assertEquals("Modern RAR5", s.metadata?.title)
                assertEquals(ComicMangaMode.YES_RIGHT_TO_LEFT, s.metadata?.manga)
                assertContentEquals(page2, s.readPageBytes(1))
                assertContentEquals(page1, s.readPageBytes(0))
                assertEquals(480 to 300, s.probePageDimensions(1))
                val rendered = s.renderPage(0, maxWidthPx = 120)
                assertNotNull(rendered)
                assertEquals(120, rendered.width)
                assertEquals(180, rendered.height)
            }

            // 2. Open directly from RandomAccessByteSource (vault streaming)
            val streamSession = opener.openSource(ByteArrayRandomAccessSource(rar5Bytes), ComicFormat.CBR, "manga.cbr")
            assertNotNull(streamSession)
            streamSession.use { s ->
                assertEquals(ComicFormat.CBR, s.format)
                assertEquals(2, s.pageCount)
            }
        } finally {
            tmpFile.delete()
        }
    }

    private fun buildRar4StoreBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        // RAR4 signature: Rar!\x1A\x07\x00
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00))

        // Main archive header (type 0x73, flags 0, size 13)
        run {
            val body = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
            body.put(0x73.toByte()) // HEAD_TYPE = MAIN
            body.putShort(0) // HEAD_FLAGS
            body.putShort(13) // HEAD_SIZE
            body.putShort(0) // reserved1
            body.putInt(0) // reserved2
            val bodyBytes = body.array()
            val crc = (crc32(bodyBytes) and 0xFFFFL).toInt()
            out.write(crc and 0xFF)
            out.write((crc ushr 8) and 0xFF)
            out.write(bodyBytes)
        }

        // File blocks (type 0x74, Store method 0x30)
        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val headerSize = 32 + nameBytes.size
            val body = ByteBuffer.allocate(headerSize - 2).order(ByteOrder.LITTLE_ENDIAN)
            body.put(0x74.toByte()) // HEAD_TYPE = FILE
            body.putShort(0x8000.toShort()) // HEAD_FLAGS: LONG_BLOCK (ADD_SIZE present)
            body.putShort(headerSize.toShort()) // HEAD_SIZE
            body.putInt(data.size) // PACK_SIZE
            body.putInt(data.size) // UNP_SIZE
            body.put(3.toByte()) // HOST_OS = Unix
            body.putInt(crc32(data).toInt()) // FILE_CRC
            body.putInt(0) // FTIME
            body.put(29.toByte()) // UNP_VER = 2.9
            body.put(0x30.toByte()) // METHOD = Store
            body.putShort(nameBytes.size.toShort()) // NAME_SIZE
            body.putInt(0) // ATTR
            body.put(nameBytes)
            val bodyBytes = body.array()
            val crc = (crc32(bodyBytes) and 0xFFFFL).toInt()
            out.write(crc and 0xFF)
            out.write((crc ushr 8) and 0xFF)
            out.write(bodyBytes)
            out.write(data)
        }

        // End of archive block (type 0x7B, flags 0x4000, size 7)
        run {
            val body = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            body.put(0x7B.toByte())
            body.putShort(0x4000.toShort())
            body.putShort(7)
            val bodyBytes = body.array()
            val crc = (crc32(bodyBytes) and 0xFFFFL).toInt()
            out.write(crc and 0xFF)
            out.write((crc ushr 8) and 0xFF)
            out.write(bodyBytes)
        }
        return out.toByteArray()
    }

    private fun buildRar5StoreBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        // RAR5 signature: Rar!\x1A\x07\x01\x00
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00))

        fun writeRar5Block(headerContent: ByteArray, dataPayload: ByteArray = ByteArray(0)) {
            val sizeVint = encodeVInt(headerContent.size.toLong())
            val crcBuf = ByteArray(sizeVint.size + headerContent.size)
            sizeVint.copyInto(crcBuf, 0)
            headerContent.copyInto(crcBuf, sizeVint.size)
            val crc = crc32(crcBuf)
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc.toInt()).array())
            out.write(crcBuf)
            if (dataPayload.isNotEmpty()) out.write(dataPayload)
        }

        // Main archive header (type=1, headerFlags=0, archiveFlags=0)
        run {
            val h = ByteArrayOutputStream()
            h.write(encodeVInt(1)) // HEAD_MAIN
            h.write(encodeVInt(0)) // header flags
            h.write(encodeVInt(0)) // archive flags
            writeRar5Block(h.toByteArray())
        }

        // File blocks (type=2, headerFlags=0x0002 HFL_DATA, fileFlags=0x0004 FFL_CRC32, method=0 Store)
        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val h = ByteArrayOutputStream()
            h.write(encodeVInt(2)) // HEAD_FILE
            h.write(encodeVInt(0x0002)) // HFL_DATA
            h.write(encodeVInt(data.size.toLong())) // data size
            h.write(encodeVInt(0x0004)) // file flags: CRC32 present
            h.write(encodeVInt(data.size.toLong())) // unpacked size
            h.write(encodeVInt(0)) // attributes
            h.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc32(data).toInt()).array())
            h.write(encodeVInt(0)) // compression info: version=0, method=0 (Store), dict=0
            h.write(encodeVInt(1)) // host OS = Unix
            h.write(encodeVInt(nameBytes.size.toLong()))
            h.write(nameBytes)
            writeRar5Block(h.toByteArray(), data)
        }

        // End of archive header (type=5, headerFlags=0, endFlags=0)
        run {
            val h = ByteArrayOutputStream()
            h.write(encodeVInt(5))
            h.write(encodeVInt(0))
            h.write(encodeVInt(0))
            writeRar5Block(h.toByteArray())
        }
        return out.toByteArray()
    }

    private fun encodeVInt(value: Long): ByteArray {
        var v = value
        val out = ByteArrayOutputStream()
        while (true) {
            var b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) b = b or 0x80
            out.write(b)
            if (v == 0L) break
        }
        return out.toByteArray()
    }

    private fun crc32(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value

    private fun makeImageBytes(width: Int, height: Int, format: String): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val out = ByteArrayOutputStream()
        ImageIO.write(img, format, out)
        return out.toByteArray()
    }

    private fun buildZipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun buildTarBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((name, data) in entries) {
            val header = ByteArray(512)
            val nameBytes = name.encodeToByteArray()
            nameBytes.copyInto(header, 0, 0, minOf(nameBytes.size, 100))
            "0000644\u0000".encodeToByteArray().copyInto(header, 100)
            "0000000\u0000".encodeToByteArray().copyInto(header, 108)
            "0000000\u0000".encodeToByteArray().copyInto(header, 116)
            val sizeOctal = data.size.toString(8).padStart(11, '0') + "\u0000"
            sizeOctal.encodeToByteArray().copyInto(header, 124)
            "00000000000\u0000".encodeToByteArray().copyInto(header, 136)
            for (i in 148 until 156) header[i] = ' '.code.toByte()
            header[156] = '0'.code.toByte()
            "ustar\u0000".encodeToByteArray().copyInto(header, 257)
            "00".encodeToByteArray().copyInto(header, 263)
            var sum = 0
            for (b in header) sum += (b.toInt() and 0xFF)
            val cksum = sum.toString(8).padStart(6, '0') + "\u0000 "
            cksum.encodeToByteArray().copyInto(header, 148)
            out.write(header)
            out.write(data)
            val rem = data.size % 512
            if (rem != 0) out.write(ByteArray(512 - rem))
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }
}
