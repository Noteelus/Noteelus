package com.melanoxy.noteelus.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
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

val RotateLeftIcon: ImageVector by lazy {
    editorLineIcon("RotateLeft") {
        moveTo(9f, 4.55f)
        arcTo(8f, 8f, 0f, true, false, 19.5f, 15.5f)
        moveTo(4.05f, 11f)
        lineTo(4.05f, 6f)
        lineTo(9.05f, 6f)
    }
}

val RotateRightIcon: ImageVector by lazy {
    editorLineIcon("RotateRight") {
        moveTo(15f, 4.55f)
        arcTo(8f, 8f, 0f, true, true, 4.5f, 15.5f)
        moveTo(19.95f, 11f)
        lineTo(19.95f, 6f)
        lineTo(14.95f, 6f)
    }
}

val FlipHorizontalIcon: ImageVector by lazy {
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

val FlipVerticalIcon: ImageVector by lazy {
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

val SplitIcon: ImageVector by lazy {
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

val MergeIcon: ImageVector by lazy {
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

val ScissorsIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Scissors",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
            pathBuilder = {
                // 1. Top handle ring + stub neck (single continuous outer contour)
                moveTo(8.09f, 7.72f)
                lineTo(9.85f, 8.65f)
                lineTo(8.85f, 10.45f)
                lineTo(6.73f, 9.80f)
                arcTo(3.36f, 3.36f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.09f, 7.72f)
                close()
                // Top ring inner hole
                moveTo(3.04f, 7.05f)
                arcToRelative(1.76f, 1.76f, 0f, isMoreThanHalf = true, isPositiveArc = false, 3.52f, 0f)
                arcToRelative(1.76f, 1.76f, 0f, isMoreThanHalf = true, isPositiveArc = false, -3.52f, 0f)
                close()

                // 2. Bottom handle ring + S-neck + pivot + upper blade (single continuous outer contour)
                moveTo(6.26f, 13.78f)
                curveTo(7.55f, 14.05f, 8.60f, 13.60f, 9.10f, 12.60f)
                curveTo(9.55f, 11.75f, 9.65f, 10.45f, 10.50f, 9.60f)
                curveTo(11.95f, 8.20f, 14.15f, 7.70f, 16.40f, 7.15f)
                curveTo(18.40f, 6.60f, 20.40f, 6.30f, 21.80f, 6.55f)
                lineTo(22.35f, 7.75f)
                curveTo(19.75f, 9.35f, 16.25f, 11.40f, 13.60f, 12.80f)
                curveTo(11.10f, 14.15f, 9.35f, 15.10f, 8.08f, 16.07f)
                arcTo(3.36f, 3.36f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.26f, 13.78f)
                close()
                // Bottom ring inner hole
                moveTo(3.04f, 16.80f)
                arcToRelative(1.76f, 1.76f, 0f, isMoreThanHalf = true, isPositiveArc = false, 3.52f, 0f)
                arcToRelative(1.76f, 1.76f, 0f, isMoreThanHalf = true, isPositiveArc = false, -3.52f, 0f)
                close()

                // 3. Pivot screw dot hole
                moveTo(11.21f, 11.18f)
                arcToRelative(0.72f, 0.72f, 0f, isMoreThanHalf = true, isPositiveArc = false, 1.44f, 0f)
                arcToRelative(0.72f, 0.72f, 0f, isMoreThanHalf = true, isPositiveArc = false, -1.44f, 0f)
                close()

                // 4. Upper blade inner cutout
                moveTo(13.55f, 10.15f)
                curveTo(14.65f, 8.95f, 16.85f, 8.35f, 18.85f, 8.18f)
                lineTo(14.35f, 10.70f)
                curveTo(13.85f, 10.90f, 13.45f, 10.50f, 13.55f, 10.15f)
                close()

                // 5. Lower blade (separate piece)
                moveTo(16.10f, 12.25f)
                lineTo(22.35f, 15.65f)
                curveTo(20.65f, 16.75f, 18.60f, 16.75f, 16.65f, 16.25f)
                curveTo(15.10f, 15.85f, 13.65f, 15.15f, 12.50f, 14.40f)
                close()

                // 6. Lower blade inner cutout
                moveTo(15.55f, 13.85f)
                lineTo(18.20f, 15.10f)
                curveTo(16.85f, 15.12f, 15.85f, 14.62f, 15.55f, 13.85f)
                close()
            },
        )
    }.build()
}

val KeepCheckIcon: ImageVector by lazy {
    editorLineIcon("KeepCheck") {
        moveTo(5f, 12f)
        lineTo(10f, 17f)
        lineTo(20f, 7f)
    }
}

val ResetIcon: ImageVector by lazy {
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

val TrimStartIcon: ImageVector by lazy {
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

val TrimEndIcon: ImageVector by lazy {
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

val EffectZoomIcon: ImageVector by lazy {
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

val EffectSpotlightIcon: ImageVector by lazy {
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

val EffectBlurIcon: ImageVector by lazy {
    editorLineIcon("EffectBlur") {
        moveTo(12f, 3f)
        curveTo(12f, 3f, 6f, 10f, 6f, 14.5f)
        arcTo(6f, 6f, 0f, false, false, 18f, 14.5f)
        curveTo(18f, 10f, 12f, 3f, 12f, 3f)
        close()
    }
}

val EffectSpeedIcon: ImageVector by lazy {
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

val EffectTextIcon: ImageVector by lazy {
    editorLineIcon("EffectText") {
        moveTo(5f, 8.5f)
        lineTo(5f, 6f)
        lineTo(19f, 6f)
        lineTo(19f, 8.5f)
        moveTo(12f, 6f)
        lineTo(12f, 19f)
        moveTo(9f, 19f)
        lineTo(15f, 19f)
    }
}

val EffectTextBgIcon: ImageVector by lazy {
    editorLineIcon("EffectTextBg") {
        moveTo(6f, 5f)
        lineTo(18f, 5f)
        arcTo(3f, 3f, 0f, false, true, 21f, 8f)
        lineTo(21f, 16f)
        arcTo(3f, 3f, 0f, false, true, 18f, 19f)
        lineTo(6f, 19f)
        arcTo(3f, 3f, 0f, false, true, 3f, 16f)
        lineTo(3f, 8f)
        arcTo(3f, 3f, 0f, false, true, 6f, 5f)
        close()
        moveTo(8.5f, 9.5f)
        lineTo(15.5f, 9.5f)
        moveTo(12f, 9.5f)
        lineTo(12f, 15f)
    }
}

val EffectsSparkleIcon: ImageVector by lazy {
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

val DeleteEffectIcon: ImageVector by lazy {
    editorLineIcon("DeleteEffect") {
        moveTo(4f, 7f); lineTo(20f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
        moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
        moveTo(10f, 11f); lineTo(10f, 16.5f)
        moveTo(14f, 11f); lineTo(14f, 16.5f)
    }
}

val RestartPlaybackIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RestartPlayback",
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
            pathBuilder = {
                moveTo(5.13f, 7.71f)
                arcTo(8.1f, 8.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.29f, 16.53f)
                moveTo(5.13f, 3.71f)
                lineTo(5.13f, 7.71f)
                lineTo(9.13f, 7.71f)
            },
        )
        path(
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 0.9f,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = {
                moveTo(10.6f, 9.0f)
                lineTo(15.6f, 12.0f)
                lineTo(10.6f, 15.0f)
                close()
            },
        )
    }.build()
}
