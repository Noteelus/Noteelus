package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

private fun Rect.union(other: Rect) = Rect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

// Where the pill of the three sizes goes (docs/design/pictures-large.md, « La pilule des tailles »):
// one rule, tied to the grip it works with, read on the layout only, so that it never moves while the
// pointer goes from the grip to the pill. In this order, the first that fits:
//  1. inside the picture, on the grip's row, just inside of it (to its left, or its right for a grip
//     at the bottom left), when the picture is large enough: the pill covers at most half its width
//     (three quarters with a finger) and 40 % of its height;
//  2. beside the picture, just past the grip's corner on the same row, when the pane has room there;
//  3. under the picture (under a video's bar), its end under the grip's;
//  4. above the picture, the same way;
//  5. on the row over the grip, its end over the grip's, for a picture as tall as the window and
//     narrower than the pill;
//  6. else inside, kept in the window.
// Never over another control of the pictures (a tile's « ··· », a gif's button, a video's mark), never
// past the pane's sides nor the window's top and bottom. All in the frame's pixels

internal class NoteePillPlaceInput(
    // The picture the grip sizes: a gallery's whole mosaic, a video's picture without its bar
    val picture: Rect,
    // What the pill must not cover under the picture: a video's bar with it
    val card: Rect,
    val grip: Rect,
    // The grip at the bottom left corner, for a picture held to the right
    val isGripLeft: Boolean,
    val pill: Size,
    // The width the pane gives the pictures, from 0
    val frameWidth: Float,
    // The window's top and bottom, in the frame's pixels
    val windowTop: Float,
    val windowBottom: Float,
    // The other controls drawn over the pictures
    val avoid: List<Rect>,
    // Between the pill and the grip, the picture's edge or the card
    val gap: Float,
    // The most of the picture's width the pill may cover inside it: a smaller picture stays seen whole,
    // the pill past its corner. More with a finger, whose pane has no room beside a picture
    val maxShare: Float = 0.5f,
)

internal fun noteePillPlace(input: NoteePillPlaceInput): Offset = with(input) {
    val width = pill.width
    val height = pill.height
    // On the grip's row: its middle on the grip's, never past the picture's bottom edge
    val rowTop = minOf(grip.center.y - height / 2, picture.bottom - gap - height)
    fun fits(at: Offset): Boolean {
        val rect = Rect(at, pill)
        return rect.left >= -0.5f && rect.right <= frameWidth + 0.5f && rect.top >= windowTop - 0.5f && rect.bottom <= windowBottom + 0.5f &&
            avoid.none { it.overlaps(rect) } && !grip.overlaps(rect)
    }
    val inside = Offset(if (isGripLeft) grip.right + gap else grip.left - gap - width, rowTop)
    val isLargeEnough = width <= picture.width * maxShare && height <= picture.height * MAX_HEIGHT_SHARE
    val isInsideThePicture = isLargeEnough && inside.x >= picture.left + gap - 0.5f && inside.x + width <= picture.right - gap + 0.5f && rowTop >= picture.top + gap - 0.5f
    if (isInsideThePicture && fits(inside)) return inside
    // Out of the picture, clear of all it shows: on a tiny picture the grip and the controls stand past it
    val outer = avoid.fold(card.union(grip)) { all, rect -> all.union(rect) }
    val beside = Offset(if (isGripLeft) outer.left - gap - width else outer.right + gap, rowTop)
    if (fits(beside)) return beside
    val endUnderTheGrip = (if (isGripLeft) grip.left else grip.right - width).coerceIn(0f, (frameWidth - width).coerceAtLeast(0f))
    val under = Offset(endUnderTheGrip, outer.bottom + gap)
    if (fits(under)) return under
    val above = Offset(endUnderTheGrip, outer.top - gap - height)
    if (fits(above)) return above
    // A picture as large as the window and narrower than the pill: on the row over the grip
    val overTheGrip = Offset(endUnderTheGrip, grip.top - gap - height)
    if (fits(overTheGrip)) return overTheGrip
    return Offset(
        inside.x.coerceIn(0f, (frameWidth - width).coerceAtLeast(0f)),
        rowTop.coerceIn(windowTop, (windowBottom - height).coerceAtLeast(windowTop)),
    )
}

// The most of the picture's height the pill may cover inside it
private const val MAX_HEIGHT_SHARE = 0.4f
