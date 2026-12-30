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
import androidx.compose.foundation.layout.requiredWidth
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import kotlin.math.floor
import kotlin.math.roundToInt

private fun floorMod(a: Int, n: Int): Int = ((a % n) + n) % n

private fun carouselScaleForDistance(d: Float): Float = when {
    d <= 1f -> 1f - 0.14f * d
    d <= 2f -> 0.86f - 0.12f * (d - 1f)
    else -> (0.74f - 0.12f * (d - 2f)).coerceAtLeast(0.56f)
}

private fun carouselAlphaForDistance(d: Float): Float = when {
    d <= 1f -> 1f - 0.16f * d
    d <= 2f -> 0.84f - 0.30f * (d - 1f)
    d <= 3.2f -> (0.54f - 0.34f * (d - 2f)).coerceIn(0.14f, 0.54f)
    else -> (0.14f * (1f - (d - 3.2f) / 0.6f)).coerceIn(0f, 0.14f)
}

@Immutable
internal data class ContinueUndoBanner(
    val entry: ComicContinueEntry,
    val wasIgnored: Boolean,
    val previousDismissedAt: Long?,
)

/**
 * Large, centered, infinite Continue Reading hero carousel with partition-of-unity unfolding
 * transitions and clear visual separation from the full library grid below:
 * - Unbounded circular scroll keeps both sides filled symmetrically at all times (3 left +
 *   centered Hero + 3 right when there are 7+ items).
 * - Partition-of-unity unfolding guarantees constant gaps between adjacent items with zero
 *   cover-over-text collisions and zero `Modifier.shadow` re-rasterizations on morphing cards.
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
    val stageHeight = if (isCompact) 212.dp else 252.dp
    val sideGap = if (isCompact) 14.dp else 22.dp

    val cardHeightPx = with(density) { cardHeight.toPx() }
    val coverWidthPx = with(density) { coverWidth.toPx() }
    val heroWidthPx = with(density) { heroWidth.toPx() }
    val sideGapPx = with(density) { sideGap.toPx() }
    val liftThresholdPx = with(density) { 56.dp.toPx() }
    val liftOutPx = with(density) { 120.dp.toPx() }

    val scrollPos = remember { Animatable(0f) }
    val liftPx = remember { Animatable(0f) }
    var showingRemoveOptions by remember { mutableStateOf(false) }

    val n = entries.size
    LaunchedEffect(n) {
        if (n <= 1) {
            scrollPos.snapTo(0f)
        }
        showingRemoveOptions = false
        liftPx.snapTo(0f)
    }

    val activeSlot = if (n > 0) scrollPos.value.roundToInt() else 0
    val displayIdx = if (n > 0) floorMod(activeSlot, n) else 0
    val settledSlot = if (n > 0) scrollPos.targetValue.roundToInt() else 0
    val activeEntry = entries.getOrNull(displayIdx)
    val activeCount = n

    val animateToSlot: (Int) -> Unit = { targetSlot ->
        if (n > 0) {
            showingRemoveOptions = false
            scope.launch {
                liftPx.snapTo(0f)
                scrollPos.animateTo(
                    targetSlot.toFloat(),
                    spring(dampingRatio = 0.88f, stiffness = 280f),
                )
            }
        }
    }

    val snapToIndex: (Int) -> Unit = { targetIdx ->
        if (n > 1) {
            val currentIdx = floorMod(settledSlot, n)
            val raw = floorMod(targetIdx - currentIdx, n)
            val delta = if (raw > n / 2) raw - n else raw
            animateToSlot(settledSlot + delta)
        }
    }

    val stepBy: (Int) -> Unit = { delta ->
        if (n > 1) {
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
                val currentLift = liftPx.value
                val liftRotation = (currentLift / (cardHeightPx * 0.18f)).coerceIn(-3.5f, 0f)
                val liftFade = (1f + currentLift / (liftOutPx * 2.2f)).coerceIn(0.45f, 1f)

                val pos = scrollPos.value
                val slotA = floor(pos).toInt()
                val slotB = slotA + 1
                val t = (pos - slotA).coerceIn(0f, 1f)

                val visibleSlots = remember(n, slotA, slotB, pos) {
                    when {
                        n <= 0 -> emptyList()
                        n == 1 -> listOf(0)
                        n >= 9 -> ((slotA - 3)..(slotB + 3)).toList()
                        else -> {
                            val start = floor(pos - (n - 1) / 2f).toInt()
                            (start until (start + n)).toList()
                        }
                    }
                }

                // Partition-of-unity unfolding:
                // Only slotA (1 - t) and slotB (t) unfold, so every adjacent gap stays
                // strictly equal to sideGapPx at every frame with zero cover-over-text overlap.
                val rawWidths = HashMap<Int, Float>(visibleSlots.size * 2)
                val visWidths = HashMap<Int, Float>(visibleSlots.size * 2)
                val opennessMap = HashMap<Int, Float>(visibleSlots.size * 2)
                val scaleMap = HashMap<Int, Float>(visibleSlots.size * 2)
                val alphaMap = HashMap<Int, Float>(visibleSlots.size * 2)
                for (s in visibleSlots) {
                    val absOff = abs(s - pos)
                    val openness = when {
                        n == 1 -> 1f
                        s == slotA -> 1f - t
                        s == slotB -> t
                        else -> 0f
                    }
                    val sc = carouselScaleForDistance(absOff)
                    val rawW = coverWidthPx + (heroWidthPx - coverWidthPx) * openness
                    opennessMap[s] = openness
                    scaleMap[s] = sc
                    alphaMap[s] = carouselAlphaForDistance(absOff)
                    rawWidths[s] = rawW
                    visWidths[s] = rawW * sc
                }

                val centerXMap = HashMap<Int, Float>(visibleSlots.size * 2)
                if (n == 1) {
                    centerXMap[0] = 0f
                } else if (visibleSlots.isNotEmpty()) {
                    val minSlot = visibleSlots.first()
                    val maxSlot = visibleSlots.last()
                    val visWA = visWidths[slotA] ?: (coverWidthPx * carouselScaleForDistance(abs(slotA - pos)))
                    val visWB = visWidths[slotB] ?: (coverWidthPx * carouselScaleForDistance(abs(slotB - pos)))
                    val pairSpan = (visWA + visWB) / 2f + sideGapPx
                    val centerA = -t * pairSpan
                    val centerB = (1f - t) * pairSpan
                    centerXMap[slotA] = centerA
                    centerXMap[slotB] = centerB

                    var leftEdge = centerA - visWA / 2f
                    for (s in (slotA - 1) downTo minSlot) {
                        val vw = visWidths[s] ?: continue
                        val cx = leftEdge - sideGapPx - vw / 2f
                        centerXMap[s] = cx
                        leftEdge = cx - vw / 2f
                    }

                    var rightEdge = centerB + visWB / 2f
                    for (s in (slotB + 1)..maxSlot) {
                        val vw = visWidths[s] ?: continue
                        val cx = rightEdge + sideGapPx + vw / 2f
                        centerXMap[s] = cx
                        rightEdge = cx + vw / 2f
                    }
                }

                // Fixed-height GPU stage — no LazyRow, no shadow re-rasterization on morphing cards.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stageHeight)
                        .clipToBounds()
                        .pointerInput(n) {
                            if (n <= 1) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    showingRemoveOptions = false
                                    scope.launch { liftPx.snapTo(0f) }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val deltaIndex = -dragAmount / dragStepPx
                                    scope.launch { scrollPos.snapTo(scrollPos.value + deltaIndex) }
                                },
                                onDragEnd = {
                                    val target = scrollPos.value.roundToInt()
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = 0.88f, stiffness = 280f),
                                        )
                                    }
                                },
                                onDragCancel = {
                                    val target = scrollPos.value.roundToInt()
                                    scope.launch {
                                        scrollPos.animateTo(
                                            target.toFloat(),
                                            spring(dampingRatio = 0.88f, stiffness = 280f),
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

                    val heroAccentBorder = colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.36f)

                    for (slot in visibleSlots) {
                        val cx = centerXMap[slot]
                        val rawW = rawWidths[slot]
                        if (cx != null && rawW != null) {
                            key(slot) {
                                val openness = opennessMap[slot] ?: 0f
                            val sc = scaleMap[slot] ?: 1f
                            val baseAlpha = alphaMap[slot] ?: 0f
                            val absOff = abs(slot - pos)
                            val entry = entries[floorMod(slot, n)]
                            val isActiveHero = slot == activeSlot
                            val isReading = entry.kind == ComicContinueKind.READING
                            val item = entry.item
                            val pageCurrent = (item.progress.currentPage + 1).coerceAtMost(item.progress.pageCount.coerceAtLeast(1))
                            val cornerRadius = (14f + 2f * openness).dp
                            val cardShape = RoundedCornerShape(cornerRadius)
                            val interaction = remember(entry.id) { MutableInteractionSource() }
                            val hovered by interaction.collectIsHoveredAsState()
                            val borderColor = when {
                                hovered && openness < 0.35f -> colors.accent.copy(alpha = 0.55f)
                                else -> lerp(colors.cardBorder, heroAccentBorder, openness)
                            }
                            val finalScale = if (hovered && openness < 0.35f) sc * 1.035f else sc
                            val finalAlpha = if (isActiveHero) baseAlpha * liftFade else baseAlpha
                            val sideCaptionAlpha = (1f - openness * 1.45f).coerceIn(0f, 1f)

                            Box(
                                modifier = Modifier
                                    .zIndex(10f - absOff)
                                    .width(with(density) { rawW.toDp() })
                                    .height(cardHeight)
                                    .graphicsLayer {
                                        translationX = cx
                                        translationY = if (isActiveHero) currentLift else 0f
                                        scaleX = finalScale
                                        scaleY = finalScale
                                        rotationZ = if (isActiveHero) liftRotation else 0f
                                        alpha = finalAlpha
                                    }
                                    .clip(cardShape)
                                    .background(heroBg)
                                    .border(1.dp, borderColor, cardShape)
                                    .then(
                                        if (isActiveHero && !showingRemoveOptions) {
                                            Modifier.pointerInput(entry.id, showingRemoveOptions) {
                                                detectVerticalDragGestures(
                                                    onVerticalDrag = { _, dragAmount ->
                                                        val next = (liftPx.value + dragAmount).coerceIn(-liftOutPx, 0f)
                                                        if (next < 0f || liftPx.value < 0f) {
                                                            scope.launch { liftPx.snapTo(next) }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        if (liftPx.value <= -liftThresholdPx) {
                                                            val targetEntry = entry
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
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    // Left album cover (fixed width, zero reflow while unfolding).
                                    Box(
                                        modifier = Modifier
                                            .width(coverWidth)
                                            .fillMaxHeight()
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(
                                                interactionSource = interaction,
                                                indication = null,
                                                role = Role.Button,
                                                onClick = {
                                                    if (isActiveHero && absOff < 0.2f) {
                                                        if (showingRemoveOptions) showingRemoveOptions = false else onOpen(entry)
                                                    } else {
                                                        animateToSlot(slot)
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

                                    // Right editorial details pane (fixed-width inner box, clipped while unfolding).
                                    if (openness > 0.04f) {
                                        val paneAlpha = ((openness - 0.16f) / 0.64f).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clipToBounds(),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .requiredWidth(detailsWidth)
                                                    .fillMaxHeight()
                                                    .align(Alignment.CenterStart)
                                                    .graphicsLayer { alpha = paneAlpha }
                                                    .padding(
                                                        horizontal = if (isCompact) 13.dp else 18.dp,
                                                        vertical = if (isCompact) 12.dp else 16.dp,
                                                    ),
                                            ) {
                                                if (isActiveHero) {
                                                    AnimatedContent(
                                                        targetState = showingRemoveOptions,
                                                        transitionSpec = {
                                                            (fadeIn(tween(170)) + slideInHorizontally(tween(200)) { it / 12 }) togetherWith
                                                                (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 14 })
                                                        },
                                                        modifier = Modifier.fillMaxSize(),
                                                    ) { showOptions ->
                                                        if (showOptions) {
                                                            HeroRemoveOptionsPanel(
                                                                entry = entry,
                                                                isCompact = isCompact,
                                                                onPutBack = {
                                                                    showingRemoveOptions = false
                                                                    onDismiss(entry)
                                                                },
                                                                onIgnore = {
                                                                    showingRemoveOptions = false
                                                                    onIgnore(entry)
                                                                },
                                                                onBack = { showingRemoveOptions = false },
                                                            )
                                                        } else {
                                                            HeroEditorialPanel(
                                                                entry = entry,
                                                                isCompact = isCompact,
                                                                progressTrackBg = progressTrackBg,
                                                                readGreen = readGreen,
                                                                readGreenBg = readGreenBg,
                                                                onOpen = { onOpen(entry) },
                                                                onMarkRead = { onMarkRead(entry) },
                                                                onShowRemoveOptions = { showingRemoveOptions = true },
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    HeroEditorialPanel(
                                                        entry = entry,
                                                        isCompact = isCompact,
                                                        progressTrackBg = progressTrackBg,
                                                        readGreen = readGreen,
                                                        readGreenBg = readGreenBg,
                                                        onOpen = { animateToSlot(slot) },
                                                        onMarkRead = { onMarkRead(entry) },
                                                        onShowRemoveOptions = {
                                                            animateToSlot(slot)
                                                            showingRemoveOptions = true
                                                        },
                                                    )
                                                }
                                            }
                                        }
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
