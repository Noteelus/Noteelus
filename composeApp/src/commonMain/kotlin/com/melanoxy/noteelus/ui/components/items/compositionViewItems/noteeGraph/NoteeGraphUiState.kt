package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.StringResource

data class NoteeGraphUiState(
    val title: String,
    val graphType: String, // line, bar or pie; todo later to enum GraphType
    val graphItems: List<NoteeGraphItem>,
    // A label under each point, the points at 0, 1, 2…, in place of the numbers of the x axis
    val xLabels: List<String>? = null,
    // A pie draws its first item alone, one slice for each of its numbers, in these colours, and
    // labels them with xLabels
    val sliceColors: List<Color> = emptyList(),
    // Why a part of the graph is not drawn, under its title, also when no series is
    val chips: List<NoteeGraphChipUiState> = emptyList(),
)

data class NoteeGraphItem(
    val label: String,
    val color: Color,
    val xUnitLabel: String,
    val yUnitLabel: String,
    val xValues: List<Double>,
    val yValues: List<Double>,
)

// A chip of a graph, in a few words, with the text of the note it names
data class NoteeGraphChipUiState(
    val text: StringResource,
    val args: List<String> = emptyList(),
)
