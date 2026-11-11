package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureCollage
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureFrame
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_missing
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import noteelus.composeapp.generated.resources.composition_audio_plays_outside
import noteelus.composeapp.generated.resources.composition_warning_attributes_ignored
import org.jetbrains.compose.resources.stringResource

// A gallery, a sound, a video, a file chip, or the word that a file is not on this device. A {…} after an
// embed shows a dot and says it is ignored
@Composable
fun NoteeAttachment(
    modifier: Modifier = Modifier,
    uiState: NoteeAttachmentUiState,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        when (uiState.kind) {

            // The first picture's size and side are the whole gallery's
            NoteeAttachmentKind.Gallery -> NoteePictureFrame(look = uiState.files.first().look) {
                NoteePictureCollage(
                    modifier = Modifier.fillMaxWidth(),
                    pictures = uiState.files,
                    onPhotoClicked = {}
                )
            }

            NoteeAttachmentKind.Audio -> uiState.files.forEach { file ->
                NoteeAudioPlayer(file = file, uiState = uiState)
            }

            // A video takes the size and side a picture alone on its line would, never narrower than its controls
            NoteeAttachmentKind.Video -> uiState.files.forEach { file ->
                NoteePictureFrame(look = file.look, minWidth = noteeVideoCardMinWidth()) { NoteeVideoPlayer(file = file, uiState = uiState) }
            }

            // A file chip: its alt text, or its name when it has none. A tap opens the file
            NoteeAttachmentKind.File -> uiState.files.forEach { file ->
                Text(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(CornerShapeInSize))
                        .background(Notee.colors.insetBg)
                        .clickable { uiState.onOpen(file) }
                        .padding(MediumPadding),
                    text = file.alt.ifEmpty { file.name },
                    color = Notee.colors.text,
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                )
            }

            NoteeAttachmentKind.Missing -> uiState.files.forEach { file ->
                Text(
                    text = file.alt.ifEmpty { file.name },
                    style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
                )
                Text(
                    text = stringResource(Res.string.composition_attachment_missing),
                    style = NoteeStyle().copy(
                        color = RavenBlackColor.copy(alpha = 0.6f),
                        fontSize = SmallTextSize,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Normal
                    )
                )
            }

        }

        if (uiState.files.any { it.hasIgnoredAttributes }) {
            Text(
                text = "● " + stringResource(Res.string.composition_warning_attributes_ignored),
                style = NoteeStyle().copy(
                    color = RavenBlackColor.copy(alpha = 0.6f),
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

    }

}

// A sound: a play or pause button, its alt text or name, and where it is once it has started. A
// sound the app cannot decode has a play button that opens it in the system's player, said in a
// tooltip
@Composable
private fun NoteeAudioPlayer(file: NoteeAttachedFile, uiState: NoteeAttachmentUiState) {
    val playback by uiState.playback.collectAsStateWithLifecycle()
    val own = playback?.takeIf { it.path == file.path }
    val isPlaying = own?.isPlaying == true

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(Notee.colors.insetBg)
            .padding(horizontal = SmallPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NoteeTooltip(labelResourceId = if (uiState.playsItself) null else Res.string.composition_audio_plays_outside) {
            IconButton(onClick = { uiState.onPlayOrPause(file) }) {
                Icon(
                    imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
                    tint = Notee.colors.icon
                )
            }
        }
        Text(
            modifier = Modifier.weight(1f),
            text = file.alt.ifEmpty { file.name },
            color = Notee.colors.text,
            style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
        )
        if (own != null) {
            Text(
                modifier = Modifier.padding(horizontal = MediumPadding),
                text = "${noteeTimeOf(own.positionMillis)} / ${noteeTimeOf(own.durationMillis)}",
                color = Notee.colors.textMuted,
                style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Normal)
            )
        }
    }
}

// 1:05, or 1:02:05 past an hour
internal fun noteeTimeOf(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
}
