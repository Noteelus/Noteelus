package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_continue_back
import com.melanoxy.noteelus.core.resources.comic_continue_badge_next
import com.melanoxy.noteelus.core.resources.comic_continue_badge_reading
import com.melanoxy.noteelus.core.resources.comic_continue_ignore_desc
import com.melanoxy.noteelus.core.resources.comic_continue_ignore_item_title
import com.melanoxy.noteelus.core.resources.comic_continue_ignore_series_title
import com.melanoxy.noteelus.core.resources.comic_continue_ignored_feedback
import com.melanoxy.noteelus.core.resources.comic_continue_next_a11y
import com.melanoxy.noteelus.core.resources.comic_continue_pages_left
import com.melanoxy.noteelus.core.resources.comic_continue_prev_a11y
import com.melanoxy.noteelus.core.resources.comic_continue_put_back_desc
import com.melanoxy.noteelus.core.resources.comic_continue_put_back_title
import com.melanoxy.noteelus.core.resources.comic_continue_read_next
import com.melanoxy.noteelus.core.resources.comic_continue_removed_feedback
import com.melanoxy.noteelus.core.resources.comic_continue_resume
import com.melanoxy.noteelus.core.resources.comic_continue_series_progress
import com.melanoxy.noteelus.core.resources.comic_continue_shelf_action
import com.melanoxy.noteelus.core.resources.comic_continue_swipe_put_back
import com.melanoxy.noteelus.core.resources.comic_continue_undo
import com.melanoxy.noteelus.core.resources.comic_library_continue_reading
import com.melanoxy.noteelus.core.resources.comic_library_full_collection_heading
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
internal data class ContinueUndoBanner(
    val entry: ComicContinueEntry,
    val wasIgnored: Boolean,
    val previousDismissedAt: Long?,
)

/**
 * Large, centered, GPU-only Continue Reading hero carousel with clear visual separation from the
 * full library grid below:
 * - Zero per-frame layout width animations or shadow re-rasterizations: every flanking cover moves
 *   strictly via `graphicsLayer` (`translationX`, `translationY`, `scaleX`, `scaleY`, `alpha`).
 * - Concept removal: click `Écarter` to flip the inline panel between temporary *Reposer pour
 *   l'instant* and permanent *Ignorer*, or lift the hero card upward to put it back on the shelf.
 * - Includes an inline Undo pill so accidental removals or ignores can be reverted immediately.
 */
@Composable
internal fun ContinueReadingCarousel(
    entries: List<ComicContinueEntry>,
    undoBanner: ContinueUndoBanner?,
    isCompact: Boolean,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onOpen: (ComicContinueEntry) -> Unit,
    onMarkRead: (ComicContinueEntry) -> Unit,
    onDismiss: (ComicContinueEntry) -> Unit,
    onIgnore: (ComicContinueEntry) -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty() && undoBanner == null) return

    val colors = Notee.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cardHeight = if (isCompact) 192.dp else 232.dp
    val coverWidth = if (isCompact) 124.dp else 154.dp
    val heroWidth = if (isCompact) 324.dp else 468.dp
    val sideCoverWidth = if (isCompact) 114.dp else 148.dp
    val stageHeight = if (isCompact) 212.dp else 252.dp
    val sideGap = if (isCompact) 14.dp else 22.dp

    val cardHeightPx = with(density) { cardHeight.toPx() }
    val coverWidthPx = with(density) { coverWidth.toPx() }
    val heroWidthPx = with(density) { heroWidth.toPx() }
    val sideCoverWidthPx = with(density) { sideCoverWidth.toPx() }
    val sideGapPx = with(density) { sideGap.toPx() }
    val liftThresholdPx = with(density) { 56.dp.toPx() }
    val liftOutPx = with(density) { 120.dp.toPx() }

    val scrollPos = remember { Animatable(0f) }
    val liftPx = remember { Animatable(0f) }
    var showingRemoveOptions by remember { mutableStateOf(false) }

    val lastIdx = (entries.size - 1).coerceAtLeast(0)
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty() && scrollPos.value > lastIdx.toFloat()) {
            scrollPos.animateTo(lastIdx.toFloat(), spring(dampingRatio = 0.86f, stiffness = 260f))
        }
        showingRemoveOptions = false
        liftPx.snapTo(0f)
    }

    val settledIdx = scrollPos.targetValue.roundToInt().coerceIn(0, lastIdx)
    val displayIdx = scrollPos.value.roundToInt().coerceIn(0, lastIdx)
    val activeEntry = entries.getOrNull(displayIdx)
    val activeCount = entries.size

    val snapToIndex: (Int) -> Unit = { target ->
        if (entries.isNotEmpty()) {
            val clamped = target.coerceIn(0, lastIdx)
            showingRemoveOptions = false
            scope.launch {
                liftPx.snapTo(0f)
                scrollPos.animateTo(clamped.toFloat(), spring(dampingRatio = 0.86f, stiffness = 240f))
            }
        }
    }

    val stepBy: (Int) -> Unit = { delta ->
        if (entries.size > 1) {
            val target = (settledIdx + delta + entries.size) % entries.size
            snapToIndex(target)
        }
    }

    val containerShape = RoundedCornerShape(18.dp)
    val containerBg = if (colors.isDark) Color.White.copy(alpha = 0.035f) else colors.insetBg.copy(alpha = 0.72f)
    val heroBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val heroShape = RoundedCornerShape(16.dp)
    val detailsWidth = heroWidth - coverWidth
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val readGreenBg = readGreen.copy(alpha = if (colors.isDark) 0.18f else 0.13f)
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg

    Column(modifier = modifier.fillMaxWidth()) {
        // Framed showcase container clearly separated from the full library below.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(containerShape)
                .background(containerBg)
                .border(1.dp, colors.cardBorder, containerShape)
                .padding(horizontal = if (isCompact) 12.dp else 18.dp, vertical = if (isCompact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 14.dp),
        ) {
            // Showcase header: title + counter on left, Undo pill + ‹ › arrows on right.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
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
                            letterSpacing = 0.7.sp,
                        ),
                    )
                    if (activeCount > 1) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.cardBg.copy(alpha = if (colors.isDark) 0.55f else 0.9f))
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${displayIdx + 1} / $activeCount",
                                color = colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (undoBanner != null) {
                    val labelName = undoBanner.entry.seriesTitle
                        ?: cleanComicDisplayTitle(undoBanner.entry.item.effectiveTitle)
                    val feedbackText = stringResource(
                        if (undoBanner.wasIgnored) Res.string.comic_continue_ignored_feedback
                        else Res.string.comic_continue_removed_feedback,
                        labelName,
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(heroBg)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(999.dp))
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = feedbackText,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = NoteeStyle().copy(fontSize = 11.5.sp),
                        )
                        Text(
                            text = stringResource(Res.string.comic_continue_undo),
                            color = colors.accent,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(role = Role.Button, onClick = onUndo)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }

                if (activeCount > 1) {
                    val prevDesc = stringResource(Res.string.comic_continue_prev_a11y)
                    val nextDesc = stringResource(Res.string.comic_continue_next_a11y)
                    val navShape = RoundedCornerShape(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(navShape)
                                .background(heroBg)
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
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(navShape)
                                .background(heroBg)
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
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            if (activeEntry != null) {
                val liftProgress = (-liftPx.value / liftThresholdPx).coerceIn(0f, 1f)
                val dragStepPx = (coverWidthPx + sideGapPx).coerceAtLeast(120f)
                val heroCoverCenterX = -(heroWidthPx - coverWidthPx) / 2f
                val right1CenterX = heroWidthPx / 2f + sideGapPx + sideCoverWidthPx * 0.5f
                val left1CenterX = -heroWidthPx / 2f - sideGapPx - sideCoverWidthPx * 0.5f
                val sideStepPx = sideCoverWidthPx * 0.86f + sideGapPx

                // Fixed-height GPU stage — no LazyRow, no layout width changes during animation.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stageHeight)
                        .clipToBounds()
                        .pointerInput(entries.size) {
                            if (entries.size <= 1) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    showingRemoveOptions = false
                                    scope.launch { liftPx.snapTo(0f) }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val deltaIndex = -dragAmount / dragStepPx
                                    val raw = scrollPos.value + deltaIndex
                                    val min = -0.22f
                                    val max = (entries.size - 1) + 0.22f
                                    val next = raw.coerceIn(min, max)
                                    scope.launch { scrollPos.snapTo(next) }
                                },
                                onDragEnd = {
                                    val target = scrollPos.value.roundToInt().coerceIn(0, entries.size - 1)
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = 0.86f, stiffness = 240f),
                                        )
                                    }
                                },
                                onDragCancel = {
                                    val target = scrollPos.value.roundToInt().coerceIn(0, entries.size - 1)
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = 0.86f, stiffness = 240f),
                                        )
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Subtle shelf hint revealed underneath when lifting the hero card upward.
                    if (liftProgress > 0.08f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .graphicsLayer { alpha = (liftProgress * 1.15f).coerceIn(0f, 1f) }
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (liftProgress >= 1f) colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.16f)
                                    else heroBg,
                                )
                                .border(
                                    1.dp,
                                    if (liftProgress >= 1f) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                                    RoundedCornerShape(999.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_continue_swipe_put_back),
                                color = if (liftProgress >= 1f) colors.accent else colors.textMuted,
                                maxLines = 1,
                                softWrap = false,
                                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }

                    // Stationary centered Hero Card shell (shadow cached once by GPU!).
                    val fracDist = abs(scrollPos.value - displayIdx)
                    val detailsAlpha = (1f - fracDist * 1.9f).coerceIn(0.15f, 1f)
                    val currentLift = liftPx.value
                    val liftRotation = (currentLift / (cardHeightPx * 0.18f)).coerceIn(-3.5f, 0f)
                    val liftFade = (1f + currentLift / (liftOutPx * 2.2f)).coerceIn(0.45f, 1f)

                    Box(
                        modifier = Modifier
                            .zIndex(5f)
                            .width(heroWidth)
                            .height(cardHeight)
                            .graphicsLayer {
                                translationY = currentLift
                                rotationZ = liftRotation
                                alpha = liftFade
                            }
                            .shadow(8.dp, heroShape)
                            .clip(heroShape)
                            .background(heroBg)
                            .border(1.dp, colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.36f), heroShape)
                            .pointerInput(activeEntry.id, showingRemoveOptions) {
                                if (showingRemoveOptions) return@pointerInput
                                detectVerticalDragGestures(
                                    onVerticalDrag = { _, dragAmount ->
                                        val next = (liftPx.value + dragAmount).coerceIn(-liftOutPx, 0f)
                                        if (next < 0f || liftPx.value < 0f) {
                                            scope.launch { liftPx.snapTo(next) }
                                        }
                                    },
                                    onDragEnd = {
                                        if (liftPx.value <= -liftThresholdPx) {
                                            val targetEntry = activeEntry
                                            scope.launch {
                                                liftPx.animateTo(-liftOutPx, tween(160))
                                                onDismiss(targetEntry)
                                                liftPx.snapTo(0f)
                                            }
                                        } else {
                                            scope.launch {
                                                liftPx.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 320f))
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch {
                                            liftPx.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 320f))
                                        }
                                    },
                                )
                            },
                    ) {
                        // Right editorial details pane (fixed width, zero relayout during carousel glide).
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(detailsWidth)
                                .fillMaxHeight()
                                .graphicsLayer { alpha = detailsAlpha }
                                .padding(horizontal = if (isCompact) 13.dp else 18.dp, vertical = if (isCompact) 12.dp else 16.dp),
                        ) {
                            AnimatedContent(
                                targetState = showingRemoveOptions to activeEntry.id,
                                transitionSpec = {
                                    (fadeIn(tween(170)) + slideInHorizontally(tween(200)) { it / 12 }) togetherWith
                                        (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 14 })
                                },
                                modifier = Modifier.fillMaxSize(),
                            ) { (showOptions, _) ->
                                if (showOptions) {
                                    HeroRemoveOptionsPanel(
                                        entry = activeEntry,
                                        isCompact = isCompact,
                                        onPutBack = {
                                            showingRemoveOptions = false
                                            onDismiss(activeEntry)
                                        },
                                        onIgnore = {
                                            showingRemoveOptions = false
                                            onIgnore(activeEntry)
                                        },
                                        onBack = { showingRemoveOptions = false },
                                    )
                                } else {
                                    HeroEditorialPanel(
                                        entry = activeEntry,
                                        isCompact = isCompact,
                                        progressTrackBg = progressTrackBg,
                                        readGreen = readGreen,
                                        readGreenBg = readGreenBg,
                                        onOpen = { onOpen(activeEntry) },
                                        onMarkRead = { onMarkRead(activeEntry) },
                                        onShowRemoveOptions = { showingRemoveOptions = true },
                                    )
                                }
                            }
                        }
                    }

                    // All visible album covers positioned strictly via GPU graphicsLayer transforms.
                    for (i in entries.indices) {
                        val offset = i - scrollPos.value
                        val absOff = abs(offset)
                        if (absOff > 3.55f) continue

                        val entry = entries[i]
                        val centerX = when {
                            absOff <= 1f -> {
                                val t = absOff
                                val target = if (offset >= 0f) right1CenterX else left1CenterX
                                heroCoverCenterX + (target - heroCoverCenterX) * t
                            }
                            else -> {
                                val base = if (offset >= 0f) right1CenterX else left1CenterX
                                val dir = if (offset >= 0f) 1f else -1f
                                base + dir * (absOff - 1f) * sideStepPx
                            }
                        }

                        val scale = when {
                            absOff <= 1f -> 1f - 0.16f * absOff
                            absOff <= 2f -> 0.84f - 0.12f * (absOff - 1f)
                            else -> (0.72f - 0.12f * (absOff - 2f)).coerceAtLeast(0.55f)
                        }

                        val baseAlpha = when {
                            absOff <= 1f -> 1f - 0.18f * absOff
                            absOff <= 2f -> 0.82f - 0.30f * (absOff - 1f)
                            else -> (0.52f - 0.42f * (absOff - 2f)).coerceIn(0f, 1f)
                        }

                        val isHeroCover = absOff < 0.35f
                        val coverLiftY = if (i == displayIdx) currentLift else 0f
                        val coverRot = if (i == displayIdx) liftRotation else 0f
                        val coverAlpha = if (i == displayIdx) baseAlpha * liftFade else baseAlpha
                        val sideCaptionAlpha = ((absOff - 0.25f) / 0.55f).coerceIn(0f, 1f)
                        val isReading = entry.kind == ComicContinueKind.READING
                        val item = entry.item
                        val pageCurrent = (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount.coerceAtLeast(1))
                        val interaction = remember(entry.id) { MutableInteractionSource() }
                        val hovered by interaction.collectIsHoveredAsState()

                        Box(
                            modifier = Modifier
                                .zIndex(10f - absOff)
                                .width(coverWidth)
                                .height(cardHeight)
                                .graphicsLayer {
                                    translationX = centerX
                                    translationY = coverLiftY
                                    scaleX = if (hovered && !isHeroCover) scale * 1.035f else scale
                                    scaleY = if (hovered && !isHeroCover) scale * 1.035f else scale
                                    rotationZ = coverRot
                                    alpha = coverAlpha
                                }
                                .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = if (isHeroCover) 0.dp else 14.dp, bottomEnd = if (isHeroCover) 0.dp else 14.dp))
                                .border(
                                    width = if (isHeroCover) 0.dp else 1.dp,
                                    color = if (hovered && !isHeroCover) colors.accent.copy(alpha = 0.55f) else colors.cardBorder,
                                    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = if (isHeroCover) 0.dp else 14.dp, bottomEnd = if (isHeroCover) 0.dp else 14.dp),
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = {
                                        if (i == displayIdx && absOff < 0.2f) {
                                            if (showingRemoveOptions) showingRemoveOptions = false else onOpen(entry)
                                        } else {
                                            snapToIndex(i)
                                        }
                                    },
                                ),
                        ) {
                            ComicCoverArtBox(
                                item = item,
                                loadCover = loadCover,
                                widthPx = 300,
                                showFallbackTitle = false,
                                cornerRadius = 0.dp,
                                isOffline = item.isOfflineUnavailable,
                                modifier = Modifier.fillMaxSize(),
                            )

                            if (sideCaptionAlpha > 0.02f) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(82.dp)
                                        .graphicsLayer { alpha = sideCaptionAlpha }
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                            ),
                                        ),
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .graphicsLayer { alpha = sideCaptionAlpha }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = entry.seriesTitle ?: cleanComicDisplayTitle(item.effectiveTitle),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    )
                                    val pill = when {
                                        isReading && item.progress.pageCount > 0 -> "p. $pageCurrent"
                                        entry.tomeBadge != null -> entry.tomeBadge
                                        entry.seriesTotalCount > 1 -> "${entry.seriesReadCount}/${entry.seriesTotalCount}"
                                        else -> ""
                                    }
                                    if (pill.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (isReading) colors.accent else Color.Black.copy(alpha = 0.50f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = pill,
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
                    }
                }

                // Centered pagination dots when multiple entries exist.
                if (activeCount > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in entries.indices) {
                            val selected = i == displayIdx
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .height(6.dp)
                                    .width(if (selected) 22.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) colors.accent else colors.textHint.copy(alpha = 0.45f),
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(role = Role.Button) { snapToIndex(i) },
                            )
                        }
                    }
                }
            }
        }

        // Unmistakable section break before the full library grid below.
        Spacer(Modifier.height(if (isCompact) 14.dp else 18.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Res.string.comic_library_full_collection_heading).uppercase(),
                color = colors.textMuted,
                maxLines = 1,
                softWrap = false,
                style = NoteeStyle().copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                ),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(colors.dividerSoft),
            )
        }
    }
}

@Composable
private fun HeroEditorialPanel(
    entry: ComicContinueEntry,
    isCompact: Boolean,
    progressTrackBg: Color,
    readGreen: Color,
    readGreenBg: Color,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onShowRemoveOptions: () -> Unit,
) {
    val colors = Notee.colors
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

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(Res.string.comic_continue_shelf_action),
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.insetBg.copy(alpha = if (colors.isDark) 0.7f else 0.9f))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onShowRemoveOptions)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            Text(
                text = cleanComicDisplayTitle(item.effectiveTitle),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (isCompact) 14.5.sp else 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = if (isCompact) 18.sp else 21.sp,
                ),
            )

            if (!isCompact && item.progress.pageCount > 0 && !isReading) {
                Text(
                    text = "${item.format.badgeLabel} · ${item.progress.pageCount} p.",
                    color = colors.textHint,
                    maxLines = 1,
                    style = NoteeStyle().copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 11.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                            fontSize = if (isCompact) 11.sp else 12.sp,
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
                                fontSize = if (isCompact) 11.sp else 12.sp,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(progressTrackBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (isReading) colors.accent else colors.text.copy(alpha = 0.65f)),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isCompact) 30.dp else 34.dp)
                        .clip(RoundedCornerShape(9.dp))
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
                        style = NoteeStyle().copy(
                            fontSize = if (isCompact) 12.sp else 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                Row(
                    modifier = Modifier
                        .height(if (isCompact) 30.dp else 34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(readGreenBg)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onMarkRead)
                        .padding(horizontal = if (isCompact) 10.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ComicCheckIcon,
                        contentDescription = null,
                        tint = readGreen,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comic_read_badge),
                        color = readGreen,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(
                            fontSize = if (isCompact) 11.5.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroRemoveOptionsPanel(
    entry: ComicContinueEntry,
    isCompact: Boolean,
    onPutBack: () -> Unit,
    onIgnore: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = Notee.colors
    val isSeries = entry.seriesTotalCount > 1
    val optionShape = RoundedCornerShape(10.dp)
    val label = entry.seriesTitle ?: cleanComicDisplayTitle(entry.item.effectiveTitle)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)) {
            Text(
                text = label,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = NoteeStyle().copy(
                    fontSize = if (isCompact) 12.5.sp else 13.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(optionShape)
                    .background(colors.insetBg)
                    .border(1.dp, colors.cardBorder, optionShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onPutBack)
                    .padding(horizontal = 11.dp, vertical = if (isCompact) 7.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(Res.string.comic_continue_put_back_title),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = if (isCompact) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = stringResource(Res.string.comic_continue_put_back_desc),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 10.5.sp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(optionShape)
                    .background(colors.error.copy(alpha = if (colors.isDark) 0.12f else 0.08f))
                    .border(1.dp, colors.error.copy(alpha = 0.28f), optionShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button, onClick = onIgnore)
                    .padding(horizontal = 11.dp, vertical = if (isCompact) 7.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(
                        if (isSeries) Res.string.comic_continue_ignore_series_title
                        else Res.string.comic_continue_ignore_item_title,
                    ),
                    color = colors.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = if (isCompact) 11.5.sp else 12.5.sp, fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = stringResource(Res.string.comic_continue_ignore_desc),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 10.5.sp),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onBack)
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = ActionbarIconPack.ChevronLeft,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(Res.string.comic_continue_back),
                color = colors.textMuted,
                style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}
