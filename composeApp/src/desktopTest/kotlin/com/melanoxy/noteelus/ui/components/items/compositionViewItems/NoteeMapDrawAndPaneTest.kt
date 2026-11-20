@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.notee.NoteeMapStop
import com.melanoxy.noteelus.notee.NoteeMapStyle
import com.melanoxy.noteelus.notee.NoteeMapTransport
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.NoteeMapView
import com.melanoxy.noteelus.notee.NoteeMapWorldData
import com.melanoxy.noteelus.notee.computeNoteeMapStats
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMap
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapStepUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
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
                assertTrue(texts.any { "PARIS" in it }, "Timeline stop PARIS missing: $texts")
                assertTrue(texts.any { "KYOTO" in it }, "Timeline stop KYOTO missing: $texts")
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
}
