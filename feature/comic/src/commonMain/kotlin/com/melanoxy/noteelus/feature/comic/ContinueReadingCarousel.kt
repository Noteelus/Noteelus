package com.melanoxy.noteelus.feature.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cloud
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
import com.melanoxy.noteelus.core.resources.comic_drive_badge_available
import com.melanoxy.noteelus.core.resources.comic_drive_badge_uploading
import com.melanoxy.noteelus.core.resources.comic_drive_request_action
import com.melanoxy.noteelus.core.resources.comic_drive_waiting_disk
import com.melanoxy.noteelus.core.resources.comic_library_continue_reading
import com.melanoxy.noteelus.core.resources.comic_library_full_collection_heading
import com.melanoxy.noteelus.core.resources.comic_progress_page
import com.melanoxy.noteelus.core.resources.comic_read_badge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private fun floorMod(a: Int, n: Int): Int = ((a % n) + n) % n

private class CarouselGeometry(
    val heroWidthPx: Float,
    val coverWidthPx: Float,
    val cardHeightPx: Float,
    val sideGapPx: Float,
) {
    val s1 = 0.88f
    val s2 = 0.78f
    val s3 = 0.68f
    private val visW1 = coverWidthPx * s1
    private val visW2 = coverWidthPx * s2
    private val visW3 = coverWidthPx * s3
    private val c1 = (heroWidthPx + visW1) / 2f + sideGapPx
    private val c2 = c1 + (visW1 + visW2) / 2f + sideGapPx
    private val c3 = c2 + (visW2 + visW3) / 2f + sideGapPx
    private val stepOuter = c3 - c2

    fun centerX(signedOffset: Float): Float {
        val d = abs(signedOffset)
        val sign = if (signedOffset >= 0f) 1f else -1f
        return when {
            d <= 1f -> signedOffset * c1
            d <= 2f -> sign * (c1 + (d - 1f) * (c2 - c1))
            d <= 3f -> sign * (c2 + (d - 2f) * (c3 - c2))
            else -> sign * (c3 + (d - 3f) * stepOuter)
        }
    }

    fun scale(d: Float): Float = when {
        d <= 1f -> 1f - (1f - s1) * d
        d <= 2f -> s1 - (s1 - s2) * (d - 1f)
        d <= 3f -> s2 - (s2 - s3) * (d - 2f)
        else -> (s3 - 0.10f * (d - 3f)).coerceAtLeast(0.54f)
    }

    fun rawWidth(d: Float): Float {
        val sc = scale(d)
        val visW = if (d < 1f) heroWidthPx * (1f - d) + visW1 * d else coverWidthPx * sc
        return (visW / sc).coerceIn(coverWidthPx, heroWidthPx)
    }

    fun openness(d: Float): Float = (1f - d).coerceIn(0f, 1f)

    fun alpha(d: Float): Float = when {
        d <= 1f -> 1f - 0.14f * d
        d <= 2f -> 0.86f - 0.28f * (d - 1f)
        d <= 3.15f -> (0.58f - 0.36f * (d - 2f)).coerceIn(0.14f, 0.58f)
        else -> (0.14f * (1f - (d - 3.15f) / 0.55f)).coerceIn(0f, 0.14f)
    }
}

private val CarouselCardCornerRadius = 15.dp

@Immutable
internal data class ContinueCarouselSelection(
    val entryId: String,
    val storedName: String,
    val ignoreKey: String,
)

internal fun ComicContinueEntry.toSelection(): ContinueCarouselSelection =
    ContinueCarouselSelection(
        entryId = id,
        storedName = item.storedName,
        ignoreKey = ignoreKey,
    )

/**
 * Resolves the index in [entries] matching [selection] with fallback precedence:
 * 1. Exact [ComicContinueEntry.id]
 * 2. Same comic [ComicLibraryItem.storedName] (e.g. NEXT_IN_SERIES promoted to READING)
 * 3. Same series [ComicContinueEntry.ignoreKey] (e.g. tome marked read, advancing to next tome)
 * Returns -1 if [selection] is no longer present in [entries], or 0 when [selection] is null.
 */
internal fun resolveContinueCarouselIndex(
    entries: List<ComicContinueEntry>,
    selection: ContinueCarouselSelection?,
): Int {
    if (entries.isEmpty()) return -1
    if (selection == null) return 0
    val byId = entries.indexOfFirst { it.id == selection.entryId }
    if (byId >= 0) return byId
    val byStoredName = entries.indexOfFirst { it.item.storedName == selection.storedName }
    if (byStoredName >= 0) return byStoredName
    val byIgnoreKey = entries.indexOfFirst { it.ignoreKey == selection.ignoreKey }
    if (byIgnoreKey >= 0) return byIgnoreKey
    return -1
}

@Immutable
internal data class ContinueUndoBanner(
    val entry: ComicContinueEntry,
    val wasIgnored: Boolean,
    val previousDismissedAt: Long?,
)

/**
 * Large, centered, infinite Continue Reading hero carousel with zero-recomposition linear
 * unfolding geometry and jitter-free hover states:
 * - Unbounded circular scroll keeps both sides filled symmetrically at all times (3 left +
 *   centered Hero + 3 right when there are 7+ items).
 * - Deferred layout/graphicsLayer reads ensure smooth 60/120fps transitions with constant gaps,
 *   zero rubber-band wobble, and zero hover scale oscillation.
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
    selectedEntry: ContinueCarouselSelection? = null,
    onSelectionChange: (ContinueCarouselSelection?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty() && undoBanner == null) return

    val colors = Notee.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cardHeight = if (isCompact) 192.dp else 232.dp
    val coverWidth = if (isCompact) 124.dp else 154.dp
    val heroWidth = if (isCompact) 324.dp else 468.dp
    val stageHeight = if (isCompact) 216.dp else 256.dp
    val sideGap = if (isCompact) 14.dp else 22.dp

    val cardHeightPx = with(density) { cardHeight.toPx() }
    val coverWidthPx = with(density) { coverWidth.toPx() }
    val heroWidthPx = with(density) { heroWidth.toPx() }
    val sideGapPx = with(density) { sideGap.toPx() }
    val liftThresholdPx = with(density) { 56.dp.toPx() }
    val liftOutPx = with(density) { 120.dp.toPx() }

    val geometry = remember(heroWidthPx, coverWidthPx, cardHeightPx, sideGapPx) {
        CarouselGeometry(
            heroWidthPx = heroWidthPx,
            coverWidthPx = coverWidthPx,
            cardHeightPx = cardHeightPx,
            sideGapPx = sideGapPx,
        )
    }

    val initialIdx = remember {
        val resolved = resolveContinueCarouselIndex(entries, selectedEntry)
        if (resolved >= 0) resolved else 0
    }
    val scrollPos = remember { Animatable(initialIdx.toFloat()) }
    val liftPx = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var showingRemoveOptions by remember { mutableStateOf(false) }

    val n = entries.size
    val slotA by remember { derivedStateOf { floor(scrollPos.value).toInt() } }
    val activeSlot by remember { derivedStateOf { scrollPos.value.roundToInt() } }
    val latestOnSelectionChange by rememberUpdatedState(onSelectionChange)

    LaunchedEffect(activeSlot, scrollPos.isRunning, isDragging, n) {
        if (n <= 0 || isDragging || scrollPos.isRunning) return@LaunchedEffect
        val settled = entries.getOrNull(floorMod(activeSlot, n)) ?: return@LaunchedEffect
        latestOnSelectionChange(settled.toSelection())
    }

    LaunchedEffect(entries, selectedEntry) {
        if (n <= 0) {
            scrollPos.snapTo(0f)
            showingRemoveOptions = false
            liftPx.snapTo(0f)
            return@LaunchedEffect
        }
        if (n == 1) {
            scrollPos.snapTo(0f)
            val only = entries[0].toSelection()
            if (only != selectedEntry) latestOnSelectionChange(only)
            showingRemoveOptions = false
            liftPx.snapTo(0f)
            return@LaunchedEffect
        }
        if (isDragging) return@LaunchedEffect
        val resolvedIdx = resolveContinueCarouselIndex(entries, selectedEntry)
        if (resolvedIdx >= 0) {
            val currentSlot = scrollPos.value.roundToInt()
            val currentIdx = floorMod(currentSlot, n)
            if (currentIdx != resolvedIdx) {
                val raw = floorMod(resolvedIdx - currentIdx, n)
                val delta = if (raw > n / 2) raw - n else raw
                scrollPos.snapTo((currentSlot + delta).toFloat())
            }
            val resolvedSel = entries[resolvedIdx].toSelection()
            if (resolvedSel != selectedEntry) {
                latestOnSelectionChange(resolvedSel)
            }
        } else {
            // Selected card was dismissed/ignored: stay on the current visual slot and adopt its replacement.
            val clampedIdx = floorMod(scrollPos.value.roundToInt(), n)
            entries.getOrNull(clampedIdx)?.let { latestOnSelectionChange(it.toSelection()) }
        }
        showingRemoveOptions = false
        liftPx.snapTo(0f)
    }

    val displayIdx = if (n > 0) floorMod(activeSlot, n) else 0
    val activeEntry = entries.getOrNull(displayIdx)
    val activeCount = n

    val animateToSlot: (Int) -> Unit = remember(n, scope) {
        { targetSlot ->
            if (n > 0) {
                showingRemoveOptions = false
                scope.launch {
                    liftPx.snapTo(0f)
                    scrollPos.animateTo(
                        targetSlot.toFloat(),
                        tween(durationMillis = 340, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    val snapToIndex: (Int) -> Unit = { targetIdx ->
        if (n > 1) {
            val settledSlot = scrollPos.targetValue.roundToInt()
            val currentIdx = floorMod(settledSlot, n)
            val raw = floorMod(targetIdx - currentIdx, n)
            val delta = if (raw > n / 2) raw - n else raw
            animateToSlot(settledSlot + delta)
        }
    }

    val stepBy: (Int) -> Unit = { delta ->
        if (n > 1) {
            val settledSlot = scrollPos.targetValue.roundToInt()
            animateToSlot(settledSlot + delta)
        }
    }

    val containerShape = RoundedCornerShape(18.dp)
    val containerBg = if (colors.isDark) Color.White.copy(alpha = 0.035f) else colors.insetBg.copy(alpha = 0.72f)
    val heroBg = if (colors.isDark) colors.menuBg else colors.cardBg
    val detailsWidth = heroWidth - coverWidth
    val readGreen = if (colors.isDark) Color(0xFF4CC38A) else Color(0xFF1E7E4B)
    val readGreenBg = readGreen.copy(alpha = if (colors.isDark) 0.18f else 0.13f)
    val progressTrackBg = if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.insetBg
    val heroAccentBorder = colors.accent.copy(alpha = if (colors.isDark) 0.44f else 0.38f)

    val visibleSlots = remember(n, slotA) {
        when {
            n <= 0 -> emptyList()
            n == 1 -> listOf(0)
            n >= 9 -> ((slotA - 3)..(slotA + 4)).toList()
            else -> {
                val start = slotA - (n - 1) / 2
                (start until (start + n)).toList()
            }
        }
    }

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
                val dragStepPx = (coverWidthPx + sideGapPx).coerceAtLeast(120f)
                val showLiftHint by remember(liftThresholdPx) {
                    derivedStateOf { (-liftPx.value / liftThresholdPx).coerceIn(0f, 1f) > 0.08f }
                }

                // Fixed-height GPU stage — deferred layout/graphicsLayer reads, zero recomposition during swipe.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stageHeight)
                        .clipToBounds()
                        .pointerInput(n) {
                            if (n <= 1) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    showingRemoveOptions = false
                                    scope.launch { liftPx.snapTo(0f) }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val deltaIndex = -dragAmount / dragStepPx
                                    scope.launch { scrollPos.snapTo(scrollPos.value + deltaIndex) }
                                },
                                onDragEnd = {
                                    isDragging = false
                                    val target = scrollPos.value.roundToInt()
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f),
                                        )
                                    }
                                },
                                onDragCancel = {
                                    isDragging = false
                                    val target = scrollPos.value.roundToInt()
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f),
                                        )
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (showLiftHint) {
                        val liftProgress = (-liftPx.value / liftThresholdPx).coerceIn(0f, 1f)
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

                    val latestShowingRemove by rememberUpdatedState(showingRemoveOptions)
                    val latestEntries by rememberUpdatedState(entries)
                    val latestOnOpen by rememberUpdatedState(onOpen)
                    val latestOnMarkRead by rememberUpdatedState(onMarkRead)
                    val latestOnDismiss by rememberUpdatedState(onDismiss)
                    val latestOnIgnore by rememberUpdatedState(onIgnore)
                    val scrollPosProvider = remember { { scrollPos.value } }
                    val liftPxProvider = remember { { liftPx.value } }

                    for (slot in visibleSlots) {
                        key(slot) {
                            val entry = latestEntries[floorMod(slot, n)]
                            val isActiveHero = slot == activeSlot
                            val composeDetails = n == 1 || abs(slot - slotA) <= 2
                            CarouselSlotCard(
                                slot = slot,
                                slotA = slotA,
                                entry = entry,
                                geometry = geometry,
                                coverWidth = coverWidth,
                                detailsWidth = detailsWidth,
                                cardHeight = cardHeight,
                                heroBg = heroBg,
                                heroAccentBorder = heroAccentBorder,
                                progressTrackBg = progressTrackBg,
                                readGreen = readGreen,
                                readGreenBg = readGreenBg,
                                isCompact = isCompact,
                                isDark = colors.isDark,
                                isActiveHero = isActiveHero,
                                composeDetails = composeDetails,
                                showRemoveOptions = isActiveHero && showingRemoveOptions,
                                scrollPosProvider = scrollPosProvider,
                                liftPxProvider = liftPxProvider,
                                liftThresholdPx = liftThresholdPx,
                                liftOutPx = liftOutPx,
                                loadCover = loadCover,
                                onCardTap = {
                                    val dist = abs(slot - scrollPos.value)
                                    if (dist < 0.2f) {
                                        if (latestShowingRemove) {
                                            showingRemoveOptions = false
                                        } else {
                                            latestOnSelectionChange(entry.toSelection())
                                            latestOnOpen(entry)
                                        }
                                    } else {
                                        animateToSlot(slot)
                                    }
                                },
                                onOpen = {
                                    val dist = abs(slot - scrollPos.value)
                                    if (dist < 0.2f) {
                                        latestOnSelectionChange(entry.toSelection())
                                        latestOnOpen(entry)
                                    } else {
                                        animateToSlot(slot)
                                    }
                                },
                                onMarkRead = {
                                    latestOnSelectionChange(entry.toSelection())
                                    latestOnMarkRead(entry)
                                },
                                onShowRemoveOptions = {
                                    val dist = abs(slot - scrollPos.value)
                                    if (dist >= 0.2f) animateToSlot(slot)
                                    showingRemoveOptions = true
                                },
                                onPutBack = {
                                    showingRemoveOptions = false
                                    latestOnDismiss(entry)
                                },
                                onIgnore = {
                                    showingRemoveOptions = false
                                    latestOnIgnore(entry)
                                },
                                onBackFromRemove = { showingRemoveOptions = false },
                                onVerticalLiftDrag = { dragAmount ->
                                    if (!latestShowingRemove && abs(slot - scrollPos.value) < 0.25f) {
                                        val next = (liftPx.value + dragAmount).coerceIn(-liftOutPx, 0f)
                                        if (next < 0f || liftPx.value < 0f) {
                                            scope.launch { liftPx.snapTo(next) }
                                        }
                                    }
                                },
                                onVerticalLiftEnd = {
                                    if (liftPx.value <= -liftThresholdPx) {
                                        scope.launch {
                                            liftPx.animateTo(-liftOutPx, tween(160))
                                            latestOnDismiss(entry)
                                            liftPx.snapTo(0f)
                                        }
                                    } else {
                                        scope.launch {
                                            liftPx.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f))
                                        }
                                    }
                                },
                                onVerticalLiftCancel = {
                                    scope.launch {
                                        liftPx.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f))
                                    }
                                },
                            )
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
    interactive: Boolean = true,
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
                        .clickable(enabled = interactive, role = Role.Button, onClick = onShowRemoveOptions)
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

            if (item.driveBackingState != ComicDriveBackingState.NONE) {
                val badgeTint = when (item.driveBackingState) {
                    ComicDriveBackingState.AVAILABLE -> readGreen
                    ComicDriveBackingState.REQUESTED, ComicDriveBackingState.UPLOADING -> colors.accent
                    ComicDriveBackingState.NONE -> colors.textMuted
                }
                val badgeText = when (item.driveBackingState) {
                    ComicDriveBackingState.AVAILABLE -> stringResource(Res.string.comic_drive_badge_available)
                    ComicDriveBackingState.REQUESTED -> stringResource(Res.string.comic_drive_waiting_disk)
                    ComicDriveBackingState.UPLOADING ->
                        stringResource(Res.string.comic_drive_badge_uploading, ((item.driveUploadProgress ?: 0f) * 100f).toInt().coerceIn(0, 99))
                    ComicDriveBackingState.NONE -> ""
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Cloud,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = badgeText,
                        color = badgeTint,
                        maxLines = 1,
                        softWrap = false,
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    )
                }
            } else if (!isCompact && item.progress.pageCount > 0 && !isReading) {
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
                        .clickable(enabled = interactive, role = Role.Button, onClick = onOpen),
                    contentAlignment = Alignment.Center,
                ) {
                    val ctaLabel = when {
                        item.isOfflineUnavailable && item.driveBackingState == ComicDriveBackingState.REQUESTED ->
                            stringResource(Res.string.comic_drive_waiting_disk)
                        item.isOfflineUnavailable ->
                            stringResource(Res.string.comic_drive_request_action)
                        isReading -> stringResource(Res.string.comic_continue_resume)
                        else -> stringResource(Res.string.comic_continue_read_next)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (item.isOfflineUnavailable) {
                            Icon(
                                imageVector = ActionbarIconPack.Cloud,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = ctaLabel,
                            color = colors.onAccent,
                            maxLines = 1,
                            softWrap = false,
                            style = NoteeStyle().copy(
                                fontSize = if (isCompact) 12.sp else 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .height(if (isCompact) 30.dp else 34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(readGreenBg)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(enabled = interactive, role = Role.Button, onClick = onMarkRead)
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

@Composable
private fun CarouselSlotCard(
    slot: Int,
    slotA: Int,
    entry: ComicContinueEntry,
    geometry: CarouselGeometry,
    coverWidth: Dp,
    detailsWidth: Dp,
    cardHeight: Dp,
    heroBg: Color,
    heroAccentBorder: Color,
    progressTrackBg: Color,
    readGreen: Color,
    readGreenBg: Color,
    isCompact: Boolean,
    isDark: Boolean,
    isActiveHero: Boolean,
    composeDetails: Boolean,
    showRemoveOptions: Boolean,
    scrollPosProvider: () -> Float,
    liftPxProvider: () -> Float,
    liftThresholdPx: Float,
    liftOutPx: Float,
    loadCover: suspend (ComicLibraryItem, Int) -> ComicPageImage?,
    onCardTap: () -> Unit,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onShowRemoveOptions: () -> Unit,
    onPutBack: () -> Unit,
    onIgnore: () -> Unit,
    onBackFromRemove: () -> Unit,
    onVerticalLiftDrag: (Float) -> Unit,
    onVerticalLiftEnd: () -> Unit,
    onVerticalLiftCancel: () -> Unit,
) {
    val colors = Notee.colors
    val interaction = remember(entry.id) { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val hoverBoostAlpha by animateFloatAsState(
        targetValue = if (hovered && !isActiveHero) 0.12f else 0f,
        animationSpec = tween(140),
    )
    val baseBorderColor = lerp(colors.cardBorder, heroAccentBorder, if (isActiveHero) 1f else 0f)
    val borderColor by animateColorAsState(
        targetValue = if (hovered && !isActiveHero) colors.accent.copy(alpha = 0.62f) else baseBorderColor,
        animationSpec = tween(140),
    )
    val isReading = entry.kind == ComicContinueKind.READING
    val item = entry.item
    val pageCurrent = (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount.coerceAtLeast(1))
    val cardHeightPx = geometry.cardHeightPx
    val boxWidthDp = if (composeDetails) coverWidth + detailsWidth else coverWidth
    val boxWidthPx = if (composeDetails) geometry.heroWidthPx else geometry.coverWidthPx
    val clipShapePath = remember { Path() }

    // 100% zero-measure GPU-only card: fixed layout size, left-pivot scale/translate,
    // reusable clipPath + lightweight 2-layer shadow (drawn only while unfolded) + crisp border.
    Box(
        modifier = Modifier
            .zIndex(if (isActiveHero) 10f else (9f - abs(slot - slotA)).coerceAtLeast(0f))
            .width(boxWidthDp)
            .height(cardHeight)
            .graphicsLayer {
                val signedOffset = slot - scrollPosProvider()
                val d = abs(signedOffset)
                val sc = geometry.scale(d)
                val rawW = geometry.rawWidth(d)
                val visW = rawW * sc
                val baseAlpha = geometry.alpha(d)
                val currentLift = if (isActiveHero) liftPxProvider() else 0f
                val liftRotation = if (isActiveHero) (currentLift / (cardHeightPx * 0.18f)).coerceIn(-3.5f, 0f) else 0f
                val liftFade = if (isActiveHero) (1f + currentLift / (liftOutPx * 2.2f)).coerceIn(0.45f, 1f) else 1f
                transformOrigin = TransformOrigin(0f, 0.5f)
                translationX = geometry.centerX(signedOffset) - visW / 2f + boxWidthPx / 2f
                translationY = currentLift
                scaleX = sc
                scaleY = sc
                rotationZ = liftRotation
                alpha = ((baseAlpha + hoverBoostAlpha) * liftFade).coerceIn(0f, 1f)
            }
            .drawWithContent {
                val d = abs(slot - scrollPosProvider())
                val rawW = geometry.rawWidth(d).coerceAtMost(size.width)
                val openness = geometry.openness(d)
                val h = size.height
                val r = CarouselCardCornerRadius.toPx()

                // Lightweight 2-layer shadow drawn only for unfolding/hero card (keeps iPad 120fps smooth).
                if (openness > 0.08f) {
                    val ambSpread = 5.dp.toPx()
                    val ambDy = 5.dp.toPx()
                    drawRoundRect(
                        color = Color.Black.copy(alpha = (if (isDark) 0.16f else 0.045f) * openness),
                        topLeft = Offset(-ambSpread, ambDy - ambSpread * 0.4f),
                        size = Size(rawW + ambSpread * 2f, h + ambSpread * 1.4f),
                        cornerRadius = CornerRadius(r + ambSpread * 0.6f, r + ambSpread * 0.6f),
                    )
                    val cntSpread = 1.dp.toPx()
                    val cntDy = 2.dp.toPx()
                    drawRoundRect(
                        color = Color.Black.copy(alpha = (if (isDark) 0.24f else 0.07f) * openness),
                        topLeft = Offset(-cntSpread, cntDy - cntSpread * 0.4f),
                        size = Size(rawW + cntSpread * 2f, h + cntSpread * 1.4f),
                        cornerRadius = CornerRadius(r + cntSpread * 0.6f, r + cntSpread * 0.6f),
                    )
                }

                clipShapePath.reset()
                clipShapePath.addRoundRect(RoundRect(0f, 0f, rawW, h, CornerRadius(r, r)))
                clipPath(clipShapePath) {
                    drawRect(color = heroBg, size = Size(rawW, h))
                    this@drawWithContent.drawContent()
                }
                val liveBorder = if (hovered && !isActiveHero) {
                    borderColor
                } else {
                    lerp(borderColor, heroAccentBorder, openness)
                }
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx / 2f
                drawRoundRect(
                    color = liveBorder,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size((rawW - strokePx).coerceAtLeast(1f), (h - strokePx).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius((r - halfStroke).coerceAtLeast(0f), (r - halfStroke).coerceAtLeast(0f)),
                    style = Stroke(width = strokePx),
                )
            },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left album cover (fixed width, zero reflow while unfolding).
            Box(
                modifier = Modifier
                    .width(coverWidth)
                    .height(cardHeight)
                    .hoverable(interaction)
                    .pointerInput(entry.id, slot) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, dragAmount -> onVerticalLiftDrag(dragAmount) },
                            onDragEnd = { onVerticalLiftEnd() },
                            onDragCancel = { onVerticalLiftCancel() },
                        )
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onCardTap,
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

                val captionMod = Modifier.graphicsLayer {
                    val openness = geometry.openness(abs(slot - scrollPosProvider()))
                    alpha = (1f - openness * 1.5f).coerceIn(0f, 1f)
                }
                Box(
                    modifier = captionMod
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(82.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                        ),
                )
                Column(
                    modifier = captionMod
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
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

            // Right editorial details pane (pre-composed for adjacent slots so zero frame-2 hitch).
            if (composeDetails) {
                Box(
                    modifier = Modifier
                        .width(detailsWidth)
                        .height(cardHeight)
                        .then(
                            if (isActiveHero) {
                                Modifier.pointerInput(entry.id, slot) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { _, dragAmount -> onVerticalLiftDrag(dragAmount) },
                                        onDragEnd = { onVerticalLiftEnd() },
                                        onDragCancel = { onVerticalLiftCancel() },
                                    )
                                }
                            } else {
                                Modifier
                            },
                        )
                        .graphicsLayer {
                            val openness = geometry.openness(abs(slot - scrollPosProvider()))
                            alpha = ((openness - 0.16f) / 0.64f).coerceIn(0f, 1f)
                        }
                        .padding(
                            horizontal = if (isCompact) 13.dp else 18.dp,
                            vertical = if (isCompact) 12.dp else 16.dp,
                        ),
                ) {
                    HeroEditorialPanel(
                        entry = entry,
                        isCompact = isCompact,
                        progressTrackBg = progressTrackBg,
                        readGreen = readGreen,
                        readGreenBg = readGreenBg,
                        onOpen = onOpen,
                        onMarkRead = onMarkRead,
                        onShowRemoveOptions = onShowRemoveOptions,
                        interactive = isActiveHero,
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showRemoveOptions,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier.fillMaxSize().background(heroBg),
                    ) {
                        HeroRemoveOptionsPanel(
                            entry = entry,
                            isCompact = isCompact,
                            onPutBack = onPutBack,
                            onIgnore = onIgnore,
                            onBack = onBackFromRemove,
                        )
                    }
                }
            }
        }
    }
}
