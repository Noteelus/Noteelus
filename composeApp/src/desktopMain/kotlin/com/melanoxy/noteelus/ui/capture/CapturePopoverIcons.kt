package com.melanoxy.noteelus.ui.capture

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Dedicated 24dp outline vector icons for the desktop tray capture popover. */
internal object CapturePopoverIcons {
    val ScreenshotArea: ImageVector by lazy {
        strokeIcon("CaptureScreenshotArea") {
            // Top-left bracket
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8f); verticalLineTo(6f); curveTo(4f, 4.9f, 4.9f, 4f, 6f, 4f); horizontalLineTo(8f)
            }
            // Bottom-left bracket
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 16f); verticalLineTo(18f); curveTo(4f, 19.1f, 4.9f, 20f, 6f, 20f); horizontalLineTo(8f)
            }
            // Top-right bracket
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16f, 4f); horizontalLineTo(18f); curveTo(19.1f, 4f, 20f, 4.9f, 20f, 6f); verticalLineTo(8f)
            }
            // Bottom-right bracket
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16f, 20f); horizontalLineTo(18f); curveTo(19.1f, 20f, 20f, 19.1f, 20f, 18f); verticalLineTo(16f)
            }
            // Inner rounded square
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 8f); horizontalLineTo(15f); quadTo(16f, 8f, 16f, 9f)
                verticalLineTo(15f); quadTo(16f, 16f, 15f, 16f)
                horizontalLineTo(9f); quadTo(8f, 16f, 8f, 15f)
                verticalLineTo(9f); quadTo(8f, 8f, 9f, 8f); close()
            }
        }
    }

    val ScrollCapture: ImageVector by lazy {
        strokeIcon("CaptureScroll") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8f, 4f); horizontalLineTo(16f); curveTo(17.1f, 4f, 18f, 4.9f, 18f, 6f)
                verticalLineTo(18f); curveTo(18f, 19.1f, 17.1f, 20f, 16f, 20f)
                horizontalLineTo(8f); curveTo(6.9f, 20f, 6f, 19.1f, 6f, 18f)
                verticalLineTo(6f); curveTo(6f, 4.9f, 6.9f, 4f, 8f, 4f); close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 8f); verticalLineTo(16f)
                moveTo(9.5f, 13.5f); lineTo(12f, 16f); lineTo(14.5f, 13.5f)
            }
        }
    }

    val VideoRecordRing: ImageVector by lazy {
        strokeIcon("CaptureVideoRing") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4f)
                curveTo(16.418f, 4f, 20f, 7.582f, 20f, 12f)
                curveTo(20f, 16.418f, 16.418f, 20f, 12f, 20f)
                curveTo(7.582f, 20f, 4f, 16.418f, 4f, 12f)
                curveTo(4f, 7.582f, 7.582f, 4f, 12f, 4f)
                close()
            }
        }
    }

    val QuickNote: ImageVector by lazy {
        strokeIcon("CaptureQuickNote") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 20f); horizontalLineTo(21f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.5f, 3.5f)
                curveTo(17.328f, 2.672f, 18.672f, 2.672f, 19.5f, 3.5f)
                curveTo(20.328f, 4.328f, 20.328f, 5.672f, 19.5f, 6.5f)
                lineTo(7f, 19f); lineTo(3f, 20f); lineTo(4f, 16f); close()
            }
        }
    }

    val OcrScan: ImageVector by lazy {
        strokeIcon("CaptureOcrScan") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 7f); verticalLineTo(5f); curveTo(4f, 4.45f, 4.45f, 4f, 5f, 4f); horizontalLineTo(7f)
                moveTo(20f, 7f); verticalLineTo(5f); curveTo(20f, 4.45f, 19.55f, 4f, 19f, 4f); horizontalLineTo(17f)
                moveTo(4f, 17f); verticalLineTo(19f); curveTo(4f, 19.55f, 4.45f, 20f, 5f, 20f); horizontalLineTo(7f)
                moveTo(20f, 17f); verticalLineTo(19f); curveTo(20f, 19.55f, 19.55f, 20f, 19f, 20f); horizontalLineTo(17f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8f, 9f); horizontalLineTo(16f)
                moveTo(12f, 9f); verticalLineTo(16f)
            }
        }
    }

    val WebClipCard: ImageVector by lazy {
        strokeIcon("CaptureWebClipCard") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 4f); horizontalLineTo(19f); curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f)
                verticalLineTo(18f); curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
                horizontalLineTo(5f); curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                verticalLineTo(6f); curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 9f); horizontalLineTo(21f)
                moveTo(8f, 14f); horizontalLineTo(12f)
            }
        }
    }

    val ClipboardKindImage: ImageVector by lazy {
        strokeIcon("ClipboardKindImage") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Rounded frame
                moveTo(5.5f, 4.5f); horizontalLineTo(18.5f); quadTo(20.5f, 4.5f, 20.5f, 6.5f)
                verticalLineTo(17.5f); quadTo(20.5f, 19.5f, 18.5f, 19.5f)
                horizontalLineTo(5.5f); quadTo(3.5f, 19.5f, 3.5f, 17.5f)
                verticalLineTo(6.5f); quadTo(3.5f, 4.5f, 5.5f, 4.5f); close()
                // Mountain silhouette
                moveTo(4f, 16.5f); lineTo(9.2f, 11.3f); lineTo(13.2f, 15.3f)
                lineTo(15.7f, 12.8f); lineTo(20f, 17f)
                // Sun dot
                moveTo(15.5f, 8.8f); lineTo(15.51f, 8.8f)
            }
        }
    }

    val ClipboardKindText: ImageVector by lazy {
        strokeIcon("ClipboardKindText") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 6.5f); horizontalLineTo(19.5f)
                moveTo(4.5f, 12f); horizontalLineTo(16.5f)
                moveTo(4.5f, 17.5f); horizontalLineTo(12.5f)
            }
        }
    }

    val ClipboardKindLink: ImageVector by lazy {
        strokeIcon("ClipboardKindLink") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-right link loop
                moveTo(10.5f, 13.5f)
                curveTo(11.9f, 14.9f, 14.1f, 14.9f, 15.5f, 13.5f)
                lineTo(18.5f, 10.5f)
                curveTo(19.9f, 9.1f, 19.9f, 6.9f, 18.5f, 5.5f)
                curveTo(17.1f, 4.1f, 14.9f, 4.1f, 13.5f, 5.5f)
                lineTo(12f, 7f)
                // Bottom-left link loop
                moveTo(13.5f, 10.5f)
                curveTo(12.1f, 9.1f, 9.9f, 9.1f, 8.5f, 10.5f)
                lineTo(5.5f, 13.5f)
                curveTo(4.1f, 14.9f, 4.1f, 17.1f, 5.5f, 18.5f)
                curveTo(6.9f, 19.9f, 9.1f, 19.9f, 10.5f, 18.5f)
                lineTo(12f, 17f)
            }
        }
    }

    val ClipboardKindFiles: ImageVector by lazy {
        strokeIcon("ClipboardKindFiles") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 7f)
                curveTo(3.5f, 5.9f, 4.4f, 5f, 5.5f, 5f)
                horizontalLineTo(9.4f)
                lineTo(11.3f, 7.2f)
                horizontalLineTo(18.5f)
                curveTo(19.6f, 7.2f, 20.5f, 8.1f, 20.5f, 9.2f)
                verticalLineTo(17f)
                curveTo(20.5f, 18.1f, 19.6f, 19f, 18.5f, 19f)
                horizontalLineTo(5.5f)
                curveTo(4.4f, 19f, 3.5f, 18.1f, 3.5f, 17f)
                close()
            }
        }
    }
}

private inline fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
