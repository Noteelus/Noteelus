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
import com.melanoxy.noteelus.data.capture.AnnotationStrokeSize
import com.melanoxy.noteelus.data.capture.AnnotationTool
import com.melanoxy.noteelus.data.capture.FreehandPoint
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotation
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.capture.ActiveAnnotationDrag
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
}
