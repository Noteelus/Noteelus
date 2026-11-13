package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu

// A right click, or a long press, where the pane shows no block opens the list of « Insérer », the
// one the + of that gap opens, and what is chosen is written there: in the gap under a block, under
// that block; under the last block of the note, after it; on a note with no block, as its first.
// These menus are the pane's own menus, one open at a time with the blocks' menus

// The key of the menu of the gap under the block with this key
internal fun paneGapMenuKey(underKey: String) = "$PANE_GAP_MENU$underKey"

// The key of the menu under the last block, or on a note with no block
internal const val PANE_END_MENU_KEY = "\u0000end"

private const val PANE_GAP_MENU = "\u0000gap "

// The block a gap's menu writes under, or null for the menu under the last block
private fun underKeyOf(menuKey: String): String? = menuKey.takeIf { it.startsWith(PANE_GAP_MENU) }?.removePrefix(PANE_GAP_MENU)

// What the last open menu of a gap showed: it fades out where it was
private class LastGapMenu(var value: OpenItemMenu? = null)

// The menu of every gap, drawn once beside the pane's list and in its coordinates. Only this reads
// which menu is open, so that a menu opening composes no block again. lastKey is the last block of
// the note's own list, null when the note has none; Texte under it opens the line a click there
// opens, which onText does
@Composable
internal fun PaneGapMenu(blocks: PaneBlocks, menus: ItemMenuState, lastKey: String?, onText: () -> Unit) {
    val open by remember(menus) {
        derivedStateOf { menus.openMenu?.takeIf { it.key == PANE_END_MENU_KEY || it.key.startsWith(PANE_GAP_MENU) } }
    }
    val last = remember { LastGapMenu() }
    open?.let { last.value = it }
    val shown = open ?: last.value
    val latestLastKey by rememberUpdatedState(lastKey)
    val latestOnText by rememberUpdatedState(onText)
    val labels = blocks.insertLabels
    val entries = remember(shown?.key, labels) {
        val menuKey = shown?.key
        if (labels == null || menuKey == null) emptyList() else {
            val under = underKeyOf(menuKey)
            paneInsertMenuEntries(labels) { kind ->
                when {
                    under != null -> blocks.onInsert(under, kind)
                    kind == PaneInsertKind.Text -> latestOnText()
                    else -> blocks.onInsert(latestLastKey, kind)
                }
            }
        }
    }
    NoteeMenu(
        expanded = open != null,
        onDismissRequest = { menus.close() },
        entries = entries,
        at = shown?.offset ?: Offset.Zero,
    )
}

// Whether the menu of the gap under the block with this key is open, or the one under the last
// block for that block: the faint line shows where it writes, as for the +. Read where it is drawn
internal fun PaneBlocks.isGapMenuOpenUnder(key: String): Boolean {
    val menu = menus?.openMenu?.key ?: return false
    return menu == paneGapMenuKey(key) || menu == PANE_END_MENU_KEY && key == lastBlockKey
}
