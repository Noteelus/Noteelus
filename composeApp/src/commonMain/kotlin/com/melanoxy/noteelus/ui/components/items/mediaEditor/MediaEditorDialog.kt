package com.melanoxy.noteelus.ui.components.items.mediaEditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.services.CropAspectPreset
import com.melanoxy.noteelus.data.services.EditedImageResult
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.ImageEditSpec
import com.melanoxy.noteelus.data.services.ImagePreviewData
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoCutTimeline
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.data.services.VideoSegment
import com.melanoxy.noteelus.data.services.editedFileNameFor
import com.melanoxy.noteelus.data.vault.VaultState
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import com.melanoxy.noteelus.ui.components.fileKit.core.extension
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.CONTROL
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.CompactField
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.words
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.FileType
import com.melanoxy.noteelus.ui.theme.BigElevation
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.utils.platformIsDesktop
import com.melanoxy.noteelus.utils.randomUUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.dialog_box_hint_legend
import noteelus.composeapp.generated.resources.media_editor_add
import noteelus.composeapp.generated.resources.media_editor_back
import noteelus.composeapp.generated.resources.media_editor_close
import noteelus.composeapp.generated.resources.media_editor_exporting
import noteelus.composeapp.generated.resources.media_editor_image_export_failed
import noteelus.composeapp.generated.resources.media_editor_image_title
import noteelus.composeapp.generated.resources.media_editor_reset
import noteelus.composeapp.generated.resources.media_editor_video_export_failed
import noteelus.composeapp.generated.resources.media_editor_video_kept_summary
import noteelus.composeapp.generated.resources.media_editor_video_segments
import noteelus.composeapp.generated.resources.media_editor_video_title
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MEDIA_EDITOR_NARROW = 600.dp
private val MEDIA_EDITOR_MIN_HEIGHT = 320.dp
private const val FILMSTRIP_COUNT = 10

@Composable
fun MediaEditorDialog(
    file: PlatformFile,
    engine: MediaEditorEngine,
    videoPlayer: VideoPlayer?,
    storage: FileStorageManager,
    legend: MutableStateFlow<String>,
    vaultState: StateFlow<VaultState>?,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onConfirmImage: suspend (EditedImageResult) -> Unit,
    onConfirmVideo: suspend (exportedTempPath: String?, originalFile: PlatformFile, editedName: String) -> Unit,
    hasAPointer: Boolean = remember { platformIsDesktop() },
    initialPreviewImage: ImagePreviewData? = null,
    initialVideoTimeline: VideoCutTimeline? = null,
    initialVideoPositionMs: Long = 0L,
) {
    val close by rememberUpdatedState(onClose)
    if (vaultState != null) {
        val open = vaultState.collectAsState().value.open
        val atFirst = remember(file) { open }
        LaunchedEffect(open) { if (!open.containsAll(atFirst)) close() }
    }

    val isVideo = remember(file) { FileType.fromExtension(file.extension) == FileType.VIDEO }
    val density = LocalDensity.current
    var roomLeft by remember { mutableStateOf(Dp.Infinity) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().onSizeChanged { roomLeft = with(density) { it.height.toDp() } })

    val configuration = LocalAppConfiguration.current
    val isNarrow = configuration.screenWidthInDp < MEDIA_EDITOR_NARROW
    val width = if (isNarrow) configuration.screenWidthInDp - 16.dp else min(configuration.screenWidthInDp * 0.92f, 940.dp)
    val height = if (isNarrow) min(configuration.screenHeightInDp, roomLeft) - 16.dp
        else min(min(configuration.screenHeightInDp * 0.9f, roomLeft - 24.dp), 800.dp)

    // Image state
    var rawImageBytes by remember(file) { mutableStateOf<ByteArray?>(null) }
    var imagePreview by remember(file) { mutableStateOf(initialPreviewImage) }
    var imageSpec by remember(file) { mutableStateOf(ImageEditSpec()) }
    var selectedPreset by remember(file) { mutableStateOf(CropAspectPreset.Free) }

    // Video state
    var stagedInputTempName by remember(file) { mutableStateOf<String?>(null) }
    var localVideoPath by remember(file) { mutableStateOf<String?>(null) }
    var loadedVideo by remember(file) { mutableStateOf<Video?>(null) }
    var videoPoster by remember(file) { mutableStateOf<VideoPoster?>(null) }
    var videoDurationMs by remember(file) { mutableStateOf(0L) }
    var videoThumbnails by remember(file) { mutableStateOf<List<ImageBitmap?>>(emptyList()) }
    var videoTimeline by remember(file) { mutableStateOf(initialVideoTimeline ?: VideoCutTimeline.full(0L)) }
    var selectedSegmentId by remember(file) {
        mutableStateOf(
            initialVideoTimeline?.segments?.firstOrNull { !it.kept }?.id
                ?: initialVideoTimeline?.segments?.firstOrNull()?.id
                ?: 1L
        )
    }
    var videoPositionMs by remember(file) { mutableStateOf(initialVideoPositionMs) }
    var isVideoPlaying by remember(file) { mutableStateOf(false) }

    var lastDecodedFrameMs by remember(file) { mutableStateOf<Long?>(null) }

    var isLoading by remember(file) { mutableStateOf(true) }
    var isExporting by remember(file) { mutableStateOf(false) }
    var exportProgress by remember(file) { mutableStateOf(0f) }
    var errorRes by remember(file) { mutableStateOf<org.jetbrains.compose.resources.StringResource?>(null) }
    val supportsExportForFile = remember(file, engine) { engine.supportsVideoExportFor(file.name) }
    val scope = rememberCoroutineScope()

    // Cleanup video player & staged temp files on dispose
    DisposableEffect(file) {
        onDispose {
            loadedVideo?.release()
            loadedVideo = null
            stagedInputTempName?.let { tempName ->
                scope.launch { runCatching { storage.deleteTempFile(tempName) } }
            }
        }
    }

    // Load media
    LaunchedEffect(file) {
        isLoading = true
        errorRes = null
        if (!isVideo) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null) {
                errorRes = Res.string.media_editor_image_export_failed
                isLoading = false
                return@LaunchedEffect
            }
            rawImageBytes = bytes
            val decoded = imagePreview ?: engine.decodeImagePreview(bytes, maxDimensionPx = 1600)
            imagePreview = decoded
            if (decoded == null) {
                errorRes = Res.string.media_editor_image_export_failed
            }
            isLoading = false
        } else {
            val directPath = file.path?.takeIf { path ->
                runCatching { FileSystem.SYSTEM.exists(path.toPath()) }.getOrDefault(false)
            }
            val resolvedPath = directPath ?: runCatching {
                val ext = file.extension.lowercase().ifBlank { "mp4" }
                val tempName = "edit-src-$randomUUID.$ext"
                val tempDir = storage.getTempStoragePath().toPath()
                withContext(Dispatchers.Default) {
                    FileSystem.SYSTEM.createDirectories(tempDir)
                    val dst = tempDir / tempName
                    val input = file.getStream()
                    try {
                        val sink = FileSystem.SYSTEM.sink(dst).buffer()
                        try {
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.readInto(buf, buf.size)
                                if (n <= 0) break
                                sink.write(buf, 0, n)
                            }
                            sink.flush()
                        } finally {
                            sink.close()
                        }
                    } finally {
                        runCatching { input.close() }
                    }
                    stagedInputTempName = tempName
                    dst.toString()
                }
            }.getOrNull()

            if (resolvedPath == null) {
                errorRes = Res.string.media_editor_video_export_failed
                isLoading = false
                return@LaunchedEffect
            }
            localVideoPath = resolvedPath

            val poster = videoPlayer?.let { vp ->
                runCatching { vp.posterOf(resolvedPath, 960, 0L) }.getOrNull()
            } ?: runCatching { engine.probeVideoPoster(resolvedPath, 960, 0L) }.getOrNull()
            videoPoster = poster
            if (poster?.picture != null) {
                lastDecodedFrameMs = 0L
            }
            var dur = poster?.durationMillis?.takeIf { it > 0L } ?: 0L

            if (videoPlayer != null && videoPlayer.playsItself(file.name)) {
                val loaded = runCatching { videoPlayer.load(resolvedPath) }.getOrNull()
                if (loaded != null) {
                    loadedVideo = loaded
                    if (dur <= 0L) dur = loaded.durationMillis.coerceAtLeast(0L)
                }
            }
            videoDurationMs = dur
            if (initialVideoTimeline == null) {
                videoTimeline = VideoCutTimeline.full(dur)
                selectedSegmentId = videoTimeline.segments.firstOrNull()?.id ?: 1L
            } else {
                videoTimeline = initialVideoTimeline
                selectedSegmentId = initialVideoTimeline.segments.firstOrNull { !it.kept }?.id
                    ?: initialVideoTimeline.segments.firstOrNull()?.id
                    ?: 1L
                videoPositionMs = initialVideoPositionMs.coerceIn(0L, dur)
            }
            isLoading = false

            if (dur > 0L) {
                val maxTs = (dur - 40L).coerceAtLeast(0L)
                val stamps = List(FILMSTRIP_COUNT) { idx ->
                    if (FILMSTRIP_COUNT <= 1) 0L else (maxTs * idx) / (FILMSTRIP_COUNT - 1)
                }
                val nativeThumbs = videoPlayer?.let { vp ->
                    runCatching { vp.thumbnailsOf(resolvedPath, stamps, 160) }.getOrDefault(emptyList())
                }.orEmpty()
                videoThumbnails = if (nativeThumbs.any { it != null }) {
                    nativeThumbs
                } else {
                    runCatching { engine.extractVideoThumbnails(resolvedPath, stamps, 160) }.getOrDefault(emptyList())
                }
            }
        }
    }

    // Live debounced frame preview when scrubbing a container without native live playback (e.g. MKV/WebM/AVI)
    LaunchedEffect(localVideoPath, loadedVideo, videoDurationMs, videoPositionMs) {
        val path = localVideoPath ?: return@LaunchedEffect
        if (loadedVideo != null || videoDurationMs <= 0L) return@LaunchedEffect
        if (lastDecodedFrameMs == videoPositionMs && videoPoster?.picture != null) return@LaunchedEffect
        delay(80L)
        val frame = runCatching { engine.extractVideoFrame(path, 960, videoPositionMs) }.getOrNull()
        if (frame != null) {
            val prev = videoPoster
            videoPoster = VideoPoster(
                picture = frame,
                width = prev?.width?.takeIf { it > 0 } ?: frame.width,
                height = prev?.height?.takeIf { it > 0 } ?: frame.height,
                durationMillis = videoDurationMs,
            )
            lastDecodedFrameMs = videoPositionMs
        }
    }

    // Playback loop that skips cut-out passages
    LaunchedEffect(loadedVideo, isVideoPlaying) {
        val player = loadedVideo ?: return@LaunchedEffect
        while (isVideoPlaying) {
            val pos = player.positionMillis
            videoPositionMs = pos
            val target = videoTimeline.playbackTargetFor(pos)
            if (target == -1L) {
                player.pause()
                isVideoPlaying = false
                val startKept = videoTimeline.keptRanges().firstOrNull()?.first ?: 0L
                player.seekTo(startKept)
                videoPositionMs = startKept
            } else if (target != null && target >= 0L) {
                player.seekTo(target)
                videoPositionMs = target
            } else if (!player.isPlaying) {
                isVideoPlaying = false
            }
            delay(50L)
        }
    }

    val isModified = if (!isVideo) !imageSpec.isIdentity else !videoTimeline.isUnmodified()

    val canConfirm = !isLoading && !isExporting && (if (!isVideo) {
        rawImageBytes != null && imagePreview != null
    } else {
        localVideoPath != null && (videoTimeline.isUnmodified() || supportsExportForFile)
    })

    Dialog(
        onDismissRequest = { if (!isExporting) onBack() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        var card by remember { mutableStateOf(Rect.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isExporting) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (card.contains(down.position)) return@awaitEachGesture
                        val up = waitForUpOrCancellation()
                        if (!isExporting && up != null && !card.contains(up.position)) {
                            up.consume()
                            onClose()
                        }
                    }
                },
            contentAlignment = if (isNarrow) Alignment.TopCenter else Alignment.Center,
        ) {
            Card(
                modifier = Modifier
                    .padding(top = if (isNarrow) 8.dp else 0.dp)
                    .onGloballyPositioned { card = it.boundsInParent() }
                    .width(width)
                    .height(height.coerceAtLeast(MEDIA_EDITOR_MIN_HEIGHT)),
                shape = RoundedCornerShape(CornerShapeInSize),
                elevation = CardDefaults.cardElevation(defaultElevation = BigElevation),
                colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
            ) {
                val side = if (isNarrow) 16.dp else 24.dp
                Column(Modifier.fillMaxSize()) {
                    // Header
                    EditorHeader(
                        fileName = file.name,
                        isVideo = isVideo,
                        isNarrow = isNarrow,
                        side = side,
                        isModified = isModified,
                        isExporting = isExporting,
                        imagePreview = imagePreview,
                        imageSpec = imageSpec,
                        videoDurationMs = videoDurationMs,
                        videoTimeline = videoTimeline,
                        onBack = onBack,
                        onClose = onClose,
                        onReset = {
                            if (!isVideo) {
                                imageSpec = ImageEditSpec()
                                selectedPreset = CropAspectPreset.Free
                            } else {
                                videoTimeline = VideoCutTimeline.full(videoDurationMs)
                                selectedSegmentId = videoTimeline.segments.firstOrNull()?.id ?: 1L
                                loadedVideo?.seekTo(0L)
                                videoPositionMs = 0L
                            }
                        },
                    )

                    // Editor Body
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = side, vertical = if (isNarrow) 10.dp else 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isLoading -> CircularProgressIndicator(color = Notee.colors.accent)
                            !isVideo && imagePreview != null -> ImageEditorContent(
                                preview = imagePreview!!,
                                originalName = file.name,
                                spec = imageSpec,
                                selectedPreset = selectedPreset,
                                isTouch = !hasAPointer,
                                isNarrow = isNarrow,
                                onSpecChange = { imageSpec = it },
                                onPresetChange = { selectedPreset = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                            isVideo && localVideoPath != null -> VideoEditorContent(
                                video = loadedVideo,
                                fallbackPoster = videoPoster,
                                durationMs = videoDurationMs,
                                thumbnails = videoThumbnails,
                                timeline = videoTimeline,
                                selectedSegmentId = selectedSegmentId,
                                positionMs = videoPositionMs,
                                isPlaying = isVideoPlaying,
                                supportsExport = supportsExportForFile,
                                isNarrow = isNarrow,
                                onTimelineChange = { updated ->
                                    videoTimeline = updated
                                    if (updated.segments.none { it.id == selectedSegmentId }) {
                                        selectedSegmentId = updated.segments.firstOrNull()?.id ?: -1L
                                    }
                                },
                                onSelectSegment = { selectedSegmentId = it },
                                onSeek = { targetMs ->
                                    val clamped = targetMs.coerceIn(0L, videoDurationMs)
                                    videoPositionMs = clamped
                                    loadedVideo?.seekTo(clamped)
                                },
                                onStepSeek = { deltaMs ->
                                    val clamped = (videoPositionMs + deltaMs).coerceIn(0L, videoDurationMs)
                                    videoPositionMs = clamped
                                    loadedVideo?.seekTo(clamped)
                                },
                                onTogglePlay = {
                                    val player = loadedVideo ?: return@VideoEditorContent
                                    if (isVideoPlaying) {
                                        player.pause()
                                        isVideoPlaying = false
                                    } else {
                                        val startAt = videoTimeline.playbackTargetFor(videoPositionMs)
                                        if (startAt == -1L) {
                                            val firstKept = videoTimeline.keptRanges().firstOrNull()?.first ?: 0L
                                            player.seekTo(firstKept)
                                            videoPositionMs = firstKept
                                        } else if (startAt != null && startAt >= 0L) {
                                            player.seekTo(startAt)
                                            videoPositionMs = startAt
                                        }
                                        player.play()
                                        isVideoPlaying = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> Text(
                                text = stringResource(
                                    errorRes ?: if (isVideo) Res.string.media_editor_video_export_failed
                                    else Res.string.media_editor_image_export_failed
                                ),
                                style = words(14.sp, FontWeight.Medium, Notee.colors.error),
                            )
                        }
                    }

                    if (errorRes != null && !isLoading) {
                        Text(
                            text = stringResource(errorRes!!),
                            style = words(12.5.sp, FontWeight.Medium, Notee.colors.error),
                            modifier = Modifier.padding(horizontal = side, vertical = 4.dp),
                        )
                    }

                    // Hairline + Footer
                    if (isExporting) {
                        Box(Modifier.fillMaxWidth().height(2.dp).background(Notee.colors.insetBg)) {
                            Box(
                                Modifier
                                    .fillMaxWidth(exportProgress.coerceIn(0.03f, 1f))
                                    .fillMaxHeight()
                                    .background(Notee.colors.accent)
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Notee.colors.dividerSoft))
                    }
                    EditorBottom(
                        legend = legend,
                        isNarrow = isNarrow,
                        side = side,
                        canConfirm = canConfirm,
                        isExporting = isExporting,
                        onDismiss = onClose,
                        onConfirm = {
                            if (!canConfirm) return@EditorBottom
                            errorRes = null
                            exportProgress = 0f
                            isExporting = true
                            scope.launch {
                                try {
                                    if (!isVideo) {
                                        val bytes = rawImageBytes ?: return@launch
                                        val edited = engine.applyImageEdit(bytes, file.name, imageSpec)
                                        onConfirmImage(edited)
                                    } else if (videoTimeline.isUnmodified()) {
                                        loadedVideo?.pause()
                                        isVideoPlaying = false
                                        loadedVideo?.release()
                                        loadedVideo = null
                                        onConfirmVideo(null, file, file.name)
                                    } else {
                                        val srcPath = localVideoPath ?: return@launch
                                        loadedVideo?.pause()
                                        isVideoPlaying = false
                                        loadedVideo?.release()
                                        loadedVideo = null

                                        val outTempName = "edit-out-$randomUUID.mp4"
                                        val tempDir = storage.getTempStoragePath().toPath()
                                        withContext(Dispatchers.Default) {
                                            FileSystem.SYSTEM.createDirectories(tempDir)
                                        }
                                        val outPath = (tempDir / outTempName).toString()
                                        val res = engine.exportVideoSegments(
                                            sourcePath = srcPath,
                                            keptRanges = videoTimeline.keptRanges(),
                                            outputPath = outPath,
                                            onProgress = { exportProgress = it },
                                        )
                                        if (res.isSuccess) {
                                            val (editedName, _) = editedFileNameFor(file.name, "mp4")
                                            onConfirmVideo(outPath, file, editedName)
                                        } else {
                                            runCatching { FileSystem.SYSTEM.delete(outPath.toPath(), mustExist = false) }
                                            errorRes = Res.string.media_editor_video_export_failed
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    errorRes = if (isVideo) Res.string.media_editor_video_export_failed
                                    else Res.string.media_editor_image_export_failed
                                } finally {
                                    exportProgress = 0f
                                    isExporting = false
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorHeader(
    fileName: String,
    isVideo: Boolean,
    isNarrow: Boolean,
    side: Dp,
    isModified: Boolean,
    isExporting: Boolean,
    imagePreview: ImagePreviewData?,
    imageSpec: ImageEditSpec,
    videoDurationMs: Long,
    videoTimeline: VideoCutTimeline,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onReset: () -> Unit,
) {
    val backInteraction = remember { MutableInteractionSource() }
    val backHovered by backInteraction.collectIsHoveredAsState()
    val closeInteraction = remember { MutableInteractionSource() }
    val closeHovered by closeInteraction.collectIsHoveredAsState()

    val subtitle = when {
        !isVideo && imagePreview != null -> {
            val (outW, outH) = imageSpec.outputDimensions(imagePreview.sourceWidth, imagePreview.sourceHeight)
            if (imageSpec.isIdentity) "$fileName · ${imagePreview.sourceWidth} × ${imagePreview.sourceHeight}"
            else "$fileName · ${imagePreview.sourceWidth} × ${imagePreview.sourceHeight} → $outW × $outH"
        }
        isVideo && videoDurationMs > 0L -> {
            val keptCount = videoTimeline.keptRanges().size
            val keptSummary = stringResource(
                Res.string.media_editor_video_kept_summary,
                noteeTimeOf(videoTimeline.totalKeptDurationMs()),
                noteeTimeOf(videoDurationMs),
            )
            val segmentsLabel = pluralStringResource(Res.plurals.media_editor_video_segments, keptCount, keptCount)
            "$fileName · $keptSummary · $segmentsLabel"
        }
        else -> fileName
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = side - 11.dp, end = side - 9.dp, top = if (isNarrow) 10.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(if (backHovered) Notee.colors.menuLit else Color.Transparent)
                .then(if (!isExporting) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = backInteraction,
                    indication = null,
                    enabled = !isExporting,
                    role = Role.Button,
                    onClick = onBack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionbarIconPack.ArrowLeft,
                contentDescription = stringResource(Res.string.media_editor_back),
                tint = Notee.colors.icon,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(Modifier.weight(1f).padding(start = 5.dp, end = 8.dp)) {
            Text(
                text = stringResource(
                    if (isVideo) Res.string.media_editor_video_title else Res.string.media_editor_image_title
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = words(
                    size = if (isNarrow) 18.sp else 20.sp,
                    weight = FontWeight.Bold,
                    color = Notee.colors.textDefault,
                    lineHeight = if (isNarrow) 22.sp else 24.sp,
                ),
            )
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = quiet(13.sp),
                modifier = Modifier.padding(top = 1.dp),
            )
        }

        if (isModified && !isExporting) {
            if (isNarrow) {
                val resetLabel = stringResource(Res.string.media_editor_reset)
                val resetInteraction = remember { MutableInteractionSource() }
                val resetHovered by resetInteraction.collectIsHoveredAsState()
                NoteeTooltip(labelResourceId = null, label = resetLabel) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(CornerShapeInSize))
                            .background(if (resetHovered) Notee.colors.menuLit else Color.Transparent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = resetLabel }
                            .clickable(
                                interactionSource = resetInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onReset,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ResetIcon,
                            contentDescription = null,
                            tint = Notee.colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.padding(end = 4.dp).pointerHoverIcon(PointerIcon.Hand),
                    shape = RoundedCornerShape(CornerShapeInSize),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = ResetIcon,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(Res.string.media_editor_reset),
                        style = words(13.sp, FontWeight.Medium, Notee.colors.accent),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(if (closeHovered) Notee.colors.menuLit else Color.Transparent)
                .then(if (!isExporting) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = closeInteraction,
                    indication = null,
                    enabled = !isExporting,
                    role = Role.Button,
                    onClick = onClose,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = NoteeIconPack.X,
                contentDescription = stringResource(Res.string.media_editor_close),
                tint = Notee.colors.icon,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EditorBottom(
    legend: MutableStateFlow<String>,
    isNarrow: Boolean,
    side: Dp,
    canConfirm: Boolean,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val legendValue by legend.collectAsState()
    var isFocused by remember { mutableStateOf(false) }

    val legendField: @Composable (Modifier) -> Unit = { mod ->
        CompactField(
            value = legendValue,
            onValueChange = { legend.value = it },
            label = stringResource(Res.string.dialog_box_hint_legend),
            icon = ActionbarIconPack.Pencil,
            isFocused = isFocused,
            modifier = mod,
            fieldModifier = Modifier.onFocusChanged { isFocused = it.isFocused },
        )
    }
    val dismissButton: @Composable () -> Unit = {
        TextButton(
            onClick = onDismiss,
            enabled = !isExporting,
            modifier = Modifier.height(CONTROL).pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            contentPadding = PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
        ) {
            Text(text = stringResource(Res.string.dialog_box_dismiss_button), style = NoteeStyle())
        }
    }
    val confirmButton: @Composable (Modifier) -> Unit = { mod ->
        Button(
            onClick = onConfirm,
            enabled = canConfirm,
            modifier = mod.pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(CornerShapeInSize),
            contentPadding = PaddingValues(horizontal = 20.dp),
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = Notee.colors.insetBg,
                disabledContentColor = Notee.colors.textHint,
            ),
        ) {
            Text(
                text = stringResource(if (isExporting) Res.string.media_editor_exporting else Res.string.media_editor_add),
                maxLines = 1,
            )
        }
    }

    val around = Modifier.fillMaxWidth().padding(
        start = side,
        end = side,
        top = if (isNarrow) 12.dp else 14.dp,
        bottom = if (isNarrow) 14.dp else 16.dp,
    )
    if (isNarrow) {
        Column(around) {
            legendField(Modifier.fillMaxWidth().padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                dismissButton()
                Spacer(Modifier.width(6.dp))
                confirmButton(Modifier.weight(1f).height(44.dp))
            }
        }
    } else {
        Row(around, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { legendField(Modifier.widthIn(max = 380.dp).fillMaxWidth()) }
            Spacer(Modifier.width(16.dp))
            dismissButton()
            Spacer(Modifier.width(6.dp))
            confirmButton(Modifier.height(CONTROL).widthIn(min = 160.dp))
        }
    }
}
