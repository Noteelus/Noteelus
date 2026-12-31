package com.melanoxy.noteelus.feature.comic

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_badge_cloud
import com.melanoxy.noteelus.core.resources.comic_badge_rtl_short
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_favorite_add
import com.melanoxy.noteelus.core.resources.comic_library_favorite_remove
import com.melanoxy.noteelus.core.resources.comic_library_folder_eyebrow
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_subfolders_count
import com.melanoxy.noteelus.core.resources.comic_library_volumes_short
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import com.melanoxy.noteelus.core.resources.comic_reading_order_edit
import com.melanoxy.noteelus.core.resources.comic_reading_order_short_label
import com.melanoxy.noteelus.core.resources.comic_reading_order_stats
import com.melanoxy.noteelus.core.resources.comic_reading_order_title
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
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || alphaScale <= 0.005f) return@drawBehind
    val hf = hoverFraction.coerceIn(0f, 1f)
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

@Composable
internal fun ComicEditorialListCard(
    item: ComicLibraryItem,
    seriesGroup: ComicSeriesGroup?,
    folderNode: ComicFolderNode? = null,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onEdit: (() -> Unit)?,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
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
@Composable
internal fun ComicSubfolderCollectorTile(
    node: ComicFolderNode,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isOffline = node.isOfflineUnavailable
    val liftY by animateDpAsState(if (isHovered) (-3).dp else 0.dp, animationSpec = tween(160))
    val hoverFraction by animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(220))

    val outerShape = RoundedCornerShape(10.dp)
    val borderColor = if (isHovered) {
        if (isOffline) colors.textMuted.copy(alpha = 0.50f) else colors.accent.copy(alpha = 0.65f)
    } else if (colors.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.14f)
    }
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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer { translationY = with(density) { liftY.toPx() } },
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
                                    rotationZ = 5.5f + 2.5f * hoverFraction
                                    translationX = with(density) { (18.dp + 4.dp * hoverFraction).toPx() }
                                    translationY = with(density) { ((-4).dp - 7.dp * hoverFraction).toPx() }
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    hoverFraction = if (isOffline) hoverFraction * 0.35f else hoverFraction * 0.6f,
                                    alphaScale = 0.65f,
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
                                    rotationZ = 1.0f + 0.6f * hoverFraction
                                    translationX = with(density) { (2.dp + 1.dp * hoverFraction).toPx() }
                                    translationY = with(density) { ((-2).dp - 6.dp * hoverFraction).toPx() }
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    hoverFraction = if (isOffline) hoverFraction * 0.35f else hoverFraction * 0.7f,
                                    alphaScale = 0.75f,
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
                                    rotationZ = -3.5f - 1.5f * hoverFraction
                                    translationX = with(density) { ((-13).dp - 4.dp * hoverFraction).toPx() }
                                    translationY = with(density) { (1.dp - 5.dp * hoverFraction).toPx() }
                                }
                                .softCardShadow(
                                    cornerRadius = 5.dp,
                                    isDark = colors.isDark,
                                    hoverFraction = if (isOffline) hoverFraction * 0.4f else hoverFraction * 0.85f,
                                    alphaScale = 0.90f,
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
                                rotationZ = 5.5f + 2.5f * hoverFraction
                                translationX = with(density) { (18.dp + 4.dp * hoverFraction).toPx() }
                                translationY = with(density) { ((-4).dp - 7.dp * hoverFraction).toPx() }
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
                                rotationZ = 1.0f + 0.6f * hoverFraction
                                translationX = with(density) { (2.dp + 1.dp * hoverFraction).toPx() }
                                translationY = with(density) { ((-2).dp - 6.dp * hoverFraction).toPx() }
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
                                rotationZ = -3.5f - 1.5f * hoverFraction
                                translationX = with(density) { ((-13).dp - 4.dp * hoverFraction).toPx() }
                                translationY = with(density) { (1.dp - 5.dp * hoverFraction).toPx() }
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
                        hoverFraction = if (isOffline) hoverFraction * 0.45f else hoverFraction,
                    )
                    .clip(frontShape)
                    .background(Brush.verticalGradient(listOf(frontTopColor, frontBottomColor))),
            ) {
                // Continuous inset border + subtle top S-curve specular highlight
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = (if (isHovered) 1.5.dp else 1.dp).toPx()
                    val half = strokePx / 2f
                    val specularPath = buildCollectorTabTopCurve(
                        width = size.width,
                        tabFraction = 0.42f,
                        dropPx = dropPx,
                        leftRadius = topLeftRadiusPx,
                        inset = strokePx + 0.5f,
                        topRightRadius = topRightRadiusPx,
                    )
                    drawPath(
                        path = specularPath,
                        color = specularColor,
                        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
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
                    drawPath(
                        path = borderPath,
                        color = borderColor,
                        style = Stroke(width = strokePx, join = StrokeJoin.Round),
                    )
                }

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
        }

        // Preserve identical grid row height alongside Series & Album titles
        Spacer(modifier = Modifier.height(if (compact) 30.dp else 34.dp))
    }
}

/**
 * Validated **3D physical series stack** using real covers of Tome 2 & Tome 3 peeking cleanly
 * behind Tome 1 with inter-card shadows. Zero empty gray rectangles and zero black circle badge
 * obstructing cover logos.
 */
@Composable
internal fun ComicSeriesStackTile(
    group: ComicSeriesGroup,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    semanticBadgeLabel: String? = null,
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isOffline = group.isOfflineUnavailable
    val liftY by animateDpAsState(if (isHovered) (-3).dp else 0.dp, animationSpec = tween(140))
    val midOffsetY by animateDpAsState(if (isHovered) (-7.5).dp else (-5.5).dp, animationSpec = tween(160))
    val backOffsetY by animateDpAsState(if (isHovered) (-14).dp else (-11).dp, animationSpec = tween(180))
    val hoverFraction by animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(160))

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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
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
                        .graphicsLayer { translationY = with(density) { backOffsetY.toPx() } }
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
                        .graphicsLayer { translationY = with(density) { midOffsetY.toPx() } }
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
                    .graphicsLayer { translationY = with(density) { liftY.toPx() } }
                    .softCardShadow(
                        cornerRadius = 6.dp,
                        isDark = colors.isDark,
                        hoverFraction = if (isOffline) hoverFraction * 0.45f else hoverFraction,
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
                if (semanticBadgeLabel != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * alpha)),
    )
    Canvas(
        modifier = Modifier
            .align(Alignment.Center)
            .size(ringSize)
            .graphicsLayer {
                this.alpha = alpha
                val s = 0.88f + 0.12f * alpha
                scaleX = s
                scaleY = s
            },
    ) {
        val sw = strokeWidth.toPx()
        val shadowSw = sw + 1.5.dp.toPx()
        val radius = (minOf(size.width, size.height) - shadowSw) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val check = Path().apply {
            moveTo(size.width * 0.31f, size.height * 0.51f)
            lineTo(size.width * 0.45f, size.height * 0.65f)
            lineTo(size.width * 0.70f, size.height * 0.37f)
        }
        drawCircle(
            color = Color.Black.copy(alpha = 0.32f),
            radius = radius,
            center = center,
            style = Stroke(width = shadowSw),
        )
        drawPath(
            path = check,
            color = Color.Black.copy(alpha = 0.32f),
            style = Stroke(width = shadowSw, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.72f),
            radius = radius,
            center = center,
            style = Stroke(width = sw),
        )
        drawPath(
            path = check,
            color = Color.White.copy(alpha = 0.94f),
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Full-width adaptive Reading Order banner combining an ambient cover-derived blurred backdrop
 * (A1) with an open horizontal mini-timeline strip of neighboring issues (A2).
 */
@Composable
internal fun ComicFolderReadingOrderBanner(
    item: FolderReadingOrderItem,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val hoverFraction by animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(180))
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isComplete = item.totalCount > 0 && item.readCount >= item.totalCount
    val progress = if (item.totalCount > 0) (item.readCount.toFloat() / item.totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    val bannerShape = RoundedCornerShape(16.dp)
    val windowItems = remember(item, compact) {
        selectFolderBannerWindow(
            resolvedItems = item.resolvedItems,
            frontierItem = item.frontierItem,
            maxItems = if (compact) 7 else 9,
        )
    }
    val backdropCovers = remember(item.coverItems) { item.coverItems.take(3) }
    val editDesc = stringResource(Res.string.comic_reading_order_edit)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .softCardShadow(
                cornerRadius = 16.dp,
                isDark = colors.isDark,
                hoverFraction = hoverFraction,
                alphaScale = 0.9f,
            )
            .clip(bannerShape)
            .background(Color(0xFF14171F))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (isHovered) 0.28f else 0.14f),
                shape = bannerShape,
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        if (backdropCovers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .blur(26.dp)
                    .graphicsLayer {
                        val s = 1.12f + 0.04f * hoverFraction
                        scaleX = s
                        scaleY = s
                    },
            ) {
                for (cov in backdropCovers) {
                    ComicCoverArtBox(
                        item = cov,
                        loadCover = loadCover,
                        widthPx = 180,
                        showFallbackTitle = false,
                        showPaperBevel = false,
                        cornerRadius = 0.dp,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            0f to Color(0xFF1F2430),
                            1f to Color(0xFF12151C),
                        ),
                    ),
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xCC11141B),
                        0.5f to Color(0xA611141B),
                        1f to Color(0xCC11141B),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x3311141B),
                        1f to Color(0x8811141B),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 14.dp else 18.dp, vertical = if (compact) 12.dp else 14.dp)
                .padding(bottom = 3.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = ComicReadingOrderIcon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = item.order.title,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    )
                    if (!compact) {
                        Text(
                            text = stringResource(
                                Res.string.comic_reading_order_stats,
                                item.seriesCount,
                                item.readCount,
                                item.totalCount,
                            ),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val frontier = item.frontierItem
                    if (!compact && frontier != null && !isComplete) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "#${frontier.position} · ${frontier.displayTitle}",
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    } else if (compact) {
                        Text(
                            text = "${item.readCount}/${item.totalCount}",
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                    if (onEdit != null) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = editDesc }
                                .clickable(role = Role.Button, onClick = onEdit),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = ActionbarIconPack.Pencil,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = ActionbarIconPack.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (isHovered) 1f else 0.70f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp),
            ) {
                for (entry in windowItems) {
                    val isFrontier = item.frontierItem?.entry?.uid == entry.entry.uid
                    FolderBannerFriseCover(
                        entry = entry,
                        isFrontier = isFrontier,
                        compact = compact,
                        accentColor = colors.accent,
                        loadCover = loadCover,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.16f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(if (isComplete) readGreen else colors.accent),
            )
        }
    }
}

@Composable
private fun FolderBannerFriseCover(
    entry: ResolvedReadingOrderItem,
    isFrontier: Boolean,
    compact: Boolean,
    accentColor: Color,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
) {
    val itemInteraction = remember { MutableInteractionSource() }
    val itemHovered by itemInteraction.collectIsHoveredAsState()
    val readOverlayAlpha by animateFloatAsState(
        targetValue = if (entry.isRead && !itemHovered) 1f else 0f,
        animationSpec = tween(160),
        label = "bannerReadOverlay",
    )
    val liftY by animateDpAsState(if (itemHovered) (-3).dp else 0.dp, animationSpec = tween(150))
    val w = when {
        isFrontier && compact -> 60.dp
        isFrontier -> 72.dp
        compact -> 50.dp
        else -> 58.dp
    }
    val h = when {
        isFrontier && compact -> 86.dp
        isFrontier -> 102.dp
        compact -> 72.dp
        else -> 84.dp
    }
    val shape = RoundedCornerShape(if (isFrontier) 8.dp else 7.dp)

    Column(
        modifier = Modifier
            .width(w)
            .hoverable(itemInteraction)
            .graphicsLayer { translationY = liftY.toPx() },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(w, h)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(
                    width = if (isFrontier) 2.dp else 1.dp,
                    color = if (isFrontier) accentColor else Color.White.copy(alpha = 0.16f),
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val lib = entry.libraryItem
            if (lib != null) {
                ComicCoverArtBox(
                    item = lib,
                    loadCover = loadCover,
                    widthPx = if (isFrontier) 220 else 160,
                    showFallbackTitle = false,
                    showPaperBevel = false,
                    cornerRadius = if (isFrontier) 8.dp else 7.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = entry.displayIssue.ifBlank { "?" },
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                )
            }
            ComicReadFiligreeOverlay(
                alpha = readOverlayAlpha,
                ringSize = if (isFrontier) 28.dp else 24.dp,
                strokeWidth = 1.3.dp,
            )
        }
        Text(
            text = "#${entry.position} · ${entry.entry.seriesName}",
            color = if (isFrontier) accentColor else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = NoteeStyle().copy(
                fontSize = 10.sp,
                fontWeight = if (isFrontier) FontWeight.Bold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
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
) {
    val colors = Notee.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isOffline = item.isOfflineUnavailable
    val liftY by animateDpAsState(if (isHovered) (if (isOffline) (-1).dp else (-3).dp) else 0.dp, animationSpec = tween(140))
    val hoverFraction by animateFloatAsState(if (isHovered) 1f else 0f, animationSpec = tween(160))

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
                    .graphicsLayer { translationY = with(density) { liftY.toPx() } }
                    .softCardShadow(
                        cornerRadius = 6.dp,
                        isDark = colors.isDark,
                        hoverFraction = if (isOffline) hoverFraction * 0.35f else hoverFraction,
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
                item.isOnlineOnly -> {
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

            // Offline badge when external volume is unreachable, or subtle semantic match badge
            if (item.isOfflineUnavailable) {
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
