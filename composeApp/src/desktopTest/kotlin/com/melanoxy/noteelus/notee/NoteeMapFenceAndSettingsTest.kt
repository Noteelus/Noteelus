package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.insertMap
import androidx.compose.ui.text.TextRange
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeMapFenceAndSettingsTest {

    private fun String.applying(edits: List<NoteeEdit>?): String {
        assertNotNull(edits, "Expected edits for:\n$this")
        return edits.sortedByDescending { it.start }.fold(this) { acc, edit ->
            acc.replaceRange(edit.start, edit.end, edit.text)
        }
    }

    @Test
    fun parsesFullPartialAndHandTypedStops() {
        val body = """
            - Paris | 48.8566, 2.3522 | FR | 2026-04-02 | flight | Départ CDG \| matin | ![Départ](11111111-1111-1111-1111-111111111111.jpg)
            - Tokyo
            - Kyoto | 35.0116, 135.7681 | 2026-04-07 | train | Fushimi Inari | ![Torii](22222222-2222-2222-2222-222222222222.jpg) ![Gion](33333333-3333-3333-3333-333333333333.png)
            - Atlantis
        """.trimIndent()

        val parsed = readNoteeMap(
            body = body,
            resolvePlace = { name ->
                if (name.equals("Tokyo", ignoreCase = true)) MapPlace("Tokyo", "JP", 35.6762, 139.6503) else null
            },
            findCountryIso = { lon, lat ->
                if (lon > 120.0 && lat in 30.0..45.0) "JP" else ""
            },
        )

        assertEquals(3, parsed.stops.size)
        assertEquals(listOf("Atlantis"), parsed.unresolved.map { it.name })

        val paris = parsed.stops[0]
        assertEquals("Paris", paris.name)
        assertEquals("FR", paris.iso)
        assertEquals("2026-04-02", paris.date)
        assertEquals(NoteeMapTransport.Flight, paris.transport)
        assertEquals("Départ CDG | matin", paris.note)
        assertEquals(1, paris.photos.size)
        assertEquals("11111111-1111-1111-1111-111111111111.jpg", paris.photos[0].dest)

        val tokyo = parsed.stops[1]
        assertEquals("Tokyo", tokyo.name)
        assertEquals("JP", tokyo.iso)
        assertTrue(tokyo.isAutoResolved)

        val kyoto = parsed.stops[2]
        assertEquals("JP", kyoto.iso) // auto-filled by findCountryIso
        assertEquals(NoteeMapTransport.Land, kyoto.transport) // "train" synonym -> Land
        assertEquals(2, kyoto.photos.size)
        assertEquals("Torii", kyoto.photos[0].alt)
        assertEquals("Gion", kyoto.photos[1].alt)

        // Stats: Paris -> Tokyo (~9713 km) + Tokyo -> Kyoto (~369 km) ≈ 10082 km
        assertTrue(parsed.stats.totalKm in 9950.0..10250.0, "Unexpected totalKm: ${parsed.stats.totalKm}")
        assertEquals(listOf("FR", "JP"), parsed.stats.visitedCountryIsos)
        assertEquals(6, parsed.stats.durationDays) // Apr 2 .. Apr 7 inclusive = 6 days
    }

    @Test
    fun formatsDistancesInKmAndMiles() {
        assertEquals("0", formatMapDistance(0.0, NoteeMapUnit.Km))
        assertEquals("9\u202F713", formatMapDistance(9713.4, NoteeMapUnit.Km))
        assertEquals("6\u202F036", formatMapDistance(9713.4, NoteeMapUnit.Mi))
        assertTrue(abs(haversineDistanceKm(48.8566, 2.3522, 35.6762, 139.6503) - 9713.0) < 40.0)
    }

    @Test
    fun extractsMapEmbedsForDriveSyncAndGallery() {
        val note = """
            Intro text
            ```map-3d Japon 2026 {style=dots}
            - Paris | 48.8566, 2.3522 | FR | ![Vue](aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.jpg)
            - Kyoto | 35.0116, 135.7681 | JP | ![Torii](bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png) ![Bambou](cccccccc-cccc-cccc-cccc-cccccccccccc.webp)
            ```
            ![Hors carte](dddddddd-dddd-dddd-dddd-dddddddddddd.jpg)
        """.trimIndent()

        val mapEmbeds = noteeMapEmbedsIn(note)
        assertEquals(
            listOf(
                "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.jpg",
                "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png",
                "cccccccc-cccc-cccc-cccc-cccccccccccc.webp",
            ),
            mapEmbeds.map { it.dest },
        )

        val allDriveNames = attachmentNamesOf(note)
        assertEquals(
            setOf(
                "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.jpg",
                "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png",
                "cccccccc-cccc-cccc-cccc-cccccccccccc.webp",
                "dddddddd-dddd-dddd-dddd-dddddddddddd.jpg",
            ),
            allDriveNames,
        )
    }

    @Test
    fun fenceSettingsReadAndWriteCleanly() {
        var block = "```map-3d Japon 2026\n- Paris | 48.8566, 2.3522 | FR\n```"

        block = block.applying(noteeMapKindWrite(block, "2d"))
        assertTrue(block.startsWith("```map-2d Japon 2026\n"))

        block = block.applying(noteeMapTitleWrite(block, "Asie 2026"))
        assertTrue(block.startsWith("```map-2d Asie 2026\n"))

        block = block.applying(noteeMapHeightWrite(block, 520))
        block = block.applying(noteeMapStyleWrite(block, NoteeMapStyle.Wireframe))
        block = block.applying(noteeMapColorWrite(block, "blue"))
        block = block.applying(noteeMapUnitWrite(block, NoteeMapUnit.Mi))
        block = block.applying(noteeMapFlagWrite(block, "timeline", false))
        block = block.applying(noteeMapFlagWrite(block, "route", false))
        block = block.applying(noteeMapFlagWrite(block, "visited", false))
        block = block.applying(noteeMapFlagWrite(block, "graticule", false))

        val fenceLine = block.lineSequence().first().removePrefix("```map-2d ").trim()
        assertEquals("Asie 2026", noteeMapTitleOf(fenceLine))
        val settings = readNoteeMapSettings(fenceLine)
        assertEquals(520, settings.height)
        assertEquals(NoteeMapStyle.Wireframe, settings.style)
        assertEquals("blue", settings.color)
        assertEquals(NoteeMapUnit.Mi, settings.unit)
        assertFalse(settings.showTimeline)
        assertFalse(settings.showRoute)
        assertFalse(settings.showVisited)
        assertFalse(settings.showGraticule)

        // Updating an existing key replaces it in place rather than duplicating it
        block = block.applying(noteeMapHeightWrite(block, 400))
        assertEquals(1, Regex("height=").findAll(block).count())
        assertEquals(400, readNoteeMapSettings(block.lineSequence().first().removePrefix("```map-2d ").trim()).height)
        assertNull(noteeMapHeightWrite(block, 400)) // idempotent
    }

    @Test
    fun bodyStepWritersAddUpdateDeleteAndReorder() {
        var block = "```map-3d Trip\n```"
        val paris = NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-04-01")
        val kyoto = NoteeMapStop("Kyoto", 35.0116, 135.7681, iso = "JP", date = "2026-04-07", transport = NoteeMapTransport.Flight, note = "Temples")

        block = block.applying(noteeMapAddStopWrite(block, paris))
        block = block.applying(noteeMapAddStopWrite(block, kyoto))
        val parsed = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals(listOf("Paris", "Kyoto"), parsed.stops.map { it.name })

        // Reorder swaps lines cleanly
        block = block.applying(noteeMapReorderStopWrite(block, 0, 1))
        val reordered = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals(listOf("Kyoto", "Paris"), reordered.stops.map { it.name })

        // Update edits a single line cleanly
        val updatedKyoto = reordered.stops[0].copy(note = "Fushimi Inari", photos = listOf(NoteeMapPhotoRef("Torii", "abc.jpg")))
        block = block.applying(noteeMapUpdateStopWrite(block, 0, updatedKyoto))
        val afterUpdate = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals("Fushimi Inari", afterUpdate.stops[0].note)
        assertEquals("abc.jpg", afterUpdate.stops[0].photos.single().dest)

        // Delete removes just that line
        block = block.applying(noteeMapDeleteStopWrite(block, 0))
        val afterDelete = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals(listOf("Paris"), afterDelete.stops.map { it.name })
    }

    @Test
    fun insertMapWritesValidFenceAndSelectsTitle() {
        val inserted = TextAndSelection("", TextRange(0)).insertMap("Mon voyage")
        assertTrue(inserted.text.startsWith("```map-3d Mon voyage\n"))
        assertTrue(inserted.text.endsWith("\n```"))
        assertEquals("Mon voyage", inserted.text.substring(inserted.selection.min, inserted.selection.max))
        assertEquals(NoteeBlock.Code::class, parseNoteeBlocks(inserted.text).single()::class)
    }
}
