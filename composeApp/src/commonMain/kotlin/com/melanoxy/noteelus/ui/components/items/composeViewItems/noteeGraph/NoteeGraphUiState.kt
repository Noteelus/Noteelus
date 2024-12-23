package com.melanoxy.noteelus.ui.components.items.composeViewItems.noteeGraph

import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.utils.generateDistinctMaterialColors
import com.melanoxy.noteelus.utils.generateDistinctNoteeColors

data class NoteeGraphUiState(
    val title: String,
    val graphType: String, // todo later to enum GraphType
    val graphItems: List<NoteeGraphItem>,
)

data class NoteeGraphItem(
    val label: String,
    val color: Color,
    val xUnitLabel: String,
    val yUnitLabel: String,
    val xValues: List<Float>,
    val yValues: List<Float>,
)

fun String.toNoteeGraphItems(): List<NoteeGraphItem> {
    // Remove @graph-xy{} wrapper and split by semicolon
    val content = this.removePrefix("@graph-xy{").removeSuffix("}")
    val parts = content.split(";")

    // First part is the title, we can skip it
    val graphDataParts = parts.drop(1)
    val colors = generateDistinctNoteeColors(graphDataParts.size)

    return graphDataParts.mapNotNull { graphData ->
        try {
            // Split label and data part
            val (label, dataPart) = graphData.split(" = ", limit = 2)

            // Split x and y data parts
            val (xPart, yPart) = dataPart.split(" & ")

            // Extract x label and values
            val xMatch = "\"(.*?)\"=\\[(.*?)]".toRegex().find(xPart)
            val xUnitLabel = xMatch?.groupValues?.get(1)?.takeIf { it.isNotEmpty() } ?: ""
            val xValues = xMatch?.groupValues?.get(2)
                ?.split(",")
                ?.map { it.trim().toFloat() } ?: emptyList()

            // Extract y label and values
            val yMatch = "\"(.*?)\"=\\[(.*?)]".toRegex().find(yPart)
            val yUnitLabel = yMatch?.groupValues?.get(1)?.takeIf { it.isNotEmpty() } ?: ""
            val yValues = yMatch?.groupValues?.get(2)
                ?.split(",")
                ?.map { it.trim().toFloat() } ?: emptyList()

            NoteeGraphItem(
                label = label.trim().removeSurrounding("\""),
                color = colors[graphDataParts.indexOf(graphData)],
                xUnitLabel = xUnitLabel,
                yUnitLabel = yUnitLabel,
                xValues = xValues,
                yValues = yValues
            )
        } catch (e: Exception) {
            null
        }
    }
}