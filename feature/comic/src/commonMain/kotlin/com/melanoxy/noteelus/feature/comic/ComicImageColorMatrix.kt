package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * Builds a GPU-accelerated [ColorFilter] combining Brightness, Contrast, and Gamma adjustments
 * (YACReader-style image enhancement for aged or washed-out comic scans).
 * Returns `null` when all values are at identity so normal pages pay zero rendering overhead.
 */
fun buildComicColorFilter(adj: ComicImageAdjustments): ColorFilter? {
    val b = adj.brightness.coerceIn(0.6f, 1.5f)
    val c = adj.contrast.coerceIn(0.6f, 1.6f)
    val g = adj.gamma.coerceIn(0.7f, 1.4f)
    if (b == 1f && c == 1f && g == 1f) return null

    // Combine brightness & gamma lift, then apply contrast around mid-gray (128).
    // Gamma > 1 brightens midtones (lift + gentle slope), Gamma < 1 deepens midtones/blacks.
    val gammaGain = 1f + (g - 1f) * 0.45f
    val gammaBias = (g - 1f) * 42f
    val scale = (b * c * gammaGain).coerceIn(0.25f, 3.0f)
    val translate = ((0.5f * (1f - c)) * 255f) + ((b - 1f) * 32f) + gammaBias

    val matrix = ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    return ColorFilter.colorMatrix(matrix)
}
