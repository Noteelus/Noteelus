package com.melanoxy.noteelus.ui.capture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.capture.AnnotationStrokeSize
import com.melanoxy.noteelus.data.capture.AnnotationTool
import com.melanoxy.noteelus.data.capture.FreehandPoint
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotation
import com.melanoxy.noteelus.data.capture.ScreenshotAnnotationRenderer
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.vault.VaultState
import com.melanoxy.noteelus.ui.components.fileKit.core.FileKitPlatformSettings
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.ui.components.items.mediaEditor.MediaEditorSource
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Download
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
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

private data class WorldBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
}

private enum class OverlayDragMode {
    MOVE_OVERLAY,
    RESIZE_TL,
    RESIZE_TR,
    RESIZE_BL,
    RESIZE_BR,
    MOVE_BADGE,
}

private data class ActiveItemDrag(
    val annotationId: Long,
    val mode: OverlayDragMode,
    val startNorm: Offset,
    val origLeft: Float,
    val origTop: Float,
    val origRight: Float,
    val origBottom: Float,
    val aspectRatio: Float,
)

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
        Window(
            onCloseRequest = onDismiss,
            visible = true,
            title = "Éditer la vidéo",
            state = windowState,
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
                        screenWidthInDp = 860.dp,
                        screenHeightInDp = 620.dp,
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
    val redoStack = remember(imageArtifact) { mutableStateListOf<ScreenshotAnnotation>() }
    val overlayBitmaps = remember(imageArtifact) { mutableStateMapOf<Long, ImageBitmap>() }
    var nextItemId by remember(imageArtifact) { mutableLongStateOf(1L) }

    var activeTool by remember { mutableStateOf(AnnotationTool.ARROW) }
    var activeStrokeSize by remember { mutableStateOf(AnnotationStrokeSize.MEDIUM) }
    var activeColorArgb by remember { mutableStateOf(0xFFE53935.toInt()) }
    var selectedItemId by remember(imageArtifact) { mutableStateOf<Long?>(null) }
    var draftAnnotation by remember { mutableStateOf<ScreenshotAnnotation?>(null) }
    var activeItemDrag by remember { mutableStateOf<ActiveItemDrag?>(null) }
    var lockedWorldBounds by remember { mutableStateOf<WorldBounds?>(null) }
    var pendingTextPos by remember { mutableStateOf<Offset?>(null) }
    var pendingTextValue by remember { mutableStateOf("") }
    var showCropRotate by remember { mutableStateOf(false) }
    var cropInputBytes by remember(imageArtifact) { mutableStateOf<ByteArray?>(null) }
    var isApplying by remember(imageArtifact) { mutableStateOf(false) }
    var isSavingToFile by remember(imageArtifact) { mutableStateOf(false) }
    var justSavedToFile by remember(imageArtifact) { mutableStateOf(false) }
    var hostWindow by remember(imageArtifact) { mutableStateOf<java.awt.Window?>(null) }
    val editorScope = rememberCoroutineScope()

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
        val parentWin = hostWindow
        editorScope.launch {
            try {
                val rendered = withContext(Dispatchers.Default) {
                    val baked = ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns)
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
        editorScope.launch {
            val result = withContext(Dispatchers.Default) {
                val baked = ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns)
                val dims = runCatching { SkiaImage.makeFromEncoded(baked).use { it.width to it.height } }.getOrNull()
                Triple(baked, dims?.first ?: imageArtifact.width, dims?.second ?: imageArtifact.height)
            }
            isApplying = false
            onApplyImage(result.first, result.second, result.third)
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
        annotations.add(overlay)
        redoStack.clear()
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
        val idx = annotations.indexOfLast { ann ->
            (ann is ScreenshotAnnotation.ImageOverlay && ann.id == targetId) ||
                (ann is ScreenshotAnnotation.StepBadge && ann.id == targetId)
        }
        if (idx >= 0) {
            redoStack.add(annotations.removeAt(idx))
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
            if (ev.type != KeyEventType.KeyDown) return@Window false
            when {
                ev.key == Key.Escape -> {
                    when {
                        pendingTextPos != null -> pendingTextPos = null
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
                    if (ev.isShiftPressed) {
                        if (redoStack.isNotEmpty()) annotations.add(redoStack.removeAt(redoStack.lastIndex))
                    } else {
                        if (annotations.isNotEmpty()) redoStack.add(annotations.removeAt(annotations.lastIndex))
                    }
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
                            redoStack.clear()
                            overlayBitmaps.clear()
                            selectedItemId = null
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
                            if (tool != AnnotationTool.SELECT) selectedItemId = null
                        },
                        activeStrokeSize = activeStrokeSize,
                        onSelectStrokeSize = { activeStrokeSize = it },
                        activeColorArgb = activeColorArgb,
                        onSelectColor = { activeColorArgb = it },
                        canUndo = annotations.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        onAddScreenshot = onRequestAddScreenshot,
                        onUndo = {
                            if (annotations.isNotEmpty()) {
                                redoStack.add(annotations.removeAt(annotations.lastIndex))
                                selectedItemId = null
                            }
                        },
                        onRedo = {
                            if (redoStack.isNotEmpty()) {
                                annotations.add(redoStack.removeAt(redoStack.lastIndex))
                            }
                        },
                        onCrop = {
                            if (annotations.isEmpty()) {
                                cropInputBytes = currentPng
                                showCropRotate = true
                            } else if (!isApplying && !isSavingToFile) {
                                isApplying = true
                                val snapshotPng = currentPng
                                val snapshotAnns = annotations.toList()
                                editorScope.launch {
                                    val baked = withContext(Dispatchers.Default) {
                                        ScreenshotAnnotationRenderer.renderToPng(snapshotPng, snapshotAnns)
                                    }
                                    isApplying = false
                                    cropInputBytes = baked
                                    showCropRotate = true
                                }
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

                    // Canvas workspace (supports drawing, step badges, AND multi-screenshot montage!)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp)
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
                            val computedBounds = computeMontageWorldBounds(
                                baseW = baseW,
                                baseH = baseH,
                                annotations = annotations,
                                extraWorkspaceMargin = hasMontageItems || activeTool == AnnotationTool.SELECT || activeTool == AnnotationTool.STEP_BADGE,
                            )
                            val world = lockedWorldBounds ?: computedBounds
                            val scale = min(boxW / world.width, boxH / world.height)
                            val originX = (boxW - world.width * scale) * 0.5f - world.minX * scale
                            val originY = (boxH - world.height * scale) * 0.5f - world.minY * scale

                            fun normToScreen(nx: Float, ny: Float): Offset =
                                Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)

                            fun screenToNorm(sx: Float, sy: Float): Offset =
                                Offset((sx - originX) / (baseW * scale), (sy - originY) / (baseH * scale))

                            val handleHitPx = 14f * density
                            val latestActiveTool by rememberUpdatedState(activeTool)
                            val latestStrokeSize by rememberUpdatedState(activeStrokeSize)
                            val latestColorArgb by rememberUpdatedState(activeColorArgb)
                            val latestSelectedItemId by rememberUpdatedState(selectedItemId)
                            val latestWorld by rememberUpdatedState(world)
                            val latestScale by rememberUpdatedState(scale)
                            val latestOriginX by rememberUpdatedState(originX)
                            val latestOriginY by rememberUpdatedState(originY)

                            fun latestScreenToNorm(sx: Float, sy: Float): Offset =
                                Offset(
                                    (sx - latestOriginX) / (baseW * latestScale),
                                    (sy - latestOriginY) / (baseH * latestScale),
                                )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(imageArtifact, baseW, baseH) {
                                        detectDragGestures(
                                            onDragStart = { startPx ->
                                                val startNorm = latestScreenToNorm(startPx.x, startPx.y)
                                                val curTool = latestActiveTool
                                                if (curTool == AnnotationTool.SELECT) {
                                                    val hit = hitTestMontageItem(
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
                                                    )
                                                    if (hit != null) {
                                                        selectedItemId = hit.annotationId
                                                        lockedWorldBounds = latestWorld
                                                        activeItemDrag = hit.copy(startNorm = startNorm)
                                                    } else {
                                                        selectedItemId = null
                                                    }
                                                    return@detectDragGestures
                                                }
                                                if (curTool == AnnotationTool.TEXT || curTool == AnnotationTool.STEP_BADGE) {
                                                    return@detectDragGestures
                                                }
                                                lockedWorldBounds = latestWorld
                                                draftAnnotation = makeAnnotation(
                                                    tool = curTool,
                                                    sx = startNorm.x,
                                                    sy = startNorm.y,
                                                    ex = startNorm.x,
                                                    ey = startNorm.y,
                                                    colorArgb = latestColorArgb,
                                                    strokeSize = latestStrokeSize,
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                val itemDrag = activeItemDrag
                                                if (itemDrag != null) {
                                                    val curNorm = latestScreenToNorm(change.position.x, change.position.y)
                                                    val dx = curNorm.x - itemDrag.startNorm.x
                                                    val dy = curNorm.y - itemDrag.startNorm.y
                                                    val idx = annotations.indexOfLast { ann ->
                                                        (ann is ScreenshotAnnotation.ImageOverlay && ann.id == itemDrag.annotationId) ||
                                                            (ann is ScreenshotAnnotation.StepBadge && ann.id == itemDrag.annotationId)
                                                    }
                                                    if (idx >= 0) {
                                                        val cur = annotations[idx]
                                                        when {
                                                            cur is ScreenshotAnnotation.StepBadge && itemDrag.mode == OverlayDragMode.MOVE_BADGE -> {
                                                                annotations[idx] = cur.copy(
                                                                    x = itemDrag.origLeft + dx,
                                                                    y = itemDrag.origTop + dy,
                                                                )
                                                            }
                                                            cur is ScreenshotAnnotation.ImageOverlay -> {
                                                                annotations[idx] = applyOverlayDrag(
                                                                    cur = cur,
                                                                    drag = itemDrag,
                                                                    dx = dx,
                                                                    dy = dy,
                                                                    baseW = baseW,
                                                                    baseH = baseH,
                                                                )
                                                            }
                                                        }
                                                    }
                                                    return@detectDragGestures
                                                }
                                                val cur = draftAnnotation ?: return@detectDragGestures
                                                val endNorm = latestScreenToNorm(change.position.x, change.position.y)
                                                draftAnnotation = updateAnnotationEnd(cur, endNorm.x, endNorm.y)
                                            },
                                            onDragEnd = {
                                                if (activeItemDrag != null) {
                                                    activeItemDrag = null
                                                    lockedWorldBounds = null
                                                    return@detectDragGestures
                                                }
                                                draftAnnotation?.let {
                                                    annotations.add(it)
                                                    redoStack.clear()
                                                }
                                                draftAnnotation = null
                                                lockedWorldBounds = null
                                            },
                                            onDragCancel = {
                                                activeItemDrag = null
                                                draftAnnotation = null
                                                lockedWorldBounds = null
                                            },
                                        )
                                    }
                                    .pointerInput(imageArtifact, baseW, baseH) {
                                        detectTapGestures { offset ->
                                            val norm = latestScreenToNorm(offset.x, offset.y)
                                            when (latestActiveTool) {
                                                AnnotationTool.FREEHAND -> {
                                                    annotations.add(
                                                        ScreenshotAnnotation.Freehand(
                                                            points = listOf(FreehandPoint(norm.x, norm.y)),
                                                            colorArgb = latestColorArgb,
                                                            strokeRatio = latestStrokeSize.strokeRatioFor(AnnotationTool.FREEHAND),
                                                        )
                                                    )
                                                    redoStack.clear()
                                                }
                                                AnnotationTool.TEXT -> {
                                                    pendingTextPos = norm
                                                    pendingTextValue = ""
                                                }
                                                AnnotationTool.STEP_BADGE -> {
                                                    val nextNum = (annotations.filterIsInstance<ScreenshotAnnotation.StepBadge>()
                                                        .maxOfOrNull { it.number } ?: 0) + 1
                                                    val id = nextItemId++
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
                                                    redoStack.clear()
                                                }
                                                AnnotationTool.SELECT -> {
                                                    val hit = hitTestMontageItem(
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
                                                    )
                                                    selectedItemId = hit?.annotationId
                                                }
                                                else -> Unit
                                            }
                                        }
                                    },
                            ) {
                                // 1. Base screenshot positioned inside the montage workspace
                                val baseTL = normToScreen(0f, 0f)
                                val baseDrawW = baseW * scale
                                val baseDrawH = baseH * scale
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .offset { IntOffset(baseTL.x.roundToInt(), baseTL.y.roundToInt()) }
                                        .size((baseDrawW / density).dp, (baseDrawH / density).dp),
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

                                // 3. Vector annotations (arrows, rectangles, highlights, blur, text markers)
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val all = annotations.toList() + listOfNotNull(draftAnnotation)
                                    for (ann in all) {
                                        drawPreviewAnnotation(
                                            ann = ann,
                                            baseW = baseW,
                                            baseH = baseH,
                                            baseMinDim = baseMinDim,
                                            scale = scale,
                                            originX = originX,
                                            originY = originY,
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
                                        Box(
                                            modifier = Modifier
                                                .offset {
                                                    IntOffset(
                                                        (pt.x - fontPx * 0.4f).roundToInt(),
                                                        (pt.y - fontPx * 1.125f).roundToInt(),
                                                    )
                                                }
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xD214161A))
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
                                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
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
                            }
                        }
                    }

                    // Inline text input bar when TEXT tool is placed
                    pendingTextPos?.let { pos ->
                        fun commitPendingText() {
                            if (pendingTextValue.isNotBlank()) {
                                annotations.add(
                                    ScreenshotAnnotation.TextLabel(
                                        x = pos.x,
                                        y = pos.y,
                                        text = pendingTextValue.trim(),
                                        colorArgb = activeColorArgb,
                                        strokeRatio = activeStrokeSize.strokeRatioFor(AnnotationTool.TEXT),
                                    )
                                )
                                redoStack.clear()
                            }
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
                            SmallActionChip("Ajouter", isActive = true) { commitPendingText() }
                            SmallActionChip("Annuler", isActive = false) { pendingTextPos = null }
                        }
                    }

                    WindowDraggableArea(modifier = Modifier.fillMaxWidth().height(10.dp))
                    val footerHint = when {
                        selectedItemId != null -> "Glisser pour déplacer · Coins pour redimensionner · Suppr pour retirer"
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
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: selection + drawing tools + step badges + add screenshot
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateSelect,
                tooltip = "Sélectionner / Déplacer",
                isActive = activeTool == AnnotationTool.SELECT,
                onClick = { onSelectTool(AnnotationTool.SELECT) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotatePen,
                tooltip = "Dessiner (main levée)",
                isActive = activeTool == AnnotationTool.FREEHAND,
                onClick = { onSelectTool(AnnotationTool.FREEHAND) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateArrow,
                tooltip = "Flèche",
                isActive = activeTool == AnnotationTool.ARROW,
                onClick = { onSelectTool(AnnotationTool.ARROW) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateRectangle,
                tooltip = "Cadre",
                isActive = activeTool == AnnotationTool.RECTANGLE,
                onClick = { onSelectTool(AnnotationTool.RECTANGLE) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateHighlighter,
                tooltip = "Surligner",
                isActive = activeTool == AnnotationTool.HIGHLIGHT,
                onClick = { onSelectTool(AnnotationTool.HIGHLIGHT) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateBlur,
                tooltip = "Flouter",
                isActive = activeTool == AnnotationTool.BLUR,
                onClick = { onSelectTool(AnnotationTool.BLUR) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateText,
                tooltip = "Texte",
                isActive = activeTool == AnnotationTool.TEXT,
                onClick = { onSelectTool(AnnotationTool.TEXT) },
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateStepBadge,
                tooltip = "Numéros (1, 2, 3…)",
                isActive = activeTool == AnnotationTool.STEP_BADGE,
                onClick = { onSelectTool(AnnotationTool.STEP_BADGE) },
            )

            ToolbarVerticalDivider()

            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateAddCapture,
                tooltip = "Ajouter une capture (ou ⌘V)",
                isActive = false,
                onClick = onAddScreenshot,
            )
        }

        // Center: draggable handle area for moving the undecorated editor window
        dragArea()

        // Right: stroke thickness + color swatches + undo/redo/crop icons
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            // Thickness / size selector (4 progressive dots)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                AnnotationStrokeSize.entries.forEach { preset ->
                    val selected = activeStrokeSize == preset
                    val shape = RoundedCornerShape(7.dp)
                    NoteeTooltip(labelResourceId = null, label = "Épaisseur : ${preset.labelFr}") {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(shape)
                                .background(if (selected) Notee.colors.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .border(
                                    width = if (selected) 0.75.dp else 0.5.dp,
                                    color = if (selected) Notee.colors.accent.copy(alpha = 0.55f) else Color.Transparent,
                                    shape = shape,
                                )
                                .clickable { onSelectStrokeSize(preset) }
                                .pointerHoverIcon(PointerIcon.Hand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(preset.previewDotDp.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Notee.colors.accent else Notee.colors.text.copy(alpha = 0.78f)),
                            )
                        }
                    }
                }
            }

            ToolbarVerticalDivider()

            // Color swatches
            val palette = listOf(
                0xFFE53935.toInt(),
                0xFF2196F3.toInt(),
                0xFF43A047.toInt(),
                0xFFFFC107.toInt(),
                0xFF212121.toInt(),
            )
            palette.forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (activeColorArgb == argb) 2.dp else 1.dp,
                            color = if (activeColorArgb == argb) Notee.colors.text else Notee.colors.borderSoft,
                            shape = CircleShape,
                        )
                        .clickable { onSelectColor(argb) }
                        .pointerHoverIcon(PointerIcon.Hand),
                )
            }

            ToolbarVerticalDivider()

            // History & crop action icons
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateUndo,
                tooltip = "Annuler (⌘Z)",
                isActive = false,
                enabled = canUndo,
                onClick = onUndo,
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateRedo,
                tooltip = "Rétablir (⇧⌘Z)",
                isActive = false,
                enabled = canRedo,
                onClick = onRedo,
            )
            AnnotationToolIconButton(
                icon = CapturePopoverIcons.AnnotateCrop,
                tooltip = "Recadrer / Pivoter",
                isActive = false,
                onClick = onCrop,
            )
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
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(7.dp)
    val bg = if (isActive) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.insetBg
    val borderColor = if (isActive) Notee.colors.accent.copy(alpha = 0.55f) else Notee.colors.border
    val tint = when {
        !enabled -> Notee.colors.textFaded.copy(alpha = 0.42f)
        isActive -> Notee.colors.accent
        else -> Notee.colors.text
    }
    NoteeTooltip(labelResourceId = null, label = tooltip) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(shape)
                .background(bg)
                .border(0.75.dp, borderColor, shape)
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

private fun computeMontageWorldBounds(
    baseW: Float,
    baseH: Float,
    annotations: List<ScreenshotAnnotation>,
    extraWorkspaceMargin: Boolean,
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
    val spanW = (maxX - minX).coerceAtLeast(1f)
    val spanH = (maxY - minY).coerceAtLeast(1f)
    val padX = if (extraWorkspaceMargin) spanW * 0.14f else spanW * 0.03f
    val padY = if (extraWorkspaceMargin) spanH * 0.10f else spanH * 0.03f
    return WorldBounds(minX - padX, minY - padY, maxX + padX, maxY + padY)
}

private fun hitTestMontageItem(
    screenPt: Offset,
    annotations: List<ScreenshotAnnotation>,
    selectedId: Long?,
    baseW: Float,
    baseH: Float,
    baseMinDim: Float,
    scale: Float,
    originX: Float,
    originY: Float,
    handleHitPx: Float,
): ActiveItemDrag? {
    fun toScreen(nx: Float, ny: Float) = Offset(originX + nx * baseW * scale, originY + ny * baseH * scale)

    // 1. Check corner resize handles of the currently selected overlay first
    if (selectedId != null) {
        val selOv = annotations.filterIsInstance<ScreenshotAnnotation.ImageOverlay>().lastOrNull { it.id == selectedId }
        if (selOv != null) {
            val l = min(selOv.left, selOv.right)
            val t = min(selOv.top, selOv.bottom)
            val r = max(selOv.left, selOv.right)
            val b = max(selOv.top, selOv.bottom)
            val tl = toScreen(l, t)
            val tr = toScreen(r, t)
            val bl = toScreen(l, b)
            val br = toScreen(r, b)
            val aspect = (selOv.imageWidth.coerceAtLeast(1).toFloat()) / (selOv.imageHeight.coerceAtLeast(1).toFloat())
            val cornerMode = when {
                (screenPt - tl).getDistance() <= handleHitPx -> OverlayDragMode.RESIZE_TL
                (screenPt - tr).getDistance() <= handleHitPx -> OverlayDragMode.RESIZE_TR
                (screenPt - bl).getDistance() <= handleHitPx -> OverlayDragMode.RESIZE_BL
                (screenPt - br).getDistance() <= handleHitPx -> OverlayDragMode.RESIZE_BR
                else -> null
            }
            if (cornerMode != null) {
                return ActiveItemDrag(selOv.id, cornerMode, Offset.Zero, l, t, r, b, aspect)
            }
        }
    }

    // 2. Check StepBadges (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.StepBadge) {
            val center = toScreen(ann.x, ann.y)
            val half = (ScreenshotAnnotationRenderer.stepBadgeSizePx(baseMinDim, ann.strokeRatio) * scale * 0.6f).coerceAtLeast(14f)
            if (kotlin.math.abs(screenPt.x - center.x) <= half && kotlin.math.abs(screenPt.y - center.y) <= half) {
                return ActiveItemDrag(ann.id, OverlayDragMode.MOVE_BADGE, Offset.Zero, ann.x, ann.y, ann.x, ann.y, 1f)
            }
        }
    }

    // 3. Check ImageOverlays body (topmost first)
    for (i in annotations.lastIndex downTo 0) {
        val ann = annotations[i]
        if (ann is ScreenshotAnnotation.ImageOverlay) {
            val l = min(ann.left, ann.right)
            val t = min(ann.top, ann.bottom)
            val r = max(ann.left, ann.right)
            val b = max(ann.top, ann.bottom)
            val tl = toScreen(l, t)
            val br = toScreen(r, b)
            if (screenPt.x in tl.x..br.x && screenPt.y in tl.y..br.y) {
                val aspect = (ann.imageWidth.coerceAtLeast(1).toFloat()) / (ann.imageHeight.coerceAtLeast(1).toFloat())
                return ActiveItemDrag(ann.id, OverlayDragMode.MOVE_OVERLAY, Offset.Zero, l, t, r, b, aspect)
            }
        }
    }
    return null
}

private fun applyOverlayDrag(
    cur: ScreenshotAnnotation.ImageOverlay,
    drag: ActiveItemDrag,
    dx: Float,
    dy: Float,
    baseW: Float,
    baseH: Float,
): ScreenshotAnnotation.ImageOverlay {
    val minNormW = (40f / baseW).coerceAtMost(0.15f)
    return when (drag.mode) {
        OverlayDragMode.MOVE_OVERLAY -> cur.copy(
            left = drag.origLeft + dx,
            top = drag.origTop + dy,
            right = drag.origRight + dx,
            bottom = drag.origBottom + dy,
        )
        OverlayDragMode.RESIZE_BR -> {
            val newW = (drag.origRight - drag.origLeft + dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / drag.aspectRatio) / baseH
            cur.copy(left = drag.origLeft, top = drag.origTop, right = drag.origLeft + newW, bottom = drag.origTop + newH)
        }
        OverlayDragMode.RESIZE_TR -> {
            val newW = (drag.origRight - drag.origLeft + dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / drag.aspectRatio) / baseH
            cur.copy(left = drag.origLeft, top = drag.origBottom - newH, right = drag.origLeft + newW, bottom = drag.origBottom)
        }
        OverlayDragMode.RESIZE_BL -> {
            val newW = (drag.origRight - drag.origLeft - dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / drag.aspectRatio) / baseH
            cur.copy(left = drag.origRight - newW, top = drag.origTop, right = drag.origRight, bottom = drag.origTop + newH)
        }
        OverlayDragMode.RESIZE_TL -> {
            val newW = (drag.origRight - drag.origLeft - dx).coerceAtLeast(minNormW)
            val newH = (newW * baseW / drag.aspectRatio) / baseH
            cur.copy(left = drag.origRight - newW, top = drag.origBottom - newH, right = drag.origRight, bottom = drag.origBottom)
        }
        OverlayDragMode.MOVE_BADGE -> cur
    }
}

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
): ScreenshotAnnotation {
    val ratio = strokeSize.strokeRatioFor(tool)
    return when (tool) {
        AnnotationTool.FREEHAND -> ScreenshotAnnotation.Freehand(
            points = listOf(FreehandPoint(sx, sy)),
            colorArgb = colorArgb,
            strokeRatio = ratio,
        )
        AnnotationTool.ARROW -> ScreenshotAnnotation.Arrow(sx, sy, ex, ey, colorArgb, strokeRatio = ratio)
        AnnotationTool.RECTANGLE -> ScreenshotAnnotation.Rectangle(sx, sy, ex, ey, colorArgb, strokeRatio = ratio)
        AnnotationTool.HIGHLIGHT -> ScreenshotAnnotation.Highlight(sx, sy, ex, ey, colorArgb, strokeRatio = ratio)
        AnnotationTool.BLUR -> ScreenshotAnnotation.Blur(sx, sy, ex, ey, colorArgb, strokeRatio = ratio)
        AnnotationTool.TEXT -> ScreenshotAnnotation.TextLabel(sx, sy, "", colorArgb, strokeRatio = ratio)
        AnnotationTool.STEP_BADGE -> ScreenshotAnnotation.StepBadge(0L, sx, sy, 1, colorArgb, strokeRatio = ratio)
        AnnotationTool.SELECT -> ScreenshotAnnotation.Rectangle(sx, sy, ex, ey, colorArgb, strokeRatio = ratio)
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

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPreviewAnnotation(
    ann: ScreenshotAnnotation,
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
        }
        is ScreenshotAnnotation.Highlight -> {
            val l = sx(min(ann.left, ann.right))
            val t = sy(min(ann.top, ann.bottom))
            val r = sx(max(ann.left, ann.right))
            val b = sy(max(ann.top, ann.bottom))
            drawRoundRect(
                color = Color(ann.colorArgb).copy(alpha = 0.35f),
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
        is ScreenshotAnnotation.Blur -> {
            val l = sx(min(ann.left, ann.right))
            val t = sy(min(ann.top, ann.bottom))
            val r = sx(max(ann.left, ann.right))
            val b = sy(max(ann.top, ann.bottom))
            drawRect(Color(0x88333842), Offset(l, t), Size(r - l, b - t))
            drawRect(Color.White.copy(alpha = 0.55f), Offset(l, t), Size(r - l, b - t), style = Stroke(1.5f))
        }
        is ScreenshotAnnotation.Freehand -> {
            val pts = ann.points
            if (pts.isNotEmpty()) {
                val strokeW = (scaledMinDim * ann.strokeRatio).coerceIn(2f, 34f)
                if (pts.size == 1) {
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
            drawLine(Color(ann.colorArgb), Offset(x0, y0), Offset(x1, y1), strokeWidth = strokeW, cap = StrokeCap.Round)
            val angle = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
            val head = max(12f, strokeW * 3.5f)
            val spread = Math.toRadians(28.0)
            val p1 = Offset((x1 - head * cos(angle - spread)).toFloat(), (y1 - head * sin(angle - spread)).toFloat())
            val p2 = Offset((x1 - head * cos(angle + spread)).toFloat(), (y1 - head * sin(angle + spread)).toFloat())
            drawLine(Color(ann.colorArgb), Offset(x1, y1), p1, strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(Color(ann.colorArgb), Offset(x1, y1), p2, strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        is ScreenshotAnnotation.TextLabel,
        is ScreenshotAnnotation.StepBadge,
        is ScreenshotAnnotation.ImageOverlay -> Unit
    }
}
