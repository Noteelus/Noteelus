package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.graphics.toArgb
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.ui.theme.NoteeColors
import kotlin.math.roundToInt

enum class NoteExportFormat(val extension: String) {
    Pdf("pdf"),
    Jpg("jpg"),
}

enum class ExportTheme {
    Light,
    Dark,
}

enum class PdfPaperSize(val widthPt: Float, val heightPt: Float) {
    A4(595f, 842f),
    Letter(612f, 792f),
    A5(420f, 595f),
    Custom(595f, 842f),
}

enum class PdfSizeUnit {
    Mm,
    Inches,
}

enum class PdfOrientation {
    Portrait,
    Landscape,
}

enum class PdfMarginPreset(val sidePt: Float, val topPt: Float) {
    None(0f, 0f),
    Narrow(16f, 20f),
    Normal(28f, 40f),
    Wide(52f, 64f),
}

enum class PdfPagination {
    Paged,
    SinglePage,
}

enum class JpgWidthPreset(val layoutWidthDp: Int, val density: Float) {
    Compact(400, 2f),
    Standard(600, 2f),
    Wide(800, 2f),
    Custom(540, 2f),
}

enum class JpgPaddingPreset(val paddingDp: Int) {
    None(0),
    Normal(16),
    Wide(32),
}

val EXPORT_TEXT_SCALE_RANGE = 0.75f..1.35f
val EXPORT_JPG_QUALITY_RANGE = 60..100
const val MM_PER_INCH = 25.4f
const val PT_PER_INCH = 72f
const val PT_PER_MM = PT_PER_INCH / MM_PER_INCH
val EXPORT_PDF_CUSTOM_MM_RANGE = 50f..1000f
val EXPORT_PDF_CUSTOM_IN_RANGE = 2f..39.37f
val EXPORT_JPG_CUSTOM_WIDTH_RANGE = 320..3200
const val PDF_MAX_SINGLE_PAGE_HEIGHT_PT = 14_400f
private const val HEADER_FOOTER_MIN_MARGIN_PT = 28f

data class NoteExportOptions(
    val format: NoteExportFormat = NoteExportFormat.Pdf,
    val theme: ExportTheme = ExportTheme.Light,
    val textScale: Float = 1.0f,
    val expandCollapsedSections: Boolean = false,
    val paperSize: PdfPaperSize = PdfPaperSize.A4,
    val customPdfWidthMm: Float = 210f,
    val customPdfHeightMm: Float = 297f,
    val customPdfUnit: PdfSizeUnit = PdfSizeUnit.Mm,
    val orientation: PdfOrientation = PdfOrientation.Portrait,
    val margins: PdfMarginPreset = PdfMarginPreset.Normal,
    val pagination: PdfPagination = PdfPagination.Paged,
    val pageRangeText: String = "",
    val showHeaderTitle: Boolean = false,
    val showPageNumbers: Boolean = false,
    val jpgWidth: JpgWidthPreset = JpgWidthPreset.Compact,
    val customJpgWidthPx: Int = 1080,
    val jpgPadding: JpgPaddingPreset = JpgPaddingPreset.Normal,
    val jpgQuality: Int = 90,
) {
    fun resolvedJpgWidthPx(): Int = when (jpgWidth) {
        JpgWidthPreset.Compact,
        JpgWidthPreset.Standard,
        JpgWidthPreset.Wide -> (jpgWidth.layoutWidthDp * jpgWidth.density).roundToInt()
        JpgWidthPreset.Custom -> customJpgWidthPx.coerceIn(EXPORT_JPG_CUSTOM_WIDTH_RANGE)
    }

    fun isDefaultForFormat(): Boolean {
        val defaults = NoteExportOptions(format = format)
        return when (format) {
            NoteExportFormat.Pdf ->
                theme == defaults.theme &&
                    (textScale - defaults.textScale).let { it > -0.01f && it < 0.01f } &&
                    expandCollapsedSections == defaults.expandCollapsedSections &&
                    paperSize == defaults.paperSize &&
                    orientation == defaults.orientation &&
                    margins == defaults.margins &&
                    pagination == defaults.pagination &&
                    pageRangeText.isBlank() &&
                    showHeaderTitle == defaults.showHeaderTitle &&
                    showPageNumbers == defaults.showPageNumbers
            NoteExportFormat.Jpg ->
                theme == defaults.theme &&
                    (textScale - defaults.textScale).let { it > -0.01f && it < 0.01f } &&
                    expandCollapsedSections == defaults.expandCollapsedSections &&
                    jpgWidth == defaults.jpgWidth &&
                    jpgPadding == defaults.jpgPadding &&
                    jpgQuality == defaults.jpgQuality
        }
    }

    fun resetForFormat(): NoteExportOptions = when (format) {
        NoteExportFormat.Pdf -> copy(
            theme = ExportTheme.Light,
            textScale = 1.0f,
            expandCollapsedSections = false,
            paperSize = PdfPaperSize.A4,
            customPdfWidthMm = 210f,
            customPdfHeightMm = 297f,
            customPdfUnit = PdfSizeUnit.Mm,
            orientation = PdfOrientation.Portrait,
            margins = PdfMarginPreset.Normal,
            pagination = PdfPagination.Paged,
            pageRangeText = "",
            showHeaderTitle = false,
            showPageNumbers = false,
        )
        NoteExportFormat.Jpg -> copy(
            theme = ExportTheme.Light,
            textScale = 1.0f,
            expandCollapsedSections = false,
            jpgWidth = JpgWidthPreset.Compact,
            customJpgWidthPx = 1080,
            jpgPadding = JpgPaddingPreset.Normal,
            jpgQuality = 90,
        )
    }
}

internal data class ExportCaptureSignature(
    val format: NoteExportFormat,
    val theme: ExportTheme,
    val textScaleStep: Int,
    val expandCollapsedSections: Boolean,
    val paperSize: PdfPaperSize?,
    val customPdfWidthTenthsMm: Int?,
    val customPdfHeightTenthsMm: Int?,
    val orientation: PdfOrientation?,
    val margins: PdfMarginPreset?,
    val jpgWidthPx: Int?,
    val jpgPadding: JpgPaddingPreset?,
)

internal fun NoteExportOptions.captureSignature(): ExportCaptureSignature {
    val scaleStep = (textScale.coerceIn(EXPORT_TEXT_SCALE_RANGE) * 100f).roundToInt()
    return when (format) {
        NoteExportFormat.Pdf -> ExportCaptureSignature(
            format = format,
            theme = theme,
            textScaleStep = scaleStep,
            expandCollapsedSections = expandCollapsedSections,
            paperSize = paperSize,
            customPdfWidthTenthsMm = if (paperSize == PdfPaperSize.Custom) {
                (customPdfWidthMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE) * 10f).roundToInt()
            } else null,
            customPdfHeightTenthsMm = if (paperSize == PdfPaperSize.Custom) {
                (customPdfHeightMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE) * 10f).roundToInt()
            } else null,
            orientation = if (paperSize == PdfPaperSize.Custom) null else orientation,
            margins = margins,
            jpgWidthPx = null,
            jpgPadding = null,
        )
        NoteExportFormat.Jpg -> ExportCaptureSignature(
            format = format,
            theme = theme,
            textScaleStep = scaleStep,
            expandCollapsedSections = expandCollapsedSections,
            paperSize = null,
            customPdfWidthTenthsMm = null,
            customPdfHeightTenthsMm = null,
            orientation = null,
            margins = null,
            jpgWidthPx = resolvedJpgWidthPx(),
            jpgPadding = jpgPadding,
        )
    }
}

sealed interface PageRangeResult {
    data class Valid(val pages: List<Int>) : PageRangeResult
    data object Invalid : PageRangeResult
}

fun parsePageRange(spec: String, totalPages: Int): PageRangeResult {
    if (totalPages <= 0) return PageRangeResult.Valid(emptyList())
    if (spec.isBlank()) return PageRangeResult.Valid((1..totalPages).toList())
    val selected = linkedSetOf<Int>()
    val tokens = spec.split(',', ';')
    for (rawToken in tokens) {
        val token = rawToken.trim()
        if (token.isEmpty()) return PageRangeResult.Invalid
        val dashIndex = token.indexOf('-')
        if (dashIndex < 0) {
            val page = token.toIntOrNull() ?: return PageRangeResult.Invalid
            if (page !in 1..totalPages) return PageRangeResult.Invalid
            selected += page
        } else {
            if (token.indexOf('-', dashIndex + 1) >= 0) return PageRangeResult.Invalid
            val left = token.substring(0, dashIndex).trim()
            val right = token.substring(dashIndex + 1).trim()
            if (left.isEmpty() && right.isEmpty()) return PageRangeResult.Invalid
            val start = if (left.isEmpty()) 1 else (left.toIntOrNull() ?: return PageRangeResult.Invalid)
            val end = if (right.isEmpty()) totalPages else (right.toIntOrNull() ?: return PageRangeResult.Invalid)
            if (start < 1 || end > totalPages || start > end) return PageRangeResult.Invalid
            for (page in start..end) selected += page
        }
    }
    return if (selected.isEmpty()) PageRangeResult.Invalid else PageRangeResult.Valid(selected.sorted())
}

data class PdfPageSpec(
    val pageWidthPt: Float = PDF_PAGE_WIDTH,
    val pageHeightPt: Float = PDF_PAGE_HEIGHT,
    val sideMarginPt: Float = PDF_SIDE_MARGIN,
    val topMarginPt: Float = PDF_TOP_MARGIN,
    val bottomMarginPt: Float = PDF_TOP_MARGIN,
    val contentWidthDp: Int = NOTE_PDF_WIDTH,
    val scalePtPerDp: Float = PDF_SCALE,
    val singlePage: Boolean = false,
    val backgroundColorArgb: Int = 0xFFFFFFFF.toInt(),
    val isDark: Boolean = false,
    val headerFooterColorArgb: Int = 0xFF7D7D7D.toInt(),
    val headerTitle: String? = null,
    val showPageNumbers: Boolean = false,
    val selectedPages: List<Int>? = null,
) {
    val bandHeightDp: Int
        get() = ((pageHeightPt - topMarginPt - bottomMarginPt) / scalePtPerDp).toInt().coerceAtLeast(100)
}

data class ResolvedPdfPage(
    val pageNumber: Int,
    val totalPages: Int,
    val topDp: Int,
    val endDp: Int,
    val pageWidthPt: Float,
    val pageHeightPt: Float,
)

fun NoteExportOptions.toPdfPageSpec(
    colors: NoteeColors,
    noteTitle: String?,
    selectedPages: List<Int>? = null,
): PdfPageSpec {
    val (pageWidthPt, pageHeightPt) = if (paperSize == PdfPaperSize.Custom) {
        customPdfWidthMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE) * PT_PER_MM to
            customPdfHeightMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE) * PT_PER_MM
    } else if (orientation == PdfOrientation.Portrait) {
        paperSize.widthPt to paperSize.heightPt
    } else {
        paperSize.heightPt to paperSize.widthPt
    }
    val sideMarginPt = margins.sidePt
    val cleanTitle = if (showHeaderTitle) noteTitle?.trim()?.takeIf { it.isNotEmpty() } else null
    val includePageNumbers = showPageNumbers && pagination == PdfPagination.Paged
    val topMarginPt = if (cleanTitle != null) maxOf(margins.topPt, HEADER_FOOTER_MIN_MARGIN_PT) else margins.topPt
    val bottomMarginPt = if (includePageNumbers) maxOf(margins.topPt, HEADER_FOOTER_MIN_MARGIN_PT) else margins.topPt
    val printableWidthPt = (pageWidthPt - 2f * sideMarginPt).coerceAtLeast(100f)
    val clampedScale = textScale.coerceIn(EXPORT_TEXT_SCALE_RANGE)
    val effectiveScale = PDF_SCALE * clampedScale
    val contentWidthDp = (printableWidthPt / effectiveScale).roundToInt().coerceIn(280, 1400)
    val scalePtPerDp = printableWidthPt / contentWidthDp
    val isDark = theme == ExportTheme.Dark
    return PdfPageSpec(
        pageWidthPt = pageWidthPt,
        pageHeightPt = pageHeightPt,
        sideMarginPt = sideMarginPt,
        topMarginPt = topMarginPt,
        bottomMarginPt = bottomMarginPt,
        contentWidthDp = contentWidthDp,
        scalePtPerDp = scalePtPerDp,
        singlePage = pagination == PdfPagination.SinglePage,
        backgroundColorArgb = if (isDark) colors.cardBg.toArgb() else 0xFFFFFFFF.toInt(),
        isDark = isDark,
        headerFooterColorArgb = if (isDark) colors.textMuted.toArgb() else 0xFF7D7D7D.toInt(),
        headerTitle = cleanTitle,
        showPageNumbers = includePageNumbers,
        selectedPages = selectedPages,
    )
}

internal fun PdfPageSpec.bandsFor(raster: NoteRaster): List<ResolvedPdfPage> {
    if (singlePage) {
        val maxBandDp = ((PDF_MAX_SINGLE_PAGE_HEIGHT_PT - topMarginPt - bottomMarginPt) / scalePtPerDp)
            .toInt()
            .coerceAtLeast(100)
        if (raster.height <= maxBandDp) {
            val fitHeight = (topMarginPt + bottomMarginPt + raster.height * scalePtPerDp).coerceAtLeast(120f)
            return listOf(
                ResolvedPdfPage(
                    pageNumber = 1,
                    totalPages = 1,
                    topDp = 0,
                    endDp = raster.height,
                    pageWidthPt = pageWidthPt,
                    pageHeightPt = fitHeight,
                )
            )
        }
        val ends = pageEndsOf(raster, maxBandDp, isDark)
        var top = 0
        return ends.mapIndexed { index, end ->
            val bandHeightPt = (topMarginPt + bottomMarginPt + (end - top) * scalePtPerDp).coerceAtLeast(120f)
            val resolved = ResolvedPdfPage(
                pageNumber = index + 1,
                totalPages = ends.size,
                topDp = top,
                endDp = end,
                pageWidthPt = pageWidthPt,
                pageHeightPt = bandHeightPt,
            )
            top = end
            resolved
        }
    }

    val ends = pageEndsOf(raster, bandHeightDp, isDark)
    var top = 0
    val all = ends.mapIndexed { index, end ->
        val resolved = ResolvedPdfPage(
            pageNumber = index + 1,
            totalPages = ends.size,
            topDp = top,
            endDp = end,
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
        )
        top = end
        resolved
    }
    val filter = selectedPages?.toSet() ?: return all
    return all.filter { it.pageNumber in filter }
}

private const val KEY_EXPORT_THEME = "export_theme"
private const val KEY_EXPORT_TEXT_SCALE = "export_text_scale"
private const val KEY_EXPORT_EXPAND_SECTIONS = "export_expand_sections"
private const val KEY_EXPORT_PDF_PAPER = "export_pdf_paper"
private const val KEY_EXPORT_PDF_CUSTOM_WIDTH_MM = "export_pdf_custom_width_mm"
private const val KEY_EXPORT_PDF_CUSTOM_HEIGHT_MM = "export_pdf_custom_height_mm"
private const val KEY_EXPORT_PDF_CUSTOM_UNIT = "export_pdf_custom_unit"
private const val KEY_EXPORT_PDF_ORIENTATION = "export_pdf_orientation"
private const val KEY_EXPORT_PDF_MARGINS = "export_pdf_margins"
private const val KEY_EXPORT_PDF_PAGINATION = "export_pdf_pagination"
private const val KEY_EXPORT_PDF_HEADER_TITLE = "export_pdf_header_title"
private const val KEY_EXPORT_PDF_PAGE_NUMBERS = "export_pdf_page_numbers"
private const val KEY_EXPORT_JPG_WIDTH = "export_jpg_width"
private const val KEY_EXPORT_JPG_CUSTOM_WIDTH_PX = "export_jpg_custom_width_px"
private const val KEY_EXPORT_JPG_PADDING = "export_jpg_padding"
private const val KEY_EXPORT_JPG_QUALITY = "export_jpg_quality"

class NoteExportPreferences(private val settings: DeviceSettings) {

    fun load(format: NoteExportFormat): NoteExportOptions {
        val theme = enumValueOr(settings.string(KEY_EXPORT_THEME), ExportTheme.Light)
        val textScale = settings.float(KEY_EXPORT_TEXT_SCALE)
            ?.takeIf { !it.isNaN() }
            ?.coerceIn(EXPORT_TEXT_SCALE_RANGE)
            ?: 1.0f
        val expandSections = settings.boolean(KEY_EXPORT_EXPAND_SECTIONS) ?: false
        val paper = enumValueOr(settings.string(KEY_EXPORT_PDF_PAPER), PdfPaperSize.A4)
        val customPdfWidthMm = settings.float(KEY_EXPORT_PDF_CUSTOM_WIDTH_MM)
            ?.takeIf { !it.isNaN() }
            ?.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE)
            ?: 210f
        val customPdfHeightMm = settings.float(KEY_EXPORT_PDF_CUSTOM_HEIGHT_MM)
            ?.takeIf { !it.isNaN() }
            ?.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE)
            ?: 297f
        val customPdfUnit = enumValueOr(settings.string(KEY_EXPORT_PDF_CUSTOM_UNIT), PdfSizeUnit.Mm)
        val orientation = enumValueOr(settings.string(KEY_EXPORT_PDF_ORIENTATION), PdfOrientation.Portrait)
        val margins = enumValueOr(settings.string(KEY_EXPORT_PDF_MARGINS), PdfMarginPreset.Normal)
        val pagination = enumValueOr(settings.string(KEY_EXPORT_PDF_PAGINATION), PdfPagination.Paged)
        val headerTitle = settings.boolean(KEY_EXPORT_PDF_HEADER_TITLE) ?: false
        val pageNumbers = settings.boolean(KEY_EXPORT_PDF_PAGE_NUMBERS) ?: false
        val jpgWidth = enumValueOr(settings.string(KEY_EXPORT_JPG_WIDTH), JpgWidthPreset.Compact)
        val customJpgWidthPx = (settings.int(KEY_EXPORT_JPG_CUSTOM_WIDTH_PX) ?: 1080)
            .coerceIn(EXPORT_JPG_CUSTOM_WIDTH_RANGE)
        val jpgPadding = enumValueOr(settings.string(KEY_EXPORT_JPG_PADDING), JpgPaddingPreset.Normal)
        val jpgQuality = (settings.int(KEY_EXPORT_JPG_QUALITY) ?: 90).coerceIn(EXPORT_JPG_QUALITY_RANGE)
        return NoteExportOptions(
            format = format,
            theme = theme,
            textScale = textScale,
            expandCollapsedSections = expandSections,
            paperSize = paper,
            customPdfWidthMm = customPdfWidthMm,
            customPdfHeightMm = customPdfHeightMm,
            customPdfUnit = customPdfUnit,
            orientation = orientation,
            margins = margins,
            pagination = pagination,
            pageRangeText = "",
            showHeaderTitle = headerTitle,
            showPageNumbers = pageNumbers,
            jpgWidth = jpgWidth,
            customJpgWidthPx = customJpgWidthPx,
            jpgPadding = jpgPadding,
            jpgQuality = jpgQuality,
        )
    }

    fun save(options: NoteExportOptions) {
        settings.setString(KEY_EXPORT_THEME, options.theme.name)
        settings.setFloat(KEY_EXPORT_TEXT_SCALE, options.textScale.coerceIn(EXPORT_TEXT_SCALE_RANGE))
        settings.setBoolean(KEY_EXPORT_EXPAND_SECTIONS, options.expandCollapsedSections)
        settings.setString(KEY_EXPORT_PDF_PAPER, options.paperSize.name)
        settings.setFloat(KEY_EXPORT_PDF_CUSTOM_WIDTH_MM, options.customPdfWidthMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE))
        settings.setFloat(KEY_EXPORT_PDF_CUSTOM_HEIGHT_MM, options.customPdfHeightMm.coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE))
        settings.setString(KEY_EXPORT_PDF_CUSTOM_UNIT, options.customPdfUnit.name)
        settings.setString(KEY_EXPORT_PDF_ORIENTATION, options.orientation.name)
        settings.setString(KEY_EXPORT_PDF_MARGINS, options.margins.name)
        settings.setString(KEY_EXPORT_PDF_PAGINATION, options.pagination.name)
        settings.setBoolean(KEY_EXPORT_PDF_HEADER_TITLE, options.showHeaderTitle)
        settings.setBoolean(KEY_EXPORT_PDF_PAGE_NUMBERS, options.showPageNumbers)
        settings.setString(KEY_EXPORT_JPG_WIDTH, options.jpgWidth.name)
        settings.setInt(KEY_EXPORT_JPG_CUSTOM_WIDTH_PX, options.customJpgWidthPx.coerceIn(EXPORT_JPG_CUSTOM_WIDTH_RANGE))
        settings.setString(KEY_EXPORT_JPG_PADDING, options.jpgPadding.name)
        settings.setInt(KEY_EXPORT_JPG_QUALITY, options.jpgQuality.coerceIn(EXPORT_JPG_QUALITY_RANGE))
    }

    private inline fun <reified T : Enum<T>> enumValueOr(raw: String?, default: T): T =
        if (raw == null) default else enumValues<T>().firstOrNull { it.name == raw } ?: default
}
