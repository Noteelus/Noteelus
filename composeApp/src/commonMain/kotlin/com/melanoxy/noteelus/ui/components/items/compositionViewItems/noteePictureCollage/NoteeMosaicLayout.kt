package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.ui.geometry.Rect

// The mosaic of a gallery (docs/design/pane-pictures.md, « La mosaïque »): where each picture goes,
// for its proportions, its rank and the width the gallery takes. No picture is ever left out. A pure
// function, sizes in and rectangles out, so that the pane, the drag and the tests read the same one

// The proportions a tile may take, width over height: a panorama or a tall screenshot shows its
// middle in a tile of these proportions at most, so that no tile is a thin strip
internal const val MOSAIC_MIN_RATIO = 0.5f
internal const val MOSAIC_MAX_RATIO = 2f

// The least share of a row's width a tile takes, in a row of two and of three
private const val MIN_SHARE_OF_TWO = 0.3f
private const val MIN_SHARE_OF_THREE = 0.2f

// The heights of a row, as shares of the mosaic's width: a row of portraits never takes a whole
// screen, a row of panoramas never a thin band. The large picture on top has its own cap
private const val MIN_ROW_HEIGHT = 0.22f
private const val MAX_ROW_HEIGHT = 0.55f
private const val MAX_LEAD_HEIGHT = 0.5f
// On a phone a portrait as the large picture may stand taller, or it shows as a thin band
private const val MAX_NARROW_PORTRAIT_LEAD_HEIGHT = 0.66f

// The large picture on the left of three: its share of the width, and the height of the whole
private const val MIN_LEAD_SHARE = 0.45f
private const val MAX_LEAD_SHARE = 0.66f
private const val MAX_COLUMN_HEIGHT = 0.66f

// The rectangles of the pictures, in the order they were given, and the mosaic's height
internal data class NoteeMosaic(val tiles: List<Rect>, val height: Float)

// ratios: each picture's width over its height, as it shows turned (its crop is not counted, so
// that framing a picture in its tile never changes the mosaic). narrow: the layouts of a phone
internal fun noteeMosaicOf(ratios: List<Float>, width: Float, gap: Float, narrow: Boolean): NoteeMosaic {
    if (ratios.isEmpty() || width <= 0f) return NoteeMosaic(emptyList(), 0f)
    val r = ratios.map { if (it.isFinite() && it > 0f) it.coerceIn(MOSAIC_MIN_RATIO, MOSAIC_MAX_RATIO) else 1f }
    val n = r.size
    if (n == 3 && !narrow && r[0] < 1f) return leadOnTheLeft(r, width, gap)
    val rows: List<Int> = when {
        n == 1 -> listOf(1)
        n == 2 -> listOf(2)
        n == 3 -> listOf(1, 2)
        n == 4 -> listOf(2, 2)
        n == 5 -> if (narrow) listOf(1, 2, 2) else listOf(2, 3)
        narrow -> (if (n % 2 == 1) listOf(1) else emptyList()) + List(n / 2) { 2 }
        else -> balancedRows(r, width, gap)
    }
    return rowsOf(r, rows, width, gap, narrow)
}

// The rows, each as wide as the mosaic, one under the other
private fun rowsOf(r: List<Float>, rows: List<Int>, width: Float, gap: Float, narrow: Boolean): NoteeMosaic {
    val tiles = ArrayList<Rect>(r.size)
    var top = 0f
    var first = 0
    rows.forEachIndexed { index, count ->
        val row = r.subList(first, first + count)
        val height = rowHeightOf(row, width, gap, isLead = count == 1 && rows.size > 1 && index == 0, tallLead = narrow && row[0] < 1f)
        var left = 0f
        sharesOf(row).forEach { share ->
            val tileWidth = (width - gap * (count - 1)) * share
            tiles += Rect(left, top, left + tileWidth, top + height)
            left += tileWidth + gap
        }
        top += height + gap
        first += count
    }
    return NoteeMosaic(tiles, top - gap)
}

// The height the row's pictures have side by side at their proportions, kept within its bounds
private fun rowHeightOf(row: List<Float>, width: Float, gap: Float, isLead: Boolean, tallLead: Boolean = false): Float {
    val natural = (width - gap * (row.size - 1)) / row.sum()
    val max = if (isLead) (if (tallLead) MAX_NARROW_PORTRAIT_LEAD_HEIGHT else MAX_LEAD_HEIGHT) else MAX_ROW_HEIGHT
    // A picture alone keeps its own proportions
    return if (row.size == 1 && !isLead) natural
    else natural.coerceIn(width * MIN_ROW_HEIGHT, width * max)
}

// The share of the row's width each picture takes: as its proportions want, but none narrower
// than its least share, the others giving it the width it lacks
private fun sharesOf(row: List<Float>): List<Float> {
    if (row.size == 1) return listOf(1f)
    val min = if (row.size == 2) MIN_SHARE_OF_TWO else MIN_SHARE_OF_THREE
    val shares = row.map { it / row.sum() }.toMutableList()
    repeat(row.size) {
        val low = shares.indices.filter { shares[it] < min }
        if (low.isEmpty()) return shares
        val lacking = low.sumOf { (min - shares[it]).toDouble() }.toFloat()
        val others = shares.indices.filter { it !in low }
        val othersTotal = others.sumOf { shares[it].toDouble() }.toFloat()
        low.forEach { shares[it] = min }
        others.forEach { shares[it] -= lacking * shares[it] / othersTotal }
    }
    return shares
}

// Six pictures and more on a wide pane: as few rows as rows of three allow, each of two or three
// pictures, the twos where the rows' heights end up nearest each other
private fun balancedRows(r: List<Float>, width: Float, gap: Float): List<Int> {
    val n = r.size
    val rowCount = (n + 2) / 3
    val twos = rowCount * 3 - n
    var best: List<Int> = List(rowCount) { if (it < twos) 2 else 3 }
    var bestSpread = Float.MAX_VALUE
    // Every place of the twos among the rows: at most 3 rows of two, since a row of three less
    // would take one row less
    fun choose(from: Int, left: Int, rows: List<Int>) {
        if (rows.size == rowCount) {
            if (left > 0) return
            var first = 0
            val heights = rows.map { count ->
                rowHeightOf(r.subList(first, first + count), width, gap, isLead = false).also { first += count }
            }
            val spread = heights.max() - heights.min()
            if (spread < bestSpread - 0.5f) {
                bestSpread = spread
                best = rows
            }
            return
        }
        if (left > 0) choose(from + 1, left - 1, rows + 2)
        if (rowCount - rows.size > left) choose(from + 1, left, rows + 3)
    }
    choose(0, twos, emptyList())
    return best
}

// Three pictures, the first a portrait: it takes the left, the two others one over the other on
// its right, the whole as high as the first wants at its share
private fun leadOnTheLeft(r: List<Float>, width: Float, gap: Float): NoteeMosaic {
    val across = 1f / r[1] + 1f / r[2]
    val wanted = r[0] * ((width - gap) * across + gap) / (1f + r[0] * across)
    val leadWidth = wanted.coerceIn(width * MIN_LEAD_SHARE, width * MAX_LEAD_SHARE)
    val height = (leadWidth / r[0]).coerceIn(width * MIN_ROW_HEIGHT * 2, width * MAX_COLUMN_HEIGHT)
    val right = leadWidth + gap
    // The two on the right share the height as their proportions want, neither under a third
    val upperShare = ((1f / r[1]) / across).coerceIn(0.34f, 0.66f)
    val upper = (height - gap) * upperShare
    return NoteeMosaic(
        tiles = listOf(
            Rect(0f, 0f, leadWidth, height),
            Rect(right, 0f, width, upper),
            Rect(right, upper + gap, width, height),
        ),
        height = height,
    )
}

// ---- AT THEIR ORIGINAL PROPORTIONS (ratio=original) ----

// The most pictures side by side in a row at their proportions, on a wide pane and on a phone
private const val MOST_IN_A_ROW = 3
private const val MOST_IN_A_ROW_NARROW = 2

// The height a row aims at, as a share of the gallery's width
private const val AIMED_ROW_HEIGHT = 0.38f
private const val AIMED_ROW_HEIGHT_NARROW = 0.55f

// A gallery whose pictures keep their proportions, nothing cut: rows as wide as the gallery, in each
// row the pictures as high as each other, each as wide as its proportions want. The note's order is
// kept; how many go in each row is chosen so that the rows' heights come nearest the aimed one. A
// panorama gets a low row, portraits a high one: no row is ever cut to a height
internal fun noteeNaturalRowsOf(ratios: List<Float>, width: Float, gap: Float, narrow: Boolean): NoteeMosaic {
    if (ratios.isEmpty() || width <= 0f) return NoteeMosaic(emptyList(), 0f)
    val r = ratios.map { if (it.isFinite() && it > 0f) it else 1f }
    val most = if (narrow) MOST_IN_A_ROW_NARROW else MOST_IN_A_ROW
    val aimed = width * if (narrow) AIMED_ROW_HEIGHT_NARROW else AIMED_ROW_HEIGHT
    fun heightOf(from: Int, to: Int) = (width - gap * (to - from - 1)) / r.subList(from, to).sum()
    // The fewest squared misses from the aimed height for the first i pictures, and the size of the
    // last row that gives it
    val best = FloatArray(r.size + 1) { Float.MAX_VALUE }
    val lastRow = IntArray(r.size + 1)
    best[0] = 0f
    for (i in 1..r.size) for (count in 1..minOf(most, i)) {
        val miss = (heightOf(i - count, i) - aimed) / width
        val cost = best[i - count] + miss * miss
        if (cost < best[i]) {
            best[i] = cost
            lastRow[i] = count
        }
    }
    val rows = ArrayList<Int>()
    var end = r.size
    while (end > 0) {
        rows.add(0, lastRow[end])
        end -= lastRow[end]
    }
    val tiles = ArrayList<Rect>(r.size)
    var top = 0f
    var first = 0
    rows.forEach { count ->
        val height = heightOf(first, first + count)
        var left = 0f
        for (index in first until first + count) {
            // The last one ends at the gallery's edge, whatever the sums lost
            val right = if (index == first + count - 1) width else left + r[index] * height
            tiles += Rect(left, top, right, top + height)
            left = right + gap
        }
        top += height + gap
        first += count
    }
    return NoteeMosaic(tiles, top - gap)
}
