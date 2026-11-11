package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize

// The pictures of a gallery: one picture, or up to four tiles in a 16:9 frame, each picture turned
// and cropped as its look says. One picture whose {…} holds a key shows whole at its own proportions
@Composable
fun NoteePictureCollage(
    modifier: Modifier = Modifier,
    pictures: List<NoteeAttachedFile>,
    onPhotoClicked: (String) -> Unit,
    // The box of each picture, at its rank, the picture drawn inside: the pane puts its controls there
    tile: @Composable (file: NoteeAttachedFile, index: Int, modifier: Modifier, picture: @Composable BoxScope.() -> Unit) -> Unit =
        { _, _, tileModifier, picture -> Box(tileModifier) { picture() } },
) {

    @Composable
    fun Photo(
        data: NoteeAttachedFile,
        onPhotoClicked: (String) -> Unit,
        modifier: Modifier = Modifier
    ) {

        tile(data, pictures.indexOf(data), modifier) {
            NoteePicture(
                path = data.path,
                look = data.look,
                fill = true,
                modifier = Modifier.fillMaxSize().clickable { onPhotoClicked(data.path) },
            )
        }

    }

    // No photo, no collage
    if (pictures.isEmpty()) return
    val photos = pictures

    val single = pictures.singleOrNull()
    if (single != null && !single.look.isPlain) {
        tile(single, 0, modifier.clip(RoundedCornerShape(CornerShapeInSize))) {
            NoteePicture(
                path = single.path,
                look = single.look,
                fill = false,
                modifier = Modifier.fillMaxWidth().clickable { onPhotoClicked(single.path) },
            )
        }
        return
    }

    Box(
        modifier = modifier.aspectRatio(16 / 9f).clip(RoundedCornerShape(CornerShapeInSize))
    ) {

        val first = photos[0]
        val second = photos.getOrNull(1)
        val third = photos.getOrNull(2)
        val fourth = photos.getOrNull(3)

        when (photos.size) {

            1 -> Photo(data = first, onPhotoClicked = onPhotoClicked, modifier = Modifier.matchParentSize())

            2 -> {

                Column(modifier = Modifier.matchParentSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Photo(data = first, onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                    Photo(data = requireNotNull(second), onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                }

            }

            3 -> {

                Row(modifier = Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Photo(data = first, onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Photo(data = requireNotNull(second), onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                        Photo(data = requireNotNull(third), onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                    }
                }

            }

            else -> {

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        Photo(data = first, onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                        Photo(data = requireNotNull(second), onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {

                        Photo(data = requireNotNull(third), onPhotoClicked = onPhotoClicked, modifier = Modifier.weight(1f).fillMaxHeight())

                        tile(requireNotNull(fourth), 3, Modifier.weight(1f).clickable { onPhotoClicked(fourth.path) }) {

                            NoteePicture(
                                path = fourth.path, look = fourth.look, fill = true,
                                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                            )

                            if (photos.size > 4) {
                                Box(
                                    modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)),
                                )
                                Text("+${photos.size - 3} more", color = Color.White, modifier = Modifier.align(Alignment.Center))
                            }

                        }
                    }
                }
            }
        }
    }
}