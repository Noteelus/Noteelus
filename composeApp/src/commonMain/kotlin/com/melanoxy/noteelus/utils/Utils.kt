package com.melanoxy.noteelus.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.theme.AmberGoldColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import kotlin.math.abs
import kotlin.random.Random
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

fun platformIsDesktop(): Boolean {
    return getPlatform().platformCategory == PlatformCategory.DESKTOP
}

fun TextRange.toIntRange(): IntRange {
    return IntRange(this.min, this.max -1)
}

@OptIn(ExperimentalUuidApi::class)
internal val randomUUID: String
    get() = Uuid.random().toString()

fun String.trimOneNewline(): String {
    var result = this
    // Remove one newline at start if present
    if (result.startsWith("\n")) {
        result = result.substring(1)
    } else if (result.startsWith("\r")) {
        result = result.substring(1)
    }

    // Remove one newline at end if present
    if (result.endsWith("\n")) {
        result = result.substring(0, result.length - 1)
    } else if (result.endsWith("\r")) {
        result = result.substring(0, result.length - 1)
    }

    return result
}

/**
 * Generates a list of distinct colors, first using Material Design colors,
 * then falling back to random generation if more colors are needed.
 *
 * @param count Number of distinct colors needed
 * @return List of distinct Color objects
 */
fun generateDistinctNoteeColors(count: Int): List<Color> {

    val noteeColors = listOf(
        CoralOrangeColor,
        ElectricBlueColor,
        AmberGoldColor,
        ForestGreenColor
    )

    val result = mutableListOf<Color>()

    // First, use predefined Material colors
    result.addAll(noteeColors.take(count))

    // If we need more colors than predefined ones, generate random ones
    if (count > noteeColors.size) {
        result.addAll(generateDistinctMaterialColors(count - noteeColors.size))
    }

    return result
}

/**
 * Generates a list of distinct random colors that follow Material Design guidelines.
 *
 * @param count Number of distinct colors needed
 * @return List of distinct Color objects
 */
fun generateDistinctMaterialColors(count: Int): List<Color> {
    // Material Design recommends using hues that are at least 40 degrees apart
    val minHueDifference = 40f

    // We'll use HSL (Hue, Saturation, Lightness) for better control
    val colors = mutableListOf<Color>()
    val usedHues = mutableListOf<Float>()

    // Material Design typically uses saturations between 0.35 and 0.85
    // and lightness between 0.3 and 0.7 for good readability
    val saturationRange = 0.35f..0.85f
    val lightnessRange = 0.3f..0.7f

    fun isHueDistinct(hue: Float): Boolean {
        return usedHues.none { existingHue ->
            val diff = abs(existingHue - hue)
            val wrappedDiff = minOf(diff, 360f - diff)
            wrappedDiff < minHueDifference
        }
    }

    fun generateRandomColor(): Color {
        var attempts = 0
        val maxAttempts = 100

        while (attempts < maxAttempts) {
            // Generate random hue (0-360)
            val hue = Random.nextFloat() * 360f

            if (isHueDistinct(hue)) {
                val saturation = saturationRange.start +
                        Random.nextFloat() * (saturationRange.endInclusive - saturationRange.start)
                val lightness = lightnessRange.start +
                        Random.nextFloat() * (lightnessRange.endInclusive - lightnessRange.start)

                usedHues.add(hue)
                return hslToColor(hue, saturation, lightness)
            }
            attempts++
        }

        // Fallback: If we can't find a distinct hue, use the most different one possible
        val hue = findMostDistantHue(usedHues)
        val saturation = saturationRange.start +
                Random.nextFloat() * (saturationRange.endInclusive - saturationRange.start)
        val lightness = lightnessRange.start +
                Random.nextFloat() * (lightnessRange.endInclusive - lightnessRange.start)

        usedHues.add(hue)
        return hslToColor(hue, saturation, lightness)
    }

    repeat(count) {
        colors.add(generateRandomColor())
    }

    return colors
}

/**
 * Converts HSL (Hue, Saturation, Lightness) to Color
 */
private fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
    fun hueToRgb(p: Float, q: Float, t: Float): Float {
        var tt = t
        if (tt < 0f) tt += 1f
        if (tt > 1f) tt -= 1f
        if (tt < 1f/6f) return p + (q - p) * 6f * tt
        if (tt < 1f/2f) return q
        if (tt < 2f/3f) return p + (q - p) * (2f/3f - tt) * 6f
        return p
    }

    if (saturation == 0f) {
        return Color(lightness, lightness, lightness)
    }

    val q = if (lightness < 0.5f) {
        lightness * (1 + saturation)
    } else {
        lightness + saturation - lightness * saturation
    }
    val p = 2 * lightness - q
    val h = hue / 360f

    val r = hueToRgb(p, q, h + 1f/3f)
    val g = hueToRgb(p, q, h)
    val b = hueToRgb(p, q, h - 1f/3f)

    return Color(r, g, b)
}

/**
 * Finds the most distant hue from a list of existing hues
 */
private fun findMostDistantHue(existingHues: List<Float>): Float {
    if (existingHues.isEmpty()) return 0f

    var maxMinDistance = 0f
    var bestHue = 0f

    for (candidateHue in 0..359 step 5) { // Check every 5 degrees
        var minDistance = Float.POSITIVE_INFINITY

        for (existingHue in existingHues) {
            val diff = abs(existingHue - candidateHue)
            val distance = minOf(diff, 360f - diff)
            minDistance = minOf(minDistance, distance)
        }

        if (minDistance > maxMinDistance) {
            maxMinDistance = minDistance
            bestHue = candidateHue.toFloat()
        }
    }

    return bestHue
}
