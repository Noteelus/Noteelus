package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComicPlatformChallengerTest {

    private fun referenceSplitNaturalCompare(rawA: String, rawB: String): Int {
        fun compareSeg(a: String, b: String): Int {
            var ia = 0
            var ib = 0
            val lenA = a.length
            val lenB = b.length
            while (ia < lenA && ib < lenB) {
                val ca = a[ia]
                val cb = b[ib]
                if (ca.isDigit() && cb.isDigit()) {
                    val startA = ia
                    while (ia < lenA && a[ia].isDigit()) ia++
                    val startB = ib
                    while (ib < lenB && b[ib].isDigit()) ib++
                    val numA = a.substring(startA, ia)
                    val numB = b.substring(startB, ib)
                    val trimA = numA.trimStart('0')
                    val trimB = numB.trimStart('0')
                    if (trimA.length != trimB.length) return trimA.length.compareTo(trimB.length)
                    val valCmp = trimA.compareTo(trimB)
                    if (valCmp != 0) return valCmp
                    if (numA.length != numB.length) return numA.length.compareTo(numB.length)
                } else {
                    val la = ca.lowercaseChar()
                    val lb = cb.lowercaseChar()
                    if (la != lb) return la.compareTo(lb)
                    ia++
                    ib++
                }
            }
            return (lenA - ia).compareTo(lenB - ib)
        }

        val segA = rawA.replace('\\', '/').split('/')
        val segB = rawB.replace('\\', '/').split('/')
        val common = minOf(segA.size, segB.size)
        for (s in 0 until common) {
            val cmp = compareSeg(segA[s], segB[s])
            if (cmp != 0) return cmp
        }
        return segA.size.compareTo(segB.size)
    }

    private fun makeJpeg(width: Int, height: Int, rgb: Int = 0x336699): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, rgb xor ((x * 7 + y * 13) and 0xFF))
            }
        }
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    @Test
    fun comicNaturalSortMatchesReferenceSplitOnPathologicalInputs() {
        val inputs = listOf(
            "", "/", "//", "\\", "\\\\", "/\\/", "\\/\\",
            "/a", "a/", "//a//", "a\\\\b", "a/\\b", "a/b", "a/b/",
            "0", "00", "000", "0a", "00a", "a0", "a00",
            "00000000000000000000000000000001", "1", "2", "10",
            "9999999999999999999999999999999999999999",
            "10000000000000000000000000000000000000000",
            "ch02/p001.jpg", "ch2\\p1.jpg", "ch2/p1.jpg", "ch2/p1",
            "Épisode 2/page10", "épisode 02/page2", "İ/a", "i/a", "ı/a",
            "ß/1", "SS/1", "\uD83D\uDE00/2", "\uD83D\uDE00/10",
            "٢/a", "2/a", "٠٢/a",
        )
        val rng = Random(12345L)
        val tokens = listOf("", "/", "\\", "0", "00", "1", "01", "12", "99999999999999999999", "a", "A", "é", "É")
        val fuzzed = inputs + List(200) {
            buildString {
                repeat(rng.nextInt(1, 7)) { append(tokens[rng.nextInt(tokens.size)]) }
            }
        }
        for (a in fuzzed) {
            for (b in fuzzed) {
                val expected = referenceSplitNaturalCompare(a, b).coerceIn(-1, 1)
                val actual = ComicEntryNaturalComparator.compare(a, b).coerceIn(-1, 1)
                assertEquals(expected, actual, "Mismatch comparing '$a' vs '$b'")
            }
        }
    }

    @Test
    fun downscaleComicJpegAndBlurComicImageBitmapHandleBoundariesAndInvalidInputs() {
        // Corrupt & empty bytes
        assertNull(downscaleComicJpeg(ByteArray(0), maxWidthPx = 220, quality = 72))
        assertNull(downscaleComicJpeg(byteArrayOf(1, 2, 3, 4, 5), maxWidthPx = 220, quality = 72))
        val validJpeg = makeJpeg(220, 300)
        assertNull(downscaleComicJpeg(validJpeg, maxWidthPx = 0, quality = 72))
        assertNull(downscaleComicJpeg(validJpeg, maxWidthPx = -10, quality = 72))

        // Exact maxWidthPx boundary: 220 == 220 -> null; 221 > 220 -> downscaled to 220
        assertNull(downscaleComicJpeg(makeJpeg(220, 300), maxWidthPx = 220, quality = 72))
        val down221 = downscaleComicJpeg(makeJpeg(221, 300), maxWidthPx = 220, quality = 72)
        assertNotNull(down221)
        val dec221 = decodeComicImageBitmap(down221)
        assertNotNull(dec221)
        assertEquals(220, dec221.width)

        // Tiny < 16px and extreme aspect ratios for downscaleComicJpeg
        assertNull(downscaleComicJpeg(makeJpeg(1, 1), maxWidthPx = 220, quality = 72))
        val downWide = downscaleComicJpeg(makeJpeg(1200, 1), maxWidthPx = 220, quality = 72)
        assertNotNull(downWide)
        val decWide = decodeComicImageBitmap(downWide)
        assertNotNull(decWide)
        assertEquals(220, decWide.width)
        assertEquals(1, decWide.height)

        // blurComicImageBitmap: tiny < 16px, extreme aspect ratios, invalid/NaN/Infinite params
        val tinyImg = decodeComicImageBitmap(makeJpeg(4, 12))!!.picture
        val blurredTiny = blurComicImageBitmap(tinyImg, radiusPx = 12f, targetAspect = 0f, maxDimPx = 180)
        assertNotNull(blurredTiny)
        assertEquals(4, blurredTiny.width)
        assertEquals(12, blurredTiny.height)

        val oneByOne = decodeComicImageBitmap(makeJpeg(1, 1))!!.picture
        val blurred1x1 = blurComicImageBitmap(oneByOne, radiusPx = 20f, targetAspect = 100f, maxDimPx = 180)
        assertNotNull(blurred1x1)
        assertEquals(1, blurred1x1.width)
        assertEquals(1, blurred1x1.height)

        val normalImg = decodeComicImageBitmap(makeJpeg(300, 450))!!.picture
        assertNull(blurComicImageBitmap(normalImg, radiusPx = 0f))
        assertNull(blurComicImageBitmap(normalImg, radiusPx = -5f))
        assertNull(blurComicImageBitmap(normalImg, radiusPx = 10f, maxDimPx = 0))
        // NaN / Infinity radiusPx must NOT pass the guard and produce NaN sigma in Skia
        assertNull(blurComicImageBitmap(normalImg, radiusPx = Float.NaN), "NaN radiusPx should return null")
        assertNull(blurComicImageBitmap(normalImg, radiusPx = Float.POSITIVE_INFINITY), "Infinite radiusPx should return null")
    }

    @Test
    fun saveComicCoverBatchRejectsInvalidKeysAndNeverOverwritesUnderConcurrency() = runBlocking {
        val tempHome = Files.createTempDirectory("noteelus-challenger-plat")
        val prevOverride = appDataDirectoryOverride
        try {
            appDataDirectoryOverride = tempHome.toFile()
            val storage = FileStorageManagerImpl()

            // Invalid key rejection (including when mixed with valid keys or existingKeys)
            for (badKey in listOf("", ".", "..", "../evil", "dir/file", "dir\\file", "foo..bar", "space key")) {
                assertFailsWith<IllegalArgumentException>("Expected rejection for key '$badKey'") {
                    storage.saveComicCoverBatch(mapOf("valid_key" to byteArrayOf(1, 2, 3), badKey to byteArrayOf(4, 5, 6)))
                }
            }
            assertTrue(storage.existingComicCoverKeys().isEmpty(), "Failed validation must not leave partial writes")

            // Concurrent saveComicCoverBatch calls racing on the SAME new keys:
            // At most ONE writer may win each key, and the file bytes on disk MUST match the winner
            // (a losing caller must never overwrite the file AND must not report saving it).
            repeat(15) { round ->
                val keys = (0 until 20).map { "race_${round}_$it" }
                val payloadA = ByteArray(1024) { 0x11 }
                val payloadB = ByteArray(1024) { 0x22 }
                val mapA = keys.associateWith { payloadA }
                val mapB = keys.associateWith { payloadB }

                val (resA, resB) = coroutineScope {
                    val dA = async(Dispatchers.Default) { storage.saveComicCoverBatch(mapA) }
                    val dB = async(Dispatchers.Default) { storage.saveComicCoverBatch(mapB) }
                    dA.await() to dB.await()
                }

                for (k in keys) {
                    val inA = k in resA
                    val inB = k in resB
                    assertTrue(inA xor inB, "Expected exactly one winner for concurrent save of $k, got inA=$inA inB=$inB")
                    val onDisk = storage.readComicCoverBytes(k)
                    val expectedBytes = if (inA) payloadA else payloadB
                    assertContentEquals(expectedBytes, onDisk, "File on disk for $k does not match reported winner")
                }
            }
        } finally {
            appDataDirectoryOverride = prevOverride
            tempHome.toFile().deleteRecursively()
        }
    }
}
