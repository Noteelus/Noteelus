package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The mosaic of a gallery (docs/design/pane-pictures.md): every picture has its tile, none is
// hidden, the tiles fill the width with even gaps, and the layout follows their number
class NoteeMosaicLayoutTest {

    private val width = 768f
    private val gap = 4f
    private val portrait = 2 / 3f
    private val landscape = 3 / 2f
    private val square = 1f

    // Portrait, landscape, square, in turn, as a phone's camera roll mixes them
    private fun mixed(n: Int) = List(n) { listOf(portrait, landscape, square)[it % 3] }

    // The tiles grouped by their top, one list per row, left to right
    private fun rowsOf(tiles: List<Rect>): List<List<Rect>> =
        tiles.groupBy { Math.round(it.top) }.toSortedMap().values.map { row -> row.sortedBy { it.left } }

    // What every mosaic keeps: a tile per picture, inside the width, apart by the gap, none over another
    private fun assertSound(mosaic: NoteeMosaic, n: Int, width: Float = this.width) {
        assertEquals(n, mosaic.tiles.size, "a tile for each picture")
        mosaic.tiles.forEach { tile ->
            assertTrue(tile.left >= -0.01f && tile.right <= width + 0.01f && tile.top >= -0.01f && tile.bottom <= mosaic.height + 0.01f, "inside: $tile")
            assertTrue(tile.width > 0f && tile.height > 0f, "never empty: $tile")
        }
        for (a in mosaic.tiles.indices) for (b in mosaic.tiles.indices) if (a < b) {
            val overlap = mosaic.tiles[a].intersect(mosaic.tiles[b])
            assertTrue(overlap.width <= 0.01f || overlap.height <= 0.01f, "tiles $a and $b do not overlap")
        }
        // Each row reaches both edges, its tiles the gap apart
        mosaic.tiles.forEach { tile ->
            val neighbours = mosaic.tiles.filter { it != tile && it.top < tile.bottom && it.bottom > tile.top }
            val nextRight = neighbours.filter { it.left >= tile.right }.minByOrNull { it.left }
            if (nextRight != null) assertEquals(gap, nextRight.left - tile.right, 0.01f, "the gap across")
            else assertEquals(width, tile.right, 0.01f, "the last tile of a row reaches the right edge")
        }
    }

    @Test
    fun onePictureFillsTheWidthAtItsProportions() {
        val mosaic = noteeMosaicOf(listOf(landscape), width, gap, narrow = false)
        assertSound(mosaic, 1)
        assertEquals(Rect(0f, 0f, width, width / landscape), mosaic.tiles.single())
    }

    @Test
    fun twoPicturesAreSideBySideAtOneHeight() {
        val mosaic = noteeMosaicOf(listOf(landscape, square), width, gap, narrow = false)
        assertSound(mosaic, 2)
        val (a, b) = mosaic.tiles
        assertEquals(a.top, b.top)
        assertEquals(a.height, b.height)
        assertTrue(a.left < b.left)
        // The landscape takes the larger share, as its proportions want
        assertEquals(landscape / square, a.width / b.width, 0.01f)
    }

    @Test
    fun threePicturesAreOneLargeAndTwoStacked() {
        // A portrait first: it takes the left, the two others one over the other on its right
        val left = noteeMosaicOf(listOf(portrait, landscape, square), width, gap, narrow = false)
        assertSound(left, 3)
        val (lead, upper, lower) = left.tiles
        assertEquals(left.height, lead.height, 0.01f)
        assertEquals(upper.left, lower.left)
        assertEquals(gap, lower.top - upper.bottom, 0.01f)
        assertTrue(lead.width > upper.width, "the first is the large one")
        // A landscape first: it takes the top, the two others side by side under it
        val top = noteeMosaicOf(listOf(landscape, portrait, square), width, gap, narrow = false)
        assertSound(top, 3)
        assertEquals(listOf(1, 2), rowsOf(top.tiles).map { it.size })
        assertEquals(width, top.tiles[0].width, 0.01f)
    }

    @Test
    fun fourPicturesAreTwoByTwoAndFiveTwoOverThree() {
        assertEquals(listOf(2, 2), rowsOf(noteeMosaicOf(mixed(4), width, gap, narrow = false).tiles).map { it.size })
        assertEquals(listOf(2, 3), rowsOf(noteeMosaicOf(mixed(5), width, gap, narrow = false).tiles).map { it.size })
    }

    // From six on, rows of two or three, as few rows as rows of three allow, and the gallery's
    // order read left to right, top to bottom
    @Test
    fun oneToNinePicturesAllShowInBalancedRows() {
        for (n in 1..9) {
            val mosaic = noteeMosaicOf(mixed(n), width, gap, narrow = false)
            assertSound(mosaic, n)
            if (n >= 6) {
                val rows = rowsOf(mosaic.tiles)
                assertEquals((n + 2) / 3, rows.size, "$n pictures take ${(n + 2) / 3} rows")
                assertTrue(rows.all { it.size == 2 || it.size == 3 }, "rows of two or three for $n")
                assertEquals(mosaic.tiles, rows.flatten(), "the order of the note, row after row, for $n")
            }
        }
    }

    // A phone: three are one large on top and two under it, five one and two and two, and from six
    // on rows of two, one large first when their number is odd
    @Test
    fun aPhoneHasItsOwnNarrowerLayouts() {
        val phone = 368f
        for (n in 1..9) {
            val mosaic = noteeMosaicOf(mixed(n), phone, gap, narrow = true)
            assertSound(mosaic, n, phone)
            val rows = rowsOf(mosaic.tiles).map { it.size }
            assertTrue(rows.all { it <= 2 }, "never more than two across on a phone: $rows for $n")
            if (n >= 3) assertEquals(if (n % 2 == 1) listOf(1) + List(n / 2) { 2 } else List(n / 2) { 2 }, rows, "for $n")
        }
    }

    // A portrait as the large picture of a phone's mosaic keeps a tile taller than wide-ish, not a band
    @Test
    fun aPortraitLeadKeepsATallerTileOnAPhone() {
        val phone = 368f
        for (n in listOf(3, 5, 7)) {
            val mosaic = noteeMosaicOf(List(n) { if (it == 0) portrait else landscape }, phone, gap, narrow = true)
            assertSound(mosaic, n, phone)
            val lead = mosaic.tiles.first()
            assertTrue(lead.width / lead.height < 1.6f, "the portrait lead is not a thin band for $n: $lead")
        }
        // A landscape lead keeps the cap it had
        val landscapeLead = noteeMosaicOf(listOf(landscape, landscape, landscape), phone, gap, narrow = true).tiles.first()
        assertEquals(phone * 0.5f, landscapeLead.height, 0.01f)
    }

    // A panorama of ten to one and a strip of one to ten get tiles of sane proportions: they show
    // their middle, and no tile is a thin band
    @Test
    fun extremeProportionsGiveSaneTiles() {
        for (n in 1..9) for (extreme in listOf(10f, 0.1f, 100f, 0.01f)) {
            val ratios = List(n) { if (it % 2 == 0) extreme else square }
            listOf(false, true).forEach { narrow ->
                val w = if (narrow) 368f else width
                val mosaic = noteeMosaicOf(ratios, w, gap, narrow)
                assertSound(mosaic, n, w)
                mosaic.tiles.forEach { tile ->
                    val ratio = tile.width / tile.height
                    assertTrue(ratio in 0.15f..6.5f, "tile of $ratio for $n pictures of $extreme")
                    assertTrue(tile.height >= w * 0.15f, "no thin band: ${tile.height} for $n pictures of $extreme")
                }
                // No row of a mosaic takes a whole screen
                if (n > 1) assertTrue(mosaic.tiles.all { it.height <= w * 0.67f }, "no tile taller than two thirds of the width for $n of $extreme")
            }
        }
    }

    @Test
    fun aRatioThatDoesNotReadCountsAsASquare() {
        val mosaic = noteeMosaicOf(listOf(Float.NaN, 0f, -1f, Float.POSITIVE_INFINITY), width, gap, narrow = false)
        assertSound(mosaic, 4)
        assertTrue(mosaic.tiles.all { abs(it.width / it.height - mosaic.tiles[0].width / mosaic.tiles[0].height) < 0.5f })
    }

    @Test
    fun noPictureNoTile() {
        assertEquals(NoteeMosaic(emptyList(), 0f), noteeMosaicOf(emptyList(), width, gap, narrow = false))
    }

    // ---- FRAMING A PICTURE IN ITS TILE ----

    // A 2:1 picture in a square tile shows its middle half; zoomed twice from the middle, its middle
    // quarter; pushed against its right edge, its right part
    @Test
    fun theFramedPartKeepsTheTilesShapeAndStaysInThePicture() {
        val cover = com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTileWindowOf(2f, 1f, null)
        assertEquals(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.25f, 0f, 0.5f, 1f), cover)
        val zoomed = com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeWindowZoomed(cover, cover, 2f, androidx.compose.ui.geometry.Offset(0.5f, 0.5f))
        assertEquals(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.375f, 0.25f, 0.25f, 0.5f), zoomed)
        val pushed = com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeWindowPanned(zoomed, 5f, 5f)
        assertEquals(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.75f, 0.5f, 0.25f, 0.5f), pushed)
        // Never more than five times, never less than filling the tile
        val most = com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeWindowZoomed(cover, cover, 100f, androidx.compose.ui.geometry.Offset(0.5f, 0.5f))
        assertEquals(cover.width / 5, most.width, 0.0001f)
        assertEquals(cover, com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeWindowZoomed(zoomed, cover, 0.01f, androidx.compose.ui.geometry.Offset(0.5f, 0.5f)).copy(left = 0.25f, top = 0f))
        // A crop already written fills the tile from its middle, as the tile shows it
        val cropped = com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.noteeTileWindowOf(2f, 2f, com.melanoxy.noteelus.core.notee.NoteePictureCrop(0f, 0f, 0.5f, 1f))
        assertEquals(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0f, 0.25f, 0.5f, 0.5f), cropped)
    }

    @Test
    fun theFramedPartIsWrittenInTenthsOfAPercentNeverPast100() {
        assertEquals("12.5,0,62.5,100", com.melanoxy.noteelus.core.notee.noteeTileCropValue(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.125f, 0f, 0.625f, 1f)))
        assertEquals("33.3,0,66.7,100", com.melanoxy.noteelus.core.notee.noteeTileCropValue(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.33333f, 0f, 0.66667f, 1f)))
        assertEquals("25,25,50,50", com.melanoxy.noteelus.core.notee.noteeTileCropValue(com.melanoxy.noteelus.core.notee.NoteePictureCrop(0.25f, 0.25f, 0.5f, 0.5f)))
    }

    // ---- AT THEIR ORIGINAL PROPORTIONS (ratio=original) ----

    // Over generated galleries, at every width: no picture cut (each tile has its picture's
    // proportions, within a pixel), the pictures of a row as high as each other within a pixel, each
    // row as wide as the gallery, the note's order kept, and the rows under each other with the gap
    @Test
    fun atTheirOriginalProportionsNothingIsCutEachRowIsOneHeightAndFillsTheWidth() {
        val random = kotlin.random.Random(1311)
        repeat(3_000) {
            val count = random.nextInt(2, 13)
            val ratios = List(count) { listOf(0.33f, 0.5f, 0.56f, 0.75f, 1f, 1.33f, 1.5f, 1.78f, 2.4f, 3.5f, random.nextFloat() * 4f + 0.2f).random(random) }
            val narrow = random.nextBoolean()
            val width = if (narrow) random.nextInt(280, 480).toFloat() else random.nextInt(480, 1400).toFloat()
            val mosaic = noteeNaturalRowsOf(ratios, width, 4f, narrow)
            val why = "$ratios at $width"
            assertEquals(count, mosaic.tiles.size, why)
            // Rounded to pixels as the pane places them: edges rounded, not sizes
            val placed = mosaic.tiles.map { Rect(Math.round(it.left).toFloat(), Math.round(it.top).toFloat(), Math.round(it.right).toFloat(), Math.round(it.bottom).toFloat()) }
            placed.forEachIndexed { index, tile ->
                val wanted = ratios[index]
                // A pixel more or less on either side
                val low = (tile.width - 1f) / (tile.height + 1f)
                val high = (tile.width + 1f) / (tile.height - 1f)
                assertTrue(wanted in low..high, "picture $index cut: tile $tile for $wanted, $why")
            }
            val rows = placed.groupBy { it.top }
            assertTrue(rows.keys.sorted().zipWithNext().all { (a, b) -> b > a }, why)
            var expectedTop = 0f
            rows.keys.sorted().forEach { top ->
                val row = rows.getValue(top).sortedBy { it.left }
                assertTrue(row.all { abs(it.height - row[0].height) <= 1f }, "a row of several heights: $row, $why")
                assertEquals(0f, row.first().left, "a row starts at the left: $why")
                assertEquals(width, row.last().right, 1f, "a row fills the width: $why")
                row.zipWithNext().forEach { (a, b) -> assertEquals(4f, b.left - a.right, 1f, "the gap: $why") }
                assertEquals(expectedTop, top, 1f, why)
                expectedTop = top + row[0].height + 4f
            }
            // Read left to right and top to bottom, the order is the note's
            val order = placed.withIndex().sortedWith(compareBy({ it.value.top }, { it.value.left })).map { it.index }
            assertEquals((0 until count).toList(), order, why)
            assertTrue(rows.values.all { it.size <= if (narrow) 2 else 3 }, why)
        }
    }

    // Three landscapes side by side on a wide pane; a portrait and two landscapes on a phone in two rows
    @Test
    fun atTheirOriginalProportionsThreeLandscapesMakeOneRow() {
        val wide = noteeNaturalRowsOf(listOf(1.5f, 1.33f, 1.78f), 900f, 4f, narrow = false)
        assertTrue(wide.tiles.all { it.top == 0f }, "${wide.tiles}")
        val phone = noteeNaturalRowsOf(listOf(0.75f, 1.5f, 1.5f), 360f, 4f, narrow = true)
        assertTrue(phone.tiles.map { it.top }.distinct().size == 2, "${phone.tiles}")
    }
}
