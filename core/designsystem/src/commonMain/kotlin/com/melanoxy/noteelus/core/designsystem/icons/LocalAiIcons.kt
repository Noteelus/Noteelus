package com.melanoxy.noteelus.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun localAiLineIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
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
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

val LocalAiSparklesIcon: ImageVector by lazy {
    localAiLineIcon("LocalAiSparkles") {
        // Primary four-point sparkle
        moveTo(11f, 3f)
        lineTo(12.8f, 8.2f)
        lineTo(18f, 10f)
        lineTo(12.8f, 11.8f)
        lineTo(11f, 17f)
        lineTo(9.2f, 11.8f)
        lineTo(4f, 10f)
        lineTo(9.2f, 8.2f)
        close()
        // Secondary mini sparkle
        moveTo(18.5f, 14f)
        lineTo(19.3f, 16.2f)
        lineTo(21.5f, 17f)
        lineTo(19.3f, 17.8f)
        lineTo(18.5f, 20f)
        lineTo(17.7f, 17.8f)
        lineTo(15.5f, 17f)
        lineTo(17.7f, 16.2f)
        close()
    }
}

val LocalTranslateIcon: ImageVector by lazy {
    localAiLineIcon("LocalTranslate") {
        // Left script glyph (文-inspired)
        moveTo(3.5f, 6.5f)
        lineTo(11.5f, 6.5f)
        moveTo(7.5f, 4f)
        lineTo(7.5f, 6.5f)
        moveTo(9.8f, 6.5f)
        curveTo(9.2f, 10.2f, 7.2f, 13.2f, 4f, 15f)
        moveTo(5.6f, 9.8f)
        curveTo(6.8f, 11.7f, 8.4f, 13.4f, 10.6f, 14.6f)
        // Right Latin 'A'
        moveTo(13.2f, 19.5f)
        lineTo(16.6f, 10.5f)
        lineTo(20f, 19.5f)
        moveTo(14.4f, 16.8f)
        lineTo(18.8f, 16.8f)
    }
}

val MagicEraserIcon: ImageVector by lazy {
    localAiLineIcon("MagicEraser") {
        // Angled eraser body
        moveTo(19f, 20f)
        lineTo(8.5f, 20f)
        moveTo(5.3f, 16.7f)
        lineTo(14.2f, 7.8f)
        arcTo(2f, 2f, 0f, false, true, 17f, 7.8f)
        lineTo(19.7f, 10.5f)
        arcTo(2f, 2f, 0f, false, true, 19.7f, 13.3f)
        lineTo(13f, 20f)
        lineTo(8.6f, 20f)
        lineTo(5.3f, 16.7f)
        close()
        moveTo(10.5f, 11.5f)
        lineTo(15.5f, 16.5f)
        // Magic sparkle above eraser
        moveTo(6.5f, 3.5f)
        lineTo(7.3f, 5.5f)
        lineTo(9.3f, 6.3f)
        lineTo(7.3f, 7.1f)
        lineTo(6.5f, 9.1f)
        lineTo(5.7f, 7.1f)
        lineTo(3.7f, 6.3f)
        lineTo(5.7f, 5.5f)
        close()
    }
}

val SwapLanguagesIcon: ImageVector by lazy {
    localAiLineIcon("SwapLanguages") {
        moveTo(4f, 8.5f)
        lineTo(20f, 8.5f)
        moveTo(16.5f, 5f)
        lineTo(20f, 8.5f)
        lineTo(16.5f, 12f)
        moveTo(20f, 15.5f)
        lineTo(4f, 15.5f)
        moveTo(7.5f, 12f)
        lineTo(4f, 15.5f)
        lineTo(7.5f, 19f)
    }
}
