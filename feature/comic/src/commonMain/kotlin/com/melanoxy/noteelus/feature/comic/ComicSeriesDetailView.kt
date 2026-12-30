package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.compose.AsyncImage
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_badge_manga_rtl
import com.melanoxy.noteelus.core.resources.comic_library_back_to_library
import com.melanoxy.noteelus.core.resources.comic_library_edit_metadata
import com.melanoxy.noteelus.core.resources.comic_library_favorite_add
import com.melanoxy.noteelus.core.resources.comic_library_favorite_remove
import com.melanoxy.noteelus.core.resources.comic_library_offline_badge
import com.melanoxy.noteelus.core.resources.comic_library_series_continue
import com.melanoxy.noteelus.core.resources.comic_library_series_progress
import com.melanoxy.noteelus.core.resources.comic_library_series_start
import com.melanoxy.noteelus.core.resources.comic_library_series_volumes_heading
import com.melanoxy.noteelus.core.resources.comic_library_summary_heading
import com.melanoxy.noteelus.core.resources.comic_page_count_short
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import org.jetbrains.compose.resources.stringResource

/**
 * Virtualized Series Detail view backed by [LazyColumn] so huge series or standalone buckets
 * (hundreds or thousands of issues) stay responsive without eagerly decoding every cover.
 */
@Composable
internal fun ComicSeriesDetailView(
    group: ComicSeriesGroup,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onBack: () -> Unit,
    onOpenComic: (ComicLibraryItem) -> Unit,
    onToggleFavorite: (ComicLibraryItem, Boolean) -> Unit,
    onEditComic: (ComicLibraryItem) -> Unit,
) {
    val colors = Notee.colors
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val favGold = Color(0xFFF59E0B)
    val innerCardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val lead = group.leadItem
    val meta = group.mergedMetadata
    val nextItem = group.nextToReadItem
    val padX = if (isCompact) 14.dp else 28.dp

    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onBack,
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // Blurred Hero Cover Banner
        item(key = "series_hero") {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (lead.coverPosterPath != null) {
                    AsyncImage(
                        model = lead.coverPosterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .blur(26.dp)
                            .alpha(if (colors.isDark) 0.34f else 0.24f),
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.windowBg.copy(alpha = 0.25f),
                                    colors.windowBg.copy(alpha = 0.85f),
                                    colors.windowBg,
                                ),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padX, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Back button pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(innerCardBg.copy(alpha = 0.92f))
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = Role.Button, onClick = onBack)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.ArrowLeft,
                            contentDescription = null,
                            tint = colors.text,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(Res.string.comic_library_back_to_library),
                            color = colors.text,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }

                    // Cover + metadata header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 20.dp),
                    ) {
                        ComicCoverArtBox(
                            item = lead,
                            loadCover = loadCover,
                            widthPx = 360,
                            modifier = Modifier
                                .width(if (isCompact) 96.dp else 128.dp)
                                .aspectRatio(2f / 3f),
                        )
                        Column(
                            modifier = Modifier.weight(1f).padding(bottom = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(colors.insetBg)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = lead.format.badgeLabel,
                                        color = colors.textMuted,
                                        style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                                if (group.effectiveManga) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xD9DC2626))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_badge_manga_rtl),
                                            color = Color.White,
                                            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                                if (group.isOfflineUnavailable) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xE678350F))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.comic_library_offline_badge),
                                            color = Color(0xFFFEF3C7),
                                            style = NoteeStyle().copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                            }

                            Text(
                                text = cleanComicDisplayTitle(group.seriesName),
                                color = colors.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = if (isCompact) 18.sp else 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = if (isCompact) 22.sp else 27.sp,
                                ),
                            )

                            val authors = meta?.authorsLine
                            if (!authors.isNullOrBlank()) {
                                Text(
                                    text = authors,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                )
                            }

                            val pubLine = listOfNotNull(
                                meta?.publisher?.takeIf(String::isNotBlank),
                                meta?.year?.toString(),
                                meta?.genre?.takeIf(String::isNotBlank),
                            ).joinToString(" · ")
                            if (pubLine.isNotEmpty()) {
                                Text(
                                    text = pubLine,
                                    color = colors.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Primary CTA Row
        item(key = "series_cta") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = padX),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val ctaLabel = when {
                    nextItem.readStatus == ComicReadStatus.READING -> {
                        val issueLabel = nextItem.effectiveIssueNumber?.let { "#$it" }
                            ?: if (nextItem.progress.pageCount > 0) "${nextItem.progress.currentPage + 1}/${nextItem.progress.pageCount}" else cleanComicDisplayTitle(nextItem.effectiveTitle)
                        stringResource(Res.string.comic_library_series_continue, issueLabel)
                    }
                    nextItem.effectiveIssueNumber != null ->
                        stringResource(Res.string.comic_library_series_continue, "#${nextItem.effectiveIssueNumber}")
                    else -> stringResource(Res.string.comic_library_series_start)
                }
                Button(
                    onClick = { onOpenComic(nextItem) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Icon(imageVector = ComicPlayIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = ctaLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    )
                }
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(innerCardBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.comic_library_series_progress, group.readCount, group.items.size),
                        color = colors.text,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Summary Card
        val summary = meta?.summary?.takeIf(String::isNotBlank)
        if (summary != null) {
            item(key = "series_summary") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padX)
                        .clip(RoundedCornerShape(12.dp))
                        .background(innerCardBg)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.comic_library_summary_heading).uppercase(),
                        color = colors.textMuted,
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                    )
                    Text(
                        text = summary,
                        color = colors.text,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        // Volumes heading
        item(key = "series_volumes_heading") {
            Text(
                text = stringResource(Res.string.comic_library_series_volumes_heading, group.items.size).uppercase(),
                color = colors.textMuted,
                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                modifier = Modifier.padding(horizontal = padX).padding(bottom = 8.dp),
            )
        }

        // Virtualized ordered volumes rows
        itemsIndexed(
            items = group.items,
            key = { _, issue -> issue.uniqueKey },
        ) { idx, issue ->
            val editDesc = stringResource(Res.string.comic_library_edit_metadata)
            val favDesc = stringResource(
                if (issue.isFavorite) Res.string.comic_library_favorite_remove else Res.string.comic_library_favorite_add,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = padX)
                    .background(innerCardBg),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button) { onOpenComic(issue) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ComicCoverArtBox(
                        item = issue,
                        loadCover = loadCover,
                        widthPx = 140,
                        showFallbackTitle = false,
                        modifier = Modifier.width(44.dp).aspectRatio(2f / 3f),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val titleDisplay = cleanComicDisplayTitle(issue.effectiveTitle)
                        val prefix = issue.effectiveIssueNumber?.let { "#$it  " }.orEmpty()
                        Text(
                            text = "$prefix$titleDisplay",
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .widthIn(max = 160.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(progressTrackBg),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(issue.progress.progressFraction)
                                        .background(if (issue.progress.isRead) readGreen else colors.accent),
                                )
                            }
                            val statusText = when {
                                issue.progress.isRead -> stringResource(Res.string.comic_read_badge)
                                issue.progress.currentPage > 0 && issue.progress.pageCount > 0 ->
                                    stringResource(
                                        Res.string.comic_progress_page,
                                        (issue.progress.currentPage + 1).coerceAtMost(issue.progress.pageCount),
                                        issue.progress.pageCount,
                                    )
                                issue.progress.pageCount > 0 ->
                                    stringResource(Res.string.comic_page_count_short, issue.progress.pageCount)
                                else -> issue.format.badgeLabel
                            }
                            Text(
                                text = statusText,
                                color = if (issue.progress.isRead) readGreen else colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = favDesc }
                            .clickable(role = Role.Button) { onToggleFavorite(issue, !issue.isFavorite) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (issue.isFavorite) ComicStarFilledIcon else ComicStarIcon,
                            contentDescription = null,
                            tint = if (issue.isFavorite) favGold else colors.textMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = editDesc }
                            .clickable(role = Role.Button) { onEditComic(issue) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.Pencil,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                if (idx < group.items.lastIndex) {
                    HorizontalDivider(color = colors.dividerSoft)
                }
            }
        }
    }
}
