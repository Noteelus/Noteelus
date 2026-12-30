package com.melanoxy.noteelus.core.platform

import kotlinx.coroutines.test.runTest
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopComicExternalFolderAccessTest {

    @Test
    fun scansNestedComicsAndPdfsAndSkipsHiddenFiles() = runTest {
        val root = Files.createTempDirectory("noteelus-ext-comics-test")
        try {
            val seriesDir = Files.createDirectories(root.resolve("Pepper & Carrot"))
            val hiddenDir = Files.createDirectories(root.resolve(".hidden"))
            Files.write(seriesDir.resolve("Tome 1.cbz"), buildTestCbz("Pepper & Carrot", "1"))
            Files.write(seriesDir.resolve("Tome 2.cbz"), buildTestCbz("Pepper & Carrot", "2"))
            Files.write(root.resolve("standalone.pdf"), byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D))
            Files.write(root.resolve(".secret.cbz"), buildTestCbz("Hidden", "1"))
            Files.write(hiddenDir.resolve("ignored.cbz"), buildTestCbz("Hidden", "2"))
            Files.write(root.resolve("notes.txt"), "not a comic".encodeToByteArray())

            val access = DesktopComicExternalFolderAccess()
            val source = ComicExternalSource(
                id = externalComicSourceId(root.toString()),
                displayName = "BD",
                path = root.toString(),
            )

            val scanned = access.scanFolder(source)
            assertTrue(scanned.isAccessible)
            assertEquals(
                listOf("Pepper & Carrot/Tome 1.cbz", "Pepper & Carrot/Tome 2.cbz", "standalone.pdf"),
                scanned.entries.map { it.relativePath },
            )
            assertEquals("Pepper & Carrot", scanned.entries.first().parentFolderName)

            val opener = DefaultComicBookOpener()
            val firstEntry = scanned.entries.first()
            val info = access.infoOf(firstEntry, source, opener)
            assertNotNull(info)
            assertEquals(2, info.pageCount)
            assertEquals("Pepper & Carrot", info.metadata?.series)

            val cover = access.renderCover(firstEntry, source, opener, maxWidthPx = 200)
            assertNotNull(cover)
            assertTrue(cover.width > 0 && cover.height > 0)

            val missingSource = source.copy(path = root.resolve("does-not-exist").toString())
            val missingScan = access.scanFolder(missingSource)
            assertFalse(missingScan.isAccessible)
            assertTrue(missingScan.entries.isEmpty())

            assertTrue(firstEntry.key.startsWith(EXTERNAL_COMIC_KEY_PREFIX))
            assertNotEquals(firstEntry.key, scanned.entries[1].key)
            assertEquals(firstEntry.key, externalComicKey(source.id, "Pepper & Carrot/Tome 1.cbz"))

            // Volume-independent content fingerprint stays identical when copied/renamed across folders
            val origFp = access.computeFingerprint(firstEntry, source)
            assertNotNull(origFp)
            assertTrue(origFp.startsWith(CONTENT_FINGERPRINT_KEY_PREFIX))

            val otherRoot = Files.createTempDirectory("noteelus-ext-comics-moved")
            try {
                val movedBytes = Files.readAllBytes(seriesDir.resolve("Tome 1.cbz"))
                Files.write(otherRoot.resolve("Renamed_Copy.cbz"), movedBytes)
                val otherSource = ComicExternalSource(
                    id = externalComicSourceId(otherRoot.toString()),
                    displayName = "Autre disque",
                    path = otherRoot.toString(),
                )
                val movedEntry = access.scanFolder(otherSource).entries.single()
                assertNotEquals(firstEntry.key, movedEntry.key)
                assertEquals(origFp, access.computeFingerprint(movedEntry, otherSource))

                val differentFp = access.computeFingerprint(scanned.entries[1], source)
                assertNotEquals(origFp, differentFp)
            } finally {
                otherRoot.toFile().deleteRecursively()
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun buildTestCbz(series: String, number: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            val xml = "<ComicInfo><Title>Ep $number</Title><Series>$series</Series><Number>$number</Number></ComicInfo>"
            zos.putNextEntry(ZipEntry("ComicInfo.xml"))
            zos.write(xml.encodeToByteArray())
            zos.closeEntry()

            val img = BufferedImage(40, 60, BufferedImage.TYPE_INT_RGB)
            val png = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
            for (name in listOf("01.png", "02.png")) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(png)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
