package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.platform.ComicPageEntry
import com.melanoxy.noteelus.core.platform.ComicPageType

/**
 * One visible spread in the comic reader: either a single page or a pair of facing pages.
 * [pageIndices] is always in logical reading order (earliest page index first).
 * Use [displayOrder] to render left-to-right or right-to-left (Manga).
 */
data class ComicSpread(
    val pageIndices: List<Int>,
) {
    val firstPageIndex: Int get() = pageIndices.first()
    val lastPageIndex: Int get() = pageIndices.last()
    val isDouble: Boolean get() = pageIndices.size == 2

    fun displayOrder(direction: ComicReadingDirection): List<Int> =
        if (direction == ComicReadingDirection.RTL && pageIndices.size == 2) {
            listOf(pageIndices[1], pageIndices[0])
        } else {
            pageIndices
        }
}

private const val LANDSCAPE_SPREAD_RATIO_THRESHOLD = 1.15f

/**
 * Returns true when a page should stand alone even in Double Page mode (explicitly flagged as a
 * double-page spread in `ComicInfo.xml` or whose aspect ratio is clearly landscape).
 */
fun isWideSpreadPage(
    entry: ComicPageEntry?,
    knownDimensions: Pair<Int, Int>?,
): Boolean {
    if (entry?.isDoublePage == true || entry?.pageType == ComicPageType.DOUBLE_PAGE) return true
    val dims: Pair<Int, Int> = knownDimensions ?: entry?.let {
        val ew = it.imageWidth
        val eh = it.imageHeight
        if (ew != null && eh != null) ew to eh else null
    } ?: return false
    val (w, h) = dims
    return w > 0 && h > 0 && (w.toFloat() / h.toFloat()) >= LANDSCAPE_SPREAD_RATIO_THRESHOLD
}

/**
 * Computes the ordered list of [ComicSpread]s for a comic book given the layout mode, cover-solo
 * setting, manual offset shift (0 or 1), and known page dimensions.
 *
 * Smart double-page rules (YACReader-compatible):
 * - Page 0 (`FrontCover`) stands alone when [coverPageAlone] is true (unless shifted by [spreadOffset] == 1).
 * - Any wide/landscape spread stands alone and never pairs with an adjacent page.
 * - Remaining regular portrait pages pair sequentially (2 by 2).
 */
fun computeComicSpreads(
    pages: List<ComicPageEntry>,
    layoutMode: ComicLayoutMode,
    coverPageAlone: Boolean = true,
    spreadOffset: Int = 0,
    dimensionsByPage: Map<Int, Pair<Int, Int>> = emptyMap(),
): List<ComicSpread> {
    if (pages.isEmpty()) return emptyList()
    if (layoutMode != ComicLayoutMode.DOUBLE_SMART) {
        return pages.indices.map { ComicSpread(listOf(it)) }
    }

    val spreads = mutableListOf<ComicSpread>()
    var i = 0
    val count = pages.size

    // Effective cover-alone behavior: XOR with spreadOffset (0 or 1) so user can shift pairing by 1 page
    val firstPageSolo = if ((spreadOffset and 1) == 1) !coverPageAlone else coverPageAlone

    if (firstPageSolo && count > 0) {
        spreads += ComicSpread(listOf(0))
        i = 1
    }

    while (i < count) {
        val cur = pages[i]
        if (isWideSpreadPage(cur, dimensionsByPage[i])) {
            spreads += ComicSpread(listOf(i))
            i += 1
            continue
        }
        if (i + 1 < count) {
            val next = pages[i + 1]
            if (isWideSpreadPage(next, dimensionsByPage[i + 1])) {
                spreads += ComicSpread(listOf(i))
                i += 1
            } else {
                spreads += ComicSpread(listOf(i, i + 1))
                i += 2
            }
        } else {
            spreads += ComicSpread(listOf(i))
            i += 1
        }
    }
    return spreads
}

fun findSpreadIndexForPage(spreads: List<ComicSpread>, pageIndex: Int): Int {
    if (spreads.isEmpty()) return 0
    val exact = spreads.indexOfFirst { pageIndex in it.pageIndices }
    if (exact >= 0) return exact
    return spreads.indexOfLast { it.firstPageIndex <= pageIndex }.coerceAtLeast(0)
}
