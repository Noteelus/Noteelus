package com.melanoxy.noteelus.ui.components.items.actionBar

import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots

internal sealed interface PanelCell {
    data class Direct(val item: ActionStateItem) : PanelCell
    data class ExportMenu(val anchorItem: ActionStateItem, val entries: List<ExportMenuRow>) : PanelCell
    data class Share(val item: ActionStateItem) : PanelCell
}

internal sealed interface ExportMenuRow {
    data class Action(val item: ActionStateItem) : ExportMenuRow
    data object Divider : ExportMenuRow
}

internal fun buildPanelCells(actionStateItems: List<ActionStateItem>): List<PanelCell> {
    val exportEntries = buildList {
        var seenExport = false
        var pendingDivider = false
        actionStateItems.forEach { item ->
            if (item.imageVector == ActionbarIconPack.Dots) {
                if (seenExport) pendingDivider = true
            } else if (!item.isAPlace && item.panelSlot == ActionPanelSlot.ExportMenu) {
                if (pendingDivider && isNotEmpty()) add(ExportMenuRow.Divider)
                pendingDivider = false
                seenExport = true
                add(ExportMenuRow.Action(item))
            } else if (!item.isAPlace) {
                pendingDivider = false
            }
        }
    }

    var exportCellInserted = false
    return buildList {
        actionStateItems.forEach { item ->
            // « Fichiers », a place of the app, is no cell: it is an icon of the drawer's header
            // (FilesEntry.kt). Items marked InExplorerToolbar live in the explorer strip below.
            if (item.imageVector == ActionbarIconPack.Dots ||
                item.isAPlace ||
                item.panelSlot == ActionPanelSlot.InExplorerToolbar
            ) {
                return@forEach
            }
            when (item.panelSlot) {
                ActionPanelSlot.Direct -> add(PanelCell.Direct(item))
                ActionPanelSlot.ExportMenu -> {
                    if (!exportCellInserted) {
                        exportCellInserted = true
                        add(PanelCell.ExportMenu(anchorItem = item, entries = exportEntries))
                    }
                }
                ActionPanelSlot.Share -> add(PanelCell.Share(item))
                ActionPanelSlot.InExplorerToolbar -> Unit
            }
        }
    }
}
