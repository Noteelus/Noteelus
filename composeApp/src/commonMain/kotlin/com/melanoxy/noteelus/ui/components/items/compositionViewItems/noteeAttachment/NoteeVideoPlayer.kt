package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.PictureLoad
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_audio_plays_outside
import noteelus.composeapp.generated.resources.composition_video_full_window
import org.jetbrains.compose.resources.stringResource

// Most videos are this wide for their height: the frame of one whose size is not known yet
private const val USUAL_VIDEO_RATIO = 16 / 9f

// The width a first picture is read at when the place has none, in pixels
private const val UNBOUNDED_POSTER_WIDTH = 1_280

// How opaque the round play mark over a picture is
private const val PLAY_MARK_ALPHA = 0.85f

// The narrowest a video's card gets, whatever its w: its two buttons and its time fit. An export
// has no controls, and keeps its w
private val VIDEO_CARD_MIN_WIDTH = 200.dp

@Composable
internal fun noteeVideoCardMinWidth(): Dp = if (LocalPictureLoads.current != null) 0.dp else VIDEO_CARD_MIN_WIDTH

// A video: a frame at its proportions, with its first picture until it plays, then its pictures,
// and under it the controls of the audio player, a play button, its name, where it is and its
// length, with a button that shows it full window. Drawn for an export, it is its first picture
// with the play mark and its caption, and the export waits for that picture
@Composable
internal fun NoteeVideoPlayer(
    file: NoteeAttachedFile,
    uiState: NoteeAttachmentUiState,
    // Drawn over its picture: the pane's controls of the video
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val playback by uiState.playback.collectAsStateWithLifecycle()
    val forExport = LocalPictureLoads.current != null
    // An export never shows the pane's player: on Android a second view of it would take its
    // pictures from the pane
    val own = playback?.takeIf { it.path == file.path && !forExport }
    val isPlaying = own?.isPlaying == true
    val colors = Notee.colors

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val posterWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else UNBOUNDED_POSTER_WIDTH
        var poster by remember(file.path) { mutableStateOf<VideoPoster?>(null) }
        var isLooking by remember(file.path) { mutableStateOf(true) }
        LaunchedEffect(file.path, posterWidth) {
            uiState.posterOf(file, posterWidth)?.let { poster = it }
            isLooking = false
        }
        PictureLoad(isLoading = isLooking)

        val shown = poster
        val ratio = shown?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height.toFloat() } ?: USUAL_VIDEO_RATIO
        val name = file.alt.ifEmpty { file.name }

        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(CornerShapeInSize))
                .background(colors.insetBg)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(ratio).background(colors.inverseBar),
                contentAlignment = Alignment.Center
            ) {
                val video = own?.video
                val picture = shown?.picture
                when {
                    video != null -> video.Picture(Modifier.fillMaxSize())
                    picture != null -> Image(
                        bitmap = picture,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                if (!isPlaying) {
                    // The round mark over the picture plays it too, as the button under it does
                    Box(
                        modifier = Modifier.size(BigIconSize)
                            .clip(CircleShape)
                            .background(colors.cardBg.copy(alpha = PLAY_MARK_ALPHA))
                            .then(if (forExport) Modifier else Modifier.clickable { uiState.onPlayOrPause(file) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            modifier = Modifier.size(IconSize),
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = colors.icon
                        )
                    }
                }
                overlay()
            }

            if (forExport) {
                Text(
                    modifier = Modifier.fillMaxWidth().padding(MediumPadding),
                    text = name,
                    color = colors.text,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SmallPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoteeTooltip(labelResourceId = if (uiState.playsItself) null else Res.string.composition_audio_plays_outside) {
                        IconButton(onClick = { uiState.onPlayOrPause(file) }) {
                            Icon(
                                imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
                                tint = colors.icon
                            )
                        }
                    }
                    Text(
                        modifier = Modifier.weight(1f),
                        text = name,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                    )
                    val length = own?.durationMillis?.takeIf { it > 0 } ?: shown?.durationMillis?.takeIf { it > 0 }
                    if (length != null) {
                        Text(
                            modifier = Modifier.padding(horizontal = MediumPadding),
                            text = "${noteeTimeOf(if (own?.hasEnded == true) 0 else own?.positionMillis ?: 0)} / ${noteeTimeOf(length)}",
                            color = colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal)
                        )
                    }
                    NoteeTooltip(labelResourceId = Res.string.composition_video_full_window) {
                        IconButton(onClick = { uiState.onFullWindow(file) }) {
                            Icon(
                                imageVector = NoteeIconPack.FullWindow,
                                contentDescription = stringResource(Res.string.composition_video_full_window),
                                tint = colors.icon
                            )
                        }
                    }
                }
            }
        }
    }
}
