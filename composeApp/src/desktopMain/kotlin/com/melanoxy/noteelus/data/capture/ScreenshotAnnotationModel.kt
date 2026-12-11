package com.melanoxy.noteelus.data.capture

enum class AnnotationTool {
    ARROW,
    RECTANGLE,
    HIGHLIGHT,
    BLUR,
    TEXT,
}

sealed class ScreenshotAnnotation {
    abstract val colorArgb: Int
    abstract val strokeRatio: Float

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
}
