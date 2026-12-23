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

public val ActionbarIconPack.EyeOff: ImageVector
    get() {
        _eyeOff?.let { return it }
        return Builder(
            name = "EyeOff",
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
                moveTo(10.585f, 10.587f)
                arcTo(2.0f, 2.0f, 0.0f, false, false, 13.414f, 13.416f)
                moveTo(16.681f, 16.673f)
                arcTo(8.717f, 8.717f, 0.0f, false, true, 12.0f, 18.0f)
                curveTo(8.4f, 18.0f, 5.4f, 16.0f, 3.0f, 12.0f)
                curveTo(4.272f, 9.88f, 5.712f, 8.322f, 7.32f, 7.325f)
                moveTo(10.188f, 6.18f)
                arcTo(8.84f, 8.84f, 0.0f, false, true, 12.0f, 6.0f)
                curveTo(15.6f, 6.0f, 18.6f, 8.0f, 21.0f, 12.0f)
                curveTo(20.334f, 13.11f, 19.621f, 14.072f, 18.862f, 14.888f)
                moveTo(3.0f, 3.0f)
                lineTo(21.0f, 21.0f)
            }
        }.build().also { _eyeOff = it }
    }

private var _eyeOff: ImageVector? = null
