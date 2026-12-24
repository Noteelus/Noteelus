package com.melanoxy.noteelus.feature.capture.ui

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

    // ---- Annotation Editor Toolbar Icons (24dp outline, Lucide style) ----

    val AnnotateSelect: ImageVector by lazy {
        strokeIcon("AnnotateSelect") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 4f)
                lineTo(19f, 10.5f)
                lineTo(12.8f, 12.6f)
                lineTo(10.5f, 19f)
                close()
            }
        }
    }

    val AnnotateAddCapture: ImageVector by lazy {
        strokeIcon("AnnotateAddCapture") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Frame open at bottom-right for the '+' badge
                moveTo(11f, 19f)
                horizontalLineTo(5.5f)
                quadTo(4f, 19f, 4f, 17.5f)
                verticalLineTo(6.5f)
                quadTo(4f, 5f, 5.5f, 5f)
                horizontalLineTo(16.5f)
                quadTo(18f, 5f, 18f, 6.5f)
                verticalLineTo(11f)
                // Inner landscape hint
                moveTo(4.5f, 15.5f)
                lineTo(8.5f, 11.5f)
                lineTo(11.5f, 14.5f)
                // Plus badge at bottom-right
                moveTo(17f, 14f)
                verticalLineTo(20f)
                moveTo(14f, 17f)
                horizontalLineTo(20f)
            }
        }
    }

    val AnnotatePen: ImageVector by lazy {
        strokeIcon("AnnotatePen") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.8f, 4.2f)
                curveTo(17.7f, 3.3f, 19.1f, 3.3f, 20f, 4.2f)
                curveTo(20.9f, 5.1f, 20.9f, 6.5f, 20f, 7.4f)
                lineTo(8.2f, 19.2f)
                lineTo(4f, 20.4f)
                lineTo(5.2f, 16.2f)
                close()
                moveTo(14.5f, 6.5f)
                lineTo(17.7f, 9.7f)
            }
        }
    }

    val AnnotateArrow: ImageVector by lazy {
        strokeIcon("AnnotateArrow") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 18.5f)
                lineTo(18.5f, 5.5f)
                moveTo(10.5f, 5.5f)
                horizontalLineTo(18.5f)
                verticalLineTo(13.5f)
            }
        }
    }

    val AnnotateRectangle: ImageVector by lazy {
        strokeIcon("AnnotateRectangle") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 5.5f)
                horizontalLineTo(18.5f)
                quadTo(20f, 5.5f, 20f, 7f)
                verticalLineTo(17f)
                quadTo(20f, 18.5f, 18.5f, 18.5f)
                horizontalLineTo(5.5f)
                quadTo(4f, 18.5f, 4f, 17f)
                verticalLineTo(7f)
                quadTo(4f, 5.5f, 5.5f, 5.5f)
                close()
            }
        }
    }

    val AnnotateHighlighter: ImageVector by lazy {
        strokeIcon("AnnotateHighlighter") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Chisel tip
                moveTo(9f, 11f)
                lineTo(15f, 5f)
                lineTo(19f, 9f)
                lineTo(13f, 15f)
                close()
                // Marker nib
                moveTo(9f, 11f)
                lineTo(6.5f, 13.5f)
                lineTo(6.5f, 16.5f)
                lineTo(9.5f, 16.5f)
                lineTo(13f, 15f)
                // Highlight underline
                moveTo(4f, 20f)
                horizontalLineTo(17f)
            }
        }
    }

    val AnnotateBlur: ImageVector by lazy {
        strokeIcon("AnnotateBlur") {
            // Crisp 3x3 pixelate/mosaic grid (alternating filled & outlined squares)
            path(fill = SolidColor(Color.Black)) {
                // Row 1: col 1 & col 3
                moveTo(4.5f, 4.5f); horizontalLineTo(9f); verticalLineTo(9f); horizontalLineTo(4.5f); close()
                moveTo(15f, 4.5f); horizontalLineTo(19.5f); verticalLineTo(9f); horizontalLineTo(15f); close()
                // Row 2: col 2
                moveTo(9.75f, 9.75f); horizontalLineTo(14.25f); verticalLineTo(14.25f); horizontalLineTo(9.75f); close()
                // Row 3: col 1 & col 3
                moveTo(4.5f, 15f); horizontalLineTo(9f); verticalLineTo(19.5f); horizontalLineTo(4.5f); close()
                moveTo(15f, 15f); horizontalLineTo(19.5f); verticalLineTo(19.5f); horizontalLineTo(15f); close()
            }
            path(
                fill = SolidColor(Color.Black),
                fillAlpha = 0.32f,
            ) {
                // Alternating softer squares for mosaic feel
                moveTo(9.75f, 4.5f); horizontalLineTo(14.25f); verticalLineTo(9f); horizontalLineTo(9.75f); close()
                moveTo(4.5f, 9.75f); horizontalLineTo(9f); verticalLineTo(14.25f); horizontalLineTo(4.5f); close()
                moveTo(15f, 9.75f); horizontalLineTo(19.5f); verticalLineTo(14.25f); horizontalLineTo(15f); close()
                moveTo(9.75f, 15f); horizontalLineTo(14.25f); verticalLineTo(19.5f); horizontalLineTo(9.75f); close()
            }
        }
    }

    val AnnotateText: ImageVector by lazy {
        strokeIcon("AnnotateText") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 7.5f)
                verticalLineTo(5.5f)
                horizontalLineTo(18.5f)
                verticalLineTo(7.5f)
                moveTo(12f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(9f, 18.5f)
                horizontalLineTo(15f)
            }
        }
    }

    val AnnotateStepBadge: ImageVector by lazy {
        strokeIcon("AnnotateStepBadge") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Rounded square badge
                moveTo(6.5f, 4f)
                horizontalLineTo(17.5f)
                quadTo(20f, 4f, 20f, 6.5f)
                verticalLineTo(17.5f)
                quadTo(20f, 20f, 17.5f, 20f)
                horizontalLineTo(6.5f)
                quadTo(4f, 20f, 4f, 17.5f)
                verticalLineTo(6.5f)
                quadTo(4f, 4f, 6.5f, 4f)
                close()
                // Crisp numeral "1" inside
                moveTo(10.2f, 9.8f)
                lineTo(12.2f, 8.2f)
                verticalLineTo(15.8f)
                moveTo(10.2f, 15.8f)
                horizontalLineTo(14.2f)
            }
        }
    }

    val AnnotateUndo: ImageVector by lazy {
        strokeIcon("AnnotateUndo") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 14f)
                lineTo(4.5f, 9.5f)
                lineTo(9f, 5f)
                moveTo(5f, 9.5f)
                horizontalLineTo(14.5f)
                curveTo(17.5f, 9.5f, 19.5f, 11.5f, 19.5f, 14.3f)
                curveTo(19.5f, 17.1f, 17.5f, 19f, 14.5f, 19f)
                horizontalLineTo(11f)
            }
        }
    }

    val AnnotateRedo: ImageVector by lazy {
        strokeIcon("AnnotateRedo") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 14f)
                lineTo(19.5f, 9.5f)
                lineTo(15f, 5f)
                moveTo(19f, 9.5f)
                horizontalLineTo(9.5f)
                curveTo(6.5f, 9.5f, 4.5f, 11.5f, 4.5f, 14.3f)
                curveTo(4.5f, 17.1f, 6.5f, 19f, 9.5f, 19f)
                horizontalLineTo(13f)
            }
        }
    }

    val AnnotateCrop: ImageVector by lazy {
        strokeIcon("AnnotateCrop") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 3.5f)
                verticalLineTo(15.5f)
                quadTo(7f, 17f, 8.5f, 17f)
                horizontalLineTo(20.5f)
                moveTo(3.5f, 7f)
                horizontalLineTo(15.5f)
                quadTo(17f, 7f, 17f, 8.5f)
                verticalLineTo(20.5f)
            }
        }
    }

    val AnnotateChevronDown: ImageVector by lazy {
        strokeIcon("AnnotateChevronDown") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val AnnotateBackground: ImageVector by lazy {
        strokeIcon("AnnotateBackground") {
            // Outer rounded canvas frame
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.5f, 3.5f)
                horizontalLineTo(18.5f)
                quadTo(20.5f, 3.5f, 20.5f, 5.5f)
                verticalLineTo(18.5f)
                quadTo(20.5f, 20.5f, 18.5f, 20.5f)
                horizontalLineTo(5.5f)
                quadTo(3.5f, 20.5f, 3.5f, 18.5f)
                verticalLineTo(5.5f)
                quadTo(3.5f, 3.5f, 5.5f, 3.5f)
                close()
            }
            // Centered inner screenshot card
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 7.5f)
                horizontalLineTo(15.5f)
                quadTo(16.5f, 7.5f, 16.5f, 8.5f)
                verticalLineTo(15.5f)
                quadTo(16.5f, 16.5f, 15.5f, 16.5f)
                horizontalLineTo(8.5f)
                quadTo(7.5f, 16.5f, 7.5f, 15.5f)
                verticalLineTo(8.5f)
                quadTo(7.5f, 7.5f, 8.5f, 7.5f)
                close()
            }
            // Subtle corner backdrop tick lines
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4f, 4f); lineTo(7.6f, 7.6f)
                moveTo(20f, 4f); lineTo(16.4f, 7.6f)
                moveTo(4f, 20f); lineTo(7.6f, 16.4f)
                moveTo(20f, 20f); lineTo(16.4f, 16.4f)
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
