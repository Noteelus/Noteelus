package com.melanoxy.noteelus.whiteboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.whiteboard.BoardAnchorSide
import com.melanoxy.noteelus.data.whiteboard.BoardArrowHead
import com.melanoxy.noteelus.data.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.data.whiteboard.BoardCamera
import com.melanoxy.noteelus.data.whiteboard.BoardColor
import com.melanoxy.noteelus.data.whiteboard.BoardConnectorBinding
import com.melanoxy.noteelus.data.whiteboard.BoardConnectorRouting
import com.melanoxy.noteelus.data.whiteboard.BoardElement
import com.melanoxy.noteelus.data.whiteboard.BoardFillStyle
import com.melanoxy.noteelus.data.whiteboard.BoardFontStyle
import com.melanoxy.noteelus.data.whiteboard.BoardPoint
import com.melanoxy.noteelus.data.whiteboard.BoardShapeKind
import com.melanoxy.noteelus.data.whiteboard.BoardStrokeStyle
import com.melanoxy.noteelus.data.whiteboard.BoardStrokeWidth
import com.melanoxy.noteelus.data.whiteboard.BoardTextSize
import com.melanoxy.noteelus.data.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardActions
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardPreview
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardSettingsUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.NoteeWhiteboardUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard.rememberWhiteboardRenderAssets
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardEditor
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardEditorState
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardTool
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPeekNote
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPickableNote
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardSidePeekPanel
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class WhiteboardUiAndPreviewCaptureTest {

    private companion object {
        const val SAMPLE_IMAGE_NAME = "a1b2c3d4-0000-4000-8000-000000000001.png"
        const val SAMPLE_NOTE_UUID = "9f8e7d6c-1111-4222-8333-444455556666"
    }

    private fun sampleDocument(): WhiteboardDocument = WhiteboardDocument(
        backdrop = BoardBackdrop.DOTS,
        elements = listOf(
            BoardElement.Frame(
                id = "el_frame",
                zIndex = 0,
                x = 40f,
                y = 40f,
                width = 860f,
                height = 510f,
                title = "Noteelus Sync Architecture",
                tintColor = BoardColor.BLUE,
            ),
            BoardElement.Shape(
                id = "el_vault",
                frameId = "el_frame",
                zIndex = 1,
                kind = BoardShapeKind.ROUNDED_RECT,
                x = 80f,
                y = 110f,
                width = 210f,
                height = 96f,
                strokeColor = BoardColor.BLUE,
                fillColor = BoardColor.BLUE,
                fillStyle = BoardFillStyle.TINT,
                text = "Local Vault & Room DB",
                textSize = BoardTextSize.M,
            ),
            BoardElement.Shape(
                id = "el_gate",
                frameId = "el_frame",
                zIndex = 2,
                kind = BoardShapeKind.DIAMOND,
                x = 370f,
                y = 104f,
                width = 160f,
                height = 108f,
                strokeColor = BoardColor.ACCENT,
                fillColor = BoardColor.ACCENT,
                fillStyle = BoardFillStyle.TINT,
                text = "Sealed?",
                textSize = BoardTextSize.M,
            ),
            BoardElement.Shape(
                id = "el_drive",
                frameId = "el_frame",
                zIndex = 3,
                kind = BoardShapeKind.PILL,
                x = 620f,
                y = 118f,
                width = 230f,
                height = 80f,
                strokeColor = BoardColor.GREEN,
                fillColor = BoardColor.GREEN,
                fillStyle = BoardFillStyle.TINT,
                text = "Drive & LAN Sync",
                textSize = BoardTextSize.M,
            ),
            BoardElement.Connector(
                id = "el_conn_1",
                frameId = "el_frame",
                zIndex = 4,
                routing = BoardConnectorRouting.STRAIGHT,
                start = BoardPoint(290f, 158f),
                end = BoardPoint(370f, 158f),
                startBinding = BoardConnectorBinding("el_vault", BoardAnchorSide.RIGHT, 0.5f),
                endBinding = BoardConnectorBinding("el_gate", BoardAnchorSide.LEFT, 0.5f),
                endHead = BoardArrowHead.FILLED,
                strokeColor = BoardColor.DEFAULT,
                label = "pack",
            ),
            BoardElement.Connector(
                id = "el_conn_2",
                frameId = "el_frame",
                zIndex = 5,
                routing = BoardConnectorRouting.ELBOW,
                start = BoardPoint(530f, 158f),
                end = BoardPoint(620f, 158f),
                startBinding = BoardConnectorBinding("el_gate", BoardAnchorSide.RIGHT, 0.5f),
                endBinding = BoardConnectorBinding("el_drive", BoardAnchorSide.LEFT, 0.5f),
                endHead = BoardArrowHead.OPEN,
                strokeColor = BoardColor.ACCENT,
                strokeStyle = BoardStrokeStyle.DASHED,
                label = "AES-GCM",
            ),
            BoardElement.TextBlock(
                id = "el_heading",
                frameId = "el_frame",
                zIndex = 6,
                x = 80f,
                y = 242f,
                width = 410f,
                height = 42f,
                text = "Zero-migration .noteeboard",
                color = BoardColor.DEFAULT,
                textSize = BoardTextSize.L,
                fontStyle = BoardFontStyle.MONO,
                bold = true,
            ),
            BoardElement.StickyNote(
                id = "el_sticky",
                frameId = "el_frame",
                zIndex = 7,
                x = 80f,
                y = 316f,
                width = 220f,
                height = 175f,
                text = "Every edit writes an immutable snapshot + keeps Undo clean.",
                color = BoardColor.GOLD,
            ),
            BoardElement.NoteCard(
                id = "el_card",
                frameId = "el_frame",
                zIndex = 8,
                x = 340f,
                y = 316f,
                width = 270f,
                height = 156f,
                noteUuid = SAMPLE_NOTE_UUID,
                cachedTitle = "Release Roadmap Q4",
                cachedExcerpt = "Sync stability · Offline canvas engine · PDF export fidelity",
            ),
            BoardElement.ImageElement(
                id = "el_img",
                frameId = "el_frame",
                zIndex = 9,
                x = 640f,
                y = 300f,
                width = 220f,
                height = 172f,
                storedName = SAMPLE_IMAGE_NAME,
                caption = "Latency telemetry",
            ),
            BoardElement.Freehand(
                id = "el_hi",
                frameId = "el_frame",
                zIndex = 10,
                isHighlighter = true,
                strokeColor = BoardColor.GOLD,
                strokeWidth = BoardStrokeWidth.THICK,
                points = listOf(
                    BoardPoint(80f, 276f),
                    BoardPoint(210f, 275f),
                    BoardPoint(365f, 276f),
                ),
            ),
            BoardElement.Freehand(
                id = "el_pen",
                frameId = "el_frame",
                zIndex = 11,
                isHighlighter = false,
                strokeColor = BoardColor.CORAL,
                strokeWidth = BoardStrokeWidth.MEDIUM,
                points = listOf(
                    BoardPoint(410f, 232f),
                    BoardPoint(435f, 250f),
                    BoardPoint(450f, 278f),
                ),
            ),
        ),
    )

    private fun synthesizeSampleImage(): ImageBitmap {
        val surface = Surface.makeRasterN32Premul(320, 220)
        val c: SkiaCanvas = surface.canvas
        c.clear(0xFFF6F5F0.toInt())
        c.drawRRect(RRect.makeXYWH(14f, 14f, 292f, 192f, 14f), Paint().apply { color = 0xFFFFFFFF.toInt() })
        val barColors = intArrayOf(0xFFE07A5F.toInt(), 0xFF3D7EA6.toInt(), 0xFF4F9D69.toInt(), 0xFF81689D.toInt())
        val heights = floatArrayOf(74f, 118f, 92f, 144f)
        for (i in 0..3) {
            val left = 42f + i * 64f
            val h = heights[i]
            c.drawRRect(
                RRect.makeXYWH(left, 178f - h, 40f, h, 8f),
                Paint().apply { color = barColors[i] },
            )
        }
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }

    private fun sampleNoteCards(): Map<String, WhiteboardNoteCardDisplay> = mapOf(
        SAMPLE_NOTE_UUID to WhiteboardNoteCardDisplay(
            noteUuid = SAMPLE_NOTE_UUID,
            noteId = 42L,
            title = "Release Roadmap Q4",
            excerpt = "Sync stability · Offline canvas engine · Desktop, Android & iOS polish",
            iconRaw = NoteIcon.Rocket.wireValue,
            containerColor = ContainerColor.Violet,
        )
    )

    private fun samplePickableNotes(): List<WhiteboardPickableNote> = listOf(
        WhiteboardPickableNote(
            noteId = 42L,
            noteUuid = SAMPLE_NOTE_UUID,
            title = "Release Roadmap Q4",
            excerpt = "Sync stability · Offline canvas engine",
            whereLabel = "Product / Q4",
            iconRaw = NoteIcon.Rocket.wireValue,
            containerColor = ContainerColor.Violet,
            isLocked = false,
            isStandaloneBoard = false,
        ),
    )

    private fun samplePeekNote(): WhiteboardPeekNote = WhiteboardPeekNote(
        noteId = 42L,
        noteUuid = SAMPLE_NOTE_UUID,
        title = "Release Roadmap Q4",
        content = """
            # Release Roadmap Q4
            
            - Offline-first infinite whiteboard canvas across Desktop, Android & iOS
            - Zero-migration `.noteeboard` JSON storage with Drive sync & AES-GCM encryption
            - Deep search indexing + element highlight on jump
            - Local MCP tools for automated diagramming
        """.trimIndent(),
        iconRaw = NoteIcon.Rocket.wireValue,
        containerColor = ContainerColor.Violet,
        isLocked = false,
        isReadOnly = false,
    )

    private fun repoRootDir(): File =
        generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "composeApp").isDirectory && File(it, "settings.gradle.kts").isFile }
            ?: File(System.getProperty("user.dir")).canonicalFile

    private fun renderPngBytes(
        widthPx: Int,
        heightPx: Int,
        density: Float = 1f,
        themeMode: ThemeMode,
        content: @Composable () -> Unit,
    ): ByteArray {
        val scene = ImageComposeScene(width = widthPx, height = heightPx, density = Density(density)) {
            NoteeTheme(
                themeMode = themeMode,
                darkBackground = DarkBackground.Graphite,
                accent = AccentColor.Coral,
            ) {
                content()
            }
        }
        return try {
            // Multiple frames settle LaunchedEffect / onSizeChanged / remembered VectorPainters
            scene.render(0L)
            scene.render(32_000_000L)
            val img = scene.render(64_000_000L)
            val bytes = img.encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)
            assertTrue(bytes.size > 1000, "Rendered PNG unexpectedly tiny (${bytes.size} bytes)")
            bytes
        } finally {
            scene.close()
        }
    }

    @Test
    fun rendersLightDarkSidePeekInlineMobileAndExportCleanly() {
        val sampleDoc = sampleDocument()
        val sampleImg = synthesizeSampleImage()
        val images = mapOf(SAMPLE_IMAGE_NAME to sampleImg)
        val cards = sampleNoteCards()
        val pickables = samplePickableNotes()
        val captureEnabled = System.getenv("NOTEELUS_CAPTURE_WHITEBOARD") == "1"
        val outDir = File(repoRootDir(), "docs/design/whiteboard")
        if (captureEnabled) outDir.mkdirs()

        fun writeIfCapture(fileName: String, bytes: ByteArray) {
            if (captureEnabled) {
                File(outDir, fileName).writeBytes(bytes)
            }
        }

        // 1. Standalone Desktop Zen Editor (Light & Dark)
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val bytes = renderPngBytes(1440, 900, density = 1f, themeMode = mode) {
                val state = remember {
                    WhiteboardEditorState(
                        sampleDoc.copy(camera = BoardCamera(panX = 335f, panY = 175f, zoom = 1.0f))
                    ).apply {
                        selectedIds = setOf("el_gate")
                        minimapOpen = true
                    }
                }
                val assets = rememberWhiteboardRenderAssets(images, cards)
                WhiteboardEditor(
                    state = state,
                    title = "Sync Architecture",
                    pickableNotes = pickables,
                    assets = assets,
                    onTitleChange = {},
                    forceShowChrome = true,
                )
            }
            val suffix = if (mode == ThemeMode.Dark) "dark" else "light"
            writeIfCapture("whiteboard-desktop-$suffix.png", bytes)
        }

        // 2. Standalone Desktop Editor with Open Side Peek Panel (Light & Dark)
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val bytes = renderPngBytes(1440, 900, density = 1f, themeMode = mode) {
                val state = remember {
                    WhiteboardEditorState(
                        sampleDoc.copy(camera = BoardCamera(panX = 240f, panY = 175f, zoom = 0.88f))
                    ).apply {
                        selectedIds = setOf("el_card")
                    }
                }
                val assets = rememberWhiteboardRenderAssets(images, cards)
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        WhiteboardEditor(
                            state = state,
                            title = "Sync Architecture",
                            pickableNotes = pickables,
                            assets = assets,
                            onTitleChange = {},
                            hasSidePeek = true,
                            isSidePeekOpen = true,
                            onToggleSidePeek = {},
                            forceShowChrome = true,
                        )
                    }
                    WhiteboardSidePeekPanel(
                        note = samplePeekNote(),
                        onSaveContent = { _, _ -> },
                        onOpenFullNote = {},
                        onClose = {},
                    )
                }
            }
            val suffix = if (mode == ThemeMode.Dark) "dark" else "light"
            writeIfCapture("whiteboard-side-peek-$suffix.png", bytes)
        }

        // 3. Inline Markdown Note Preview (Light & Dark) + Export Mode Verification
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val bytes = renderPngBytes(1280, 860, density = 1f, themeMode = mode) {
                val colors = Notee.colors
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.windowBg)
                        .padding(32.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.cardBg)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = "Q4 Sync Architecture Specification",
                        fontFamily = NoteeFontFamily(),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                    )
                    Text(
                        text = "Inline whiteboards stay self-contained inside the note and sync across Drive, encrypted containers, and ZIP backups automatically.",
                        fontFamily = NoteeFontFamily(),
                        fontSize = 15.sp,
                        color = colors.textMuted,
                    )
                    NoteeWhiteboardPreview(
                        uiState = NoteeWhiteboardUiState(
                            itemKey = "preview-1",
                            isStandalone = false,
                            title = "Sync Flow Diagram",
                            storedFileName = "11111111-1111-1111-1111-111111111111.noteeboard",
                            linkedNoteUuid = null,
                            heightDp = 440,
                            widthFraction = 0.92f,
                            document = sampleDoc,
                            imagesByStoredName = images,
                            noteCardsByUuid = cards,
                            pickableNotes = pickables,
                            settings = NoteeWhiteboardSettingsUiState(
                                title = "Sync Flow Diagram",
                                heightDp = 440,
                                widthFraction = 0.92f,
                                align = null,
                                isLinkedBoard = false,
                                canPromoteToStandalone = true,
                                onTitle = {},
                                onHeight = {},
                                onWidth = {},
                                onAlign = {},
                            ),
                            actions = NoteeWhiteboardActions(
                                onSaveDocument = {},
                                onStoreImage = { _, _ -> null },
                            ),
                        ),
                        alwaysShowHoverControls = true,
                    )
                }
            }
            val suffix = if (mode == ThemeMode.Dark) "dark" else "light"
            writeIfCapture("whiteboard-inline-note-$suffix.png", bytes)
        }

        // Verify PDF export mode (LocalDrawsPdf provides true) renders cleanly without chrome errors
        renderPngBytes(900, 520, density = 1f, themeMode = ThemeMode.Light) {
            CompositionLocalProvider(LocalDrawsPdf provides true) {
                NoteeWhiteboardPreview(
                    uiState = NoteeWhiteboardUiState(
                        itemKey = "pdf-export-1",
                        isStandalone = true,
                        title = "Exported Whiteboard",
                        storedFileName = "11111111-1111-1111-1111-111111111111.noteeboard",
                        linkedNoteUuid = null,
                        heightDp = 460,
                        document = sampleDoc,
                        imagesByStoredName = images,
                        noteCardsByUuid = cards,
                    ),
                )
            }
        }

        // 4. Mobile / Narrow (< 640dp) Compact Bottom Dock Layout (Light & Dark)
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val bytes = renderPngBytes(360, 780, density = 1f, themeMode = mode) {
                val state = remember { WhiteboardEditorState(sampleDoc) }
                val assets = rememberWhiteboardRenderAssets(images, cards)
                WhiteboardEditor(
                    state = state,
                    title = "Mobile Board",
                    pickableNotes = pickables,
                    assets = assets,
                    onTitleChange = {},
                    forceShowChrome = true,
                )
            }
            val suffix = if (mode == ThemeMode.Dark) "dark" else "light"
            writeIfCapture("whiteboard-mobile-$suffix.png", bytes)
        }
    }

    @Test
    fun rendersAllStrokeWidthsDistinctly() {
        val widths = BoardStrokeWidth.entries
        val elements = buildList {
            widths.forEachIndexed { idx, w ->
                val y = 60f + idx * 145f
                add(
                    BoardElement.Shape(
                        id = "shape_$idx",
                        zIndex = idx * 4,
                        kind = BoardShapeKind.ROUNDED_RECT,
                        x = 80f,
                        y = y,
                        width = 200f,
                        height = 100f,
                        strokeColor = BoardColor.BLUE,
                        fillColor = BoardColor.BLUE,
                        fillStyle = BoardFillStyle.TINT,
                        strokeWidth = w,
                        text = w.name,
                    )
                )
                add(
                    BoardElement.Connector(
                        id = "conn_$idx",
                        zIndex = idx * 4 + 1,
                        start = BoardPoint(320f, y + 50f),
                        end = BoardPoint(520f, y + 50f),
                        endHead = BoardArrowHead.FILLED,
                        strokeColor = BoardColor.DEFAULT,
                        strokeWidth = w,
                    )
                )
                add(
                    BoardElement.Freehand(
                        id = "pen_$idx",
                        zIndex = idx * 4 + 2,
                        isHighlighter = false,
                        strokeColor = BoardColor.CORAL,
                        strokeWidth = w,
                        points = listOf(
                            BoardPoint(560f, y + 75f),
                            BoardPoint(620f, y + 25f),
                            BoardPoint(690f, y + 75f),
                            BoardPoint(760f, y + 25f),
                        ),
                    )
                )
                add(
                    BoardElement.Freehand(
                        id = "hi_$idx",
                        zIndex = idx * 4 + 3,
                        isHighlighter = true,
                        strokeColor = BoardColor.GOLD,
                        strokeWidth = w,
                        points = listOf(
                            BoardPoint(810f, y + 50f),
                            BoardPoint(1040f, y + 50f),
                        ),
                    )
                )
            }
        }
        val doc = WhiteboardDocument(
            backdrop = BoardBackdrop.DOTS,
            camera = BoardCamera(panX = 280f, panY = 90f, zoom = 1f),
            elements = elements,
        )
        val bytes = renderPngBytes(1440, 700, density = 2f, themeMode = ThemeMode.Light) {
            val state = remember {
                WhiteboardEditorState(doc).apply {
                    selectedIds = setOf("shape_0")
                }
            }
            val assets = rememberWhiteboardRenderAssets(emptyMap(), emptyMap())
            WhiteboardEditor(
                state = state,
                title = "Thicknesses",
                pickableNotes = emptyList(),
                assets = assets,
                forceShowChrome = true,
            )
        }
        System.getenv("NOTEELUS_CAPTURE_THICKNESS_PATH")?.takeIf { it.isNotBlank() }?.let { path ->
            File(path).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun handToolPinchZoomDoesNotJumpWhenOneFingerLiftsFirst() {
        val state = WhiteboardEditorState(
            WhiteboardDocument(
                backdrop = BoardBackdrop.DOTS,
                camera = BoardCamera(panX = 120f, panY = 200f, zoom = 1f),
                elements = emptyList(),
            )
        ).apply {
            selectTool(WhiteboardTool.HAND)
        }

        val scene = ImageComposeScene(width = 390, height = 844, density = Density(1f)) {
            NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                WhiteboardEditor(
                    state = state,
                    title = "Tableau blanc",
                    pickableNotes = emptyList(),
                    assets = rememberWhiteboardRenderAssets(emptyMap(), emptyMap()),
                    forceShowChrome = true,
                )
            }
        }
        try {
            scene.render(0L)
            val p1 = PointerId(1L)
            val p2 = PointerId(2L)

            // 1. Finger 1 presses at (100, 400)
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                pointers = listOf(ComposeScenePointer(p1, Offset(100f, 400f), pressed = true, type = PointerType.Touch)),
                timeMillis = 16L,
            )
            scene.render(16_000_000L)

            // 2. Finger 2 presses at (260, 400)
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                pointers = listOf(
                    ComposeScenePointer(p1, Offset(100f, 400f), pressed = true, type = PointerType.Touch),
                    ComposeScenePointer(p2, Offset(260f, 400f), pressed = true, type = PointerType.Touch),
                ),
                timeMillis = 32L,
            )
            scene.render(32_000_000L)

            // 3. Pinch out cleanly: p1 moves to (60, 400), p2 moves to (340, 320)
            scene.sendPointerEvent(
                eventType = PointerEventType.Move,
                pointers = listOf(
                    ComposeScenePointer(p1, Offset(60f, 400f), pressed = true, type = PointerType.Touch),
                    ComposeScenePointer(p2, Offset(340f, 320f), pressed = true, type = PointerType.Touch),
                ),
                timeMillis = 48L,
            )
            scene.render(48_000_000L)

            val camRightAfterPinch = state.document.camera
            assertTrue(camRightAfterPinch.zoom > 1.3f, "Pinch zoom must increase zoom, got ${camRightAfterPinch.zoom}")

            // 4. Lift finger 1 while finger 2 stays down at (340, 320) — must NOT jump!
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                pointers = listOf(
                    ComposeScenePointer(p1, Offset(60f, 400f), pressed = false, type = PointerType.Touch),
                    ComposeScenePointer(p2, Offset(340f, 320f), pressed = true, type = PointerType.Touch),
                ),
                timeMillis = 64L,
            )
            scene.render(64_000_000L)

            val camAfterFirstLift = state.document.camera
            assertTrue(
                kotlin.math.abs(camAfterFirstLift.panX - camRightAfterPinch.panX) < 0.01f &&
                    kotlin.math.abs(camAfterFirstLift.panY - camRightAfterPinch.panY) < 0.01f,
                "Camera jumped on first-finger release: before=$camRightAfterPinch after=$camAfterFirstLift",
            )

            // 5. Lift finger 2 — must remain exact
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                pointers = listOf(
                    ComposeScenePointer(p2, Offset(340f, 320f), pressed = false, type = PointerType.Touch),
                ),
                timeMillis = 80L,
            )
            scene.render(80_000_000L)

            assertTrue(
                kotlin.math.abs(state.document.camera.panX - camRightAfterPinch.panX) < 0.01f &&
                    kotlin.math.abs(state.document.camera.panY - camRightAfterPinch.panY) < 0.01f,
                "Camera jumped on final release: before=$camRightAfterPinch after=${state.document.camera}",
            )
        } finally {
            scene.close()
        }
    }
}
