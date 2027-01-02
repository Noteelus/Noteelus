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

val LocalTranslateSelectionIcon: ImageVector by lazy {
    localAiLineIcon("LocalTranslateSelection") {
        // Left selection bracket framing 2 crisp text lines
        moveTo(6.2f, 5f)
        lineTo(4.5f, 5f)
        arcTo(1.5f, 1.5f, 0f, false, false, 3f, 6.5f)
        lineTo(3f, 17.5f)
        arcTo(1.5f, 1.5f, 0f, false, false, 4.5f, 19f)
        lineTo(6.2f, 19f)
        moveTo(6.8f, 9.2f)
        lineTo(10.8f, 9.2f)
        moveTo(6.8f, 14.5f)
        lineTo(9.8f, 14.5f)
        // Right Latin 'A' with breathing room
        moveTo(13.6f, 19f)
        lineTo(17.1f, 8.5f)
        lineTo(20.6f, 19f)
        moveTo(14.8f, 15.8f)
        lineTo(19.4f, 15.8f)
    }
}

val LocalTranslateNoteIcon: ImageVector by lazy {
    localAiLineIcon("LocalTranslateNote") {
        // Document outline with folded top-right corner
        moveTo(14f, 3f)
        lineTo(7f, 3f)
        arcTo(2f, 2f, 0f, false, false, 5f, 5f)
        lineTo(5f, 19f)
        arcTo(2f, 2f, 0f, false, false, 7f, 21f)
        lineTo(17f, 21f)
        arcTo(2f, 2f, 0f, false, false, 19f, 19f)
        lineTo(19f, 8f)
        close()
        moveTo(14f, 3f)
        lineTo(14f, 8f)
        lineTo(19f, 8f)
        // Crisp 'A' inside page + baseline
        moveTo(9.4f, 17.5f)
        lineTo(12f, 11f)
        lineTo(14.6f, 17.5f)
        moveTo(10.3f, 15.5f)
        lineTo(13.7f, 15.5f)
    }
}

val LocalSpellCheckIcon: ImageVector by lazy {
    localAiLineIcon("LocalSpellCheck") {
        // Uppercase 'A' clearly separated from checkmark
        moveTo(3f, 15f)
        lineTo(6.8f, 4.5f)
        lineTo(10.6f, 15f)
        moveTo(4.4f, 11.6f)
        lineTo(9.2f, 11.6f)
        // Crisp checkmark in lower-right
        moveTo(12.6f, 16.2f)
        lineTo(15.3f, 19f)
        lineTo(21f, 12.6f)
    }
}

val LocalRewriteConciseIcon: ImageVector by lazy {
    localAiLineIcon("LocalRewriteConcise") {
        // Top chevron pointing down (compress)
        moveTo(8.5f, 3.5f)
        lineTo(12f, 7f)
        lineTo(15.5f, 3.5f)
        // Two concise centered text lines
        moveTo(4.5f, 10.5f)
        lineTo(19.5f, 10.5f)
        moveTo(7.5f, 13.8f)
        lineTo(16.5f, 13.8f)
        // Bottom chevron pointing up (compress)
        moveTo(8.5f, 20.5f)
        lineTo(12f, 17f)
        lineTo(15.5f, 20.5f)
    }
}

val LocalRewriteClearIcon: ImageVector by lazy {
    localAiLineIcon("LocalRewriteClear") {
        // Classic lightbulb with crisp rays
        moveTo(9.2f, 17.5f)
        lineTo(14.8f, 17.5f)
        moveTo(10.2f, 20.5f)
        lineTo(13.8f, 20.5f)
        moveTo(9.7f, 17.5f)
        curveTo(9.7f, 15.4f, 7f, 14f, 7f, 10.6f)
        arcTo(5f, 5f, 0f, true, true, 17f, 10.6f)
        curveTo(17f, 14f, 14.3f, 15.4f, 14.3f, 17.5f)
        // Clean light rays
        moveTo(12f, 1.8f)
        lineTo(12f, 3.2f)
        moveTo(2.4f, 10.5f)
        lineTo(3.9f, 10.5f)
        moveTo(20.1f, 10.5f)
        lineTo(21.6f, 10.5f)
        moveTo(5.2f, 4.1f)
        lineTo(6.2f, 5.1f)
        moveTo(18.8f, 4.1f)
        lineTo(17.8f, 5.1f)
    }
}

val LocalRewriteFormalIcon: ImageVector by lazy {
    localAiLineIcon("LocalRewriteFormal") {
        // Wider symmetrical necktie: crisp knot + classic blade
        moveTo(9.3f, 3.5f)
        lineTo(14.7f, 3.5f)
        lineTo(13.4f, 7.6f)
        lineTo(10.6f, 7.6f)
        close()
        moveTo(10.6f, 7.6f)
        lineTo(7.8f, 16.8f)
        lineTo(12f, 21f)
        lineTo(16.2f, 16.8f)
        lineTo(13.4f, 7.6f)
    }
}

val LocalCleanOcrIcon: ImageVector by lazy {
    localAiLineIcon("LocalCleanOcr") {
        // Angled broom handle
        moveTo(19f, 3.6f)
        lineTo(12.2f, 10.4f)
        // Collar band
        moveTo(9.2f, 7.4f)
        lineTo(15.2f, 13.4f)
        // Flared bristles sweeping bottom-left
        moveTo(9.2f, 7.4f)
        lineTo(3.6f, 14.6f)
        lineTo(8.4f, 19.6f)
        lineTo(15.2f, 13.4f)
        moveTo(7.8f, 14.2f)
        lineTo(5.8f, 16.9f)
    }
}

val LocalSummarizeIcon: ImageVector by lazy {
    localAiLineIcon("LocalSummarize") {
        // Left vertical summary bar
        moveTo(4f, 5f)
        lineTo(4f, 19f)
        // Three stacked key-point lines (long / medium / short)
        moveTo(8f, 7f)
        lineTo(20f, 7f)
        moveTo(8f, 12f)
        lineTo(17f, 12f)
        moveTo(8f, 17f)
        lineTo(13f, 17f)
    }
}

val LocalMeetingNotesIcon: ImageVector by lazy {
    localAiLineIcon("LocalMeetingNotes") {
        // Top clip
        moveTo(9.5f, 3f)
        lineTo(14.5f, 3f)
        arcTo(1f, 1f, 0f, false, true, 15.5f, 4f)
        lineTo(15.5f, 6f)
        arcTo(1f, 1f, 0f, false, true, 14.5f, 7f)
        lineTo(9.5f, 7f)
        arcTo(1f, 1f, 0f, false, true, 8.5f, 6f)
        lineTo(8.5f, 4f)
        arcTo(1f, 1f, 0f, false, true, 9.5f, 3f)
        close()
        // Clipboard body
        moveTo(8.5f, 5f)
        lineTo(7f, 5f)
        arcTo(2f, 2f, 0f, false, false, 5f, 7f)
        lineTo(5f, 19f)
        arcTo(2f, 2f, 0f, false, false, 7f, 21f)
        lineTo(17f, 21f)
        arcTo(2f, 2f, 0f, false, false, 19f, 19f)
        lineTo(19f, 7f)
        arcTo(2f, 2f, 0f, false, false, 17f, 5f)
        lineTo(15.5f, 5f)
        // Structured heading + 2 indented lines
        moveTo(8.5f, 11f)
        lineTo(15.5f, 11f)
        moveTo(10.5f, 14.3f)
        lineTo(15.5f, 14.3f)
        moveTo(10.5f, 17.5f)
        lineTo(14f, 17.5f)
    }
}

val LocalExtractTasksIcon: ImageVector by lazy {
    localAiLineIcon("LocalExtractTasks") {
        // Calendar frame
        moveTo(6f, 5f)
        lineTo(18f, 5f)
        arcTo(2f, 2f, 0f, false, true, 20f, 7f)
        lineTo(20f, 19f)
        arcTo(2f, 2f, 0f, false, true, 18f, 21f)
        lineTo(6f, 21f)
        arcTo(2f, 2f, 0f, false, true, 4f, 19f)
        lineTo(4f, 7f)
        arcTo(2f, 2f, 0f, false, true, 6f, 5f)
        close()
        // Top hooks + header rule
        moveTo(8.5f, 3f)
        lineTo(8.5f, 6.2f)
        moveTo(15.5f, 3f)
        lineTo(15.5f, 6.2f)
        moveTo(4f, 9.5f)
        lineTo(20f, 9.5f)
        // Centered checkmark inside calendar
        moveTo(8.8f, 15.2f)
        lineTo(11.1f, 17.5f)
        lineTo(15.6f, 12.8f)
    }
}

val LocalAutoOrganizeIcon: ImageVector by lazy {
    localAiLineIcon("LocalAutoOrganize") {
        // Diagonal price/topic tag (shifted slightly top-left for clean sparkle clearance)
        moveTo(3f, 10.6f)
        lineTo(3f, 4.7f)
        arcTo(1.7f, 1.7f, 0f, false, true, 4.7f, 3f)
        lineTo(10.6f, 3f)
        lineTo(17.2f, 9.6f)
        arcTo(1.4f, 1.4f, 0f, false, true, 17.2f, 11.6f)
        lineTo(11.6f, 17.2f)
        arcTo(1.4f, 1.4f, 0f, false, true, 9.6f, 17.2f)
        close()
        // Eyelet ring dot
        moveTo(7f, 7f)
        lineTo(7.1f, 7f)
        // Crisp separated 4-point sparkle bottom-right
        moveTo(19f, 15.2f)
        lineTo(19.7f, 17.3f)
        lineTo(21.8f, 18f)
        lineTo(19.7f, 18.7f)
        lineTo(19f, 20.8f)
        lineTo(18.3f, 18.7f)
        lineTo(16.2f, 18f)
        lineTo(18.3f, 17.3f)
        close()
    }
}
