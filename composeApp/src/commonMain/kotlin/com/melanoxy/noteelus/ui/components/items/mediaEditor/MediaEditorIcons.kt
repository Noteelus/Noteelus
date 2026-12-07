package com.melanoxy.noteelus.ui.components.items.mediaEditor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun editorLineIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

internal val RotateLeftIcon: ImageVector by lazy {
    editorLineIcon("RotateLeft") {
        moveTo(9f, 4.55f)
        arcTo(8f, 8f, 0f, true, false, 19.5f, 15.5f)
        moveTo(4.05f, 11f)
        lineTo(4.05f, 6f)
        lineTo(9.05f, 6f)
    }
}

internal val RotateRightIcon: ImageVector by lazy {
    editorLineIcon("RotateRight") {
        moveTo(15f, 4.55f)
        arcTo(8f, 8f, 0f, true, true, 4.5f, 15.5f)
        moveTo(19.95f, 11f)
        lineTo(19.95f, 6f)
        lineTo(14.95f, 6f)
    }
}

internal val FlipHorizontalIcon: ImageVector by lazy {
    editorLineIcon("FlipHorizontal") {
        moveTo(12f, 3f)
        lineTo(12f, 21f)
        moveTo(16f, 7f)
        lineTo(16f, 17f)
        lineTo(21f, 17f)
        close()
        moveTo(8f, 7f)
        lineTo(8f, 17f)
        lineTo(3f, 17f)
        close()
    }
}

internal val FlipVerticalIcon: ImageVector by lazy {
    editorLineIcon("FlipVertical") {
        moveTo(3f, 12f)
        lineTo(21f, 12f)
        moveTo(7f, 16f)
        lineTo(17f, 16f)
        lineTo(17f, 21f)
        close()
        moveTo(7f, 8f)
        lineTo(17f, 8f)
        lineTo(17f, 3f)
        close()
    }
}

internal val SplitIcon: ImageVector by lazy {
    editorLineIcon("Split") {
        moveTo(12f, 3f)
        lineTo(12f, 21f)
        moveTo(8f, 8f)
        lineTo(4f, 12f)
        lineTo(8f, 16f)
        moveTo(16f, 8f)
        lineTo(20f, 12f)
        lineTo(16f, 16f)
    }
}

internal val MergeIcon: ImageVector by lazy {
    editorLineIcon("Merge") {
        moveTo(4f, 12f)
        lineTo(9f, 12f)
        moveTo(6f, 9f)
        lineTo(9f, 12f)
        lineTo(6f, 15f)
        moveTo(20f, 12f)
        lineTo(15f, 12f)
        moveTo(18f, 9f)
        lineTo(15f, 12f)
        lineTo(18f, 15f)
        moveTo(12f, 4f)
        lineTo(12f, 20f)
    }
}

internal val ScissorsIcon: ImageVector by lazy {
    editorLineIcon("Scissors") {
        moveTo(6f, 7f)
        moveToRelative(-3f, 0f)
        arcTo(3f, 3f, 0f, true, false, 6f, 7f + 0.01f)
        moveTo(6f, 17f)
        moveToRelative(-3f, 0f)
        arcTo(3f, 3f, 0f, true, false, 6f, 17f + 0.01f)
        moveTo(8.6f, 8.6f)
        lineTo(19f, 19f)
        moveTo(8.6f, 15.4f)
        lineTo(19f, 5f)
    }
}

internal val KeepCheckIcon: ImageVector by lazy {
    editorLineIcon("KeepCheck") {
        moveTo(5f, 12f)
        lineTo(10f, 17f)
        lineTo(20f, 7f)
    }
}

internal val ResetIcon: ImageVector by lazy {
    editorLineIcon("Reset") {
        moveTo(20f, 11f)
        arcTo(8.1f, 8.1f, 0f, false, false, 4.5f, 9f)
        moveTo(4f, 5f)
        lineTo(4f, 9f)
        lineTo(8f, 9f)
        moveTo(4f, 13f)
        arcTo(8.1f, 8.1f, 0f, false, false, 19.5f, 15f)
        moveTo(20f, 19f)
        lineTo(20f, 15f)
        lineTo(16f, 15f)
    }
}

internal val TrimStartIcon: ImageVector by lazy {
    editorLineIcon("TrimStart") {
        moveTo(6f, 4f)
        lineTo(6f, 20f)
        moveTo(10f, 12f)
        lineTo(19f, 12f)
        moveTo(14f, 8f)
        lineTo(10f, 12f)
        lineTo(14f, 16f)
    }
}

internal val TrimEndIcon: ImageVector by lazy {
    editorLineIcon("TrimEnd") {
        moveTo(18f, 4f)
        lineTo(18f, 20f)
        moveTo(5f, 12f)
        lineTo(14f, 12f)
        moveTo(10f, 8f)
        lineTo(14f, 12f)
        lineTo(10f, 16f)
    }
}
