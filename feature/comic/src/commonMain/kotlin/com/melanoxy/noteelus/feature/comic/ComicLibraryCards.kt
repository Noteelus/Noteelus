package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.AlertTriangle
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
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
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_series_issues
import com.melanoxy.noteelus.core.resources.comic_library_volumes_short
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ComicEditorialListCard(
    item: ComicLibraryItem,
    seriesGroup: ComicSeriesGroup?,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onEdit: (() -> Unit)?,
) {
    val colors = Notee.colors
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isSeries = seriesGroup != null && seriesGroup.items.size > 1
    val meta = seriesGroup?.mergedMetadata ?: item.effectiveMetadata
    val displayTitle = cleanComicDisplayTitle(seriesGroup?.seriesName ?: item.effectiveTitle)
    val isFav = seriesGroup?.isFavorite ?: item.isFavorite
    val isOffline = seriesGroup?.isOfflineUnavailable ?: item.isOfflineUnavailable
    val isManga = seriesGroup?.effectiveManga ?: item.effectiveManga
    val progFraction = seriesGroup?.progressFraction ?: item.progress.progressFraction
    val isComplete = if (seriesGroup != null) seriesGroup.readCount == seriesGroup.items.size else item.progress.isRead
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(innerCardBg)
            .border(1.dp, colors.cardBorder, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.width(62.dp).aspectRatio(2f / 3f)) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 180,
                showFallbackTitle = false,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isOffline) 0.55f else 1f),
            )
            if (isSeries) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${seriesGroup.items.size}",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = favDesc }
                            .clickable(role = Role.Button, onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFav) ComicStarFilledIcon else ComicStarIcon,
                            contentDescription = null,
                            tint = if (isFav) favGold else colors.textMuted,
                            modifier = Modifier.size(16.dp),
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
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

            val subtitle = buildList {
                meta?.authorsLine?.takeIf(String::isNotBlank)?.let(::add)
                val pub = meta?.publisher?.takeIf(String::isNotBlank)
                val yr = meta?.year?.toString()
                if (pub != null && yr != null) add("$pub ($yr)")
                else if (pub != null) add(pub)
                else if (yr != null) add(yr)
            }.joinToString(" · ").ifEmpty { item.originLabel }

            Text(
                text = subtitle,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(fontSize = 11.5.sp),
            )

            // Compact editorial badge row
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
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
                if (isOffline) {
                    SmallMetaPill(
                        text = stringResource(Res.string.comic_library_offline_badge),
                        bg = Color(0xE678350F),
                        fg = Color(0xFFFEF3C7),
                    )
                }
            }

            // Progress bar row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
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
                    seriesGroup != null && seriesGroup.items.size > 1 ->
                        "${seriesGroup.readCount}/${seriesGroup.items.size}"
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

@Composable
internal fun ContinueReadingCard(
    item: ComicLibraryItem,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(if (isCompact) 292.dp else 320.dp)
            .clip(shape)
            .background(innerCardBg)
            .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (item.coverPosterPath != null) {
            AsyncImage(
                model = item.coverPosterPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(22.dp)
                    .alpha(if (colors.isDark) 0.14f else 0.10f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 180,
                showFallbackTitle = false,
                cornerRadius = 8.dp,
                modifier = Modifier.width(56.dp).aspectRatio(2f / 3f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = cleanComicDisplayTitle(item.effectiveTitle),
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
                )
                if (item.progress.pageCount > 0) {
                    Text(
                        text = stringResource(
                            Res.string.comic_progress_page,
                            (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount),
                            item.progress.pageCount,
                        ),
                        color = colors.textMuted,
                        maxLines = 1,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.progress.progressFraction)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accent),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ComicPlayIcon,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
internal fun ComicSeriesStackTile(
    group: ComicSeriesGroup,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
) {
    val colors = Notee.colors
    val lead = group.leadItem
    val favGold = Color(0xFFF59E0B)
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val isComplete = group.readCount == group.items.size
    val metaYear = group.mergedMetadata?.year

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Aligned clean depth stack (no crooked rotation)
        Box(modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .padding(horizontal = 10.dp)
                    .align(Alignment.TopCenter)
                    .alpha(0.55f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (colors.isDark) Color(0xFF282D3B) else Color(0xFFD9DEE8))
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.5.dp, start = 5.dp, end = 5.dp)
                    .aspectRatio(2f / 3f)
                    .alpha(0.80f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (colors.isDark) Color(0xFF323746) else Color(0xFFE5E9F1))
                    .border(1.dp, colors.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp)
                    .aspectRatio(2f / 3f),
            ) {
                ComicCoverArtBox(
                    item = lead,
                    loadCover = loadCover,
                    widthPx = 300,
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (group.isOfflineUnavailable) 0.55f else 1f),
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
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isComplete) readGreen else Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "${group.items.size}",
                        color = Color.White,
                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    )
                }
                if (group.progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.Black.copy(alpha = 0.50f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(group.progressFraction)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isComplete) readGreen else colors.accent),
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = cleanComicDisplayTitle(group.seriesName),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (compact) 12.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = if (compact) 15.5.sp else 16.sp,
                ),
            )
            val volLabel = stringResource(Res.string.comic_library_volumes_short, group.items.size)
            val sub = if (metaYear != null) "$metaYear · $volLabel" else "${group.readCount}/${group.items.size} · $volLabel"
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComicCoverTile(
    item: ComicLibraryItem,
    compact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = Notee.colors
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val editDesc = stringResource(Res.string.comic_library_edit_metadata)
    val favDesc = stringResource(
        if (item.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
    )

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (compact) 0.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .pointerHoverIcon(PointerIcon.Hand)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onOpen,
                    onLongClick = onEdit,
                ),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 300,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (item.isOfflineUnavailable) 0.55f else 1f),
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

            // Top-right single minimal status pill
            val topRightModifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            when {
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
                item.progress.currentPage > 0 && item.progress.pageCount > 0 -> {
                    Box(
                        modifier = topRightModifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.76f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${(item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount)}/${item.progress.pageCount}",
                            color = Color.White,
                            style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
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

            // Offline badge when external volume is unreachable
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
            }

            // Bottom progress strip
            val frac = item.progress.progressFraction
            if (frac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Black.copy(alpha = 0.50f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (item.progress.isRead) readGreen else colors.accent),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val issuePrefix = item.effectiveIssueNumber?.let { "#$it · " }.orEmpty()
                Text(
                    text = "$issuePrefix${cleanComicDisplayTitle(item.effectiveTitle)}",
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = if (compact) 12.sp else 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = if (compact) 15.5.sp else 16.sp,
                    ),
                )
                val metaYear = item.effectiveMetadata?.year
                val statusSub = when {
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
                    color = if (item.progress.isRead && metaYear == null) readGreen else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 11.sp),
                )
            }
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
