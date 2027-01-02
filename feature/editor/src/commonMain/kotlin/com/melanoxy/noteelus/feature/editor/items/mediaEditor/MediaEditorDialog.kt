package com.melanoxy.noteelus.feature.editor.items.mediaEditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.melanoxy.noteelus.core.designsystem.icons.ResetIcon
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.platform.CropAspectPreset
import com.melanoxy.noteelus.core.platform.EditedImageResult
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.core.platform.ImagePreviewData
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoAudioTrack
import com.melanoxy.noteelus.core.platform.VideoCutTimeline
import com.melanoxy.noteelus.core.platform.VideoEffectTimeline
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.platform.VideoSegment
import com.melanoxy.noteelus.core.platform.editedFileNameFor
import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.core.platform.mapPreviewPositionToSourceMs
import com.melanoxy.noteelus.core.platform.mapSourcePositionToPreviewMs
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.filekit.core.extension
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.noteeTimeOf
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.CONTROL
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.CompactField
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.quiet
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.words
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.randomUUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_hint_legend
import com.melanoxy.noteelus.core.resources.media_editor_add
import com.melanoxy.noteelus.core.resources.media_editor_back
import com.melanoxy.noteelus.core.resources.media_editor_close
import com.melanoxy.noteelus.core.resources.media_editor_exporting
import com.melanoxy.noteelus.core.resources.media_editor_image_export_failed
import com.melanoxy.noteelus.core.resources.media_editor_image_title
import com.melanoxy.noteelus.core.resources.media_editor_reset
import com.melanoxy.noteelus.core.resources.media_editor_video_export_failed
import com.melanoxy.noteelus.core.resources.media_editor_video_kept_summary
import com.melanoxy.noteelus.core.resources.media_editor_video_segments
import com.melanoxy.noteelus.core.resources.media_editor_video_title
import com.melanoxy.noteelus.core.platform.platformFileSystem
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MEDIA_EDITOR_NARROW = 600.dp
private val MEDIA_EDITOR_MIN_HEIGHT = 320.dp
private const val FILMSTRIP_COUNT = 10

sealed interface MediaEditorSource {
    val displayName: String
    val extension: String

    data class Picked(val file: PlatformFile) : MediaEditorSource {
        override val displayName: String get() = file.name
        override val extension: String get() = file.extension
    }

    class ExistingImage(
        val path: String,
        override val displayName: String,
        val loadBytes: suspend () -> ByteArray?,
    ) : MediaEditorSource {
        override val extension: String
            get() = displayName.substringAfterLast('.', path.substringAfterLast('.', "png"))

        override fun equals(other: Any?): Boolean =
            other is ExistingImage && other.path == path && other.displayName == displayName

        override fun hashCode(): Int = 31 * path.hashCode() + displayName.hashCode()
    }

    class ExistingVideo(
        val path: String,
        override val displayName: String,
        val resolveLocalPath: suspend () -> String? = { path },
    ) : MediaEditorSource {
        override val extension: String
            get() = displayName.substringAfterLast('.', path.substringAfterLast('.', ""))

        override fun equals(other: Any?): Boolean =
            other is ExistingVideo && other.path == path && other.displayName == displayName

        override fun hashCode(): Int = 31 * path.hashCode() + displayName.hashCode()
    }
}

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
    MediaEditorDialog(
        source = MediaEditorSource.Picked(file),
        engine = engine,
        videoPlayer = videoPlayer,
        storage = storage,
        legend = legend,
        vaultState = vaultState,
        onBack = onBack,
        onClose = onClose,
        onConfirmImage = onConfirmImage,
        onConfirmVideo = { exportedTempPath, editedName ->
            onConfirmVideo(exportedTempPath, file, editedName)
        },
        hasAPointer = hasAPointer,
        initialPreviewImage = initialPreviewImage,
        initialVideoTimeline = initialVideoTimeline,
        initialVideoPositionMs = initialVideoPositionMs,
    )
}

@Composable
fun MediaEditorDialog(
    source: MediaEditorSource,
    engine: MediaEditorEngine,
    videoPlayer: VideoPlayer?,
    storage: FileStorageManager,
    legend: MutableStateFlow<String>,
    vaultState: StateFlow<VaultState>?,
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onConfirmImage: suspend (EditedImageResult) -> Unit = {},
    onConfirmVideo: suspend (exportedTempPath: String?, editedName: String) -> Unit,
    confirmLabelRes: StringResource = Res.string.media_editor_add,
    requireChangesToConfirm: Boolean = false,
    hasAPointer: Boolean = remember { platformIsDesktop() },
    initialPreviewImage: ImagePreviewData? = null,
    initialVideoTimeline: VideoCutTimeline? = null,
    initialVideoPositionMs: Long = 0L,
) {
    val close by rememberUpdatedState(onClose)
    if (vaultState != null) {
        val open = vaultState.collectAsState().value.open
        val atFirst = remember(source) { open }
        LaunchedEffect(open) { if (!open.containsAll(atFirst)) close() }
    }

    val isVideo = remember(source) {
        source is MediaEditorSource.ExistingVideo || FileType.fromExtension(source.extension) == FileType.VIDEO
    }
    val density = LocalDensity.current
    var roomLeft by remember { mutableStateOf(Dp.Infinity) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().onSizeChanged { roomLeft = with(density) { it.height.toDp() } })

    val configuration = LocalAppConfiguration.current
    val isNarrow = configuration.screenWidthInDp < MEDIA_EDITOR_NARROW
    val width = if (isNarrow) configuration.screenWidthInDp - 16.dp else min(configuration.screenWidthInDp * 0.92f, 940.dp)
    val height = if (isNarrow) min(configuration.screenHeightInDp, roomLeft) - 16.dp
        else min(min(configuration.screenHeightInDp * 0.9f, roomLeft - 24.dp), 800.dp)

    // Image state
    var originalImageBytes by remember(source) { mutableStateOf<ByteArray?>(null) }
    var rawImageBytes by remember(source) { mutableStateOf<ByteArray?>(null) }
    var inpaintHistory by remember(source) { mutableStateOf<List<ByteArray>>(emptyList()) }
    var imagePreview by remember(source) { mutableStateOf(initialPreviewImage) }
    var imageSpec by remember(source) { mutableStateOf(ImageEditSpec()) }
    var selectedPreset by remember(source) { mutableStateOf(CropAspectPreset.Free) }
    var isMagicEraserActive by remember(source) { mutableStateOf(false) }
    var eraserStrokes by remember(source) { mutableStateOf<List<InpaintBrushStroke>>(emptyList()) }
    var eraserBrushRadiusNorm by remember(source) { mutableStateOf(0.035f) }
    var isMagicEraserRunning by remember(source) { mutableStateOf(false) }
    var magicEraserError by remember(source) { mutableStateOf<String?>(null) }

    // Video state
    var stagedInputTempName by remember(source) { mutableStateOf<String?>(null) }
    var localVideoPath by remember(source) { mutableStateOf<String?>(null) }
    var loadedVideo by remember(source) { mutableStateOf<Video?>(null) }
    var videoPoster by remember(source) { mutableStateOf<VideoPoster?>(null) }
    var videoDurationMs by remember(source) { mutableStateOf(0L) }
    var videoThumbnails by remember(source) { mutableStateOf<List<ImageBitmap?>>(emptyList()) }
    var videoTimeline by remember(source) { mutableStateOf(initialVideoTimeline ?: VideoCutTimeline.full(0L)) }
    var videoEffects by remember(source) { mutableStateOf(VideoEffectTimeline()) }
    var selectedEffectId by remember(source) { mutableStateOf<Long?>(null) }
    var selectedSegmentId by remember(source) {
        mutableStateOf(
            initialVideoTimeline?.segments?.firstOrNull { !it.kept }?.id
                ?: initialVideoTimeline?.segments?.firstOrNull()?.id
                ?: 1L
        )
    }
    var videoPositionMs by remember(source) { mutableStateOf(initialVideoPositionMs) }
    var isVideoPlaying by remember(source) { mutableStateOf(false) }
    var audioTracks by remember(source) { mutableStateOf<List<VideoAudioTrack>>(emptyList()) }
    var defaultAudioTrackIndex by remember(source) { mutableStateOf<Int?>(null) }
    var selectedAudioTrackIndex by remember(source) { mutableStateOf<Int?>(null) }

    var previewVideo by remember(source) { mutableStateOf<Video?>(null) }
    var previewVideoPath by remember(source) { mutableStateOf<String?>(null) }
    var previewVideoRanges by remember(source) { mutableStateOf<List<LongRange>>(emptyList()) }
    var previewVideoAudioIndex by remember(source) { mutableStateOf<Int?>(null) }
    var isPreparingPreview by remember(source) { mutableStateOf(false) }
    var previewBuildJob by remember(source) { mutableStateOf<Job?>(null) }
    val dialogFocusRequester = remember(source) { FocusRequester() }
    var hasDialogFocus by remember(source) { mutableStateOf(false) }
    var isLegendFocused by remember(source) { mutableStateOf(false) }
    var isEffectTextFocused by remember(source) { mutableStateOf(false) }

    var lastDecodedFrameMs by remember(source) { mutableStateOf<Long?>(null) }
    val initialLegend = remember(source) { legend.value }
    val currentLegend by legend.collectAsState()

    var isLoading by remember(source) { mutableStateOf(true) }
    var isExporting by remember(source) { mutableStateOf(false) }
    var exportProgress by remember(source) { mutableStateOf(0f) }
    var errorRes by remember(source) { mutableStateOf<StringResource?>(null) }
    val supportsExportForFile = remember(source, engine) { engine.supportsVideoExportFor(source.displayName) }
    val scope = rememberCoroutineScope()

    fun deleteTempPath(path: String?) {
        if (path != null) runCatching { platformFileSystem.delete(path.toPath(), mustExist = false) }
    }

    fun releasePreviewVideo() {
        previewBuildJob?.cancel()
        previewBuildJob = null
        isPreparingPreview = false
        if (loadedVideo == null && isVideoPlaying) {
            isVideoPlaying = false
        }
        previewVideo?.pause()
        previewVideo?.release()
        previewVideo = null
        previewVideoRanges = emptyList()
        previewVideoAudioIndex = null
        val path = previewVideoPath
        previewVideoPath = null
        deleteTempPath(path)
    }

    // Cleanup video player & staged temp files on dispose
    DisposableEffect(source) {
        onDispose {
            val previewPath = previewVideoPath
            releasePreviewVideo()
            loadedVideo?.release()
            loadedVideo = null
            deleteTempPath(previewPath)
            stagedInputTempName?.let { tempName ->
                runCatching {
                    val target = storage.getTempStoragePath().toPath() / tempName
                    platformFileSystem.delete(target, mustExist = false)
                }
            }
        }
    }

    LaunchedEffect(loadedVideo, selectedAudioTrackIndex) {
        loadedVideo?.setMuted(selectedAudioTrackIndex == -1)
    }

    LaunchedEffect(selectedEffectId, videoEffects) {
        val sel = videoEffects.effectById(selectedEffectId)
        if (sel == null || sel.type != com.melanoxy.noteelus.core.platform.VideoEffectType.TEXT) {
            isEffectTextFocused = false
        }
    }

    LaunchedEffect(hasDialogFocus, isVideo, isLoading, isExporting, isLegendFocused, isEffectTextFocused) {
        if (isVideo && !isLoading && !isExporting && !isLegendFocused && !isEffectTextFocused && !hasDialogFocus) {
            withFrameNanos { }
            if (!hasDialogFocus && !isLegendFocused && !isEffectTextFocused) {
                runCatching { dialogFocusRequester.requestFocus() }
            }
        }
    }

    // Load media
    LaunchedEffect(source) {
        isLoading = true
        errorRes = null
        if (!isVideo && (source is MediaEditorSource.Picked || source is MediaEditorSource.ExistingImage)) {
            val bytes = when (source) {
                is MediaEditorSource.Picked -> runCatching { source.file.readBytes() }.getOrNull()
                is MediaEditorSource.ExistingImage -> runCatching { source.loadBytes() }.getOrNull()
                else -> null
            }
            if (bytes == null) {
                errorRes = Res.string.media_editor_image_export_failed
                isLoading = false
                return@LaunchedEffect
            }
            originalImageBytes = bytes
            rawImageBytes = bytes
            val decoded = imagePreview ?: engine.decodeImagePreview(bytes, maxDimensionPx = 1600)
            imagePreview = decoded
            if (decoded == null) {
                errorRes = Res.string.media_editor_image_export_failed
            }
            isLoading = false
        } else {
            val resolvedPath = when (source) {
                is MediaEditorSource.ExistingVideo -> runCatching { source.resolveLocalPath() }.getOrNull()?.takeIf { path ->
                    runCatching { platformFileSystem.exists(path.toPath()) }.getOrDefault(false)
                }
                is MediaEditorSource.ExistingImage -> null
                is MediaEditorSource.Picked -> {
                    val file = source.file
                    val directPath = file.path?.takeIf { path ->
                        runCatching { platformFileSystem.exists(path.toPath()) }.getOrDefault(false)
                    }
                    directPath ?: runCatching {
                        val ext = file.extension.lowercase().ifBlank { "mp4" }
                        val tempName = "edit-src-$randomUUID.$ext"
                        val tempDir = storage.getTempStoragePath().toPath()
                        withContext(Dispatchers.Default) {
                            platformFileSystem.createDirectories(tempDir)
                            val dst = tempDir / tempName
                            val input = file.getStream()
                            try {
                                val sink = platformFileSystem.sink(dst).buffer()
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
                }
            }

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

            if (videoPlayer != null && videoPlayer.playsItself(source.displayName)) {
                val loaded = runCatching { videoPlayer.load(resolvedPath) }.getOrNull()
                if (loaded != null) {
                    loadedVideo = loaded
                    if (dur <= 0L) dur = loaded.durationMillis.coerceAtLeast(0L)
                }
            }
            videoDurationMs = dur
            val tracks = runCatching { engine.probeVideoAudioTracks(resolvedPath) }.getOrDefault(emptyList())
            val defIdx = tracks.indexOfFirst { it.isDefault }.takeIf { it >= 0 }
                ?: if (tracks.isNotEmpty()) 0 else null
            audioTracks = tracks
            defaultAudioTrackIndex = defIdx
            selectedAudioTrackIndex = defIdx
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

    // Live throttled frame preview when scrubbing a container without native live playback (e.g. MKV/WebM/AVI)
    LaunchedEffect(localVideoPath, loadedVideo, videoDurationMs) {
        val path = localVideoPath ?: return@LaunchedEffect
        if (loadedVideo != null || videoDurationMs <= 0L) return@LaunchedEffect
        snapshotFlow { videoPositionMs }
            .conflate()
            .collect { targetMs ->
                if (isVideoPlaying) return@collect
                if (previewVideo != null && mapSourcePositionToPreviewMs(previewVideoRanges, targetMs) != null) {
                    return@collect
                }
                if (lastDecodedFrameMs == targetMs && videoPoster?.picture != null) return@collect
                val frame = runCatching { engine.extractVideoFrame(path, 960, targetMs) }.getOrNull()
                if (frame != null) {
                    val prev = videoPoster
                    videoPoster = VideoPoster(
                        picture = frame,
                        width = prev?.width?.takeIf { it > 0 } ?: frame.width,
                        height = prev?.height?.takeIf { it > 0 } ?: frame.height,
                        durationMillis = videoDurationMs,
                    )
                    lastDecodedFrameMs = targetMs
                }
            }
    }

    // Playback loop that skips cut-out passages (or maps preview-clip progress back to timeline ms)
    LaunchedEffect(loadedVideo, previewVideo, isVideoPlaying) {
        val nativePlayer = loadedVideo
        val clipPlayer = previewVideo
        if (nativePlayer != null) {
            while (isVideoPlaying) {
                val pos = nativePlayer.positionMillis
                videoPositionMs = pos
                val target = videoTimeline.playbackTargetFor(pos)
                if (target == -1L) {
                    nativePlayer.setPlaybackRate(1f)
                    nativePlayer.pause()
                    isVideoPlaying = false
                    val startKept = videoTimeline.keptRanges().firstOrNull()?.first ?: 0L
                    nativePlayer.seekTo(startKept)
                    videoPositionMs = startKept
                } else if (target != null && target >= 0L) {
                    nativePlayer.seekTo(target)
                    videoPositionMs = target
                } else if (!nativePlayer.isPlaying) {
                    nativePlayer.setPlaybackRate(1f)
                    isVideoPlaying = false
                } else {
                    nativePlayer.setPlaybackRate(videoEffects.speedAt(pos))
                }
                delay(25L)
            }
            nativePlayer.setPlaybackRate(1f)
        } else if (clipPlayer != null) {
            val totalPreviewDur = previewVideoRanges.sumOf { (it.last - it.first).coerceAtLeast(0L) }
            while (isVideoPlaying) {
                val pPos = clipPlayer.positionMillis
                videoPositionMs = mapPreviewPositionToSourceMs(previewVideoRanges, pPos)
                if (!clipPlayer.isPlaying || (totalPreviewDur > 0L && pPos >= totalPreviewDur - 30L)) {
                    clipPlayer.pause()
                    isVideoPlaying = false
                    clipPlayer.seekTo(0L)
                    videoPositionMs = previewVideoRanges.firstOrNull()?.first ?: 0L
                }
                delay(25L)
            }
        }
    }

    val audioChanged = selectedAudioTrackIndex != null && selectedAudioTrackIndex != defaultAudioTrackIndex
    val isModified = if (!isVideo) (!imageSpec.isIdentity || inpaintHistory.isNotEmpty()) else (!videoTimeline.isUnmodified() || !videoEffects.isEmpty || audioChanged)
    val hasAnyEdit = isModified || currentLegend != initialLegend
    val canPlayPreview = loadedVideo != null ||
        (videoPlayer != null && videoPlayer.playsItself("preview.mp4") && supportsExportForFile && videoDurationMs > 0L)

    fun updateTimeline(updated: VideoCutTimeline) {
        if (updated != videoTimeline) {
            releasePreviewVideo()
        }
        videoTimeline = updated
        if (updated.segments.none { it.id == selectedSegmentId }) {
            selectedSegmentId = updated.segments.firstOrNull()?.id ?: -1L
        }
    }

    fun seekToMs(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, videoDurationMs)
        videoPositionMs = clamped
        val native = loadedVideo
        if (native != null) {
            native.seekTo(clamped)
            return
        }
        val pv = previewVideo
        if (pv != null) {
            if (isVideoPlaying) {
                pv.pause()
                isVideoPlaying = false
            }
            val offset = mapSourcePositionToPreviewMs(previewVideoRanges, clamped)
            if (offset != null) {
                pv.seekTo(offset)
            } else {
                releasePreviewVideo()
            }
        }
    }

    fun stepSeek(deltaMs: Long) {
        val clamped = (videoPositionMs + deltaMs).coerceIn(0L, videoDurationMs)
        videoTimeline.segmentAt(clamped)?.let { selectedSegmentId = it.id }
        seekToMs(clamped)
    }

    fun togglePlay() {
        if (isPreparingPreview) {
            previewBuildJob?.cancel()
            previewBuildJob = null
            isPreparingPreview = false
            return
        }
        val native = loadedVideo
        if (native != null) {
            if (isVideoPlaying) {
                native.pause()
                isVideoPlaying = false
            } else {
                val startAt = videoTimeline.playbackTargetFor(videoPositionMs)
                if (startAt == -1L) {
                    val firstKept = videoTimeline.keptRanges().firstOrNull()?.first ?: 0L
                    native.seekTo(firstKept)
                    videoPositionMs = firstKept
                } else if (startAt != null && startAt >= 0L) {
                    native.seekTo(startAt)
                    videoPositionMs = startAt
                }
                native.setMuted(selectedAudioTrackIndex == -1)
                native.play()
                isVideoPlaying = true
            }
            return
        }
        val pv = previewVideo
        if (isVideoPlaying && pv != null) {
            pv.pause()
            videoPositionMs = mapPreviewPositionToSourceMs(previewVideoRanges, pv.positionMillis)
            isVideoPlaying = false
            return
        }
        if (!canPlayPreview) return
        val vp = videoPlayer ?: return
        val srcPath = localVideoPath ?: return
        val target = videoTimeline.playbackTargetFor(videoPositionMs)
        val firstKeptStart = videoTimeline.keptRanges().firstOrNull()?.first ?: return
        val effectiveStartMs = when {
            target == -1L -> firstKeptStart
            target != null -> target
            else -> videoPositionMs.coerceIn(0L, videoDurationMs)
        }
        val cachedOffset = if (pv != null && previewVideoAudioIndex == selectedAudioTrackIndex && previewVideoRanges.isNotEmpty()) {
            val expectedFromCacheStart = videoTimeline.previewRangesFrom(previewVideoRanges.first().first, 30_000L)
            if (previewVideoRanges == expectedFromCacheStart) {
                mapSourcePositionToPreviewMs(previewVideoRanges, effectiveStartMs)
            } else null
        } else null
        if (pv != null && cachedOffset != null) {
            pv.seekTo(cachedOffset)
            videoPositionMs = effectiveStartMs
            pv.play()
            isVideoPlaying = true
            return
        }
        val ranges = videoTimeline.previewRangesFrom(effectiveStartMs, maxDurationMs = 30_000L)
        if (ranges.isEmpty()) return
        val audioChoice = selectedAudioTrackIndex
        releasePreviewVideo()
        isPreparingPreview = true
        previewBuildJob = scope.launch {
            var outPath: String? = null
            try {
                val tempDir = storage.getTempStoragePath().toPath()
                withContext(Dispatchers.Default) {
                    platformFileSystem.createDirectories(tempDir)
                }
                val renderedPath = (tempDir / "edit-preview-$randomUUID.mp4").toString()
                outPath = renderedPath
                val res = engine.exportVideoPreview(
                    sourcePath = srcPath,
                    keptRanges = ranges,
                    outputPath = renderedPath,
                    selectedAudioTrackIndex = audioChoice,
                    maxWidth = 854,
                )
                if (res.isSuccess) {
                    val loaded = vp.load(renderedPath)
                    previewVideo = loaded
                    previewVideoPath = renderedPath
                    previewVideoRanges = ranges
                    previewVideoAudioIndex = audioChoice
                    videoPositionMs = ranges.first().first
                    loaded.play()
                    isVideoPlaying = true
                } else {
                    deleteTempPath(renderedPath)
                    errorRes = Res.string.media_editor_video_export_failed
                }
            } catch (e: CancellationException) {
                deleteTempPath(outPath)
                throw e
            } catch (_: Throwable) {
                deleteTempPath(outPath)
            } finally {
                isPreparingPreview = false
                previewBuildJob = null
            }
        }
    }

    fun restartPlayback() {
        if (videoDurationMs <= 0L) return
        val firstKept = videoTimeline.keptRanges().firstOrNull()?.first ?: 0L
        videoTimeline.segmentAt(firstKept)?.let { selectedSegmentId = it.id }
        val native = loadedVideo
        if (native != null) {
            native.seekTo(firstKept)
            videoPositionMs = firstKept
            native.setMuted(selectedAudioTrackIndex == -1)
            native.play()
            isVideoPlaying = true
            return
        }
        if (isPreparingPreview) {
            previewBuildJob?.cancel()
            previewBuildJob = null
            isPreparingPreview = false
        }
        if (isVideoPlaying) {
            previewVideo?.pause()
            isVideoPlaying = false
        }
        videoPositionMs = firstKept
        if (canPlayPreview) {
            togglePlay()
        } else {
            seekToMs(firstKept)
        }
    }

    val canConfirm = !isLoading && !isExporting && !isMagicEraserRunning && (!requireChangesToConfirm || hasAnyEdit) && (if (!isVideo) {
        rawImageBytes != null && imagePreview != null
    } else {
        localVideoPath != null && ((videoTimeline.isUnmodified() && videoEffects.isEmpty && !audioChanged) || supportsExportForFile)
    })

    Dialog(
        onDismissRequest = { if (!isExporting) (onBack ?: onClose)() },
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
                    .height(height.coerceAtLeast(MEDIA_EDITOR_MIN_HEIGHT))
                    .onFocusChanged { hasDialogFocus = it.hasFocus }
                    .focusRequester(dialogFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (!isVideo || isLoading || isExporting || isLegendFocused || isEffectTextFocused) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Escape -> if (event.type == KeyEventType.KeyDown && selectedEffectId != null) {
                                selectedEffectId = null
                                true
                            } else false
                            Key.Spacebar -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    togglePlay()
                                }
                                true
                            }
                            Key.DirectionLeft -> if (event.type == KeyEventType.KeyDown) {
                                stepSeek(if (event.isShiftPressed) -1_000L else -100L)
                                true
                            } else false
                            Key.DirectionRight -> if (event.type == KeyEventType.KeyDown) {
                                stepSeek(if (event.isShiftPressed) 1_000L else 100L)
                                true
                            } else false
                            Key.I -> if (event.type == KeyEventType.KeyDown && supportsExportForFile) {
                                applyVideoTrimStart(videoTimeline, videoPositionMs, ::updateTimeline) { selectedSegmentId = it }
                                true
                            } else false
                            Key.O -> if (event.type == KeyEventType.KeyDown && supportsExportForFile) {
                                applyVideoTrimEnd(videoTimeline, videoPositionMs, ::updateTimeline) { selectedSegmentId = it }
                                true
                            } else false
                            Key.S -> if (event.type == KeyEventType.KeyDown && supportsExportForFile) {
                                applyVideoSplit(videoTimeline, videoPositionMs, ::updateTimeline) { selectedSegmentId = it }
                                true
                            } else false
                            Key.Delete, Key.Backspace -> if (event.type == KeyEventType.KeyDown && selectedEffectId != null) {
                                videoEffects = videoEffects.removeEffect(selectedEffectId!!)
                                selectedEffectId = null
                                true
                            } else false
                            else -> false
                        }
                    },
                shape = RoundedCornerShape(CornerShapeInSize),
                elevation = CardDefaults.cardElevation(defaultElevation = BigElevation),
                colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
            ) {
                val side = if (isNarrow) 16.dp else 24.dp
                Column(Modifier.fillMaxSize()) {
                    // Header
                    EditorHeader(
                        fileName = source.displayName,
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
                                eraserStrokes = emptyList()
                                magicEraserError = null
                                val orig = originalImageBytes
                                if (inpaintHistory.isNotEmpty() && orig != null) {
                                    inpaintHistory = emptyList()
                                    rawImageBytes = orig
                                    scope.launch {
                                        engine.decodeImagePreview(orig, maxDimensionPx = 1600)?.let { imagePreview = it }
                                    }
                                }
                            } else {
                                releasePreviewVideo()
                                videoTimeline = VideoCutTimeline.full(videoDurationMs)
                                videoEffects = VideoEffectTimeline()
                                selectedEffectId = null
                                isEffectTextFocused = false
                                selectedSegmentId = videoTimeline.segments.firstOrNull()?.id ?: 1L
                                loadedVideo?.setPlaybackRate(1f)
                                loadedVideo?.seekTo(0L)
                                videoPositionMs = 0L
                                selectedAudioTrackIndex = defaultAudioTrackIndex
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
                                originalName = source.displayName,
                                spec = imageSpec,
                                selectedPreset = selectedPreset,
                                isTouch = !hasAPointer,
                                isNarrow = isNarrow,
                                onSpecChange = { imageSpec = it },
                                onPresetChange = { selectedPreset = it },
                                isMagicEraserActive = isMagicEraserActive,
                                onToggleMagicEraser = {
                                    isMagicEraserActive = !isMagicEraserActive
                                    magicEraserError = null
                                },
                                eraserStrokes = eraserStrokes,
                                eraserBrushRadiusNorm = eraserBrushRadiusNorm,
                                onBrushRadiusChange = { eraserBrushRadiusNorm = it },
                                onAddEraserStroke = { stroke ->
                                    eraserStrokes = eraserStrokes + stroke
                                    magicEraserError = null
                                },
                                onClearEraserStrokes = { eraserStrokes = emptyList() },
                                onApplyMagicEraser = {
                                    val bytes = rawImageBytes ?: return@ImageEditorContent
                                    val strokes = eraserStrokes
                                    if (strokes.isEmpty() || isMagicEraserRunning) return@ImageEditorContent
                                    isMagicEraserRunning = true
                                    magicEraserError = null
                                    scope.launch {
                                        val res = LocalAiBridge.service.inpaintImage(bytes, strokes)
                                        res.onSuccess { inpainted ->
                                            val decoded = engine.decodeImagePreview(inpainted, maxDimensionPx = 1600)
                                            if (decoded != null) {
                                                inpaintHistory = inpaintHistory + bytes
                                                rawImageBytes = inpainted
                                                imagePreview = decoded
                                                eraserStrokes = emptyList()
                                            }
                                        }.onFailure { err ->
                                            magicEraserError = err.message ?: "Magic Eraser failed"
                                        }
                                        isMagicEraserRunning = false
                                    }
                                },
                                onUndoMagicEraser = {
                                    val prev = inpaintHistory.lastOrNull() ?: return@ImageEditorContent
                                    inpaintHistory = inpaintHistory.dropLast(1)
                                    rawImageBytes = prev
                                    eraserStrokes = emptyList()
                                    scope.launch {
                                        engine.decodeImagePreview(prev, maxDimensionPx = 1600)?.let { imagePreview = it }
                                    }
                                },
                                canUndoMagicEraser = inpaintHistory.isNotEmpty(),
                                isMagicEraserRunning = isMagicEraserRunning,
                                magicEraserError = magicEraserError,
                                modifier = Modifier.fillMaxSize(),
                            )
                            isVideo && localVideoPath != null -> VideoEditorContent(
                                video = loadedVideo ?: previewVideo,
                                fallbackPoster = videoPoster,
                                durationMs = videoDurationMs,
                                thumbnails = videoThumbnails,
                                timeline = videoTimeline,
                                effects = videoEffects,
                                selectedEffectId = selectedEffectId,
                                supportsEffects = engine.supportsVideoEffects && supportsExportForFile,
                                selectedSegmentId = selectedSegmentId,
                                positionMs = videoPositionMs,
                                isPlaying = isVideoPlaying,
                                canPlay = canPlayPreview,
                                isPreparingPreview = isPreparingPreview,
                                supportsExport = supportsExportForFile,
                                isNarrow = isNarrow,
                                audioTracks = audioTracks,
                                selectedAudioTrackIndex = selectedAudioTrackIndex,
                                onSelectAudioTrack = { trackIdx ->
                                    if (trackIdx != selectedAudioTrackIndex) {
                                        releasePreviewVideo()
                                        selectedAudioTrackIndex = trackIdx
                                    }
                                },
                                onTimelineChange = ::updateTimeline,
                                onEffectsChange = { updated ->
                                    videoEffects = updated
                                    if (selectedEffectId != null && updated.effectById(selectedEffectId) == null) {
                                        selectedEffectId = null
                                    }
                                },
                                onSelectEffect = { selectedEffectId = it },
                                onEffectTextFocusChanged = { isEffectTextFocused = it },
                                onSelectSegment = { selectedSegmentId = it },
                                onSeek = ::seekToMs,
                                onStepSeek = ::stepSeek,
                                onTogglePlay = ::togglePlay,
                                onRestartPlayback = ::restartPlayback,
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
                        confirmLabelRes = confirmLabelRes,
                        onLegendFocusChanged = { isLegendFocused = it },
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
                                        // Magic Eraser outputs PNG bytes; when no crop/rotate is applied on top,
                                        // ensure the filename/extension reflects PNG so PNG bytes are never saved as .jpg.
                                        val confirmName = if (inpaintHistory.isNotEmpty() && imageSpec.isIdentity) {
                                            editedFileNameFor(source.displayName, "png").first
                                        } else {
                                            source.displayName
                                        }
                                        val edited = engine.applyImageEdit(bytes, confirmName, imageSpec)
                                        onConfirmImage(edited)
                                    } else if (videoTimeline.isUnmodified() && videoEffects.isEmpty && !audioChanged) {
                                        releasePreviewVideo()
                                        loadedVideo?.pause()
                                        isVideoPlaying = false
                                        loadedVideo?.release()
                                        loadedVideo = null
                                        onConfirmVideo(null, source.displayName)
                                    } else {
                                        val srcPath = localVideoPath ?: return@launch
                                        releasePreviewVideo()
                                        loadedVideo?.pause()
                                        isVideoPlaying = false
                                        loadedVideo?.release()
                                        loadedVideo = null

                                        var exportedOutPath: String? = null
                                        try {
                                            val outTempName = "edit-out-$randomUUID.mp4"
                                            val tempDir = storage.getTempStoragePath().toPath()
                                            withContext(Dispatchers.Default) {
                                                platformFileSystem.createDirectories(tempDir)
                                            }
                                            val outPath = (tempDir / outTempName).toString()
                                            exportedOutPath = outPath
                                            val res = if (!videoEffects.isEmpty) {
                                                engine.exportVideoWithEffects(
                                                    sourcePath = srcPath,
                                                    keptRanges = videoTimeline.keptRanges(),
                                                    effects = videoEffects,
                                                    outputPath = outPath,
                                                    selectedAudioTrackIndex = selectedAudioTrackIndex,
                                                    onProgress = { exportProgress = it },
                                                )
                                            } else {
                                                engine.exportVideoSegments(
                                                    sourcePath = srcPath,
                                                    keptRanges = videoTimeline.keptRanges(),
                                                    outputPath = outPath,
                                                    selectedAudioTrackIndex = selectedAudioTrackIndex,
                                                    onProgress = { exportProgress = it },
                                                )
                                            }
                                            if (res.isSuccess) {
                                                val (editedName, _) = editedFileNameFor(source.displayName, "mp4")
                                                exportedOutPath = null
                                                onConfirmVideo(outPath, editedName)
                                            } else {
                                                deleteTempPath(outPath)
                                                exportedOutPath = null
                                                errorRes = Res.string.media_editor_video_export_failed
                                            }
                                        } catch (t: Throwable) {
                                            deleteTempPath(exportedOutPath)
                                            throw t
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
private fun EditorHeaderIconButton(
    icon: ImageVector,
    contentDescription: String?,
    iconSize: Dp,
    tint: Color = Notee.colors.icon,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(if (hovered && enabled) Notee.colors.menuLit else Color.Transparent)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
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
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onReset: () -> Unit,
) {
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
            .padding(
                start = if (onBack != null) side - 11.dp else side,
                end = side - 9.dp,
                top = if (isNarrow) 10.dp else 16.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            EditorHeaderIconButton(
                icon = ActionbarIconPack.ArrowLeft,
                contentDescription = stringResource(Res.string.media_editor_back),
                iconSize = 20.dp,
                enabled = !isExporting,
                onClick = onBack,
            )
        }

        Column(Modifier.weight(1f).padding(start = if (onBack != null) 5.dp else 0.dp, end = 8.dp)) {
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
                NoteeTooltip(labelResourceId = null, label = resetLabel) {
                    EditorHeaderIconButton(
                        icon = ResetIcon,
                        contentDescription = null,
                        iconSize = 18.dp,
                        tint = Notee.colors.accent,
                        modifier = Modifier.semantics { contentDescription = resetLabel },
                        onClick = onReset,
                    )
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

        EditorHeaderIconButton(
            icon = NoteeIconPack.X,
            contentDescription = stringResource(Res.string.media_editor_close),
            iconSize = 18.dp,
            enabled = !isExporting,
            onClick = onClose,
        )
    }
}

@Composable
private fun EditorBottom(
    legend: MutableStateFlow<String>,
    isNarrow: Boolean,
    side: Dp,
    canConfirm: Boolean,
    isExporting: Boolean,
    confirmLabelRes: StringResource,
    onLegendFocusChanged: (Boolean) -> Unit = {},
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
            fieldModifier = Modifier.onFocusChanged {
                isFocused = it.isFocused
                onLegendFocusChanged(it.isFocused)
            },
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
                text = stringResource(if (isExporting) Res.string.media_editor_exporting else confirmLabelRes),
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
