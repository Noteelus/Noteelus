package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The gap between two pictures of a mosaic, the same across and down
internal val MosaicGap = 4.dp

// Under this width, the mosaic takes a phone's layouts: fewer pictures side by side
internal val MosaicNarrowWidth = 480.dp

// A picture's proportions until its file is decoded: most photos are 4:3
private const val UNKNOWN_RATIO = 4 / 3f

// How a mosaic shows while one of its pictures is dragged: the pictures in the order they would
// take, each file's index at its place, and the others sliding to their new place. files are the
// pictures it was made for: once the note holds the new order, it no longer applies
internal class NoteeMosaicArrangement(val order: List<Int>, val files: List<NoteeAttachedFile>)

// The pictures of a gallery: one picture alone, or a mosaic of all of them (docs/design/pane-
// pictures.md), each picture turned and cropped as its look says and filling its tile from the middle
// of its part. One picture whose {…} holds a key shows whole at its own proportions, a plain one as
// a 16:9 tile
@Composable
internal fun NoteePictureCollage(
    modifier: Modifier = Modifier,
    pictures: List<NoteeAttachedFile>,
    // The box of each picture, at its rank, the picture drawn inside: the pane puts its controls there
    tile: @Composable (file: NoteeAttachedFile, index: Int, modifier: Modifier, picture: @Composable BoxScope.() -> Unit) -> Unit =
        { _, _, tileModifier, picture -> Box(tileModifier) { picture() } },
    // The order shown while a picture is dragged in it, null at rest
    arrangement: NoteeMosaicArrangement? = null,
    // The tiles of the mosaic in the note's order, in its own pixels, each time it is laid out
    onSlots: ((List<Rect>) -> Unit)? = null,
    // What a tile draws instead of its picture, as the picture being framed in it
    framed: Int? = null,
    framedLook: NoteePictureLook? = null,
    // Whether the controls of the picture at that rank show now, where the pictures have some
    showsControls: (@Composable (index: Int) -> Boolean)? = null,
) {
    if (pictures.isEmpty()) return

    val single = pictures.singleOrNull()
    if (single != null) {
        val shape = RoundedCornerShape(CornerShapeInSize)
        if (!single.look.isPlain) tile(single, 0, modifier.clip(shape)) {
            NoteePicture(
                path = single.path,
                look = single.look,
                fill = false,
                modifier = Modifier.fillMaxWidth(),
                // Kept for the large view, which then opens at the picture's proportions at once
                onSize = { size -> if (size.width > 0f && size.height > 0f) NoteePictureRatios[single.path] = size.width / size.height },
                showsControls = showsControls?.let { shows -> { shows(0) } },
            )
        } else tile(single, 0, modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(shape)) {
            NoteePicture(
                path = single.path,
                look = if (framed == 0 && framedLook != null) framedLook else single.look,
                fill = true,
                modifier = Modifier.fillMaxSize(),
                onSize = { size -> if (size.width > 0f && size.height > 0f) NoteePictureRatios[single.path] = size.width / size.height },
                animates = framed != 0,
                showsControls = showsControls?.let { shows -> { shows(0) } },
            )
        }
        return
    }

    val ratios = remember { NoteeMosaicRatios() }
    val scope = rememberCoroutineScope()
    val motion = remember { NoteeMosaicMotion(scope) }
    val shape = RoundedCornerShape(CornerShapeInSize)
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            pictures.forEachIndexed { index, data ->
                tile(data, index, Modifier.clip(shape)) {
                    NoteePicture(
                        path = data.path,
                        look = if (framed == index && framedLook != null) framedLook else data.look,
                        fill = true,
                        modifier = Modifier.fillMaxSize(),
                        onSize = { ratios.report(data.path, it) },
                        // The picture being framed holds still, as in the crop mode
                        animates = framed != index,
                        showsControls = showsControls?.let { shows -> { shows(index) } },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth.toFloat()
        val gap = MosaicGap.toPx()
        val narrow = width < MosaicNarrowWidth.toPx()
        // Read while measured: a picture decoded, or a drag that changes the order, lays the mosaic
        // out again without composing it again
        val shares = pictures.map { ratios.of(it) }
        // ratio=original, read on the first picture: rows of one height, nothing cut
        val isOriginal = pictures.first().look.isOriginalRatio
        fun laidOut(of: List<Float>) = if (isOriginal) noteeNaturalRowsOf(of, width, gap, narrow) else noteeMosaicOf(of, width, gap, narrow)
        val atRest = laidOut(shares)
        onSlots?.invoke(atRest.tiles)
        val order = arrangement?.order?.takeIf { it.size == pictures.size && it.sorted() == pictures.indices.toList() }
        val shown = if (order == null) atRest else {
            val moved = laidOut(order.map { shares[it] })
            val tiles = arrayOfNulls<Rect>(pictures.size)
            order.forEachIndexed { slot, file -> tiles[file] = moved.tiles[slot] }
            NoteeMosaic(tiles.map { requireNotNull(it) }, moved.height)
        }
        motion.isSliding = order != null
        val rects = shown.tiles.mapIndexed { index, target -> motion.rectOf(index, target) }
        // The edges are rounded, not the sizes, so that every gap is as wide
        val placeables = measurables.mapIndexed { index, measurable ->
            val rect = rects[index]
            val left = rect.left.roundToInt()
            val top = rect.top.roundToInt()
            measurable.measure(Constraints.fixed((rect.right.roundToInt() - left).coerceAtLeast(1), (rect.bottom.roundToInt() - top).coerceAtLeast(1)))
        }
        layout(constraints.maxWidth, shown.height.roundToInt()) {
            placeables.forEachIndexed { index, placeable -> placeable.place(rects[index].left.roundToInt(), rects[index].top.roundToInt()) }
        }
    }
}

// The proportions of a mosaic's pictures, as their files are decoded: a picture already decoded
// elsewhere, or before its gallery was scrolled away, has them at once
internal class NoteeMosaicRatios {
    private val decoded = mutableStateMapOf<String, Float>()

    // Its width over its height as it shows turned, its crop not counted
    fun of(file: NoteeAttachedFile): Float {
        val ratio = decoded[file.path] ?: NoteePictureRatios[file.path] ?: UNKNOWN_RATIO
        return if (file.look.rotation % 180 == 0) ratio else 1f / ratio
    }

    fun report(path: String, size: Size) {
        if (size.width <= 0f || size.height <= 0f) return
        val ratio = size.width / size.height
        NoteePictureRatios[path] = ratio
        if (decoded[path] != ratio) decoded[path] = ratio
    }
}

// The proportions of the files decoded so far, for every mosaic of the app: no state, read only as
// a mosaic starts, so that a picture decoded in one gallery lays out no other
internal object NoteePictureRatios {
    private const val KEPT = 500
    private val known = LinkedHashMap<String, Float>()

    operator fun get(path: String): Float? = known[path]
    // The oldest file goes once there are too many
    operator fun set(path: String, ratio: Float) {
        known.remove(path)
        known[path] = ratio
        if (known.size > KEPT) known.remove(known.keys.first())
    }
}

// The tiles' places: at once at rest, sliding while a drag changes the order
private class NoteeMosaicMotion(private val scope: CoroutineScope) {
    var isSliding = false
    private val last = HashMap<Int, Rect>()
    private val moves = HashMap<Int, Animatable<Rect, AnimationVector4D>>()
    private val targets = HashMap<Int, Rect>()

    fun rectOf(index: Int, target: Rect): Rect {
        if (!isSliding) {
            moves.clear()
            targets.clear()
            last[index] = target
            return target
        }
        val move = moves.getOrPut(index) { Animatable(last[index] ?: target, Rect.VectorConverter) }
        if (targets.put(index, target) != target) scope.launch { move.animateTo(target, tween(SLIDE_MILLIS)) }
        return move.value.also { last[index] = it }
    }
}

private const val SLIDE_MILLIS = 180
