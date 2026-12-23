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

// A warning triangle with its bar and dot, drawn in lines like the pin it sits beside
public val ActionbarIconPack.AlertTriangle: ImageVector
    get() {
        _alertTriangle?.let { return it }
        return Builder(name = "AlertTriangle", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                moveTo(12f, 4f)
                lineTo(21.5f, 19.5f)
                lineTo(2.5f, 19.5f)
                close()
                moveTo(12f, 10f)
                lineTo(12f, 14f)
                moveTo(12f, 16.6f)
                lineTo(12f, 16.7f)
            }
        }.build().also { _alertTriangle = it }
    }

private var _alertTriangle: ImageVector? = null
