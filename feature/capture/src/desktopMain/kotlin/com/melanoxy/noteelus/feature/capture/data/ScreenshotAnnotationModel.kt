package com.melanoxy.noteelus.feature.capture.data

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
    abstract val id: Long
    abstract val colorArgb: Int
    abstract val strokeRatio: Float

    data class Freehand(
        val points: List<FreehandPoint>,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.006f,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation()

    data class Arrow(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.006f,
        val controlX: Float? = null,
        val controlY: Float? = null,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation() {
        val isCurved: Boolean get() = controlX != null && controlY != null

        fun effectiveControl(): Pair<Float, Float> =
            (controlX ?: ((startX + endX) * 0.5f)) to (controlY ?: ((startY + endY) * 0.5f))

        fun curveMidpoint(): Pair<Float, Float> {
            val (cx, cy) = effectiveControl()
            return (0.25f * startX + 0.5f * cx + 0.25f * endX) to
                (0.25f * startY + 0.5f * cy + 0.25f * endY)
        }

        fun withCurveMidpoint(mx: Float, my: Float): Arrow = copy(
            controlX = 2f * mx - (startX + endX) * 0.5f,
            controlY = 2f * my - (startY + endY) * 0.5f,
        )
    }

    data class Rectangle(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.005f,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation()

    data class Highlight(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFFFFEB3B.toInt(),
        override val strokeRatio: Float = 0.005f,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation()

    data class Blur(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Int = 0xFF000000.toInt(),
        override val strokeRatio: Float = 0.02f,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation()

    data class TextLabel(
        val x: Float,
        val y: Float,
        val text: String,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.028f,
        override val id: Long = 0L,
    ) : ScreenshotAnnotation()

    data class StepBadge(
        override val id: Long,
        val x: Float,
        val y: Float,
        val number: Int,
        override val colorArgb: Int = 0xFFE53935.toInt(),
        override val strokeRatio: Float = 0.060f,
    ) : ScreenshotAnnotation()

    data class ImageOverlay(
        override val id: Long,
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

enum class AnnotationBackgroundPreset(
    val labelFr: String,
    val resourceFileName: String? = null,
    val gradientStartArgb: Int = 0,
    val gradientMidArgb: Int = 0,
    val gradientEndArgb: Int = 0,
) {
    NONE("Aucun"),
    AURORA_SILK("Aurore", resourceFileName = "bg_aurora_silk.jpg"),
    SUNSET_DUNES("Dunes", resourceFileName = "bg_sunset_dunes.jpg"),
    OCEAN_GLASS("Océan", resourceFileName = "bg_ocean_glass.jpg"),
    PASTEL_BLOOM("Pastel", resourceFileName = "bg_pastel_bloom.jpg"),
    OBSIDIAN_PRISM("Obsidienne", resourceFileName = "bg_obsidian_prism.jpg"),
    EMERALD_MIST("Émeraude", resourceFileName = "bg_emerald_mist.jpg"),
    GRADIENT_CORAL(
        "Corail",
        gradientStartArgb = 0xFFFF6B6B.toInt(),
        gradientMidArgb = 0xFFFF8E53.toInt(),
        gradientEndArgb = 0xFFFFC371.toInt(),
    ),
    GRADIENT_OCEAN(
        "Azur",
        gradientStartArgb = 0xFF0EA5E9.toInt(),
        gradientMidArgb = 0xFF3B82F6.toInt(),
        gradientEndArgb = 0xFF6366F1.toInt(),
    ),
    GRADIENT_MIDNIGHT(
        "Nuit",
        gradientStartArgb = 0xFF0F172A.toInt(),
        gradientMidArgb = 0xFF1E1B4B.toInt(),
        gradientEndArgb = 0xFF312E81.toInt(),
    ),
    GRADIENT_PAPER(
        "Sable",
        gradientStartArgb = 0xFFF8FAFC.toInt(),
        gradientMidArgb = 0xFFF1E8DF.toInt(),
        gradientEndArgb = 0xFFE2E8F0.toInt(),
    ),
    CUSTOM("Image");

    val isGradient: Boolean get() = gradientStartArgb != 0 || gradientEndArgb != 0
}

enum class BackgroundAspectRatio(val label: String, val ratio: Float?) {
    AUTO("Auto", null),
    WIDESCREEN_16_9("16:9", 16f / 9f),
    CLASSIC_4_3("4:3", 4f / 3f),
    SQUARE_1_1("1:1", 1f),
}

data class AnnotationBackgroundSpec(
    val preset: AnnotationBackgroundPreset = AnnotationBackgroundPreset.NONE,
    val padding: Float = 0.45f,
    val cornerRadius: Float = 0.35f,
    val shadow: Float = 0.60f,
    val blur: Float = 0.0f,
    val inset: Float = 0.0f,
    val aspectRatio: BackgroundAspectRatio = BackgroundAspectRatio.AUTO,
    val customImageBytes: ByteArray? = null,
) {
    val isEnabled: Boolean
        get() = preset != AnnotationBackgroundPreset.NONE &&
            (preset != AnnotationBackgroundPreset.CUSTOM || customImageBytes != null)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnnotationBackgroundSpec) return false
        return preset == other.preset &&
            padding == other.padding &&
            cornerRadius == other.cornerRadius &&
            shadow == other.shadow &&
            blur == other.blur &&
            inset == other.inset &&
            aspectRatio == other.aspectRatio &&
            customImageBytes.contentEquals(other.customImageBytes)
    }

    override fun hashCode(): Int {
        var result = preset.hashCode()
        result = 31 * result + padding.hashCode()
        result = 31 * result + cornerRadius.hashCode()
        result = 31 * result + shadow.hashCode()
        result = 31 * result + blur.hashCode()
        result = 31 * result + inset.hashCode()
        result = 31 * result + aspectRatio.hashCode()
        result = 31 * result + (customImageBytes?.contentHashCode() ?: 0)
        return result
    }
}

data class AnnotationBackgroundLayout(
    val canvasW: Float,
    val canvasH: Float,
    val contentLeft: Float,
    val contentTop: Float,
    val contentW: Float,
    val contentH: Float,
    val cornerRadiusPx: Float,
    val insetPx: Float,
    val shadowStrength: Float,
    val blurSigmaPx: Float,
)

fun computeAnnotationBackgroundLayout(
    contentW: Float,
    contentH: Float,
    spec: AnnotationBackgroundSpec,
): AnnotationBackgroundLayout {
    val safeW = contentW.coerceAtLeast(1f)
    val safeH = contentH.coerceAtLeast(1f)
    if (!spec.isEnabled) {
        return AnnotationBackgroundLayout(
            canvasW = safeW,
            canvasH = safeH,
            contentLeft = 0f,
            contentTop = 0f,
            contentW = safeW,
            contentH = safeH,
            cornerRadiusPx = 0f,
            insetPx = 0f,
            shadowStrength = 0f,
            blurSigmaPx = 0f,
        )
    }
    val minDim = kotlin.math.min(safeW, safeH)
    val padPx = minDim * 0.28f * spec.padding.coerceIn(0f, 1f)
    val insetPx = minDim * 0.045f * spec.inset.coerceIn(0f, 1f)
    val rawW = safeW + (padPx + insetPx) * 2f
    val rawH = safeH + (padPx + insetPx) * 2f
    val targetRatio = spec.aspectRatio.ratio
    val canvasW: Float
    val canvasH: Float
    if (targetRatio != null && targetRatio > 0.05f) {
        val currentRatio = rawW / rawH
        if (currentRatio < targetRatio) {
            canvasW = rawH * targetRatio
            canvasH = rawH
        } else {
            canvasW = rawW
            canvasH = rawW / targetRatio
        }
    } else {
        canvasW = rawW
        canvasH = rawH
    }
    val contentLeft = (canvasW - safeW) * 0.5f
    val contentTop = (canvasH - safeH) * 0.5f
    val cornerRadiusPx = (minDim * 0.08f * spec.cornerRadius.coerceIn(0f, 1f)).coerceAtMost(minDim * 0.25f)
    val shadowStrength = spec.shadow.coerceIn(0f, 1f)
    val blurSigmaPx = minDim * 0.045f * spec.blur.coerceIn(0f, 1f)
    return AnnotationBackgroundLayout(
        canvasW = canvasW,
        canvasH = canvasH,
        contentLeft = contentLeft,
        contentTop = contentTop,
        contentW = safeW,
        contentH = safeH,
        cornerRadiusPx = cornerRadiusPx,
        insetPx = insetPx,
        shadowStrength = shadowStrength,
        blurSigmaPx = blurSigmaPx,
    )
}
