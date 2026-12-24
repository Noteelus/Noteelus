package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowHeightExtra
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowPadding
import com.melanoxy.noteelus.core.designsystem.window.CaptureWindowShadowWidthExtra
import com.melanoxy.noteelus.core.designsystem.window.captureWindowShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundPreset
import com.melanoxy.noteelus.feature.capture.data.AnnotationBackgroundSpec
import com.melanoxy.noteelus.feature.capture.data.AnnotationStrokeSize
import com.melanoxy.noteelus.feature.capture.data.AnnotationTool
import com.melanoxy.noteelus.feature.capture.data.FreehandPoint
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotation
import com.melanoxy.noteelus.feature.capture.data.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.feature.capture.data.computeAnnotationBackgroundLayout
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.platform.DesktopImageTextLayoutReader
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.ImageTextLine
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.core.filekit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorSource
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.theme.LocalCustomColorPalette
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.argbToHex
import com.melanoxy.noteelus.core.designsystem.theme.argbToHsv
import com.melanoxy.noteelus.core.designsystem.theme.hexToArgb
import com.melanoxy.noteelus.core.designsystem.theme.hsvToArgb
import com.melanoxy.noteelus.core.designsystem.theme.swatchBorderColor
import com.melanoxy.noteelus.core.designsystem.theme.swatchRingColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class WorldBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
}

private const val MAX_ANNOTATION_UNDO_HISTORY = 60
private val SelectionBlue = Color(0xFF0A84FF)
private val SelectionHaloBlue = Color(0xFF4DA3FF)

@Composable
internal fun DesktopAnnotationEditorWindow(
    artifact: CapturedArtifact?,
    hiddenForSubCapture: Boolean = false,
    pendingOverlayImage: CapturedArtifact.Image? = null,
    onConsumePendingOverlay: () -> Unit = {},
    onRequestAddScreenshot: () -> Unit = {},
    appearance: UserPreferencesEntity,
    mediaEditorEngine: MediaEditorEngine,
    videoPlayer: VideoPlayer?,
    storage: FileStorageManager,
    vaultState: StateFlow<VaultState>?,
    onSaveImageToFile: suspend (artifact: CapturedArtifact.Image, parentWindow: java.awt.Window?) -> Boolean = { _, _ -> false },
    onApplyImage: (ByteArray, width: Int, height: Int) -> Unit,
    onApplyVideo: (newPath: String) -> Unit,
    onConfigureWindow: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (artifact == null) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(860.dp, 620.dp),
    )

    if (artifact is CapturedArtifact.Video) {
        val videoWindowState = rememberWindowState(
            position = WindowPosition(Alignment.Center),
            size = DpSize(940.dp, 700.dp),
        )
        Window(
            onCloseRequest = onDismiss,
            visible = true,
            title = "Éditer la vidéo",
            state = videoWindowState,
            alwaysOnTop = true,
        ) {
            LaunchedEffect(window) {
                onConfigureWindow("Éditer la vidéo")
                window.toFront()
                window.requestFocus()
                kotlinx.coroutines.delay(50L)
                onConfigureWindow("Éditer la vidéo")
            }
            NoteeTheme(
                themeMode = appearance.themeMode,
                darkBackground = appearance.darkBackground,
                accent = appearance.accentColor,
            ) {
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(
                        screenWidthInDp = 940.dp,
                        screenHeightInDp = 700.dp,
                        platformSettings = FileKitPlatformSettings(this.window),
                    )
                ) {
                    val legend = remember(artifact) { MutableStateFlow("") }
                    MediaEditorDialog(
                        source = MediaEditorSource.ExistingVideo(artifact.localPath, artifact.fileName),
                        engine = mediaEditorEngine,
                        videoPlayer = videoPlayer,
                        storage = storage,
                        legend = legend,
                        vaultState = vaultState,
                        onBack = null,
                        onClose = onDismiss,
                        onConfirmVideo = { exportedPath, _ ->
                            if (!exportedPath.isNullOrBlank()) onApplyVideo(exportedPath)
                            onDismiss()
                        },
                    )
                }
            }
        }
        return
    }

    val imageArtifact = artifact as CapturedArtifact.Image
    var currentPng by remember(imageArtifact) { mutableStateOf(imageArtifact.pngBytes) }
    val annotations = remember(imageArtifact) { mutableStateListOf<ScreenshotAnnotation>() }
    val undoHistory = remember(imageArtifact) { mutableStateListOf<List<ScreenshotAnnotation>>() }
    val redoHistory = remember(imageArtifact) { mutableStateListOf<List<ScreenshotAnnotation>>() }
    val overlayBitmaps = remember(imageArtifact) { mutableStateMapOf<Long, ImageBitmap>() }
    val textLabelBounds = remember(imageArtifact) { mutableStateMapOf<Long, androidx.compose.ui.geometry.Rect>() }
    var nextItemId by remember(imageArtifact) { mutableLongStateOf(1L) }

    var activeTool by remember { mutableStateOf(AnnotationTool.ARROW) }
    var activeStrokeSize by remember { mutableStateOf(AnnotationStrokeSize.MEDIUM) }
    var activeColorArgb by remember { mutableStateOf(0xFFE53935.toInt()) }
    var selectedItemId by remember(imageArtifact) { mutableStateOf<Long?>(null) }
    var draftAnnotation by remember { mutableStateOf<ScreenshotAnnotation?>(null) }
    var activeItemDrag by remember { mutableStateOf<ActiveAnnotationDrag?>(null) }
    var dragUndoSnapshot by remember(imageArtifact) { mutableStateOf<List<ScreenshotAnnotation>?>(null) }
    var lockedWorldBounds by remember { mutableStateOf<WorldBounds?>(null) }
    var pendingTextPos by remember { mutableStateOf<Offset?>(null) }
    var pendingTextValue by remember { mutableStateOf("") }
    var editingTextId by remember(imageArtifact) { mutableStateOf<Long?>(null) }
    var lastTapTimeMs by remember(imageArtifact) { mutableLongStateOf(0L) }
    var lastTapAnnotationId by remember(imageArtifact) { mutableStateOf<Long?>(null) }
    var showCropRotate by remember { mutableStateOf(false) }
    var cropInputBytes by remember(imageArtifact) { mutableStateOf<ByteArray?>(null) }
    var isApplying by remember(imageArtifact) { mutableStateOf(false) }
    var isSavingToFile by remember(imageArtifact) { mutableStateOf(false) }
    var justSavedToFile by remember(imageArtifact) { mutableStateOf(false) }
    var hostWindow by remember(imageArtifact) { mutableStateOf<java.awt.Window?>(null) }
    var backgroundSpec by remember(imageArtifact) { mutableStateOf(AnnotationBackgroundSpec()) }
    var showBackgroundPanel by remember(imageArtifact) { mutableStateOf(false) }
    var detectedTextLines by remember(currentPng) { mutableStateOf<List<ImageTextLine>>(emptyList()) }
    var hoverNorm by remember(currentPng) { mutableStateOf<Offset?>(null) }
    var lastPressNorm by remember(currentPng) { mutableStateOf<Offset?>(null) }
    var isAltHeld by remember { mutableStateOf(false) }
    var activeHighlightBand by remember { mutableStateOf<HighlightBrushPreview?>(null) }
    var activeHighlightStartNorm by remember { mutableStateOf<Offset?>(null) }
    var activeHighlightEndNorm by remember { mutableStateOf<Offset?>(null) }
    var lastHighlightTapMs by remember(imageArtifact) { mutableLongStateOf(0L) }
    var lastHighlightTapPos by remember(imageArtifact) { mutableStateOf<Offset?>(null) }
    val blankCursor = remember {
        runCatching {
            PointerIcon(
                Toolkit.getDefaultToolkit().createCustomCursor(
                    BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB),
                    java.awt.Point(0, 0),
                    "noteelus-highlight-blank",
                ),
            )
        }.getOrDefault(PointerIcon.Crosshair)
    }
    val editorScope = rememberCoroutineScope()

    LaunchedEffect(currentPng) {
        detectedTextLines = withContext(Dispatchers.IO) {
            runCatching {
                normalizeTextLinesForHighlighting(DesktopImageTextLayoutReader().readLayout(currentPng))
            }.getOrDefault(emptyList())
        }
    }

    fun pushUndoSnapshot(snapshot: List<ScreenshotAnnotation>) {
        if (undoHistory.size >= MAX_ANNOTATION_UNDO_HISTORY) {
            undoHistory.removeAt(0)
        }
        undoHistory.add(snapshot)
        redoHistory.clear()
    }

    fun performUndo() {
        if (undoHistory.isEmpty()) return
        redoHistory.add(annotations.toList())
        val prev = undoHistory.removeAt(undoHistory.lastIndex)
        annotations.clear()
        annotations.addAll(prev)
        if (selectedItemId != null && annotations.none { it.id == selectedItemId }) {
            selectedItemId = null
        }
    }

    fun performRedo() {
        if (redoHistory.isEmpty()) return
        undoHistory.add(annotations.toList())
        val next = redoHistory.removeAt(redoHistory.lastIndex)
        annotations.clear()
        annotations.addAll(next)
        if (selectedItemId != null && annotations.none { it.id == selectedItemId }) {
            selectedItemId = null
        }
    }

    LaunchedEffect(justSavedToFile) {
        if (justSavedToFile) {
            delay(1_800L)
            justSavedToFile = false
        }
    }

    fun saveCurrentImageToFile() {
        if (isApplying || isSavingToFile) return
        isSavingToFile = true
        val snapshotPng = currentPng
        val snapshotAnns = annotations.toList()
        val snapshotBg = backgroundSpec
        val parentWin = hostWindow
        editorScope.launch {
            try {
                val rendered = withContext(Dispatchers.Default) {
                    val baked = ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns, snapshotBg)
                    val dims = runCatching { SkiaImage.makeFromEncoded(baked).use { it.width to it.height } }.getOrNull()
                    CapturedArtifact.Image(
                        pngBytes = baked,
                        width = dims?.first ?: imageArtifact.width,
                        height = dims?.second ?: imageArtifact.height,
                        fileName = imageArtifact.fileName,
                        extension = imageArtifact.extension,
                        isScrollCapture = imageArtifact.isScrollCapture,
                    )
                }
                val saved = onSaveImageToFile(rendered, parentWin)
                if (saved) {
                    justSavedToFile = true
                }
                runCatching {
                    onConfigureWindow("Annoter la capture")
                    parentWin?.toFront()
                    parentWin?.requestFocus()
                }
            } finally {
                isSavingToFile = false
            }
        }
    }

    fun applyCurrentImage() {
        if (isApplying || isSavingToFile) return
        isApplying = true
        val snapshotPng = currentPng
        val snapshotAnns = annotations.toList()
        val snapshotBg = backgroundSpec
        editorScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val baked = ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns, snapshotBg)
                    val dims = runCatching { SkiaImage.makeFromEncoded(baked).use { it.width to it.height } }.getOrNull()
                    Triple(baked, dims?.first ?: imageArtifact.width, dims?.second ?: imageArtifact.height)
                }
                onApplyImage(result.first, result.second, result.third)
            } finally {
                isApplying = false
            }
        }
    }

    val baseBitmap = remember(currentPng) {
        runCatching { SkiaImage.makeFromEncoded(currentPng).use { it.toComposeImageBitmap() } }.getOrNull()
    }

    fun addOverlayFromBytes(pngBytes: ByteArray, imgW: Int, imgH: Int) {
        val baseBmp = baseBitmap ?: return
        val decoded = runCatching { SkiaImage.makeFromEncoded(pngBytes).use { it.toComposeImageBitmap() } }.getOrNull() ?: return
        val id = nextItemId++
        overlayBitmaps[id] = decoded

        val baseW = baseBmp.width.coerceAtLeast(1).toFloat()
        val baseH = baseBmp.height.coerceAtLeast(1).toFloat()
        val safeW = imgW.coerceAtLeast(1).toFloat()
        val safeH = imgH.coerceAtLeast(1).toFloat()
        val overlayCount = annotations.count { it is ScreenshotAnnotation.ImageOverlay }

        // Keep natural pixel scale relative to base image, capped nicely so it's easy to drag & resize
        val maxNormW = if (baseH > baseW * 1.15f) 0.95f else 0.65f
        val maxNormH = 0.72f
        var normW = (safeW / baseW).coerceIn(0.18f, maxNormW)
        var normH = (normW * baseW * (safeH / safeW)) / baseH
        if (normH > maxNormH) {
            normH = maxNormH
            normW = (normH * baseH * (safeW / safeH)) / baseW
        }

        // Place beside a tall portrait screenshot, or slightly offset over a landscape screenshot
        val stagger = (overlayCount % 4) * 0.04f
        val (left, top) = if (baseH > baseW * 1.15f) {
            (1.06f + stagger) to (0.06f + stagger)
        } else {
            (0.5f - normW * 0.3f + stagger).coerceAtMost(1.05f) to (0.14f + stagger)
        }

        val overlay = ScreenshotAnnotation.ImageOverlay(
            id = id,
            pngBytes = pngBytes,
            imageWidth = imgW.coerceAtLeast(1),
            imageHeight = imgH.coerceAtLeast(1),
            left = left,
            top = top,
            right = left + normW,
            bottom = top + normH,
        )
        pushUndoSnapshot(annotations.toList())
        annotations.add(overlay)
        selectedItemId = id
        activeTool = AnnotationTool.SELECT
    }

    fun pasteClipboardImageAsOverlay(): Boolean {
        val bytes = readSystemClipboardImageAsPng() ?: return false
        val dims = runCatching { SkiaImage.makeFromEncoded(bytes).use { it.width to it.height } }.getOrNull() ?: return false
        addOverlayFromBytes(bytes, dims.first, dims.second)
        return true
    }

    fun deleteSelectedItem(): Boolean {
        val targetId = selectedItemId ?: return false
        val idx = annotations.indexOfLast { it.id == targetId }
        if (idx >= 0) {
            pushUndoSnapshot(annotations.toList())
            val removed = annotations.removeAt(idx)
            if (removed is ScreenshotAnnotation.TextLabel) {
                textLabelBounds.remove(removed.id)
            }
            if (editingTextId == removed.id) {
                editingTextId = null
                pendingTextPos = null
            }
            selectedItemId = null
            return true
        }
        return false
    }

    LaunchedEffect(pendingOverlayImage) {
        val pending = pendingOverlayImage ?: return@LaunchedEffect
        addOverlayFromBytes(pending.pngBytes, pending.width, pending.height)
        onConsumePendingOverlay()
    }

    val imageWindowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(900.dp + CaptureWindowShadowWidthExtra, 640.dp + CaptureWindowShadowHeightExtra),
    )

    Window(
        onCloseRequest = onDismiss,
        visible = !hiddenForSubCapture,
        title = "Annoter la capture",
        undecorated = true,
        transparent = true,
        resizable = true,
        alwaysOnTop = true,
        state = imageWindowState,
        onPreviewKeyEvent = { ev ->
            isAltHeld = ev.isAltPressed
            if (ev.type != KeyEventType.KeyDown) return@Window false
            // The crop dialog is on top: no shortcut may reach the editor hidden behind it
            if (showCropRotate) return@Window false
            when {
                ev.key == Key.Escape -> {
                    when {
                        pendingTextPos != null -> {
                            pendingTextPos = null
                            editingTextId = null
                        }
                        selectedItemId != null -> selectedItemId = null
                        else -> onDismiss()
                    }
                    true
                }
                ev.key == Key.V && (ev.isMetaPressed || ev.isCtrlPressed) && pendingTextPos == null -> {
                    pasteClipboardImageAsOverlay()
                }
                ev.key == Key.S && (ev.isMetaPressed || ev.isCtrlPressed) && pendingTextPos == null -> {
                    saveCurrentImageToFile()
                    true
                }
                ev.key == Key.Z && (ev.isMetaPressed || ev.isCtrlPressed) && pendingTextPos == null -> {
                    if (ev.isShiftPressed) performRedo() else performUndo()
                    true
                }
                (ev.key == Key.Backspace || ev.key == Key.Delete) && pendingTextPos == null -> {
                    deleteSelectedItem()
                }
                else -> false
            }
        },
    ) {
        SideEffect { hostWindow = window }
        LaunchedEffect(window, hiddenForSubCapture) {
            if (!hiddenForSubCapture) {
                onConfigureWindow("Annoter la capture")
                window.toFront()
                window.requestFocus()
                kotlinx.coroutines.delay(50L)
                onConfigureWindow("Annoter la capture")
            }
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            if (showCropRotate) {
                val bytesForCrop = cropInputBytes ?: currentPng
                val tempImgFile = remember(bytesForCrop) {
                    File.createTempFile("noteelus-crop-", ".png").apply { writeBytes(bytesForCrop) }
                }
                DisposableEffect(tempImgFile) {
                    onDispose { runCatching { tempImgFile.delete() } }
                }
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(
                        screenWidthInDp = 900.dp,
                        screenHeightInDp = 640.dp,
                        platformSettings = FileKitPlatformSettings(this.window),
                    )
                ) {
                    val legend = remember { MutableStateFlow("") }
                    MediaEditorDialog(
                        file = PlatformFile(tempImgFile),
                        engine = mediaEditorEngine,
                        videoPlayer = videoPlayer,
                        storage = storage,
                        legend = legend,
                        vaultState = vaultState,
                        onBack = {
                            cropInputBytes = null
                            showCropRotate = false
                        },
                        onClose = {
                            cropInputBytes = null
                            showCropRotate = false
                        },
                        onConfirmImage = { edited ->
                            annotations.clear()
                            undoHistory.clear()
                            redoHistory.clear()
                            overlayBitmaps.clear()
                            textLabelBounds.clear()
                            editingTextId = null
                            pendingTextPos = null
                            selectedItemId = null
                            backgroundSpec = AnnotationBackgroundSpec()
                            showBackgroundPanel = false
                            currentPng = edited.bytes
                            cropInputBytes = null
                            showCropRotate = false
                        },
                        onConfirmVideo = { _, _, _ ->
                            cropInputBytes = null
                            showCropRotate = false
                        },
                    )
                }
            }

            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CaptureWindowShadowPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(14.dp, Notee.colors.isDark)
                        .clip(shape)
                        .background(Notee.colors.cardBg)
                        .border(1.dp, Notee.colors.borderSoft, shape),
                ) {
                    WindowDraggableArea(modifier = Modifier.fillMaxWidth().height(12.dp))
                    AnnotationEditorToolbar(
                        activeTool = activeTool,
                        onSelectTool = { tool ->
                            activeTool = tool
                            if (tool != AnnotationTool.SELECT && tool != AnnotationTool.ARROW &&
                                tool != AnnotationTool.RECTANGLE && tool != AnnotationTool.HIGHLIGHT &&
                                tool != AnnotationTool.BLUR
                            ) {
                                selectedItemId = null
                            }
                        },
                        activeStrokeSize = activeStrokeSize,
                        onSelectStrokeSize = { newSize ->
                            activeStrokeSize = newSize
                            val targetId = selectedItemId
                            if (targetId != null) {
                                val idx = annotations.indexOfLast { it.id == targetId }
                                if (idx >= 0) {
                                    val cur = annotations[idx]
                                    val updated = resizeAnnotationStroke(cur, newSize)
                                    if (updated != cur) {
                                        pushUndoSnapshot(annotations.toList())
                                        annotations[idx] = updated
                                    }
                                }
                            }
                        },
                        activeColorArgb = activeColorArgb,
                        onSelectColor = { newColor ->
                            activeColorArgb = newColor
                            val targetId = selectedItemId
                            if (targetId != null) {
                                val idx = annotations.indexOfLast { it.id == targetId }
                                if (idx >= 0) {
                                    val cur = annotations[idx]
                                    val updated = recolorAnnotation(cur, newColor)
                                    if (updated != cur) {
                                        pushUndoSnapshot(annotations.toList())
                                        annotations[idx] = updated
                                    }
                                }
                            }
                        },
                        canUndo = undoHistory.isNotEmpty(),
                        canRedo = redoHistory.isNotEmpty(),
                        onAddScreenshot = onRequestAddScreenshot,
                        onUndo = ::performUndo,
                        onRedo = ::performRedo,
                        onCrop = {
                            if (annotations.isEmpty() && !backgroundSpec.isEnabled) {
                                cropInputBytes = currentPng
                                showCropRotate = true
                            } else if (!isApplying && !isSavingToFile) {
                                isApplying = true
                                val snapshotPng = currentPng
                                val snapshotAnns = annotations.toList()
                                val snapshotBg = backgroundSpec
                                editorScope.launch {
                                    try {
                                        val baked = withContext(Dispatchers.Default) {
                                            ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns, snapshotBg)
                                        }
                                        cropInputBytes = baked
                                        showCropRotate = true
                                    } finally {
                                        isApplying = false
                                    }
                                }
                            }
                        },
                        isBackgroundPanelOpen = showBackgroundPanel,
                        hasActiveBackground = backgroundSpec.isEnabled,
                        onToggleBackgroundPanel = {
                            if (showBackgroundPanel) {
                                showBackgroundPanel = false
                            } else {
                                if (!backgroundSpec.isEnabled) {
                                    backgroundSpec = backgroundSpec.copy(preset = AnnotationBackgroundPreset.AURORA_SILK)
                                }
                                showBackgroundPanel = true
                            }
                        },
                        dragArea = {
                            WindowDraggableArea(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp),
                            ) {
                                AnnotationDragHandlePill()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    WindowDraggableArea(modifier = Modifier.fillMaxWidth().height(10.dp))

                    // Canvas workspace + optional Background Tool side panel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Notee.colors.insetBg)
                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(10.dp)),
                        ) {
                            val bmp = baseBitmap
                            if (bmp != null) {
                                val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                                val density = LocalDensity.current.density
                                val baseW = bmp.width.coerceAtLeast(1).toFloat()
                                val baseH = bmp.height.coerceAtLeast(1).toFloat()
                                val baseMinDim = min(baseW, baseH)

                                val hasMontageItems = annotations.any {
                                    it is ScreenshotAnnotation.ImageOverlay || it is ScreenshotAnnotation.StepBadge
                                }
                                val fgBounds = computeForegroundBounds(baseW, baseH, annotations)
                                val bgLayout = computeAnnotationBackgroundLayout(fgBounds.width, fgBounds.height, backgroundSpec)
                                val computedBounds = computeMontageWorldBounds(
                                    baseW = baseW,
                                    baseH = baseH,
                                    annotations = annotations,
                                    extraWorkspaceMargin = !backgroundSpec.isEnabled &&
                                        (hasMontageItems || activeTool == AnnotationTool.SELECT || activeTool == AnnotationTool.STEP_BADGE),
                                    backgroundSpec = backgroundSpec,
                                )
                                val world = lockedWorldBounds ?: computedBounds
                                val scale = min(boxW / world.width, boxH / world.height)
                                val originX = (boxW - world.width * scale) * 0.5f - world.minX * scale
                                val originY = (boxH - world.height * scale) * 0.5f - world.minY * scale

                                val previewBgImage = remember(backgroundSpec.preset, backgroundSpec.customImageBytes) {
                                    if (!backgroundSpec.isEnabled) {
                                        null
                                    } else {
                                        val bytes = when (backgroundSpec.preset) {
                                            AnnotationBackgroundPreset.CUSTOM -> backgroundSpec.customImageBytes
                                            else -> ScreenshotAnnotationRenderer.loadPresetBackgroundBytes(backgroundSpec.preset)
                                        }
                                        bytes?.let { ScreenshotAnnotationRenderer.decodeSkiaImage(it, maxWidthPx = 640) }
                                    }
                                }
                                DisposableEffect(previewBgImage) {
                                    onDispose { previewBgImage?.close() }
                                }

                                fun normToScreen(nx: Float, ny: Float): Offset =
                                Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)

                            val handleHitPx = 14f * density
                            val strokeHitPadPx = 10f * density
                            val snapStraightPx = 6f * density
                            val latestActiveTool by rememberUpdatedState(activeTool)
                            val latestStrokeSize by rememberUpdatedState(activeStrokeSize)
                            val latestColorArgb by rememberUpdatedState(activeColorArgb)
                            val latestSelectedItemId by rememberUpdatedState(selectedItemId)
                            val latestWorld by rememberUpdatedState(world)
                            val latestScale by rememberUpdatedState(scale)
                            val latestOriginX by rememberUpdatedState(originX)
                            val latestOriginY by rememberUpdatedState(originY)
                            val latestDetectedTextLines by rememberUpdatedState(detectedTextLines)
                            val latestIsAltHeld by rememberUpdatedState(isAltHeld)
                            val rawBrushPreview = remember(
                                activeTool,
                                isAltHeld,
                                activeItemDrag,
                                activeHighlightBand,
                                activeHighlightStartNorm,
                                activeHighlightEndNorm,
                                hoverNorm,
                                detectedTextLines,
                                activeStrokeSize,
                            ) {
                                when {
                                    activeTool != AnnotationTool.HIGHLIGHT || isAltHeld || activeItemDrag != null -> null
                                    activeHighlightBand != null && activeHighlightEndNorm != null -> {
                                        val band = activeHighlightBand!!
                                        val start = activeHighlightStartNorm
                                        val end = activeHighlightEndNorm!!
                                        if (!band.snappedToText && start != null && kotlin.math.abs(end.y - start.y) > band.height * 0.85f) {
                                            null
                                        } else {
                                            band.copy(centerX = end.x)
                                        }
                                    }
                                    hoverNorm != null && hoverNorm!!.x in -0.02f..1.02f && hoverNorm!!.y in -0.02f..1.02f -> {
                                        computeHighlightBrushPreview(
                                            nx = hoverNorm!!.x,
                                            ny = hoverNorm!!.y,
                                            lines = detectedTextLines,
                                            strokeSize = activeStrokeSize,
                                            freeBoxMode = false,
                                        )
                                    }
                                    else -> null
                                }
                            }
                            var lastBrushTopTarget by remember { mutableStateOf(0.48f) }
                            var lastBrushBottomTarget by remember { mutableStateOf(0.52f) }
                            if (rawBrushPreview != null) {
                                lastBrushTopTarget = rawBrushPreview.top
                                lastBrushBottomTarget = rawBrushPreview.bottom
                            }
                            val animBrushTop by animateFloatAsState(
                                targetValue = lastBrushTopTarget,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
                                label = "HighlightBrushTop",
                            )
                            val animBrushBottom by animateFloatAsState(
                                targetValue = lastBrushBottomTarget,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
                                label = "HighlightBrushBottom",
                            )
                            val canvasCursor = when {
                                activeTool == AnnotationTool.HIGHLIGHT && rawBrushPreview != null -> blankCursor
                                activeTool == AnnotationTool.HIGHLIGHT -> PointerIcon.Crosshair
                                else -> PointerIcon.Default
                            }

                            fun latestScreenToNorm(sx: Float, sy: Float): Offset =
                                Offset(
                                    (sx - latestOriginX) / (baseW * latestScale),
                                    (sy - latestOriginY) / (baseH * latestScale),
                                )

                            fun selectAnnotationById(id: Long) {
                                selectedItemId = id
                                annotations.lastOrNull { it.id == id }?.let { ann ->
                                    if (isEditableColorAnnotation(ann)) {
                                        activeColorArgb = ann.colorArgb
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerHoverIcon(canvasCursor)
                                    .pointerInput(imageArtifact, baseW, baseH) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                isAltHeld = event.keyboardModifiers.isAltPressed
                                                when (event.type) {
                                                    PointerEventType.Move,
                                                    PointerEventType.Enter,
                                                    PointerEventType.Press -> {
                                                        val pos = event.changes.firstOrNull()?.position
                                                        val norm = pos?.let { latestScreenToNorm(it.x, it.y) }
                                                        hoverNorm = norm
                                                        if (event.type == PointerEventType.Press && norm != null) {
                                                            lastPressNorm = norm
                                                        }
                                                    }
                                                    PointerEventType.Exit -> hoverNorm = null
                                                    else -> Unit
                                                }
                                            }
                                        }
                                    }
                                    .pointerInput(imageArtifact, baseW, baseH) {
                                        detectDragGestures(
                                            onDragStart = { startPx ->
                                                val startNorm = latestScreenToNorm(startPx.x, startPx.y)
                                                val curTool = latestActiveTool

                                                // 1. Selected item's handles can ALWAYS be grabbed immediately (even with a drawing tool active)
                                                val handleHit = hitTestSelectedAnnotationHandles(
                                                    screenPt = startPx,
                                                    annotations = annotations,
                                                    selectedId = latestSelectedItemId,
                                                    baseW = baseW,
                                                    baseH = baseH,
                                                    scale = latestScale,
                                                    originX = latestOriginX,
                                                    originY = latestOriginY,
                                                    handleHitPx = handleHitPx,
                                                )
                                                if (handleHit != null) {
                                                    selectAnnotationById(handleHit.annotationId)
                                                    lockedWorldBounds = latestWorld
                                                    dragUndoSnapshot = annotations.toList()
                                                    activeItemDrag = handleHit.copy(startNorm = startNorm)
                                                    return@detectDragGestures
                                                }

                                                // 2. SELECT tool hits any placed annotation to move/resize/curve it
                                                if (curTool == AnnotationTool.SELECT) {
                                                    val hit = hitTestAnyAnnotation(
                                                        screenPt = startPx,
                                                        annotations = annotations,
                                                        selectedId = latestSelectedItemId,
                                                        baseW = baseW,
                                                        baseH = baseH,
                                                        baseMinDim = baseMinDim,
                                                        scale = latestScale,
                                                        originX = latestOriginX,
                                                        originY = latestOriginY,
                                                        handleHitPx = handleHitPx,
                                                        strokeHitPadPx = strokeHitPadPx,
                                                        textLabelBounds = textLabelBounds,
                                                    )
                                                    if (hit != null) {
                                                        selectAnnotationById(hit.annotationId)
                                                        lockedWorldBounds = latestWorld
                                                        dragUndoSnapshot = annotations.toList()
                                                        activeItemDrag = hit.copy(startNorm = startNorm)
                                                    } else {
                                                        selectedItemId = null
                                                    }
                                                    return@detectDragGestures
                                                }

                                                if (curTool == AnnotationTool.TEXT || curTool == AnnotationTool.STEP_BADGE) {
                                                    return@detectDragGestures
                                                }

                                                if (curTool == AnnotationTool.HIGHLIGHT && !latestIsAltHeld) {
                                                    val pressNorm = lastPressNorm ?: startNorm
                                                    val band = computeHighlightBrushPreview(
                                                        nx = pressNorm.x,
                                                        ny = pressNorm.y,
                                                        lines = latestDetectedTextLines,
                                                        strokeSize = latestStrokeSize,
                                                        freeBoxMode = false,
                                                    )!!
                                                    selectedItemId = null
                                                    lockedWorldBounds = latestWorld
                                                    activeHighlightBand = band
                                                    activeHighlightStartNorm = pressNorm
                                                    activeHighlightEndNorm = startNorm
                                                    draftAnnotation = computeHighlighterBandStroke(
                                                        startX = pressNorm.x,
                                                        startY = pressNorm.y,
                                                        endX = startNorm.x,
                                                        endY = startNorm.y,
                                                        anchorTop = band.top,
                                                        anchorBottom = band.bottom,
                                                        snappedToText = band.snappedToText,
                                                        baseW = baseW,
                                                        baseH = baseH,
                                                        colorArgb = latestColorArgb,
                                                        strokeRatio = latestStrokeSize.strokeRatioFor(AnnotationTool.HIGHLIGHT),
                                                        id = nextItemId++,
                                                    )
                                                    return@detectDragGestures
                                                }

                                                selectedItemId = null
                                                lockedWorldBounds = latestWorld
                                                draftAnnotation = makeAnnotation(
                                                    tool = curTool,
                                                    sx = startNorm.x,
                                                    sy = startNorm.y,
                                                    ex = startNorm.x,
                                                    ey = startNorm.y,
                                                    colorArgb = latestColorArgb,
                                                    strokeSize = latestStrokeSize,
                                                    id = nextItemId++,
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                val itemDrag = activeItemDrag
                                                if (itemDrag != null) {
                                                    val curNorm = latestScreenToNorm(change.position.x, change.position.y)
                                                    val dx = curNorm.x - itemDrag.startNorm.x
                                                    val dy = curNorm.y - itemDrag.startNorm.y
                                                    val idx = annotations.indexOfLast { it.id == itemDrag.annotationId }
                                                    if (idx >= 0) {
                                                        annotations[idx] = applyAnnotationDrag(
                                                            drag = itemDrag,
                                                            dx = dx,
                                                            dy = dy,
                                                            baseW = baseW,
                                                            baseH = baseH,
                                                            scale = latestScale,
                                                            snapStraightPx = snapStraightPx,
                                                        )
                                                    }
                                                    return@detectDragGestures
                                                }
                                                val band = activeHighlightBand
                                                val startNorm = activeHighlightStartNorm
                                                val cur = draftAnnotation ?: return@detectDragGestures
                                                val endNorm = latestScreenToNorm(change.position.x, change.position.y)
                                                if (band != null && startNorm != null) {
                                                    activeHighlightEndNorm = endNorm
                                                    draftAnnotation = computeHighlighterBandStroke(
                                                        startX = startNorm.x,
                                                        startY = startNorm.y,
                                                        endX = endNorm.x,
                                                        endY = endNorm.y,
                                                        anchorTop = band.top,
                                                        anchorBottom = band.bottom,
                                                        snappedToText = band.snappedToText,
                                                        baseW = baseW,
                                                        baseH = baseH,
                                                        colorArgb = cur.colorArgb,
                                                        strokeRatio = cur.strokeRatio,
                                                        id = cur.id,
                                                    )
                                                    return@detectDragGestures
                                                }
                                                draftAnnotation = updateAnnotationEnd(cur, endNorm.x, endNorm.y)
                                            },
                                            onDragEnd = {
                                                if (activeItemDrag != null) {
                                                    val snap = dragUndoSnapshot
                                                    if (snap != null && snap != annotations.toList()) {
                                                        pushUndoSnapshot(snap)
                                                    }
                                                    activeItemDrag = null
                                                    dragUndoSnapshot = null
                                                    lockedWorldBounds = null
                                                    return@detectDragGestures
                                                }
                                                val hlStart = activeHighlightStartNorm
                                                val hlEnd = activeHighlightEndNorm
                                                draftAnnotation?.let { finalDraft ->
                                                    val isMeaningful = when (finalDraft) {
                                                        is ScreenshotAnnotation.Arrow -> {
                                                            val d = Offset(
                                                                (finalDraft.endX - finalDraft.startX) * baseW * latestScale,
                                                                (finalDraft.endY - finalDraft.startY) * baseH * latestScale,
                                                            ).getDistance()
                                                            d >= 4f
                                                        }
                                                        is ScreenshotAnnotation.Rectangle -> {
                                                            kotlin.math.abs(finalDraft.right - finalDraft.left) * baseW * latestScale >= 4f ||
                                                                kotlin.math.abs(finalDraft.bottom - finalDraft.top) * baseH * latestScale >= 4f
                                                        }
                                                        is ScreenshotAnnotation.Highlight -> {
                                                            if (hlStart != null && hlEnd != null) {
                                                                kotlin.math.abs(hlEnd.x - hlStart.x) * baseW * latestScale >= 3f ||
                                                                    kotlin.math.abs(hlEnd.y - hlStart.y) * baseH * latestScale >= 3f
                                                            } else {
                                                                kotlin.math.abs(finalDraft.right - finalDraft.left) * baseW * latestScale >= 4f ||
                                                                    kotlin.math.abs(finalDraft.bottom - finalDraft.top) * baseH * latestScale >= 4f
                                                            }
                                                        }
                                                        is ScreenshotAnnotation.Blur -> {
                                                            kotlin.math.abs(finalDraft.right - finalDraft.left) * baseW * latestScale >= 4f ||
                                                                kotlin.math.abs(finalDraft.bottom - finalDraft.top) * baseH * latestScale >= 4f
                                                        }
                                                        else -> true
                                                    }
                                                    if (isMeaningful) {
                                                        pushUndoSnapshot(annotations.toList())
                                                        annotations.add(finalDraft)
                                                        if (finalDraft is ScreenshotAnnotation.Arrow ||
                                                            finalDraft is ScreenshotAnnotation.Rectangle ||
                                                            finalDraft is ScreenshotAnnotation.Blur
                                                        ) {
                                                            selectedItemId = finalDraft.id
                                                        }
                                                    }
                                                }
                                                activeHighlightBand = null
                                                activeHighlightStartNorm = null
                                                activeHighlightEndNorm = null
                                                draftAnnotation = null
                                                lockedWorldBounds = null
                                            },
                                            onDragCancel = {
                                                activeItemDrag = null
                                                dragUndoSnapshot = null
                                                activeHighlightBand = null
                                                activeHighlightStartNorm = null
                                                activeHighlightEndNorm = null
                                                draftAnnotation = null
                                                lockedWorldBounds = null
                                            },
                                        )
                                    }
                                    .pointerInput(imageArtifact, baseW, baseH) {
                                        detectTapGestures { offset ->
                                            val norm = latestScreenToNorm(offset.x, offset.y)
                                            when (latestActiveTool) {
                                                AnnotationTool.HIGHLIGHT -> {
                                                    val nowMs = System.currentTimeMillis()
                                                    val prevPos = lastHighlightTapPos
                                                    val isDoubleTap = !latestIsAltHeld &&
                                                        prevPos != null &&
                                                        nowMs - lastHighlightTapMs <= 350L &&
                                                        (offset - prevPos).getDistance() <= 12f * density
                                                    if (isDoubleTap) {
                                                        val wordHl = computeWordHighlightAt(
                                                            nx = norm.x,
                                                            ny = norm.y,
                                                            lines = latestDetectedTextLines,
                                                            colorArgb = latestColorArgb,
                                                            strokeRatio = latestStrokeSize.strokeRatioFor(AnnotationTool.HIGHLIGHT),
                                                            id = nextItemId++,
                                                        )
                                                        if (wordHl != null) {
                                                            pushUndoSnapshot(annotations.toList())
                                                            annotations.add(wordHl)
                                                            selectedItemId = wordHl.id
                                                            lastHighlightTapMs = 0L
                                                            lastHighlightTapPos = null
                                                            return@detectTapGestures
                                                        }
                                                    }
                                                    lastHighlightTapMs = nowMs
                                                    lastHighlightTapPos = offset
                                                    val curSelected = latestSelectedItemId
                                                    if (curSelected != null) {
                                                        val hit = hitTestAnyAnnotation(
                                                            screenPt = offset,
                                                            annotations = annotations,
                                                            selectedId = curSelected,
                                                            baseW = baseW,
                                                            baseH = baseH,
                                                            baseMinDim = baseMinDim,
                                                            scale = latestScale,
                                                            originX = latestOriginX,
                                                            originY = latestOriginY,
                                                            handleHitPx = handleHitPx,
                                                            strokeHitPadPx = strokeHitPadPx,
                                                            textLabelBounds = textLabelBounds,
                                                        )
                                                        selectedItemId = resolveSelectionAfterCanvasTap(latestActiveTool, curSelected, hit)
                                                    }
                                                }
                                                AnnotationTool.FREEHAND -> {
                                                    selectedItemId = null
                                                    pushUndoSnapshot(annotations.toList())
                                                    annotations.add(
                                                        ScreenshotAnnotation.Freehand(
                                                            points = listOf(FreehandPoint(norm.x, norm.y)),
                                                            colorArgb = latestColorArgb,
                                                            strokeRatio = latestStrokeSize.strokeRatioFor(AnnotationTool.FREEHAND),
                                                            id = nextItemId++,
                                                        )
                                                    )
                                                }
                                                AnnotationTool.TEXT -> {
                                                    selectedItemId = null
                                                    editingTextId = null
                                                    pendingTextPos = norm
                                                    pendingTextValue = ""
                                                }
                                                AnnotationTool.STEP_BADGE -> {
                                                    val nextNum = (annotations.filterIsInstance<ScreenshotAnnotation.StepBadge>()
                                                        .maxOfOrNull { it.number } ?: 0) + 1
                                                    val id = nextItemId++
                                                    pushUndoSnapshot(annotations.toList())
                                                    annotations.add(
                                                        ScreenshotAnnotation.StepBadge(
                                                            id = id,
                                                            x = norm.x,
                                                            y = norm.y,
                                                            number = nextNum,
                                                            colorArgb = latestColorArgb,
                                                            strokeRatio = latestStrokeSize.strokeRatioFor(AnnotationTool.STEP_BADGE),
                                                        )
                                                    )
                                                    selectedItemId = id
                                                }
                                                AnnotationTool.SELECT -> {
                                                    val hit = hitTestAnyAnnotation(
                                                        screenPt = offset,
                                                        annotations = annotations,
                                                        selectedId = latestSelectedItemId,
                                                        baseW = baseW,
                                                        baseH = baseH,
                                                        baseMinDim = baseMinDim,
                                                        scale = latestScale,
                                                        originX = latestOriginX,
                                                        originY = latestOriginY,
                                                        handleHitPx = handleHitPx,
                                                        strokeHitPadPx = strokeHitPadPx,
                                                        textLabelBounds = textLabelBounds,
                                                    )
                                                    val nowMs = System.currentTimeMillis()
                                                    if (hit != null) {
                                                        selectAnnotationById(hit.annotationId)
                                                        val hitAnn = hit.original
                                                        if (hitAnn is ScreenshotAnnotation.TextLabel &&
                                                            lastTapAnnotationId == hit.annotationId &&
                                                            nowMs - lastTapTimeMs <= 350L
                                                        ) {
                                                            editingTextId = hitAnn.id
                                                            pendingTextPos = Offset(hitAnn.x, hitAnn.y)
                                                            pendingTextValue = hitAnn.text
                                                        }
                                                        lastTapAnnotationId = hit.annotationId
                                                        lastTapTimeMs = nowMs
                                                    } else {
                                                        selectedItemId = null
                                                        lastTapAnnotationId = null
                                                        lastTapTimeMs = nowMs
                                                    }
                                                }
                                                else -> {
                                                    val curSelected = latestSelectedItemId
                                                    if (curSelected != null) {
                                                        val hit = hitTestAnyAnnotation(
                                                            screenPt = offset,
                                                            annotations = annotations,
                                                            selectedId = curSelected,
                                                            baseW = baseW,
                                                            baseH = baseH,
                                                            baseMinDim = baseMinDim,
                                                            scale = latestScale,
                                                            originX = latestOriginX,
                                                            originY = latestOriginY,
                                                            handleHitPx = handleHitPx,
                                                            strokeHitPadPx = strokeHitPadPx,
                                                            textLabelBounds = textLabelBounds,
                                                        )
                                                        selectedItemId = resolveSelectionAfterCanvasTap(latestActiveTool, curSelected, hit)
                                                    }
                                                }
                                            }
                                        }
                                    },
                            ) {
                                // 0. Live background frame, blur, drop shadow & frosted glass inset
                                if (backgroundSpec.isEnabled) {
                                    val bgLeftWorld = fgBounds.minX - bgLayout.contentLeft
                                    val bgTopWorld = fgBounds.minY - bgLayout.contentTop
                                    val bgLeftScreen = originX + bgLeftWorld * scale
                                    val bgTopScreen = originY + bgTopWorld * scale
                                    val bgWScreen = bgLayout.canvasW * scale
                                    val bgHScreen = bgLayout.canvasH * scale
                                    val fgLeftScreen = originX + fgBounds.minX * scale
                                    val fgTopScreen = originY + fgBounds.minY * scale
                                    val fgWScreen = fgBounds.width * scale
                                    val fgHScreen = fgBounds.height * scale
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawIntoCanvas { canvas ->
                                            val sc = canvas.skiaCanvas
                                            ScreenshotAnnotationRenderer.drawBackgroundLayer(
                                                canvas = sc,
                                                rect = org.jetbrains.skia.Rect.makeXYWH(bgLeftScreen, bgTopScreen, bgWScreen, bgHScreen),
                                                spec = backgroundSpec,
                                                sourceImage = previewBgImage,
                                                blurSigmaPx = bgLayout.blurSigmaPx * scale,
                                            )
                                            ScreenshotAnnotationRenderer.drawCardFrameAndShadow(
                                                canvas = sc,
                                                contentRect = org.jetbrains.skia.Rect.makeXYWH(fgLeftScreen, fgTopScreen, fgWScreen, fgHScreen),
                                                cornerRadiusPx = bgLayout.cornerRadiusPx * scale,
                                                insetPx = bgLayout.insetPx * scale,
                                                shadowStrength = bgLayout.shadowStrength,
                                            )
                                        }
                                    }
                                }

                                // 1. Base screenshot positioned inside the montage workspace
                                val baseTL = normToScreen(0f, 0f)
                                val baseDrawW = baseW * scale
                                val baseDrawH = baseH * scale
                                val baseCornerDp = if (backgroundSpec.isEnabled && bgLayout.cornerRadiusPx > 0.5f) {
                                    (bgLayout.cornerRadiusPx * scale / density).dp
                                } else {
                                    0.dp
                                }
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .offset { IntOffset(baseTL.x.roundToInt(), baseTL.y.roundToInt()) }
                                        .size((baseDrawW / density).dp, (baseDrawH / density).dp)
                                        .then(
                                            if (baseCornerDp > 0.dp) Modifier.clip(RoundedCornerShape(baseCornerDp)) else Modifier
                                        ),
                                )

                                // 2. Added screenshot overlays (movable & resizable!)
                                annotations.filterIsInstance<ScreenshotAnnotation.ImageOverlay>().forEach { ov ->
                                    val ovBmp = overlayBitmaps[ov.id]
                                        ?: runCatching { SkiaImage.makeFromEncoded(ov.pngBytes).use { it.toComposeImageBitmap() } }
                                            .getOrNull()?.also { overlayBitmaps[ov.id] = it }
                                    if (ovBmp != null) {
                                        val tl = normToScreen(min(ov.left, ov.right), min(ov.top, ov.bottom))
                                        val br = normToScreen(max(ov.left, ov.right), max(ov.top, ov.bottom))
                                        val ovW = (br.x - tl.x).coerceAtLeast(8f)
                                        val ovH = (br.y - tl.y).coerceAtLeast(8f)
                                        val isSelected = selectedItemId == ov.id
                                        val ovShape = RoundedCornerShape(6.dp)
                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
                                                .size((ovW / density).dp, (ovH / density).dp)
                                                .shadow(if (isSelected) 10.dp else 4.dp, ovShape)
                                                .clip(ovShape)
                                                .border(
                                                    width = if (isSelected) 2.dp else 1.dp,
                                                    color = if (isSelected) Notee.colors.accent else Color.White.copy(alpha = 0.35f),
                                                    shape = ovShape,
                                                ),
                                        ) {
                                            Image(
                                                bitmap = ovBmp,
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                        // 4 corner resize handles when selected
                                        if (isSelected) {
                                            val handleDp = 10.dp
                                            val halfHandlePx = (5f * density)
                                            val corners = listOf(
                                                Offset(tl.x, tl.y),
                                                Offset(br.x, tl.y),
                                                Offset(tl.x, br.y),
                                                Offset(br.x, br.y),
                                            )
                                            corners.forEach { pt ->
                                                Box(
                                                    modifier = Modifier
                                                        .offset {
                                                            IntOffset(
                                                                (pt.x - halfHandlePx).roundToInt(),
                                                                (pt.y - halfHandlePx).roundToInt(),
                                                            )
                                                        }
                                                        .size(handleDp)
                                                        .clip(CircleShape)
                                                        .background(Color.White)
                                                        .border(2.dp, Notee.colors.accent, CircleShape),
                                                )
                                            }
                                        }
                                    }
                                }

                                // 3. Vector annotations (arrows, rectangles, highlights, blur, freehand)
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val all = annotations.toList() + listOfNotNull(draftAnnotation)
                                    for (ann in all) {
                                        drawPreviewAnnotation(
                                            ann = ann,
                                            isSelected = selectedItemId != null && ann.id == selectedItemId && ann !== draftAnnotation,
                                            density = density,
                                            baseW = baseW,
                                            baseH = baseH,
                                            baseMinDim = baseMinDim,
                                            scale = scale,
                                            originX = originX,
                                            originY = originY,
                                        )
                                    }
                                    rawBrushPreview?.let { preview ->
                                        val cx = originX + preview.centerX * baseW * scale
                                        val topPx = originY + animBrushTop * baseH * scale
                                        val bottomPx = originY + animBrushBottom * baseH * scale
                                        val hPx = (bottomPx - topPx).coerceAtLeast(8f * density)
                                        val wPx = (hPx * 0.36f).coerceIn(7f * density, 28f * density)
                                        val cr = wPx * 0.48f
                                        val topLeft = Offset(cx - wPx * 0.5f, topPx)
                                        val capsuleSize = Size(wPx, hPx)
                                        val cornerRadius = CornerRadius(cr, cr)
                                        if (activeHighlightBand == null) {
                                            drawRoundRect(
                                                color = Color(activeColorArgb).copy(alpha = 0.14f),
                                                topLeft = topLeft,
                                                size = capsuleSize,
                                                cornerRadius = cornerRadius,
                                            )
                                        }
                                        drawRoundRect(
                                            color = Color.Black.copy(alpha = 0.72f),
                                            topLeft = topLeft,
                                            size = capsuleSize,
                                            cornerRadius = cornerRadius,
                                            style = Stroke(width = 2.4f * density),
                                        )
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.92f),
                                            topLeft = topLeft,
                                            size = capsuleSize,
                                            cornerRadius = cornerRadius,
                                            style = Stroke(width = 1.2f * density),
                                        )
                                    }
                                }

                                // 3b. Live TextLabel preview pills matching Skia render
                                annotations.filterIsInstance<ScreenshotAnnotation.TextLabel>().forEach { lbl ->
                                    if (lbl.text.isNotBlank()) {
                                        val pt = normToScreen(lbl.x, lbl.y)
                                        val fontPx = (baseMinDim * lbl.strokeRatio).coerceIn(14f, 64f) * scale
                                        val fontSp = (fontPx / density).coerceIn(9f, 48f)
                                        val padXDp = (fontSp * 0.4f).dp
                                        val padYDp = (fontSp * 0.25f).dp
                                        val isSelected = selectedItemId == lbl.id
                                        val pillShape = RoundedCornerShape(6.dp)
                                        Box(
                                            modifier = Modifier
                                                .offset {
                                                    IntOffset(
                                                        (pt.x - fontPx * 0.4f).roundToInt(),
                                                        (pt.y - fontPx * 1.125f).roundToInt(),
                                                    )
                                                }
                                                .onGloballyPositioned { coords ->
                                                    textLabelBounds[lbl.id] = coords.boundsInParent()
                                                }
                                                .clip(pillShape)
                                                .background(Color(0xD214161A))
                                                .then(
                                                    if (isSelected) {
                                                        Modifier.border(1.5.dp, SelectionBlue, pillShape)
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .padding(horizontal = padXDp, vertical = padYDp),
                                        ) {
                                            Text(
                                                text = lbl.text,
                                                style = NoteeStyle().copy(
                                                    fontSize = fontSp.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(lbl.colorArgb),
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }

                                // 4. Numbered rounded-square Step Badges (live preview matching Skia render)
                                annotations.filterIsInstance<ScreenshotAnnotation.StepBadge>().forEach { badge ->
                                    val center = normToScreen(badge.x, badge.y)
                                    val badgePx = ScreenshotAnnotationRenderer.stepBadgeSizePx(baseMinDim, badge.strokeRatio) * scale
                                    val badgeDp = (badgePx / density).coerceIn(18f, 72f)
                                    val label = badge.number.toString()
                                    val badgeW = if (label.length >= 2) badgeDp * 1.24f else badgeDp
                                    val isSelected = selectedItemId == badge.id
                                    val badgeShape = RoundedCornerShape((badgeDp * 0.28f).dp)
                                    val textColor = Color(ScreenshotAnnotationRenderer.contrastingTextColorArgb(badge.colorArgb))
                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                IntOffset(
                                                    (center.x - (badgeW * density) * 0.5f).roundToInt(),
                                                    (center.y - (badgeDp * density) * 0.5f).roundToInt(),
                                                )
                                            }
                                            .size(badgeW.dp, badgeDp.dp)
                                            .shadow(4.dp, badgeShape)
                                            .clip(badgeShape)
                                            .background(Color(badge.colorArgb))
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) SelectionBlue else Color.White.copy(alpha = 0.28f),
                                                shape = badgeShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = NoteeStyle().copy(
                                                fontSize = (badgeDp * (if (label.length >= 2) 0.48f else 0.54f)).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textColor,
                                            ),
                                        )
                                    }
                                }

                                // 5. Interactive selection handles drawn on top of everything
                                val selectedAnn = selectedItemId?.let { id -> annotations.lastOrNull { it.id == id } }
                                if (selectedAnn != null && draftAnnotation == null) {
                                    AnnotationSelectionHandlesOverlay(
                                        ann = selectedAnn,
                                        density = density,
                                        normToScreen = ::normToScreen,
                                    )
                                }
                            }
                        }
                        }
                        if (showBackgroundPanel) {
                            AnnotationBackgroundPanel(
                                spec = backgroundSpec,
                                onSpecChange = { backgroundSpec = it },
                                onPickCustomImage = {
                                    val parentFrame = hostWindow as? java.awt.Frame
                                    editorScope.launch {
                                        val pickedBytes = withContext(Dispatchers.IO) {
                                            pickBackgroundImageBytes(parentFrame)
                                        }
                                        if (pickedBytes != null) {
                                            backgroundSpec = backgroundSpec.copy(
                                                preset = AnnotationBackgroundPreset.CUSTOM,
                                                customImageBytes = pickedBytes,
                                            )
                                        }
                                        runCatching {
                                            onConfigureWindow("Annoter la capture")
                                            parentFrame?.toFront()
                                            parentFrame?.requestFocus()
                                        }
                                    }
                                },
                                onClose = { showBackgroundPanel = false },
                                modifier = Modifier.fillMaxHeight(),
                            )
                        }
                    }

                    // Inline text input bar when TEXT tool is placed or double-clicked to edit
                    pendingTextPos?.let { pos ->
                        val editId = editingTextId
                        fun commitPendingText() {
                            val trimmed = pendingTextValue.trim()
                            if (editId != null) {
                                val idx = annotations.indexOfLast { it.id == editId }
                                if (idx >= 0) {
                                    if (trimmed.isBlank()) {
                                        pushUndoSnapshot(annotations.toList())
                                        annotations.removeAt(idx)
                                        textLabelBounds.remove(editId)
                                        selectedItemId = null
                                    } else {
                                        val cur = annotations[idx] as? ScreenshotAnnotation.TextLabel
                                        if (cur != null && cur.text != trimmed) {
                                            pushUndoSnapshot(annotations.toList())
                                            annotations[idx] = cur.copy(text = trimmed)
                                        }
                                    }
                                }
                            } else if (trimmed.isNotBlank()) {
                                val id = nextItemId++
                                pushUndoSnapshot(annotations.toList())
                                annotations.add(
                                    ScreenshotAnnotation.TextLabel(
                                        x = pos.x,
                                        y = pos.y,
                                        text = trimmed,
                                        colorArgb = activeColorArgb,
                                        strokeRatio = activeStrokeSize.strokeRatioFor(AnnotationTool.TEXT),
                                        id = id,
                                    )
                                )
                                selectedItemId = id
                            }
                            editingTextId = null
                            pendingTextPos = null
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Notee.colors.insetBg)
                                    .border(1.dp, Notee.colors.accent, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                if (pendingTextValue.isEmpty()) {
                                    Text("Texte à ajouter…", style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textFaded))
                                }
                                BasicTextField(
                                    value = pendingTextValue,
                                    onValueChange = { pendingTextValue = it },
                                    singleLine = true,
                                    textStyle = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                                    cursorBrush = SolidColor(Notee.colors.accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown &&
                                                (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                            ) {
                                                commitPendingText()
                                                true
                                            } else false
                                        },
                                )
                            }
                            SmallActionChip(if (editId != null) "Mettre à jour" else "Ajouter", isActive = true) { commitPendingText() }
                            SmallActionChip("Annuler", isActive = false) {
                                editingTextId = null
                                pendingTextPos = null
                            }
                        }
                    }

                    WindowDraggableArea(modifier = Modifier.fillMaxWidth().height(10.dp))
                    val selectedForHint = selectedItemId?.let { id -> annotations.lastOrNull { it.id == id } }
                    val footerHint = when {
                        selectedForHint is ScreenshotAnnotation.Arrow ->
                            "Points bleus : extrémités · Point central : courber · Couleur/épaisseur en direct · Suppr"
                        selectedForHint is ScreenshotAnnotation.Rectangle ||
                            selectedForHint is ScreenshotAnnotation.Highlight ||
                            selectedForHint is ScreenshotAnnotation.Blur ||
                            selectedForHint is ScreenshotAnnotation.ImageOverlay ->
                            "Glisser pour déplacer · Coins pour redimensionner · Suppr pour retirer"
                        selectedForHint is ScreenshotAnnotation.TextLabel ->
                            "Glisser pour déplacer · Double-clic pour modifier le texte · Suppr"
                        selectedForHint != null ->
                            "Glisser pour déplacer · Couleur/épaisseur en direct · Suppr pour retirer"
                        activeTool == AnnotationTool.HIGHLIGHT -> {
                            val altKey = if (PlatformUtil.current == Platform.MacOS) "⌥ Option" else "Alt"
                            "Glissez pour surligner (hauteur auto sur le texte) · Double-clic : mot · $altKey : rectangle libre"
                        }
                        activeTool == AnnotationTool.STEP_BADGE -> "Cliquez pour placer un numéro (1, 2, 3…)"
                        else -> "${annotations.size} élément(s) · ⌘V pour coller une image"
                    }
                    AnnotationEditorFooter(
                        hint = footerHint,
                        isApplying = isApplying,
                        isSavingToFile = isSavingToFile,
                        justSavedToFile = justSavedToFile,
                        onSaveToFile = ::saveCurrentImageToFile,
                        onDismiss = onDismiss,
                        onApply = ::applyCurrentImage,
                        dragWrapper = { content ->
                            WindowDraggableArea(modifier = Modifier.weight(1f)) {
                                content()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    WindowDraggableArea(modifier = Modifier.fillMaxWidth().height(12.dp))
                }
            }
        }
    }
}

internal enum class AnnotationToolbarPopover {
    COLOR,
    STROKE,
}

internal data class AnnotationColorSwatch(
    val argb: Int,
    val labelFr: String,
)

internal val ANNOTATION_COLOR_PALETTE = listOf(
    AnnotationColorSwatch(0xFF1C1C1E.toInt(), "Noir"),
    AnnotationColorSwatch(0xFFE53935.toInt(), "Rouge"),
    AnnotationColorSwatch(0xFFFF9500.toInt(), "Orange"),
    AnnotationColorSwatch(0xFFFFD60A.toInt(), "Jaune"),
    AnnotationColorSwatch(0xFF34C759.toInt(), "Vert"),
    AnnotationColorSwatch(0xFF2AC7B8.toInt(), "Turquoise"),
    AnnotationColorSwatch(0xFF0A84FF.toInt(), "Bleu"),
    AnnotationColorSwatch(0xFF8E5CF6.toInt(), "Violet"),
    AnnotationColorSwatch(0xFFFF2D6F.toInt(), "Rose"),
    AnnotationColorSwatch(0xFFFFFFFF.toInt(), "Blanc"),
)

private val ToolbarButtonHeight = 30.dp
private val ToolbarButtonCorner = 7.dp
private val PopoverShadowStart = 14.dp
private val PopoverShadowTop = 8.dp
private val PopoverShadowEnd = 14.dp
private val PopoverShadowBottom = 18.dp
private val PopoverGap = 6.dp
private val PopoverWindowMargin = 8.dp

private fun strokeLineWidthDp(preset: AnnotationStrokeSize): Dp = when (preset) {
    AnnotationStrokeSize.THIN -> 1.6.dp
    AnnotationStrokeSize.MEDIUM -> 2.6.dp
    AnnotationStrokeSize.THICK -> 3.8.dp
    AnnotationStrokeSize.EXTRA -> 5.0.dp
}

@Composable
internal fun AnnotationEditorToolbar(
    activeTool: AnnotationTool,
    onSelectTool: (AnnotationTool) -> Unit,
    activeStrokeSize: AnnotationStrokeSize,
    onSelectStrokeSize: (AnnotationStrokeSize) -> Unit,
    activeColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onAddScreenshot: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCrop: () -> Unit,
    dragArea: @Composable RowScope.() -> Unit = {
        Box(modifier = Modifier.weight(1f).height(30.dp)) {
            AnnotationDragHandlePill()
        }
    },
    initialOpenPopover: AnnotationToolbarPopover? = null,
    isBackgroundPanelOpen: Boolean = false,
    hasActiveBackground: Boolean = false,
    onToggleBackgroundPanel: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var openPopover by remember { mutableStateOf(initialOpenPopover) }
    var lastDismissAtNanos by remember { mutableLongStateOf(0L) }
    var lastDismissedPopover by remember { mutableStateOf<AnnotationToolbarPopover?>(null) }
    var showCustomColorPicker by remember { mutableStateOf(false) }

    fun closePopover() {
        openPopover = null
        showCustomColorPicker = false
        lastDismissedPopover = null
    }

    fun dismissPopover() {
        lastDismissedPopover = openPopover
        openPopover = null
        showCustomColorPicker = false
        lastDismissAtNanos = System.nanoTime()
    }

    fun togglePopover(target: AnnotationToolbarPopover) {
        val elapsedMs = (System.nanoTime() - lastDismissAtNanos) / 1_000_000L
        if (openPopover == target) {
            dismissPopover()
        } else if (target != lastDismissedPopover || elapsedMs >= 180L || lastDismissAtNanos == 0L) {
            if (target != AnnotationToolbarPopover.COLOR) {
                showCustomColorPicker = false
            }
            openPopover = target
            lastDismissedPopover = null
        }
    }

    val buttonShape = RoundedCornerShape(ToolbarButtonCorner)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: direct flat square-rounded tool buttons (base UI) + background & add capture
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateSelect,
                tooltip = "Sélectionner / Déplacer",
                isActive = activeTool == AnnotationTool.SELECT,
                testTag = "annotation_tool_SELECT",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.SELECT)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotatePen,
                tooltip = "Dessiner (main levée)",
                isActive = activeTool == AnnotationTool.FREEHAND,
                testTag = "annotation_tool_FREEHAND",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.FREEHAND)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateArrow,
                tooltip = "Flèche",
                isActive = activeTool == AnnotationTool.ARROW,
                testTag = "annotation_tool_ARROW",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.ARROW)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateRectangle,
                tooltip = "Cadre",
                isActive = activeTool == AnnotationTool.RECTANGLE,
                testTag = "annotation_tool_RECTANGLE",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.RECTANGLE)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateHighlighter,
                tooltip = "Surligner",
                isActive = activeTool == AnnotationTool.HIGHLIGHT,
                testTag = "annotation_tool_HIGHLIGHT",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.HIGHLIGHT)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateBlur,
                tooltip = "Flouter",
                isActive = activeTool == AnnotationTool.BLUR,
                testTag = "annotation_tool_BLUR",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.BLUR)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateText,
                tooltip = "Texte",
                isActive = activeTool == AnnotationTool.TEXT,
                testTag = "annotation_tool_TEXT",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.TEXT)
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateStepBadge,
                tooltip = "Numéros (1, 2, 3…)",
                isActive = activeTool == AnnotationTool.STEP_BADGE,
                testTag = "annotation_tool_STEP_BADGE",
                onClick = {
                    closePopover()
                    onSelectTool(AnnotationTool.STEP_BADGE)
                },
            )

            ToolbarVerticalDivider()

            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateBackground,
                tooltip = "Arrière-plan & effets",
                isActive = isBackgroundPanelOpen || hasActiveBackground,
                testTag = "annotation_tool_BACKGROUND",
                onClick = {
                    closePopover()
                    onToggleBackgroundPanel()
                },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateAddCapture,
                tooltip = "Ajouter une capture (ou ⌘V)",
                isActive = false,
                testTag = "annotation_tool_ADD_CAPTURE",
                onClick = {
                    closePopover()
                    onAddScreenshot()
                },
            )
        }

        // Center: draggable handle area for moving the undecorated editor window
        dragArea()

        // Right: Stroke dropdown + Color dropdown + Undo / Redo / Crop
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            // 1. Stroke thickness dropdown (base UI shape)
            Box {
                val strokeOpen = openPopover == AnnotationToolbarPopover.STROKE
                val hover = remember { MutableInteractionSource() }
                val isHovered by hover.collectIsHoveredAsState()
                val trigger: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .height(ToolbarButtonHeight)
                            .clip(buttonShape)
                            .background(
                                when {
                                    strokeOpen -> Notee.colors.accent.copy(alpha = 0.14f)
                                    isHovered -> Notee.colors.menuLit
                                    else -> Notee.colors.insetBg
                                }
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (strokeOpen) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border,
                                shape = buttonShape,
                            )
                            .hoverable(hover)
                            .testTag("annotation_stroke_pill")
                            .clickable { togglePopover(AnnotationToolbarPopover.STROKE) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(start = 8.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StrokeLineGlyph(
                            preset = activeStrokeSize,
                            color = if (strokeOpen) Notee.colors.accent else Notee.colors.text,
                            modifier = Modifier.size(16.dp),
                        )
                        Icon(
                            imageVector = CapturePopoverIcons.AnnotateChevronDown,
                            contentDescription = null,
                            tint = if (strokeOpen) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                if (strokeOpen) {
                    trigger()
                } else {
                    NoteeTooltip(labelResourceId = null, label = "Épaisseur : ${activeStrokeSize.labelFr}") { trigger() }
                }

                if (strokeOpen) {
                    AnnotationFloatingPopover(onDismissRequest = ::dismissPopover) {
                        AnnotationStrokePopoverContent(
                            activeStrokeSize = activeStrokeSize,
                            onSelectStrokeSize = { preset ->
                                onSelectStrokeSize(preset)
                                closePopover()
                            },
                        )
                    }
                }
            }

            // 2. Color dropdown (base UI shape)
            Box {
                val colorOpen = openPopover == AnnotationToolbarPopover.COLOR
                val hover = remember { MutableInteractionSource() }
                val isHovered by hover.collectIsHoveredAsState()
                val trigger: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .height(ToolbarButtonHeight)
                            .clip(buttonShape)
                            .background(
                                when {
                                    colorOpen -> Notee.colors.accent.copy(alpha = 0.14f)
                                    isHovered -> Notee.colors.menuLit
                                    else -> Notee.colors.insetBg
                                }
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (colorOpen) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border,
                                shape = buttonShape,
                            )
                            .hoverable(hover)
                            .testTag("annotation_color_pill")
                            .clickable { togglePopover(AnnotationToolbarPopover.COLOR) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(start = 7.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(activeColorArgb))
                                .border(0.75.dp, swatchBorderColor(activeColorArgb), CircleShape),
                        )
                        Icon(
                            imageVector = CapturePopoverIcons.AnnotateChevronDown,
                            contentDescription = null,
                            tint = if (colorOpen) Notee.colors.accent else Notee.colors.textMuted,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                if (colorOpen) {
                    trigger()
                } else {
                    NoteeTooltip(labelResourceId = null, label = "Couleur") { trigger() }
                }

                if (colorOpen) {
                    val palette = LocalCustomColorPalette.current
                    AnnotationFloatingPopover(onDismissRequest = ::dismissPopover) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            AnnotationColorPopoverContent(
                                activeColorArgb = activeColorArgb,
                                isCustomOpen = showCustomColorPicker,
                                onSelectColor = { argb ->
                                    onSelectColor(argb)
                                    closePopover()
                                },
                                onToggleCustomPicker = {
                                    showCustomColorPicker = !showCustomColorPicker
                                },
                                savedCustomColors = palette.colors,
                                onRemoveCustomColor = palette.removeColor,
                            )
                            if (showCustomColorPicker) {
                                AnnotationCustomColorPickerCard(
                                    initialColorArgb = activeColorArgb,
                                    onColorChange = onSelectColor,
                                    onConfirm = {
                                        palette.addColor(argbToHex(activeColorArgb))
                                        closePopover()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            ToolbarVerticalDivider()

            // History & crop action icons
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                AnnotationToolIconButton(
                    icon = CapturePopoverIcons.AnnotateUndo,
                    tooltip = "Annuler (⌘Z)",
                    isActive = false,
                    enabled = canUndo,
                    onClick = {
                        closePopover()
                        onUndo()
                    },
                )
                AnnotationToolIconButton(
                    icon = CapturePopoverIcons.AnnotateRedo,
                    tooltip = "Rétablir (⇧⌘Z)",
                    isActive = false,
                    enabled = canRedo,
                    onClick = {
                        closePopover()
                        onRedo()
                    },
                )
                AnnotationToolIconButton(
                    icon = CapturePopoverIcons.AnnotateCrop,
                    tooltip = "Recadrer / Pivoter",
                    isActive = false,
                    onClick = {
                        closePopover()
                        onCrop()
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolbarVerticalDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(18.dp)
            .background(Notee.colors.borderSoft),
    )
}

@Composable
private fun AnnotationToolIconButton(
    icon: ImageVector,
    tooltip: String,
    isActive: Boolean,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(ToolbarButtonCorner)
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    val bg = when {
        isActive -> Notee.colors.accent.copy(alpha = 0.14f)
        enabled && isHovered -> Notee.colors.menuLit
        else -> Notee.colors.insetBg
    }
    val borderColor = if (isActive) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border
    val tint = when {
        !enabled -> Notee.colors.textFaded.copy(alpha = 0.42f)
        isActive -> Notee.colors.accent
        else -> Notee.colors.text
    }
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(ToolbarButtonHeight)
                .clip(shape)
                .background(bg)
                .border(0.75.dp, borderColor, shape)
                .hoverable(hover)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .then(
                    if (enabled) {
                        Modifier
                            .clickable(onClick = onClick)
                            .pointerHoverIcon(PointerIcon.Hand)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun StrokeLineGlyph(
    preset: AnnotationStrokeSize,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = strokeLineWidthDp(preset).toPx()
        val inset = 2.5.dp.toPx()
        drawLine(
            color = color,
            start = Offset(inset, size.height - inset),
            end = Offset(size.width - inset, inset),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun AnnotationFloatingPopover(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { PopoverGap.roundToPx() }
    val shadowStartPx = with(density) { PopoverShadowStart.roundToPx() }
    val shadowTopPx = with(density) { PopoverShadowTop.roundToPx() }
    val marginPx = with(density) { PopoverWindowMargin.roundToPx() }
    Popup(
        popupPositionProvider = remember(gapPx, shadowStartPx, shadowTopPx, marginPx) {
            AnchoredBelowCenterPlacement(gapPx, shadowStartPx, shadowTopPx, marginPx)
        },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            modifier = Modifier.padding(
                start = PopoverShadowStart,
                top = PopoverShadowTop,
                end = PopoverShadowEnd,
                bottom = PopoverShadowBottom,
            ),
        ) {
            content()
        }
    }
}

private class AnchoredBelowCenterPlacement(
    private val gapPx: Int,
    private val shadowStartPx: Int,
    private val shadowTopPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val visibleWidth = (popupContentSize.width - shadowStartPx * 2).coerceAtLeast(1)
        val desiredX = anchorBounds.left + (anchorBounds.width - visibleWidth) / 2 - shadowStartPx
        val maxX = (windowSize.width - marginPx - visibleWidth - shadowStartPx).coerceAtLeast(marginPx - shadowStartPx)
        val minX = marginPx - shadowStartPx
        val x = desiredX.coerceIn(minX, maxX)
        val y = anchorBounds.bottom + gapPx - shadowTopPx
        return IntOffset(x, y)
    }
}

@Composable
internal fun AnnotationColorPopoverContent(
    activeColorArgb: Int,
    isCustomOpen: Boolean = false,
    onSelectColor: (Int) -> Unit,
    onToggleCustomPicker: () -> Unit,
    hoveredSwatchIndex: Int? = null,
    savedCustomColors: List<String> = emptyList(),
    onRemoveCustomColor: ((String) -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    val builtInHexes = remember { ANNOTATION_COLOR_PALETTE.map { argbToHex(it.argb) }.toSet() }
    val customSwatches = remember(savedCustomColors) {
        savedCustomColors.filterNot { it in builtInHexes }.mapNotNull { hex ->
            hexToArgb(hex)?.let { hex to it }
        }
    }
    val inPalette = ANNOTATION_COLOR_PALETTE.any { it.argb == activeColorArgb } ||
        customSwatches.any { it.second == activeColorArgb }
    Column(
        modifier = Modifier
            .captureWindowShadow(10.dp, Notee.colors.isDark)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ANNOTATION_COLOR_PALETTE.forEachIndexed { index, swatch ->
            val selected = activeColorArgb == swatch.argb
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val showHover = hovered || hoveredSwatchIndex == index
            NoteeTooltip(labelResourceId = null, label = swatch.labelFr) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (showHover) Notee.colors.menuLit else Color.Transparent)
                        .hoverable(interaction)
                        .testTag("annotation_color_swatch_${swatch.labelFr}")
                        .clickable { onSelectColor(swatch.argb) }
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .border(2.dp, swatchRingColor(swatch.argb, Notee.colors.text), CircleShape),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.argb))
                            .border(0.75.dp, swatchBorderColor(swatch.argb), CircleShape),
                    )
                }
            }
        }
        customSwatches.forEach { (hex, argb) ->
            val selected = activeColorArgb == argb
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            NoteeTooltip(labelResourceId = null, label = hex) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (hovered) Notee.colors.menuLit else Color.Transparent)
                        .hoverable(interaction)
                        .pointerInput(hex) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        event.changes.forEach { it.consume() }
                                        onRemoveCustomColor?.invoke(hex)
                                    }
                                }
                            }
                        }
                        .clickable { onSelectColor(argb) }
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .border(2.dp, swatchRingColor(argb, Notee.colors.text), CircleShape),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(0.75.dp, swatchBorderColor(argb), CircleShape),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .width(16.dp)
                .height(1.dp)
                .background(Notee.colors.borderSoft),
        )
        val wheelSelected = !inPalette || isCustomOpen
        val wheelInteraction = remember { MutableInteractionSource() }
        val wheelHovered by wheelInteraction.collectIsHoveredAsState()
        NoteeTooltip(labelResourceId = null, label = "Couleur personnalisée") {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (wheelHovered || isCustomOpen) Notee.colors.menuLit else Color.Transparent)
                    .hoverable(wheelInteraction)
                    .testTag("annotation_color_custom_wheel")
                    .clickable(onClick = onToggleCustomPicker)
                    .pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) {
                if (wheelSelected) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .border(2.dp, Notee.colors.accent.copy(alpha = 0.65f), CircleShape),
                    )
                }
                Canvas(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .border(0.75.dp, Color.Black.copy(alpha = 0.14f), CircleShape),
                ) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFFFF3B30),
                                Color(0xFFFF9500),
                                Color(0xFFFFCC00),
                                Color(0xFF34C759),
                                Color(0xFF2AC7B8),
                                Color(0xFF0A84FF),
                                Color(0xFF8E5CF6),
                                Color(0xFFFF2D6F),
                                Color(0xFFFF3B30),
                            ),
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.85f), Color.Transparent),
                            radius = size.minDimension * 0.5f,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnnotationCustomColorPickerCard(
    initialColorArgb: Int,
    onColorChange: (Int) -> Unit,
    onConfirm: () -> Unit,
) {
    val initHsv = remember(initialColorArgb) { argbToHsv(initialColorArgb) }
    var hue by remember { mutableStateOf(initHsv.first) }
    var sat by remember { mutableStateOf(initHsv.second) }
    var value by remember { mutableStateOf(initHsv.third) }
    var hexText by remember { mutableStateOf(argbToHex(initialColorArgb)) }

    val currentArgb = hsvToArgb(hue, sat, value)
    val shape = RoundedCornerShape(10.dp)

    fun updateFromHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val argb = hsvToArgb(hue, sat, value)
        hexText = argbToHex(argb)
        onColorChange(argb)
    }

    Column(
        modifier = Modifier
            .width(192.dp)
            .captureWindowShadow(10.dp, Notee.colors.isDark)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .padding(10.dp)
            .testTag("annotation_custom_color_picker"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 2D Saturation × Value square
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(0.5.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                .pointerInput(hue) {
                    detectTapGestures { pos ->
                        val s = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        updateFromHsv(hue, s, v)
                    }
                }
                .pointerInput(hue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        updateFromHsv(hue, s, v)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseHue = Color(hsvToArgb(hue, 1f, 1f))
                drawRect(brush = Brush.horizontalGradient(listOf(Color.White, baseHue)))
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val r = 6.dp.toPx()
                val pad = 7.dp.toPx()
                val cx = (sat * size.width).coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
                val cy = ((1f - value) * size.height).coerceIn(pad, (size.height - pad).coerceAtLeast(pad))
                drawCircle(Color.White, radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = r + 1.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            }
        }

        // Rainbow Hue bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(CircleShape)
                .border(0.5.dp, Notee.colors.borderSoft, CircleShape)
                .pointerInput(sat, value) {
                    detectTapGestures { pos ->
                        val h = ((pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        updateFromHsv(h, sat, value)
                    }
                }
                .pointerInput(sat, value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val h = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        updateFromHsv(h, sat, value)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF0000),
                            Color(0xFFFFFF00),
                            Color(0xFF00FF00),
                            Color(0xFF00FFFF),
                            Color(0xFF0000FF),
                            Color(0xFFFF00FF),
                            Color(0xFFFF0000),
                        ),
                    ),
                )
                val r = 5.5.dp.toPx()
                val pad = 6.5.dp.toPx()
                val hx = ((hue / 360f).coerceIn(0f, 1f) * size.width).coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
                drawCircle(Color.White, radius = r, center = Offset(hx, size.height * 0.5f), style = Stroke(2.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.4f), radius = r + 1.dp.toPx(), center = Offset(hx, size.height * 0.5f), style = Stroke(1.dp.toPx()))
            }
        }

        // Preview dot + hex input + OK button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(currentArgb))
                    .border(0.75.dp, swatchBorderColor(currentArgb), CircleShape),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.insetBg)
                    .border(0.75.dp, Notee.colors.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val next = raw.take(7)
                        hexText = next
                        hexToArgb(next)?.let { parsed ->
                            val (nh, ns, nv) = argbToHsv(parsed)
                            hue = nh
                            sat = ns
                            value = nv
                            onColorChange(parsed)
                        }
                    },
                    singleLine = true,
                    textStyle = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.text),
                    cursorBrush = SolidColor(Notee.colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SmallActionChip("OK", isActive = true, onClick = onConfirm)
        }
    }
}

@Composable
internal fun AnnotationStrokePopoverContent(
    activeStrokeSize: AnnotationStrokeSize,
    onSelectStrokeSize: (AnnotationStrokeSize) -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .captureWindowShadow(10.dp, Notee.colors.isDark)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AnnotationStrokeSize.entries.forEach { preset ->
            val selected = activeStrokeSize == preset
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            NoteeTooltip(labelResourceId = null, label = preset.labelFr) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            when {
                                selected -> Notee.colors.accent.copy(alpha = 0.16f)
                                hovered -> Notee.colors.menuLit
                                else -> Color.Transparent
                            }
                        )
                        .border(
                            width = 0.75.dp,
                            color = if (selected) Notee.colors.accent.copy(alpha = 0.55f) else Color.Transparent,
                            shape = RoundedCornerShape(7.dp),
                        )
                        .hoverable(interaction)
                        .testTag("annotation_stroke_${preset.name}")
                        .clickable { onSelectStrokeSize(preset) }
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    StrokeLineGlyph(
                        preset = preset,
                        color = if (selected) Notee.colors.accent else Notee.colors.text,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnnotationDragHandlePill(modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (maxWidth >= 52.dp) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Notee.colors.border),
            )
        }
    }
}

@Composable
internal fun AnnotationEditorFooter(
    hint: String,
    isApplying: Boolean,
    isSavingToFile: Boolean,
    justSavedToFile: Boolean,
    onSaveToFile: () -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    dragWrapper: @Composable RowScope.(@Composable () -> Unit) -> Unit = { content ->
        Box(modifier = Modifier.weight(1f)) { content() }
    },
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dragWrapper {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 26.dp)
                    .padding(end = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = hint,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoteeTooltip(
                labelResourceId = null,
                label = "Enregistrer sur l'ordinateur (⌘S)",
            ) {
                CapturePillButton(
                    label = when {
                        isSavingToFile -> "Enregistrement…"
                        justSavedToFile -> "Enregistré"
                        else -> "Enregistrer…"
                    },
                    icon = ActionbarIconPack.Download,
                    iconSize = 13.dp,
                    spacing = 5.dp,
                    cornerRadius = 6.dp,
                    enabled = !isApplying && !isSavingToFile,
                    backgroundColor = if (justSavedToFile) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg,
                    hoverBackgroundColor = if (justSavedToFile) Notee.colors.accent.copy(alpha = 0.20f) else Notee.colors.menuLit,
                    borderColor = if (justSavedToFile) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border,
                    contentColor = if (justSavedToFile) Notee.colors.accent else Notee.colors.text,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                    onClick = onSaveToFile,
                )
            }
            SmallActionChip("Fermer", isActive = false, onClick = onDismiss)
            SmallActionChip(if (isApplying) "Rendu…" else "Appliquer", isActive = true, onClick = onApply)
        }
    }
}

internal fun computeForegroundBounds(
    baseW: Float,
    baseH: Float,
    annotations: List<ScreenshotAnnotation>,
): WorldBounds {
    var minX = 0f
    var minY = 0f
    var maxX = baseW
    var maxY = baseH
    val minDim = min(baseW, baseH)
    for (ann in annotations) {
        when (ann) {
            is ScreenshotAnnotation.ImageOverlay -> {
                minX = min(minX, min(ann.left, ann.right) * baseW)
                minY = min(minY, min(ann.top, ann.bottom) * baseH)
                maxX = max(maxX, max(ann.left, ann.right) * baseW)
                maxY = max(maxY, max(ann.top, ann.bottom) * baseH)
            }
            is ScreenshotAnnotation.StepBadge -> {
                val half = ScreenshotAnnotationRenderer.stepBadgeSizePx(minDim, ann.strokeRatio) * 0.6f
                minX = min(minX, ann.x * baseW - half)
                minY = min(minY, ann.y * baseH - half)
                maxX = max(maxX, ann.x * baseW + half)
                maxY = max(maxY, ann.y * baseH + half)
            }
            else -> Unit
        }
    }
    return WorldBounds(minX, minY, maxX, maxY)
}

internal fun computeMontageWorldBounds(
    baseW: Float,
    baseH: Float,
    annotations: List<ScreenshotAnnotation>,
    extraWorkspaceMargin: Boolean,
    backgroundSpec: AnnotationBackgroundSpec = AnnotationBackgroundSpec(),
): WorldBounds {
    val fg = computeForegroundBounds(baseW, baseH, annotations)
    if (backgroundSpec.isEnabled) {
        val bgLayout = computeAnnotationBackgroundLayout(fg.width, fg.height, backgroundSpec)
        val left = fg.minX - bgLayout.contentLeft
        val top = fg.minY - bgLayout.contentTop
        val pad = min(bgLayout.canvasW, bgLayout.canvasH) * 0.035f
        return WorldBounds(
            minX = left - pad,
            minY = top - pad,
            maxX = left + bgLayout.canvasW + pad,
            maxY = top + bgLayout.canvasH + pad,
        )
    }
    val spanW = fg.width
    val spanH = fg.height
    val padX = if (extraWorkspaceMargin) spanW * 0.14f else spanW * 0.03f
    val padY = if (extraWorkspaceMargin) spanH * 0.10f else spanH * 0.03f
    return WorldBounds(fg.minX - padX, fg.minY - padY, fg.maxX + padX, fg.maxY + padY)
}

private fun pickBackgroundImageBytes(parentFrame: java.awt.Frame?): ByteArray? = runCatching {
    val dialog = java.awt.FileDialog(parentFrame, "Choisir une image de fond", java.awt.FileDialog.LOAD)
    dialog.setFilenameFilter { _, name ->
        val lower = name.lowercase()
        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")
    }
    dialog.isVisible = true
    val fileName = dialog.file ?: return@runCatching null
    val dir = dialog.directory ?: return@runCatching null
    val file = File(dir, fileName)
    if (file.isFile) file.readBytes().takeIf { it.isNotEmpty() } else null
}.getOrNull()

private fun readSystemClipboardImageAsPng(): ByteArray? = runCatching {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    if (!clipboard.isDataFlavorAvailable(DataFlavor.imageFlavor)) return null
    val awtImg = clipboard.getData(DataFlavor.imageFlavor) as? java.awt.Image ?: return null
    val w = awtImg.getWidth(null)
    val h = awtImg.getHeight(null)
    if (w <= 0 || h <= 0) return null
    val buffered = if (awtImg is BufferedImage) {
        awtImg
    } else {
        BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { out ->
            val g = out.createGraphics()
            g.drawImage(awtImg, 0, 0, null)
            g.dispose()
        }
    }
    ByteArrayOutputStream().use { baos ->
        ImageIO.write(buffered, "png", baos)
        baos.toByteArray().takeIf { it.isNotEmpty() }
    }
}.getOrNull()

private fun makeAnnotation(
    tool: AnnotationTool,
    sx: Float,
    sy: Float,
    ex: Float,
    ey: Float,
    colorArgb: Int,
    strokeSize: AnnotationStrokeSize,
    id: Long,
): ScreenshotAnnotation {
    val ratio = strokeSize.strokeRatioFor(tool)
    return when (tool) {
        AnnotationTool.FREEHAND -> ScreenshotAnnotation.Freehand(
            points = listOf(FreehandPoint(sx, sy)),
            colorArgb = colorArgb,
            strokeRatio = ratio,
            id = id,
        )
        AnnotationTool.ARROW -> ScreenshotAnnotation.Arrow(sx, sy, ex, ey, colorArgb, strokeRatio = ratio, id = id)
        AnnotationTool.RECTANGLE -> ScreenshotAnnotation.Rectangle(sx, sy, ex, ey, colorArgb, strokeRatio = ratio, id = id)
        AnnotationTool.HIGHLIGHT -> ScreenshotAnnotation.Highlight(sx, sy, ex, ey, colorArgb, strokeRatio = ratio, id = id)
        AnnotationTool.BLUR -> ScreenshotAnnotation.Blur(sx, sy, ex, ey, colorArgb, strokeRatio = ratio, id = id)
        AnnotationTool.TEXT -> ScreenshotAnnotation.TextLabel(sx, sy, "", colorArgb, strokeRatio = ratio, id = id)
        AnnotationTool.STEP_BADGE -> ScreenshotAnnotation.StepBadge(id, sx, sy, 1, colorArgb, strokeRatio = ratio)
        AnnotationTool.SELECT -> ScreenshotAnnotation.Rectangle(sx, sy, ex, ey, colorArgb, strokeRatio = ratio, id = id)
    }
}

private fun updateAnnotationEnd(ann: ScreenshotAnnotation, ex: Float, ey: Float): ScreenshotAnnotation = when (ann) {
    is ScreenshotAnnotation.Freehand -> {
        val last = ann.points.lastOrNull()
        val dx = if (last != null) ex - last.x else 1f
        val dy = if (last != null) ey - last.y else 1f
        if (dx * dx + dy * dy < 0.0015f * 0.0015f) {
            ann
        } else {
            ann.copy(points = ann.points + FreehandPoint(ex, ey))
        }
    }
    is ScreenshotAnnotation.Arrow -> ann.copy(endX = ex, endY = ey)
    is ScreenshotAnnotation.Rectangle -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.Highlight -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.Blur -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.TextLabel,
    is ScreenshotAnnotation.StepBadge,
    is ScreenshotAnnotation.ImageOverlay -> ann
}

@Composable
internal fun AnnotationSelectionHandlesOverlay(
    ann: ScreenshotAnnotation,
    density: Float,
    normToScreen: (Float, Float) -> Offset,
) {
    when (ann) {
        is ScreenshotAnnotation.Arrow -> {
            val s = normToScreen(ann.startX, ann.startY)
            val e = normToScreen(ann.endX, ann.endY)
            val (mx, my) = ann.curveMidpoint()
            val m = normToScreen(mx, my)
            HandleDot(center = s, density = density, sizeDp = 13f, fillColor = SelectionBlue)
            HandleDot(center = m, density = density, sizeDp = 13f, fillColor = Color(ann.colorArgb))
            HandleDot(center = e, density = density, sizeDp = 13f, fillColor = SelectionBlue)
        }
        is ScreenshotAnnotation.Rectangle -> BoxCornerHandles(ann.left, ann.top, ann.right, ann.bottom, density, normToScreen)
        is ScreenshotAnnotation.Highlight -> BoxCornerHandles(ann.left, ann.top, ann.right, ann.bottom, density, normToScreen)
        is ScreenshotAnnotation.Blur -> BoxCornerHandles(ann.left, ann.top, ann.right, ann.bottom, density, normToScreen)
        is ScreenshotAnnotation.ImageOverlay -> Unit // Drawn next to the overlay box above
        is ScreenshotAnnotation.Freehand,
        is ScreenshotAnnotation.TextLabel,
        is ScreenshotAnnotation.StepBadge -> Unit
    }
}

@Composable
private fun BoxCornerHandles(
    rawL: Float,
    rawT: Float,
    rawR: Float,
    rawB: Float,
    density: Float,
    normToScreen: (Float, Float) -> Offset,
) {
    val tl = normToScreen(min(rawL, rawR), min(rawT, rawB))
    val br = normToScreen(max(rawL, rawR), max(rawT, rawB))
    listOf(
        Offset(tl.x, tl.y),
        Offset(br.x, tl.y),
        Offset(tl.x, br.y),
        Offset(br.x, br.y),
    ).forEach { pt ->
        HandleDot(center = pt, density = density, sizeDp = 11f, fillColor = Color.White, borderColor = SelectionBlue)
    }
}

@Composable
private fun HandleDot(
    center: Offset,
    density: Float,
    sizeDp: Float,
    fillColor: Color,
    borderColor: Color = Color.White,
) {
    val halfPx = sizeDp * density * 0.5f
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (center.x - halfPx).roundToInt(),
                    (center.y - halfPx).roundToInt(),
                )
            }
            .size(sizeDp.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(fillColor)
            .border(2.dp, borderColor, CircleShape)
            .pointerHoverIcon(PointerIcon.Hand),
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPreviewAnnotation(
    ann: ScreenshotAnnotation,
    isSelected: Boolean,
    density: Float,
    baseW: Float,
    baseH: Float,
    baseMinDim: Float,
    scale: Float,
    originX: Float,
    originY: Float,
) {
    fun sx(nx: Float) = originX + nx * baseW * scale
    fun sy(ny: Float) = originY + ny * baseH * scale
    val scaledMinDim = baseMinDim * scale

    when (ann) {
        is ScreenshotAnnotation.Rectangle -> {
            val l = sx(min(ann.left, ann.right))
            val t = sy(min(ann.top, ann.bottom))
            val r = sx(max(ann.left, ann.right))
            val b = sy(max(ann.top, ann.bottom))
            val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(1.5f, 32f)
            drawRoundRect(
                color = Color(ann.colorArgb),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                cornerRadius = CornerRadius(6f, 6f),
                style = Stroke(strokeW),
            )
            if (isSelected) {
                drawRect(
                    color = SelectionBlue,
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                    style = Stroke(1.5f * density),
                )
            }
        }
        is ScreenshotAnnotation.Highlight -> {
            val l = sx(min(ann.left, ann.right))
            val t = sy(min(ann.top, ann.bottom))
            val r = sx(max(ann.left, ann.right))
            val b = sy(max(ann.top, ann.bottom))
            val cr = (min(r - l, b - t) * 0.22f).coerceIn(3f * density, 14f * density)
            drawRoundRect(
                color = Color(ann.colorArgb).copy(alpha = 0.40f),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                cornerRadius = CornerRadius(cr, cr),
            )
            if (isSelected) {
                drawRect(
                    color = SelectionBlue,
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                    style = Stroke(1.5f * density),
                )
            }
        }
        is ScreenshotAnnotation.Blur -> {
            val l = sx(min(ann.left, ann.right))
            val t = sy(min(ann.top, ann.bottom))
            val r = sx(max(ann.left, ann.right))
            val b = sy(max(ann.top, ann.bottom))
            drawRect(Color(0x88333842), Offset(l, t), Size(r - l, b - t))
            drawRect(
                color = if (isSelected) SelectionBlue else Color.White.copy(alpha = 0.55f),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                style = Stroke(if (isSelected) 1.5f * density else 1.5f),
            )
        }
        is ScreenshotAnnotation.Freehand -> {
            val pts = ann.points
            if (pts.isNotEmpty()) {
                val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(2f, 34f)
                if (pts.size == 1) {
                    if (isSelected) {
                        drawCircle(
                            color = SelectionHaloBlue.copy(alpha = 0.42f),
                            radius = (strokeW + 8f * density) * 0.5f,
                            center = Offset(sx(pts[0].x), sy(pts[0].y)),
                        )
                    }
                    drawCircle(
                        color = Color(ann.colorArgb),
                        radius = strokeW * 0.5f,
                        center = Offset(sx(pts[0].x), sy(pts[0].y)),
                    )
                } else {
                    val path = Path().apply {
                        moveTo(sx(pts[0].x), sy(pts[0].y))
                        if (pts.size == 2) {
                            lineTo(sx(pts[1].x), sy(pts[1].y))
                        } else {
                            for (i in 1 until pts.lastIndex) {
                                val cx = sx(pts[i].x)
                                val cy = sy(pts[i].y)
                                val nx = sx(pts[i + 1].x)
                                val ny = sy(pts[i + 1].y)
                                quadraticTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
                            }
                            lineTo(sx(pts.last().x), sy(pts.last().y))
                        }
                    }
                    if (isSelected) {
                        drawPath(
                            path = path,
                            color = SelectionHaloBlue.copy(alpha = 0.42f),
                            style = Stroke(
                                width = strokeW + 8f * density,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                    drawPath(
                        path = path,
                        color = Color(ann.colorArgb),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
        is ScreenshotAnnotation.Arrow -> {
            val x0 = sx(ann.startX)
            val y0 = sy(ann.startY)
            val x1 = sx(ann.endX)
            val y1 = sy(ann.endY)
            val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(2f, 34f)
            val shaftPath = Path()
            val angle: Double
            if (ann.controlX != null && ann.controlY != null) {
                val cx = sx(ann.controlX)
                val cy = sy(ann.controlY)
                shaftPath.moveTo(x0, y0)
                shaftPath.quadraticTo(cx, cy, x1, y1)
                val tx = x1 - cx
                val ty = y1 - cy
                angle = if (tx * tx + ty * ty < 1e-4f) {
                    atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                } else {
                    atan2(ty.toDouble(), tx.toDouble())
                }
            } else {
                shaftPath.moveTo(x0, y0)
                shaftPath.lineTo(x1, y1)
                angle = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
            }

            val head = max(14f, strokeW * 3.5f)
            val spread = Math.toRadians(28.0)
            val p1 = Offset((x1 - head * cos(angle - spread)).toFloat(), (y1 - head * sin(angle - spread)).toFloat())
            val p2 = Offset((x1 - head * cos(angle + spread)).toFloat(), (y1 - head * sin(angle + spread)).toFloat())
            val headPath = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(x1, y1)
                lineTo(p2.x, p2.y)
            }

            if (isSelected) {
                val haloStroke = Stroke(
                    width = strokeW + 8f * density,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                drawPath(shaftPath, color = SelectionHaloBlue.copy(alpha = 0.48f), style = haloStroke)
                drawPath(headPath, color = SelectionHaloBlue.copy(alpha = 0.48f), style = haloStroke)
            }
            val arrowStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(shaftPath, color = Color(ann.colorArgb), style = arrowStroke)
            drawPath(headPath, color = Color(ann.colorArgb), style = arrowStroke)
        }
        is ScreenshotAnnotation.TextLabel,
        is ScreenshotAnnotation.StepBadge,
        is ScreenshotAnnotation.ImageOverlay -> Unit
    }
}
