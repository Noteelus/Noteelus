package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_continue_badge_next
import com.melanoxy.noteelus.core.resources.comic_continue_badge_reading
import com.melanoxy.noteelus.core.resources.comic_continue_clear_all
import com.melanoxy.noteelus.core.resources.comic_continue_dismiss
import com.melanoxy.noteelus.core.resources.comic_continue_mark_read
import com.melanoxy.noteelus.core.resources.comic_continue_next_a11y
import com.melanoxy.noteelus.core.resources.comic_continue_pages_left
import com.melanoxy.noteelus.core.resources.comic_continue_prev_a11y
import com.melanoxy.noteelus.core.resources.comic_continue_read_next
import com.melanoxy.noteelus.core.resources.comic_continue_resume
import com.melanoxy.noteelus.core.resources.comic_continue_series_progress
import com.melanoxy.noteelus.core.resources.comic_library_continue_reading
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Material 3–inspired accordion carousel ("Carrousel B") for active reading comics and next
 * unread issues of partially read series:
 * - Only the selected card expands horizontally to show its editorial details, progress, and
 *   actions (`Resume`/`Read`, `Mark read`, `Remove`).
 * - Sibling cards stay sleek vertical album covers with subtle spring width morphing, corner
 *   radius morphing, cover scale/parallax, and staggered text slide/fade reveal.
 */
@Composable
internal fun ContinueReadingCarousel(
    entries: List<ComicContinueEntry>,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: (ComicContinueEntry) -> Unit,
    onMarkRead: (ComicContinueEntry) -> Unit,
    onDismiss: (ComicContinueEntry) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return

    val colors = Notee.colors
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var activeEntryId by remember { mutableStateOf(entries.first().id) }
    LaunchedEffect(entries) {
        if (entries.none { it.id == activeEntryId }) {
            activeEntryId = entries.first().id
        }
    }
    val activeIdx = entries.indexOfFirst { it.id == activeEntryId }.coerceAtLeast(0)

    val cardHeight = if (isCompact) 156.dp else 172.dp
    val coverWidth = if (isCompact) 102.dp else 114.dp
    val expandedWidth = if (isCompact) 304.dp else 364.dp

    val stepBy: (Int) -> Unit = { delta ->
        if (entries.size > 1) {
            val targetIdx = (activeIdx + delta + entries.size) % entries.size
            activeEntryId = entries[targetIdx].id
            scope.launch { rowState.animateScrollToItem(targetIdx) }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.comic_library_continue_reading).uppercase(),
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
            )
            Spacer(modifier = Modifier.weight(1f))
            if (entries.size > 1) {
                val prevDesc = stringResource(Res.string.comic_continue_prev_a11y)
                val nextDesc = stringResource(Res.string.comic_continue_next_a11y)
                val navShape = RoundedCornerShape(6.dp)
                val navBg = if (colors.isDark) colors.menuBg else colors.cardBg
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(navShape)
                            .background(navBg)
                            .border(1.dp, colors.cardBorder, navShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = prevDesc }
                            .clickable(role = Role.Button) { stepBy(-1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.ChevronLeft,
                            contentDescription = null,
                            tint = colors.icon,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(navShape)
                            .background(navBg)
                            .border(1.dp, colors.cardBorder, navShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = nextDesc }
                            .clickable(role = Role.Button) { stepBy(1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ActionbarIconPack.ChevronRight,
                            contentDescription = null,
                            tint = colors.icon,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Text(
                text = stringResource(Res.string.comic_continue_clear_all),
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onClearAll)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        LazyRow(
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 4.dp),
        ) {
            itemsIndexed(entries, key = { _, e -> "cont_${e.id}" }) { idx, entry ->
                val isExpanded = entry.id == entries[activeIdx].id
                ContinueAccordionCard(
                    entry = entry,
                    isExpanded = isExpanded,
                    cardHeight = cardHeight,
                    coverWidth = coverWidth,
                    expandedWidth = expandedWidth,
                    loadCover = loadCover,
                    onClick = {
                        if (isExpanded) {
                            onOpen(entry)
                        } else {
                            activeEntryId = entry.id
                            scope.launch { rowState.animateScrollToItem(idx) }
                        }
                    },
                    onOpen = { onOpen(entry) },
                    onMarkRead = { onMarkRead(entry) },
                    onDismiss = { onDismiss(entry) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(220),
                        fadeOutSpec = tween(180),
                        placementSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun ContinueAccordionCard(
    entry: ComicContinueEntry,
    isExpanded: Boolean,
    cardHeight: Dp,
    coverWidth: Dp,
    expandedWidth: Dp,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val expandFraction by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
    )

    val cardWidth = lerpDp(coverWidth, expandedWidth, expandFraction)
    val cornerRadius = lerpDp(18.dp, 13.dp, expandFraction)
    val elevation = lerpDp(if (isHovered) 3.dp else 1.dp, if (isHovered) 7.dp else 5.dp, expandFraction)
    val shape = RoundedCornerShape(cornerRadius)
    val cardBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val borderColor = lerpColor(
        if (isHovered) colors.textMuted.copy(alpha = 0.35f) else colors.cardBorder,
        colors.accent.copy(alpha = 0.55f),
        expandFraction,
    )
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val readGreenBg = readGreen.copy(alpha = if (colors.isDark) 0.18f else 0.13f)

    val isReading = entry.kind == ComicContinueKind.READING
    val item = entry.item
    val pageCurrent = (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount.coerceAtLeast(1))
    val pagesLeft = (item.progress.pageCount - pageCurrent).coerceAtLeast(0)
    val progressFraction = if (isReading) {
        item.progress.progressFraction.coerceIn(0.04f, 1f)
    } else if (entry.seriesTotalCount > 0) {
        (entry.seriesReadCount.toFloat() / entry.seriesTotalCount.toFloat()).coerceIn(0.04f, 1f)
    } else {
        0f
    }

    val collapsedAlpha = (1f - expandFraction * 2.4f).coerceIn(0f, 1f)
    val detailsWidth = expandedWidth - coverWidth
    val detailsAlpha = ((expandFraction - 0.22f) / 0.78f).coerceIn(0f, 1f)

    Row(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .shadow(elevation, shape)
            .clip(shape)
            .background(cardBg)
            .border(1.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // Cover pane with M3 subtle scale/parallax breathing during expand/collapse.
        Box(
            modifier = Modifier
                .width(coverWidth)
                .fillMaxHeight()
                .clipToBounds(),
        ) {
            ComicCoverArtBox(
                item = item,
                loadCover = loadCover,
                widthPx = 220,
                showFallbackTitle = false,
                cornerRadius = 0.dp,
                isOffline = item.isOfflineUnavailable,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 1.06f - 0.06f * expandFraction
                        scaleX = s
                        scaleY = s
                        translationX = (1f - expandFraction) * -4.dp.toPx()
                    },
            )

            if (collapsedAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(74.dp)
                        .graphicsLayer { alpha = collapsedAlpha }
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f)),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = collapsedAlpha }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val caption = entry.seriesTitle ?: cleanComicDisplayTitle(item.effectiveTitle)
                    Text(
                        text = caption,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    )
                    val miniPill = when {
                        isReading && item.progress.pageCount > 0 -> "p. $pageCurrent"
                        entry.tomeBadge != null -> entry.tomeBadge
                        entry.seriesTotalCount > 1 -> "${entry.seriesReadCount}/${entry.seriesTotalCount}"
                        else -> ""
                    }
                    if (miniPill.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isReading) colors.accent else Color.Black.copy(alpha = 0.48f),
                                )
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = miniPill,
                                color = if (isReading) colors.onAccent else Color.White,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Fixed-width inner details pane clipped by the morphing container so text never re-wraps mid-spring.
        if (expandFraction > 0.04f) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                Column(
                    modifier = Modifier
                        .requiredWidth(detailsWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            alpha = detailsAlpha
                            translationX = (1f - expandFraction) * 26.dp.toPx()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val badgeText = stringResource(
                                if (isReading) Res.string.comic_continue_badge_reading
                                else Res.string.comic_continue_badge_next,
                            )
                            val eyebrow = if (!entry.seriesTitle.isNullOrBlank()) {
                                "$badgeText · ${entry.seriesTitle}"
                            } else {
                                badgeText
                            }
                            Text(
                                text = eyebrow.uppercase(),
                                color = if (isReading) colors.accent else colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = NoteeStyle().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            val dismissDesc = stringResource(Res.string.comic_continue_dismiss)
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.insetBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = dismissDesc }
                                    .clickable(role = Role.Button, onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NoteeIconPack.X,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }

                        Text(
                            text = cleanComicDisplayTitle(item.effectiveTitle),
                            color = colors.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 17.sp,
                            ),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val primaryReadout = if (isReading && item.progress.pageCount > 0) {
                                    stringResource(Res.string.comic_progress_page, pageCurrent, item.progress.pageCount)
                                } else {
                                    stringResource(
                                        Res.string.comic_continue_series_progress,
                                        entry.seriesReadCount,
                                        entry.seriesTotalCount,
                                    )
                                }
                                val secondaryReadout = if (isReading && item.progress.pageCount > 0 && pagesLeft > 0) {
                                    stringResource(Res.string.comic_continue_pages_left, pagesLeft)
                                } else {
                                    entry.tomeBadge.orEmpty()
                                }
                                Text(
                                    text = primaryReadout,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                                if (secondaryReadout.isNotEmpty()) {
                                    Text(
                                        text = secondaryReadout,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = NoteeStyle().copy(
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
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
                                        .fillMaxWidth(progressFraction)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (isReading) colors.accent else colors.text.copy(alpha = 0.65f),
                                        ),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.accent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button, onClick = onOpen),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isReading) Res.string.comic_continue_resume
                                        else Res.string.comic_continue_read_next,
                                    ),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                            val markReadDesc = stringResource(Res.string.comic_continue_mark_read)
                            Row(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(readGreenBg)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = markReadDesc }
                                    .clickable(role = Role.Button, onClick = onMarkRead)
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = ComicCheckIcon,
                                    contentDescription = null,
                                    tint = readGreen,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.comic_read_badge),
                                    color = readGreen,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
