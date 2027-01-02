package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.menu.NoteeDropdownMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuItem
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_badge_cloud
import com.melanoxy.noteelus.core.resources.comic_badge_rtl_short
import com.melanoxy.noteelus.core.resources.comic_drive_badge_available
import com.melanoxy.noteelus.core.resources.comic_drive_badge_requested
import com.melanoxy.noteelus.core.resources.comic_drive_badge_uploading
import com.melanoxy.noteelus.core.resources.comic_hidden_badge_a11y
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_collection
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_comic
import com.melanoxy.noteelus.core.resources.comic_hidden_hide_series
import com.melanoxy.noteelus.core.resources.comic_hidden_menu_a11y
import com.melanoxy.noteelus.core.resources.comic_hidden_unhide
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_favorite_add
import com.melanoxy.noteelus.core.resources.comic_library_favorite_remove
import com.melanoxy.noteelus.core.resources.comic_library_folder_eyebrow
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_series_continue
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_subfolders_count
import com.melanoxy.noteelus.core.resources.comic_library_volumes_short
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_edit
import com.melanoxy.noteelus.core.resources.comic_reading_order_open_timeline
import com.melanoxy.noteelus.core.resources.comic_reading_order_short_label
import com.melanoxy.noteelus.core.resources.comic_reading_order_stats
import com.melanoxy.noteelus.core.resources.comic_reading_order_title
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Soft, feathered, cross-platform drop shadow built from 5 expanding translucent rounded rects.
 * Replaces Compose Skiko's clipped elevation ring which produces a hard vertical edge on cards.
 */
internal fun Modifier.softCardShadow(
    cornerRadius: Dp,
    isDark: Boolean,
    hoverFraction: Float = 0f,
    alphaScale: Float = 1f,
): Modifier = softCardShadow(
    cornerRadius = cornerRadius,
    isDark = isDark,
    alphaScale = alphaScale,
    hoverFractionProvider = { hoverFraction },
)

internal fun Modifier.softCardShadow(
    cornerRadius: Dp,
    isDark: Boolean,
    alphaScale: Float = 1f,
    hoverFractionProvider: () -> Float,
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || alphaScale <= 0.005f) return@drawBehind
    val hf = hoverFractionProvider().coerceIn(0f, 1f)
    val baseRadiusPx = cornerRadius.toPx()
    val totalAlpha = (if (isDark) 0.34f + 0.14f * hf else 0.11f + 0.06f * hf) * alphaScale
    // Layer weights sum to 1.0: tight contact layer + 4 gradually wider ambient layers.
    val weights = floatArrayOf(0.32f, 0.24f, 0.19f, 0.14f, 0.11f)
    val spreads = floatArrayOf(
        (0.5f + 0.5f * hf).dp.toPx(),
        (1.6f + 1.4f * hf).dp.toPx(),
        (3.0f + 2.2f * hf).dp.toPx(),
        (4.6f + 3.0f * hf).dp.toPx(),
        (6.4f + 3.8f * hf).dp.toPx(),
    )
    val offsetYs = floatArrayOf(
        (1.0f + 1.0f * hf).dp.toPx(),
        (2.0f + 1.8f * hf).dp.toPx(),
        (3.2f + 2.6f * hf).dp.toPx(),
        (4.6f + 3.4f * hf).dp.toPx(),
        (6.0f + 4.2f * hf).dp.toPx(),
    )
    for (i in weights.indices) {
        val sp = spreads[i]
        val dy = offsetYs[i]
        val r = baseRadiusPx + sp * 0.65f
        drawRoundRect(
            color = Color.Black.copy(alpha = (totalAlpha * weights[i]).coerceIn(0f, 0.45f)),
            topLeft = Offset(-sp, dy - sp * 0.45f),
            size = Size(w + sp * 2f, h + sp * 1.45f),
            cornerRadius = CornerRadius(r, r),
        )
    }
}

/**
 * Sculpted folder-tab S-curve path matching the user's requested décroché along the top edge of
 * the collector subfolder front plate: raised on the left (~44%), curving smoothly down to the
 * right shoulder (~56%).
 */
private fun buildCollectorTabTopCurve(
    width: Float,
    tabFraction: Float,
    dropPx: Float,
    leftRadius: Float,
    inset: Float = 0f,
    topRightRadius: Float = 0f,
): Path = Path().apply {
    val l = inset
    val t = inset
    val r = (width - inset).coerceAtLeast(l + 1f)
    val availW = r - l
    val lr = leftRadius.coerceAtMost(availW * 0.25f)
    val rr = topRightRadius.coerceAtMost(availW * 0.15f)
    val tabEnd = (l + availW * tabFraction).coerceAtLeast(l + lr + 8f)
    val slope = (dropPx * 1.15f).coerceAtMost((r - rr - tabEnd) * 0.45f).coerceAtLeast(4f)
    moveTo(l, t + lr)
    quadraticTo(l, t, l + lr, t)
    lineTo(tabEnd - lr * 0.4f, t)
    quadraticTo(tabEnd + slope * 0.2f, t, tabEnd + slope * 0.45f, t + dropPx * 0.5f)
    quadraticTo(tabEnd + slope * 0.72f, t + dropPx, tabEnd + slope, t + dropPx)
    if (rr > 0f) {
        lineTo(r - rr, t + dropPx)
        quadraticTo(r, t + dropPx, r, t + dropPx + rr)
    } else {
        lineTo(r, t + dropPx)
    }
}

private fun buildCollectorTabPocketPath(
    width: Float,
    height: Float,
    inset: Float,
    tabFraction: Float,
    dropPx: Float,
    topLeftRadiusPx: Float,
    topRightRadiusPx: Float,
    bottomRadiusPx: Float,
): Path = Path().apply {
    val l = inset
    val t = inset
    val r = (width - inset).coerceAtLeast(l + 1f)
    val b = (height - inset).coerceAtLeast(t + 1f)
    val availW = r - l
    val availH = b - t
    val tlr = topLeftRadiusPx.coerceAtMost(minOf(availW, availH) * 0.2f)
    val trr = topRightRadiusPx.coerceAtMost(minOf(availW, availH) * 0.12f)
    val br = bottomRadiusPx.coerceAtMost(minOf(availW, availH) * 0.22f)
    val tabEnd = (l + availW * tabFraction).coerceAtLeast(l + tlr + 8f)
    val slope = (dropPx * 1.15f).coerceAtMost((r - trr - tabEnd) * 0.45f).coerceAtLeast(4f)

    moveTo(l, t + tlr)
    quadraticTo(l, t, l + tlr, t)
    lineTo(tabEnd - tlr * 0.4f, t)
    quadraticTo(tabEnd + slope * 0.2f, t, tabEnd + slope * 0.45f, t + dropPx * 0.5f)
    quadraticTo(tabEnd + slope * 0.72f, t + dropPx, tabEnd + slope, t + dropPx)
    lineTo(r - trr, t + dropPx)
    quadraticTo(r, t + dropPx, r, t + dropPx + trr)
    lineTo(r, b - br)
    quadraticTo(r, b, r - br, b)
    lineTo(l + br, b)
    quadraticTo(l, b, l, b - br)
    close()
}

private fun collectorTabFrontShape(
    tabFraction: Float = 0.42f,
    dropPx: Float = 24f,
    topLeftRadiusPx: Float = 20f,
    topRightRadiusPx: Float = 8f,
    bottomRadiusPx: Float = 20f,
) = GenericShape { size, _ ->
    addPath(
        buildCollectorTabPocketPath(
            width = size.width,
            height = size.height,
            inset = 0f,
            tabFraction = tabFraction,
            dropPx = dropPx,
            topLeftRadiusPx = topLeftRadiusPx,
            topRightRadiusPx = topRightRadiusPx,
            bottomRadiusPx = bottomRadiusPx,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComicEditorialListCard(
    item: ComicLibraryItem,
    seriesGroup: ComicSeriesGroup?,
    folderNode: ComicFolderNode? = null,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    isHidden: Boolean = folderNode?.isHidden ?: seriesGroup?.isHidden ?: item.isHidden,
    onToggleHide: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuExpanded by remember { mutableStateOf(false) }
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isFolder = folderNode != null
    val isSeries = !isFolder && seriesGroup != null && seriesGroup.items.size > 1
    val meta = if (isFolder) null else (seriesGroup?.mergedMetadata ?: item.effectiveMetadata)
    val displayTitle = when {
        folderNode != null -> folderNode.name
        else -> cleanComicDisplayTitle(seriesGroup?.seriesName ?: item.effectiveTitle)
    }
    val isFav = folderNode?.isFavorite ?: seriesGroup?.isFavorite ?: item.isFavorite
    val isOffline = folderNode?.isOfflineUnavailable ?: seriesGroup?.isOfflineUnavailable ?: item.isOfflineUnavailable
    val isManga = !isFolder && (seriesGroup?.effectiveManga ?: item.effectiveManga)
    val progFraction = folderNode?.progressFraction ?: seriesGroup?.progressFraction ?: item.progress.progressFraction
    val isComplete = when {
        folderNode != null -> folderNode.items.isNotEmpty() && folderNode.readCount == folderNode.items.size
        seriesGroup != null -> seriesGroup.readCount == seriesGroup.items.size
        else -> item.progress.isRead
    }
    val shape = RoundedCornerShape(10.dp)
    val isOfflineAlbum = isOffline && !isFolder && !isSeries
    val borderColor = if (isHovered) {
        if (isOfflineAlbum) colors.textMuted.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.55f)
    } else {
        colors.cardBorder
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(innerCardBg)
            .border(1.dp, borderColor, shape)
            .pointerHoverIcon(if (isOfflineAlbum) PointerIcon.Default else PointerIcon.Hand)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = if (onToggleHide != null) { { menuExpanded = true } } else null,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.width(58.dp).aspectRatio(2f / 3f)) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 180,
                showFallbackTitle = false,
                cornerRadius = 5.dp,
                isOffline = isOffline,
                modifier = Modifier.fillMaxSize(),
            )
            if (isFolder) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = displayTitle,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp),
                    modifier = Modifier.weight(1f),
                )
                if (onToggleFavorite != null) {
                    val favDesc = stringResource(
                        if (isFav) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = favDesc }
                            .clickable(role = Role.Button, onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFav) ComicStarFilledIcon else ComicStarIcon,
                            contentDescription = null,
                            tint = if (isFav) favGold else colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else if (isFav) {
                    Icon(
                        imageVector = ComicStarFilledIcon,
                        contentDescription = null,
                        tint = favGold,
                        modifier = Modifier.padding(top = 2.dp, end = 4.dp).size(14.dp),
                    )
                }
                if (onEdit != null) {
                    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = editDesc }
                            .clickable(role = Role.Button, onClick = onEdit),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Pencil,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            val subtitle = if (folderNode != null) {
                stringResource(Res.string.comic_library_subfolders_count, folderNode.directSubfolderCount, folderNode.items.size)
            } else {
                buildList {
                    meta?.authorsLine?.takeIf(String::isNotBlank)?.let(::add)
                    val pub = meta?.publisher?.takeIf(String::isNotBlank)
                    val yr = meta?.year?.toString()
                    if (pub != null && yr != null) add("$pub ($yr)")
                    else if (pub != null) add(pub)
                    else if (yr != null) add(yr)
                }.joinToString(" · ").ifEmpty { item.originLabel }
            }

            Text(
                text = subtitle,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.5.sp),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                if (isFolder) {
                    SmallMetaPill(
                        text = stringResource(Res.string.comic_library_folder_eyebrow),
                        bg = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
                        fg = colors.accent,
                    )
                } else {
                    SmallMetaPill(
                        text = if (item.format == ComicFormat.PDF) "PDF" else item.format.badgeLabel,
                        bg = colors.insetBg,
                        fg = colors.textMuted,
                    )
                    val firstGenre = meta?.genre?.substringBefore(',')?.trim()?.takeIf(String::isNotEmpty)
                    if (firstGenre != null) {
                        SmallMetaPill(
                            text = firstGenre,
                            bg = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
                            fg = colors.accent,
                        )
                    }
                    if (isManga) {
                        SmallMetaPill(
                            text = stringResource(Res.string.comic_badge_rtl_short),
                            bg = Color(0xD9DC2626),
                            fg = Color.White,
                        )
                    }
                    if (isSeries) {
                        SmallMetaPill(
                            text = stringResource(Res.string.comic_library_series_issues, seriesGroup.items.size),
                            bg = colors.insetBg,
                            fg = colors.textMuted,
                        )
                    }
                }
                if (isOffline) {
                    SmallMetaPill(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        bg = Color(0xE678350F),
                        fg = Color(0xFFFEF3C7),
                    )
                }
                if (isHidden) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicEyeOffIcon,
                            contentDescription = stringResource(Res.string.comic_hidden_badge_a11y),
                            tint = colors.accent,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
            if (onToggleHide != null && menuExpanded) {
                Box {
                    NoteeDropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        val hideLabel = stringResource(
                            when {
                                isHidden -> Res.string.comic_hidden_unhide
                                isFolder -> Res.string.comic_hidden_hide_collection
                                isSeries -> Res.string.comic_hidden_hide_series
                                else -> Res.string.comic_hidden_hide_comic
                            },
                        )
                        NoteeMenuItem(
                            label = hideLabel,
                            icon = ComicEyeOffIcon,
                            onClick = {
                                menuExpanded = false
                                onToggleHide()
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progFraction)
                            .background(if (isComplete) readGreen else colors.accent),
                    )
                }
                val readout = when {
                    folderNode != null -> "${folderNode.readCount}/${folderNode.items.size}"
                    seriesGroup != null && seriesGroup.items.size > 1 -> "${seriesGroup.readCount}/${seriesGroup.items.size}"
                    item.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    item.progress.currentPage > 0 && item.progress.pageCount > 0 ->
                        "${(item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount)}/${item.progress.pageCount}"
                    item.isOnlineOnly -> stringResource(Res.string.comic_badge_cloud)
                    item.driveBackingState == ComicDriveBackingState.AVAILABLE -> stringResource(Res.string.comic_drive_badge_available)
                    item.driveBackingState == ComicDriveBackingState.REQUESTED -> stringResource(Res.string.comic_drive_badge_requested)
                    item.driveBackingState == ComicDriveBackingState.UPLOADING ->
                        stringResource(Res.string.comic_drive_badge_uploading, ((item.driveUploadProgress ?: 0f) * 100f).toInt().coerceIn(0, 99))
                    else -> ""
                }
                if (readout.isNotEmpty()) {
                    Text(
                        text = readout,
                        color = if (isComplete) readGreen else colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SmallMetaPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = fg,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

/**
 * **Pochette épurée** (Option A) displaying organically fanned covers tucked into a clean matte
 * curved front pocket with zero hollow outer frame clutter or side stripe.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComicSubfolderCollectorTile(
    node: ComicFolderNode,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    isHidden: Boolean = node.isHidden,
    onToggleHide: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHoveredState = interactionSource.collectIsHoveredAsState()
    var menuExpanded by remember { mutableStateOf(false) }
    val isOffline = node.isOfflineUnavailable
    val liftAnim = remember { Animatable(0f) }
    val hoverAnim = remember { Animatable(0f) }
    LaunchedEffect(interactionSource) {
        snapshotFlow { isHoveredState.value }.collectLatest { hovered ->
            val target = if (hovered) 1f else 0f
            launch { liftAnim.animateTo(target, tween(160)) }
            hoverAnim.animateTo(target, tween(220))
        }
    }

    val outerShape = RoundedCornerShape(10.dp)
    val idleBorderColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.14f)
    }
    val hoverBorderColor = if (isOffline) colors.textMuted.copy(alpha = 0.50f) else colors.accent.copy(alpha = 0.65f)
    val frontTopColor = if (colors.isDark) Color(0xFF2D323E) else Color(0xFFFFFFFF)
    val frontBottomColor = if (colors.isDark) Color(0xFF222630) else Color(0xFFF1F3F7)
    val specularColor = Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.90f)
    val peekCovers = node.leadItems
    val hasRealPeekCover = peekCovers.any {
        it.coverPosterPath != null || (!it.isExternal && it.path.isNotEmpty())
    }
    val dropPx = with(density) { 9.dp.toPx() }
    val topLeftRadiusPx = with(density) { 10.dp.toPx() }
    val topRightRadiusPx = with(density) { 4.dp.toPx() }
    val bottomRadiusPx = with(density) { 10.dp.toPx() }
    val frontShape = remember(dropPx, topLeftRadiusPx, topRightRadiusPx, bottomRadiusPx) {
        collectorTabFrontShape(
            tabFraction = 0.42f,
            dropPx = dropPx,
            topLeftRadiusPx = topLeftRadiusPx,
            topRightRadiusPx = topRightRadiusPx,
            bottomRadiusPx = bottomRadiusPx,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 12.dp else 14.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = if (onToggleHide != null) { { menuExpanded = true } } else null,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer { translationY = (-3).dp.toPx() * liftAnim.value },
        ) {
            // Organically fanned covers (or matte placeholder sheets) sitting directly behind the pocket
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f)
                    .align(Alignment.TopCenter),
            ) {
                if (hasRealPeekCover) {
                    val c0 = peekCovers.getOrNull(0)
                    val c1 = peekCovers.getOrNull(1)
                    val c2 = peekCovers.getOrNull(2)
                    if (c2 != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.70f)
                                .aspectRatio(2f / 3f)
                                .graphicsLayer {
                                    val hf = hoverAnim.value
                                    rotationZ = 5.5f + 2.5f * hf
                                    translationX = (18f + 4f * hf).dp.toPx()
                                    translationY = ((-4f) - 7f * hf).dp.toPx()
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    alphaScale = 0.65f,
                                    hoverFractionProvider = {
                                        val hf = hoverAnim.value
                                        if (isOffline) hf * 0.35f else hf * 0.6f
                                    },
                                ),
                        ) {
                            ComicCoverArtBox(
                                item = c2,
                                loadCover = loadCover,
                                widthPx = 220,
                                showFallbackTitle = false,
                                cornerRadius = 5.dp,
                                dimOverlayAlpha = 0.24f,
                                isOffline = isOffline,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    if (c1 != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.74f)
                                .aspectRatio(2f / 3f)
                                .graphicsLayer {
                                    val hf = hoverAnim.value
                                    rotationZ = 1.0f + 0.6f * hf
                                    translationX = (2f + 1f * hf).dp.toPx()
                                    translationY = ((-2f) - 6f * hf).dp.toPx()
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    alphaScale = 0.75f,
                                    hoverFractionProvider = {
                                        val hf = hoverAnim.value
                                        if (isOffline) hf * 0.35f else hf * 0.7f
                                    },
                                ),
                        ) {
                            ComicCoverArtBox(
                                item = c1,
                                loadCover = loadCover,
                                widthPx = 220,
                                showFallbackTitle = false,
                                cornerRadius = 5.dp,
                                dimOverlayAlpha = 0.10f,
                                isOffline = isOffline,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    if (c0 != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.78f)
                                .aspectRatio(2f / 3f)
                                .graphicsLayer {
                                    val hf = hoverAnim.value
                                    rotationZ = -3.5f - 1.5f * hf
                                    translationX = ((-13f) - 4f * hf).dp.toPx()
                                    translationY = (1f - 5f * hf).dp.toPx()
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    alphaScale = 0.90f,
                                    hoverFractionProvider = {
                                        val hf = hoverAnim.value
                                        if (isOffline) hf * 0.4f else hf * 0.85f
                                    },
                                ),
                        ) {
                            ComicCoverArtBox(
                                item = c0,
                                loadCover = loadCover,
                                widthPx = 240,
                                showFallbackTitle = false,
                                cornerRadius = 5.dp,
                                isOffline = isOffline,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                } else {
                    val sheetShape = RoundedCornerShape(5.dp)
                    val sheetBorder = if (colors.isDark) Color(0xFF3F4554) else Color(0xFFC6CCD8)
                    val backTone = if (colors.isDark) Color(0xFF242832) else Color(0xFFD1D6E0)
                    val midTone = if (colors.isDark) Color(0xFF2B303C) else Color(0xFFDCE0E9)
                    val frontTone = if (colors.isDark) Color(0xFF333947) else Color(0xFFEAEDF3)

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.70f)
                            .aspectRatio(2f / 3f)
                            .graphicsLayer {
                                val hf = hoverAnim.value
                                rotationZ = 5.5f + 2.5f * hf
                                translationX = (18f + 4f * hf).dp.toPx()
                                translationY = ((-4f) - 7f * hf).dp.toPx()
                            }
                            .clip(sheetShape)
                            .background(backTone)
                            .border(1.dp, sheetBorder, sheetShape),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.74f)
                            .aspectRatio(2f / 3f)
                            .graphicsLayer {
                                val hf = hoverAnim.value
                                rotationZ = 1.0f + 0.6f * hf
                                translationX = (2f + 1f * hf).dp.toPx()
                                translationY = ((-2f) - 6f * hf).dp.toPx()
                            }
                            .clip(sheetShape)
                            .background(midTone)
                            .border(1.dp, sheetBorder, sheetShape),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(0.78f)
                            .aspectRatio(2f / 3f)
                            .graphicsLayer {
                                val hf = hoverAnim.value
                                rotationZ = -3.5f - 1.5f * hf
                                translationX = ((-13f) - 4f * hf).dp.toPx()
                                translationY = (1f - 5f * hf).dp.toPx()
                            }
                            .clip(sheetShape)
                            .background(frontTone)
                            .border(1.dp, sheetBorder, sheetShape),
                    ) {
                        Icon(
                            imageVector = ComicOpenBookIcon,
                            contentDescription = null,
                            tint = colors.textMuted.copy(alpha = 0.55f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 28.dp)
                                .size(22.dp),
                        )
                    }
                }
            }

            // Soft cast shadow lip right behind the curved pocket top rim
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .offset(y = (-6).dp)
                    .clip(outerShape),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = if (colors.isDark) 0.42f else 0.15f),
                                ),
                            ),
                        ),
                )
            }

            // Clean matte curved front pocket with unclipped rounded bottom corners and inset stroke
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .softCardShadow(
                        cornerRadius = 10.dp,
                        isDark = colors.isDark,
                        hoverFractionProvider = {
                            val hf = hoverAnim.value
                            if (isOffline) hf * 0.45f else hf
                        },
                    )
                    .clip(frontShape)
                    .drawWithCache {
                        val hovered = isHoveredState.value
                        val frontBrush = Brush.verticalGradient(
                            colors = listOf(frontTopColor, frontBottomColor),
                            startY = 0f,
                            endY = size.height,
                        )
                        val strokePx = (if (hovered) 1.5.dp else 1.dp).toPx()
                        val half = strokePx / 2f
                        val specularPath = buildCollectorTabTopCurve(
                            width = size.width,
                            tabFraction = 0.42f,
                            dropPx = dropPx,
                            leftRadius = topLeftRadiusPx,
                            inset = strokePx + 0.5f,
                            topRightRadius = topRightRadiusPx,
                        )
                        val specularStroke = Stroke(
                            width = 1.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        val borderPath = buildCollectorTabPocketPath(
                            width = size.width,
                            height = size.height,
                            inset = half,
                            tabFraction = 0.42f,
                            dropPx = dropPx,
                            topLeftRadiusPx = (topLeftRadiusPx - half).coerceAtLeast(1f),
                            topRightRadiusPx = (topRightRadiusPx - half).coerceAtLeast(1f),
                            bottomRadiusPx = (bottomRadiusPx - half).coerceAtLeast(1f),
                        )
                        val borderStroke = Stroke(width = strokePx, join = StrokeJoin.Round)
                        val activeBorderColor = if (hovered) hoverBorderColor else idleBorderColor
                        onDrawBehind {
                            drawRect(brush = frontBrush)
                            drawPath(path = specularPath, color = specularColor, style = specularStroke)
                            drawPath(path = borderPath, color = activeBorderColor, style = borderStroke)
                        }
                    },
            ) {

                // Clean typography inside the matte pocket
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(Res.string.comic_library_folder_eyebrow),
                            color = colors.accent.copy(alpha = if (isOffline) 0.50f else 1f),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp),
                        )
                        Text(
                            text = node.name,
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = if (compact) 13.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = if (compact) 16.sp else 17.sp,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.comic_library_subfolders_count, node.directSubfolderCount, node.items.size),
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f),
                        )
                        if (node.isOfflineUnavailable) {
                            Icon(
                                imageVector = ActionbarIconPack.AlertTriangle,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }

            if (isHidden) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ComicEyeOffIcon,
                        contentDescription = stringResource(Res.string.comic_hidden_badge_a11y),
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            if (onToggleHide != null) {
                ComicCardHiddenHoverMenu(
                    isHoveredState = isHoveredState,
                    compact = compact,
                    isHidden = isHidden,
                    hideLabelRes = Res.string.comic_hidden_hide_collection,
                    menuExpanded = menuExpanded,
                    onMenuExpandedChange = { menuExpanded = it },
                    onToggleHide = onToggleHide,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }

        // Preserve identical grid row height alongside Series & Album titles
        Spacer(modifier = Modifier.height(if (compact) 30.dp else 34.dp))
    }
}

@Composable
private fun ComicCardHiddenHoverMenu(
    isHoveredState: State<Boolean>,
    compact: Boolean,
    isHidden: Boolean,
    hideLabelRes: StringResource,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onToggleHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hovered = isHoveredState.value
    Box(modifier = modifier) {
        if (!compact && (hovered || menuExpanded)) {
            val menuDesc = stringResource(Res.string.comic_hidden_menu_a11y)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = menuDesc }
                    .clickable(role = Role.Button) { onMenuExpandedChange(true) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Dots,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (menuExpanded) {
            NoteeDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
            ) {
                NoteeMenuItem(
                    label = stringResource(if (isHidden) Res.string.comic_hidden_unhide else hideLabelRes),
                    icon = ComicEyeOffIcon,
                    onClick = {
                        onMenuExpandedChange(false)
                        onToggleHide()
                    },
                )
            }
        }
    }
}

/**
 * Validated **3D physical series stack** using real covers of Tome 2 & Tome 3 peeking cleanly
 * behind Tome 1 with inter-card shadows. Zero empty gray rectangles and zero black circle badge
 * obstructing cover logos.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComicSeriesStackTile(
    group: ComicSeriesGroup,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    semanticBadgeLabel: String? = null,
    isHidden: Boolean = group.isHidden,
    onToggleHide: (() -> Unit)? = null,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuExpanded by remember { mutableStateOf(false) }
    val isOffline = group.isOfflineUnavailable
    val liftYState = animateDpAsState(if (isHovered) (-3).dp else 0.dp, animationSpec = tween(140))
    val midOffsetYState = animateDpAsState(if (isHovered) (-7.5).dp else (-5.5).dp, animationSpec = tween(160))
    val backOffsetYState = animateDpAsState(if (isHovered) (-14).dp else (-11).dp, animationSpec = tween(180))
    val hoverFractionState = animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(160))

    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isComplete = group.items.isNotEmpty() && group.readCount == group.items.size
    val metaYear = group.mergedMetadata?.year
    val stackCovers = remember(group.items) { leadCoversForStack(group.items) }
    val lead = stackCovers.first()
    val mid = stackCovers.getOrNull(1)
    val back = stackCovers.getOrNull(2)
    val coverShape = RoundedCornerShape(6.dp)
    val frontBorderColor = if (isHovered) {
        if (isOffline) colors.textMuted.copy(alpha = 0.50f) else colors.accent.copy(alpha = 0.65f)
    } else {
        colors.cardBorder.copy(alpha = 0.72f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 12.dp else 14.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = if (onToggleHide != null) { { menuExpanded = true } } else null,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            // Back volume (Tome 3)
            if (back != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { translationY = backOffsetYState.value.toPx() }
                        .softCardShadow(cornerRadius = 6.dp, isDark = colors.isDark, hoverFraction = 0f, alphaScale = 0.7f),
                ) {
                    ComicCoverArtBox(
                        item = back,
                        loadCover = loadCover,
                        widthPx = 220,
                        showFallbackTitle = false,
                        cornerRadius = 6.dp,
                        dimOverlayAlpha = if (colors.isDark) 0.34f else 0.22f,
                        isOffline = isOffline,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Middle volume (Tome 2)
            if (mid != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp)
                        .graphicsLayer { translationY = midOffsetYState.value.toPx() }
                        .softCardShadow(cornerRadius = 6.dp, isDark = colors.isDark, hoverFraction = 0f, alphaScale = 0.85f),
                ) {
                    ComicCoverArtBox(
                        item = mid,
                        loadCover = loadCover,
                        widthPx = 240,
                        showFallbackTitle = false,
                        cornerRadius = 6.dp,
                        dimOverlayAlpha = if (colors.isDark) 0.16f else 0.10f,
                        isOffline = isOffline,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Front volume (Tome 1)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = liftYState.value.toPx() }
                    .softCardShadow(
                        cornerRadius = 6.dp,
                        isDark = colors.isDark,
                        hoverFractionProvider = {
                            val hf = hoverFractionState.value
                            if (isOffline) hf * 0.45f else hf
                        },
                    )
                    .clip(coverShape),
            ) {
                ComicCoverArtBox(
                    item = lead,
                    loadCover = loadCover,
                    widthPx = 300,
                    cornerRadius = 6.dp,
                    isOffline = isOffline,
                    modifier = Modifier.fillMaxSize(),
                )
                if (group.isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicStarFilledIcon,
                            contentDescription = null,
                            tint = favGold,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                if (isHidden) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = if (group.isFavorite) 30.dp else 6.dp, top = 6.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicEyeOffIcon,
                            contentDescription = stringResource(Res.string.comic_hidden_badge_a11y),
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                if (onToggleHide != null || semanticBadgeLabel != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    ) {
                        if (onToggleHide != null && !compact && (isHovered || menuExpanded)) {
                            val menuDesc = stringResource(Res.string.comic_hidden_menu_a11y)
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = menuDesc }
                                    .clickable(role = Role.Button) { menuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.Dots,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        } else if (semanticBadgeLabel != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = semanticBadgeLabel,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                        if (onToggleHide != null && menuExpanded) {
                            NoteeDropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                NoteeMenuItem(
                                    label = stringResource(
                                        if (isHidden) Res.string.comic_hidden_unhide
                                        else Res.string.comic_hidden_hide_series,
                                    ),
                                    icon = ComicEyeOffIcon,
                                    onClick = {
                                        menuExpanded = false
                                        onToggleHide()
                                    },
                                )
                            }
                        }
                    }
                }
                if (group.progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.Black.copy(alpha = 0.42f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(group.progressFraction)
                                .background(if (isComplete) readGreen else colors.accent),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(if (isHovered) 1.5.dp else 1.dp, frontBorderColor, coverShape),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = cleanComicDisplayTitle(group.seriesName),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            val volLabel = stringResource(Res.string.comic_library_volumes_short, group.items.size)
            val sub = if (metaYear != null) "$metaYear · $volLabel" else "$volLabel · ${group.readCount}/${group.items.size}"
            Text(
                text = sub,
                color = if (isComplete) readGreen else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            )
        }
    }
}

/**
 * Minimalist pure-outline filigree "Read" overlay (Style 2): subtle calming veil + zero-fill
 * translucent ring and fine checkmark that stays legible over bright artwork and fades cleanly
 * away on hover.
 */
@Composable
internal fun BoxScope.ComicReadFiligreeOverlay(
    alpha: Float,
    ringSize: Dp = 44.dp,
    strokeWidth: Dp = 1.6.dp,
) {
    if (alpha <= 0.01f) return
    ComicReadFiligreeOverlay(
        alphaProvider = { alpha },
        ringSize = ringSize,
        strokeWidth = strokeWidth,
    )
}

@Composable
internal fun BoxScope.ComicReadFiligreeOverlay(
    alphaProvider: () -> Float,
    ringSize: Dp = 44.dp,
    strokeWidth: Dp = 1.6.dp,
) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = alphaProvider()
                if (a > 0.01f) {
                    drawRect(Color.Black.copy(alpha = 0.42f * a))
                }
            },
    )
    Spacer(
        modifier = Modifier
            .align(Alignment.Center)
            .size(ringSize)
            .graphicsLayer {
                val a = alphaProvider()
                if (a <= 0.01f) {
                    this.alpha = 0f
                } else {
                    this.alpha = a
                    val s = 0.88f + 0.12f * a
                    scaleX = s
                    scaleY = s
                }
            }
            .drawWithCache {
                val sw = strokeWidth.toPx()
                val shadowSw = sw + 1.5.dp.toPx()
                val radius = (minOf(size.width, size.height) - shadowSw) / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val check = Path().apply {
                    moveTo(size.width * 0.31f, size.height * 0.51f)
                    lineTo(size.width * 0.45f, size.height * 0.65f)
                    lineTo(size.width * 0.70f, size.height * 0.37f)
                }
                val shadowCircleStroke = Stroke(width = shadowSw)
                val shadowCheckStroke = Stroke(width = shadowSw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val mainCircleStroke = Stroke(width = sw)
                val mainCheckStroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shadowColor = Color.Black.copy(alpha = 0.32f)
                val ringColor = Color.White.copy(alpha = 0.72f)
                val checkColor = Color.White.copy(alpha = 0.94f)
                onDrawBehind {
                    if (alphaProvider() <= 0.01f) return@onDrawBehind
                    drawCircle(
                        color = shadowColor,
                        radius = radius,
                        center = center,
                        style = shadowCircleStroke,
                    )
                    drawPath(
                        path = check,
                        color = shadowColor,
                        style = shadowCheckStroke,
                    )
                    drawCircle(
                        color = ringColor,
                        radius = radius,
                        center = center,
                        style = mainCircleStroke,
                    )
                    drawPath(
                        path = check,
                        color = checkColor,
                        style = mainCheckStroke,
                    )
                }
            },
    )
}

/**
 * Seamless ambient "Hero Fondu" Reading Order banner (P2) matching Noteelus's native
 * [ComicSeriesDetailView] hero aesthetic: zero outer card box or border, cover-derived wash fading
 * cleanly into [colors.windowBg], animated 3-cover fan on the left, and native-ink editorial
 * typography on the right.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicFolderReadingOrderBanner(
    item: FolderReadingOrderItem,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onContinue: ((ComicLibraryItem) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHoveredState = interactionSource.collectIsHoveredAsState()
    val hoverAnim = remember { Animatable(0f) }
    LaunchedEffect(interactionSource) {
        snapshotFlow { isHoveredState.value }.collectLatest { hovered ->
            hoverAnim.animateTo(if (hovered) 1f else 0f, tween(220))
        }
    }
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isComplete = item.totalCount > 0 && item.readCount >= item.totalCount
    val progress = if (item.totalCount > 0) (item.readCount.toFloat() / item.totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    val bannerShape = RoundedCornerShape(20.dp)
    val editDesc = stringResource(Res.string.comic_reading_order_edit)

    // Pick [prevCover, activeCover, nextCover] prioritizing real neighbors around the frontier
    val (prevCover, activeCover, nextCover) = remember(item) {
        val fIdx = item.frontierItem?.entry?.uid?.let { uid ->
            item.resolvedItems.indexOfFirst { it.entry.uid == uid }.takeIf { it >= 0 }
        } ?: -1
        val center = item.frontierItem?.libraryItem ?: item.coverItems.firstOrNull()
        val prev = (if (fIdx > 0) {
            (fIdx - 1 downTo 0).firstNotNullOfOrNull { idx ->
                item.resolvedItems[idx].libraryItem?.takeIf { it.uniqueKey != center?.uniqueKey }
            }
        } else null) ?: item.coverItems.firstOrNull { it.uniqueKey != center?.uniqueKey }
        val next = (if (fIdx >= 0 && fIdx < item.resolvedItems.lastIndex) {
            (fIdx + 1..item.resolvedItems.lastIndex).firstNotNullOfOrNull { idx ->
                item.resolvedItems[idx].libraryItem?.takeIf {
                    it.uniqueKey != center?.uniqueKey && it.uniqueKey != prev?.uniqueKey
                }
            }
        } else null) ?: item.coverItems.firstOrNull {
            it.uniqueKey != center?.uniqueKey && it.uniqueKey != prev?.uniqueKey
        }
        Triple(prev, center, next)
    }

    val fanBoxW = if (compact) 98.dp else 134.dp
    val fanBoxH = if (compact) 88.dp else 114.dp
    val centerH = if (compact) 84.dp else 110.dp
    val sideH = if (compact) 66.dp else 86.dp
    val baseSpreadDp = if (compact) 25f else 34f
    val spreadExtraDp = if (compact) 5f else 8f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // Seamless cover-derived ambient wash that dissolves into windowBg on every edge
        if (activeCover != null) {
            ComicBlurredCoverBackdrop(
                item = activeCover,
                loadCover = loadCover,
                blurRadius = 36.dp,
                targetAspect = if (compact) 2.8f else 6.0f,
                alpha = if (colors.isDark) 0.28f else 0.20f,
                widthPx = 180,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val s = 1.15f + 0.03f * hoverAnim.value
                        scaleX = s
                        scaleY = s
                    },
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to colors.windowBg.copy(alpha = if (colors.isDark) 0.22f else 0.30f),
                        0.32f to colors.windowBg.copy(alpha = if (colors.isDark) 0.08f else 0.14f),
                        0.78f to colors.windowBg.copy(alpha = if (colors.isDark) 0.88f else 0.90f),
                        1.0f to colors.windowBg,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to colors.windowBg,
                        0.22f to Color.Transparent,
                        0.78f to Color.Transparent,
                        1.0f to colors.windowBg,
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 8.dp else 18.dp,
                    vertical = if (compact) 14.dp else 20.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 26.dp),
        ) {
            // Left animated 3-cover fan
            Box(
                modifier = Modifier.size(fanBoxW, fanBoxH),
                contentAlignment = Alignment.Center,
            ) {
                if (prevCover != null) {
                    val sideShape = RoundedCornerShape(7.dp)
                    Box(
                        modifier = Modifier
                            .zIndex(0f)
                            .height(sideH)
                            .aspectRatio(0.72f)
                            .graphicsLayer {
                                val hf = hoverAnim.value
                                translationX = (-(baseSpreadDp + spreadExtraDp * hf)).dp.toPx()
                                rotationZ = -6f - 2f * hf
                                alpha = 0.74f
                            }
                            .softCardShadow(cornerRadius = 7.dp, isDark = colors.isDark, hoverFraction = 0.1f, alphaScale = 0.8f)
                            .clip(sideShape),
                    ) {
                        ComicCoverArtBox(
                            item = prevCover,
                            loadCover = loadCover,
                            widthPx = 180,
                            showFallbackTitle = false,
                            showPaperBevel = false,
                            cornerRadius = 7.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (nextCover != null) {
                    val sideShape = RoundedCornerShape(7.dp)
                    Box(
                        modifier = Modifier
                            .zIndex(1f)
                            .height(sideH)
                            .aspectRatio(0.72f)
                            .graphicsLayer {
                                val hf = hoverAnim.value
                                translationX = (baseSpreadDp + spreadExtraDp * hf).dp.toPx()
                                rotationZ = 6f + 2f * hf
                                alpha = 0.86f
                            }
                            .softCardShadow(cornerRadius = 7.dp, isDark = colors.isDark, hoverFraction = 0.1f, alphaScale = 0.85f)
                            .clip(sideShape),
                    ) {
                        ComicCoverArtBox(
                            item = nextCover,
                            loadCover = loadCover,
                            widthPx = 180,
                            showFallbackTitle = false,
                            showPaperBevel = false,
                            cornerRadius = 7.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (activeCover != null) {
                    val centerShape = RoundedCornerShape(8.dp)
                    val centerBorder = if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.72f)
                    Box(
                        modifier = Modifier
                            .zIndex(2f)
                            .height(centerH)
                            .aspectRatio(0.72f)
                            .graphicsLayer {
                                val s = 1f + 0.04f * hoverAnim.value
                                scaleX = s
                                scaleY = s
                            }
                            .softCardShadow(
                                cornerRadius = 8.dp,
                                isDark = colors.isDark,
                                hoverFractionProvider = { 0.35f + 0.4f * hoverAnim.value },
                            )
                            .clip(centerShape)
                            .border(1.5.dp, centerBorder, centerShape),
                    ) {
                        ComicCoverArtBox(
                            item = activeCover,
                            loadCover = loadCover,
                            widthPx = 260,
                            showFallbackTitle = false,
                            showPaperBevel = false,
                            cornerRadius = 8.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicReadingOrderIcon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            // Right native-ink editorial column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = ComicReadingOrderIcon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_reading_order_title).uppercase(),
                        color = colors.accent,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                        ),
                    )
                }

                Text(
                    text = item.order.title,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (compact) 17.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )

                val frontier = item.frontierItem
                if (frontier != null && !isComplete) {
                    Text(
                        text = "#${frontier.position} · ${frontier.displayTitle}",
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }

                Spacer(Modifier.height(2.dp))

                val continueItem = item.frontierItem?.libraryItem?.takeIf {
                    !isComplete && !it.isOfflineUnavailable && onContinue != null
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (continueItem != null && frontier != null) {
                        BannerContinueCta(
                            positionLabel = "#${frontier.position}",
                            onClick = { onContinue?.invoke(continueItem) },
                        )
                        BannerTimelineCta(onClick = onClick)
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.text)
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_reading_order_open_timeline),
                                color = colors.windowBg,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            )
                            Icon(
                                imageVector = ActionbarIconPack.ChevronRight,
                                contentDescription = null,
                                tint = colors.windowBg,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (compact) 52.dp else 96.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.text.copy(alpha = if (colors.isDark) 0.14f else 0.10f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress)
                                    .clip(CircleShape)
                                    .background(if (isComplete) readGreen else colors.accent),
                            )
                        }
                        Text(
                            text = if (compact) {
                                "${item.readCount}/${item.totalCount}"
                            } else {
                                stringResource(
                                    Res.string.comic_reading_order_stats,
                                    item.seriesCount,
                                    item.readCount,
                                    item.totalCount,
                                )
                            },
                            color = colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }

                    if (onEdit != null) {
                        BannerEditIconButton(
                            editDesc = editDesc,
                            onEdit = onEdit,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerContinueCta(
    positionLabel: String,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (hovered) colors.accent.copy(alpha = 0.88f) else colors.accent,
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = ComicPlayIcon,
            contentDescription = null,
            tint = colors.onAccent,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = stringResource(Res.string.comic_library_series_continue, positionLabel),
            color = colors.onAccent,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun BannerTimelineCta(onClick: () -> Unit) {
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val secondaryBg = if (colors.isDark) {
        colors.cardBg.copy(alpha = if (hovered) 0.90f else 0.72f)
    } else {
        colors.cardBg.copy(alpha = if (hovered) 1.0f else 0.88f)
    }
    val secondaryShape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .clip(secondaryShape)
            .background(secondaryBg)
            .border(1.dp, colors.cardBorder, secondaryShape)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.comic_reading_order_open_timeline),
            color = colors.text,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        )
        Icon(
            imageVector = ActionbarIconPack.ChevronRight,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun BannerEditIconButton(
    editDesc: String,
    onEdit: () -> Unit,
) {
    val colors = Notee.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (hovered) colors.insetBg else Color.Transparent)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = editDesc }
            .clickable(role = Role.Button, onClick = onEdit),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ActionbarIconPack.Pencil,
            contentDescription = null,
            tint = if (hovered) colors.text else colors.textMuted,
            modifier = Modifier.size(13.5.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComicCoverTile(
    item: ComicLibraryItem,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    showSubfolderContext: Boolean = false,
    semanticBadgeLabel: String? = null,
    isHidden: Boolean = item.isHidden,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isOffline = item.isOfflineUnavailable
    val liftYState = animateDpAsState(if (isHovered) (if (isOffline) (-1).dp else (-3).dp) else 0.dp, animationSpec = tween(140))
    val hoverFractionState = animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(160))

    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (item.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )
    val coverShape = RoundedCornerShape(6.dp)
    val borderColor = if (isHovered) {
        if (isOffline) colors.textMuted.copy(alpha = 0.45f) else colors.accent.copy(alpha = 0.65f)
    } else {
        colors.cardBorder.copy(alpha = 0.72f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Stationary outer hit-box prevents hover flicker on the bottom 3dp when lifting the cover.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .pointerHoverIcon(if (isOffline) PointerIcon.Default else PointerIcon.Hand)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = onEdit,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = liftYState.value.toPx() }
                    .softCardShadow(
                        cornerRadius = 6.dp,
                        isDark = colors.isDark,
                        hoverFractionProvider = {
                            val hf = hoverFractionState.value
                            if (isOffline) hf * 0.35f else hf
                        },
                    )
                    .clip(coverShape),
            ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 300,
                cornerRadius = 6.dp,
                isOffline = isOffline,
                modifier = Modifier.fillMaxSize(),
            )

            // Top-left favorite star toggle chip
            if (item.isFavorite) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = favDesc }
                        .clickable(role = Role.Button, onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ComicStarFilledIcon,
                        contentDescription = null,
                        tint = favGold,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            if (isHidden) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = if (item.isFavorite) 32.dp else 6.dp, top = 6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ComicEyeOffIcon,
                        contentDescription = stringResource(Res.string.comic_hidden_badge_a11y),
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            // Discreet hover-only ••• menu button on Desktop; read checkmark or cloud icon when idle
            val topRightModifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            when {
                !compact && isHovered -> {
                    Box(
                        modifier = topRightModifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = editDesc }
                            .clickable(role = Role.Button, onClick = onEdit),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Dots,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                item.progress.isRead -> {
                    Box(
                        modifier = topRightModifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(readGreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ComicCheckIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                item.isOnlineOnly || item.driveBackingState == ComicDriveBackingState.AVAILABLE -> {
                    Box(
                        modifier = topRightModifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Cloud,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }

            // Offline / Drive request badge when external volume is unreachable, or subtle semantic match badge
            if (item.driveBackingState == ComicDriveBackingState.UPLOADING) {
                val pct = ((item.driveUploadProgress ?: 0f) * 100f).toInt().coerceIn(0, 99)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.76f))
                        .border(0.75.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_drive_badge_uploading, pct),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            } else if (item.isOfflineUnavailable && item.driveBackingState == ComicDriveBackingState.REQUESTED) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xE61E3A5F))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = Color(0xFFBAE6FD),
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_drive_badge_requested),
                        color = Color(0xFFE0F2FE),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            } else if (item.isOfflineUnavailable) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xE678350F))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.AlertTriangle,
                        contentDescription = null,
                        tint = Color(0xFFFDE68A),
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        color = Color(0xFFFEF3C7),
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            } else if (semanticBadgeLabel != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = semanticBadgeLabel,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            // Razor-thin progress bar flush along the bottom edge
            val frac = item.progress.progressFraction
            if (frac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.42f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .background(if (item.progress.isRead) readGreen else colors.accent),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(if (isHovered) 1.5.dp else 1.dp, borderColor, coverShape),
            )
        }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                val issuePrefix = item.effectiveIssueNumber?.let { "#$it · " }.orEmpty()
                Text(
                    text = "$issuePrefix${cleanComicDisplayTitle(item.effectiveTitle)}",
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                val metaYear = item.effectiveMetadata?.year
                val subfolderHint = if (showSubfolderContext) {
                    item.externalRelativePath?.substringBeforeLast('/', missingDelimiterValue = "")
                        ?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val statusSub = when {
                    subfolderHint != null -> subfolderHint
                    metaYear != null -> "$metaYear · ${item.format.badgeLabel}"
                    item.progress.isRead -> stringResource(Res.string.comic_read_badge)
                    item.progress.currentPage > 0 && item.progress.pageCount > 0 ->
                        stringResource(
                            Res.string.comic_progress_page,
                            (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                            item.progress.pageCount,
                        )
                    else -> item.originLabel
                }
                Text(
                    text = statusSub,
                    color = if (subfolderHint == null && item.progress.isRead && metaYear == null) readGreen else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
            if (compact) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = editDesc }
                        .clickable(role = Role.Button, onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Dots,
                        contentDescription = null,
                        tint = colors.textMuted.copy(alpha = 0.75f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}
