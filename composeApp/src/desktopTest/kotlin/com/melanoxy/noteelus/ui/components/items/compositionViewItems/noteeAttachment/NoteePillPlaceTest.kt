package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeMosaicOf
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The pill of the sizes (noteePillPlace): over generated panes, pictures, mosaics, sides and windows,
// it stays in the window and the pane, covers no control of the pictures (a finger's « Agrandir » among them) nor the grip, and is tied
// to the grip: on its row, inside or just past the picture's corner, or right under or over the
// picture with its end under the grip's. Sizes in pixels at density 1, as a desktop and a phone
class NoteePillPlaceTest {

    // The tiles of the mosaic (the picture itself when alone), in the frame's pixels
    private class Case(val input: NoteePillPlaceInput, val description: String, val tiles: List<Rect>)

    // A picture alone or a mosaic, at w and on its side, in a pane of that width, scrolled anywhere
    private fun generated(random: Random, isTouch: Boolean): Case {
        val frameWidth = if (isTouch) random.nextInt(300, 480).toFloat() else random.nextInt(380, 1400).toFloat()
        val share = listOf(0.25f, 0.33f, 0.5f, 0.66f, 1f, random.nextFloat() * 0.95f + 0.05f).random(random)
        val width = (frameWidth * share).coerceAtLeast(if (isTouch) 0f else 40f)
        val side = random.nextInt(3)
        val left = when (side) { 0 -> 0f; 1 -> (frameWidth - width) / 2; else -> frameWidth - width }
        val count = listOf(1, 1, 2, 3, 4, 5, 7).random(random)
        val isVideo = count == 1 && random.nextInt(4) == 0
        val ratios = List(count) { listOf(0.4f, 0.75f, 1f, 1.33f, 1.78f, 3f).random(random) }
        val tiles = if (count == 1) null else noteeMosaicOf(ratios, width, 4f, narrow = width < 480f)
        val height = tiles?.height ?: (width / ratios[0])
        val top = random.nextInt(0, 2000).toFloat()
        val picture = Rect(left, top, left + width, top + height)
        val card = if (isVideo) Rect(left, top, left + width, top + height + 48f) else picture
        val isLeft = side == 2
        val inset = if (isTouch) 0f else 4f
        val gripSide = if (isTouch) 44f else 28f
        val grip = if (isLeft) Rect(picture.left + inset, picture.bottom - inset - gripSide, picture.left + inset + gripSide, picture.bottom - inset)
        else Rect(picture.right - inset - gripSide, picture.bottom - inset - gripSide, picture.right - inset, picture.bottom - inset)
        val control = if (isTouch) 32f else 24f
        val padding = 8f
        // « Agrandir » of a finger's pane, where the app puts it: the same function as the pane's
        val tileRects = tiles?.tiles?.map { it.translate(picture.topLeft) } ?: listOf(picture)
        val avoid = tileRects.flatMap { tile ->
            listOf(
                Rect(tile.right - padding - control, tile.top + padding, tile.right - padding, tile.top + padding + control),
                Rect(tile.left + padding, tile.top + padding, tile.left + padding + control, tile.top + padding + control),
            ) + if (isTouch) listOf(noteeOpenButtonRect(tile, hasTopLeftButton = random.nextInt(3) == 0, control, padding, step = 44f, gap = 4f)) else emptyList()
        } + if (isVideo) listOf(Rect(picture.center.x - 26f, picture.center.y - 26f, picture.center.x + 26f, picture.center.y + 26f)) else emptyList()
        // The window: somewhere over the picture, the grip in it most of the time
        val windowHeight = if (isTouch) random.nextInt(560, 900).toFloat() else random.nextInt(420, 1100).toFloat()
        val windowTop = card.bottom - random.nextFloat() * windowHeight * 1.1f
        val pill = if (isTouch) Size(random.nextInt(200, 240).toFloat(), 52f) else Size(random.nextInt(170, 210).toFloat(), 38f)
        val input = NoteePillPlaceInput(picture, card, grip, isLeft, pill, frameWidth, windowTop, windowTop + windowHeight, avoid, gap = 4f, maxShare = if (isTouch) 0.75f else 0.5f,
            gripTile = tileRects.firstOrNull { it.contains(grip.center) } ?: picture, staysInItsTile = isTouch)
        return Case(input, "pane $frameWidth, picture $picture, card $card, grip $grip, window $windowTop..${windowTop + windowHeight}, ${if (isTouch) "phone" else "desktop"}, $count", tileRects)
    }

    @Test
    fun overGeneratedPanesThePillStaysInTheWindowCoversNoControlAndIsTiedToTheGrip() {
        val random = Random(1311)
        var inside = 0
        var outside = 0
        repeat(6_000) { round ->
            val case = generated(random, isTouch = round % 3 == 0)
            val input = case.input
            val at = noteePillPlace(input)
            val pill = Rect(at, input.pill)
            val why = "${case.description}: the pill at $pill"
            assertTrue(pill.left >= -0.5f && pill.right <= input.frameWidth + 0.5f, "off the pane's sides, $why")
            assertTrue(pill.top >= input.windowTop - 0.5f && pill.bottom <= input.windowBottom + 0.5f, "off the window, $why")
            val isGripSeen = input.grip.top >= input.windowTop && input.grip.bottom <= input.windowBottom
            if (!isGripSeen) return@repeat
            assertTrue(input.avoid.none { it.overlaps(pill) }, "over a control of the pictures, $why")
            assertTrue(!input.grip.overlaps(pill), "over the grip, $why")
            // Tied to the grip: on its row, or right under or over the card with its end under the grip's
            val isOnTheRow = pill.top < input.grip.bottom && pill.bottom > input.grip.top
            val isInsideByIt = if (input.isGripLeft) abs(pill.left - (input.grip.right + input.gap)) < 1f else abs(pill.right - (input.grip.left - input.gap)) < 1f
            // Past the picture, its grip and its controls, which on a tiny picture stand out of it
            val outer = input.avoid.fold(Rect(minOf(input.card.left, input.grip.left), minOf(input.card.top, input.grip.top), maxOf(input.card.right, input.grip.right), maxOf(input.card.bottom, input.grip.bottom))) { all, it ->
                Rect(minOf(all.left, it.left), minOf(all.top, it.top), maxOf(all.right, it.right), maxOf(all.bottom, it.bottom))
            }
            val isPastTheCorner = if (input.isGripLeft) abs(pill.right - (outer.left - input.gap)) < 1f else abs(pill.left - (outer.right + input.gap)) < 1f
            val isByTheGrip = isOnTheRow && (isInsideByIt || isPastTheCorner)
            val end = if (input.isGripLeft) pill.left else pill.right
            val gripEnd = if (input.isGripLeft) input.grip.left else input.grip.right
            val isEndUnderTheGrip = abs(end - gripEnd) < 1f || pill.left < 0.5f || pill.right > input.frameWidth - 0.5f
            val isUnderOrOver = isEndUnderTheGrip && (abs(pill.top - (outer.bottom + input.gap)) < 1f || abs(pill.bottom - (outer.top - input.gap)) < 1f)
            val isOverTheGrip = isEndUnderTheGrip && abs(pill.bottom - (input.grip.top - input.gap)) < 1f
            assertTrue(isByTheGrip || isUnderOrOver || isOverTheGrip, "not tied to the grip, $why")
            // With a finger the pill never covers the picture beside the one it sizes, unless the window
            // has room neither under the mosaic nor over it
            val hasRoomUnderOrOver = outer.bottom + input.gap + input.pill.height <= input.windowBottom + 0.5f || outer.top - input.gap - input.pill.height >= input.windowTop - 0.5f
            if (input.staysInItsTile && hasRoomUnderOrOver) {
                val covered = case.tiles.filter { it != input.gripTile && it.overlaps(pill) }
                assertTrue(covered.isEmpty(), "the pill covers the tiles $covered beside the grip's own ${input.gripTile}, $why")
            }
            val isInside = input.picture.contains(pill.topLeft) && input.picture.contains(pill.bottomRight)
            if (isInside) inside++ else outside++
            if (isInside && isInsideByIt) assertTrue(pill.width <= input.picture.width * input.maxShare + 0.5f, "inside a picture too small for it, $why")
        }
        assertTrue(inside > 1_000 && outside > 300, "the cases reach both sides of the rule: $inside inside, $outside outside")
    }

    // The case the owner showed on 13 November: a gallery of three, w of two thirds, on the left of a
    // wide pane, the last tile a portrait. The pill is inside the gallery, its end by the grip
    @Test
    fun aGalleryWithRoomBesideItKeepsItsPillInsideByTheGrip() {
        val mosaic = noteeMosaicOf(listOf(1.5f, 1.33f, 0.75f), 500f, 4f, narrow = false)
        val picture = Rect(0f, 100f, 500f, 100f + mosaic.height)
        val grip = Rect(picture.right - 32f, picture.bottom - 32f, picture.right - 4f, picture.bottom - 4f)
        val input = NoteePillPlaceInput(picture, picture, grip, false, Size(190f, 38f), 760f, -200f, 700f, emptyList(), 4f)
        val pill = Rect(noteePillPlace(input), input.pill)
        assertTrue(pill.left >= picture.left && pill.right <= picture.right && pill.bottom <= picture.bottom, "the pill at $pill leaves the gallery $picture")
        assertEquals(grip.left - 4f, pill.right, 0.5f)
    }

    // A small picture, two fifths of a phone's pane: no room inside, none beside; under it, its end
    // under the grip
    @Test
    fun aSmallPictureOnAPhoneHasItsPillUnderItsEndUnderTheGrip() {
        val picture = Rect(0f, 100f, 120f, 190f)
        val grip = Rect(picture.right - 44f, picture.bottom - 44f, picture.right, picture.bottom)
        val input = NoteePillPlaceInput(picture, picture, grip, false, Size(220f, 52f), 300f, 0f, 700f, emptyList(), 4f)
        val pill = Rect(noteePillPlace(input), input.pill)
        assertEquals(picture.bottom + 4f, pill.top, 0.5f)
        assertEquals(0f, pill.left, 0.5f)
    }

    // « Agrandir » sits on the top row, left of the « ··· » (a disc of 32 at 8 from the edges, the « ··· »'s
    // 44 away), clear of the grip and the pill, which go along the bottom row
    @Test
    fun theOpenButtonIsOnTheTopRowLeftOfTheOptionsAndTheGifsPlayButtonIsAfterIt() {
        val box = Rect(0f, 0f, 300f, 200f)
        val button = noteeOpenButtonRect(box, hasTopLeftButton = false, control = 32f, padding = 8f, step = 44f, gap = 4f)
        val options = Rect(300f - 8f - 32f, 8f, 300f - 8f, 8f + 32f)
        assertEquals(8f, button.top, 0.01f)
        assertEquals(options.left - 12f, button.right, 0.01f, "12 clear of the « ··· »: two targets of 44 side by side")
        // A gif: its play button at the top left, the button still on the top row when 4 clear of it
        val gif = noteeOpenButtonRect(Rect(0f, 0f, 140f, 78f), hasTopLeftButton = true, control = 32f, padding = 8f, step = 44f, gap = 4f)
        assertEquals(8f, gif.top, 0.01f)
        assertTrue(gif.left >= 8f + 32f + 4f, "the gif's play button is at $gif's left")
        // Too narrow for three discs: the bottom row, the left corner
        val narrow = noteeOpenButtonRect(Rect(0f, 0f, 120f, 120f), hasTopLeftButton = true, control = 32f, padding = 8f, step = 44f, gap = 4f)
        assertEquals(8f, narrow.left, 0.01f)
        assertEquals(120f - 8f, narrow.bottom, 0.01f)
        // ... or the middle of the bottom edge when too low for two discs one above the other
        val low = noteeOpenButtonRect(Rect(0f, 0f, 120f, 78f), hasTopLeftButton = true, control = 32f, padding = 8f, step = 44f, gap = 4f)
        assertEquals(60f, low.center.x, 0.01f)
        assertEquals(78f - 8f, low.bottom, 0.01f)
        // A picture with no play button, narrower than two discs, keeps the bottom left corner
        val tiny = noteeOpenButtonRect(Rect(0f, 0f, 70f, 70f), hasTopLeftButton = false, control = 32f, padding = 8f, step = 44f, gap = 4f)
        assertEquals(8f, tiny.left, 0.01f)
        assertEquals(70f - 8f, tiny.bottom, 0.01f)
    }

    // The owner's phone, 14 November: two pictures in a row, the left one long pressed, Back: the pill was over
    // the right picture. On a finger's pane the pill is inside the tile the grip is in, or outside the
    // mosaic: never over the picture beside. Rows of two and three tiles, 360 to 430 dp wide
    @Test
    fun onAPhoneThePillNeverCoversThePictureBesideTheOneItSizes() {
        val random = Random(1414)
        var under = 0
        var inside = 0
        for (width in 360..430 step 5) for (ratios in listOf(
            listOf(1.33f, 1.33f), listOf(1.5f, 0.75f), listOf(0.75f, 0.75f), listOf(1.78f, 1.78f), listOf(1f, 1f),
            listOf(1.33f, 1.33f, 1.33f), listOf(1.5f, 1f, 1f), listOf(0.75f, 1.33f, 1.78f), listOf(1.78f, 1f, 0.75f),
        )) for (isLeft in listOf(false, true)) {
            val frame = width.toFloat()
            val mosaic = noteeMosaicOf(ratios, frame, 4f, narrow = true)
            val tiles = mosaic.tiles.map { it.translate(0f, 100f) }
            val picture = Rect(0f, 100f, frame, 100f + mosaic.height)
            val grip = if (isLeft) Rect(0f, picture.bottom - 44f, 44f, picture.bottom) else Rect(frame - 44f, picture.bottom - 44f, frame, picture.bottom)
            val pill = Size(random.nextInt(190, 240).toFloat(), 52f)
            val avoid = tiles.flatMap { tile ->
                listOf(
                    Rect(tile.right - 8f - 32f, tile.top + 8f, tile.right - 8f, tile.top + 8f + 32f),
                    noteeOpenButtonRect(tile, hasTopLeftButton = false, control = 32f, padding = 8f, step = 44f, gap = 4f),
                )
            }
            val own = tiles.first { it.contains(grip.center) }
            val input = NoteePillPlaceInput(picture, picture, grip, isLeft, pill, frame, 0f, 2000f, avoid, gap = 4f, maxShare = 0.75f, gripTile = own, staysInItsTile = true)
            val at = Rect(noteePillPlace(input), pill)
            val covered = tiles.filter { it != own && it.overlaps(at) }
            assertTrue(covered.isEmpty(), "the pill $at covers $covered beside the grip's tile $own: ratios $ratios, $width dp, ${if (isLeft) "left" else "right"}")
            if (picture.contains(at.topLeft) && picture.contains(at.bottomRight)) inside++ else under++
        }
        assertTrue(under > 100, "most rows hold no pill in their own tile: it goes under them ($under under, $inside inside)")
    }
}
