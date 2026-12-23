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

// The pin with its head filled: the Mac window is kept above the others
public val ActionbarIconPack.PinFilled: ImageVector
    get() {
        _pinFilled?.let { return it }
        return Builder(name = "PinFilled", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0xFF000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                moveTo(15f, 4.5f)
                lineTo(11f, 8.5f)
                lineTo(7f, 10f)
                lineTo(5.5f, 11.5f)
                lineTo(12.5f, 18.5f)
                lineTo(14f, 17f)
                lineTo(15.5f, 13f)
                lineTo(19.5f, 9f)
                close()
            }
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                moveTo(9f, 15f)
                lineTo(4.5f, 19.5f)
                moveTo(14.5f, 4f)
                lineTo(20f, 9.5f)
            }
        }.build().also { _pinFilled = it }
    }

private var _pinFilled: ImageVector? = null
