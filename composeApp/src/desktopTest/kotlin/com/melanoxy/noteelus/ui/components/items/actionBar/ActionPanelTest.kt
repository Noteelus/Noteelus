package com.melanoxy.noteelus.ui.components.items.actionBar

import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.actionBar.ActionStateItem
import com.melanoxy.noteelus.feature.shell.actionBar.ExportMenuRow
import com.melanoxy.noteelus.feature.shell.actionBar.PanelCell
import com.melanoxy.noteelus.feature.shell.actionBar.buildPanelCells
import com.melanoxy.noteelus.ui.components.actionStateItems
import kotlin.test.Test
import kotlin.test.assertEquals

// The cells the phone drawer's rail is made of
class ActionPanelTest {

    private val sent = mutableListOf<ActionBarAction>()
    private val cells = buildPanelCells(actionStateItems { sent += it })

    private fun actionOf(item: ActionStateItem): ActionBarAction {
        sent.clear()
        item.onClick?.invoke()
        return sent.single()
    }

    private fun itemOf(cell: PanelCell) = when (cell) {
        is PanelCell.Direct -> cell.item
        is PanelCell.ExportMenu -> cell.anchorItem
        is PanelCell.Share -> cell.item
    }

    @Test
    fun fourCellsInTheOrderOfTheGrid() {
        assertEquals(
            listOf(PanelCell.Direct::class, PanelCell.Direct::class, PanelCell.ExportMenu::class, PanelCell.Share::class),
            cells.map { it::class },
        )
        assertEquals(
            listOf(
                ActionBarAction.BookmarkCurrentNote,
                ActionBarAction.ImportNote,
                ActionBarAction.DownloadCurrentNote,
                ActionBarAction.ShareCurrentNote,
            ),
            cells.map { actionOf(itemOf(it)) },
        )
    }

    @Test
    fun exporterHoldsTheFourExportActionsInTwoGroups() {
        val entries = cells.filterIsInstance<PanelCell.ExportMenu>().single().entries

        assertEquals(
            listOf(
                ActionBarAction.DownloadCurrentNote,
                ActionBarAction.DownloadCurrentFolder,
                null,
                ActionBarAction.ExportCurrentNoteAsImage,
                ActionBarAction.ExportCurrentNoteAsPdf,
            ),
            entries.map { row -> (row as? ExportMenuRow.Action)?.let { actionOf(it.item) } },
        )
    }
}
