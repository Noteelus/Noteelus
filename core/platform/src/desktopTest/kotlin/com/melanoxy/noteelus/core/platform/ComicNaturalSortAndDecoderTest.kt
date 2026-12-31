package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicNaturalSortAndDecoderTest {

    private fun buildSampleJpegBytes(width: Int = 420, height: Int = 600): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.paint = GradientPaint(0f, 0f, Color(42, 74, 128), width.toFloat(), height.toFloat(), Color(210, 95, 60))
            g.fillRect(0, 0, width, height)
            val rng = Random(42L)
            for (y in 0 until height step 2) {
                for (x in 0 until width step 2) {
                    val v = rng.nextInt(256)
                    img.setRGB(x, y, (v shl 16) or ((v * 3 and 0xFF) shl 8) or (255 - v))
                }
            }
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    @Test
    fun naturalSortBaseline5000PathsAnd240kComparisons() {
        val folders = (0 until 1_114).map { idx ->
            val group = idx / 25
            val sep = if (idx % 3 == 0) "\\" else "/"
            "Collection_${group.toString().padStart(2, '0')}${sep}Folder_${idx}"
        }
        val paths = ArrayList<String>(5_000)
        for (i in 0 until 5_000) {
            val folder = folders[i % folders.size]
            val issue = (i % 45) + 1
            val padded = if (i % 4 == 0) issue.toString().padStart(3, '0') else issue.toString()
            paths += "$folder/Serie_${i % 1_165}/Tome_${padded}_Page_${(i % 20) + 1}.jpg"
        }

        // Warmup
        paths.sortedWith(ComicEntryNaturalComparator)

        // Benchmark direct 240,000 comparison pairs
        val n = paths.size
        var acc = 0
        val startNs = System.nanoTime()
        for (i in 0 until 240_000) {
            val a = paths[(i * 7) % n]
            val b = paths[(i * 13 + 1) % n]
            acc += ComicEntryNaturalComparator.compare(a, b)
        }
        val cmpMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("[BENCH] natural_sort_240k_ms=$cmpMs (acc=$acc)")

        // Verify natural ordering invariants
        val sample = listOf("ch2/page10.jpg", "ch10/page1.jpg", "ch2\\page2.jpg", "ch02/page02.jpg")
        val sorted = sample.sortedWith(ComicEntryNaturalComparator)
        assertEquals(listOf("ch2\\page2.jpg", "ch2/page10.jpg", "ch02/page02.jpg", "ch10/page1.jpg"), sorted)
    }

    @Test
    fun imageDecodeEncodeAndFileStorage500CoversBaseline() = runBlocking {
        val sampleJpeg = buildSampleJpegBytes(420, 600)
        assertTrue(sampleJpeg.size > 20_000, "Expected realistic >20KB sample JPEG, got ${sampleJpeg.size}")

        // Warmup decode + encode
        val warm = decodeComicImageBitmap(sampleJpeg, maxWidthPx = 220)
        assertNotNull(warm)
        val warmEnc = encodeComicBitmapToJpeg(warm.picture, quality = 72)
        assertNotNull(warmEnc)

        val decEncStartNs = System.nanoTime()
        var totalEncodedBytes = 0L
        repeat(100) {
            val dec = decodeComicImageBitmap(sampleJpeg, maxWidthPx = 220)
            assertNotNull(dec)
            val enc = encodeComicBitmapToJpeg(dec.picture, quality = 72)
            assertNotNull(enc)
            totalEncodedBytes += enc.size
        }
        val decEncMs = (System.nanoTime() - decEncStartNs) / 1_000_000.0
        println("[BENCH] decode_encode_100_ms=$decEncMs (avg_encoded_bytes=${totalEncodedBytes / 100})")

        val tempHome = Files.createTempDirectory("noteelus-plat-perf")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()
            val keys = (0 until 500).map { i -> "fp_${i.toString().padStart(24, '0')}" }

            val saveStartNs = System.nanoTime()
            for (k in keys) {
                storage.saveComicCover(k, warmEnc)
            }
            val saveMs = (System.nanoTime() - saveStartNs) / 1_000_000.0
            println("[BENCH] storage_save_500_ms=$saveMs")

            val scanStartNs = System.nanoTime()
            val existing = storage.existingComicCoverKeys()
            val scanMs = (System.nanoTime() - scanStartNs) / 1_000_000.0
            assertEquals(500, existing.size)
            println("[BENCH] storage_existing_keys_500_ms=$scanMs")

            val existsStartNs = System.nanoTime()
            var hitCount = 0
            for (k in keys) {
                if (storage.comicCoverExists(k)) hitCount++
            }
            val existsMs = (System.nanoTime() - existsStartNs) / 1_000_000.0
            assertEquals(500, hitCount)
            println("[BENCH] storage_exists_500_ms=$existsMs")

            // M1: readComicCoverBytes & saveComicCoverBatch on 1,000 files + strict non-overwrite guarantee
            val batchKeys = (0 until 1_000).map { i -> "fp_batch_${i.toString().padStart(18, '0')}" }
            val sentinelKey = batchKeys.first()
            val sentinelBytes = byteArrayOf(11, 22, 33, 44, 55)
            storage.saveComicCover(sentinelKey, sentinelBytes)

            val batchMap = LinkedHashMap<String, ByteArray>(batchKeys.size)
            for (k in batchKeys) {
                batchMap[k] = warmEnc
            }
            val batchStartNs = System.nanoTime()
            val savedMap = storage.saveComicCoverBatch(batchMap, existingKeys = emptySet())
            val batchMs = (System.nanoTime() - batchStartNs) / 1_000_000.0
            assertEquals(999, savedMap.size)
            assertTrue(sentinelKey !in savedMap, "Existing cover must never be overwritten by saveComicCoverBatch")
            assertContentEquals(sentinelBytes, storage.readComicCoverBytes(sentinelKey))

            val readStartNs = System.nanoTime()
            var readOk = 0
            for (k in batchKeys) {
                if (storage.readComicCoverBytes(k)?.isNotEmpty() == true) readOk++
            }
            val readMs = (System.nanoTime() - readStartNs) / 1_000_000.0
            assertEquals(1_000, readOk)
            println("[BENCH] storage_save_batch_1000_ms=$batchMs")
            println("[BENCH] storage_read_cover_1000_ms=$readMs")
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }

    @Test
    fun downscaleComicJpegAndBlurComicImageBitmapContracts() {
        val smallJpeg = buildSampleJpegBytes(180, 260)
        assertNull(downscaleComicJpeg(smallJpeg, maxWidthPx = 220, quality = 72))

        val largeJpeg = buildSampleJpegBytes(420, 600)
        val warmDown = downscaleComicJpeg(largeJpeg, maxWidthPx = 220, quality = 72)
        assertNotNull(warmDown)
        val decodedDown = decodeComicImageBitmap(warmDown)
        assertNotNull(decodedDown)
        assertTrue(decodedDown.width <= 220, "Expected width <= 220, got ${decodedDown.width}")

        val downStartNs = System.nanoTime()
        repeat(100) {
            val out = downscaleComicJpeg(largeJpeg, maxWidthPx = 220, quality = 72)
            assertNotNull(out)
        }
        val downMs = (System.nanoTime() - downStartNs) / 1_000_000.0
        println("[BENCH] downscale_jpeg_100_ms=$downMs")

        val decodedFull = decodeComicImageBitmap(largeJpeg)
        assertNotNull(decodedFull)
        val blurred = blurComicImageBitmap(
            bitmap = decodedFull.picture,
            radiusPx = 24f,
            targetAspect = 4f,
            maxDimPx = 180,
        )
        assertNotNull(blurred)
        assertTrue(blurred.width in 16..180, "Expected blurred width in 16..180, got ${blurred.width}")
        assertTrue(blurred.height in 16..180, "Expected blurred height in 16..180, got ${blurred.height}")
        val pixels = IntArray(blurred.width * blurred.height)
        blurred.readPixels(pixels)
        assertTrue(pixels.any { (it ushr 24) != 0 && (it and 0x00FFFFFF) != 0 }, "Expected non-empty blurred pixels")
    }
}
