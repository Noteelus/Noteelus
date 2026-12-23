@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.capture.AnnotationBackgroundPreset
import com.melanoxy.noteelus.data.capture.AnnotationBackgroundSpec
import com.melanoxy.noteelus.data.capture.AnnotationStrokeSize
import com.melanoxy.noteelus.data.capture.AnnotationTool
import com.melanoxy.noteelus.data.capture.BackgroundAspectRatio
import com.melanoxy.noteelus.data.capture.FreehandPoint
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotation
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.data.capture.computeAnnotationBackgroundLayout
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.capture.ActiveAnnotationDrag
import com.melanoxy.noteelus.ui.capture.AnnotationBackgroundEditorPreview
import com.melanoxy.noteelus.ui.capture.AnnotationColorPopoverContent
import com.melanoxy.noteelus.ui.capture.AnnotationCustomColorPickerCard
import com.melanoxy.noteelus.ui.capture.AnnotationDragMode
import com.melanoxy.noteelus.ui.capture.AnnotationEditorFooter
import com.melanoxy.noteelus.ui.capture.AnnotationEditorToolbar
import com.melanoxy.noteelus.ui.capture.AnnotationLiveEditPreviewCanvas
import com.melanoxy.noteelus.ui.capture.AnnotationStrokePopoverContent
import com.melanoxy.noteelus.ui.capture.AnnotationToolGroupPopoverContent
import com.melanoxy.noteelus.ui.capture.CapturePopoverIcons
import com.melanoxy.noteelus.ui.capture.applyAnnotationDrag
import com.melanoxy.noteelus.ui.capture.hitTestAnyAnnotation
import com.melanoxy.noteelus.ui.capture.recolorAnnotation
import com.melanoxy.noteelus.ui.capture.resizeAnnotationStroke
import com.melanoxy.noteelus.ui.capture.resolveSelectionAfterCanvasTap
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.math.abs
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenshotAnnotationRendererTest {

    private fun makeSolidPng(width: Int, height: Int, argb: Int): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.drawRect(
            Rect.makeXYWH(0f, 0f, width.toFloat(), height.toFloat()),
            Paint().apply { color = argb },
        )
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    @Test
    fun rendersArrowsRectanglesHighlightsBlurTextAndStepBadgesToPng() {
        val basePng = makeSolidPng(320, 200, 0xFF1E222A.toInt())

        val annotations = listOf(
            ScreenshotAnnotation.Arrow(
                0.1f, 0.1f, 0.7f, 0.5f,
                strokeRatio = AnnotationStrokeSize.THICK.strokeRatioFor(AnnotationTool.ARROW),
            ),
            ScreenshotAnnotation.Rectangle(
                0.2f, 0.2f, 0.8f, 0.8f,
                strokeRatio = AnnotationStrokeSize.THIN.strokeRatioFor(AnnotationTool.RECTANGLE),
            ),
            ScreenshotAnnotation.Highlight(0.1f, 0.8f, 0.9f, 0.9f),
            ScreenshotAnnotation.Blur(
                0.5f, 0.1f, 0.9f, 0.4f,
                strokeRatio = AnnotationStrokeSize.EXTRA.strokeRatioFor(AnnotationTool.BLUR),
            ),
            ScreenshotAnnotation.TextLabel(0.15f, 0.35f, "Bug here"),
            ScreenshotAnnotation.StepBadge(
                id = 1L, x = 0.2f, y = 0.25f, number = 1,
                colorArgb = 0xFFE53935.toInt(),
                strokeRatio = AnnotationStrokeSize.MEDIUM.strokeRatioFor(AnnotationTool.STEP_BADGE),
            ),
            ScreenshotAnnotation.StepBadge(
                id = 2L, x = 0.75f, y = 0.65f, number = 2,
                colorArgb = 0xFFFFC107.toInt(),
                strokeRatio = AnnotationStrokeSize.THICK.strokeRatioFor(AnnotationTool.STEP_BADGE),
            ),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        assertTrue(outPng.isNotEmpty())
        assertFalse(basePng.contentEquals(outPng))

        val decoded = Image.makeFromEncoded(outPng)
        assertEquals(320, decoded.width)
        assertEquals(200, decoded.height)
    }

    @Test
    fun expandsCanvasCleanlyForSideBySideMontageAndOutOfBoundsStepBadges() {
        val basePng = makeSolidPng(200, 160, 0xFF22262E.toInt())
        val overlayPng = makeSolidPng(140, 120, 0xFF2196F3.toInt())

        // Place second screenshot strictly to the right of base image + badge #1 on left margin
        val annotations = listOf(
            ScreenshotAnnotation.ImageOverlay(
                id = 10L,
                pngBytes = overlayPng,
                imageWidth = 140,
                imageHeight = 120,
                left = 1.10f,
                top = 0.10f,
                right = 1.80f,
                bottom = 0.85f,
            ),
            ScreenshotAnnotation.StepBadge(
                id = 11L,
                x = -0.15f,
                y = 0.50f,
                number = 1,
                colorArgb = 0xFFE53935.toInt(),
                strokeRatio = AnnotationStrokeSize.MEDIUM.strokeRatioFor(AnnotationTool.STEP_BADGE),
            ),
            ScreenshotAnnotation.Arrow(
                startX = 0.5f,
                startY = 0.5f,
                endX = 1.25f,
                endY = 0.45f,
                colorArgb = 0xFFFFC107.toInt(),
                strokeRatio = AnnotationStrokeSize.THICK.strokeRatioFor(AnnotationTool.ARROW),
            ),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        val decoded = Image.makeFromEncoded(outPng)
        assertTrue(decoded.width > 360, "Expected expanded montage width > 360, got ${decoded.width}")
        assertTrue(decoded.height >= 160, "Expected montage height >= 160, got ${decoded.height}")

        val montageOut = System.getenv("NOTEELUS_MONTAGE_PREVIEW_OUT")
        if (!montageOut.isNullOrBlank()) {
            val f = File(montageOut)
            f.parentFile?.mkdirs()
            f.writeBytes(outPng)
        }
    }

    @Test
    fun overlayAddedAfterArrowAndBadgeDoesNotCoverThem() {
        val basePng = makeSolidPng(200, 200, 0xFF101010.toInt())
        val blueOverlayPng = makeSolidPng(200, 200, 0xFF0000FF.toInt())

        // Insert Arrow and StepBadge BEFORE the full-size blue ImageOverlay;
        // live editor z-order puts ImageOverlays beneath vectors and StepBadges on top.
        val annotations = listOf(
            ScreenshotAnnotation.Arrow(
                startX = 0.0f,
                startY = 0.5f,
                endX = 1.0f,
                endY = 0.5f,
                colorArgb = 0xFFFF0000.toInt(),
                strokeRatio = 0.05f,
            ),
            ScreenshotAnnotation.StepBadge(
                id = 2L,
                x = 0.5f,
                y = 0.25f,
                number = 1,
                colorArgb = 0xFF00FF00.toInt(),
                strokeRatio = 0.20f,
            ),
            ScreenshotAnnotation.ImageOverlay(
                id = 1L,
                pngBytes = blueOverlayPng,
                imageWidth = 200,
                imageHeight = 200,
                left = 0.0f,
                top = 0.0f,
                right = 1.0f,
                bottom = 1.0f,
            ),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        Image.makeFromEncoded(outPng).use { decoded ->
            org.jetbrains.skia.Bitmap.makeFromImage(decoded).use { bmp ->
                // Background corner should be blue from the overlay
                val corner = bmp.getColor(10, 10)
                assertTrue((corner and 0xFF) > 200 && ((corner ushr 16) and 0xFF) < 40, "Expected blue overlay at corner, got #${corner.toUInt().toString(16)}")

                // Arrow center (100, 100) must still be bright red (not covered by the later overlay)
                val arrowPx = bmp.getColor(100, 100)
                assertTrue(((arrowPx ushr 16) and 0xFF) > 200 && (arrowPx and 0xFF) < 40, "Expected red arrow on top of overlay, got #${arrowPx.toUInt().toString(16)}")

                // StepBadge edge (86, 50) must still be bright green (not covered by the later overlay)
                val badgePx = bmp.getColor(86, 50)
                assertTrue(((badgePx ushr 8) and 0xFF) > 200 && (badgePx and 0xFF) < 40, "Expected green badge on top of overlay, got #${badgePx.toUInt().toString(16)}")
            }
        }
    }

    @Test
    fun rendersFreehandStrokesAndSinglePointDotsToPng() {
        val basePng = makeSolidPng(200, 200, 0xFF101010.toInt())
        val annotations = listOf(
            ScreenshotAnnotation.Freehand(
                points = listOf(
                    FreehandPoint(0.15f, 0.50f),
                    FreehandPoint(0.35f, 0.50f),
                    FreehandPoint(0.65f, 0.50f),
                    FreehandPoint(0.85f, 0.50f),
                ),
                colorArgb = 0xFFFF0000.toInt(),
                strokeRatio = 0.04f,
            ),
            ScreenshotAnnotation.Freehand(
                points = listOf(FreehandPoint(0.50f, 0.25f)),
                colorArgb = 0xFF00FF00.toInt(),
                strokeRatio = 0.06f,
            ),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        Image.makeFromEncoded(outPng).use { decoded ->
            org.jetbrains.skia.Bitmap.makeFromImage(decoded).use { bmp ->
                val strokePx = bmp.getColor(100, 100)
                assertTrue(
                    ((strokePx ushr 16) and 0xFF) > 200 && (strokePx and 0xFF) < 40,
                    "Expected red freehand stroke at center, got #${strokePx.toUInt().toString(16)}",
                )
                val dotPx = bmp.getColor(100, 50)
                assertTrue(
                    ((dotPx ushr 8) and 0xFF) > 200 && ((dotPx ushr 16) and 0xFF) < 40,
                    "Expected green freehand dot at (100, 50), got #${dotPx.toUInt().toString(16)}",
                )
            }
        }
    }

    private fun TestScene.clickTestTag(tag: String) {
        var bounds: androidx.compose.ui.geometry.Rect? = null
        repeat(40) {
            renderFrame()
            bounds = boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            if (bounds != null) return@repeat
            Thread.sleep(15)
        }
        val found = bounds ?: error("Could not find testTag '$tag'")
        clickAt(found.center.x, found.center.y)
        renderFrame()
    }

    @Test
    fun annotationToolbarColorAndStrokePopoversUpdateSelection() {
        var activeColor by mutableStateOf(0xFFE53935.toInt())
        var activeStroke by mutableStateOf(AnnotationStrokeSize.MEDIUM)

        TestScene(width = 900, height = 640, density = 1f) {
            NoteeTheme(
                themeMode = ThemeMode.Light,
                darkBackground = DarkBackground.Ink,
                accent = AccentColor.Coral,
            ) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    AnnotationEditorToolbar(
                        activeTool = AnnotationTool.ARROW,
                        onSelectTool = {},
                        activeStrokeSize = activeStroke,
                        onSelectStrokeSize = { activeStroke = it },
                        activeColorArgb = activeColor,
                        onSelectColor = { activeColor = it },
                        canUndo = true,
                        canRedo = false,
                        onAddScreenshot = {},
                        onUndo = {},
                        onRedo = {},
                        onCrop = {},
                    )
                }
            }
        }.use { scene ->
            // Pick Violet swatch from the color pill popover
            scene.clickTestTag("annotation_color_pill")
            scene.clickTestTag("annotation_color_swatch_Violet")
            assertEquals(0xFF8E5CF6.toInt(), activeColor)

            // Reopen color pill, pick Blanc swatch
            scene.clickTestTag("annotation_color_pill")
            scene.clickTestTag("annotation_color_swatch_Blanc")
            assertEquals(0xFFFFFFFF.toInt(), activeColor)

            // Open custom color wheel picker inside color popover
            scene.clickTestTag("annotation_color_pill")
            scene.clickTestTag("annotation_color_custom_wheel")
            var customPickerBounds: androidx.compose.ui.geometry.Rect? = null
            repeat(20) {
                scene.renderFrame()
                customPickerBounds = scene.boundsOf {
                    it.config.getOrNull(SemanticsProperties.TestTag) == "annotation_custom_color_picker"
                }
                if (customPickerBounds != null) return@repeat
                Thread.sleep(15)
            }
            assertTrue(customPickerBounds != null, "Expected custom HSV color picker card to open")

            // Switch to stroke pill and pick EXTRA (close color popup first by pressing Esc)
            scene.pressKey(androidx.compose.ui.input.key.Key.Escape)
            scene.renderFrame()
            scene.clickTestTag("annotation_stroke_pill")
            scene.clickTestTag("annotation_stroke_EXTRA")
            assertEquals(AnnotationStrokeSize.EXTRA, activeStroke)
        }
    }

    @Test
    fun annotationToolbarToolGroupPillsSwitchBetweenGroupedTools() {
        var activeTool by mutableStateOf(AnnotationTool.ARROW)

        TestScene(width = 900, height = 640, density = 1f) {
            NoteeTheme(
                themeMode = ThemeMode.Dark,
                darkBackground = DarkBackground.Ink,
                accent = AccentColor.Coral,
            ) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    AnnotationEditorToolbar(
                        activeTool = activeTool,
                        onSelectTool = { activeTool = it },
                        activeStrokeSize = AnnotationStrokeSize.MEDIUM,
                        onSelectStrokeSize = {},
                        activeColorArgb = 0xFFE53935.toInt(),
                        onSelectColor = {},
                        canUndo = false,
                        canRedo = false,
                        onAddScreenshot = {},
                        onUndo = {},
                        onRedo = {},
                        onCrop = {},
                    )
                }
            }
        }.use { scene ->
            // Open draw group via chevron and select HIGHLIGHT
            scene.clickTestTag("annotation_tool_group_draw_chevron")
            scene.clickTestTag("annotation_tool_option_HIGHLIGHT")
            assertEquals(AnnotationTool.HIGHLIGHT, activeTool)

            // Open label group via chevron and select STEP_BADGE
            scene.clickTestTag("annotation_tool_group_label_chevron")
            scene.clickTestTag("annotation_tool_option_STEP_BADGE")
            assertEquals(AnnotationTool.STEP_BADGE, activeTool)

            // Clicking draw group primary icon recalls lastDrawTool (HIGHLIGHT)
            scene.clickTestTag("annotation_tool_group_draw")
            assertEquals(AnnotationTool.HIGHLIGHT, activeTool)

            // Open draw group again and switch to FREEHAND
            scene.clickTestTag("annotation_tool_group_draw_chevron")
            scene.clickTestTag("annotation_tool_option_FREEHAND")
            assertEquals(AnnotationTool.FREEHAND, activeTool)
        }
    }

    @Test
    fun rendersLightAndDarkAnnotationToolbarPreview() {
        val scene = ImageComposeScene(width = 1760, height = 2400, density = Density(2f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color(0xFF888D96))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NoteeTheme(
                    themeMode = ThemeMode.Dark,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.borderSoft, shape)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AnnotationEditorToolbar(
                            activeTool = AnnotationTool.FREEHAND,
                            onSelectTool = {},
                            activeStrokeSize = AnnotationStrokeSize.MEDIUM,
                            onSelectStrokeSize = {},
                            activeColorArgb = 0xFFFF2D6F.toInt(),
                            onSelectColor = {},
                            canUndo = true,
                            canRedo = false,
                            onAddScreenshot = {},
                            onUndo = {},
                            onRedo = {},
                            onCrop = {},
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Notee.colors.insetBg)
                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(10.dp))
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AnnotationColorPopoverContent(
                                activeColorArgb = 0xFFFF2D6F.toInt(),
                                isCustomOpen = false,
                                onSelectColor = {},
                                onToggleCustomPicker = {},
                                hoveredSwatchIndex = 2,
                            )
                            AnnotationCustomColorPickerCard(
                                initialColorArgb = 0xFFFF2D6F.toInt(),
                                onColorChange = {},
                                onConfirm = {},
                            )
                            AnnotationStrokePopoverContent(
                                activeStrokeSize = AnnotationStrokeSize.MEDIUM,
                                onSelectStrokeSize = {},
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                AnnotationToolGroupPopoverContent(
                                    items = listOf(
                                        Triple(AnnotationTool.FREEHAND, CapturePopoverIcons.AnnotatePen, "Dessiner"),
                                        Triple(AnnotationTool.HIGHLIGHT, CapturePopoverIcons.AnnotateHighlighter, "Surligner"),
                                    ),
                                    activeTool = AnnotationTool.FREEHAND,
                                    onSelectTool = {},
                                )
                                AnnotationToolGroupPopoverContent(
                                    items = listOf(
                                        Triple(AnnotationTool.TEXT, CapturePopoverIcons.AnnotateText, "Texte"),
                                        Triple(AnnotationTool.STEP_BADGE, CapturePopoverIcons.AnnotateStepBadge, "Numéros (1, 2, 3…)"),
                                    ),
                                    activeTool = AnnotationTool.STEP_BADGE,
                                    onSelectTool = {},
                                )
                            }
                        }
                        AnnotationEditorFooter(
                            hint = "2 élément(s) · ⌘V pour coller une image",
                            isApplying = false,
                            isSavingToFile = false,
                            justSavedToFile = false,
                            onSaveToFile = {},
                            onDismiss = {},
                            onApply = {},
                        )
                    }
                }
                NoteeTheme(
                    themeMode = ThemeMode.Light,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.borderSoft, shape)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AnnotationEditorToolbar(
                            activeTool = AnnotationTool.STEP_BADGE,
                            onSelectTool = {},
                            activeStrokeSize = AnnotationStrokeSize.THICK,
                            onSelectStrokeSize = {},
                            activeColorArgb = 0xFFFF9500.toInt(),
                            onSelectColor = {},
                            canUndo = true,
                            canRedo = true,
                            onAddScreenshot = {},
                            onUndo = {},
                            onRedo = {},
                            onCrop = {},
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Notee.colors.insetBg)
                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(10.dp))
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AnnotationColorPopoverContent(
                                activeColorArgb = 0xFFFFFFFF.toInt(),
                                isCustomOpen = false,
                                onSelectColor = {},
                                onToggleCustomPicker = {},
                                hoveredSwatchIndex = 1,
                            )
                            AnnotationCustomColorPickerCard(
                                initialColorArgb = 0xFF0A84FF.toInt(),
                                onColorChange = {},
                                onConfirm = {},
                            )
                            AnnotationStrokePopoverContent(
                                activeStrokeSize = AnnotationStrokeSize.THICK,
                                onSelectStrokeSize = {},
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                AnnotationToolGroupPopoverContent(
                                    items = listOf(
                                        Triple(AnnotationTool.FREEHAND, CapturePopoverIcons.AnnotatePen, "Dessiner"),
                                        Triple(AnnotationTool.HIGHLIGHT, CapturePopoverIcons.AnnotateHighlighter, "Surligner"),
                                    ),
                                    activeTool = AnnotationTool.HIGHLIGHT,
                                    onSelectTool = {},
                                )
                                AnnotationToolGroupPopoverContent(
                                    items = listOf(
                                        Triple(AnnotationTool.TEXT, CapturePopoverIcons.AnnotateText, "Texte"),
                                        Triple(AnnotationTool.STEP_BADGE, CapturePopoverIcons.AnnotateStepBadge, "Numéros (1, 2, 3…)"),
                                    ),
                                    activeTool = AnnotationTool.STEP_BADGE,
                                    onSelectTool = {},
                                )
                            }
                        }
                        AnnotationEditorFooter(
                            hint = "0 élément(s) · ⌘V pour coller une image",
                            isApplying = false,
                            isSavingToFile = false,
                            justSavedToFile = true,
                            onSaveToFile = {},
                            onDismiss = {},
                            onApply = {},
                        )
                    }
                }
            }
        }
        val rendered = scene.render()
        val pngBytes = rendered.encodeToData(EncodedImageFormat.PNG)!!.bytes
        assertTrue(pngBytes.isNotEmpty())
        scene.close()

        val outPath = System.getenv("NOTEELUS_ANNOTATION_PREVIEW_OUT")
            ?: System.getProperty("noteelus.annotationPreviewOut")
        if (!outPath.isNullOrBlank()) {
            val outFile = File(outPath)
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(pngBytes)
        }
    }

    @Test
    fun rendersCurvedArrowWithBezierShaftAndAlignedHead() {
        val basePng = makeSolidPng(400, 260, 0xFF1A1D24.toInt())
        val curved = ScreenshotAnnotation.Arrow(
            startX = 0.15f,
            startY = 0.50f,
            endX = 0.85f,
            endY = 0.50f,
            colorArgb = 0xFFFF2D6F.toInt(),
            strokeRatio = 0.03f,
            controlX = 0.50f,
            controlY = 0.05f,
            id = 1L,
        )
        // Check curve midpoint matches B(0.5) = 0.25*S + 0.5*C + 0.25*E = (0.50, 0.275)
        val (mx, my) = curved.curveMidpoint()
        assertTrue(abs(mx - 0.50f) < 0.001f)
        assertTrue(abs(my - 0.275f) < 0.001f)

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, listOf(curved))
        Image.makeFromEncoded(outPng).use { decoded ->
            org.jetbrains.skia.Bitmap.makeFromImage(decoded).use { bmp ->
                // Midpoint on bowed curve (200, 72) must be pink
                val onCurve = bmp.getColor(200, 72)
                assertTrue(
                    ((onCurve ushr 16) and 0xFF) > 200 && ((onCurve ushr 8) and 0xFF) < 80,
                    "Expected pink curved arrow at (200, 72), got #${onCurve.toUInt().toString(16)}",
                )
                // Straight chord midpoint (200, 130) must stay dark background
                val onChord = bmp.getColor(200, 130)
                assertTrue(
                    ((onChord ushr 16) and 0xFF) < 50 && ((onChord ushr 8) and 0xFF) < 50,
                    "Expected dark background at straight chord midpoint (200, 130), got #${onChord.toUInt().toString(16)}",
                )
            }
        }
    }

    @Test
    fun everyAnnotationTypeCanBeHitTestedMovedResizedCurvedAndRestyled() {
        val overlayPng = makeSolidPng(60, 60, 0xFF2196F3.toInt())
        val baseW = 1000f
        val baseH = 600f
        val minDim = 600f

        val arrow = ScreenshotAnnotation.Arrow(0.2f, 0.5f, 0.6f, 0.5f, colorArgb = 0xFFFF2D6F.toInt(), strokeRatio = 0.01f, id = 1L)
        val rect = ScreenshotAnnotation.Rectangle(0.1f, 0.2f, 0.8f, 0.8f, colorArgb = 0xFFE53935.toInt(), strokeRatio = 0.01f, id = 2L)
        val highlight = ScreenshotAnnotation.Highlight(0.2f, 0.6f, 0.5f, 0.7f, colorArgb = 0xFFFFD60A.toInt(), strokeRatio = 0.01f, id = 3L)
        val blur = ScreenshotAnnotation.Blur(0.6f, 0.6f, 0.8f, 0.75f, strokeRatio = 0.02f, id = 4L)
        val freehand = ScreenshotAnnotation.Freehand(
            points = listOf(FreehandPoint(0.2f, 0.3f), FreehandPoint(0.4f, 0.3f)),
            colorArgb = 0xFF34C759.toInt(),
            strokeRatio = 0.01f,
            id = 5L,
        )
        val label = ScreenshotAnnotation.TextLabel(0.3f, 0.4f, "Note", colorArgb = 0xFF0A84FF.toInt(), strokeRatio = 0.03f, id = 6L)
        val badge = ScreenshotAnnotation.StepBadge(id = 7L, x = 0.5f, y = 0.5f, number = 1, colorArgb = 0xFFFF9500.toInt(), strokeRatio = 0.06f)
        val overlay = ScreenshotAnnotation.ImageOverlay(id = 8L, pngBytes = overlayPng, imageWidth = 60, imageHeight = 60, left = 0.7f, top = 0.1f, right = 0.85f, bottom = 0.35f)

        // MOVE works for all 8 subclasses
        listOf(arrow, rect, highlight, blur, freehand, label, badge, overlay).forEach { ann ->
            val moved = applyAnnotationDrag(
                drag = ActiveAnnotationDrag(ann.id, AnnotationDragMode.MOVE, Offset.Zero, ann),
                dx = 0.05f,
                dy = -0.04f,
                baseW = baseW,
                baseH = baseH,
                scale = 1f,
                snapStraightPx = 6f,
            )
            when (moved) {
                is ScreenshotAnnotation.Arrow -> {
                    assertTrue(abs(moved.startX - 0.25f) < 1e-4f)
                    assertTrue(abs(moved.endY - 0.46f) < 1e-4f)
                }
                is ScreenshotAnnotation.Rectangle -> assertTrue(abs(moved.left - 0.15f) < 1e-4f)
                is ScreenshotAnnotation.Highlight -> assertTrue(abs(moved.top - 0.56f) < 1e-4f)
                is ScreenshotAnnotation.Blur -> assertTrue(abs(moved.right - 0.85f) < 1e-4f)
                is ScreenshotAnnotation.Freehand -> assertTrue(abs(moved.points[0].x - 0.25f) < 1e-4f)
                is ScreenshotAnnotation.TextLabel -> assertTrue(abs(moved.y - 0.36f) < 1e-4f)
                is ScreenshotAnnotation.StepBadge -> assertTrue(abs(moved.x - 0.55f) < 1e-4f)
                is ScreenshotAnnotation.ImageOverlay -> assertTrue(abs(moved.left - 0.75f) < 1e-4f)
            }
        }

        // ARROW_MID curving and snap-to-straight
        val curved = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(arrow.id, AnnotationDragMode.ARROW_MID, Offset.Zero, arrow),
            dx = 0f,
            dy = -0.15f,
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Arrow
        assertTrue(curved.isCurved)
        val (cmx, cmy) = curved.curveMidpoint()
        assertTrue(abs(cmx - 0.4f) < 1e-4f)
        assertTrue(abs(cmy - 0.35f) < 1e-4f)

        val snapped = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(curved.id, AnnotationDragMode.ARROW_MID, Offset.Zero, curved),
            dx = 0f,
            dy = 0.152f, // brings midpoint within ~1.2px of the horizontal chord
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Arrow
        assertFalse(snapped.isCurved, "Expected arrow midpoint near chord to snap straight")

        // ARROW_END rotates curved arrow's control point proportionally
        val rotated = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(curved.id, AnnotationDragMode.ARROW_END, Offset.Zero, curved),
            dx = -0.4f,
            dy = 0.4f, // now vertical downward chord
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Arrow
        assertTrue(rotated.isCurved)
        assertTrue(rotated.controlX!! > rotated.startX, "Expected control point to rotate outward to the right of downward chord")

        // RESIZE_BR / RESIZE_TL on Rectangle, Highlight, Blur with min-size clamp
        val shrunkRect = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(rect.id, AnnotationDragMode.RESIZE_BR, Offset.Zero, rect),
            dx = -10f,
            dy = -10f,
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Rectangle
        assertTrue(shrunkRect.right > shrunkRect.left)
        assertTrue(shrunkRect.bottom > shrunkRect.top)

        val grownHighlight = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(highlight.id, AnnotationDragMode.RESIZE_TL, Offset.Zero, highlight),
            dx = -0.05f,
            dy = -0.05f,
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Highlight
        assertTrue(abs(grownHighlight.left - 0.15f) < 1e-4f)

        val grownBlur = applyAnnotationDrag(
            drag = ActiveAnnotationDrag(blur.id, AnnotationDragMode.RESIZE_BR, Offset.Zero, blur),
            dx = 0.05f,
            dy = 0.05f,
            baseW = baseW,
            baseH = baseH,
            scale = 1f,
            snapStraightPx = 6f,
        ) as ScreenshotAnnotation.Blur
        assertTrue(abs(grownBlur.right - 0.85f) < 1e-4f)

        // Hit-test priority: StepBadge and Arrow win over enclosing Rectangle; selected handle wins over all
        val list = listOf(rect, arrow, badge)
        val hitBadge = hitTestAnyAnnotation(Offset(500f, 300f), list, selectedId = null, baseW, baseH, minDim, 1f, 0f, 0f, 14f, 10f)
        assertEquals(badge.id, hitBadge?.annotationId)
        val hitArrow = hitTestAnyAnnotation(Offset(300f, 300f), list, selectedId = null, baseW, baseH, minDim, 1f, 0f, 0f, 14f, 10f)
        assertEquals(arrow.id, hitArrow?.annotationId)
        val hitMidHandle = hitTestAnyAnnotation(Offset(400f, 300f), list, selectedId = arrow.id, baseW, baseH, minDim, 1f, 0f, 0f, 14f, 10f)
        assertEquals(AnnotationDragMode.ARROW_MID, hitMidHandle?.mode)

        // Live recolor & stroke resize
        assertEquals(0xFF0A84FF.toInt(), recolorAnnotation(arrow, 0xFF0A84FF.toInt()).colorArgb)
        assertEquals(blur, recolorAnnotation(blur, 0xFF0A84FF.toInt()))
        assertEquals(
            AnnotationStrokeSize.EXTRA.strokeRatioFor(AnnotationTool.RECTANGLE),
            resizeAnnotationStroke(rect, AnnotationStrokeSize.EXTRA).strokeRatio,
        )
        assertEquals(highlight, resizeAnnotationStroke(highlight, AnnotationStrokeSize.EXTRA))
    }

    @Test
    fun rendersSelectedCurvedArrowAndRectHandlesPreview() {
        val sampleAnnotations = listOf<ScreenshotAnnotation>(
            ScreenshotAnnotation.Arrow(
                startX = 0.14f,
                startY = 0.52f,
                endX = 0.54f,
                endY = 0.58f,
                colorArgb = 0xFFFF2D6F.toInt(),
                strokeRatio = 0.030f,
                controlX = 0.34f,
                controlY = 0.20f,
                id = 1L,
            ),
            ScreenshotAnnotation.Rectangle(
                left = 0.62f,
                top = 0.26f,
                right = 0.90f,
                bottom = 0.72f,
                colorArgb = 0xFF0A84FF.toInt(),
                strokeRatio = 0.015f,
                id = 2L,
            ),
        )
        val scene = ImageComposeScene(width = 1400, height = 840, density = Density(2f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color(0xFF888D96))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NoteeTheme(
                    themeMode = ThemeMode.Light,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    AnnotationLiveEditPreviewCanvas(
                        annotations = sampleAnnotations,
                        selectedIds = setOf(1L, 2L),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(185.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(12.dp)),
                    )
                }
                NoteeTheme(
                    themeMode = ThemeMode.Dark,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    AnnotationLiveEditPreviewCanvas(
                        annotations = sampleAnnotations,
                        selectedIds = setOf(1L, 2L),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(185.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
        val rendered = scene.render()
        val pngBytes = rendered.encodeToData(EncodedImageFormat.PNG)!!.bytes
        assertTrue(pngBytes.isNotEmpty())
        scene.close()

        val outPath = System.getenv("NOTEELUS_ARROW_EDIT_PREVIEW_OUT")
            ?: System.getProperty("noteelus.arrowEditPreviewOut")
        if (!outPath.isNullOrBlank()) {
            val outFile = File(outPath)
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(pngBytes)
        }
    }

    @Test
    fun computeBackgroundLayoutRespectsPaddingInsetAndAspectRatios() {
        val disabled = computeAnnotationBackgroundLayout(800f, 500f, AnnotationBackgroundSpec())
        assertEquals(800f, disabled.canvasW)
        assertEquals(500f, disabled.canvasH)
        assertEquals(0f, disabled.contentLeft)
        assertEquals(0f, disabled.contentTop)
        assertEquals(0f, disabled.cornerRadiusPx)

        val padded = computeAnnotationBackgroundLayout(
            800f,
            500f,
            AnnotationBackgroundSpec(
                preset = AnnotationBackgroundPreset.AURORA_SILK,
                padding = 0.5f,
                cornerRadius = 0.4f,
                shadow = 0.6f,
                blur = 0.25f,
                inset = 0.3f,
                aspectRatio = BackgroundAspectRatio.AUTO,
            ),
        )
        assertTrue(padded.canvasW > 800f)
        assertTrue(padded.canvasH > 500f)
        assertTrue(padded.contentLeft > 0f)
        assertTrue(padded.contentTop > 0f)
        assertTrue(padded.cornerRadiusPx > 0f)
        assertTrue(padded.insetPx > 0f)
        assertTrue(padded.blurSigmaPx > 0f)

        val widescreen = computeAnnotationBackgroundLayout(
            500f,
            500f,
            AnnotationBackgroundSpec(
                preset = AnnotationBackgroundPreset.SUNSET_DUNES,
                padding = 0.4f,
                aspectRatio = BackgroundAspectRatio.WIDESCREEN_16_9,
            ),
        )
        assertTrue(abs(widescreen.canvasW / widescreen.canvasH - 16f / 9f) < 0.01f)
        assertTrue(widescreen.canvasW >= 500f && widescreen.canvasH >= 500f)

        val classic = computeAnnotationBackgroundLayout(
            500f,
            500f,
            AnnotationBackgroundSpec(
                preset = AnnotationBackgroundPreset.OCEAN_GLASS,
                padding = 0.4f,
                aspectRatio = BackgroundAspectRatio.CLASSIC_4_3,
            ),
        )
        assertTrue(abs(classic.canvasW / classic.canvasH - 4f / 3f) < 0.01f)

        val square = computeAnnotationBackgroundLayout(
            800f,
            400f,
            AnnotationBackgroundSpec(
                preset = AnnotationBackgroundPreset.EMERALD_MIST,
                padding = 0.4f,
                aspectRatio = BackgroundAspectRatio.SQUARE_1_1,
            ),
        )
        assertTrue(abs(square.canvasW - square.canvasH) < 0.5f)
        assertTrue(square.canvasW >= 800f)
    }

    @Test
    fun generateProceduralBackgroundWallpapersIfRequested() {
        val outDirPath = System.getenv("NOTEELUS_GENERATE_BG_ASSETS_DIR")
            ?: System.getProperty("noteelus.generateBgAssetsDir")
        if (outDirPath.isNullOrBlank()) return

        val outDir = File(outDirPath)
        outDir.mkdirs()

        val width = 1280
        val height = 800

        val shaders = mapOf(
            "bg_aurora_silk.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(123.34, 456.21));
                    p += dot(p, p + 45.32);
                    return fract(p.x * p.y);
                }
                float noise(float2 p) {
                    float2 i = floor(p);
                    float2 f = fract(p);
                    float2 u = f * f * (3.0 - 2.0 * f);
                    return mix(
                        mix(hash(i + float2(0.0, 0.0)), hash(i + float2(1.0, 0.0)), u.x),
                        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
                        u.y
                    );
                }
                float fbm(float2 p) {
                    float v = 0.0;
                    float a = 0.5;
                    for (int i = 0; i < 4; i++) {
                        v += a * noise(p);
                        p = p * 2.02 + float2(1.7, 9.2);
                        a *= 0.5;
                    }
                    return v;
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    float2 p = (uv - 0.5) * float2(iRes.x / iRes.y, 1.0) * 1.15;
                    float n = fbm(p * 1.2 + float2(1.4, 2.2));
                    float band1 = sin((uv.y - 0.28 + 0.22 * sin(uv.x * 3.1 + n * 1.6)) * 4.4);
                    float band2 = sin((uv.y - 0.62 - 0.18 * cos(uv.x * 2.7 + n * 1.9)) * 3.8);
                    float3 c0 = float3(0.035, 0.048, 0.165);
                    float3 c1 = float3(0.185, 0.165, 0.640);
                    float3 c2 = float3(0.495, 0.245, 0.895);
                    float3 c3 = float3(0.925, 0.235, 0.535);
                    float3 c4 = float3(0.115, 0.690, 0.945);
                    float3 col = mix(c0, c1, smoothstep(-0.7, 0.85, band1));
                    col = mix(col, c2, smoothstep(0.0, 0.95, band1) * 0.78);
                    col = mix(col, c3, smoothstep(0.15, 0.98, band2) * (0.45 + 0.55 * uv.x) * 0.85);
                    col = mix(col, c4, exp(-dot(uv - float2(0.18, 0.78), uv - float2(0.18, 0.78)) * 3.8) * 0.62);
                    float ridge = exp(-pow(band1 - 0.65, 2.0) * 18.0) * 0.18 + exp(-pow(band2 - 0.72, 2.0) * 20.0) * 0.14;
                    col += float3(0.96, 0.86, 1.0) * ridge;
                    float vign = 1.0 - 0.18 * dot(uv - 0.5, uv - 0.5) * 2.0;
                    col *= vign;
                    float grain = (hash(frag) - 0.5) * 0.012;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
            "bg_sunset_dunes.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(127.1, 311.7));
                    p += dot(p, p + 34.23);
                    return fract(p.x * p.y);
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    // Rich dusk sky gradient without blown-out white
                    float3 skyTop = float3(0.245, 0.105, 0.490);
                    float3 skyMid = float3(0.760, 0.295, 0.515);
                    float3 skyBot = float3(0.965, 0.545, 0.365);
                    float3 col = mix(skyTop, skyMid, smoothstep(0.0, 0.52, uv.y + uv.x * 0.08));
                    col = mix(col, skyBot, smoothstep(0.26, 0.78, uv.y));
                    // Gentle warm sunset glow upper-right
                    float2 sunPos = float2(0.78, 0.22);
                    float sunGlow = exp(-dot(uv - sunPos, uv - sunPos) * 6.5);
                    col = mix(col, float3(0.996, 0.775, 0.485), sunGlow * 0.52);

                    // 4 layered sweeping curved dunes with soft sunlit rim highlights
                    float y1 = 0.40 + 0.085 * sin(uv.x * 3.4 + 0.4) - 0.04 * uv.x;
                    float m1 = smoothstep(y1 - 0.006, y1 + 0.006, uv.y);
                    float r1 = exp(-pow((uv.y - y1) * 32.0, 2.0));
                    float3 d1 = mix(float3(0.865, 0.385, 0.615), float3(0.560, 0.165, 0.435), smoothstep(y1, 1.0, uv.y));
                    col = mix(col, d1, m1);
                    col += float3(1.0, 0.80, 0.76) * r1 * 0.14;

                    float y2 = 0.55 + 0.095 * sin(uv.x * 3.1 - 1.2) + 0.04 * uv.x;
                    float m2 = smoothstep(y2 - 0.006, y2 + 0.006, uv.y);
                    float r2 = exp(-pow((uv.y - y2) * 30.0, 2.0));
                    float3 d2 = mix(float3(0.945, 0.425, 0.405), float3(0.610, 0.165, 0.335), smoothstep(y2, 1.0, uv.y));
                    col = mix(col, d2, m2);
                    col += float3(1.0, 0.78, 0.60) * r2 * 0.16;

                    float y3 = 0.70 + 0.075 * sin(uv.x * 3.9 + 1.8) - 0.03 * uv.x;
                    float m3 = smoothstep(y3 - 0.006, y3 + 0.006, uv.y);
                    float r3 = exp(-pow((uv.y - y3) * 28.0, 2.0));
                    float3 d3 = mix(float3(0.980, 0.585, 0.310), float3(0.765, 0.255, 0.295), smoothstep(y3, 1.0, uv.y));
                    col = mix(col, d3, m3);
                    col += float3(1.0, 0.86, 0.68) * r3 * 0.18;

                    float y4 = 0.84 + 0.055 * sin(uv.x * 3.4 - 0.3);
                    float m4 = smoothstep(y4 - 0.006, y4 + 0.006, uv.y);
                    float3 d4 = mix(float3(0.992, 0.720, 0.430), float3(0.875, 0.395, 0.290), smoothstep(y4, 1.0, uv.y));
                    col = mix(col, d4, m4);

                    float grain = (hash(frag) - 0.5) * 0.011;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
            "bg_ocean_glass.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(123.34, 456.21));
                    p += dot(p, p + 45.32);
                    return fract(p.x * p.y);
                }
                float noise(float2 p) {
                    float2 i = floor(p);
                    float2 f = fract(p);
                    float2 u = f * f * (3.0 - 2.0 * f);
                    return mix(
                        mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
                        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
                        u.y
                    );
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    float2 p = uv * float2(3.6, 2.5);
                    float w1 = sin(p.x * 1.4 + p.y * 0.8 + noise(p * 1.2) * 2.2);
                    float w2 = sin(p.x * 0.9 - p.y * 1.5 + noise(p * 1.8 + 4.1) * 2.0);
                    float w3 = cos(p.x * 1.8 + p.y * 1.3 - noise(p * 2.1 + 7.3) * 1.8);
                    float wave = (w1 + w2 * 0.8 + w3 * 0.5) / 2.3;
                    float caustic = pow(clamp(1.0 - abs(w1 - w2), 0.0, 1.0), 4.0);

                    float3 cDeep = float3(0.024, 0.165, 0.243);
                    float3 cMid = float3(0.008, 0.518, 0.780);
                    float3 cAqua = float3(0.133, 0.827, 0.933);
                    float3 cFoam = float3(0.812, 0.980, 0.996);

                    float t = smoothstep(-0.85, 0.85, wave + (0.5 - uv.y) * 0.55);
                    float3 col = mix(cDeep, cMid, smoothstep(0.0, 0.55, t));
                    col = mix(col, cAqua, smoothstep(0.42, 0.92, t));
                    col = mix(col, cFoam, caustic * 0.36 + smoothstep(0.85, 1.0, t) * 0.28);

                    float vign = 1.0 - 0.15 * dot(uv - 0.5, uv - 0.5) * 2.0;
                    col *= vign;
                    float grain = (hash(frag) - 0.5) * 0.012;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
            "bg_pastel_bloom.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(127.1, 311.7));
                    p += dot(p, p + 19.19);
                    return fract(p.x * p.y);
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    float3 base = float3(0.955, 0.960, 0.985);
                    float b1 = exp(-dot((uv - float2(0.16, 0.20)) * float2(1.05, 1.0), (uv - float2(0.16, 0.20)) * float2(1.05, 1.0)) * 3.0);
                    float b2 = exp(-dot((uv - float2(0.84, 0.22)) * float2(1.0, 1.05), (uv - float2(0.84, 0.22)) * float2(1.0, 1.05)) * 2.9);
                    float b3 = exp(-dot((uv - float2(0.24, 0.82)) * float2(1.0, 1.0), (uv - float2(0.24, 0.82)) * float2(1.0, 1.0)) * 2.8);
                    float b4 = exp(-dot((uv - float2(0.78, 0.80)) * float2(1.05, 1.0), (uv - float2(0.78, 0.80)) * float2(1.05, 1.0)) * 2.9);

                    float3 lav = float3(0.705, 0.620, 0.985);
                    float3 sky = float3(0.515, 0.815, 0.985);
                    float3 mint = float3(0.495, 0.905, 0.745);
                    float3 blush = float3(0.985, 0.640, 0.735);

                    float3 col = base;
                    col = mix(col, lav, b1 * 0.86);
                    col = mix(col, sky, b2 * 0.84);
                    col = mix(col, mint, b3 * 0.82);
                    col = mix(col, blush, b4 * 0.86);

                    float silk = sin((uv.x * 3.0 + uv.y * 1.8 + 0.35 * sin(uv.y * 4.5)) * 2.6);
                    col = mix(col, float3(1.0, 0.99, 0.98), smoothstep(0.40, 1.0, silk) * 0.22);

                    float grain = (hash(frag) - 0.5) * 0.010;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
            "bg_obsidian_prism.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(123.34, 456.21));
                    p += dot(p, p + 45.32);
                    return fract(p.x * p.y);
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    float3 col = mix(float3(0.032, 0.042, 0.068), float3(0.065, 0.082, 0.145), uv.x * 0.55 + uv.y * 0.45);
                    // Parallel sculpted iridescent prism ribbons (no blown-out crossing)
                    float d1 = (uv.x * 0.65 + uv.y * 0.76) - 0.38 + 0.10 * sin(uv.x * 4.2 + 0.4);
                    float d2 = (uv.x * 0.65 + uv.y * 0.76) - 0.72 + 0.09 * sin(uv.x * 3.8 - 1.1);
                    float d3 = (uv.x * 0.65 + uv.y * 0.76) - 1.05 + 0.08 * cos(uv.x * 4.5 + 0.8);

                    float r1 = exp(-d1 * d1 * 28.0);
                    float r2 = exp(-d2 * d2 * 20.0);
                    float r3 = exp(-d3 * d3 * 24.0);

                    col += float3(0.180, 0.460, 0.960) * r1 * 0.62;
                    col += float3(0.510, 0.240, 0.920) * r2 * 0.58;
                    col += float3(0.940, 0.530, 0.140) * r3 * 0.48;
                    // Delicate specular rim along each ribbon
                    col += float3(0.75, 0.90, 1.0) * exp(-d1 * d1 * 240.0) * 0.18;
                    col += float3(0.92, 0.76, 1.0) * exp(-d2 * d2 * 200.0) * 0.15;

                    // Soft filmic tone-map
                    col = col / (1.0 + col * 0.32);
                    float vign = 1.0 - 0.20 * dot(uv - 0.5, uv - 0.5) * 2.0;
                    col *= vign;
                    float grain = (hash(frag) - 0.5) * 0.014;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
            "bg_emerald_mist.jpg" to """
                uniform float2 iRes;
                float hash(float2 p) {
                    p = fract(p * float2(127.1, 311.7));
                    p += dot(p, p + 45.32);
                    return fract(p.x * p.y);
                }
                float noise(float2 p) {
                    float2 i = floor(p);
                    float2 f = fract(p);
                    float2 u = f * f * (3.0 - 2.0 * f);
                    return mix(
                        mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
                        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
                        u.y
                    );
                }
                half4 main(float2 frag) {
                    float2 uv = frag / iRes;
                    float n = noise(uv * float2(2.6, 2.0));
                    float y1 = 0.36 + 0.14 * sin(uv.x * 3.1 + 0.6 + n * 0.6);
                    float y2 = 0.68 + 0.12 * cos(uv.x * 2.8 - 0.9 + n * 0.5);
                    float3 cAbyss = float3(0.016, 0.115, 0.105);
                    float3 cPine = float3(0.025, 0.345, 0.265);
                    float3 cEmerald = float3(0.045, 0.640, 0.455);
                    float3 cJade = float3(0.280, 0.865, 0.665);
                    float3 cSage = float3(0.835, 0.960, 0.625);

                    float3 col = mix(cAbyss, cPine, smoothstep(0.0, 0.55, 1.0 - uv.y + uv.x * 0.25));
                    float m1 = smoothstep(y1 - 0.08, y1 + 0.08, uv.y);
                    col = mix(col, mix(cEmerald, cPine, smoothstep(y1, 1.0, uv.y)), m1 * 0.90);
                    float r1 = exp(-pow((uv.y - y1) * 16.0, 2.0));
                    col = mix(col, cJade, r1 * 0.52);

                    float m2 = smoothstep(y2 - 0.08, y2 + 0.08, uv.y);
                    col = mix(col, mix(cJade, cAbyss, smoothstep(y2, 1.05, uv.y)), m2 * 0.88);
                    float glow = exp(-dot(uv - float2(0.76, 0.20), uv - float2(0.76, 0.20)) * 4.5);
                    col = mix(col, cSage, glow * 0.44);

                    float vign = 1.0 - 0.18 * dot(uv - 0.5, uv - 0.5) * 2.0;
                    col *= vign;
                    float grain = (hash(frag) - 0.5) * 0.012;
                    col = clamp(col + grain, 0.0, 1.0);
                    return half4(col, 1.0);
                }
            """.trimIndent(),
        )

        shaders.forEach { (fileName, sksl) ->
            val effect = RuntimeEffect.makeForShader(sksl)
            val builder = RuntimeShaderBuilder(effect)
            builder.uniform("iRes", width.toFloat(), height.toFloat())
            builder.makeShader().use { shader ->
                Surface.makeRasterN32Premul(width, height).use { surf ->
                    Paint().apply { this.shader = shader }.use { paint ->
                        surf.canvas.drawRect(Rect.makeWH(width.toFloat(), height.toFloat()), paint)
                    }
                    val bytes = surf.makeImageSnapshot().use { img ->
                        img.encodeToData(EncodedImageFormat.JPEG, 88)!!.bytes
                    }
                    File(outDir, fileName).writeBytes(bytes)
                }
            }
        }
        assertEquals(6, outDir.listFiles { f -> f.name.endsWith(".jpg") }?.size)
    }

    @Test
    fun allBundledBackgroundPresetsLoadAndRenderWithEffects() {
        val basePng = makeSolidPng(400, 250, 0xFF1E293B.toInt())
        val curvedArrow = ScreenshotAnnotation.Arrow(
            startX = 0.2f,
            startY = 0.6f,
            endX = 0.8f,
            endY = 0.4f,
            colorArgb = 0xFFFF2D6F.toInt(),
            strokeRatio = 0.025f,
            controlX = 0.5f,
            controlY = 0.15f,
            id = 1L,
        )
        val imagePresets = listOf(
            AnnotationBackgroundPreset.AURORA_SILK,
            AnnotationBackgroundPreset.SUNSET_DUNES,
            AnnotationBackgroundPreset.OCEAN_GLASS,
            AnnotationBackgroundPreset.PASTEL_BLOOM,
            AnnotationBackgroundPreset.OBSIDIAN_PRISM,
            AnnotationBackgroundPreset.EMERALD_MIST,
        )
        val gradientPresets = listOf(
            AnnotationBackgroundPreset.GRADIENT_CORAL,
            AnnotationBackgroundPreset.GRADIENT_OCEAN,
            AnnotationBackgroundPreset.GRADIENT_MIDNIGHT,
            AnnotationBackgroundPreset.GRADIENT_PAPER,
        )
        imagePresets.forEach { preset ->
            val raw = ScreenshotAnnotationRenderer.loadPresetBackgroundBytes(preset)
            assertTrue(raw != null && raw.isNotEmpty(), "Missing bundled background resource for $preset")
        }
        (imagePresets + gradientPresets).forEach { preset ->
            val spec = AnnotationBackgroundSpec(
                preset = preset,
                padding = 0.5f,
                cornerRadius = 0.4f,
                shadow = 0.65f,
                blur = 0.2f,
                inset = 0.35f,
            )
            val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, listOf(curvedArrow), spec)
            assertTrue(outPng.isNotEmpty())
            assertFalse(basePng.contentEquals(outPng))
            Image.makeFromEncoded(outPng).use { img ->
                assertTrue(img.width > 400, "Expected expanded width for $preset, got ${img.width}")
                assertTrue(img.height > 250, "Expected expanded height for $preset, got ${img.height}")
            }
        }
    }

    @Test
    fun rendersBackgroundToolEditorPreview() {
        val outPath = System.getenv("NOTEELUS_BG_TOOL_PREVIEW_OUT")
            ?: System.getProperty("noteelus.bgToolPreviewOut")
        if (outPath.isNullOrBlank()) return

        // Create a crisp mini app card screenshot
        val cardPng = Surface.makeRasterN32Premul(640, 400).use { surf ->
            val c = surf.canvas
            c.clear(0xFFFFFFFF.toInt())
            Paint().apply { color = 0xFFF1F5F9.toInt() }.use {
                c.drawRect(Rect.makeWH(640f, 44f), it)
            }
            listOf(0xFFFF5F57.toInt(), 0xFFFEBC2E.toInt(), 0xFF28C840.toInt()).forEachIndexed { idx, col ->
                Paint().apply { isAntiAlias = true; color = col }.use {
                    c.drawCircle(24f + idx * 18f, 22f, 5.5f, it)
                }
            }
            Paint().apply { isAntiAlias = true; color = 0xFFE2E8F0.toInt() }.use {
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 70f, 180f, 20f, 6f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 108f, 584f, 12f, 4f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 130f, 480f, 12f, 4f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 170f, 280f, 190f, 10f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(328f, 170f, 284f, 190f, 10f), it)
            }
            Paint().apply { isAntiAlias = true; color = 0xFF0A84FF.toInt() }.use {
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(52f, 200f, 120f, 28f, 7f), it)
            }
            surf.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        }
        val darkCardPng = Surface.makeRasterN32Premul(640, 400).use { surf ->
            val c = surf.canvas
            c.clear(0xFF1E222A.toInt())
            Paint().apply { color = 0xFF282D37.toInt() }.use {
                c.drawRect(Rect.makeWH(640f, 44f), it)
            }
            listOf(0xFFFF5F57.toInt(), 0xFFFEBC2E.toInt(), 0xFF28C840.toInt()).forEachIndexed { idx, col ->
                Paint().apply { isAntiAlias = true; color = col }.use {
                    c.drawCircle(24f + idx * 18f, 22f, 5.5f, it)
                }
            }
            Paint().apply { isAntiAlias = true; color = 0xFF333946.toInt() }.use {
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 70f, 180f, 20f, 6f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 108f, 584f, 12f, 4f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 130f, 480f, 12f, 4f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(28f, 170f, 280f, 190f, 10f), it)
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(328f, 170f, 284f, 190f, 10f), it)
            }
            Paint().apply { isAntiAlias = true; color = 0xFFFF2D6F.toInt() }.use {
                c.drawRRect(org.jetbrains.skia.RRect.makeXYWH(52f, 200f, 120f, 28f, 7f), it)
            }
            surf.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        }
        val arrow = ScreenshotAnnotation.Arrow(
            startX = 0.72f,
            startY = 0.25f,
            endX = 0.30f,
            endY = 0.56f,
            colorArgb = 0xFFFF2D6F.toInt(),
            strokeRatio = 0.022f,
            controlX = 0.45f,
            controlY = 0.22f,
            id = 1L,
        )

        val scene = ImageComposeScene(width = 1800, height = 2040, density = Density(2f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color(0xFF888D96))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NoteeTheme(
                    themeMode = ThemeMode.Dark,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    AnnotationBackgroundEditorPreview(
                        cardPngBytes = darkCardPng,
                        annotations = listOf(arrow),
                        spec = AnnotationBackgroundSpec(
                            preset = AnnotationBackgroundPreset.AURORA_SILK,
                            padding = 0.48f,
                            cornerRadius = 0.42f,
                            shadow = 0.72f,
                            blur = 0.0f,
                            inset = 0.35f,
                        ),
                        modifier = Modifier.fillMaxWidth().height(475.dp),
                    )
                }
                NoteeTheme(
                    themeMode = ThemeMode.Light,
                    darkBackground = DarkBackground.Ink,
                    accent = AccentColor.Coral,
                ) {
                    AnnotationBackgroundEditorPreview(
                        cardPngBytes = cardPng,
                        annotations = listOf(arrow),
                        spec = AnnotationBackgroundSpec(
                            preset = AnnotationBackgroundPreset.SUNSET_DUNES,
                            padding = 0.48f,
                            cornerRadius = 0.42f,
                            shadow = 0.65f,
                            blur = 0.0f,
                            inset = 0.35f,
                        ),
                        modifier = Modifier.fillMaxWidth().height(475.dp),
                    )
                }
            }
        }
        // Let async thumbnail produceState settle
        repeat(15) {
            scene.render()
            Thread.sleep(25)
        }
        val rendered = scene.render()
        val pngBytes = rendered.encodeToData(EncodedImageFormat.PNG)!!.bytes
        scene.close()
        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(pngBytes)
        assertTrue(outFile.exists() && outFile.length() > 0)
    }

    @Test
    fun rendersTallScrollCaptureExceeding16000PxWithoutTruncation() {
        val width = 16
        val height = 18_500
        val basePng = makeSolidPng(width, height, 0xFF1E222A.toInt())
        val annotations = listOf(
            ScreenshotAnnotation.Highlight(
                left = 0.0f,
                top = 0.94f,
                right = 1.0f,
                bottom = 0.98f,
                colorArgb = 0xFFFFD60A.toInt(),
            ),
        )

        val outPng = ScreenshotAnnotationRenderer.renderToPng(basePng, annotations)
        Image.makeFromEncoded(outPng).use { decoded ->
            assertEquals(width, decoded.width)
            assertEquals(height, decoded.height, "Tall scroll render must preserve full >16,000px height")
            org.jetbrains.skia.Bitmap.makeFromImage(decoded).use { bmp ->
                val nearBottom = bmp.getColor(8, (height * 0.96).toInt())
                val untouchedTop = bmp.getColor(8, 20)
                assertFalse(nearBottom == untouchedTop, "Expected bottom highlight beyond 16,000px to render")
            }
        }
    }

    @Test
    fun canvasTapDeselectsActiveAnnotationWhenClickingElsewhere() {
        val arrow1 = ScreenshotAnnotation.Arrow(0.1f, 0.2f, 0.4f, 0.2f, 0xFFE53935.toInt(), id = 1L)
        val arrow2 = ScreenshotAnnotation.Arrow(0.1f, 0.6f, 0.4f, 0.6f, 0xFF0A84FF.toInt(), id = 2L)
        val hitArrow1 = ActiveAnnotationDrag(1L, AnnotationDragMode.MOVE, Offset.Zero, arrow1)
        val hitArrow1Handle = ActiveAnnotationDrag(1L, AnnotationDragMode.ARROW_END, Offset.Zero, arrow1)
        val hitArrow2 = ActiveAnnotationDrag(2L, AnnotationDragMode.MOVE, Offset.Zero, arrow2)

        // Drawing tools keep current item only if user tapped that same item or its handle; clicking elsewhere deselects
        for (tool in listOf(AnnotationTool.ARROW, AnnotationTool.RECTANGLE, AnnotationTool.HIGHLIGHT, AnnotationTool.BLUR)) {
            assertEquals(null, resolveSelectionAfterCanvasTap(tool, selectedId = 1L, hit = null))
            assertEquals(null, resolveSelectionAfterCanvasTap(tool, selectedId = 1L, hit = hitArrow2))
            assertEquals(1L, resolveSelectionAfterCanvasTap(tool, selectedId = 1L, hit = hitArrow1))
            assertEquals(1L, resolveSelectionAfterCanvasTap(tool, selectedId = 1L, hit = hitArrow1Handle))
        }

        // SELECT tool selects whatever is hit and clears on empty space
        assertEquals(2L, resolveSelectionAfterCanvasTap(AnnotationTool.SELECT, selectedId = 1L, hit = hitArrow2))
        assertEquals(1L, resolveSelectionAfterCanvasTap(AnnotationTool.SELECT, selectedId = null, hit = hitArrow1))
        assertEquals(null, resolveSelectionAfterCanvasTap(AnnotationTool.SELECT, selectedId = 1L, hit = null))

        // FREEHAND, TEXT, and STEP_BADGE always clear prior selection
        assertEquals(null, resolveSelectionAfterCanvasTap(AnnotationTool.FREEHAND, selectedId = 1L, hit = hitArrow1))
        assertEquals(null, resolveSelectionAfterCanvasTap(AnnotationTool.TEXT, selectedId = 1L, hit = hitArrow1))
        assertEquals(null, resolveSelectionAfterCanvasTap(AnnotationTool.STEP_BADGE, selectedId = 1L, hit = hitArrow1))
    }
}
