package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun comicStrokeIcon(
    name: String,
    strokeWidth: Float = 1.8f,
    draw: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = draw,
    )
}.build()

/** Open comic book icon (distinct from Noteelus's existing note/file icons). */
val ComicBookIcon: ImageVector by lazy {
    comicStrokeIcon("ComicBook") {
        // Left page
        moveTo(3f, 5.5f)
        curveTo(3f, 4.7f, 3.7f, 4f, 4.5f, 4f)
        lineTo(9.5f, 4f)
        curveTo(10.9f, 4f, 12f, 5.1f, 12f, 6.5f)
        lineTo(12f, 19.5f)
        curveTo(11.1f, 18.7f, 10.1f, 18.2f, 9f, 18.2f)
        lineTo(4.5f, 18.2f)
        curveTo(3.7f, 18.2f, 3f, 17.5f, 3f, 16.7f)
        close()
        // Right page
        moveTo(21f, 5.5f)
        curveTo(21f, 4.7f, 20.3f, 4f, 19.5f, 4f)
        lineTo(14.5f, 4f)
        curveTo(13.1f, 4f, 12f, 5.1f, 12f, 6.5f)
        lineTo(12f, 19.5f)
        curveTo(12.9f, 18.7f, 13.9f, 18.2f, 15f, 18.2f)
        lineTo(19.5f, 18.2f)
        curveTo(20.3f, 18.2f, 21f, 17.5f, 21f, 16.7f)
        close()
        // Comic panel lines inside right page
        moveTo(14.6f, 8.2f)
        lineTo(18.4f, 8.2f)
        moveTo(14.6f, 11.4f)
        lineTo(18.4f, 11.4f)
        moveTo(14.6f, 14.4f)
        lineTo(17.2f, 14.4f)
    }
}

val ComicSinglePageIcon: ImageVector by lazy {
    comicStrokeIcon("ComicSinglePage") {
        moveTo(7f, 3.5f)
        lineTo(17f, 3.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 5f)
        lineTo(18.5f, 19f)
        arcTo(1.5f, 1.5f, 0f, false, true, 17f, 20.5f)
        lineTo(7f, 20.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 19f)
        lineTo(5.5f, 5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 7f, 3.5f)
        close()
    }
}

val ComicDoublePageIcon: ImageVector by lazy {
    comicStrokeIcon("ComicDoublePage") {
        moveTo(3.5f, 5f)
        lineTo(20.5f, 5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 22f, 6.5f)
        lineTo(22f, 17.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 20.5f, 19f)
        lineTo(3.5f, 19f)
        arcTo(1.5f, 1.5f, 0f, false, true, 2f, 17.5f)
        lineTo(2f, 6.5f)
        arcTo(1.5f, 1.5f, 0f, false, true, 3.5f, 5f)
        close()
        moveTo(12f, 5f)
        lineTo(12f, 19f)
    }
}

val ComicWebtoonIcon: ImageVector by lazy {
    comicStrokeIcon("ComicWebtoon") {
        moveTo(6.5f, 3f)
        lineTo(17.5f, 3f)
        lineTo(17.5f, 10f)
        lineTo(6.5f, 10f)
        close()
        moveTo(6.5f, 13.5f)
        lineTo(17.5f, 13.5f)
        lineTo(17.5f, 21f)
        lineTo(6.5f, 21f)
        close()
    }
}

val ComicLoupeIcon: ImageVector by lazy {
    comicStrokeIcon("ComicLoupe") {
        moveTo(10.5f, 4f)
        arcTo(6.5f, 6.5f, 0f, true, false, 10.5f, 17f)
        arcTo(6.5f, 6.5f, 0f, true, false, 10.5f, 4f)
        close()
        moveTo(15.4f, 15.4f)
        lineTo(20.5f, 20.5f)
        moveTo(8f, 10.5f)
        lineTo(13f, 10.5f)
        moveTo(10.5f, 8f)
        lineTo(10.5f, 13f)
    }
}

val ComicFilmstripIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFilmstrip") {
        moveTo(3f, 6f)
        lineTo(21f, 6f)
        lineTo(21f, 18f)
        lineTo(3f, 18f)
        close()
        moveTo(9f, 6f)
        lineTo(9f, 18f)
        moveTo(15f, 6f)
        lineTo(15f, 18f)
    }
}

val ComicPageGridIcon: ImageVector by lazy {
    comicStrokeIcon("ComicPageGrid") {
        moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
        moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
        moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
        moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
    }
}

val ComicImageAdjustIcon: ImageVector by lazy {
    comicStrokeIcon("ComicImageAdjust") {
        moveTo(12f, 8f)
        arcTo(4f, 4f, 0f, true, false, 12f, 16f)
        arcTo(4f, 4f, 0f, true, false, 12f, 8f)
        close()
        moveTo(12f, 3f); lineTo(12f, 5f)
        moveTo(12f, 19f); lineTo(12f, 21f)
        moveTo(3f, 12f); lineTo(5f, 12f)
        moveTo(19f, 12f); lineTo(21f, 12f)
        moveTo(5.6f, 5.6f); lineTo(7.1f, 7.1f)
        moveTo(16.9f, 16.9f); lineTo(18.4f, 18.4f)
        moveTo(18.4f, 5.6f); lineTo(16.9f, 7.1f)
        moveTo(7.1f, 16.9f); lineTo(5.6f, 18.4f)
    }
}

val ComicInfoIcon: ImageVector by lazy {
    comicStrokeIcon("ComicInfo") {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, false, 12f, 21f)
        arcTo(9f, 9f, 0f, true, false, 12f, 3f)
        close()
        moveTo(12f, 11f); lineTo(12f, 16f)
        moveTo(12f, 8f); lineTo(12.01f, 8f)
    }
}

/** Simple detail sheet / card ("fiche") icon for opening comic or series details. */
val ComicSheetIcon: ImageVector by lazy {
    comicStrokeIcon("ComicSheet") {
        // Rounded vertical sheet / card
        moveTo(7f, 3.5f)
        lineTo(17f, 3.5f)
        arcTo(2f, 2f, 0f, false, true, 19f, 5.5f)
        lineTo(19f, 18.5f)
        arcTo(2f, 2f, 0f, false, true, 17f, 20.5f)
        lineTo(7f, 20.5f)
        arcTo(2f, 2f, 0f, false, true, 5f, 18.5f)
        lineTo(5f, 5.5f)
        arcTo(2f, 2f, 0f, false, true, 7f, 3.5f)
        close()
        // Three clean horizontal detail lines (last line shorter)
        moveTo(8.5f, 8.5f); lineTo(15.5f, 8.5f)
        moveTo(8.5f, 12f); lineTo(15.5f, 12f)
        moveTo(8.5f, 15.5f); lineTo(13f, 15.5f)
    }
}

val ComicSeriesStackIcon: ImageVector by lazy {
    comicStrokeIcon("ComicSeriesStack") {
        moveTo(4f, 7f); lineTo(15f, 7f); lineTo(15f, 20f); lineTo(4f, 20f); close()
        moveTo(7.5f, 4f); lineTo(19f, 4f); lineTo(19f, 17f)
    }
}

val ComicOpenBookIcon: ImageVector by lazy {
    comicStrokeIcon("ComicOpenBook") {
        // Left page
        moveTo(12f, 7f)
        curveTo(10.6f, 5.6f, 9.3f, 5.2f, 8f, 5.2f)
        lineTo(3.5f, 5.2f)
        quadTo(2.5f, 5.2f, 2.5f, 6.2f)
        lineTo(2.5f, 17.4f)
        quadTo(2.5f, 18.4f, 3.5f, 18.4f)
        lineTo(8f, 18.4f)
        curveTo(9.5f, 18.4f, 10.8f, 18.9f, 12f, 19.8f)
        // Right page
        moveTo(12f, 7f)
        curveTo(13.4f, 5.6f, 14.7f, 5.2f, 16f, 5.2f)
        lineTo(20.5f, 5.2f)
        quadTo(21.5f, 5.2f, 21.5f, 6.2f)
        lineTo(21.5f, 17.4f)
        quadTo(21.5f, 18.4f, 20.5f, 18.4f)
        lineTo(16f, 18.4f)
        curveTo(14.5f, 18.4f, 13.2f, 18.9f, 12f, 19.8f)
        // Center spine
        moveTo(12f, 7f); lineTo(12f, 19.8f)
    }
}

val ComicFitPageIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFitPage") {
        // Outer frame
        moveTo(4f, 3.5f); lineTo(20f, 3.5f); lineTo(20f, 20.5f); lineTo(4f, 20.5f); close()
        // Inset corner brackets
        moveTo(8f, 9.5f); lineTo(8f, 7.5f); lineTo(10f, 7.5f)
        moveTo(14f, 7.5f); lineTo(16f, 7.5f); lineTo(16f, 9.5f)
        moveTo(16f, 14.5f); lineTo(16f, 16.5f); lineTo(14f, 16.5f)
        moveTo(10f, 16.5f); lineTo(8f, 16.5f); lineTo(8f, 14.5f)
    }
}

val ComicFitWidthIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFitWidth") {
        // Left & right bars
        moveTo(3.5f, 5f); lineTo(3.5f, 19f)
        moveTo(20.5f, 5f); lineTo(20.5f, 19f)
        // Horizontal double-headed arrow
        moveTo(7f, 12f); lineTo(17f, 12f)
        moveTo(9.5f, 9.5f); lineTo(7f, 12f); lineTo(9.5f, 14.5f)
        moveTo(14.5f, 9.5f); lineTo(17f, 12f); lineTo(14.5f, 14.5f)
    }
}

val ComicFitHeightIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFitHeight") {
        // Top & bottom bars
        moveTo(5f, 3.5f); lineTo(19f, 3.5f)
        moveTo(5f, 20.5f); lineTo(19f, 20.5f)
        // Vertical double-headed arrow
        moveTo(12f, 7f); lineTo(12f, 17f)
        moveTo(9.5f, 9.5f); lineTo(12f, 7f); lineTo(14.5f, 9.5f)
        moveTo(9.5f, 14.5f); lineTo(12f, 17f); lineTo(14.5f, 14.5f)
    }
}

val ComicFitOriginalIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFitOriginal") {
        // Outer rounded-ish square frame
        moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        // 1:1 mark
        moveTo(8.5f, 9.5f); lineTo(9.5f, 8.5f); lineTo(9.5f, 15.5f)
        moveTo(12f, 10.5f); lineTo(12.01f, 10.5f)
        moveTo(12f, 13.5f); lineTo(12.01f, 13.5f)
        moveTo(14.5f, 9.5f); lineTo(15.5f, 8.5f); lineTo(15.5f, 15.5f)
    }
}

val ComicStarIcon: ImageVector by lazy {
    comicStrokeIcon("ComicStar") {
        moveTo(12f, 3.2f)
        lineTo(14.7f, 8.7f)
        lineTo(20.8f, 9.6f)
        lineTo(16.4f, 13.9f)
        lineTo(17.4f, 19.9f)
        lineTo(12f, 17.1f)
        lineTo(6.6f, 19.9f)
        lineTo(7.6f, 13.9f)
        lineTo(3.2f, 9.6f)
        lineTo(9.3f, 8.7f)
        close()
    }
}

val ComicStarFilledIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ComicStarFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3.2f)
            lineTo(14.7f, 8.7f)
            lineTo(20.8f, 9.6f)
            lineTo(16.4f, 13.9f)
            lineTo(17.4f, 19.9f)
            lineTo(12f, 17.1f)
            lineTo(6.6f, 19.9f)
            lineTo(7.6f, 13.9f)
            lineTo(3.2f, 9.6f)
            lineTo(9.3f, 8.7f)
            close()
        }
    }.build()
}

val ComicListViewIcon: ImageVector by lazy {
    comicStrokeIcon("ComicListView") {
        moveTo(8.5f, 6.5f); lineTo(20f, 6.5f)
        moveTo(8.5f, 12f); lineTo(20f, 12f)
        moveTo(8.5f, 17.5f); lineTo(20f, 17.5f)
        moveTo(4f, 6.5f); lineTo(4.01f, 6.5f)
        moveTo(4f, 12f); lineTo(4.01f, 12f)
        moveTo(4f, 17.5f); lineTo(4.01f, 17.5f)
    }
}

val ComicPlayIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ComicPlay",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = null,
        ) {
            moveTo(7.5f, 5f)
            lineTo(19f, 12f)
            lineTo(7.5f, 19f)
            close()
        }
    }.build()
}

val ComicCheckIcon: ImageVector by lazy {
    comicStrokeIcon("ComicCheck", strokeWidth = 2.4f) {
        moveTo(5f, 12.5f)
        lineTo(9.5f, 17f)
        lineTo(19f, 7f)
    }
}

val ComicSortIcon: ImageVector by lazy {
    comicStrokeIcon("ComicSort") {
        moveTo(8f, 5f); lineTo(8f, 19f)
        moveTo(4.5f, 8.5f); lineTo(8f, 5f); lineTo(11.5f, 8.5f)
        moveTo(16f, 19f); lineTo(16f, 5f)
        moveTo(12.5f, 15.5f); lineTo(16f, 19f); lineTo(19.5f, 15.5f)
    }
}

val ComicReadingOrderIcon: ImageVector by lazy {
    comicStrokeIcon("ComicReadingOrder", strokeWidth = 1.85f) {
        // Bottom-left waypoint circle centered at (6, 18.5), radius 2.2
        moveTo(8.2f, 18.5f)
        arcTo(2.2f, 2.2f, 0f, false, true, 3.8f, 18.5f)
        arcTo(2.2f, 2.2f, 0f, false, true, 8.2f, 18.5f)
        // Top-right waypoint circle centered at (18, 5.5), radius 2.2
        moveTo(20.2f, 5.5f)
        arcTo(2.2f, 2.2f, 0f, false, true, 15.8f, 5.5f)
        arcTo(2.2f, 2.2f, 0f, false, true, 20.2f, 5.5f)
        // Smooth continuous S-curve reading route connecting waypoints
        moveTo(8.2f, 18.5f)
        lineTo(14.5f, 18.5f)
        arcTo(3.25f, 3.25f, 0f, false, false, 14.5f, 12.0f)
        lineTo(9.5f, 12.0f)
        arcTo(3.25f, 3.25f, 0f, false, true, 9.5f, 5.5f)
        lineTo(15.8f, 5.5f)
    }
}

val ComicBrowseMosaicIcon: ImageVector by lazy {
    comicStrokeIcon("ComicBrowseMosaic") {
        // Asymmetric editorial 4-pane mosaic
        moveTo(3f, 4f); lineTo(12.5f, 4f); lineTo(12.5f, 10.5f); lineTo(3f, 10.5f); close()
        moveTo(15.5f, 4f); lineTo(21f, 4f); lineTo(21f, 10.5f); lineTo(15.5f, 10.5f); close()
        moveTo(3f, 13.5f); lineTo(8.5f, 13.5f); lineTo(8.5f, 20f); lineTo(3f, 20f); close()
        moveTo(11.5f, 13.5f); lineTo(21f, 13.5f); lineTo(21f, 20f); lineTo(11.5f, 20f); close()
    }
}

val ComicEyeOffIcon: ImageVector by lazy {
    comicStrokeIcon("ComicEyeOff") {
        moveTo(3f, 3f); lineTo(21f, 21f)
        moveTo(10.6f, 10.6f)
        arcTo(2.4f, 2.4f, 0f, false, false, 13.4f, 13.4f)
        moveTo(9.9f, 5.2f)
        curveTo(10.6f, 5.1f, 11.3f, 5f, 12f, 5f)
        curveTo(16.5f, 5f, 20.1f, 8.2f, 21.5f, 12f)
        curveTo(20.9f, 13.5f, 20f, 14.9f, 18.8f, 16f)
        moveTo(6.6f, 6.7f)
        curveTo(4.7f, 8f, 3.3f, 9.8f, 2.5f, 12f)
        curveTo(3.9f, 15.8f, 7.5f, 19f, 12f, 19f)
        curveTo(13.6f, 19f, 15.2f, 18.6f, 16.5f, 17.9f)
    }
}

val ComicFitManualIcon: ImageVector by lazy {
    comicStrokeIcon("ComicFitManual") {
        // Horizontal line + arrowheads
        moveTo(4f, 12f); lineTo(20f, 12f)
        moveTo(6.8f, 9.2f); lineTo(4f, 12f); lineTo(6.8f, 14.8f)
        moveTo(17.2f, 9.2f); lineTo(20f, 12f); lineTo(17.2f, 14.8f)
        // Vertical line + arrowheads
        moveTo(12f, 4f); lineTo(12f, 20f)
        moveTo(9.2f, 6.8f); lineTo(12f, 4f); lineTo(14.8f, 6.8f)
        moveTo(9.2f, 17.2f); lineTo(12f, 20f); lineTo(14.8f, 17.2f)
    }
}

val ComicMinusIcon: ImageVector by lazy {
    comicStrokeIcon("ComicMinus") {
        moveTo(6f, 12f); lineTo(18f, 12f)
    }
}

val ComicPlusIcon: ImageVector by lazy {
    comicStrokeIcon("ComicPlus") {
        moveTo(6f, 12f); lineTo(18f, 12f)
        moveTo(12f, 6f); lineTo(12f, 18f)
    }
}

val ComicStatsIcon: ImageVector by lazy {
    comicStrokeIcon("ComicStats") {
        moveTo(4f, 19.5f); lineTo(20f, 19.5f)
        moveTo(7f, 19.5f); lineTo(7f, 13f)
        moveTo(12f, 19.5f); lineTo(12f, 6.5f)
        moveTo(17f, 19.5f); lineTo(17f, 10.5f)
    }
}

val ComicSparklesIcon: ImageVector by lazy {
    comicStrokeIcon("ComicSparkles") {
        moveTo(11f, 3f)
        lineTo(12.6f, 8.4f)
        lineTo(18f, 10f)
        lineTo(12.6f, 11.6f)
        lineTo(11f, 17f)
        lineTo(9.4f, 11.6f)
        lineTo(4f, 10f)
        lineTo(9.4f, 8.4f)
        close()
        moveTo(18.5f, 14.5f)
        lineTo(19.2f, 16.8f)
        lineTo(21.5f, 17.5f)
        lineTo(19.2f, 18.2f)
        lineTo(18.5f, 20.5f)
        lineTo(17.8f, 18.2f)
        lineTo(15.5f, 17.5f)
        lineTo(17.8f, 16.8f)
        close()
    }
}

val ComicShuffleIcon: ImageVector by lazy {
    comicStrokeIcon("ComicShuffle") {
        moveTo(4f, 7f); lineTo(8.5f, 7f); lineTo(15.5f, 17f); lineTo(20f, 17f)
        moveTo(17.5f, 14.5f); lineTo(20f, 17f); lineTo(17.5f, 19.5f)
        moveTo(4f, 17f); lineTo(8.5f, 17f); lineTo(10.8f, 13.7f)
        moveTo(13.2f, 10.3f); lineTo(15.5f, 7f); lineTo(20f, 7f)
        moveTo(17.5f, 4.5f); lineTo(20f, 7f); lineTo(17.5f, 9.5f)
    }
}

internal fun comicFitIconOf(fitMode: ComicFitMode): ImageVector = when (fitMode) {
    ComicFitMode.FIT_PAGE -> ComicFitPageIcon
    ComicFitMode.FIT_WIDTH -> ComicFitWidthIcon
    ComicFitMode.FIT_HEIGHT -> ComicFitHeightIcon
    ComicFitMode.ORIGINAL -> ComicFitOriginalIcon
    ComicFitMode.MANUAL -> ComicFitManualIcon
}
