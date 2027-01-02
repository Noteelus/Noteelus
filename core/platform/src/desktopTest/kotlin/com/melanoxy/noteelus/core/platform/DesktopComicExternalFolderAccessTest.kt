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
            assertEquals(true, access.probeAccessible(source))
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
            assertEquals(false, access.probeAccessible(missingSource))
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

    @Test
    fun roundTripsPortableCacheValidatesKeysHandlesTruncationAndIsSkippedByScan() = runTest {
        val root = Files.createTempDirectory("noteelus-portable-cache-test")
        try {
            val access = DesktopComicExternalFolderAccess()
            val source = ComicExternalSource(
                id = externalComicSourceId(root.toString()),
                displayName = "BD",
                path = root.toString(),
            )
            Files.write(root.resolve("Album.cbz"), buildTestCbz("S", "1"))

            // Key validation rejects traversal, uppercase, wrong prefix, wrong length
            val keyA = "fp_0123456789abcdef01234567"
            val keyB = "fp_fedcba9876543210fedcba98"
            val badKey = "fp_../evil"
            assertTrue(isValidPortableComicKey(keyA))
            assertTrue(isValidPortableComicKey(keyB))
            assertFalse(isValidPortableComicKey(badKey))
            assertFalse(isValidPortableComicKey("fp_0123456789ABCDEF01234567"))
            assertFalse(isValidPortableComicKey("ext_0123456789abcdef01234567"))

            val indexBytes = """{"schemaVersion":1,"entries":[]}""".encodeToByteArray()
            assertTrue(access.writePortableIndexBytes(source, indexBytes))
            assertEquals(indexBytes.decodeToString(), access.readPortableIndexBytes(source)?.decodeToString())

            val jpegA = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0x03)
            val jpegB = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x04, 0x05, 0x06, 0x07)
            val map = mapOf(keyA to jpegA, keyB to jpegB, badKey to jpegA)
            assertTrue(access.writePortableCovers(source, listOf(keyA, badKey, keyB, keyA)) { map[it] })

            // Selective streaming via shouldDecode skips keyA and returns only keyB
            val received = mutableMapOf<String, ByteArray>()
            val count = access.streamPortableCovers(
                source = source,
                shouldDecode = { it == keyB },
                onCover = { k, bytes -> received[k] = bytes },
            )
            assertEquals(1, count)
            assertEquals(setOf(keyB), received.keys)
            assertTrue(jpegB.contentEquals(received[keyB]))

            // Truncated tail after valid first record still imports keyA cleanly
            val coversPath = root.resolve(PORTABLE_COMIC_CACHE_DIR).resolve(PORTABLE_COMIC_COVERS_FILE)
            val fullBytes = Files.readAllBytes(coversPath)
            Files.write(coversPath, fullBytes.copyOf(fullBytes.size - 3))
            val afterTrunc = mutableMapOf<String, ByteArray>()
            val truncCount = access.streamPortableCovers(
                source = source,
                shouldDecode = { true },
                onCover = { k, bytes -> afterTrunc[k] = bytes },
            )
            assertEquals(1, truncCount)
            assertEquals(setOf(keyA), afterTrunc.keys)

            // Hidden `.noteelus-comics/` cache folder is ignored by comic folder scans
            val scanned = access.scanFolder(source)
            assertEquals(listOf("Album.cbz"), scanned.entries.map { it.relativePath })
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun deletesFileInsideSourceRootPrunesEmptyFoldersAndRejectsOutsidePaths() = runTest {
        val root = Files.createTempDirectory("noteelus-ext-delete-root")
        val outside = Files.createTempDirectory("noteelus-ext-delete-outside")
        try {
            val nestedDir = Files.createDirectories(root.resolve("Series/Sub"))
            val target = nestedDir.resolve("Dup.cbz")
            val secretOutside = outside.resolve("Outside.cbz")
            Files.write(target, buildTestCbz("S", "1"))
            Files.write(secretOutside, buildTestCbz("O", "1"))

            val access = DesktopComicExternalFolderAccess()
            val source = ComicExternalSource(
                id = externalComicSourceId(root.toString()),
                displayName = "BD",
                path = root.toString(),
            )
            assertTrue(access.canDeleteFiles)

            // Rejects path outside source root
            val outsideEntry = ComicExternalFileEntry(
                sourceId = source.id,
                relativePath = "../Outside.cbz",
                uriOrPath = secretOutside.toString(),
                fileName = "Outside.cbz",
                format = ComicFormat.CBZ,
                sizeBytes = Files.size(secretOutside),
                lastModifiedMillis = 0L,
            )
            assertFalse(access.deleteFile(outsideEntry, source))
            assertTrue(Files.exists(secretOutside))

            // Deletes valid file and prunes empty nested subfolders up to root
            val validEntry = ComicExternalFileEntry(
                sourceId = source.id,
                relativePath = "Series/Sub/Dup.cbz",
                uriOrPath = target.toString(),
                fileName = "Dup.cbz",
                format = ComicFormat.CBZ,
                sizeBytes = Files.size(target),
                lastModifiedMillis = 0L,
            )
            assertTrue(access.deleteFile(validEntry, source))
            assertFalse(Files.exists(target))
            assertFalse(Files.exists(nestedDir))
            assertFalse(Files.exists(root.resolve("Series")))
            assertTrue(Files.exists(root))
        } finally {
            root.toFile().deleteRecursively()
            outside.toFile().deleteRecursively()
        }
    }

    @Test
    fun readsNativeDateAddedSeparatelyFromBackdatedMtimeForUnicodePath() = runTest {
        val root = Files.createTempDirectory("noteelus-ext-date-added-test")
        try {
            val file = root.resolve("Astérix - T01.cbz")
            Files.write(file, buildTestCbz("Astérix", "1"))
            val backdatedMillis = 1_500_000_000_000L // 2017-07-14
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(backdatedMillis))

            val access = DesktopComicExternalFolderAccess()
            val source = ComicExternalSource(
                id = externalComicSourceId(root.toString()),
                displayName = "BD",
                path = root.toString(),
            )
            val entry = access.scanFolder(source).entries.single()
            assertEquals(backdatedMillis, entry.lastModifiedMillis)
            val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
            if (isMac) {
                assertTrue(
                    entry.addedAtMillis > 1_700_000_000_000L,
                    "Expected macOS ATTR_CMN_ADDEDTIME to reflect real date added, got ${entry.addedAtMillis}",
                )
            } else {
                assertTrue(entry.addedAtMillis >= backdatedMillis)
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
