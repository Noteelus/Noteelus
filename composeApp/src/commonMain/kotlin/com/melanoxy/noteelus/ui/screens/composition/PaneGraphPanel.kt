package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.GraphCardRadius
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraph
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphPanel
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBorderSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_settings
import org.jetbrains.compose.resources.stringResource

// Which graph of the pane has its settings panel open: one at a time, by the item's key
internal class PaneGraphPanels {
    var openKey by mutableStateOf<String?>(null)
}

internal val LocalPaneGraphPanels = staticCompositionLocalOf<PaneGraphPanels?> { null }

// The entries a graph adds to its item's menu: « Réglages du graphique » opens its panel
@Composable
internal fun paneGraphMenuEntries(item: CompositionItem): List<NoteeMenuEntry> {
    val panels = LocalPaneGraphPanels.current
    if (item !is CompositionItem.Graph || item.uiState.settings == null || panels == null) return emptyList()
    return listOf(
        NoteeMenuEntry.Action(
            label = stringResource(Res.string.composition_graph_settings),
            icon = ToolbarIconPack.ChartDots,
            onClick = { panels.openKey = item.key },
        )
    )
}

// A graph of the pane. A click opens its settings panel; it shows that it takes one with a faint
// ground under the pointer, and the ring of a cell with the focus while its panel is open. Outside
// the pane, as in an export, or in a note it cannot write into, it is only the graph
@Composable
internal fun PaneGraph(item: CompositionItem.Graph, onEditInEditor: ((String) -> Unit)?) {
    val panels = LocalPaneGraphPanels.current
    val settings = item.uiState.settings
    if (panels == null || settings == null) {
        NoteeGraph(noteeGraphUiState = item.uiState)
        return
    }
    val paneSelection = LocalPaneSelection.current
    val blocks = LocalPaneBlocks.current
    val isOpen = panels.openKey == item.key
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val groundState = animateColorAsState(
        if (isHovered || isOpen) Notee.colors.insetBgSoft else Color.Transparent,
    )
    val ringState = animateColorAsState(
        if (isOpen) Notee.colors.focus else Color.Transparent,
    )

    Box(
        Modifier
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .suppressPaneBlockClick(paneSelection)
            // A long press opens the item's menu, and not the panel as well
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClick = {},
                onClick = {
                    paneSelection?.clear()
                    panels.openKey = item.key
                },
            )
    ) {
        // Soft borderless hover/open ground behind the graph without recomposing NoteeGraph
        Spacer(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val ground = groundState.value
                    if (ground.alpha > 0f) {
                        val outset = 4.dp.toPx()
                        drawRoundRect(
                            color = ground,
                            topLeft = Offset(0f, -outset),
                            size = Size(size.width, size.height + 2f * outset),
                            cornerRadius = CornerRadius(GraphCardRadius.toPx()),
                        )
                    }
                }
        )
        NoteeGraph(noteeGraphUiState = item.uiState)
        // Focus ring drawn only while the settings panel is open
        Spacer(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val ring = ringState.value
                    if (ring.alpha > 0f) {
                        val outset = 4.dp.toPx()
                        val radius = CornerRadius(GraphCardRadius.toPx())
                        val stroke = DefaultBorderSize.toPx()
                        val top = -outset + stroke / 2f
                        val h = (size.height + 2f * outset - stroke).coerceAtLeast(0f)
                        drawRoundRect(
                            color = ring,
                            topLeft = Offset(stroke / 2f, top),
                            size = Size((size.width - stroke).coerceAtLeast(0f), h),
                            cornerRadius = CornerRadius((radius.x - stroke / 2f).coerceAtLeast(0f)),
                            style = Stroke(stroke),
                        )
                    }
                }
        )
        NoteeGraphPanel(
            isOpen = isOpen,
            settings = settings,
            onEditData = {
                panels.openKey = null
                onEditInEditor?.invoke(item.key)
            },
            onDelete = blocks?.let { b ->
                {
                    panels.openKey = null
                    b.onDelete(item.key)
                }
            },
            onClose = { if (panels.openKey == item.key) panels.openKey = null },
        )
    }
}
