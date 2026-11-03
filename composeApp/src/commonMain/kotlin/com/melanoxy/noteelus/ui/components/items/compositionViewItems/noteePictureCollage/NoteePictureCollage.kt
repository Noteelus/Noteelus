package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.ui.components.utils.clickable

@Composable
fun NoteePictureCollage(
    modifier: Modifier = Modifier,
    photos: List<String>,
    onPhotoClicked: (String) -> Unit) {

    @Composable
    fun Photo(
        data: String,
        onPhotoClicked: (String) -> Unit,
        modifier: Modifier = Modifier
    ) {

        AsyncImage(
            model = data,
            modifier = modifier.clickable { onPhotoClicked(data) },
            contentScale = ContentScale.Crop,
            contentDescription = null
        )

    }

    // No photo, no collage
    if (photos.isEmpty()) return

    Box(
        modifier = modifier.aspectRatio(16 / 9f)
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

                        Box(
                            modifier = Modifier.weight(1f).clickable { onPhotoClicked(requireNotNull(fourth)) },
                            contentAlignment = Alignment.Center) {

                            AsyncImage(
                                model = fourth, modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                                contentScale = ContentScale.Crop, contentDescription = null
                            )

                            if (photos.size > 4) {
                                Box(
                                    modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)),
                                )
                                Text("+${photos.size - 3} more", color = Color.White)
                            }

                        }
                    }
                }
            }
        }
    }
}