package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_COLORS
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_HEIGHT
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.BlossomPinkColor
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.OceanTealColor
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.common.generateDistinctMaterialColors
import org.jetbrains.compose.resources.StringResource

@Immutable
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
    // How high its drawing is, in dp, as its fence's {height=…} says
    val height: Int = NOTEE_GRAPH_HEIGHT,
    // What its settings panel shows and writes. null where the graph cannot be changed, as in a note
    // of a newer version of Notee, or in an export
    val settings: NoteeGraphSettingsUiState? = null,
)

// The settings panel of a graph: what its fence says now, and the writes of each control. Each one
// rewrites only its own part of the fence line
@Immutable
data class NoteeGraphSettingsUiState(
    val kind: String, // line, bar or pie
    val title: String,
    val height: Int,
    // Each series by its rank, or each slice of a pie: its name, empty when it has none, and the
    // name of its colour in NOTEE_GRAPH_COLORS, null when it has another
    val series: List<NoteeGraphSeriesColor>,
    val onKind: (String) -> Unit,
    val onTitle: (String) -> Unit,
    // A drag of the slider writes with one burst, so that it is one step of Annuler
    val onHeight: (height: Int, burst: Any) -> Unit,
    val onColor: (rank: Int, color: String) -> Unit,
)

@Immutable
data class NoteeGraphSeriesColor(val label: String, val color: String?)

@Immutable
data class NoteeGraphItem(
    val label: String,
    val color: Color,
    val xUnitLabel: String,
    val yUnitLabel: String,
    val xValues: List<Double>,
    val yValues: List<Double>,
)

// A chip of a graph, in a few words, with the text of the note it names
@Immutable
data class NoteeGraphChipUiState(
    val text: StringResource,
    val args: List<String> = emptyList(),
)

// The colour a name of NOTEE_GRAPH_COLORS draws. They are the colours of the series and of the
// accents, the same in both themes, since a graph is drawn on the pane's card in either
fun noteeGraphColorOf(name: String): Color? = when (name) {
    "orange" -> CoralOrangeColor
    "blue" -> ElectricBlueColor
    "gold" -> AmberGoldColor
    "green" -> ForestGreenColor
    "violet" -> accentColorOf(AccentColor.Violet)
    "pink" -> BlossomPinkColor
    "teal" -> OceanTealColor
    "red" -> PhoenixRedColor
    else -> parseHexColor(name)
}

// The colours of so many series when their fence names none: those of NOTEE_GRAPH_COLORS in order,
// the first four as graphs always had them, then colours made to stand apart
fun noteeGraphDefaultColors(count: Int): List<Color> =
    NOTEE_GRAPH_COLORS.take(count).mapNotNull(::noteeGraphColorOf) +
        generateDistinctMaterialColors(maxOf(0, count - NOTEE_GRAPH_COLORS.size))
