package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage.noteeMosaicOf
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The pill of the sizes (noteePillPlace): over generated panes, pictures, mosaics, sides and windows,
// it stays in the window and the pane, covers no control of the pictures (a finger's « Agrandir » among them) nor the grip, and is never
// beside the picture: inside on the grip's row, or under, above, or over the grip, with its end under
// the grip's (or centred on the picture's axis when narrower than the pill). Sizes in pixels at density 1, as a desktop and a phone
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
        // « Agrandir » of a finger's pane, and « Plein écran », where the app puts them
        val tileRects = tiles?.tiles?.map { it.translate(picture.topLeft) } ?: listOf(picture)
        val avoid = tileRects.flatMap { tile ->
            val hasTopLeft = random.nextInt(3) == 0
            val fsStep = if (isTouch) 44f else 28f
            val fsRightCount = if (isTouch) 2 else 1
            listOf(
                Rect(tile.right - padding - control, tile.top + padding, tile.right - padding, tile.top + padding + control),
                Rect(tile.left + padding, tile.top + padding, tile.left + padding + control, tile.top + padding + control),
            ) + (if (isTouch) listOf(noteeOpenButtonRect(tile, hasTopLeftButton = hasTopLeft, control, padding, step = 44f, gap = 4f)) else emptyList()) +
                if (!isVideo) listOf(noteeFullScreenButtonRect(tile, hasTopLeftButton = hasTopLeft, hasRightButtonsCount = fsRightCount, isGripLeft = isLeft, control = control, padding = padding, step = fsStep, gap = 4f)) else emptyList()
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
            // Tied to the grip and never beside the picture: inside on its row, or under, above, or over the grip
            val isOnTheRow = pill.top < input.grip.bottom && pill.bottom > input.grip.top
            val isInsideByIt = if (input.isGripLeft) abs(pill.left - (input.grip.right + input.gap)) < 1f else abs(pill.right - (input.grip.left - input.gap)) < 1f
            val outer = input.avoid.fold(Rect(minOf(input.card.left, input.grip.left), minOf(input.card.top, input.grip.top), maxOf(input.card.right, input.grip.right), maxOf(input.card.bottom, input.grip.bottom))) { all, it ->
                Rect(minOf(all.left, it.left), minOf(all.top, it.top), maxOf(all.right, it.right), maxOf(all.bottom, it.bottom))
            }
            val isOutsideSides = pill.right <= input.picture.left + 0.5f || pill.left >= input.picture.right - 0.5f
            assertTrue(!(isOnTheRow && isOutsideSides), "the pill is beside the picture, $why")
            val isByTheGrip = isOnTheRow && isInsideByIt
            val end = if (input.isGripLeft) pill.left else pill.right
            val gripEnd = if (input.isGripLeft) input.grip.left else input.grip.right
            val centredLeft = ((input.picture.left + input.picture.right - input.pill.width) / 2f)
                .coerceIn(0f, (input.frameWidth - input.pill.width).coerceAtLeast(0f))
            val isHorizontalMatch = if (input.picture.width < input.pill.width) abs(pill.left - centredLeft) < 1f
            else abs(end - gripEnd) < 1f || pill.left < 0.5f || pill.right > input.frameWidth - 0.5f
            val isUnderOrOver = isHorizontalMatch && (abs(pill.top - (outer.bottom + input.gap)) < 1f || abs(pill.bottom - (outer.top - input.gap)) < 1f)
            val isOverTheGrip = isHorizontalMatch && abs(pill.bottom - (input.grip.top - input.gap)) < 1f
            assertTrue(isByTheGrip || isUnderOrOver || isOverTheGrip, "not placed as asked, $why")
            // With a finger the pill never covers the picture beside the one it sizes, unless the window
            // has room neither under the mosaic nor over it
            val hasRoomUnderOrOver = outer.bottom + input.gap + input.pill.height <= input.windowBottom + 0.5f || outer.top - input.gap - input.pill.height >= input.windowTop - 0.5f
            if (input.staysInItsTile && hasRoomUnderOrOver) {
                val covered = case.tiles.filter { it != input.gripTile && it.overlaps(pill) }
                assertTrue(covered.isEmpty(), "the pill covers the tiles $covered beside the grip's own ${input.gripTile}, $why")
            }
            val isInside = input.picture.contains(pill.topLeft) && input.picture.contains(pill.bottomRight)
            if (isInside) inside++ else outside++
            // Inside a picture too small for it only as the last place: the window has room neither under
            // the picture nor over it, and the row over the grip is taken (a control of a tile) or out
            val overX = if (input.picture.width < input.pill.width) centredLeft
            else (if (input.isGripLeft) input.grip.left else input.grip.right - input.pill.width).coerceIn(0f, (input.frameWidth - input.pill.width).coerceAtLeast(0f))
            val overTheGrip = Rect(Offset(overX, input.grip.top - input.gap - input.pill.height), input.pill)
            val isOverTheGripFree = overTheGrip.left >= -0.5f && overTheGrip.right <= input.frameWidth + 0.5f && overTheGrip.top >= input.windowTop - 0.5f &&
                overTheGrip.bottom <= input.windowBottom + 0.5f && input.avoid.none { it.overlaps(overTheGrip) } && !input.grip.overlaps(overTheGrip)
            if (isInside && isInsideByIt && (hasRoomUnderOrOver || isOverTheGripFree)) assertTrue(pill.width <= input.picture.width * input.maxShare + 0.5f, "inside a picture too small for it, $why")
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

    // A small picture: never beside; under it, centred on the picture's axis when narrower than the
    // pill, or its end under the grip when wider
    @Test
    fun aSmallPictureOnAPhoneHasItsPillUnderItsEndUnderTheGrip() {
        val narrowAtEdge = Rect(0f, 100f, 120f, 190f)
        val gripAtEdge = Rect(narrowAtEdge.right - 44f, narrowAtEdge.bottom - 44f, narrowAtEdge.right, narrowAtEdge.bottom)
        val inputAtEdge = NoteePillPlaceInput(narrowAtEdge, narrowAtEdge, gripAtEdge, false, Size(220f, 52f), 300f, 0f, 700f, emptyList(), 4f)
        val pillAtEdge = Rect(noteePillPlace(inputAtEdge), inputAtEdge.pill)
        assertEquals(narrowAtEdge.bottom + 4f, pillAtEdge.top, 0.5f)
        assertEquals(0f, pillAtEdge.left, 0.5f)

        val narrowCentred = Rect(90f, 100f, 210f, 190f)
        val gripCentred = Rect(narrowCentred.right - 44f, narrowCentred.bottom - 44f, narrowCentred.right, narrowCentred.bottom)
        val inputCentred = NoteePillPlaceInput(narrowCentred, narrowCentred, gripCentred, false, Size(220f, 52f), 300f, 0f, 700f, emptyList(), 4f)
        val pillCentred = Rect(noteePillPlace(inputCentred), inputCentred.pill)
        assertEquals(narrowCentred.bottom + 4f, pillCentred.top, 0.5f)
        assertEquals(narrowCentred.center.x, pillCentred.center.x, 0.5f)

        val wider = Rect(20f, 100f, 270f, 190f)
        val gripWider = Rect(wider.right - 44f, wider.bottom - 44f, wider.right, wider.bottom)
        val inputWider = NoteePillPlaceInput(wider, wider, gripWider, false, Size(220f, 52f), 300f, 0f, 700f, emptyList(), 4f)
        val pillWider = Rect(noteePillPlace(inputWider), inputWider.pill)
        assertEquals(wider.bottom + 4f, pillWider.top, 0.5f)
        assertEquals(gripWider.right, pillWider.right, 0.5f)
    }

    // The owner's tall narrow gif (120x400) in a wide pane (900 dp): never beside; under it,
    // clamped at the left or centred when away from the sides, and over the grip when taller than the window
    @Test
    fun aTallNarrowGifAtTheLeftOfAWidePaneGoesUnderCentredAndNeverBeside() {
        val left = Rect(0f, 100f, 120f, 500f)
        val leftGrip = Rect(88f, 468f, 116f, 496f)
        val leftPill = Rect(noteePillPlace(NoteePillPlaceInput(left, left, leftGrip, false, Size(190f, 38f), 900f, 0f, 800f, emptyList(), 4f)), Size(190f, 38f))
        assertEquals(left.bottom + 4f, leftPill.top, 0.5f)
        assertEquals(0f, leftPill.left, 0.5f)

        val mid = Rect(390f, 100f, 510f, 500f)
        val midGrip = Rect(478f, 468f, 506f, 496f)
        val midPill = Rect(noteePillPlace(NoteePillPlaceInput(mid, mid, midGrip, false, Size(190f, 38f), 900f, 0f, 800f, emptyList(), 4f)), Size(190f, 38f))
        assertEquals(mid.bottom + 4f, midPill.top, 0.5f)
        assertEquals(mid.center.x, midPill.center.x, 0.5f)

        // Taller than the window: under and above are out of the window, so on the row over the grip
        val tall = Rect(390f, -100f, 510f, 580f)
        val tallGrip = Rect(478f, 548f, 506f, 576f)
        val tallPill = Rect(noteePillPlace(NoteePillPlaceInput(tall, tall, tallGrip, false, Size(190f, 38f), 900f, 0f, 600f, emptyList(), 4f)), Size(190f, 38f))
        assertEquals(tallGrip.top - 4f, tallPill.bottom, 0.5f)
        assertEquals(tall.center.x, tallPill.center.x, 0.5f)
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

    @Test
    fun aTallVideoNearTheTopWithOffscreenGripStaysInViewportAndAligned() {
        val pill = Size(190f, 38f)
        // Full-width tall video starting near the viewport top, grip scrolled below the bottom:
        // above does not fit in windowTop..windowBottom, under does not fit -> clamped inside viewport
        val widePicture = Rect(0f, 16f, 360f, 640f)
        val wideCard = Rect(0f, 16f, 360f, 700f)
        val wideGrip = Rect(328f, 608f, 356f, 636f)
        val widePill = Rect(
            noteePillPlace(NoteePillPlaceInput(widePicture, wideCard, wideGrip, false, pill, 360f, 0f, 400f, emptyList(), 4f)),
            pill,
        )
        assertTrue(widePill.top >= -0.5f && widePill.bottom <= 400.5f, "wide pill $widePill out of viewport 0..400")
        assertTrue(widePill.left >= -0.5f && widePill.right <= 360.5f, "wide pill $widePill out of frame 0..360")

        // Narrow centred tall video near the viewport top, grip scrolled below the bottom:
        // must stay inside viewport AND centred on the picture (not pushed beside it)
        val narrowPicture = Rect(200f, 16f, 320f, 640f)
        val narrowCard = Rect(200f, 16f, 320f, 700f)
        val narrowGrip = Rect(288f, 608f, 316f, 636f)
        val narrowPill = Rect(
            noteePillPlace(NoteePillPlaceInput(narrowPicture, narrowCard, narrowGrip, false, pill, 520f, 0f, 400f, emptyList(), 4f)),
            pill,
        )
        assertTrue(narrowPill.top >= -0.5f && narrowPill.bottom <= 400.5f, "narrow pill $narrowPill out of viewport 0..400")
        assertEquals(narrowPicture.center.x, narrowPill.center.x, 0.5f, "narrow pill $narrowPill should be centred on $narrowPicture, not beside it")
    }
}
