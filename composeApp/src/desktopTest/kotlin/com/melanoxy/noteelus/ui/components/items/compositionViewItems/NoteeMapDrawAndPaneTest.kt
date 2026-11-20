@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.dp
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.notee.NoteeMapPhotoRef
import com.melanoxy.noteelus.notee.NoteeMapStop
import com.melanoxy.noteelus.notee.NoteeMapStyle
import com.melanoxy.noteelus.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.notee.NoteeMapTransport
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.NoteeMapView
import com.melanoxy.noteelus.notee.NoteeMapWorldData
import com.melanoxy.noteelus.notee.computeNoteeMapStats
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMap
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapActions
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapPhotoUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapStepUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.LocalAppLocale
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeMapDrawAndPaneTest {

    private fun textsOf(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap { textsOf(it) }

    @Test
    fun renders3dDots3dWireframeAnd2dBlueprintWithAccentInk() = runBlocking {
        // Ensure embedded Natural Earth binary atlas is warm before synchronous draw
        NoteeMapWorldData.load()
        val stops = listOf(
            NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-04-02", transport = NoteeMapTransport.Flight, bodyLineIndex = 0),
            NoteeMapStop("Kyoto", 35.0116, 135.7681, iso = "JP", date = "2026-04-07", transport = NoteeMapTransport.Land, bodyLineIndex = 1),
            NoteeMapStop("Séoul", 37.5665, 126.9780, iso = "KR", date = "2026-04-12", bodyLineIndex = 2),
        )
        val stats = computeNoteeMapStats(stops)
        val accent = Color(0xFFC85A44)
        val stepUis = stops.mapIndexed { i, s -> NoteeMapStepUiState(s, stats.cumulativeKm[i], stats.legKm[i], emptyList()) }

        data class MapVariant(val kind: String, val style: NoteeMapStyle, val dark: Boolean, val shadow: Boolean = true)
        val variants = listOf(
            MapVariant("3d", NoteeMapStyle.Dots, false),
            MapVariant("3d", NoteeMapStyle.Dots, true),
            MapVariant("3d", NoteeMapStyle.Wireframe, false),
            MapVariant("2d", NoteeMapStyle.Dots, false, shadow = true),
            MapVariant("2d", NoteeMapStyle.Dots, true, shadow = true),
            MapVariant("2d", NoteeMapStyle.Dots, false, shadow = false),
        )
        val previewDir = System.getenv("NOTEE_MAP_PREVIEW_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        previewDir?.mkdirs()
        for ((kind, style, dark, shadow) in variants) {
            val state = NoteeMapUiState(
                itemKey = "map-$kind-$style-$dark-$shadow",
                title = "Japon 2026",
                kind = kind,
                height = 420,
                style = style,
                accentColor = accent,
                unit = NoteeMapUnit.Km,
                showTimeline = true,
                showRoute = true,
                showVisited = true,
                showGraticule = true,
                showShadow = shadow,
                steps = stepUis,
                stats = stats,
            )
            val scene = ImageComposeScene(width = 860, height = 520) {
                NoteeTheme(themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light) {
                    Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                        NoteeMap(uiState = state)
                    }
                }
            }
            try {
                // Render a couple frames so LaunchedEffect camera fit runs cleanly
                scene.render(0L)
                val img = scene.render(16_000_000L)
                if (previewDir != null) {
                    val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                    val shadowSuffix = if (shadow) "" else "-noshadow"
                    if (png != null) File(previewDir, "real-$kind-${style.token}-${if (dark) "dark" else "light"}$shadowSuffix.png").writeBytes(png)
                }
                val pixels = img.toComposeImageBitmap().toPixelMap()
                val texts = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }
                assertTrue("Japon 2026" in texts, "Header title missing for $kind/$style/$dark: $texts")
                assertTrue(texts.any { "Paris" in it }, "Timeline stop Paris missing: $texts")
                assertTrue(texts.any { "Kyoto" in it }, "Timeline stop Kyoto missing: $texts")
                // Verify accent route / pin / progress ink was actually rendered on Canvas
                var accentPixels = 0
                for (y in 0 until pixels.height step 2) {
                    for (x in 0 until pixels.width step 2) {
                        val c = pixels[x, y]
                        if (c.alpha > 0.5f && abs(c.red - accent.red) < 0.14f && abs(c.green - accent.green) < 0.14f && abs(c.blue - accent.blue) < 0.14f) {
                            accentPixels++
                        }
                    }
                }
                assertTrue(accentPixels > 25, "Expected visible accent pixels for $kind/$style/$dark, found $accentPixels")
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun paneResolvesHandTypedStopsWritesSettingsAndSupportsSingleStepUndo() = runBlocking {
        val app = EditorTestApp()
        try {
            val initial = """
                Avant

                ```map-3d Japon 2026
                - Paris
                - Kyoto
                ```

                Après
            """.trimIndent()
            val (folder, notes) = app.folder("Trips", "Japon" to initial)
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(initial)
            app.waitUntil("map item rendered") {
                app.renderedItems.filterIsInstance<CompositionItem.Map>().singleOrNull()?.key?.startsWith("${app.bufferId}:") == true
            }

            val map = app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState
            assertEquals("Japon 2026", map.title)
            assertEquals("3d", map.kind)
            assertEquals(listOf("Paris", "Kyoto"), map.steps.map { it.stop.name })
            assertEquals(listOf("FR", "JP"), map.stats.visitedCountryIsos)
            assertTrue(map.stats.totalKm > 9000.0)

            // Switch to 2D via settings callback -> rewrites fence line only, undo reverts cleanly
            val settings = assertNotNull(map.settings)
            app.ui { settings.onKind("2d") }
            app.waitUntil("fence switched to map-2d") { "```map-2d Japon 2026" in app.editorText }
            assertTrue("- Paris\n- Kyoto" in app.editorText)

            app.ui { settings.onToggleTimeline(false) }
            app.waitUntil("timeline=off written") { "{timeline=off}" in app.editorText }
            app.waitUntil("timeline=off reflected in uiState") {
                !app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.showTimeline
            }
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onTimelineMode(NoteeMapTimelineMode.Minimal) }
            app.waitUntil("timeline=minimal written") { "timeline=minimal" in app.editorText }
            app.waitUntil("timeline=minimal reflected in uiState") {
                val m = app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState
                m.timelineMode == NoteeMapTimelineMode.Minimal && m.settings?.timelineMode == NoteeMapTimelineMode.Minimal
            }
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onTimelineMode(NoteeMapTimelineMode.Full) }
            app.waitUntil("timeline=full written") { "timeline=full" in app.editorText }
            app.waitUntil("timeline=full reflected in uiState") {
                app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.timelineMode == NoteeMapTimelineMode.Full
            }

            // Shadow is ON by default; toggling off/on rewrites fence attribute cleanly
            assertTrue(app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.showShadow)
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onToggleShadow(false) }
            app.waitUntil("shadow=off written") { "shadow=off" in app.editorText }
            app.waitUntil("shadow=off reflected in uiState") {
                !app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.showShadow
            }
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onToggleShadow(true) }
            app.waitUntil("shadow=on written") { "shadow=on" in app.editorText }
            app.waitUntil("shadow=on reflected in uiState") {
                app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.showShadow
            }

            // Camera position & zoom persist in the note fence header, survive re-parsing, and clear cleanly
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onView(NoteeMapView(35.7f, 139.7f, 2.6f), null) }
            app.waitUntil("view written to fence") { "view=35.7,139.7,2.6" in app.editorText }
            app.waitUntil("savedView reflected in uiState") {
                app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.savedView == NoteeMapView(35.7f, 139.7f, 2.6f)
            }
            app.ui { app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.settings!!.onView(null, null) }
            app.waitUntil("view cleared from fence") { "view=" !in app.editorText }
            app.waitUntil("savedView cleared in uiState") {
                app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.savedView == null
            }

            // Add a stop via actions callback -> appends clean YAML stop & undo removes it
            val actions = assertNotNull(app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState.actions)
            app.ui { actions.onAddStop(NoteeMapStop("Séoul", 37.5665, 126.9780, iso = "KR")) }
            app.waitUntil("Séoul appended") { "- Séoul" in app.editorText }
            app.waitUntil("3 stops rendered") {
                val mapState = app.renderedItems.filterIsInstance<CompositionItem.Map>().single().uiState
                mapState.steps.size == 3 && "KR" in mapState.stats.visitedCountryIsos
            }

            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
            app.waitUntil("undo removed Séoul") { "Séoul" !in app.editorText }
            assertFalse("Séoul" in app.editorText)
        } finally {
            app.close()
        }
    }

    @Test
    fun hoverControlsHideCompletelyWhenMouseLeavesEvenAfterClickingAStop() = runBlocking {
        NoteeMapWorldData.load()
        val stops = listOf(
            NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-04-02", bodyLineIndex = 0),
            NoteeMapStop("Kyoto", 35.0116, 135.7681, iso = "JP", date = "2026-04-07", bodyLineIndex = 1),
        )
        val stats = computeNoteeMapStats(stops)
        val state = NoteeMapUiState(
            itemKey = "map-hover-test",
            title = "Japon 2026",
            kind = "2d",
            height = 360,
            style = NoteeMapStyle.Dots,
            accentColor = Color(0xFF4779B5),
            unit = NoteeMapUnit.Km,
            showTimeline = true,
            showRoute = true,
            showVisited = true,
            showGraticule = true,
            steps = stops.mapIndexed { i, s -> NoteeMapStepUiState(s, stats.cumulativeKm[i], stats.legKm[i], emptyList()) },
            stats = stats,
        )
        val scene = ImageComposeScene(width = 860, height = 520) {
            NoteeTheme(themeMode = ThemeMode.Dark) {
                Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
                    NoteeMap(uiState = state)
                }
            }
        }
        try {
            var clock = 0L
            fun advanceFrames(count: Int) {
                repeat(count) {
                    clock += 16_000_000L
                    scene.render(clock)
                }
            }
            fun visibleTexts(): List<String> = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }

            scene.render(0L)
            advanceFrames(2)
            // At rest: zero hover chrome
            assertFalse("+" in visibleTexts(), "Zoom '+' should be hidden at rest: ${visibleTexts()}")
            assertFalse("3D" in visibleTexts(), "Mode bar should be hidden at rest: ${visibleTexts()}")

            // Hover over the map -> controls appear
            scene.sendPointerEvent(PointerEventType.Move, Offset(300f, 200f), type = PointerType.Mouse)
            advanceFrames(15)
            assertTrue("+" in visibleTexts(), "Zoom '+' should appear on hover: ${visibleTexts()}")
            assertTrue("3D" in visibleTexts(), "Mode bar should appear on hover: ${visibleTexts()}")

            // Click a stop row -> move pointer completely outside the map -> controls must disappear completely
            scene.sendPointerEvent(PointerEventType.Move, Offset(700f, 95f), type = PointerType.Mouse)
            scene.sendPointerEvent(PointerEventType.Press, Offset(700f, 95f), type = PointerType.Mouse)
            scene.sendPointerEvent(PointerEventType.Release, Offset(700f, 95f), type = PointerType.Mouse)
            advanceFrames(2)
            scene.sendPointerEvent(PointerEventType.Move, Offset(855f, 510f), type = PointerType.Mouse)
            scene.sendPointerEvent(PointerEventType.Exit, Offset(855f, 510f), type = PointerType.Mouse)
            advanceFrames(20)
            assertFalse("+" in visibleTexts(), "Zoom '+' must vanish after mouse Exit: ${visibleTexts()}")
            assertFalse("3D" in visibleTexts(), "Mode bar must vanish after mouse Exit: ${visibleTexts()}")
        } finally {
            scene.close()
        }
    }

    @Test
    fun rendersAlternatingNeatPremiumTimelineWithCenteredDotsAndPhotos() = runBlocking {
        NoteeMapWorldData.load()
        val tempPhoto = File.createTempFile("noteelus-map-test-", ".png")
        try {
            val imgBuf = BufferedImage(480, 320, BufferedImage.TYPE_INT_ARGB)
            val g = imgBuf.createGraphics()
            g.paint = GradientPaint(0f, 0f, java.awt.Color(72, 54, 98), 0f, 320f, java.awt.Color(232, 138, 86))
            g.fillRect(0, 0, 480, 320)
            g.color = java.awt.Color(253, 218, 146)
            g.fillOval(295, 135, 92, 92)
            g.color = java.awt.Color(44, 62, 96)
            g.fillRect(0, 245, 480, 75)
            g.dispose()
            ImageIO.write(imgBuf, "png", tempPhoto)

            val stops = listOf(
                NoteeMapStop(
                    name = "Baixa",
                    lat = 38.7117,
                    lon = -9.1367,
                    iso = "PT",
                    date = "2026-03-14",
                    transport = NoteeMapTransport.Walk,
                    note = "Arrivée en fin d'après-midi, dépôt des sacs près de la place du Commerce puis première promenade au bord du Tage.",
                    bodyLineIndex = 0,
                ),
                NoteeMapStop(
                    name = "Miradouro de Santa Luzia",
                    lat = 38.7118,
                    lon = -9.1304,
                    iso = "PT",
                    date = "2026-03-14",
                    transport = NoteeMapTransport.Walk,
                    note = "Coucher de soleil face au pont du 25-Avril, au-dessus des toits en terre cuite de l'Alfama.",
                    photos = listOf(NoteeMapPhotoRef(alt = "Coucher de soleil sur l'Alfama", dest = tempPhoto.name)),
                    bodyLineIndex = 1,
                ),
                NoteeMapStop(
                    name = "Belém",
                    lat = 38.6916,
                    lon = -9.2160,
                    iso = "PT",
                    date = "2026-03-15",
                    transport = NoteeMapTransport.Land,
                    note = "Matinée au monastère des Hiéronymites puis halte obligée pour des pastéis de nata encore tièdes.",
                    photos = listOf(NoteeMapPhotoRef(alt = "Pastéis de Belém", dest = tempPhoto.name)),
                    bodyLineIndex = 2,
                ),
                NoteeMapStop(
                    name = "Sintra",
                    lat = 38.7979,
                    lon = -9.3906,
                    iso = "PT",
                    date = "2026-03-16",
                    transport = NoteeMapTransport.Land,
                    note = "Excursion de la dernière journée dans les jardins et palais de la colline avant le retour vers l'aéroport.",
                    bodyLineIndex = 3,
                ),
            )
            val stats = computeNoteeMapStats(stops)
            val stepUis = stops.mapIndexed { i, s ->
                val photos = s.photos.mapIndexed { pi, ref ->
                    NoteeMapPhotoUiState(alt = ref.alt, dest = ref.dest, path = tempPhoto.absolutePath, viewerIndex = i + pi)
                }
                NoteeMapStepUiState(s, stats.cumulativeKm[i], stats.legKm[i], photos)
            }

            val previewDir = System.getenv("NOTEE_MAP_PREVIEW_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
            previewDir?.mkdirs()

            data class TimelineSceneSpec(
                val name: String,
                val width: Int,
                val height: Int,
                val dark: Boolean,
                val darkBg: DarkBackground = DarkBackground.Ink,
                val accent: Color,
                val timelineMode: NoteeMapTimelineMode? = null,
                val expectAlternating: Boolean,
            )
            val specs = listOf(
                TimelineSceneSpec("real-timeline-light", 820, 1080, dark = false, accent = Color(0xFFC85A44), expectAlternating = true),
                TimelineSceneSpec("real-timeline-dark", 820, 1080, dark = true, darkBg = DarkBackground.Ink, accent = Color(0xFFFF876F), expectAlternating = true),
                TimelineSceneSpec("real-timeline-minimal-dark", 860, 440, dark = true, darkBg = DarkBackground.Ink, accent = Color(0xFFFF876F), timelineMode = NoteeMapTimelineMode.Minimal, expectAlternating = false),
                TimelineSceneSpec("real-timeline-narrow-light", 410, 1280, dark = false, accent = Color(0xFFC85A44), expectAlternating = false),
            )

            for (spec in specs) {
                val state = NoteeMapUiState(
                    itemKey = "timeline-${spec.name}",
                    title = "Week-end à Lisbonne",
                    kind = "2d",
                    height = 240,
                    style = NoteeMapStyle.Dots,
                    accentColor = spec.accent,
                    unit = NoteeMapUnit.Km,
                    showTimeline = true,
                    timelineMode = spec.timelineMode,
                    showRoute = true,
                    showVisited = true,
                    showGraticule = true,
                    steps = stepUis,
                    stats = stats,
                )
                val scene = ImageComposeScene(width = spec.width, height = spec.height) {
                    CompositionLocalProvider(LocalAppLocale provides "fr-FR") {
                        NoteeTheme(
                            themeMode = if (spec.dark) ThemeMode.Dark else ThemeMode.Light,
                            darkBackground = spec.darkBg,
                        ) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(horizontal = 24.dp, vertical = 16.dp)) {
                                NoteeMap(uiState = state)
                            }
                        }
                    }
                }
                try {
                    scene.render(0L)
                    delay(140)
                    scene.render(16_000_000L)
                    val img = scene.render(32_000_000L)
                    if (previewDir != null) {
                        val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                        if (png != null) File(previewDir, "${spec.name}.png").writeBytes(png)
                    }
                    val texts = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }
                    assertTrue("Week-end à Lisbonne" in texts, "Title missing in ${spec.name}: $texts")
                    assertTrue("Baixa" in texts, "Natural-case 'Baixa' missing in ${spec.name}: $texts")
                    assertTrue("Belém" in texts, "Natural-case 'Belém' missing in ${spec.name}: $texts")
                    assertTrue("Sintra" in texts, "Natural-case 'Sintra' missing in ${spec.name}: $texts")
                    assertTrue(texts.any { "14 mars" in it }, "Natural French date '14 mars' missing in ${spec.name}: $texts")
                    assertFalse(texts.any { it == "BAIXA" || it == "BELÉM" }, "Uppercase AI slop must not appear: $texts")

                    if (spec.expectAlternating) {
                        // Verify spine & dots are horizontally centered at exact x = width / 2 in the timeline area
                        val pixels = img.toComposeImageBitmap().toPixelMap()
                        val centerX = spec.width / 2
                        var centerAccentRows = 0
                        var offCenterAccentHits = 0
                        for (y in 320 until (spec.height - 40)) {
                            val midMatch = (-1..1).any { dx ->
                                val c = pixels[centerX + dx, y]
                                (c.red - c.blue) > 0.14f && c.red > 0.35f
                            }
                            if (midMatch) centerAccentRows++
                            val cSide = pixels[centerX + 18, y]
                            val sideMatch = (cSide.red - cSide.blue) > 0.18f && cSide.red > 0.45f
                            if (sideMatch) offCenterAccentHits++
                        }
                        assertTrue(centerAccentRows > 200, "Expected continuous centered accent spine & dots at x=$centerX in ${spec.name}, got $centerAccentRows")
                        assertTrue(offCenterAccentHits == 0, "Spine/dots should be cleanly centered at x=$centerX, not shifted +18px (hits=$offCenterAccentHits)")
                    }
                } finally {
                    scene.close()
                }
            }
        } finally {
            tempPhoto.delete()
        }
    }

    @Test
    fun hoveringMapAndTimelineRowsCausesZeroLayoutShiftAndZeroBackgroundFlash() = runBlocking {
        NoteeMapWorldData.load()
        val stops = listOf(
            NoteeMapStop("Paris", 48.8566, 2.3522, iso = "FR", date = "2026-03-12", transport = NoteeMapTransport.Flight, note = "Vol matinal vers Lisbonne", bodyLineIndex = 0),
            NoteeMapStop("Lisbonne", 38.7223, -9.1393, iso = "PT", date = "2026-03-12", transport = NoteeMapTransport.Land, note = "Alfama, Belém et le tram 28", bodyLineIndex = 1),
            NoteeMapStop("Sintra", 38.7979, -9.3906, iso = "PT", date = "2026-03-14", transport = NoteeMapTransport.Land, note = "Palais de Pena et jardins", bodyLineIndex = 2),
            NoteeMapStop("Cascais", 38.6979, -9.4215, iso = "PT", date = "2026-03-15", transport = NoteeMapTransport.Land, note = "Front de mer avant le retour", bodyLineIndex = 3),
        )
        val stats = computeNoteeMapStats(stops)
        val stepUis = stops.mapIndexed { i, s -> NoteeMapStepUiState(s, stats.cumulativeKm[i], stats.legKm[i], emptyList()) }
        val noopActions = NoteeMapActions(
            onAddStop = {},
            onUpdateStop = { _, _ -> },
            onDeleteStop = {},
            onReorderStop = { _, _ -> },
            onStorePhoto = { _, _ -> null },
            onSearchOnline = { _, _ -> emptyList() },
        )

        fun boundsByLabel(node: SemanticsNode, out: MutableMap<String, Float>) {
            val txt = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            if (txt in setOf("Paris", "Lisbonne", "Sintra", "Cascais")) {
                out[txt] = node.boundsInRoot.top
            }
            node.children.forEach { boundsByLabel(it, out) }
        }

        fun nodeCenter(node: SemanticsNode, target: String): Offset? {
            val txt = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            if (txt == target) return node.boundsInRoot.center
            node.children.forEach { child -> nodeCenter(child, target)?.let { return it } }
            return null
        }

        val previewDir = System.getenv("NOTEE_MAP_PREVIEW_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        previewDir?.mkdirs()

        for (mode in listOf(NoteeMapTimelineMode.Full, NoteeMapTimelineMode.Minimal)) {
            val state = NoteeMapUiState(
                itemKey = "hover-stable-$mode",
                title = "Escapade au Portugal",
                kind = "2d",
                height = 240,
                style = NoteeMapStyle.Dots,
                accentColor = Color(0xFFC85A44),
                unit = NoteeMapUnit.Km,
                showTimeline = true,
                timelineMode = mode,
                showRoute = true,
                showVisited = true,
                showGraticule = true,
                steps = stepUis,
                stats = stats,
                actions = noopActions,
            )
            val scene = ImageComposeScene(width = 860, height = 820) {
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(860.dp, 820.dp),
                    LocalAppLocale provides "fr-FR",
                ) {
                    NoteeTheme(themeMode = ThemeMode.Light) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(horizontal = 24.dp, vertical = 16.dp)) {
                            NoteeMap(uiState = state)
                        }
                    }
                }
            }
            try {
                var clock = 0L
                fun renderNext(stepsCount: Int = 1): org.jetbrains.skia.Image {
                    var last = scene.render(clock)
                    repeat(stepsCount) {
                        clock += 16_000_000L
                        last = scene.render(clock)
                    }
                    return last
                }
                fun stopTops(): Map<String, Float> {
                    val m = linkedMapOf<String, Float>()
                    scene.semanticsOwners.forEach { boundsByLabel(it.unmergedRootSemanticsNode, m) }
                    return m
                }
                fun visibleTexts(): List<String> = scene.semanticsOwners.flatMap { textsOf(it.unmergedRootSemanticsNode) }

                val restImg = renderNext(4)
                val restTops = stopTops()
                assertEquals(4, restTops.size, "Expected all 4 stops in $mode: $restTops")
                assertFalse("Modifier" in visibleTexts(), "Quick actions must stay hidden at rest in $mode")

                // Sample plate background pixel in the header margin (x=300, y=30) to ensure ZERO hover color flash
                val restPixels = restImg.toComposeImageBitmap().toPixelMap()
                val restHeaderBg = restPixels[300, 30]

                // Hover map canvas -> toolbar appears, NO background color flash mid-transition or settled, NO row shift
                scene.sendPointerEvent(PointerEventType.Move, Offset(240f, 160f), type = PointerType.Mouse)
                val midHoverImg = renderNext(5) // ~80ms mid-animation
                val midHeaderBg = midHoverImg.toComposeImageBitmap().toPixelMap()[300, 30]
                assertEquals(restHeaderBg, midHeaderBg, "Map plate background must NOT flash mid-hover in $mode")
                val settledHoverImg = renderNext(12)
                val settledHeaderBg = settledHoverImg.toComposeImageBitmap().toPixelMap()[300, 30]
                assertEquals(restHeaderBg, settledHeaderBg, "Map plate background must NOT change color on hover in $mode")
                assertEquals(restTops, stopTops(), "Hovering map canvas must NOT shift any timeline row in $mode")
                assertFalse("Modifier" in visibleTexts(), "Hovering map canvas must NOT pop quick actions on active step in $mode")

                // Hover each stop one by one: quick actions MUST appear cleanly with EXACT 0.0f layout shift
                for (name in listOf("Paris", "Lisbonne", "Sintra", "Cascais")) {
                    val pos = scene.semanticsOwners.firstNotNullOf { nodeCenter(it.unmergedRootSemanticsNode, name) }
                    scene.sendPointerEvent(PointerEventType.Move, pos, type = PointerType.Mouse)
                    val hoveredImg = renderNext(4)
                    assertEquals(restTops, stopTops(), "Hovering '$name' caused vertical layout shift in $mode! rest=$restTops now=${stopTops()}")
                    assertTrue("Modifier" in visibleTexts(), "Hovering '$name' should reveal overlaid quick actions in $mode")
                    if (previewDir != null && name == "Paris") {
                        val png = hoveredImg.encodeToData(EncodedImageFormat.PNG)?.bytes
                        if (png != null) File(previewDir, "real-hover-${mode.token}.png").writeBytes(png)
                    }
                }
            } finally {
                scene.close()
            }
        }
    }
}
