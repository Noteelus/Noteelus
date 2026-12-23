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

// A padlock, drawn in lines like the pin beside it: locks the app
public val ActionbarIconPack.Lock: ImageVector
    get() {
        _lock?.let { return it }
        return Builder(name = "Lock", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin = RoundJoin) {
                // The body, with rounded corners
                moveTo(7f, 11f)
                lineTo(17f, 11f)
                arcTo(2f, 2f, 0f, false, true, 19f, 13f)
                lineTo(19f, 19f)
                arcTo(2f, 2f, 0f, false, true, 17f, 21f)
                lineTo(7f, 21f)
                arcTo(2f, 2f, 0f, false, true, 5f, 19f)
                lineTo(5f, 13f)
                arcTo(2f, 2f, 0f, false, true, 7f, 11f)
                close()
                // The shackle
                moveTo(8f, 11f)
                lineTo(8f, 7f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7f)
                lineTo(16f, 11f)
                // The keyhole
                moveTo(12f, 15f)
                lineTo(12f, 17f)
            }
        }.build().also { _lock = it }
    }

private var _lock: ImageVector? = null
