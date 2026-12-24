package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.filekit.exif.isHeifContainer
import com.melanoxy.noteelus.core.filekit.exif.readMapPhotoExif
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
        assertTrue(index.entries.size >= 60_000, "Expected >= 60000 indexed places, got ${index.entries.size}")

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
    fun findsTheTownsOfTheSecondListWithoutMovingTheStopsOfTheNotes() = runBlocking {
        val index = NoteeMapPlaces.load()
        for ((typed, iso) in listOf("Avignon" to "FR", "cannes" to "FR", "Colmar" to "FR", "Sintra" to "PT", "targu mures" to "RO")) {
            assertEquals(iso, index.search(typed, limit = 7).firstOrNull()?.iso, typed)
            assertEquals(iso, index.resolveName(typed)?.iso, typed)
        }
        // From the official list of communes: absent from GeoNames, named otherwise there, or a homonym
        assertEquals("Bourgoin-Jallieu", index.search("Bourgoin", limit = 7).first().name)
        assertEquals("Dunkerque", index.search("Dunkerque", limit = 7).first().name)
        assertEquals("Évry-Courcouronnes", index.search("evry", limit = 7).first().name)
        assertTrue(index.search("Valence", limit = 7).any { it.name == "Valence (Tarn-et-Garonne)" })
        assertTrue(index.search("Tolède", limit = 7).any { it.iso == "ES" })
        assertTrue(index.search("Valence", limit = 7).map { it.iso }.containsAll(listOf("ES", "FR")))

        // What a note already names stays where it was, though a smaller town now has exactly that name
        assertEquals("US", index.resolveName("Washington")?.iso)
        assertEquals("ES", index.resolveName("Valence")?.iso)
        assertEquals("Saint-Nazaire", index.resolveName("Saint-Nazaire")?.name) // and not the one of Pyrénées-Orientales
        assertEquals("FR", index.resolveName("Poitier")?.iso)
        // A half-typed name is never completed with a small town
        assertNull(index.resolveName("Avign"))

        assertEquals("Paris", index.nearestCity(48.8867, 2.3431, withinKm = 75.0)?.name) // Montmartre, closer to Saint-Ouen
        assertEquals("Avignon", index.nearestCity(43.951, 4.807, withinKm = 75.0)?.name)
        assertNull(index.nearestCity(-40.0, -30.0, withinKm = 75.0)) // the middle of the ocean
    }

    @Test
    fun aTownOfTheSecondListIsWrittenWithItsCoordinates() = runBlocking {
        val index = NoteeMapPlaces.load()
        fun written(name: String): String {
            val place = index.search(name, limit = 1).single()
            return formatNoteeMapStopBlock(NoteeMapStop(place.name, place.lat, place.lon, place.iso), resolvePlace = index::resolveName)
        }
        // An older version of the app on another device only knows the first list
        assertEquals("- Tokyo", written("Tokyo"))
        val avignon = written("Avignon")
        assertTrue("  coords: 43." in avignon && "  pays: FR" in avignon, avignon)

        fun choice(note: String, label: String): String? {
            val trigger = noteeSuggestionTriggerAt(note, note.indexOf("- ") + 2 + label.substringBefore(" (").length)
            return noteeSuggestionsOf(assertNotNull(trigger), emptyList(), emptyList())?.choices?.firstOrNull { it.label == label }?.insert
        }
        assertEquals("Tokyo", choice("```map-3d\n- Tokyo\n```", "Tokyo (JP)") ?: "Tokyo")
        val valence = assertNotNull(choice("```map-3d\n- Valence\n```", "Valence (FR)"))
        assertTrue(valence.startsWith("Valence\n  coords: 44.") && valence.endsWith("\n  pays: FR"), valence)
        // Coordinates already under the name are not written twice
        assertEquals("Valence", choice("```map-3d\n- Valence\n  date: 2026-04-02\n  coords: 1.0, 2.0\n```", "Valence (FR)"))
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
        val results = assertNotNull(searchOnlinePlaces("Kyoto", fetcher, lang = "fr"))
        assertEquals(1, results.size)
        val first = results.single()
        assertEquals("Kyoto", first.name)
        assertEquals("JP", first.iso)
        assertTrue(first.isOnlineResult)
        assertEquals("Préfecture de Kyoto, Japon", first.countryLabel)
        assertTrue(abs(first.lat - 35.0116) < 0.0001)
    }

    @Test
    fun anOnlineSearchPutsThePlacesFirstAndTellsAFailureFromNoResult() = runBlocking {
        fun feature(name: String, key: String, value: String, lat: Double, lon: Double) =
            """{"geometry":{"coordinates":[$lon,$lat]},"properties":{"name":"$name","osm_key":"$key","osm_value":"$value","countrycode":"FR","country":"France"}}"""
        fun answering(answer: NoteeApiFetch) = object : NoteeApiFetcher {
            override suspend fun get(request: NoteeApiRequest) = answer
        }
        val etretat = listOf(
            feature("Etretat", "information", "guidepost", 49.5267, 0.3100),
            feature("Etretat Aventure", "tourism", "hotel", 49.70, 0.21),
            feature("Étretat", "place", "village", 49.7071, 0.2056),
            feature("Étretat", "boundary", "administrative", 49.71, 0.21),
        ).joinToString(",", """{"features":[""", "]}")
        val found = assertNotNull(searchOnlinePlaces("Etretat", answering(NoteeApiFetch.Answer(etretat))))
        assertEquals("Étretat", found.first().name)
        assertEquals(1, found.count { it.name == "Étretat" })
        assertTrue(found.any { it.name == "Etretat Aventure" }) // last, but still there

        assertEquals(emptyList(), searchOnlinePlaces("Xyzzy", answering(NoteeApiFetch.Answer("""{"features":[]}"""))))
        assertNull(searchOnlinePlaces("Étretat", answering(NoteeApiFetch.NoNetwork)))
        assertNull(searchOnlinePlaces("Étretat", answering(NoteeApiFetch.HttpError(429))))
        assertNull(searchOnlinePlaces("Étretat", answering(NoteeApiFetch.Answer("<html>Busy</html>"))))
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

    @Test
    fun extractsGpsFromHeicIsobmffContainer() {
        val tiff = buildSyntheticTiff(
            littleEndian = false,
            latRef = 'N', latDeg = 48, latMin = 51, latSecNum = 2376, latSecDen = 100, // 48.8566
            lonRef = 'E', lonDeg = 2, lonMin = 21, lonSecNum = 792, lonSecDen = 100, // 2.3522
            dateTime = "2026:07:14 11:20:00",
        )
        // Standard ISOBMFF Exif item starts with 4-byte BE exif_tiff_header_offset (= 6 for "Exif\0\0")
        val exifHeader = "Exif\u0000\u0000".encodeToByteArray()
        val exifItemPayload = be32(exifHeader.size) + exifHeader + tiff

        fun isoBox(type: String, payload: ByteArray): ByteArray =
            be32(8 + payload.size) + type.encodeToByteArray() + payload

        fun fullBox(type: String, version: Int, flags: Int, payload: ByteArray): ByteArray =
            isoBox(type, byteArrayOf(version.toByte(), ((flags ushr 16) and 0xFF).toByte(), ((flags ushr 8) and 0xFF).toByte(), (flags and 0xFF).toByte()) + payload)

        // Build iinf (v0, 1 infe v2 itemId=7 type="Exif")
        val infe7 = fullBox(
            "infe",
            version = 2,
            flags = 0,
            payload = be16(7) + be16(0) + "Exif".encodeToByteArray() + byteArrayOf(0),
        )
        val iinf = fullBox("iinf", version = 0, flags = 0, payload = be16(1) + infe7)

        val ftyp = isoBox("ftyp", "heic".encodeToByteArray() + be32(0) + "heicmif1".encodeToByteArray())
        // First build meta with placeholder iloc offset to compute exact file offset of mdat payload
        fun buildMeta(exifOffset: Int): ByteArray {
            val ilocV0Payload = byteArrayOf(0x44, 0x00) +
                be16(1) + // itemCount
                be16(7) + // itemId
                be16(0) + // dataRefIndex
                be16(1) + // extentCount
                be32(exifOffset) +
                be32(exifItemPayload.size)
            val iloc = fullBox("iloc", version = 0, flags = 0, payload = ilocV0Payload)
            return fullBox("meta", version = 0, flags = 0, payload = iinf + iloc)
        }

        val dummyMeta = buildMeta(0)
        val mdatOffset = ftyp.size + dummyMeta.size + 8
        val heic = ftyp + buildMeta(mdatOffset) + isoBox("mdat", exifItemPayload)

        assertTrue(isHeifContainer(heic))
        val parsed = readMapPhotoExif(heic)
        assertTrue(parsed.hasCoordinates, "HEIC GPS should be extracted: $parsed")
        assertTrue(abs(parsed.lat!! - 48.8566) < 0.001, "lat=${parsed.lat}")
        assertTrue(abs(parsed.lon!! - 2.3522) < 0.001, "lon=${parsed.lon}")
        assertEquals("2026-07-14", parsed.date)
    }

    @Test
    fun extractsGpsFromPngChunksAndXmp() {
        val pngSig = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        )
        fun pngChunk(type: String, data: ByteArray): ByteArray =
            be32(data.size) + type.encodeToByteArray() + data + be32(0)

        // 1) PNG with eXIf chunk
        val tiff = buildSyntheticTiff(
            littleEndian = true,
            latRef = 'N', latDeg = 35, latMin = 0, latSecNum = 4176, latSecDen = 100,
            lonRef = 'E', lonDeg = 135, lonMin = 46, lonSecNum = 516, lonSecDen = 100,
            dateTime = "2026:05:01 10:00:00",
        )
        val pngExif = pngSig + pngChunk("eXIf", tiff) + pngChunk("IEND", ByteArray(0))
        val parsedExif = readMapPhotoExif(pngExif)
        assertTrue(parsedExif.hasCoordinates)
        assertTrue(abs(parsedExif.lat!! - 35.0116) < 0.001)
        assertTrue(abs(parsedExif.lon!! - 135.7681) < 0.001)
        assertEquals("2026-05-01", parsedExif.date)

        // 2) PNG with iTXt XMP only
        val xmpXml = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description exif:GPSLatitude="34,36.222S" exif:GPSLongitude="58,22.896W" xmp:CreateDate="2026-02-10T12:00:00Z"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
        val itxtPayload = "XML:com.adobe.xmp\u0000\u0000\u0000\u0000\u0000".encodeToByteArray() + xmpXml.encodeToByteArray()
        val pngXmp = pngSig + pngChunk("iTXt", itxtPayload) + pngChunk("IEND", ByteArray(0))
        val parsedXmp = readMapPhotoExif(pngXmp)
        assertTrue(parsedXmp.hasCoordinates)
        assertTrue(abs(parsedXmp.lat!! - (-34.6037)) < 0.001)
        assertTrue(abs(parsedXmp.lon!! - (-58.3816)) < 0.001)
        assertEquals("2026-02-10", parsedXmp.date)
    }

    @Test
    fun extractsGpsFromWebpExifAndXmpChunks() {
        fun riffChunk(fourCc: String, payload: ByteArray): ByteArray {
            val pad = if ((payload.size and 1) == 1) byteArrayOf(0) else byteArrayOf()
            return fourCc.encodeToByteArray() + le32(payload.size) + payload + pad
        }
        fun webp(vararg chunks: ByteArray): ByteArray {
            val body = chunks.fold(ByteArray(0)) { acc, c -> acc + c }
            return "RIFF".encodeToByteArray() + le32(4 + body.size) + "WEBP".encodeToByteArray() + body
        }

        // 1) WebP with EXIF chunk
        val tiff = buildSyntheticTiff(
            littleEndian = true,
            latRef = 'N', latDeg = 48, latMin = 51, latSecNum = 2376, latSecDen = 100,
            lonRef = 'E', lonDeg = 2, lonMin = 21, lonSecNum = 792, lonSecDen = 100,
            dateTime = "2026:08:20 08:00:00",
        )
        val exifChunk = riffChunk("EXIF", "Exif\u0000\u0000".encodeToByteArray() + tiff)
        val parsedExif = readMapPhotoExif(webp(exifChunk))
        assertTrue(parsedExif.hasCoordinates)
        assertTrue(abs(parsedExif.lat!! - 48.8566) < 0.001)
        assertTrue(abs(parsedExif.lon!! - 2.3522) < 0.001)
        assertEquals("2026-08-20", parsedExif.date)

        // 2) WebP with odd-sized XMP chunk
        val xmpXml = """<x:xmpmeta><rdf:Description><exif:GPSLatitude>37.5665N</exif:GPSLatitude><exif:GPSLongitude>126.9780E</exif:GPSLongitude></rdf:Description></x:xmpmeta>"""
        val xmpChunk = riffChunk("XMP ", xmpXml.encodeToByteArray())
        val parsedXmp = readMapPhotoExif(webp(xmpChunk))
        assertTrue(parsedXmp.hasCoordinates)
        assertTrue(abs(parsedXmp.lat!! - 37.5665) < 0.0001)
        assertTrue(abs(parsedXmp.lon!! - 126.9780) < 0.0001)
    }

    @Test
    fun mergesJpegDateOnlyExifApp1WithGpsInSecondXmpApp1() {
        // APP1 #1: Exif with date only (no GPS pointer)
        val tiffNoGps = ByteArray(128)
        tiffNoGps[0] = 'I'.code.toByte(); tiffNoGps[1] = 'I'.code.toByte()
        tiffNoGps[2] = 42; tiffNoGps[3] = 0
        le32(8).copyInto(tiffNoGps, 4)
        tiffNoGps[8] = 1; tiffNoGps[9] = 0 // 1 entry
        // DateTime 0x0132, type 2, count 20, offset 32
        tiffNoGps[10] = 0x32; tiffNoGps[11] = 0x01; tiffNoGps[12] = 2; tiffNoGps[13] = 0
        le32(20).copyInto(tiffNoGps, 14)
        le32(32).copyInto(tiffNoGps, 18)
        "2026:09:03 18:45:00\u0000".encodeToByteArray().copyInto(tiffNoGps, 32)
        val exifPayload = "Exif\u0000\u0000".encodeToByteArray() + tiffNoGps
        val app1Exif = byteArrayOf(0xFF.toByte(), 0xE1.toByte()) + be16(2 + exifPayload.size) + exifPayload

        // APP1 #2: XMP with GPS in comma DM format
        val xmpHeader = "http://ns.adobe.com/xap/1.0/\u0000".encodeToByteArray()
        val xmpBody = """<x:xmpmeta><rdf:Description exif:GPSLatitude="48,51.396N" exif:GPSLongitude="2,21.132E"/></x:xmpmeta>""".encodeToByteArray()
        val xmpPayload = xmpHeader + xmpBody
        val app1Xmp = byteArrayOf(0xFF.toByte(), 0xE1.toByte()) + be16(2 + xmpPayload.size) + xmpPayload

        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + app1Exif + app1Xmp + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        val merged = readMapPhotoExif(jpeg)
        assertTrue(merged.hasCoordinates)
        assertTrue(abs(merged.lat!! - 48.8566) < 0.001, "lat=${merged.lat}")
        assertTrue(abs(merged.lon!! - 2.3522) < 0.001, "lon=${merged.lon}")
        assertEquals("2026-09-03", merged.date)
    }

    @Test
    fun handlesTiffExifEdgeCasesAndDirectTiffHeader() {
        // Direct Big-Endian TIFF with:
        // - SHORT (type=3) GPS IFD pointer (0x8825)
        // - Dirty NUL-terminated inline GPSLatitudeRef: ['S', 0, 'X', 'Y'] and ['W', 0, 'Z', 0]
        // - SRATIONAL (type=10) and 0/0 seconds
        // - GPSDateStamp (0x001D) fallback date
        val tiff = ByteArray(256)
        tiff[0] = 'M'.code.toByte(); tiff[1] = 'M'.code.toByte()
        be16(42).copyInto(tiff, 2)
        be32(8).copyInto(tiff, 4) // IFD0 = 8

        val gpsIfd = 40
        be16(1).copyInto(tiff, 8) // 1 entry
        // 0x8825, type 3 (SHORT), count 1, value = gpsIfd in top 2 bytes of value field
        be16(0x8825).copyInto(tiff, 10)
        be16(3).copyInto(tiff, 12)
        be32(1).copyInto(tiff, 14)
        be16(gpsIfd).copyInto(tiff, 18)

        val latRat = 128
        val lonRat = 160
        val gpsDateOff = 192
        be16(5).copyInto(tiff, gpsIfd)
        var e = gpsIfd + 2
        // LatRef = ['S', 0, 'X', 'Y']
        be16(0x0001).copyInto(tiff, e); be16(2).copyInto(tiff, e + 2); be32(4).copyInto(tiff, e + 4)
        tiff[e + 8] = 'S'.code.toByte(); tiff[e + 9] = 0; tiff[e + 10] = 'X'.code.toByte(); tiff[e + 11] = 'Y'.code.toByte()
        e += 12
        // Lat = [34/1, 36222/1000, 0/0] with SRATIONAL (type 10)
        be16(0x0002).copyInto(tiff, e); be16(10).copyInto(tiff, e + 2); be32(3).copyInto(tiff, e + 4); be32(latRat).copyInto(tiff, e + 8)
        e += 12
        // LonRef = ['W', 0, 'Z', 0]
        be16(0x0003).copyInto(tiff, e); be16(2).copyInto(tiff, e + 2); be32(4).copyInto(tiff, e + 4)
        tiff[e + 8] = 'W'.code.toByte(); tiff[e + 9] = 0; tiff[e + 10] = 'Z'.code.toByte(); tiff[e + 11] = 0
        e += 12
        // Lon = [58/1, 22896/1000, 0/0] with SRATIONAL (type 10)
        be16(0x0004).copyInto(tiff, e); be16(10).copyInto(tiff, e + 2); be32(3).copyInto(tiff, e + 4); be32(lonRat).copyInto(tiff, e + 8)
        e += 12
        // GPSDateStamp (0x001D)
        be16(0x001D).copyInto(tiff, e); be16(2).copyInto(tiff, e + 2); be32(11).copyInto(tiff, e + 4); be32(gpsDateOff).copyInto(tiff, e + 8)

        be32(34).copyInto(tiff, latRat); be32(1).copyInto(tiff, latRat + 4)
        be32(36222).copyInto(tiff, latRat + 8); be32(1000).copyInto(tiff, latRat + 12)
        be32(0).copyInto(tiff, latRat + 16); be32(0).copyInto(tiff, latRat + 20)

        be32(58).copyInto(tiff, lonRat); be32(1).copyInto(tiff, lonRat + 4)
        be32(22896).copyInto(tiff, lonRat + 8); be32(1000).copyInto(tiff, lonRat + 12)
        be32(0).copyInto(tiff, lonRat + 16); be32(0).copyInto(tiff, lonRat + 20)

        "2025:12:25\u0000".encodeToByteArray().copyInto(tiff, gpsDateOff)

        val direct = readMapPhotoExif(tiff)
        assertTrue(direct.hasCoordinates, "Direct TIFF edge cases failed: $direct")
        assertTrue(abs(direct.lat!! - (-34.6037)) < 0.001, "lat=${direct.lat}")
        assertTrue(abs(direct.lon!! - (-58.3816)) < 0.001, "lon=${direct.lon}")
        assertEquals("2025-12-25", direct.date)

        // Dummy (0, 0) with empty refs must be rejected
        val dummyJpeg = buildSyntheticExifJpeg(
            littleEndian = true,
            latRef = '\u0000', latDeg = 0, latMin = 0, latSecNum = 0, latSecDen = 1,
            lonRef = '\u0000', lonDeg = 0, lonMin = 0, lonSecNum = 0, lonSecDen = 1,
            dateTime = "2026:01:01 00:00:00",
        )
        val dummyParsed = readMapPhotoExif(dummyJpeg)
        assertFalse(dummyParsed.hasCoordinates)
        assertEquals("2026-01-01", dummyParsed.date)
    }

    @Test
    fun extractsGpsFromHeicWithFreeBoxAndZeroExifOffsetToExifPrefix() {
        val tiff = buildSyntheticTiff(
            littleEndian = true,
            latRef = 'N', latDeg = 35, latMin = 0, latSecNum = 4176, latSecDen = 100, // 35.0116
            lonRef = 'E', lonDeg = 135, lonMin = 46, lonSecNum = 516, lonSecDen = 100, // 135.7681
            dateTime = "2026:06:15 09:30:00",
        )
        // Non-standard writer sets exif_tiff_header_offset = 0 pointing at "Exif\0\0" instead of 6
        val exifItemPayload = be32(0) + "Exif\u0000\u0000".encodeToByteArray() + tiff

        fun isoBox(type: String, payload: ByteArray): ByteArray =
            be32(8 + payload.size) + type.encodeToByteArray() + payload

        fun fullBox(type: String, version: Int, flags: Int, payload: ByteArray): ByteArray =
            isoBox(type, byteArrayOf(version.toByte(), ((flags ushr 16) and 0xFF).toByte(), ((flags ushr 8) and 0xFF).toByte(), (flags and 0xFF).toByte()) + payload)

        val freeBox = isoBox("free", ByteArray(8))
        val infe = fullBox(
            "infe",
            version = 2,
            flags = 0,
            payload = be16(3) + be16(0) + "Exif".encodeToByteArray() + byteArrayOf(0),
        )
        val iinf = fullBox("iinf", version = 0, flags = 0, payload = be16(1) + infe)
        val ftyp = isoBox("ftyp", "heic".encodeToByteArray() + be32(0) + "heicmif1".encodeToByteArray())

        fun buildMeta(exifOffset: Int): ByteArray {
            val ilocPayload = byteArrayOf(0x44, 0x00) +
                be16(1) +
                be16(3) +
                be16(0) +
                be16(1) +
                be32(exifOffset) +
                be32(exifItemPayload.size)
            val iloc = fullBox("iloc", version = 0, flags = 0, payload = ilocPayload)
            return fullBox("meta", version = 0, flags = 0, payload = freeBox + iinf + iloc)
        }

        val mdatOffset = ftyp.size + buildMeta(0).size + 8
        val heic = ftyp + buildMeta(mdatOffset) + isoBox("mdat", exifItemPayload)

        val parsed = readMapPhotoExif(heic)
        assertTrue(parsed.hasCoordinates, "HEIC with leading free box + zero exif offset failed: $parsed")
        assertTrue(abs(parsed.lat!! - 35.0116) < 0.001, "lat=${parsed.lat}")
        assertTrue(abs(parsed.lon!! - 135.7681) < 0.001, "lon=${parsed.lon}")
        assertEquals("2026-06-15", parsed.date)
    }

    @Test
    fun extractsGpsFromHeicWithBareEmbeddedTiffViaFallbackScan() {
        val tiff = buildSyntheticTiff(
            littleEndian = false,
            latRef = 'S', latDeg = 34, latMin = 36, latSecNum = 1332, latSecDen = 100, // -34.6037
            lonRef = 'W', lonDeg = 58, lonMin = 22, lonSecNum = 5376, lonSecDen = 100, // -58.3816
            dateTime = "2026:03:21 16:00:00",
        )
        fun isoBox(type: String, payload: ByteArray): ByteArray =
            be32(8 + payload.size) + type.encodeToByteArray() + payload

        val ftyp = isoBox("ftyp", "mif1".encodeToByteArray() + be32(0) + "heic".encodeToByteArray())
        // Bare TIFF placed directly in mdat with no meta/iinf/iloc and no "Exif\0\0" prefix
        val heic = ftyp + isoBox("mdat", byteArrayOf(0x11, 0x22, 0x33, 0x44) + tiff)

        val parsed = readMapPhotoExif(heic)
        assertTrue(parsed.hasCoordinates, "Bare TIFF fallback scan in HEIC failed: $parsed")
        assertTrue(abs(parsed.lat!! - (-34.6037)) < 0.001, "lat=${parsed.lat}")
        assertTrue(abs(parsed.lon!! - (-58.3816)) < 0.001, "lon=${parsed.lon}")
        assertEquals("2026-03-21", parsed.date)
    }

    @Test
    fun extractsGpsWhenGpsIfdPointerIsNestedInsideExifIfd() {
        val tiff = ByteArray(256)
        tiff[0] = 'I'.code.toByte(); tiff[1] = 'I'.code.toByte()
        tiff[2] = 42; tiff[3] = 0
        le32(8).copyInto(tiff, 4) // IFD0 = 8

        val exifIfd = 40
        val gpsIfd = 80
        val dateOff = 140
        val latRat = 176
        val lonRat = 208

        // IFD0: only points to ExifIFD (0x8769)
        tiff[8] = 1; tiff[9] = 0
        tiff[10] = 0x69; tiff[11] = 0x87.toByte(); tiff[12] = 4; tiff[13] = 0
        le32(1).copyInto(tiff, 14)
        le32(exifIfd).copyInto(tiff, 18)

        // ExifIFD: DateTimeOriginal (0x9003) + nested GPSInfoIFDPointer (0x8825)
        tiff[exifIfd] = 2; tiff[exifIfd + 1] = 0
        val ex0 = exifIfd + 2
        tiff[ex0] = 0x03; tiff[ex0 + 1] = 0x90.toByte(); tiff[ex0 + 2] = 2; tiff[ex0 + 3] = 0
        le32(20).copyInto(tiff, ex0 + 4); le32(dateOff).copyInto(tiff, ex0 + 8)
        val ex1 = ex0 + 12
        tiff[ex1] = 0x25; tiff[ex1 + 1] = 0x88.toByte(); tiff[ex1 + 2] = 4; tiff[ex1 + 3] = 0
        le32(1).copyInto(tiff, ex1 + 4); le32(gpsIfd).copyInto(tiff, ex1 + 8)

        "2026:10:05 12:15:00\u0000".encodeToByteArray().copyInto(tiff, dateOff)

        // GPS IFD: LatRef, Lat, LonRef, Lon
        tiff[gpsIfd] = 4; tiff[gpsIfd + 1] = 0
        var g = gpsIfd + 2
        tiff[g] = 0x01; tiff[g + 1] = 0x00; tiff[g + 2] = 2; tiff[g + 3] = 0
        le32(2).copyInto(tiff, g + 4); tiff[g + 8] = 'N'.code.toByte()
        g += 12
        tiff[g] = 0x02; tiff[g + 1] = 0x00; tiff[g + 2] = 5; tiff[g + 3] = 0
        le32(3).copyInto(tiff, g + 4); le32(latRat).copyInto(tiff, g + 8)
        g += 12
        tiff[g] = 0x03; tiff[g + 1] = 0x00; tiff[g + 2] = 2; tiff[g + 3] = 0
        le32(2).copyInto(tiff, g + 4); tiff[g + 8] = 'E'.code.toByte()
        g += 12
        tiff[g] = 0x04; tiff[g + 1] = 0x00; tiff[g + 2] = 5; tiff[g + 3] = 0
        le32(3).copyInto(tiff, g + 4); le32(lonRat).copyInto(tiff, g + 8)

        le32(48).copyInto(tiff, latRat); le32(1).copyInto(tiff, latRat + 4)
        le32(51).copyInto(tiff, latRat + 8); le32(1).copyInto(tiff, latRat + 12)
        le32(2376).copyInto(tiff, latRat + 16); le32(100).copyInto(tiff, latRat + 20)

        le32(2).copyInto(tiff, lonRat); le32(1).copyInto(tiff, lonRat + 4)
        le32(21).copyInto(tiff, lonRat + 8); le32(1).copyInto(tiff, lonRat + 12)
        le32(792).copyInto(tiff, lonRat + 16); le32(100).copyInto(tiff, lonRat + 20)

        val exifHeader = "Exif\u0000\u0000".encodeToByteArray()
        val app1Len = 2 + exifHeader.size + tiff.size
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()) +
            be16(app1Len) + exifHeader + tiff + byteArrayOf(0xFF.toByte(), 0xD9.toByte())

        val parsed = readMapPhotoExif(jpeg)
        assertTrue(parsed.hasCoordinates, "Nested GPS IFD inside ExifIFD failed: $parsed")
        assertTrue(abs(parsed.lat!! - 48.8566) < 0.001, "lat=${parsed.lat}")
        assertTrue(abs(parsed.lon!! - 2.3522) < 0.001, "lon=${parsed.lon}")
        assertEquals("2026-10-05", parsed.date)
    }

    private fun be16(v: Int): ByteArray = byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())

    private fun be32(v: Int): ByteArray = byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte(),
    )

    private fun le32(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 24) and 0xFF).toByte(),
    )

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
        val tiff = buildSyntheticTiff(
            littleEndian = littleEndian,
            latRef = latRef, latDeg = latDeg, latMin = latMin, latSecNum = latSecNum, latSecDen = latSecDen,
            lonRef = lonRef, lonDeg = lonDeg, lonMin = lonMin, lonSecNum = lonSecNum, lonSecDen = lonSecDen,
            dateTime = dateTime,
        )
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

    // Minimal valid TIFF IFD0 + GPS IFD builder for testing both byte orders
    private fun buildSyntheticTiff(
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

        return tiff
    }
}
