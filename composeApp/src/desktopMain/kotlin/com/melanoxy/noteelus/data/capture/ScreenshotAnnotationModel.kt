package com.melanoxy.noteelus.data.capture

enum class AnnotationTool {
    SELECT,
    FREEHAND,
    ARROW,
    RECTANGLE,
    HIGHLIGHT,
    BLUR,
    TEXT,
    STEP_BADGE,
}

enum class AnnotationStrokeSize(
    val labelFr: String,
    val previewDotDp: Float,
    val arrowRatio: Float,
    val rectangleRatio: Float,
    val blurRatio: Float,
    val textRatio: Float,
    val badgeRatio: Float,
) {
    THIN(
        labelFr = "Fin",
        previewDotDp = 4f,
        arrowRatio = 0.0032f,
        rectangleRatio = 0.0028f,
        blurRatio = 0.012f,
        textRatio = 0.020f,
        badgeRatio = 0.044f,
    ),
    MEDIUM(
        labelFr = "Moyen",
        previewDotDp = 6.5f,
        arrowRatio = 0.0060f,
        rectangleRatio = 0.0050f,
        blurRatio = 0.020f,
        textRatio = 0.028f,
        badgeRatio = 0.060f,
    ),
    THICK(
        labelFr = "Épais",
        previewDotDp = 9.5f,
        arrowRatio = 0.0105f,
        rectangleRatio = 0.0090f,
        blurRatio = 0.032f,
        textRatio = 0.038f,
        badgeRatio = 0.080f,
    ),
    EXTRA(
        labelFr = "Très épais",
        previewDotDp = 12.5f,
        arrowRatio = 0.0165f,
        rectangleRatio = 0.0145f,
        blurRatio = 0.046f,
        textRatio = 0.050f,
        badgeRatio = 0.105f,
    );

    fun strokeRatioFor(tool: AnnotationTool): Float = when (tool) {
        AnnotationTool.SELECT -> rectangleRatio
        AnnotationTool.FREEHAND -> arrowRatio
        AnnotationTool.ARROW -> arrowRatio
        AnnotationTool.RECTANGLE -> rectangleRatio
        AnnotationTool.HIGHLIGHT -> rectangleRatio
        AnnotationTool.BLUR -> blurRatio
        AnnotationTool.TEXT -> textRatio
        AnnotationTool.STEP_BADGE -> badgeRatio
    }
}

data class FreehandPoint(
    val x: Float,
    val y: Float,
)

sealed class ScreenshotAnnotation {
    abstract val colorArgb: Int
    abstract val strokeRatio: Float

    data class Freehand(
        val points: List<FreehandPoint>,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.006f,
    ) : ScreenshotAnnotation()

    data class Arrow(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.006f,
    ) : ScreenshotAnnotation()

    data class Rectangle(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.005f,
    ) : ScreenshotAnnotation()

    data class Highlight(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFFFFEB3B.toInt(),
        override val strokeRatio: Float = 0.005f,
    ) : ScreenshotAnnotation()

    data class Blur(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFF000000.toInt(),
        override val strokeRatio: Float = 0.02f,
    ) : ScreenshotAnnotation()

    data class TextLabel(
        val x: Float,
        val y: Float,
        val text: String,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.028f,
    ) : ScreenshotAnnotation()

    data class StepBadge(
        val id: Long,
        val x: Float,
        val y: Float,
        val number: Int,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.060f,
    ) : ScreenshotAnnotation()

    data class ImageOverlay(
        val id: Long,
        val pngBytes: ByteArray,
        val imageWidth: Int,
        val imageHeight: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0,
        override val strokeRatio: Float = 0f,
    ) : ScreenshotAnnotation() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ImageOverlay) return false
            return id == other.id &&
                imageWidth == other.imageWidth &&
                imageHeight == other.imageHeight &&
                left == other.left &&
                top == other.top &&
                right == other.right &&
                bottom == other.bottom &&
                pngBytes.contentEquals(other.pngBytes)
        }

        override fun hashCode(): Int {
            var result = id.hashCode()
            result = 31 * result + imageWidth
            result = 31 * result + imageHeight
            result = 31 * result + left.hashCode()
            result = 31 * result + top.hashCode()
            result = 31 * result + right.hashCode()
            result = 31 * result + bottom.hashCode()
            result = 31 * result + pngBytes.contentHashCode()
            return result
        }
    }
}
