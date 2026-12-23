package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import com.melanoxy.noteelus.core.notee.NoteePictureCrop
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.designsystem.theme.LocalDrawsPdf
import com.melanoxy.noteelus.ui.screens.composition.LocalPictureLoads
import com.melanoxy.noteelus.ui.screens.composition.drawableInPdf
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import kotlinx.coroutines.flow.update
import kotlin.math.ceil
import kotlin.math.max

// No side of a picture is decoded larger than this, however small its crop: a photo of a phone is
// about 4000 pixels wide, and a bigger bitmap would only fill the memory
private const val MAX_DECODED_SIDE = 4_096

// Until its file is decoded, a picture shown at its own proportions holds the place of a gallery's
private const val PLACEHOLDER_RATIO = 16 / 9f

// The share of the pane and the side a picture, a gallery, or anything shown like them, takes:
// w and align of 4.14. Without them, the whole width. Never narrower than minWidth, nor the pane
@Composable
fun NoteePictureFrame(look: NoteePictureLook, minWidth: Dp = 0.dp, content: @Composable () -> Unit) {
    val alignment = when (look.align) {
        NoteePictureAlign.Center -> Alignment.TopCenter
        NoteePictureAlign.Right -> Alignment.TopEnd
        NoteePictureAlign.Left, null -> Alignment.TopStart
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Box(modifier = Modifier.widthIn(min = minWidth).fillMaxWidth(look.width ?: 1f)) { content() }
    }
}

// One picture of a note, turned, then cropped as its look says, never changing its file. fill
// fills the place it is given, as a tile of a gallery, the middle of its part showing; otherwise it
// is as wide as its place and as high as its part's proportions want. It is decoded near the size
// it shows at, not at the size of its file. onSize hears the decoded size, which has its file's
// proportions. A gif plays in the pane where animates says, and nowhere else: an export, the crop
// mode and a tile being framed show its first frame. showsControls says whether the controls of
// this picture show now, where it has some: a gif's play and pause shows with them. The large view
// asks for the file at its own size (original, up to Coil's 4096 pixels a side), for its 100 %, and
// for no placeholder over the large view's backdrop
@Composable
fun NoteePicture(
    path: String, look: NoteePictureLook, fill: Boolean, modifier: Modifier = Modifier, onSize: ((Size) -> Unit)? = null,
    animates: Boolean = true,
    showsControls: (@Composable () -> Boolean)? = null,
    original: Boolean = false,
    placeholderColor: Color? = null,
    cacheKeySuffix: String? = null,
) {
    BoxWithConstraints(modifier = modifier) {
        val shownWidth = constraints.maxWidth.takeIf { constraints.hasBoundedWidth } ?: 0
        val shownHeight = if (fill && constraints.hasBoundedHeight) constraints.maxHeight else null
        val decoded = noteePictureDecodeSize(shownWidth, shownHeight, look.crop, look.rotation)
        val context = LocalPlatformContext.current
        val forPdf = LocalDrawsPdf.current
        val request = remember(context, path, decoded, fill, original, cacheKeySuffix, forPdf) {
            ImageRequest.Builder(context)
                .data(path)
                .size(if (original) coil3.size.Size.ORIGINAL else coil3.size.Size(decoded.first?.let(::Dimension) ?: Dimension.Undefined, decoded.second?.let(::Dimension) ?: Dimension.Undefined))
                .scale(if (fill && !original) Scale.FILL else Scale.FIT)
                .precision(Precision.INEXACT)
                // Local/sealed note media must never be written to an unencrypted Coil DiskCache.
                .diskCachePolicy(CachePolicy.DISABLED)
                .apply {
                    if (cacheKeySuffix != null) {
                        memoryCacheKey("$path#$cacheKeySuffix")
                    }
                    if (forPdf) drawableInPdf()
                }
                .build()
        }
        val painter = rememberAsyncImagePainter(model = request)
        val state by painter.state.collectAsState()
        PictureLoad(isLoading = state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading)

        // While the window is resized, the picture decoded at the last size shows until the next one is
        var last by remember(path, cacheKeySuffix) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
        val success = state as? AsyncImagePainter.State.Success ?: last
        SideEffect { (state as? AsyncImagePainter.State.Success)?.let { last = it } }
        val source = success?.result?.image?.let { Size(it.width.toFloat(), it.height.toFloat()) }
        if (onSize != null && source != null) SideEffect { onSize(source) }
        val ratio = source?.let { shownRatioOf(it, look) } ?: PLACEHOLDER_RATIO
        val placeholder = placeholderColor ?: Notee.colors.insetBg
        // Asked of a gif only, so that any other picture composes what it always did
        val gif = if (isNoteeGifName(path) && animates && LocalPictureLoads.current == null) rememberNoteeGif(path, decoded) else null

        Box(
            modifier = (if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(ratio))
                .clipToBounds()
                .then(if (gif != null) Modifier.noteeGif(gif) else Modifier)
                .drawBehind {
                    // A picture not decoded yet, or whose file does not decode, keeps its place
                    if (success == null || source == null) {
                        drawRect(placeholder)
                        return@drawBehind
                    }
                    // A gif's frame of now in the place of its first, read here so that a frame
                    // only draws again; until its player has one, the first frame Coil decoded
                    drawPicture(source, look, fill) {
                        val player = gif?.player
                        if (player == null || !with(player) { drawFrame(source) }) with(success.painter) { draw(source) }
                    }
                }
        ) {
            if (gif != null) NoteeGifButton(gif, showsControls)
        }
    }
}

// While a picture decodes in a note drawn for an export, the export waits for it
@Composable
internal fun PictureLoad(isLoading: Boolean) {
    val loads = LocalPictureLoads.current ?: return
    if (!isLoading) return
    DisposableEffect(loads) {
        loads.update { it + 1 }
        onDispose { loads.update { it - 1 } }
    }
}

// The width over the height of the part of the picture that shows, once turned and cropped
private fun shownRatioOf(source: Size, look: NoteePictureLook): Float {
    val turned = if (look.rotation % 180 == 0) source else Size(source.height, source.width)
    val crop = look.crop ?: NoteePictureCrop(0f, 0f, 1f, 1f)
    val width = turned.width * crop.width
    val height = turned.height * crop.height
    return if (width > 0 && height > 0) width / height else PLACEHOLDER_RATIO
}

// Draws the picture of that size, turned, so that its part fills the box: exactly at its own
// proportions, or as a tile, the middle of the part showing and the rest clipped
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPicture(
    source: Size, look: NoteePictureLook, fill: Boolean, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    val turned = if (look.rotation % 180 == 0) source else Size(source.height, source.width)
    val crop = look.crop ?: NoteePictureCrop(0f, 0f, 1f, 1f)
    val partWidth = turned.width * crop.width
    val partHeight = turned.height * crop.height
    if (partWidth <= 0f || partHeight <= 0f) return
    val scale = if (fill) max(size.width / partWidth, size.height / partHeight) else size.width / partWidth
    val partCentre = Offset(turned.width * (crop.left + crop.width / 2), turned.height * (crop.top + crop.height / 2))
    withTransform({
        translate(size.width / 2, size.height / 2)
        scale(scale, scale, pivot = Offset.Zero)
        translate(turned.width / 2 - partCentre.x, turned.height / 2 - partCentre.y)
        rotate(look.rotation.toFloat(), pivot = Offset.Zero)
        translate(-source.width / 2, -source.height / 2)
    }) { draw() }
}

// The width and the height to decode a picture at, in pixels of its file, either null when the
// other one is enough: the size it shows at over the share of it its crop keeps, its width and
// height swapped by a quarter turn. A tile, whose height is known, is filled by both; a picture at
// its own proportions only needs its width. Never above MAX_DECODED_SIDE
internal fun noteePictureDecodeSize(shownWidth: Int, shownHeight: Int?, crop: NoteePictureCrop?, rotation: Int): Pair<Int?, Int?> {
    fun side(shown: Int, share: Float) = ceil(shown / share).toInt().coerceIn(1, MAX_DECODED_SIDE)
    val across = side(shownWidth.coerceAtLeast(1), crop?.width ?: 1f)
    val down = shownHeight?.let { side(it.coerceAtLeast(1), crop?.height ?: 1f) }
    // The turned picture's width is its file's height
    return if (rotation % 180 == 0) across to down else down to across
}
