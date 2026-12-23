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
        // Tabler-proportioned horizontal scissors (distinct from vertical ActionbarIconPack.Cut)
        moveTo(4f, 7f)
        arcToRelative(3f, 3f, 0f, true, false, 6f, 0f)
        arcToRelative(3f, 3f, 0f, true, false, -6f, 0f)
        moveTo(4f, 17f)
        arcToRelative(3f, 3f, 0f, true, false, 6f, 0f)
        arcToRelative(3f, 3f, 0f, true, false, -6f, 0f)
        moveTo(9.15f, 9.15f)
        lineTo(20f, 18f)
        moveTo(9.15f, 14.85f)
        lineTo(20f, 6f)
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

internal val EffectZoomIcon: ImageVector by lazy {
    editorLineIcon("EffectZoom") {
        moveTo(11f, 4f)
        arcTo(7f, 7f, 0f, true, false, 11f, 18f)
        arcTo(7f, 7f, 0f, true, false, 11f, 4f)
        moveTo(16.2f, 16.2f)
        lineTo(20.5f, 20.5f)
        moveTo(11f, 8f)
        lineTo(11f, 14f)
        moveTo(8f, 11f)
        lineTo(14f, 11f)
    }
}

internal val EffectSpotlightIcon: ImageVector by lazy {
    editorLineIcon("EffectSpotlight") {
        moveTo(12f, 8f)
        arcTo(4f, 4f, 0f, true, false, 12f, 16f)
        arcTo(4f, 4f, 0f, true, false, 12f, 8f)
        moveTo(12f, 2.5f); lineTo(12f, 5f)
        moveTo(12f, 19f); lineTo(12f, 21.5f)
        moveTo(2.5f, 12f); lineTo(5f, 12f)
        moveTo(19f, 12f); lineTo(21.5f, 12f)
        moveTo(5.3f, 5.3f); lineTo(7.1f, 7.1f)
        moveTo(16.9f, 16.9f); lineTo(18.7f, 18.7f)
        moveTo(18.7f, 5.3f); lineTo(16.9f, 7.1f)
        moveTo(7.1f, 16.9f); lineTo(5.3f, 18.7f)
    }
}

internal val EffectBlurIcon: ImageVector by lazy {
    editorLineIcon("EffectBlur") {
        moveTo(12f, 3f)
        curveTo(12f, 3f, 6f, 10f, 6f, 14.5f)
        arcTo(6f, 6f, 0f, false, false, 18f, 14.5f)
        curveTo(18f, 10f, 12f, 3f, 12f, 3f)
        close()
    }
}

internal val EffectSpeedIcon: ImageVector by lazy {
    editorLineIcon("EffectSpeed") {
        moveTo(12f, 5f)
        arcTo(9f, 9f, 0f, false, false, 4.2f, 18.5f)
        moveTo(12f, 5f)
        arcTo(9f, 9f, 0f, false, true, 19.8f, 18.5f)
        moveTo(12f, 14f)
        lineTo(16.5f, 9.5f)
        moveTo(10.5f, 14f)
        arcToRelative(1.5f, 1.5f, 0f, true, false, 3f, 0f)
        arcToRelative(1.5f, 1.5f, 0f, true, false, -3f, 0f)
    }
}

internal val EffectsSparkleIcon: ImageVector by lazy {
    editorLineIcon("EffectsSparkle") {
        moveTo(12f, 3f)
        lineTo(14.2f, 9.2f)
        lineTo(20.5f, 11.5f)
        lineTo(14.2f, 13.8f)
        lineTo(12f, 20f)
        lineTo(9.8f, 13.8f)
        lineTo(3.5f, 11.5f)
        lineTo(9.8f, 9.2f)
        close()
    }
}

internal val DeleteEffectIcon: ImageVector by lazy {
    editorLineIcon("DeleteEffect") {
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
        moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
        moveTo(10f, 11f); lineTo(10f, 16.5f)
        moveTo(14f, 11f); lineTo(14f, 16.5f)
    }
}

internal val RestartPlaybackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RestartPlayback",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathBuilder = {
                moveTo(5.5f, 6f)
                lineTo(7.7f, 6f)
                lineTo(7.7f, 18f)
                lineTo(5.5f, 18f)
                close()
                moveTo(18.5f, 6.2f)
                lineTo(9.5f, 12f)
                lineTo(18.5f, 17.8f)
                close()
            },
        )
    }.build()
}
