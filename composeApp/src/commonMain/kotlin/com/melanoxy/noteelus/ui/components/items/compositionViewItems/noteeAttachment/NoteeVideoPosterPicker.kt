package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.notee.NOTEE_VIDEO_POSTER
import com.melanoxy.noteelus.core.notee.noteeVideoPosterValue
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonLook
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.components.iconButtonBackground
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.IconSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_crop_apply
import com.melanoxy.noteelus.core.resources.composition_crop_cancel
import com.melanoxy.noteelus.core.resources.composition_crop_reset
import com.melanoxy.noteelus.core.resources.composition_video_poster_back_1s
import com.melanoxy.noteelus.core.resources.composition_video_poster_forward_1s
import com.melanoxy.noteelus.core.resources.composition_video_poster_picker
import com.melanoxy.noteelus.core.resources.composition_video_poster_step_back
import com.melanoxy.noteelus.core.resources.composition_video_poster_step_forward
import com.melanoxy.noteelus.core.resources.composition_video_poster_unavailable
import com.melanoxy.noteelus.core.resources.composition_video_seek
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

private const val POSTER_FILMSTRIP_FRAMES = 7
private const val POSTER_SCRUB_DEBOUNCE_MILLIS = 40L
private const val POSTER_STEP_SMALL_MILLIS = 100L
private const val POSTER_STEP_LARGE_MILLIS = 1_000L
private const val USUAL_POSTER_RATIO = 16f / 9f
private val PosterPickerControlsRoom = 176.dp
private val MinPosterHeight = 140.dp
private val FilmstripHeight = 44.dp
private val NarrowStepRowWidth = 280.dp

// Inline preview frame picker for a video: shows the decoded frame at draftMillis, a filmstrip
// timeline scrubber, fine step buttons, and Annuler / Réinitialiser / Valider in NoteeBarUnder
@Composable
internal fun NoteeVideoPosterPicker(
    controls: NoteePictureControls,
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = controls.isTouch,
        onBackCompleted = { controls.endPosterPicker() },
    )
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }
    val view = remember { BringIntoViewRequester() }
    val colors = Notee.colors
    val density = LocalDensity.current
    val label = stringResource(Res.string.composition_video_poster_picker)

    var previewPoster by remember(file.playbackKey) { mutableStateOf<VideoPoster?>(null) }
    var loadFailed by remember(file.playbackKey) { mutableStateOf(false) }
    var isDecoding by remember(file.playbackKey) { mutableStateOf(true) }
    var isScrubbing by remember(file.playbackKey) { mutableStateOf(false) }
    var cardWidthPx by remember(file.playbackKey) { mutableStateOf(640) }
    var thumbnails by remember(file.playbackKey) { mutableStateOf<List<ImageBitmap?>>(emptyList()) }

    DisposableEffect(file.playbackKey) {
        onDispose { uiState.onClosePosterSession() }
    }

    val durationMillis = previewPoster?.durationMillis?.takeIf { it > 0L } ?: 0L
    val ratio = previewPoster?.takeIf { it.width > 0 && it.height > 0 }?.let {
        (it.width / it.height.toFloat()).coerceIn(0.4f, 3f)
    } ?: USUAL_POSTER_RATIO

    LaunchedEffect(previewPoster != null) {
        if (previewPoster != null) runCatching { view.bringIntoView() }
    }

    val debounceMillis = if (file.path.isEmpty()) 140L else POSTER_SCRUB_DEBOUNCE_MILLIS
    LaunchedEffect(file.playbackKey) {
        snapshotFlow { controls.posterDraftMillis to isScrubbing }.collectLatest { (target, dragging) ->
            if (dragging) delay(debounceMillis)
            isDecoding = true
            val decodeWidth = maxOf(cardWidthPx, 640)
            val decoded = uiState.posterAt(file, decodeWidth, target)
            isDecoding = false
            if (decoded != null && decoded.picture != null) {
                previewPoster = decoded
                loadFailed = false
            } else if (previewPoster == null) {
                loadFailed = true
            }
        }
    }

    LaunchedEffect(file.playbackKey, durationMillis) {
        if (durationMillis <= 0L) return@LaunchedEffect
        val maxTarget = if (durationMillis > 100L) durationMillis - 50L else durationMillis
        val timestamps = List(POSTER_FILMSTRIP_FRAMES) { index ->
            if (POSTER_FILMSTRIP_FRAMES <= 1) 0L
            else (maxTarget * index) / (POSTER_FILMSTRIP_FRAMES - 1)
        }
        thumbnails = uiState.thumbnailsOf(file, timestamps, 160)
    }

    fun clampMillis(target: Long): Long =
        if (durationMillis > 0L) target.coerceIn(0L, durationMillis) else target.coerceAtLeast(0L)

    fun stepBy(deltaMillis: Long) {
        isScrubbing = false
        controls.posterDraftMillis = clampMillis(controls.posterDraftMillis + deltaMillis)
    }

    fun applyChoice() {
        val chosenMillis = clampMillis(controls.posterDraftMillis)
        val value = noteeVideoPosterValue(chosenMillis)
        val current = file.look.posterMillis?.let(::noteeVideoPosterValue)
        if (value != current) {
            uiState.onPictureKey?.invoke(file, NOTEE_VIDEO_POSTER, value)
        }
        uiState.onCommitPoster?.invoke(file, chosenMillis, previewPoster)
        controls.endPosterPicker()
    }

    fun resetChoice() {
        if (file.look.posterMillis != null) {
            uiState.onPictureKey?.invoke(file, NOTEE_VIDEO_POSTER, null)
            uiState.onCommitPoster?.invoke(file, 0L, null)
        }
        controls.endPosterPicker()
    }

    val paneHeight = controls.dragger?.listCoordinates?.takeIf { it.isAttached }?.size?.height
    val maxWidth = paneHeight?.let {
        with(density) { (it.toDp() - PosterPickerControlsRoom).coerceAtLeast(MinPosterHeight) * ratio }
    } ?: Dp.Unspecified

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(view)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val isArrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                val isTaken = isArrow || event.key == Key.MoveHome || event.key == Key.MoveEnd ||
                    event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Escape
                if (!isTaken || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent isTaken
                val step = if (event.isShiftPressed) POSTER_STEP_LARGE_MILLIS else POSTER_STEP_SMALL_MILLIS
                when (event.key) {
                    Key.Escape -> controls.endPosterPicker()
                    Key.Enter, Key.NumPadEnter -> if (previewPoster?.picture != null) applyChoice()
                    Key.DirectionLeft -> stepBy(-step)
                    Key.DirectionRight -> stepBy(step)
                    Key.MoveHome -> controls.posterDraftMillis = 0L
                    Key.MoveEnd -> if (durationMillis > 0L) controls.posterDraftMillis = durationMillis
                }
                true
            }
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .onSizeChanged { if (it.width > 0) cardWidthPx = it.width }
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(colors.insetBg),
        ) {
            val cardWidth = maxWidth
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .background(colors.inverseBar),
                    contentAlignment = Alignment.Center,
                ) {
                    val picture = previewPoster?.picture
                    if (picture != null) {
                        Image(
                            bitmap = picture,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    } else if (isDecoding) {
                        Icon(
                            imageVector = ActionbarIconPack.Download,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(IconSize).noteeQuietWait(),
                        )
                    } else if (loadFailed) {
                        Text(
                            text = stringResource(Res.string.composition_video_poster_unavailable),
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal),
                            modifier = Modifier.padding(MediumPadding),
                        )
                    }

                    // Live timestamp pill badge in the top-left corner
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(MediumPadding)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = noteePreciseTimeOf(controls.posterDraftMillis),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = SmallTextSize,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }

                val seekFraction = if (durationMillis > 0L) {
                    (controls.posterDraftMillis / durationMillis.toFloat()).coerceIn(0f, 1f)
                } else 0f

                NoteeVideoFilmstripScrubber(
                    thumbnails = thumbnails,
                    value = seekFraction,
                    enabled = durationMillis > 0L,
                    label = stringResource(Res.string.composition_video_seek),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = MediumPadding, end = MediumPadding, top = MediumPadding)
                        .height(FilmstripHeight),
                    onScrub = { frac ->
                        isScrubbing = true
                        controls.posterDraftMillis = (frac * durationMillis).roundToLong().coerceIn(0L, durationMillis)
                    },
                    onScrubEnd = { frac ->
                        isScrubbing = false
                        controls.posterDraftMillis = (frac * durationMillis).roundToLong().coerceIn(0L, durationMillis)
                    },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SmallPadding, vertical = SmallPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (cardWidth >= NarrowStepRowWidth) {
                        PosterStepChip(
                            label = "-1s",
                            tooltip = Res.string.composition_video_poster_back_1s,
                            enabled = durationMillis > 0L,
                        ) { stepBy(-POSTER_STEP_LARGE_MILLIS) }
                    }
                    NoteeIconButton(
                        icon = NoteeIconPack.CaretLeft,
                        tooltip = Res.string.composition_video_poster_step_back,
                        size = 28.dp,
                        iconSize = 18.dp,
                        tint = if (durationMillis > 0L) colors.icon else colors.textMuted.copy(alpha = 0.4f),
                        onClick = { if (durationMillis > 0L) stepBy(-POSTER_STEP_SMALL_MILLIS) },
                    )
                    val timeText = if (durationMillis > 0L) {
                        "${noteePreciseTimeOf(controls.posterDraftMillis)} / ${noteeTimeOf(durationMillis)}"
                    } else {
                        noteePreciseTimeOf(controls.posterDraftMillis)
                    }
                    Text(
                        text = timeText,
                        color = colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = NoteeStyle().copy(
                            fontSize = SmallTextSize,
                            fontWeight = FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier.padding(horizontal = MediumPadding),
                    )
                    NoteeIconButton(
                        icon = NoteeIconPack.CaretRight,
                        tooltip = Res.string.composition_video_poster_step_forward,
                        size = 28.dp,
                        iconSize = 18.dp,
                        tint = if (durationMillis > 0L) colors.icon else colors.textMuted.copy(alpha = 0.4f),
                        onClick = { if (durationMillis > 0L) stepBy(POSTER_STEP_SMALL_MILLIS) },
                    )
                    if (cardWidth >= NarrowStepRowWidth) {
                        PosterStepChip(
                            label = "+1s",
                            tooltip = Res.string.composition_video_poster_forward_1s,
                            enabled = durationMillis > 0L,
                        ) { stepBy(POSTER_STEP_LARGE_MILLIS) }
                    }
                }
            }
        }

        NoteeBarUnder(controls.sized?.look?.align) {
            NoteeBarButton(stringResource(Res.string.composition_crop_cancel), isMain = false, isEnabled = true) {
                controls.endPosterPicker()
            }
            NoteeBarButton(
                stringResource(Res.string.composition_crop_reset),
                isMain = false,
                isEnabled = file.look.posterMillis != null,
            ) {
                resetChoice()
            }
            NoteeBarButton(
                stringResource(Res.string.composition_crop_apply),
                isMain = true,
                isEnabled = previewPoster?.picture != null,
            ) {
                applyChoice()
            }
        }
    }
}

@Composable
private fun PosterStepChip(
    label: String,
    tooltip: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(tooltip)
    NoteeTooltip(labelResourceId = tooltip) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(NoteeIconButtonLook.CornerRadius))
                .background(if (enabled) iconButtonBackground(interaction) else Color.Transparent)
                .hoverable(interaction, enabled = enabled)
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = description }
                .padding(horizontal = SmallPadding + 2.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (enabled) colors.text else colors.textMuted.copy(alpha = 0.4f),
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = SmallTextSize,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

// Filmstrip scrubber with evenly spaced frames and a crisp accent playhead
@Composable
internal fun NoteeVideoFilmstripScrubber(
    thumbnails: List<ImageBitmap?>,
    value: Float,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
) {
    val colors = Notee.colors
    val clamped = value.coerceIn(0f, 1f)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.inverseBar)
            .border(1.dp, colors.borderSoft, shape)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    fun fractionAt(x: Float): Float = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    var last = fractionAt(down.position.x)
                    currentOnScrub(last)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                            if (!active.pressed) {
                                active.consume()
                                break
                            }
                            if (active.positionChange() != Offset.Zero) {
                                active.consume()
                                last = fractionAt(active.position.x)
                                currentOnScrub(last)
                            }
                        }
                    } finally {
                        currentOnScrubEnd(last)
                    }
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                setProgress { target ->
                    if (!enabled) return@setProgress false
                    val next = target.coerceIn(0f, 1f)
                    currentOnScrub(next)
                    currentOnScrubEnd(next)
                    true
                }
            },
    ) {
        if (thumbnails.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                thumbnails.forEach { bmp ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 2.dp.toPx()
            val x = (size.width * clamped).coerceIn(inset, (size.width - inset).coerceAtLeast(inset))
            val lineWidth = 2.5.dp.toPx()
            val haloWidth = 4.5.dp.toPx()
            // Subtle light halo so the playhead remains readable on dark or bright frames
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = haloWidth,
            )
            drawLine(
                color = colors.accent,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = lineWidth,
            )
            val capWidth = 8.dp.toPx()
            val capHeight = 12.dp.toPx()
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(x - capWidth / 2f, (size.height - capHeight) / 2f),
                size = Size(capWidth, capHeight),
                cornerRadius = CornerRadius(capWidth / 2f),
            )
        }
    }
}
