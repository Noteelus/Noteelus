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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.capture.AnnotationTool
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
import com.melanoxy.noteelus.ui.components.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.ui.components.items.mediaEditor.MediaEditorSource
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Image as SkiaImage
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
internal fun DesktopAnnotationEditorWindow(
    artifact: CapturedArtifact?,
    appearance: UserPreferencesEntity,
    mediaEditorEngine: MediaEditorEngine,
    videoPlayer: VideoPlayer?,
    storage: FileStorageManager,
    vaultState: StateFlow<VaultState>?,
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
    var activeTool by remember { mutableStateOf(AnnotationTool.ARROW) }
    var activeColorArgb by remember { mutableStateOf(0xFFE53935.toInt()) }
    var draftAnnotation by remember { mutableStateOf<ScreenshotAnnotation?>(null) }
    var pendingTextPos by remember { mutableStateOf<Offset?>(null) }
    var pendingTextValue by remember { mutableStateOf("") }
    var showCropRotate by remember { mutableStateOf(false) }

    val baseBitmap = remember(currentPng) {
        runCatching { SkiaImage.makeFromEncoded(currentPng).toComposeImageBitmap() }.getOrNull()
    }

    val imageWindowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(860.dp + CaptureWindowShadowWidthExtra, 620.dp + CaptureWindowShadowHeightExtra),
    )

    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Annoter la capture",
        undecorated = true,
        transparent = true,
        resizable = true,
        alwaysOnTop = true,
        state = imageWindowState,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                if (pendingTextPos != null) pendingTextPos = null else onDismiss()
                true
            } else false
        },
    ) {
        LaunchedEffect(window) {
            onConfigureWindow("Annoter la capture")
            window.toFront()
            window.requestFocus()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow("Annoter la capture")
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            if (showCropRotate) {
                val tempImgFile = remember(currentPng) {
                    File.createTempFile("noteelus-crop-", ".png").apply { writeBytes(currentPng) }
                }
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(
                        screenWidthInDp = 860.dp,
                        screenHeightInDp = 620.dp,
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
                        onBack = { showCropRotate = false },
                        onClose = { showCropRotate = false },
                        onConfirmImage = { edited ->
                            val baked = ScreenshotAnnotationRenderer.renderToPng(edited.bytes, annotations.toList())
                            annotations.clear()
                            redoStack.clear()
                            currentPng = baked
                            showCropRotate = false
                        },
                        onConfirmVideo = { _, _, _ -> showCropRotate = false },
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
                        .border(1.dp, Notee.colors.borderSoft, shape)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                                if (pendingTextPos != null) pendingTextPos = null else onDismiss()
                                true
                            } else false
                        }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                // Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallActionChip("Flèche", activeTool == AnnotationTool.ARROW) { activeTool = AnnotationTool.ARROW }
                        SmallActionChip("Cadre", activeTool == AnnotationTool.RECTANGLE) { activeTool = AnnotationTool.RECTANGLE }
                        SmallActionChip("Surligner", activeTool == AnnotationTool.HIGHLIGHT) { activeTool = AnnotationTool.HIGHLIGHT }
                        SmallActionChip("Flouter", activeTool == AnnotationTool.BLUR) { activeTool = AnnotationTool.BLUR }
                        SmallActionChip("Texte", activeTool == AnnotationTool.TEXT) { activeTool = AnnotationTool.TEXT }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                    .clickable { activeColorArgb = argb }
                                    .pointerHoverIcon(PointerIcon.Hand),
                            )
                        }
                        SmallActionChip("Annuler", false) {
                            if (annotations.isNotEmpty()) {
                                redoStack.add(annotations.removeAt(annotations.lastIndex))
                            }
                        }
                        SmallActionChip("Rétablir", false) {
                            if (redoStack.isNotEmpty()) {
                                annotations.add(redoStack.removeAt(redoStack.lastIndex))
                            }
                        }
                        SmallActionChip("Recadrer", false) { showCropRotate = true }
                    }
                }

                // Canvas area
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Notee.colors.insetBg)
                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = baseBitmap
                    if (bmp != null) {
                        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val imgRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                        val boxRatio = boxW / boxH
                        val drawW = if (imgRatio > boxRatio) boxW else boxH * imgRatio
                        val drawH = if (imgRatio > boxRatio) boxW / imgRatio else boxH
                        val density = androidx.compose.ui.platform.LocalDensity.current.density

                        Box(
                            modifier = Modifier
                                .size((drawW / density).dp, (drawH / density).dp)
                                .pointerInput(activeTool, activeColorArgb, drawW, drawH) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            if (activeTool == AnnotationTool.TEXT) return@detectDragGestures
                                            val sx = (start.x / drawW).coerceIn(0f, 1f)
                                            val sy = (start.y / drawH).coerceIn(0f, 1f)
                                            draftAnnotation = makeAnnotation(activeTool, sx, sy, sx, sy, activeColorArgb)
                                        },
                                        onDrag = { change, _ ->
                                            val cur = draftAnnotation ?: return@detectDragGestures
                                            val ex = (change.position.x / drawW).coerceIn(0f, 1f)
                                            val ey = (change.position.y / drawH).coerceIn(0f, 1f)
                                            draftAnnotation = updateAnnotationEnd(cur, ex, ey)
                                        },
                                        onDragEnd = {
                                            draftAnnotation?.let {
                                                annotations.add(it)
                                                redoStack.clear()
                                            }
                                            draftAnnotation = null
                                        },
                                        onDragCancel = { draftAnnotation = null },
                                    )
                                }
                                .pointerInput(activeTool, drawW, drawH) {
                                    detectTapGestures { offset ->
                                        if (activeTool == AnnotationTool.TEXT) {
                                            pendingTextPos = Offset((offset.x / drawW).coerceIn(0f, 1f), (offset.y / drawH).coerceIn(0f, 1f))
                                            pendingTextValue = ""
                                        }
                                    }
                                },
                        ) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val all = annotations.toList() + listOfNotNull(draftAnnotation)
                                for (ann in all) {
                                    drawPreviewAnnotation(ann)
                                }
                            }
                        }
                    }
                }

                // Inline text input bar when TEXT tool is placed
                pendingTextPos?.let { pos ->
                    fun commitPendingText() {
                        if (pendingTextValue.isNotBlank()) {
                            annotations.add(ScreenshotAnnotation.TextLabel(pos.x, pos.y, pendingTextValue.trim(), activeColorArgb))
                            redoStack.clear()
                        }
                        pendingTextPos = null
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${annotations.size} annotation(s)",
                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textFaded),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallActionChip("Fermer", isActive = false, onClick = onDismiss)
                        SmallActionChip("Appliquer", isActive = true) {
                            val baked = ScreenshotAnnotationRenderer.renderToPng(currentPng, annotations.toList())
                            val img = SkiaImage.makeFromEncoded(baked)
                            onApplyImage(baked, img.width, img.height)
                            onDismiss()
                        }
                    }
                }
            }
            }
        }
    }
}

private fun makeAnnotation(
    tool: AnnotationTool,
    sx: Float,
    sy: Float,
    ex: Float,
    ey: Float,
    colorArgb: Int,
): ScreenshotAnnotation = when (tool) {
    AnnotationTool.ARROW -> ScreenshotAnnotation.Arrow(sx, sy, ex, ey, colorArgb)
    AnnotationTool.RECTANGLE -> ScreenshotAnnotation.Rectangle(sx, sy, ex, ey, colorArgb)
    AnnotationTool.HIGHLIGHT -> ScreenshotAnnotation.Highlight(sx, sy, ex, ey, colorArgb)
    AnnotationTool.BLUR -> ScreenshotAnnotation.Blur(sx, sy, ex, ey, colorArgb)
    AnnotationTool.TEXT -> ScreenshotAnnotation.TextLabel(sx, sy, "", colorArgb)
}

private fun updateAnnotationEnd(ann: ScreenshotAnnotation, ex: Float, ey: Float): ScreenshotAnnotation = when (ann) {
    is ScreenshotAnnotation.Arrow -> ann.copy(endX = ex, endY = ey)
    is ScreenshotAnnotation.Rectangle -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.Highlight -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.Blur -> ann.copy(right = ex, bottom = ey)
    is ScreenshotAnnotation.TextLabel -> ann
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPreviewAnnotation(ann: ScreenshotAnnotation) {
    val w = size.width
    val h = size.height
    when (ann) {
        is ScreenshotAnnotation.Rectangle -> {
            val l = min(ann.left, ann.right) * w
            val t = min(ann.top, ann.bottom) * h
            val r = max(ann.left, ann.right) * w
            val b = max(ann.top, ann.bottom) * h
            drawRect(Color(ann.colorArgb), Offset(l, t), Size(r - l, b - t), style = Stroke(3f))
        }
        is ScreenshotAnnotation.Highlight -> {
            val l = min(ann.left, ann.right) * w
            val t = min(ann.top, ann.bottom) * h
            val r = max(ann.left, ann.right) * w
            val b = max(ann.top, ann.bottom) * h
            drawRect(Color(ann.colorArgb).copy(alpha = 0.35f), Offset(l, t), Size(r - l, b - t))
        }
        is ScreenshotAnnotation.Blur -> {
            val l = min(ann.left, ann.right) * w
            val t = min(ann.top, ann.bottom) * h
            val r = max(ann.left, ann.right) * w
            val b = max(ann.top, ann.bottom) * h
            drawRect(Color(0x88333842), Offset(l, t), Size(r - l, b - t))
            drawRect(Color.White.copy(alpha = 0.55f), Offset(l, t), Size(r - l, b - t), style = Stroke(1.5f))
        }
        is ScreenshotAnnotation.Arrow -> {
            val sx = ann.startX * w
            val sy = ann.startY * h
            val ex = ann.endX * w
            val ey = ann.endY * h
            drawLine(Color(ann.colorArgb), Offset(sx, sy), Offset(ex, ey), strokeWidth = 3.5f, cap = StrokeCap.Round)
            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            val head = 16f
            val spread = Math.toRadians(28.0)
            val path = Path().apply {
                moveTo(ex, ey)
                lineTo((ex - head * cos(angle - spread)).toFloat(), (ey - head * sin(angle - spread)).toFloat())
                lineTo((ex - head * cos(angle + spread)).toFloat(), (ey - head * sin(angle + spread)).toFloat())
                close()
            }
            drawPath(path, Color(ann.colorArgb))
        }
        is ScreenshotAnnotation.TextLabel -> {
            val cx = ann.x * w
            val cy = ann.y * h
            drawCircle(Color(ann.colorArgb), radius = 6f, center = Offset(cx, cy))
        }
    }
}
