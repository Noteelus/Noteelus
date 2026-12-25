package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Crop
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Download
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.RotateClockwise
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_adjust_backdrop
import com.melanoxy.noteelus.core.resources.comic_adjust_brightness
import com.melanoxy.noteelus.core.resources.comic_adjust_contrast
import com.melanoxy.noteelus.core.resources.comic_adjust_gamma
import com.melanoxy.noteelus.core.resources.comic_adjust_reset
import com.melanoxy.noteelus.core.resources.comic_adjust_rotate_left
import com.melanoxy.noteelus.core.resources.comic_adjust_rotate_right
import com.melanoxy.noteelus.core.resources.comic_adjust_title
import com.melanoxy.noteelus.core.resources.comic_bookmarks_empty
import com.melanoxy.noteelus.core.resources.comic_bookmarks_title
import com.melanoxy.noteelus.core.resources.comic_copy_page
import com.melanoxy.noteelus.core.resources.comic_crop_cancel
import com.melanoxy.noteelus.core.resources.comic_crop_confirm
import com.melanoxy.noteelus.core.resources.comic_crop_panel_to_note
import com.melanoxy.noteelus.core.resources.comic_double_cover_solo
import com.melanoxy.noteelus.core.resources.comic_double_shift
import com.melanoxy.noteelus.core.resources.comic_goto_page
import com.melanoxy.noteelus.core.resources.comic_grid_title
import com.melanoxy.noteelus.core.resources.comic_info_authors
import com.melanoxy.noteelus.core.resources.comic_info_empty
import com.melanoxy.noteelus.core.resources.comic_info_genre
import com.melanoxy.noteelus.core.resources.comic_info_issue
import com.melanoxy.noteelus.core.resources.comic_info_pages
import com.melanoxy.noteelus.core.resources.comic_info_publisher
import com.melanoxy.noteelus.core.resources.comic_info_series
import com.melanoxy.noteelus.core.resources.comic_info_title
import com.melanoxy.noteelus.core.resources.comic_info_year
import com.melanoxy.noteelus.core.resources.comic_insert_page_to_note
import com.melanoxy.noteelus.core.resources.comic_loupe_zoom
import com.melanoxy.noteelus.core.resources.comic_note_actions
import com.melanoxy.noteelus.core.resources.comic_save_page
import com.melanoxy.noteelus.core.resources.composition_large_close
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val POPOVER_BG = Color(0xF516181F)
private val POPOVER_BORDER = Color.White.copy(alpha = 0.14f)

/**
 * Collapsible Go To Flow filmstrip along the bottom of the reader.
 */
@Composable
internal fun ComicFilmstripDrawer(
    controller: ComicReaderController,
    modifier: Modifier = Modifier,
) {
    val cache = controller.pageCache ?: return
    val total = controller.pageCount
    if (total <= 0) return
    val listState = rememberLazyListState()

    LaunchedEffect(controller.currentPageIndex) {
        if (controller.currentPageIndex in 0 until total) {
            listState.animateScrollToItem((controller.currentPageIndex - 3).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEB161820),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        shadowElevation = 8.dp,
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        items(count = total, key = { it }) { pageIdx ->
            var thumb by remember(cache, pageIdx) { mutableStateOf<ComicPageImage?>(null) }
            LaunchedEffect(cache, pageIdx) { thumb = cache.getThumbnail(pageIdx) }
            val active = pageIdx in (controller.currentSpread?.pageIndices ?: listOf(controller.currentPageIndex))
            val isBookmarked = pageIdx in controller.bookmarks
            val shape = RoundedCornerShape(6.dp)
            Column(
                modifier = Modifier
                    .clip(shape)
                    .background(if (active) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                    .border(if (active) 1.5.dp else 1.dp, if (active) Notee.colors.accent else Color.White.copy(alpha = 0.10f), shape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { controller.goToPage(pageIdx) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 72.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1F222B)),
                    contentAlignment = Alignment.Center,
                ) {
                    val img = thumb
                    if (img != null) {
                        Image(
                            bitmap = img.picture,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (isBookmarked) {
                        Icon(
                            imageVector = ActionbarIconPack.BookmarkFilled,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(12.dp),
                        )
                    }
                }
                Text(
                    text = "${pageIdx + 1}",
                    color = if (active) Notee.colors.accent else Color.White.copy(alpha = 0.72f),
                    style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                )
            }
        }
        }
    }
}

/**
 * Full-page visual grid overlay showing thumbnails of every page in the comic.
 */
@Composable
internal fun ComicPageGridOverlay(
    controller: ComicReaderController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cache = controller.pageCache ?: return
    val total = controller.pageCount
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF50E1015))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${stringResource(Res.string.comic_grid_title)} ($total)",
                color = Color.White,
                style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.composition_large_close),
                    color = Color.White,
                    style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = FontWeight.Medium),
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 126.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(count = total, key = { it }) { pageIdx ->
                var thumb by remember(cache, pageIdx) { mutableStateOf<ComicPageImage?>(null) }
                LaunchedEffect(cache, pageIdx) { thumb = cache.getThumbnail(pageIdx) }
                val active = pageIdx == controller.currentPageIndex
                val isBookmarked = pageIdx in controller.bookmarks
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (active) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                        .border(if (active) 2.dp else 1.dp, if (active) Notee.colors.accent else Color.White.copy(alpha = 0.10f), shape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) {
                            controller.goToPage(pageIdx)
                            onClose()
                        }
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1E2028)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val img = thumb
                        if (img != null) {
                            Image(
                                bitmap = img.picture,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (isBookmarked) {
                            Icon(
                                imageVector = ActionbarIconPack.BookmarkFilled,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = "${pageIdx + 1}",
                        color = if (active) Notee.colors.accent else Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        style = NoteeStyle().copy(fontSize = SmallTextSize, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/**
 * Floating YACReader-style Image Adjustments, Backdrop, Double-Page pairing, and Loupe zoom popover.
 */
@Composable
internal fun ComicImageAdjustPopover(
    controller: ComicReaderController,
    modifier: Modifier = Modifier,
) {
    val adj = controller.adjustments
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 310.dp)
            .heightIn(max = 460.dp)
            .clip(shape)
            .background(POPOVER_BG)
            .border(1.dp, POPOVER_BORDER, shape)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.comic_adjust_title),
                color = Color.White,
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = stringResource(Res.string.comic_adjust_reset),
                color = Notee.colors.accent,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) {
                        controller.resetAdjustments()
                        controller.setBackdropPreset(ComicBackdropPreset.CHARCOAL)
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        AdjustSliderRow(
            label = stringResource(Res.string.comic_adjust_brightness),
            valueLabel = "${(adj.brightness * 100f).roundToInt()}%",
            value = adj.brightness,
            range = 0.6f..1.5f,
            onChange = { v -> controller.updateAdjustments { it.copy(brightness = v) } },
        )
        AdjustSliderRow(
            label = stringResource(Res.string.comic_adjust_contrast),
            valueLabel = "${(adj.contrast * 100f).roundToInt()}%",
            value = adj.contrast,
            range = 0.6f..1.6f,
            onChange = { v -> controller.updateAdjustments { it.copy(contrast = v) } },
        )
        AdjustSliderRow(
            label = stringResource(Res.string.comic_adjust_gamma),
            valueLabel = "${(adj.gamma * 100f).roundToInt() / 100f}",
            value = adj.gamma,
            range = 0.7f..1.4f,
            onChange = { v -> controller.updateAdjustments { it.copy(gamma = v) } },
        )
        AdjustSliderRow(
            label = stringResource(Res.string.comic_loupe_zoom),
            valueLabel = "${(controller.loupeConfig.zoom * 10f).roundToInt() / 10f}×",
            value = controller.loupeConfig.zoom,
            range = 1.5f..4.0f,
            onChange = { v -> controller.updateLoupeConfig { it.copy(zoom = v) } },
        )

        HorizontalDivider(color = POPOVER_BORDER)

        // Backdrop swatches
        Text(
            text = stringResource(Res.string.comic_adjust_backdrop),
            color = Color.White.copy(alpha = 0.78f),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val themeBg = Notee.colors.windowBg
            ComicBackdropPreset.entries.forEach { preset ->
                val selected = controller.backdrop == preset
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(preset.resolveColor(themeBg))
                        .border(if (selected) 2.dp else 1.dp, if (selected) Notee.colors.accent else Color.White.copy(alpha = 0.35f), CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { controller.setBackdropPreset(preset) },
                )
            }
        }

        HorizontalDivider(color = POPOVER_BORDER)

        // Rotation & Double-page controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PopoverPillButton(
                label = stringResource(Res.string.comic_adjust_rotate_left),
                onClick = { controller.rotateBy(-90) },
                modifier = Modifier.weight(1f),
            )
            PopoverPillButton(
                label = stringResource(Res.string.comic_adjust_rotate_right),
                onClick = { controller.rotateBy(90) },
                modifier = Modifier.weight(1f),
            )
        }

        if (controller.layoutMode == ComicLayoutMode.DOUBLE_SMART) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = controller.coverPageAlone,
                        onCheckedChange = { controller.setCoverAlone(it) },
                        colors = CheckboxDefaults.colors(checkedColor = Notee.colors.accent, uncheckedColor = Color.White.copy(alpha = 0.5f)),
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.comic_double_cover_solo),
                        color = Color.White.copy(alpha = 0.85f),
                        style = NoteeStyle().copy(fontSize = 11.sp),
                    )
                }
                PopoverPillButton(
                    label = stringResource(Res.string.comic_double_shift),
                    onClick = { controller.shiftDoublePageOffset() },
                )
            }
        }
    }
}

@Composable
private fun AdjustSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White.copy(alpha = 0.78f), style = NoteeStyle().copy(fontSize = 11.sp))
            Text(valueLabel, color = Color.White, style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium))
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Notee.colors.accent,
                activeTrackColor = Notee.colors.accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
            modifier = Modifier.height(26.dp),
        )
    }
}

@Composable
private fun PopoverPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/**
 * Popover displaying `ComicInfo.xml` metadata (title, series, issue, authors, publisher, year, summary).
 */
@Composable
internal fun ComicInfoPopover(
    title: String,
    metadata: ComicBookMetadata?,
    formatLabel: String,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 310.dp)
            .heightIn(max = 460.dp)
            .clip(shape)
            .background(POPOVER_BG)
            .border(1.dp, POPOVER_BORDER, shape)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.comic_info_title),
            color = Color.White.copy(alpha = 0.72f),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        )
        Text(
            text = metadata?.title ?: title,
            color = Color.White,
            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        )
        if (metadata == null) {
            Text(
                text = stringResource(Res.string.comic_info_empty),
                color = Color.White.copy(alpha = 0.65f),
                style = NoteeStyle().copy(fontSize = SmallTextSize),
            )
            InfoMetaRow(stringResource(Res.string.comic_info_pages), "$pageCount ($formatLabel)")
        } else {
            metadata.series?.let { InfoMetaRow(stringResource(Res.string.comic_info_series), it) }
            metadata.number?.let { num ->
                val text = metadata.count?.let { "#$num / $it" } ?: "#$num"
                InfoMetaRow(stringResource(Res.string.comic_info_issue), text)
            }
            metadata.authorsLine?.let { InfoMetaRow(stringResource(Res.string.comic_info_authors), it) }
            metadata.publisher?.let { InfoMetaRow(stringResource(Res.string.comic_info_publisher), it) }
            metadata.year?.let { InfoMetaRow(stringResource(Res.string.comic_info_year), it.toString()) }
            metadata.genre?.let { InfoMetaRow(stringResource(Res.string.comic_info_genre), it) }
            InfoMetaRow(stringResource(Res.string.comic_info_pages), "$pageCount ($formatLabel)")
            metadata.summary?.let { summary ->
                HorizontalDivider(color = POPOVER_BORDER)
                Text(
                    text = summary,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp, lineHeight = 16.sp),
                )
            }
        }
    }
}

@Composable
private fun InfoMetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.58f),
            modifier = Modifier.width(78.dp),
            style = NoteeStyle().copy(fontSize = 11.sp),
        )
        Text(
            text = value,
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/**
 * Bookmarks list + quick numeric Go-To-Page input popover.
 */
@Composable
internal fun ComicBookmarksPopover(
    controller: ComicReaderController,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pageInput by remember { mutableStateOf("${controller.currentPageIndex + 1}") }
    val shape = RoundedCornerShape(14.dp)
    val jumpNow = {
        val parsed = pageInput.trim().toIntOrNull()
        if (parsed != null && parsed in 1..controller.pageCount) {
            controller.goToPage(parsed - 1)
            onDismiss()
        }
    }

    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 310.dp)
            .heightIn(max = 460.dp)
            .clip(shape)
            .background(POPOVER_BG)
            .border(1.dp, POPOVER_BORDER, shape)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(Res.string.comic_goto_page),
            color = Color.White.copy(alpha = 0.78f),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = pageInput,
                onValueChange = { raw -> pageInput = raw.filter { it.isDigit() }.take(5) },
                singleLine = true,
                textStyle = NoteeStyle().copy(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(Notee.colors.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { jumpNow() }),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            )
            PopoverPillButton(label = "OK", onClick = jumpNow)
        }

        HorizontalDivider(color = POPOVER_BORDER)

        Text(
            text = stringResource(Res.string.comic_bookmarks_title),
            color = Color.White.copy(alpha = 0.78f),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        )
        if (controller.bookmarks.isEmpty()) {
            Text(
                text = stringResource(Res.string.comic_bookmarks_empty),
                color = Color.White.copy(alpha = 0.55f),
                style = NoteeStyle().copy(fontSize = 11.sp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                controller.bookmarks.take(12).forEach { idx ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button) {
                                controller.goToPage(idx)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.BookmarkFilled,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Page ${idx + 1}",
                            color = Color.White,
                            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bridge actions popover connecting the Comic Reader back to Noteelus notes & device export.
 */
@Composable
internal fun ComicNoteActionsPopover(
    canInsertIntoNote: Boolean,
    canCopyPage: Boolean,
    canSavePage: Boolean,
    onCropPanel: () -> Unit,
    onInsertFullPage: () -> Unit,
    onCopyPage: () -> Unit,
    onSavePage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 310.dp)
            .clip(shape)
            .background(POPOVER_BG)
            .border(1.dp, POPOVER_BORDER, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(Res.string.comic_note_actions),
            color = Color.White.copy(alpha = 0.72f),
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        if (canInsertIntoNote) {
            ActionMenuRow(
                icon = ActionbarIconPack.Crop,
                label = stringResource(Res.string.comic_crop_panel_to_note),
                highlighted = true,
                onClick = onCropPanel,
            )
            ActionMenuRow(
                icon = ComicBookIcon,
                label = stringResource(Res.string.comic_insert_page_to_note),
                highlighted = false,
                onClick = onInsertFullPage,
            )
        }
        if (canCopyPage) {
            ActionMenuRow(
                icon = ActionbarIconPack.RotateClockwise,
                label = stringResource(Res.string.comic_copy_page),
                highlighted = false,
                onClick = onCopyPage,
            )
        }
        if (canSavePage) {
            ActionMenuRow(
                icon = ActionbarIconPack.Download,
                label = stringResource(Res.string.comic_save_page),
                highlighted = false,
                onClick = onSavePage,
            )
        }
    }
}

@Composable
private fun ActionMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) Notee.colors.accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) Notee.colors.accent else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = Color.White,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/**
 * Interactive panel crop overlay: lets the user draw or adjust a normalized crop rectangle over
 * the current comic page and sends the normalized bounds `(left, top, right, bottom)` in `0..1`
 * back to the host to crop & insert into the active note.
 */
@Composable
internal fun ComicPanelCropOverlay(
    bitmap: ImageBitmap,
    onConfirmNormalizedRect: (Rect) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var leftF by remember { mutableFloatStateOf(0.15f) }
    var topF by remember { mutableFloatStateOf(0.15f) }
    var rightF by remember { mutableFloatStateOf(0.85f) }
    var bottomF by remember { mutableFloatStateOf(0.55f) }
    val accent = Notee.colors.accent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xEB0B0C10))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.comic_crop_panel_to_note),
                color = Color.White,
                style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PopoverPillButton(label = stringResource(Res.string.comic_crop_cancel), onClick = onCancel)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) {
                            onConfirmNormalizedRect(
                                Rect(
                                    left = minOf(leftF, rightF).coerceIn(0f, 1f),
                                    top = minOf(topF, bottomF).coerceIn(0f, 1f),
                                    right = maxOf(leftF, rightF).coerceIn(0f, 1f),
                                    bottom = maxOf(topF, bottomF).coerceIn(0f, 1f),
                                )
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_crop_confirm),
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
            val targetW = minOf(maxWidth, maxHeight * ratio)
            val targetH = targetW / ratio
            val density = LocalDensity.current
            val wPx = with(density) { targetW.toPx() }.coerceAtLeast(1f)
            val hPx = with(density) { targetH.toPx() }.coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .size(targetW, targetH)
                    .pointerInput(wPx, hPx) {
                        var dragMode = 0 // 0=new rect, 1=move
                        detectDragGestures(
                            onDragStart = { start ->
                                val nx = (start.x / wPx).coerceIn(0f, 1f)
                                val ny = (start.y / hPx).coerceIn(0f, 1f)
                                val inside = nx in (leftF + 0.05f)..(rightF - 0.05f) && ny in (topF + 0.05f)..(bottomF - 0.05f)
                                if (inside) {
                                    dragMode = 1
                                } else {
                                    dragMode = 0
                                    leftF = nx; rightF = (nx + 0.06f).coerceAtMost(1f)
                                    topF = ny; bottomF = (ny + 0.06f).coerceAtMost(1f)
                                }
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                val dx = drag.x / wPx
                                val dy = drag.y / hPx
                                if (dragMode == 1) {
                                    val w = rightF - leftF
                                    val h = bottomF - topF
                                    leftF = (leftF + dx).coerceIn(0f, 1f - w)
                                    rightF = leftF + w
                                    topF = (topF + dy).coerceIn(0f, 1f - h)
                                    bottomF = topF + h
                                } else {
                                    val pos = change.position
                                    rightF = (pos.x / wPx).coerceIn(0f, 1f)
                                    bottomF = (pos.y / hPx).coerceIn(0f, 1f)
                                }
                            },
                        )
                    },
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val l = minOf(leftF, rightF) * size.width
                    val t = minOf(topF, bottomF) * size.height
                    val r = maxOf(leftF, rightF) * size.width
                    val b = maxOf(topF, bottomF) * size.height
                    val scrim = Color.Black.copy(alpha = 0.56f)
                    drawRect(scrim, Offset.Zero, Size(size.width, t))
                    drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                    drawRect(scrim, Offset(0f, t), Size(l, b - t))
                    drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))
                    drawRect(
                        color = accent,
                        topLeft = Offset(l, t),
                        size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }
        }
    }
}
