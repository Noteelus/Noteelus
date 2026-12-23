package com.melanoxy.noteelus.notee

import com.melanoxy.noteelus.core.notee.MapPlace
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeConstruct
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteeEditorMapAction
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.NoteeMapPhotoRef
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.core.notee.NoteeMapTransport
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.core.notee.NoteeSuggestionPlace
import com.melanoxy.noteelus.core.notee.formatMapDistance
import com.melanoxy.noteelus.core.notee.haversineDistanceKm
import com.melanoxy.noteelus.core.notee.noteeEditorMapApply
import com.melanoxy.noteelus.core.notee.noteeEditorMapEnter
import com.melanoxy.noteelus.core.notee.noteeEditorMapTab
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.core.notee.noteeMapAddStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapColorWrite
import com.melanoxy.noteelus.core.notee.noteeMapDeleteStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeMapFlagWrite
import com.melanoxy.noteelus.core.notee.noteeMapHeightWrite
import com.melanoxy.noteelus.core.notee.noteeMapKindWrite
import com.melanoxy.noteelus.core.notee.noteeMapReorderStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapStyleWrite
import com.melanoxy.noteelus.core.notee.noteeMapTimelineWrite
import com.melanoxy.noteelus.core.notee.noteeMapTitleOf
import com.melanoxy.noteelus.core.notee.noteeMapTitleWrite
import com.melanoxy.noteelus.core.notee.noteeMapUnitWrite
import com.melanoxy.noteelus.core.notee.noteeMapUpdateStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapViewWrite
import com.melanoxy.noteelus.core.notee.noteeSuggestionTriggerAt
import com.melanoxy.noteelus.core.notee.noteeSuggestionsOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeMap
import com.melanoxy.noteelus.core.notee.readNoteeMapSettings
import com.melanoxy.noteelus.data.drive.attachmentNamesOf
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.insertMap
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
            - Paris
              coords: 48.8566, 2.3522
              pays: FR
              date: 2026-04-02
              mode: flight
              Départ CDG | matin
              ![Départ](11111111-1111-1111-1111-111111111111.jpg)
            - Tokyo
            - Kyoto
              coords: 35.0116, 135.7681
              date: 2026-04-07
              mode: train
              Fushimi Inari
              ![Torii](22222222-2222-2222-2222-222222222222.jpg) ![Gion](33333333-3333-3333-3333-333333333333.png)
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
            - Paris
              coords: 48.8566, 2.3522
              pays: FR
              ![Vue](aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.jpg)
            - Kyoto
              coords: 35.0116, 135.7681
              pays: JP
              ![Torii](bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb.png)
              ![Bambou](cccccccc-cccc-cccc-cccc-cccccccccccc.webp)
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
        var block = "```map-3d Japon 2026\n- Paris\n  coords: 48.8566, 2.3522\n  pays: FR\n```"

        block = block.applying(noteeMapKindWrite(block, "2d"))
        assertTrue(block.startsWith("```map-2d Japon 2026\n"))

        block = block.applying(noteeMapTitleWrite(block, "Asie 2026"))
        assertTrue(block.startsWith("```map-2d Asie 2026\n"))

        block = block.applying(noteeMapHeightWrite(block, 520))
        block = block.applying(noteeMapStyleWrite(block, NoteeMapStyle.Wireframe))
        block = block.applying(noteeMapColorWrite(block, "blue"))
        block = block.applying(noteeMapUnitWrite(block, NoteeMapUnit.Mi))
        assertTrue(readNoteeMapSettings("Japon 2026").showShadow) // true by default
        block = block.applying(noteeMapFlagWrite(block, "timeline", false))
        block = block.applying(noteeMapFlagWrite(block, "route", false))
        block = block.applying(noteeMapFlagWrite(block, "visited", false))
        block = block.applying(noteeMapFlagWrite(block, "graticule", false))
        block = block.applying(noteeMapFlagWrite(block, "shadow", false))

        val fenceLine = block.lineSequence().first().removePrefix("```map-2d ").trim()
        assertEquals("Asie 2026", noteeMapTitleOf(fenceLine))
        val settings = readNoteeMapSettings(fenceLine)
        assertEquals(520, settings.height)
        assertEquals(NoteeMapStyle.Wireframe, settings.style)
        assertEquals("blue", settings.color)
        assertEquals(NoteeMapUnit.Mi, settings.unit)
        assertFalse(settings.showTimeline)
        assertEquals(NoteeMapTimelineMode.Off, settings.timelineMode)
        assertFalse(settings.showRoute)
        assertFalse(settings.showVisited)
        assertFalse(settings.showGraticule)
        assertFalse(settings.showShadow)
        assertFalse(readNoteeMapSettings("Asie {ombre=off}").showShadow)

        // 3-mode timeline setting: full, minimal, off (and null when omitted)
        assertNull(readNoteeMapSettings("Asie 2026").timelineMode)
        block = block.applying(noteeMapTimelineWrite(block, NoteeMapTimelineMode.Minimal))
        assertEquals(NoteeMapTimelineMode.Minimal, readNoteeMapSettings(block.lineSequence().first().removePrefix("```map-2d ").trim()).timelineMode)
        assertTrue("timeline=minimal" in block)
        assertNull(noteeMapTimelineWrite(block, NoteeMapTimelineMode.Minimal))
        block = block.applying(noteeMapTimelineWrite(block, NoteeMapTimelineMode.Full))
        assertEquals(NoteeMapTimelineMode.Full, readNoteeMapSettings(block.lineSequence().first().removePrefix("```map-2d ").trim()).timelineMode)
        assertTrue("timeline=full" in block)
        assertEquals(NoteeMapTimelineMode.Minimal, readNoteeMapSettings("Trip {timeline=compact}").timelineMode)
        assertEquals(NoteeMapTimelineMode.Full, readNoteeMapSettings("Trip {timeline=on}").timelineMode)

        // Updating an existing key replaces it in place rather than duplicating it
        block = block.applying(noteeMapHeightWrite(block, 400))
        assertEquals(1, Regex("height=").findAll(block).count())
        assertEquals(400, readNoteeMapSettings(block.lineSequence().first().removePrefix("```map-2d ").trim()).height)
        assertNull(noteeMapHeightWrite(block, 400)) // idempotent

        // Camera view persistence: write, update in place, and remove cleanly
        assertNull(readNoteeMapSettings("Asie 2026").view)
        block = block.applying(noteeMapViewWrite(block, NoteeMapView(35.24f, 135.78f, 2.41f)))
        val withView = block.lineSequence().first().removePrefix("```map-2d ").trim()
        assertTrue("view=35.2,135.8,2.41" in withView, "Unexpected fence line: $withView")
        assertEquals(NoteeMapView(35.2f, 135.8f, 2.41f), readNoteeMapSettings(withView).view)
        assertNull(noteeMapViewWrite(block, NoteeMapView(35.21f, 135.79f, 2.412f))) // idempotent after rounding

        block = block.applying(noteeMapViewWrite(block, null))
        val cleared = block.lineSequence().first().removePrefix("```map-2d ").trim()
        assertFalse("view=" in cleared, "view= should be removed: $cleared")
        assertNull(readNoteeMapSettings(cleared).view)
        assertEquals(400, readNoteeMapSettings(cleared).height)

        // Removing the sole attribute inside {} removes the braces cleanly
        var solo = "```map-3d Japon\n- Tokyo\n```"
        solo = solo.applying(noteeMapViewWrite(solo, NoteeMapView(35.7f, 139.7f, 3.0f)))
        assertTrue(solo.startsWith("```map-3d Japon {view=35.7,139.7,3}\n"), "Got: $solo")
        solo = solo.applying(noteeMapViewWrite(solo, NoteeMapView(35.7f, 139.7f, 0.65f, panX = 0.24f, panY = -0.18f)))
        assertTrue(solo.startsWith("```map-3d Japon {view=35.7,139.7,0.65,0.24,-0.18}\n"), "Got: $solo")
        assertEquals(
            NoteeMapView(35.7f, 139.7f, 0.65f, panX = 0.24f, panY = -0.18f),
            readNoteeMapSettings(solo.lineSequence().first().removePrefix("```map-3d ").trim()).view,
        )
        solo = solo.applying(noteeMapViewWrite(solo, null))
        assertTrue(solo.startsWith("```map-3d Japon\n"), "Braces should be stripped cleanly, got: $solo")
        assertEquals(NoteeMapView(35.7f, 139.7f, 2.5f), readNoteeMapSettings("Japon {view=35.7,139.7 zoom=2.5}").view)
    }

    @Test
    fun parsesLightYamlMultiLineStopsAndExtractsPhotos() {
        val body = """
            - Tokyo
              date: 2026-04-02
              mode: flight
              Arrivée à Haneda, première soirée à Shibuya.
              ![Shibuya](11111111-1111-1111-1111-111111111111.jpg)

            - Naoshima
              date: 2026-04-11
              mode: boat
              coords: 34.4597, 133.9957
              pays: JP
              Île d'art contemporain.
        """.trimIndent()

        val parsed = readNoteeMap(
            body = body,
            resolvePlace = { name ->
                if (name.equals("Tokyo", ignoreCase = true)) MapPlace("Tokyo", "JP", 35.6762, 139.6503) else null
            },
            findCountryIso = { _, _ -> "" },
        )

        assertEquals(2, parsed.stops.size)
        assertTrue(parsed.unresolved.isEmpty())

        val tokyo = parsed.stops[0]
        assertEquals("Tokyo", tokyo.name)
        assertEquals("JP", tokyo.iso)
        assertEquals("2026-04-02", tokyo.date)
        assertEquals(NoteeMapTransport.Flight, tokyo.transport)
        assertEquals("Arrivée à Haneda, première soirée à Shibuya.", tokyo.note)
        assertEquals(listOf("11111111-1111-1111-1111-111111111111.jpg"), tokyo.photos.map { it.dest })
        assertEquals(0, tokyo.bodyLineIndex)
        assertEquals(4, tokyo.bodyEndLineIndex)

        val naoshima = parsed.stops[1]
        assertEquals("Naoshima", naoshima.name)
        assertEquals("JP", naoshima.iso)
        assertEquals("2026-04-11", naoshima.date)
        assertEquals(NoteeMapTransport.Boat, naoshima.transport)
        assertEquals("Île d'art contemporain.", naoshima.note)
        assertEquals(10, parsed.stats.durationDays)

        val fullNote = "```map-3d Japon\n$body\n```"
        assertEquals(listOf("11111111-1111-1111-1111-111111111111.jpg"), noteeMapEmbedsIn(fullNote).map { it.dest })

        // Photo UUID inside ```map block folds into readable filename, while ```kotlin does not fold
        val foldWords = NoteeFoldWords("image", "video", "sound", "file")
        val folds = noteeFoldsOf(fullNote, nameOf = { "shibuya-nuit.jpg" }, words = foldWords)
        assertEquals(1, folds.size)
        assertEquals("(shibuya-nuit.jpg)", folds.single().shown)
        val kotlinBlock = "```kotlin\n![x](11111111-1111-1111-1111-111111111111.jpg)\n```"
        assertTrue(noteeFoldsOf(kotlinBlock, nameOf = { "x.jpg" }, words = foldWords).isEmpty())
    }

    @Test
    fun editorMapHelpSupportsEnterTabActionsAndSuggestions() {
        val base = "```map-3d Japon {s\n- Tokyo\n```"
        // Header {settings} autocomplete
        val headerCaret = base.indexOf("{s") + 2
        val headerTrigger = noteeSuggestionTriggerAt(base, headerCaret)
        assertNotNull(headerTrigger)
        assertEquals(NoteeConstruct.Map, headerTrigger.construct)
        val headerChoices = noteeSuggestionsOf(headerTrigger, emptyList(), emptyList())
        assertNotNull(headerChoices)
        assertTrue(headerChoices.choices.any { it.label == "style" })

        // Enter after "- Tokyo" indents by 2 spaces
        val doc = "```map-3d Japon\n- Tokyo\n```"
        val afterTokyo = doc.indexOf("Tokyo") + "Tokyo".length
        val indented = noteeEditorMapEnter(doc, afterTokyo)
        assertNotNull(indented)
        assertEquals("```map-3d Japon\n- Tokyo\n  \n```", indented.text)
        assertEquals(afterTokyo + 3, indented.caret)

        // Typing "da" at indent triggers MapKey suggestions (date:)
        val typingKey = "```map-3d Japon\n- Tokyo\n  da\n```"
        val keyTrigger = noteeSuggestionTriggerAt(typingKey, typingKey.indexOf("  da") + 4)
        assertNotNull(keyTrigger)
        assertEquals(NoteeSuggestionPlace.MapKey, keyTrigger.place)
        val keyChoices = noteeSuggestionsOf(keyTrigger, emptyList(), emptyList())
        assertEquals(listOf("date:"), keyChoices?.choices?.map { it.label })

        // Typing "  mode: f" triggers MapTransport suggestions (flight)
        val typingMode = "```map-3d Japon\n- Tokyo\n  mode: f\n```"
        val modeTrigger = noteeSuggestionTriggerAt(typingMode, typingMode.indexOf("mode: f") + "mode: f".length)
        assertNotNull(modeTrigger)
        assertEquals(NoteeSuggestionPlace.MapTransport, modeTrigger.place)
        val modeChoices = noteeSuggestionsOf(modeTrigger, emptyList(), emptyList())
        assertEquals(listOf("flight"), modeChoices?.choices?.map { it.label })

        // Enter on empty indented line "  " starts the next step "- "
        val emptyIndent = "```map-3d Japon\n- Tokyo\n  \n```"
        val nextStep = noteeEditorMapEnter(emptyIndent, emptyIndent.indexOf("\n  \n") + 3)
        assertNotNull(nextStep)
        assertEquals("```map-3d Japon\n- Tokyo\n\n- \n```", nextStep.text)

        // Tab jumps to value after colon, Shift+Tab unindents
        val tabDoc = "```map-3d Japon\n- Tokyo\n  date: 2026-04-02\n```"
        val atDate = tabDoc.indexOf("date:")
        val jumped = noteeEditorMapTab(tabDoc, atDate, backward = false)
        assertNotNull(jumped)
        assertEquals(tabDoc.indexOf("2026-04-02"), jumped.caret)
        val unindented = noteeEditorMapTab(tabDoc, atDate, backward = true)
        assertNotNull(unindented)
        assertTrue(unindented.text.contains("\ndate: 2026-04-02\n"))

        // Assisted actions: AddStep, InsertField, DeleteStep
        val added = noteeEditorMapApply(doc, doc.indexOf("- Tokyo"), NoteeEditorMapAction.AddStep)
        assertNotNull(added)
        assertTrue(added.text.contains("- Tokyo\n\n- \n```"))
        val withDate = noteeEditorMapApply(doc, doc.indexOf("- Tokyo"), NoteeEditorMapAction.InsertField("date"))
        assertNotNull(withDate)
        assertTrue(withDate.text.contains("- Tokyo\n  date: \n```"))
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

        // Reorder swaps multi-line YAML step blocks cleanly
        block = block.applying(noteeMapReorderStopWrite(block, parsed.stops[0].bodyLineIndex, parsed.stops[1].bodyLineIndex))
        val reordered = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals(listOf("Kyoto", "Paris"), reordered.stops.map { it.name })

        // Update edits the full multi-line step cleanly
        val updatedKyoto = reordered.stops[0].copy(note = "Fushimi Inari", photos = listOf(NoteeMapPhotoRef("Torii", "abc.jpg")))
        block = block.applying(noteeMapUpdateStopWrite(block, reordered.stops[0].bodyLineIndex, updatedKyoto))
        val afterUpdate = readNoteeMap(block.substringAfter('\n').substringBeforeLast("\n```"))
        assertEquals("Fushimi Inari", afterUpdate.stops[0].note)
        assertEquals("abc.jpg", afterUpdate.stops[0].photos.single().dest)

        // Delete removes the entire multi-line step block and collapses blank separator
        block = block.applying(noteeMapDeleteStopWrite(block, afterUpdate.stops[0].bodyLineIndex))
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
