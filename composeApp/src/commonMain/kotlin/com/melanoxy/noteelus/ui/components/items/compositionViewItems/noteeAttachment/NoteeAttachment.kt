package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.NoteePictureCollage
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_missing
import noteelus.composeapp.generated.resources.composition_warning_attributes_ignored
import org.jetbrains.compose.resources.stringResource

// A gallery, a sound, a file chip, or the word that a file is not on this device. A {…} after an
// embed shows a dot and says it is ignored
@Composable
fun NoteeAttachment(
    modifier: Modifier = Modifier,
    uiState: NoteeAttachmentUiState,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        when (uiState.kind) {

            NoteeAttachmentKind.Gallery -> NoteePictureCollage(
                modifier = Modifier.fillMaxWidth(),
                photos = uiState.files.map { it.path },
                onPhotoClicked = {}
            )

            // The row of a sound or a file: its alt text, or its name when it has none
            NoteeAttachmentKind.Audio, NoteeAttachmentKind.File -> uiState.files.forEach { file ->
                Text(
                    modifier = Modifier.fillMaxWidth()
                        .background(SteamyGrayColor, RoundedCornerShape(CornerShapeInSize))
                        .padding(MediumPadding),
                    text = (if (uiState.kind == NoteeAttachmentKind.Audio) "♪ " else "") + file.alt.ifEmpty { file.name },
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
