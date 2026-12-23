package com.melanoxy.noteelus.ui.components.items.toolbar

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding

// The part of the icon's width its drawing leaves empty on the left and on the right, from 0 to 1
internal data class SideBlank(val left: Float, val right: Float)

internal fun ImageVector.sideBlank(): SideBlank {
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    fun visit(group: VectorGroup) {
        for (node in group) when (node) {
            is VectorGroup -> visit(node)
            is VectorPath -> {
                val bounds = node.pathData.toPath().getBounds()
                val halfStroke = if (node.stroke != null) node.strokeLineWidth / 2 else 0f
                left = minOf(left, bounds.left - halfStroke)
                right = maxOf(right, bounds.right + halfStroke)
            }
        }
    }
    visit(root)
    if (left > right) return SideBlank(0f, 0f)
    return SideBlank(
        left = (left / viewportWidth).coerceIn(0f, 1f),
        right = ((viewportWidth - right) / viewportWidth).coerceIn(0f, 1f),
    )
}

// A spacer's dot sits halfway between the drawings beside it, not between their boxes: a narrow
// arrow leaves more room on its side than a wide target does on the other
internal fun spacerDotShift(items: List<ToolbarItem>, index: Int, iconSize: Dp): Dp {
    val before = items.getOrNull(index - 1)?.takeUnless { it.isSpacer }?.icon ?: return 0.dp
    val after = items.getOrNull(index + 1)?.takeUnless { it.isSpacer }?.icon ?: return 0.dp
    val drawn = iconSize - SmallPadding * 2
    return drawn * ((after.sideBlank().left - before.sideBlank().right) / 2)
}
