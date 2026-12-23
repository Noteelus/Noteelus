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

public val ActionbarIconPack.Eye: ImageVector
    get() {
        _eye?.let { return it }
        return Builder(
            name = "Eye",
            defaultWidth = 24.0.dp,
            defaultHeight = 24.0.dp,
            viewportWidth = 24.0f,
            viewportHeight = 24.0f,
        ).apply {
            path(
                fill = SolidColor(Color(0x00000000)),
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = 2.0f,
                strokeLineCap = Round,
                strokeLineJoin = RoundJoin,
            ) {
                moveTo(10.0f, 12.0f)
                arcTo(2.0f, 2.0f, 0.0f, true, false, 14.0f, 12.0f)
                arcTo(2.0f, 2.0f, 0.0f, true, false, 10.0f, 12.0f)
                moveTo(21.0f, 12.0f)
                curveTo(18.6f, 16.0f, 15.6f, 18.0f, 12.0f, 18.0f)
                curveTo(8.4f, 18.0f, 5.4f, 16.0f, 3.0f, 12.0f)
                curveTo(5.4f, 8.0f, 8.4f, 6.0f, 12.0f, 6.0f)
                curveTo(15.6f, 6.0f, 18.6f, 8.0f, 21.0f, 12.0f)
                close()
            }
        }.build().also { _eye = it }
    }

private var _eye: ImageVector? = null
