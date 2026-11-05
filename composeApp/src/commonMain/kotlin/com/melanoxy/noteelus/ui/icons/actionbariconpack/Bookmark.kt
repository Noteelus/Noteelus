package com.melanoxy.noteelus.ui.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Round
import androidx.compose.ui.graphics.StrokeJoin.Companion.Round as RoundJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack

// A thin ribbon, drawn in lines like the other icons: the favourite button while the note is not one
public val ActionbarIconPack.Bookmark: ImageVector
    get() {
        _bookmark?.let { return it }
        return Builder(name = "Bookmark", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                moveTo(7f, 3f)
                horizontalLineTo(17f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                verticalLineTo(21f)
                lineTo(12f, 17f)
                lineTo(6f, 21f)
                verticalLineTo(4f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                close()
            }
        }.build().also { _bookmark = it }
    }

private var _bookmark: ImageVector? = null
