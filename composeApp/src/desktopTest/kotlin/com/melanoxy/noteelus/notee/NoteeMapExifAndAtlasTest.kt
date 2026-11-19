package com.melanoxy.noteelus.notee

import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeMapExifAndAtlasTest {

    @Test
    fun decodesEmbeddedNaturalEarthWorldAtlas() = runBlocking {
        val atlas = NoteeMapWorldData.load()
        assertTrue(atlas.landRings.size >= 300, "Expected >= 300 land rings, got ${atlas.landRings.size}")
        assertTrue(atlas.countries.size >= 170, "Expected >= 170 countries, got ${atlas.countries.size}")
        assertTrue(atlas.dots.size >= 3500, "Expected >= 3500 globe dots, got ${atlas.dots.size}")

        assertEquals("FR", atlas.findCountryIso(2.3522f, 48.8566f))
        assertEquals("JP", atlas.findCountryIso(135.7681f, 35.0116f))
        assertEquals("KR", atlas.findCountryIso(126.9780f, 37.5665f))
        assertEquals("Japon", atlas.countryName("JP", french = true))
        assertEquals("Japan", atlas.countryName("JP", french = false))
    }

    @Test
    fun decodesEmbeddedPlacesIndexAndSearchesFrenchAndEnglish() = runBlocking {
        val index = NoteeMapPlaces.load()
        assertTrue(index.entries.size >= 7000, "Expected >= 7000 indexed places, got ${index.entries.size}")

        val paris = index.resolveName("Paris")
        assertNotNull(paris)
        assertEquals("FR", paris.iso)
        assertTrue(abs(paris.lat - 48.85) < 0.2 && abs(paris.lon - 2.35) < 0.2)

        val seoul = index.resolveName("Séoul")
        assertNotNull(seoul)
        assertEquals("KR", seoul.iso)

        val japon = index.resolveName("Japon")
        assertNotNull(japon)
        assertEquals("JP", japon.iso)
        assertTrue(japon.isCountry)

        val kyotoMatches = index.search("kyot", limit = 5)
        assertTrue(kyotoMatches.any { it.name.equals("Kyoto", ignoreCase = true) && it.iso == "JP" })

        val londonMatches = index.search("Londres", limit = 5)
        assertTrue(londonMatches.any { it.iso == "GB" })
    }

    @Test
    fun parsesPhotonOnlineGeocoderResponse() = runBlocking {
        val fakeJson = """
            {
              "features": [
                {
                  "geometry": { "coordinates": [135.7681, 35.0116] },
                  "properties": {
                    "name": "Kyoto",
                    "countrycode": "jp",
                    "country": "Japon",
                    "state": "Préfecture de Kyoto",
                    "type": "city"
                  }
                }
              ]
            }
        """.trimIndent()
        val fetcher = object : NoteeApiFetcher {
            override suspend fun get(request: NoteeApiRequest): NoteeApiFetch {
                assertEquals("photon.komoot.io", request.host)
                assertTrue("Kyoto" in request.url)
                return NoteeApiFetch.Answer(fakeJson)
            }
        }
        val results = searchOnlinePlaces("Kyoto", fetcher, lang = "fr")
        assertEquals(1, results.size)
        val first = results.single()
        assertEquals("Kyoto", first.name)
        assertEquals("JP", first.iso)
        assertTrue(first.isOnlineResult)
        assertEquals("Préfecture de Kyoto, Japon", first.countryLabel)
        assertTrue(abs(first.lat - 35.0116) < 0.0001)
    }

    @Test
    fun extractsGpsAndDateFromLittleEndianAndBigEndianExifJpegs() {
        val kyotoJpeg = buildSyntheticExifJpeg(
            littleEndian = true,
            latRef = 'N', latDeg = 35, latMin = 0, latSecNum = 4176, latSecDen = 100, // 35.0116
            lonRef = 'E', lonDeg = 135, lonMin = 46, lonSecNum = 516, lonSecDen = 100, // 135.7681
            dateTime = "2026:04:07 14:32:10",
        )
        val kyotoExif = readMapPhotoExif(kyotoJpeg)
        assertTrue(kyotoExif.hasCoordinates)
        assertTrue(abs(kyotoExif.lat!! - 35.0116) < 0.001, "lat=${kyotoExif.lat}")
        assertTrue(abs(kyotoExif.lon!! - 135.7681) < 0.001, "lon=${kyotoExif.lon}")
        assertEquals("2026-04-07", kyotoExif.date)

        val buenosAiresJpeg = buildSyntheticExifJpeg(
            littleEndian = false,
            latRef = 'S', latDeg = 34, latMin = 36, latSecNum = 1332, latSecDen = 100, // -34.6037
            lonRef = 'W', lonDeg = 58, lonMin = 22, lonSecNum = 5376, lonSecDen = 100, // -58.3816
            dateTime = "2025:11:19 09:05:00",
        )
        val baExif = readMapPhotoExif(buenosAiresJpeg)
        assertTrue(baExif.hasCoordinates)
        assertTrue(abs(baExif.lat!! - (-34.6037)) < 0.001, "lat=${baExif.lat}")
        assertTrue(abs(baExif.lon!! - (-58.3816)) < 0.001, "lon=${baExif.lon}")
        assertEquals("2025-11-19", baExif.date)

        // Malformed / non-JPEG bytes must safely return empty EXIF without throwing
        val nonJpeg = readMapPhotoExif("not a jpeg at all".encodeToByteArray())
        assertFalse(nonJpeg.hasCoordinates)
        assertNull(nonJpeg.date)
    }

    // Minimal valid JPEG + APP1 Exif + TIFF IFD0 + GPS IFD builder for testing both byte orders
    private fun buildSyntheticExifJpeg(
        littleEndian: Boolean,
        latRef: Char,
        latDeg: Int,
        latMin: Int,
        latSecNum: Int,
        latSecDen: Int,
        lonRef: Char,
        lonDeg: Int,
        lonMin: Int,
        lonSecNum: Int,
        lonSecDen: Int,
        dateTime: String,
    ): ByteArray {
        val tiff = ByteArray(256)
        fun putU16(off: Int, v: Int) {
            if (littleEndian) {
                tiff[off] = (v and 0xFF).toByte()
                tiff[off + 1] = ((v ushr 8) and 0xFF).toByte()
            } else {
                tiff[off] = ((v ushr 8) and 0xFF).toByte()
                tiff[off + 1] = (v and 0xFF).toByte()
            }
        }
        fun putU32(off: Int, v: Int) {
            if (littleEndian) {
                tiff[off] = (v and 0xFF).toByte()
                tiff[off + 1] = ((v ushr 8) and 0xFF).toByte()
                tiff[off + 2] = ((v ushr 16) and 0xFF).toByte()
                tiff[off + 3] = ((v ushr 24) and 0xFF).toByte()
            } else {
                tiff[off] = ((v ushr 24) and 0xFF).toByte()
                tiff[off + 1] = ((v ushr 16) and 0xFF).toByte()
                tiff[off + 2] = ((v ushr 8) and 0xFF).toByte()
                tiff[off + 3] = (v and 0xFF).toByte()
            }
        }
        fun putIfdEntry(off: Int, tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            putU16(off, tag)
            putU16(off + 2, type)
            putU32(off + 4, count)
            putU32(off + 8, valueOrOffset)
        }

        // TIFF Header (bytes 0..7)
        tiff[0] = (if (littleEndian) 'I' else 'M').code.toByte()
        tiff[1] = (if (littleEndian) 'I' else 'M').code.toByte()
        putU16(2, 42)
        putU32(4, 8) // IFD0 at offset 8

        // IFD0 at offset 8: 2 entries (DateTime 0x0132, GPSInfoIFDPointer 0x8825)
        val dateOffset = 40
        val gpsIfdOffset = 64
        putU16(8, 2)
        putIfdEntry(10, 0x0132, 2, dateTime.length + 1, dateOffset)
        putIfdEntry(22, 0x8825, 4, 1, gpsIfdOffset)
        putU32(34, 0) // next IFD = 0

        dateTime.encodeToByteArray().copyInto(tiff, dateOffset)

        // GPS IFD at offset 64: 4 entries (LatRef, Lat, LonRef, Lon)
        val latRatOffset = 128
        val lonRatOffset = 152
        putU16(gpsIfdOffset, 4)
        // ASCII ref stored inline in first byte of value field (offset + 8)
        putU16(gpsIfdOffset + 2, 0x0001); putU16(gpsIfdOffset + 4, 2); putU32(gpsIfdOffset + 6, 2)
        tiff[gpsIfdOffset + 10] = latRef.code.toByte()
        putIfdEntry(gpsIfdOffset + 14, 0x0002, 5, 3, latRatOffset)
        putU16(gpsIfdOffset + 26, 0x0003); putU16(gpsIfdOffset + 28, 2); putU32(gpsIfdOffset + 30, 2)
        tiff[gpsIfdOffset + 34] = lonRef.code.toByte()
        putIfdEntry(gpsIfdOffset + 38, 0x0004, 5, 3, lonRatOffset)
        putU32(gpsIfdOffset + 50, 0)

        // Lat 3 rationals (24 bytes)
        putU32(latRatOffset, latDeg); putU32(latRatOffset + 4, 1)
        putU32(latRatOffset + 8, latMin); putU32(latRatOffset + 12, 1)
        putU32(latRatOffset + 16, latSecNum); putU32(latRatOffset + 20, latSecDen)
        // Lon 3 rationals (24 bytes)
        putU32(lonRatOffset, lonDeg); putU32(lonRatOffset + 4, 1)
        putU32(lonRatOffset + 8, lonMin); putU32(lonRatOffset + 12, 1)
        putU32(lonRatOffset + 16, lonSecNum); putU32(lonRatOffset + 20, lonSecDen)

        val exifHeader = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)
        val app1Len = 2 + exifHeader.size + tiff.size
        val out = ByteArray(2 + 2 + app1Len + 2)
        out[0] = 0xFF.toByte(); out[1] = 0xD8.toByte() // SOI
        out[2] = 0xFF.toByte(); out[3] = 0xE1.toByte() // APP1
        out[4] = ((app1Len ushr 8) and 0xFF).toByte()
        out[5] = (app1Len and 0xFF).toByte()
        exifHeader.copyInto(out, 6)
        tiff.copyInto(out, 6 + exifHeader.size)
        out[out.lastIndex - 1] = 0xFF.toByte(); out[out.lastIndex] = 0xD9.toByte() // EOI
        return out
    }
}
