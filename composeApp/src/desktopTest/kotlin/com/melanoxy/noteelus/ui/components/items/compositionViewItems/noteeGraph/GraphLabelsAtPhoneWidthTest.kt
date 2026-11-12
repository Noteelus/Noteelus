@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A bar graph of a few categories at a phone's width writes a label under every bar, on two lines
// when its words fit, slanted when one does not
class GraphLabelsAtPhoneWidthTest {

    private val barColor = Color(0xFF00AA00)

    // For each bar, whether ink stands just under it, where its label starts; and whether ink runs
    // deeper than two lines of labels, as only slanted labels do
    private class Labels(val underTheBars: List<Boolean>, val runDeep: Boolean)

    private fun labelsUnderTheBars(labels: List<String>): Labels {
        val series = NoteeGraphItem("", barColor, "", "", xValues = labels.indices.map { it.toDouble() }, yValues = labels.indices.map { 10.0 + it })
        val scene = ImageComposeScene(width = 400, height = 500) { NoteeGraph(noteeGraphUiState = NoteeGraphUiState("Bars", "bar", listOf(series), labels)) }
        try {
            val pixels = scene.render().toComposeImageBitmap().toPixelMap()
            fun Color.isGreen() = alpha > 0.5f && abs(red - barColor.red) < 0.1f && abs(green - barColor.green) < 0.1f && abs(blue - barColor.blue) < 0.1f
            val ink = (0 until pixels.height).flatMap { y -> (0 until pixels.width).filter { x -> pixels[x, y].isGreen() }.map { x -> x to y } }
            val bottom = ink.maxOf { it.second }
            // The bars, as runs of columns of their colour
            val columns = ink.map { it.first }.distinct().sorted()
            val bars = mutableListOf(mutableListOf(columns.first()))
            columns.drop(1).forEach { x -> if (x == bars.last().last() + 1) bars.last() += x else bars += mutableListOf(x) }
            val under = bars.map { bar ->
                val center = (bar.first() + bar.last()) / 2
                (bottom + 4..bottom + 30).any { y -> (center - 12..center + 4).any { x -> pixels[x, y].alpha > 0.5f && !pixels[x, y].isGreen() } }
            }
            val deep = (bottom + 45 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels[x, y].alpha > 0.5f } }
            return Labels(under, deep)
        } finally {
            scene.close()
        }
    }

    @Test
    fun longWordsAreSlantedAndEveryBarKeepsItsLabel() {
        val labels = listOf("Alimentation", "Transport en commun", "Loyer", "Loisirs", "Électricité", "Assurances habitation")
        val drawn = labelsUnderTheBars(labels)
        assertEquals(labels.size, drawn.underTheBars.size, "the bars")
        assertTrue(drawn.underTheBars.all { it }, "a bar has no label: ${drawn.underTheBars}")
        // « Alimentation » does not fit its bar: slanted rather than broken into « Alimen / tation »
        assertTrue(drawn.runDeep, "the labels are not slanted")
    }

    @Test
    fun shortWordsKeepEveryLabelToo() {
        val labels = listOf("Lot un", "Lot deux", "Lot trois", "Lot quatre", "Lot cinq")
        val drawn = labelsUnderTheBars(labels)
        assertTrue(drawn.underTheBars.all { it }, "a bar has no label: ${drawn.underTheBars}")
        assertTrue(!drawn.runDeep, "words that fit are slanted")
    }
}
