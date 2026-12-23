package com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Round
import androidx.compose.ui.graphics.StrokeJoin.Companion.Round as RoundJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack

// The same ribbon filled: a favourite note, in the tree and on the pressed favourite button
public val ActionbarIconPack.BookmarkFilled: ImageVector
    get() {
        _bookmarkFilled?.let { return it }
        return Builder(name = "BookmarkFilled", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0xFF000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                // As wide and tall as the note icons beside it, 14 by 18
                moveTo(6f, 3f)
                horizontalLineTo(18f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                verticalLineTo(21f)
                lineTo(12f, 16.5f)
                lineTo(5f, 21f)
                verticalLineTo(4f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                close()
            }
        }.build().also { _bookmarkFilled = it }
    }

private var _bookmarkFilled: ImageVector? = null
