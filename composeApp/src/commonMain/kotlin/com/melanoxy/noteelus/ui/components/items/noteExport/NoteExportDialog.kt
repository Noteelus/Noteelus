package com.melanoxy.noteelus.ui.components.items.noteExport

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melanoxy.noteelus.ui.components.NoteExportDialogState
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Mail
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.EXPORT_JPG_CUSTOM_WIDTH_RANGE
import com.melanoxy.noteelus.ui.screens.composition.EXPORT_JPG_QUALITY_RANGE
import com.melanoxy.noteelus.ui.screens.composition.EXPORT_PDF_CUSTOM_IN_RANGE
import com.melanoxy.noteelus.ui.screens.composition.EXPORT_PDF_CUSTOM_MM_RANGE
import com.melanoxy.noteelus.ui.screens.composition.EXPORT_TEXT_SCALE_RANGE
import com.melanoxy.noteelus.ui.screens.composition.ExportTheme
import com.melanoxy.noteelus.ui.screens.composition.JpgPaddingPreset
import com.melanoxy.noteelus.ui.screens.composition.JpgWidthPreset
import com.melanoxy.noteelus.ui.screens.composition.MM_PER_INCH
import com.melanoxy.noteelus.ui.screens.composition.NoteExportFormat
import com.melanoxy.noteelus.ui.screens.composition.NoteExportOptions
import com.melanoxy.noteelus.ui.screens.composition.NoteRaster
import com.melanoxy.noteelus.ui.screens.composition.PdfMarginPreset
import com.melanoxy.noteelus.ui.screens.composition.PdfOrientation
import com.melanoxy.noteelus.ui.screens.composition.PdfPageSpec
import com.melanoxy.noteelus.ui.screens.composition.PdfPagination
import com.melanoxy.noteelus.ui.screens.composition.PdfPaperSize
import com.melanoxy.noteelus.ui.screens.composition.PdfSizeUnit
import com.melanoxy.noteelus.ui.screens.composition.ResolvedPdfPage
import com.melanoxy.noteelus.ui.screens.composition.imageBitmapOf
import com.melanoxy.noteelus.ui.screens.settings.SettingsAction
import com.melanoxy.noteelus.ui.screens.settings.SettingsCard
import com.melanoxy.noteelus.ui.screens.settings.SettingsRow
import com.melanoxy.noteelus.ui.screens.settings.SettingsSectionHeader
import com.melanoxy.noteelus.ui.screens.settings.SettingsSegmented
import com.melanoxy.noteelus.ui.screens.settings.SettingsSlider
import com.melanoxy.noteelus.ui.screens.settings.SettingsSwitchRow
import com.melanoxy.noteelus.ui.screens.settings.driveSizeText
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_dialog_close
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.export_dialog_a11y_zoom_in
import noteelus.composeapp.generated.resources.export_dialog_a11y_zoom_out
import noteelus.composeapp.generated.resources.export_dialog_a11y_zoom_reset
import noteelus.composeapp.generated.resources.export_dialog_custom_height
import noteelus.composeapp.generated.resources.export_dialog_custom_pdf_invalid_in
import noteelus.composeapp.generated.resources.export_dialog_custom_pdf_invalid_mm
import noteelus.composeapp.generated.resources.export_dialog_custom_width
import noteelus.composeapp.generated.resources.export_dialog_expand_sections
import noteelus.composeapp.generated.resources.export_dialog_export_jpg
import noteelus.composeapp.generated.resources.export_dialog_export_pdf
import noteelus.composeapp.generated.resources.export_dialog_exporting
import noteelus.composeapp.generated.resources.export_dialog_format_jpg
import noteelus.composeapp.generated.resources.export_dialog_format_pdf
import noteelus.composeapp.generated.resources.export_dialog_header_title
import noteelus.composeapp.generated.resources.export_dialog_jpg_custom_invalid
import noteelus.composeapp.generated.resources.export_dialog_jpg_padding
import noteelus.composeapp.generated.resources.export_dialog_jpg_quality
import noteelus.composeapp.generated.resources.export_dialog_jpg_width
import noteelus.composeapp.generated.resources.export_dialog_jpg_width_compact
import noteelus.composeapp.generated.resources.export_dialog_jpg_width_custom
import noteelus.composeapp.generated.resources.export_dialog_jpg_width_standard
import noteelus.composeapp.generated.resources.export_dialog_jpg_width_wide
import noteelus.composeapp.generated.resources.export_dialog_margins
import noteelus.composeapp.generated.resources.export_dialog_margins_narrow
import noteelus.composeapp.generated.resources.export_dialog_margins_none
import noteelus.composeapp.generated.resources.export_dialog_margins_normal
import noteelus.composeapp.generated.resources.export_dialog_margins_wide
import noteelus.composeapp.generated.resources.export_dialog_orientation
import noteelus.composeapp.generated.resources.export_dialog_orientation_landscape
import noteelus.composeapp.generated.resources.export_dialog_orientation_portrait
import noteelus.composeapp.generated.resources.export_dialog_page_caption
import noteelus.composeapp.generated.resources.export_dialog_page_numbers
import noteelus.composeapp.generated.resources.export_dialog_pages_all
import noteelus.composeapp.generated.resources.export_dialog_pages_custom
import noteelus.composeapp.generated.resources.export_dialog_pages_hint
import noteelus.composeapp.generated.resources.export_dialog_pages_invalid
import noteelus.composeapp.generated.resources.export_dialog_pagination
import noteelus.composeapp.generated.resources.export_dialog_pagination_paged
import noteelus.composeapp.generated.resources.export_dialog_pagination_single
import noteelus.composeapp.generated.resources.export_dialog_paper_a4
import noteelus.composeapp.generated.resources.export_dialog_paper_a5
import noteelus.composeapp.generated.resources.export_dialog_paper_custom
import noteelus.composeapp.generated.resources.export_dialog_paper_letter
import noteelus.composeapp.generated.resources.export_dialog_paper_size
import noteelus.composeapp.generated.resources.export_dialog_unit_in
import noteelus.composeapp.generated.resources.export_dialog_unit_mm
import noteelus.composeapp.generated.resources.export_dialog_preview_failed
import noteelus.composeapp.generated.resources.export_dialog_preview_loading
import noteelus.composeapp.generated.resources.export_dialog_preview_retry
import noteelus.composeapp.generated.resources.export_dialog_preview_updating
import noteelus.composeapp.generated.resources.export_dialog_reset
import noteelus.composeapp.generated.resources.export_dialog_send_email
import noteelus.composeapp.generated.resources.export_dialog_scale
import noteelus.composeapp.generated.resources.export_dialog_section_appearance
import noteelus.composeapp.generated.resources.export_dialog_section_format
import noteelus.composeapp.generated.resources.export_dialog_section_header_footer
import noteelus.composeapp.generated.resources.export_dialog_section_image
import noteelus.composeapp.generated.resources.export_dialog_section_layout
import noteelus.composeapp.generated.resources.export_dialog_section_pages
import noteelus.composeapp.generated.resources.export_dialog_single_page_caption
import noteelus.composeapp.generated.resources.export_dialog_summary_image
import noteelus.composeapp.generated.resources.export_dialog_summary_image_sized
import noteelus.composeapp.generated.resources.export_dialog_summary_pages_many
import noteelus.composeapp.generated.resources.export_dialog_summary_pages_one
import noteelus.composeapp.generated.resources.export_dialog_summary_pages_selected
import noteelus.composeapp.generated.resources.export_dialog_tab_preview
import noteelus.composeapp.generated.resources.export_dialog_tab_settings
import noteelus.composeapp.generated.resources.export_dialog_theme
import noteelus.composeapp.generated.resources.export_dialog_theme_dark
import noteelus.composeapp.generated.resources.export_dialog_theme_light
import noteelus.composeapp.generated.resources.export_dialog_title_jpg
import noteelus.composeapp.generated.resources.export_dialog_title_pdf
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val DialogCornerRadius = 12.dp
private val ButtonCornerRadius = 8.dp
private val SidebarWidth = 328.dp
private const val PREVIEW_ZOOM_MIN = 0.75f
private const val PREVIEW_ZOOM_MAX = 1.50f
private const val PREVIEW_ZOOM_STEP = 0.25f
private const val MAX_JPG_PREVIEW_CHUNK_PX = 1536

@Composable
fun NoteExportDialog(
    state: NoteExportDialogState,
    onUpdateOptions: ((NoteExportOptions) -> NoteExportOptions) -> Unit,
    onResetOptions: () -> Unit,
    onRetryPreview: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onEmail: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val windowWidth = with(density) { containerSize.width.toDp() }
    val windowHeight = with(density) { containerSize.height.toDp() }
    val isWide = windowWidth >= 720.dp
    val dialogWidth = if (isWide) min(windowWidth * 0.92f, 960.dp) else windowWidth * 0.96f
    val dialogHeight = if (isWide) min(windowHeight * 0.88f, 760.dp) else windowHeight * 0.92f

    Dialog(
        onDismissRequest = { if (!state.isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            NoteExportDialogCard(
                state = state,
                isWide = isWide,
                dialogWidth = dialogWidth,
                dialogHeight = dialogHeight,
                onUpdateOptions = onUpdateOptions,
                onResetOptions = onResetOptions,
                onRetryPreview = onRetryPreview,
                onConfirm = onConfirm,
                onDismiss = onDismiss,
                onEmail = onEmail,
            )
        }
    }
}

@Composable
internal fun NoteExportDialogCard(
    state: NoteExportDialogState,
    isWide: Boolean,
    dialogWidth: Dp,
    dialogHeight: Dp,
    onUpdateOptions: ((NoteExportOptions) -> NoteExportOptions) -> Unit,
    onResetOptions: () -> Unit,
    onRetryPreview: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onEmail: (() -> Unit)? = null,
) {
    var previewZoom by remember { mutableFloatStateOf(1.0f) }
    var compactTabIndex by remember { mutableIntStateOf(0) }
    var customInputInvalid by remember { mutableStateOf(false) }
    var resetEpoch by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.options.format, state.options.paperSize, state.options.jpgWidth) {
        if ((state.options.format == NoteExportFormat.Pdf && state.options.paperSize != PdfPaperSize.Custom) ||
            (state.options.format == NoteExportFormat.Jpg && state.options.jpgWidth != JpgWidthPreset.Custom)
        ) {
            customInputInvalid = false
        }
    }

    Card(
        modifier = Modifier
            .width(dialogWidth)
            .height(dialogHeight),
        shape = RoundedCornerShape(DialogCornerRadius),
        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
        colors = CardDefaults.cardColors(containerColor = Notee.colors.dialogBg),
        border = BorderStroke(1.dp, Notee.colors.menuBorder),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExportDialogHeader(
                state = state,
                onDismiss = { if (!state.isExporting) onDismiss() },
            )
            HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)

            if (isWide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    ExportPreviewCanvas(
                        state = state,
                        zoom = previewZoom,
                        onZoomChange = { previewZoom = it.coerceIn(PREVIEW_ZOOM_MIN, PREVIEW_ZOOM_MAX) },
                        onRetry = onRetryPreview,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    VerticalDivider(thickness = 1.dp, color = Notee.colors.divider)
                    ExportSettingsPanel(
                        state = state,
                        resetEpoch = resetEpoch,
                        onUpdateOptions = onUpdateOptions,
                        onCustomInputInvalidChange = { customInputInvalid = it },
                        modifier = Modifier
                            .width(SidebarWidth)
                            .fillMaxHeight(),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Notee.colors.windowBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.export_dialog_tab_preview),
                                stringResource(Res.string.export_dialog_tab_settings),
                            ),
                            selectedIndex = compactTabIndex,
                            onSelect = { compactTabIndex = it },
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
                    if (compactTabIndex == 0) {
                        ExportPreviewCanvas(
                            state = state,
                            zoom = previewZoom,
                            onZoomChange = { previewZoom = it.coerceIn(PREVIEW_ZOOM_MIN, PREVIEW_ZOOM_MAX) },
                            onRetry = onRetryPreview,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        ExportSettingsPanel(
                            state = state,
                            resetEpoch = resetEpoch,
                            onUpdateOptions = onUpdateOptions,
                            onCustomInputInvalidChange = { customInputInvalid = it },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Notee.colors.divider)
            ExportDialogFooter(
                state = state,
                isWide = isWide,
                customInputInvalid = customInputInvalid,
                onResetOptions = {
                    customInputInvalid = false
                    resetEpoch++
                    onResetOptions()
                },
                onDismiss = { if (!state.isExporting) onDismiss() },
                onConfirm = onConfirm,
                onEmail = onEmail,
            )
        }
    }
}

@Composable
private fun ExportDialogHeader(
    state: NoteExportDialogState,
    onDismiss: () -> Unit,
) {
    val isPdf = state.options.format == NoteExportFormat.Pdf
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPdf) ActionbarIconPack.FileTypePdf else ActionbarIconPack.FileTypeJpg,
            contentDescription = null,
            tint = Notee.colors.accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(9.dp))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(
                    if (isPdf) Res.string.export_dialog_title_pdf else Res.string.export_dialog_title_jpg
                ),
                style = NoteeStyle().copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${state.fileBaseName}.${state.options.format.extension}",
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Notee.colors.textMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        ExportCloseButton(
            enabled = !state.isExporting,
            onClick = onDismiss,
        )
    }
}

@Composable
private fun ExportCloseButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isHovered && enabled) Notee.colors.menuLit else Color.Transparent)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .hoverable(interactionSource)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = NoteeIconPack.X,
            contentDescription = stringResource(Res.string.a11y_dialog_close),
            tint = Notee.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun ExportPreviewCanvas(
    state: NoteExportDialogState,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = exportSummaryText(state)
    BoxWithConstraints(
        modifier = modifier.background(Notee.colors.screenBg),
    ) {
        val availableWidth = maxWidth
        val raster = state.raster
        when {
            raster == null && state.previewFailed -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.export_dialog_preview_failed),
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            color = Notee.colors.textMuted,
                        ),
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(ButtonCornerRadius),
                        border = BorderStroke(1.dp, Notee.colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Notee.colors.dialogBg,
                            contentColor = Notee.colors.text,
                        ),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Text(
                            text = stringResource(Res.string.export_dialog_preview_retry),
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
            raster == null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = Notee.colors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(Res.string.export_dialog_preview_loading),
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            color = Notee.colors.textMuted,
                        ),
                    )
                }
            }
            else -> {
                val previewAlpha = if (state.isRendering) 0.65f else 1f
                if (state.options.format == NoteExportFormat.Pdf && state.pdfSpec != null) {
                    val baseWidth = min((availableWidth - 40.dp).coerceAtLeast(180.dp), 420.dp)
                    val paperWidth = (baseWidth * zoom).coerceAtLeast(180.dp)
                    val hScroll = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(previewAlpha)
                            .horizontalScroll(hScroll),
                    ) {
                        val contentWidth = maxOf(availableWidth, paperWidth + 40.dp)
                        LazyColumn(
                            modifier = Modifier
                                .width(contentWidth)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(top = 20.dp, bottom = 68.dp, start = 20.dp, end = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            items(
                                items = state.resolvedPdfPages,
                                key = { "${it.pageNumber}_${it.topDp}_${it.endDp}_${it.pageWidthPt}_${it.pageHeightPt}" },
                            ) { page ->
                                PdfPreviewSheet(
                                    raster = raster,
                                    page = page,
                                    spec = state.pdfSpec,
                                    paperWidth = paperWidth,
                                    isSinglePageMode = state.options.pagination == PdfPagination.SinglePage,
                                )
                            }
                        }
                    }
                } else {
                    val baseWidth = min((availableWidth - 40.dp).coerceAtLeast(180.dp), 460.dp)
                    val imageWidth = (baseWidth * zoom).coerceAtLeast(180.dp)
                    val hScroll = rememberScrollState()
                    val vScroll = rememberScrollState()
                    val chunks = remember(raster) { sliceRasterChunks(raster) }
                    val cardBg = Color(raster.pixels.firstOrNull() ?: 0xFFFFFFFF.toInt())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(previewAlpha)
                            .verticalScroll(vScroll)
                            .horizontalScroll(hScroll),
                    ) {
                        val contentWidth = maxOf(availableWidth, imageWidth + 40.dp)
                        Box(
                            modifier = Modifier
                                .width(contentWidth)
                                .padding(top = 20.dp, bottom = 68.dp, start = 20.dp, end = 20.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(imageWidth)
                                    .shadow(4.dp, RoundedCornerShape(4.dp))
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(cardBg)
                                    .border(0.5.dp, Notee.colors.border, RoundedCornerShape(4.dp)),
                            ) {
                                chunks.forEach { chunk ->
                                    val bitmap = remember(raster, chunk.topPx, chunk.heightPx) {
                                        val part = raster.pixels.copyOfRange(
                                            chunk.topPx * raster.width,
                                            (chunk.topPx + chunk.heightPx) * raster.width,
                                        )
                                        imageBitmapOf(part, raster.width, chunk.heightPx)
                                    }
                                    val chunkHeight = imageWidth * (chunk.heightPx.toFloat() / raster.width.toFloat())
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(chunkHeight),
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.isRendering) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .shadow(2.dp, RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .background(Notee.colors.dialogBg)
                            .border(0.5.dp, Notee.colors.border, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CircularProgressIndicator(
                            color = Notee.colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = stringResource(Res.string.export_dialog_preview_updating),
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                        )
                    }
                }

                PreviewFloatingToolbar(
                    zoom = zoom,
                    summary = summary,
                    onZoomChange = onZoomChange,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                )
            }
        }
    }
}

private data class RasterChunk(val topPx: Int, val heightPx: Int)

private fun sliceRasterChunks(raster: NoteRaster): List<RasterChunk> {
    val result = mutableListOf<RasterChunk>()
    var top = 0
    while (top < raster.height) {
        val h = minOf(MAX_JPG_PREVIEW_CHUNK_PX, raster.height - top)
        result += RasterChunk(top, h)
        top += h
    }
    return result
}

@Composable
private fun PdfPreviewSheet(
    raster: NoteRaster,
    page: ResolvedPdfPage,
    spec: PdfPageSpec,
    paperWidth: Dp,
    isSinglePageMode: Boolean,
) {
    val aspectRatio = (page.pageWidthPt / page.pageHeightPt).coerceIn(0.05f, 4f)
    val paperHeight = paperWidth / aspectRatio
    val sideMargin = paperWidth * (spec.sideMarginPt / page.pageWidthPt)
    val topMargin = paperHeight * (spec.topMarginPt / page.pageHeightPt)
    val bottomMargin = paperHeight * (spec.bottomMarginPt / page.pageHeightPt)
    val contentWidth = (paperWidth - sideMargin * 2).coerceAtLeast(16.dp)
    val bandHeightPx = (page.endDp - page.topDp).coerceAtLeast(1)
    val bandHeightDp = contentWidth * (bandHeightPx.toFloat() / raster.width.toFloat())
    val printableHeight = (paperHeight - topMargin - bottomMargin).coerceAtLeast(16.dp)
    val drawnBandHeight = min(bandHeightDp, printableHeight)

    val bitmap = remember(raster, page.topDp, page.endDp) {
        val part = raster.pixels.copyOfRange(page.topDp * raster.width, page.endDp * raster.width)
        imageBitmapOf(part, raster.width, bandHeightPx)
    }

    val paperBg = Color(spec.backgroundColorArgb or (0xFF shl 24))
    val marginTextColor = Color(spec.headerFooterColorArgb or (0xFF shl 24))
    val marginFontSp = (8.5f * (paperWidth.value / page.pageWidthPt)).coerceIn(5.5f, 13f).sp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .width(paperWidth)
                .height(paperHeight)
                .shadow(4.dp, RoundedCornerShape(3.dp))
                .clip(RoundedCornerShape(3.dp))
                .background(paperBg)
                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(3.dp)),
        ) {
            if (!spec.headerTitle.isNullOrBlank() && topMargin > 6.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(topMargin)
                        .padding(horizontal = sideMargin),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = spec.headerTitle,
                        style = NoteeStyle().copy(
                            fontSize = marginFontSp,
                            color = marginTextColor,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(start = sideMargin, end = sideMargin, top = topMargin, bottom = bottomMargin)
                    .fillMaxSize(),
                contentAlignment = Alignment.TopStart,
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(drawnBandHeight),
                )
            }

            if (spec.showPageNumbers && bottomMargin > 6.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomMargin)
                        .padding(horizontal = sideMargin),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${page.pageNumber} / ${page.totalPages}",
                        style = NoteeStyle().copy(
                            fontSize = marginFontSp,
                            color = marginTextColor,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Text(
            text = if (isSinglePageMode && page.totalPages == 1) {
                stringResource(Res.string.export_dialog_single_page_caption)
            } else {
                stringResource(Res.string.export_dialog_page_caption, page.pageNumber, page.totalPages)
            },
            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
        )
    }
}

@Composable
private fun PreviewFloatingToolbar(
    zoom: Float,
    summary: String,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zoomOutDesc = stringResource(Res.string.export_dialog_a11y_zoom_out)
    val zoomInDesc = stringResource(Res.string.export_dialog_a11y_zoom_in)
    val zoomResetDesc = stringResource(Res.string.export_dialog_a11y_zoom_reset)
    val zoomPercent = "${(zoom * 100f).roundToInt()}%"

    Row(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .background(Notee.colors.dialogBg)
            .border(0.5.dp, Notee.colors.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ZoomPillButton(
            label = "−",
            description = zoomOutDesc,
            enabled = zoom > PREVIEW_ZOOM_MIN + 0.01f,
            onClick = { onZoomChange(zoom - PREVIEW_ZOOM_STEP) },
        )
        Text(
            text = zoomPercent,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Notee.colors.text,
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { contentDescription = zoomResetDesc }
                .clickable(role = Role.Button) { onZoomChange(1.0f) }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
        ZoomPillButton(
            label = "+",
            description = zoomInDesc,
            enabled = zoom < PREVIEW_ZOOM_MAX - 0.01f,
            onClick = { onZoomChange(zoom + PREVIEW_ZOOM_STEP) },
        )
        if (summary.isNotEmpty()) {
            Box(
                Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(Notee.colors.divider),
            )
            Text(
                text = summary,
                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun ZoomPillButton(
    label: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = NoteeStyle().copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) Notee.colors.text else Notee.colors.textHint,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun ExportSettingsPanel(
    state: NoteExportDialogState,
    resetEpoch: Int,
    onUpdateOptions: ((NoteExportOptions) -> NoteExportOptions) -> Unit,
    onCustomInputInvalidChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = state.options
    val scrollState = rememberScrollState()
    var customPagesMode by remember(state.open.bufferId, resetEpoch) {
        mutableStateOf(options.pageRangeText.isNotBlank())
    }
    var customWText by remember(state.open.bufferId, options.customPdfUnit, resetEpoch) {
        mutableStateOf(formatPdfDim(options.customPdfWidthMm, options.customPdfUnit))
    }
    var customHText by remember(state.open.bufferId, options.customPdfUnit, resetEpoch) {
        mutableStateOf(formatPdfDim(options.customPdfHeightMm, options.customPdfUnit))
    }
    var customPdfWInvalid by remember(state.open.bufferId, options.customPdfUnit, resetEpoch) {
        mutableStateOf(false)
    }
    var customPdfHInvalid by remember(state.open.bufferId, options.customPdfUnit, resetEpoch) {
        mutableStateOf(false)
    }
    var customJpgWText by remember(state.open.bufferId, resetEpoch) {
        mutableStateOf(options.customJpgWidthPx.toString())
    }
    var customJpgWInvalid by remember(state.open.bufferId, resetEpoch) {
        mutableStateOf(false)
    }

    LaunchedEffect(
        options.format,
        options.paperSize,
        options.jpgWidth,
        customPdfWInvalid,
        customPdfHInvalid,
        customJpgWInvalid,
    ) {
        val invalid = when (options.format) {
            NoteExportFormat.Pdf -> options.paperSize == PdfPaperSize.Custom && (customPdfWInvalid || customPdfHInvalid)
            NoteExportFormat.Jpg -> options.jpgWidth == JpgWidthPreset.Custom && customJpgWInvalid
        }
        onCustomInputInvalidChange(invalid)
    }

    Column(
        modifier = modifier
            .background(Notee.colors.windowBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        SettingsSectionHeader(stringResource(Res.string.export_dialog_section_format))
        SettingsCard(
            {
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    SettingsSegmented(
                        options = listOf(
                            stringResource(Res.string.export_dialog_format_pdf),
                            stringResource(Res.string.export_dialog_format_jpg),
                        ),
                        selectedIndex = if (options.format == NoteExportFormat.Pdf) 0 else 1,
                        onSelect = { idx ->
                            val chosen = if (idx == 0) NoteExportFormat.Pdf else NoteExportFormat.Jpg
                            onUpdateOptions { it.copy(format = chosen) }
                        },
                    )
                }
            },
        )

        if (options.format == NoteExportFormat.Pdf) {
            SettingsSectionHeader(stringResource(Res.string.export_dialog_section_layout))
            SettingsCard(
                {
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_pagination),
                        below = {
                            SettingsSegmented(
                                options = listOf(
                                    stringResource(Res.string.export_dialog_pagination_paged),
                                    stringResource(Res.string.export_dialog_pagination_single),
                                ),
                                selectedIndex = if (options.pagination == PdfPagination.Paged) 0 else 1,
                                onSelect = { idx ->
                                    val chosen = if (idx == 0) PdfPagination.Paged else PdfPagination.SinglePage
                                    onUpdateOptions { it.copy(pagination = chosen) }
                                },
                            )
                        },
                    )
                },
                {
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_paper_size),
                        below = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSegmented(
                                    options = listOf(
                                        stringResource(Res.string.export_dialog_paper_a4),
                                        stringResource(Res.string.export_dialog_paper_letter),
                                        stringResource(Res.string.export_dialog_paper_a5),
                                        stringResource(Res.string.export_dialog_paper_custom),
                                    ),
                                    selectedIndex = PdfPaperSize.entries.indexOf(options.paperSize),
                                    onSelect = { idx ->
                                        onUpdateOptions { it.copy(paperSize = PdfPaperSize.entries[idx]) }
                                    },
                                    weights = listOf(0.8f, 1.1f, 0.8f, 1.15f),
                                )
                                if (options.paperSize == PdfPaperSize.Custom) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CompactDimensionField(
                                            value = customWText,
                                            label = stringResource(Res.string.export_dialog_custom_width),
                                            isError = customPdfWInvalid,
                                            onValueChange = { typed ->
                                                customWText = typed
                                                val parsed = parsePdfDimMm(typed, options.customPdfUnit)
                                                customPdfWInvalid = parsed == null
                                                if (parsed != null) {
                                                    onUpdateOptions { it.copy(customPdfWidthMm = parsed) }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(
                                            modifier = Modifier.height(28.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "×",
                                                style = NoteeStyle().copy(
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Notee.colors.textMuted,
                                                ),
                                            )
                                        }
                                        CompactDimensionField(
                                            value = customHText,
                                            label = stringResource(Res.string.export_dialog_custom_height),
                                            isError = customPdfHInvalid,
                                            onValueChange = { typed ->
                                                customHText = typed
                                                val parsed = parsePdfDimMm(typed, options.customPdfUnit)
                                                customPdfHInvalid = parsed == null
                                                if (parsed != null) {
                                                    onUpdateOptions { it.copy(customPdfHeightMm = parsed) }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        SettingsSegmented(
                                            options = listOf(
                                                stringResource(Res.string.export_dialog_unit_mm),
                                                stringResource(Res.string.export_dialog_unit_in),
                                            ),
                                            selectedIndex = if (options.customPdfUnit == PdfSizeUnit.Mm) 0 else 1,
                                            onSelect = { idx ->
                                                val chosen = if (idx == 0) PdfSizeUnit.Mm else PdfSizeUnit.Inches
                                                if (chosen != options.customPdfUnit) {
                                                    customPdfWInvalid = false
                                                    customPdfHInvalid = false
                                                    onUpdateOptions { it.copy(customPdfUnit = chosen) }
                                                }
                                            },
                                            fillsWidth = false,
                                        )
                                    }
                                    if (customPdfWInvalid || customPdfHInvalid) {
                                        Text(
                                            text = stringResource(
                                                if (options.customPdfUnit == PdfSizeUnit.Mm) {
                                                    Res.string.export_dialog_custom_pdf_invalid_mm
                                                } else {
                                                    Res.string.export_dialog_custom_pdf_invalid_in
                                                }
                                            ),
                                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.error),
                                        )
                                    }
                                }
                            }
                        },
                    )
                },
                if (options.paperSize != PdfPaperSize.Custom) {
                    {
                        SettingsRow(
                            label = stringResource(Res.string.export_dialog_orientation),
                            below = {
                                SettingsSegmented(
                                    options = listOf(
                                        stringResource(Res.string.export_dialog_orientation_portrait),
                                        stringResource(Res.string.export_dialog_orientation_landscape),
                                    ),
                                    selectedIndex = PdfOrientation.entries.indexOf(options.orientation),
                                    onSelect = { idx ->
                                        onUpdateOptions { it.copy(orientation = PdfOrientation.entries[idx]) }
                                    },
                                )
                            },
                        )
                    }
                } else null,
                {
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_margins),
                        below = {
                            SettingsSegmented(
                                options = listOf(
                                    stringResource(Res.string.export_dialog_margins_none),
                                    stringResource(Res.string.export_dialog_margins_narrow),
                                    stringResource(Res.string.export_dialog_margins_normal),
                                    stringResource(Res.string.export_dialog_margins_wide),
                                ),
                                selectedIndex = PdfMarginPreset.entries.indexOf(options.margins),
                                onSelect = { idx ->
                                    onUpdateOptions { it.copy(margins = PdfMarginPreset.entries[idx]) }
                                },
                            )
                        },
                    )
                },
            )

            if (options.pagination == PdfPagination.Paged && state.totalPdfPages > 1) {
                SettingsSectionHeader(stringResource(Res.string.export_dialog_section_pages))
                SettingsCard(
                    {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsSegmented(
                                options = listOf(
                                    stringResource(Res.string.export_dialog_pages_all),
                                    stringResource(Res.string.export_dialog_pages_custom),
                                ),
                                selectedIndex = if (customPagesMode) 1 else 0,
                                onSelect = { idx ->
                                    if (idx == 0) {
                                        customPagesMode = false
                                        onUpdateOptions { it.copy(pageRangeText = "") }
                                    } else {
                                        customPagesMode = true
                                    }
                                },
                            )
                            if (customPagesMode) {
                                val borderColor = if (state.pageRangeInvalid) Notee.colors.error else Notee.colors.border
                                BasicTextField(
                                    value = options.pageRangeText,
                                    onValueChange = { typed ->
                                        onUpdateOptions { it.copy(pageRangeText = typed) }
                                    },
                                    singleLine = true,
                                    textStyle = NoteeStyle().copy(
                                        fontSize = 12.5.sp,
                                        color = Notee.colors.text,
                                    ),
                                    cursorBrush = SolidColor(Notee.colors.accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Notee.colors.insetBg)
                                        .border(1.dp, borderColor, RoundedCornerShape(7.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (options.pageRangeText.isEmpty()) {
                                                Text(
                                                    text = stringResource(Res.string.export_dialog_pages_hint),
                                                    style = NoteeStyle().copy(
                                                        fontSize = 12.5.sp,
                                                        color = Notee.colors.textMuted,
                                                    ),
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                                if (state.pageRangeInvalid) {
                                    Text(
                                        text = stringResource(Res.string.export_dialog_pages_invalid, state.totalPdfPages),
                                        style = NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            color = Notee.colors.error,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                )
            }

            SettingsSectionHeader(stringResource(Res.string.export_dialog_section_header_footer))
            SettingsCard(
                {
                    SettingsSwitchRow(
                        label = stringResource(Res.string.export_dialog_header_title),
                        checked = options.showHeaderTitle,
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(showHeaderTitle = checked) }
                        },
                    )
                },
                if (options.pagination == PdfPagination.Paged) {
                    {
                        SettingsSwitchRow(
                            label = stringResource(Res.string.export_dialog_page_numbers),
                            checked = options.showPageNumbers,
                            onCheckedChange = { checked ->
                                onUpdateOptions { it.copy(showPageNumbers = checked) }
                            },
                        )
                    }
                } else null,
            )
        } else {
            SettingsSectionHeader(stringResource(Res.string.export_dialog_section_image))
            SettingsCard(
                {
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_jpg_width),
                        below = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsSegmented(
                                    options = listOf(
                                        stringResource(Res.string.export_dialog_jpg_width_compact),
                                        stringResource(Res.string.export_dialog_jpg_width_standard),
                                        stringResource(Res.string.export_dialog_jpg_width_wide),
                                        stringResource(Res.string.export_dialog_jpg_width_custom),
                                    ),
                                    selectedIndex = JpgWidthPreset.entries.indexOf(options.jpgWidth),
                                    onSelect = { idx ->
                                        onUpdateOptions { it.copy(jpgWidth = JpgWidthPreset.entries[idx]) }
                                    },
                                    weights = listOf(0.85f, 1.0f, 1.0f, 1.15f),
                                )
                                if (options.jpgWidth == JpgWidthPreset.Custom) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CompactDimensionField(
                                            value = customJpgWText,
                                            label = null,
                                            isError = customJpgWInvalid,
                                            onValueChange = { typed ->
                                                customJpgWText = typed
                                                val parsed = typed.trim().toIntOrNull()
                                                    ?.takeIf { it in EXPORT_JPG_CUSTOM_WIDTH_RANGE }
                                                customJpgWInvalid = parsed == null
                                                if (parsed != null) {
                                                    onUpdateOptions { it.copy(customJpgWidthPx = parsed) }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "px",
                                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                                        )
                                    }
                                    if (customJpgWInvalid) {
                                        Text(
                                            text = stringResource(Res.string.export_dialog_jpg_custom_invalid),
                                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.error),
                                        )
                                    }
                                }
                            }
                        },
                    )
                },
                {
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_jpg_padding),
                        below = {
                            SettingsSegmented(
                                options = listOf(
                                    stringResource(Res.string.export_dialog_margins_none),
                                    stringResource(Res.string.export_dialog_margins_normal),
                                    stringResource(Res.string.export_dialog_margins_wide),
                                ),
                                selectedIndex = JpgPaddingPreset.entries.indexOf(options.jpgPadding),
                                onSelect = { idx ->
                                    onUpdateOptions { it.copy(jpgPadding = JpgPaddingPreset.entries[idx]) }
                                },
                            )
                        },
                    )
                },
                {
                    val qualityBadge = buildString {
                        append("${options.jpgQuality}%")
                        state.estimatedJpgBytes?.let { bytes ->
                            append(" · ~")
                            append(driveSizeText(bytes))
                        }
                    }
                    SettingsRow(
                        label = stringResource(Res.string.export_dialog_jpg_quality),
                        trailing = {
                            Text(
                                text = qualityBadge,
                                style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                            )
                        },
                        below = {
                            SettingsSlider(
                                value = options.jpgQuality.toFloat(),
                                range = EXPORT_JPG_QUALITY_RANGE.first.toFloat()..EXPORT_JPG_QUALITY_RANGE.last.toFloat(),
                                onValueChange = { raw ->
                                    val snapped = (raw / 5f).roundToInt() * 5
                                    val clamped = snapped.coerceIn(EXPORT_JPG_QUALITY_RANGE)
                                    onUpdateOptions { it.copy(jpgQuality = clamped) }
                                },
                            )
                        },
                    )
                },
            )
        }

        SettingsSectionHeader(stringResource(Res.string.export_dialog_section_appearance))
        SettingsCard(
            {
                SettingsRow(
                    label = stringResource(Res.string.export_dialog_theme),
                    below = {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.export_dialog_theme_light),
                                stringResource(Res.string.export_dialog_theme_dark),
                            ),
                            selectedIndex = if (options.theme == ExportTheme.Light) 0 else 1,
                            onSelect = { idx ->
                                val chosen = if (idx == 0) ExportTheme.Light else ExportTheme.Dark
                                onUpdateOptions { it.copy(theme = chosen) }
                            },
                            dots = listOf(Color.White, Color(0xFF16171A)),
                        )
                    },
                )
            },
            {
                val scalePercent = "${(options.textScale * 100f).roundToInt()}%"
                SettingsRow(
                    label = stringResource(Res.string.export_dialog_scale),
                    trailing = {
                        Text(
                            text = scalePercent,
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                    },
                    below = {
                        SettingsSlider(
                            value = options.textScale,
                            range = EXPORT_TEXT_SCALE_RANGE,
                            onValueChange = { raw ->
                                val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(EXPORT_TEXT_SCALE_RANGE)
                                onUpdateOptions { it.copy(textScale = snapped) }
                            },
                        )
                    },
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.export_dialog_expand_sections),
                    checked = options.expandCollapsedSections,
                    onCheckedChange = { checked ->
                        onUpdateOptions { it.copy(expandCollapsedSections = checked) }
                    },
                )
            },
        )
        Spacer(Modifier.height(10.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportDialogFooter(
    state: NoteExportDialogState,
    isWide: Boolean,
    customInputInvalid: Boolean,
    onResetOptions: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onEmail: (() -> Unit)? = null,
) {
    val summary = exportSummaryText(state)
    val canReset = !state.options.isDefaultForFormat() && !state.isExporting
    val canConfirm = !state.isExporting &&
        !state.pageRangeInvalid &&
        !customInputInvalid &&
        !(state.raster == null && state.isRendering) &&
        !(state.raster == null && state.previewFailed)

    val summaryContent: @Composable (Modifier) -> Unit = { mod ->
        Row(
            modifier = mod,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (canReset) {
                SettingsAction(
                    text = stringResource(Res.string.export_dialog_reset),
                    onClick = onResetOptions,
                )
            }
        }
    }

    val buttonsContent: @Composable (Modifier) -> Unit = { mod ->
        FlowRow(
            modifier = mod,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !state.isExporting,
                modifier = Modifier
                    .heightIn(min = ButtonDefaults.MinHeight)
                    .pointerHoverIcon(if (!state.isExporting) PointerIcon.Hand else PointerIcon.Default),
                shape = RoundedCornerShape(ButtonCornerRadius),
                border = BorderStroke(1.dp, Notee.colors.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Notee.colors.dialogBg,
                    contentColor = Notee.colors.text,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Text(
                    text = stringResource(Res.string.dialog_box_dismiss_button),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                )
            }

            if (onEmail != null) {
                OutlinedButton(
                    onClick = onEmail,
                    enabled = canConfirm,
                    modifier = Modifier
                        .heightIn(min = ButtonDefaults.MinHeight)
                        .pointerHoverIcon(if (canConfirm) PointerIcon.Hand else PointerIcon.Default),
                    shape = RoundedCornerShape(ButtonCornerRadius),
                    border = BorderStroke(1.dp, Notee.colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Notee.colors.dialogBg,
                        contentColor = Notee.colors.text,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Mail,
                        contentDescription = null,
                        tint = if (canConfirm) Notee.colors.text else Notee.colors.textMuted,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.export_dialog_send_email),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (canConfirm) Notee.colors.text else Notee.colors.textMuted,
                        ),
                    )
                }
            }

            val disabledBg = if (Notee.colors.isDark) Notee.colors.border else Notee.colors.text.copy(alpha = 0.09f)
            val disabledFg = if (Notee.colors.isDark) Notee.colors.textMuted.copy(alpha = 0.78f) else Notee.colors.textMuted
            val confirmLabel = when {
                state.isExporting -> stringResource(Res.string.export_dialog_exporting)
                state.options.format == NoteExportFormat.Pdf -> stringResource(Res.string.export_dialog_export_pdf)
                else -> stringResource(Res.string.export_dialog_export_jpg)
            }
            Button(
                onClick = onConfirm,
                enabled = canConfirm,
                modifier = Modifier
                    .heightIn(min = ButtonDefaults.MinHeight)
                    .pointerHoverIcon(if (canConfirm) PointerIcon.Hand else PointerIcon.Default),
                shape = RoundedCornerShape(ButtonCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Notee.colors.accent,
                    contentColor = Notee.colors.onAccent,
                    disabledContainerColor = disabledBg,
                    disabledContentColor = disabledFg,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            ) {
                Text(
                    text = confirmLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canConfirm) Notee.colors.onAccent else disabledFg,
                    ),
                )
            }
        }
    }

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Notee.colors.headerBg)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            summaryContent(Modifier.weight(1f))
            buttonsContent(Modifier)
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Notee.colors.headerBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary.isNotEmpty() || canReset) {
                summaryContent(Modifier.fillMaxWidth())
            }
            buttonsContent(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CompactDimensionField(
    value: String,
    label: String?,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isError) Notee.colors.error else Notee.colors.border
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (label != null) {
            Text(
                text = label,
                style = NoteeStyle().copy(fontSize = 10.5.sp, color = Notee.colors.textMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = NoteeStyle().copy(
                fontSize = 12.5.sp,
                color = Notee.colors.text,
            ),
            cursorBrush = SolidColor(Notee.colors.accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Notee.colors.insetBg)
                .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

private fun formatPdfDim(mm: Float, unit: PdfSizeUnit): String = when (unit) {
    PdfSizeUnit.Mm -> {
        val tenths = (mm * 10f).roundToInt()
        if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
    }
    PdfSizeUnit.Inches -> {
        val hundredths = ((mm / MM_PER_INCH) * 100f).roundToInt()
        val whole = hundredths / 100
        val frac = hundredths % 100
        when {
            frac == 0 -> whole.toString()
            frac % 10 == 0 -> "$whole.${frac / 10}"
            else -> "$whole.${frac.toString().padStart(2, '0')}"
        }
    }
}

private fun parsePdfDimMm(raw: String, unit: PdfSizeUnit): Float? {
    val parsed = raw.trim().replace(',', '.').toFloatOrNull() ?: return null
    if (!parsed.isFinite() || parsed.isNaN()) return null
    return when (unit) {
        PdfSizeUnit.Mm -> if (parsed in EXPORT_PDF_CUSTOM_MM_RANGE) parsed else null
        PdfSizeUnit.Inches -> {
            if (parsed in EXPORT_PDF_CUSTOM_IN_RANGE) (parsed * MM_PER_INCH).coerceIn(EXPORT_PDF_CUSTOM_MM_RANGE) else null
        }
    }
}

@Composable
private fun exportSummaryText(state: NoteExportDialogState): String {
    val raster = state.raster ?: return ""
    return if (state.options.format == NoteExportFormat.Pdf) {
        val selectedCount = state.resolvedPdfPages.size
        val total = state.totalPdfPages
        when {
            total <= 0 -> ""
            state.options.pagination == PdfPagination.SinglePage ->
                if (selectedCount == 1) stringResource(Res.string.export_dialog_summary_pages_one)
                else stringResource(Res.string.export_dialog_summary_pages_many, selectedCount)
            selectedCount < total -> stringResource(Res.string.export_dialog_summary_pages_selected, selectedCount, total)
            total == 1 -> stringResource(Res.string.export_dialog_summary_pages_one)
            else -> stringResource(Res.string.export_dialog_summary_pages_many, total)
        }
    } else {
        val sizeBytes = state.estimatedJpgBytes
        if (sizeBytes != null) {
            stringResource(Res.string.export_dialog_summary_image_sized, raster.width, raster.height, driveSizeText(sizeBytes))
        } else {
            stringResource(Res.string.export_dialog_summary_image, raster.width, raster.height)
        }
    }
}
