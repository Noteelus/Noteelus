package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicPageImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class ComicReaderPopover {
    NONE,
    IMAGE_ADJUST,
    COMIC_INFO,
    BOOKMARKS,
    NOTE_ACTIONS,
    GOTO_PAGE,
    TRANSLATION,
}

/**
 * Pure vertical smart-scroll step computation (YACReader Fit-Width reading ergonomics):
 * when a page is taller than the viewport, advancing scrolls down in comfortable increments before
 * turning to the next page (resetting scroll to top). Going backward scrolls up first, then turns
 * to the previous page at the bottom.
 */
data class SmartScrollDecision(
    val nextScrollY: Float,
    val turnPageDelta: Int, // -1, 0, or +1
)

fun computeSmartVerticalStep(
    currentScrollY: Float,
    maxScrollY: Float,
    viewportHeight: Float,
    forward: Boolean,
): SmartScrollDecision {
    if (maxScrollY <= 6f || viewportHeight <= 0f) {
        return SmartScrollDecision(nextScrollY = 0f, turnPageDelta = if (forward) 1 else -1)
    }
    val step = (viewportHeight * 0.78f).coerceAtLeast(120f)
    return if (forward) {
        if (currentScrollY >= maxScrollY - 6f) {
            SmartScrollDecision(nextScrollY = 0f, turnPageDelta = 1)
        } else {
            SmartScrollDecision(nextScrollY = (currentScrollY + step).coerceAtMost(maxScrollY), turnPageDelta = 0)
        }
    } else {
        if (currentScrollY <= 6f) {
            SmartScrollDecision(nextScrollY = Float.MAX_VALUE, turnPageDelta = -1)
        } else {
            SmartScrollDecision(nextScrollY = (currentScrollY - step).coerceAtLeast(0f), turnPageDelta = 0)
        }
    }
}

@Stable
class ComicReaderController(
    private val scope: CoroutineScope,
    private val preferences: ComicReaderPreferences?,
    private val comicKey: String = "",
    initialPage: Int = 0,
    initialBookmarks: List<Int> = emptyList(),
    initialDirectionOverride: ComicReadingDirection? = null,
    initialOffsetOverride: Int? = null,
    private val onProgressChanged: (
        currentPage: Int,
        pageCount: Int,
        isRead: Boolean,
        bookmarks: List<Int>,
        directionOverride: ComicReadingDirection?,
        offsetOverride: Int?,
    ) -> Unit = { _, _, _, _, _, _ -> },
) {
    var session by mutableStateOf<ComicBookSession?>(null)
        private set
    var pageCache by mutableStateOf<ComicPageCache?>(null)
        private set
    var isLoadingSession by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var downloadProgress by mutableStateOf<Float?>(null)
        internal set

    var layoutMode by mutableStateOf(preferences?.loadLayoutMode() ?: ComicLayoutMode.SINGLE)
        private set
    var fitMode by mutableStateOf(
        comicKey.takeIf { it.isNotBlank() }?.let { preferences?.loadFitMode(it) } ?: ComicFitMode.FIT_PAGE,
    )
        private set
    var manualTransform by mutableStateOf(
        comicKey.takeIf { it.isNotBlank() }?.let { preferences?.loadManualTransform(it) } ?: ComicManualViewTransform(),
    )
        private set
    var isManualAdjusting by mutableStateOf(false)
        private set
    var manualAdjustDraft by mutableStateOf(manualTransform)
        private set
    private var fitModeBeforeManualAdjust: ComicFitMode? = null
    var backdrop by mutableStateOf(preferences?.loadBackdrop() ?: ComicBackdropPreset.CHARCOAL)
        private set
    var coverPageAlone by mutableStateOf(preferences?.loadCoverAlone() ?: true)
        private set
    var spreadOffset by mutableIntStateOf(initialOffsetOverride ?: 0)
        private set
    var readingDirection by mutableStateOf(initialDirectionOverride ?: ComicReadingDirection.LTR)
        private set
    private var explicitDirectionOverride: ComicReadingDirection? = initialDirectionOverride
    private var explicitOffsetOverride: Int? = initialOffsetOverride

    var adjustments by mutableStateOf(preferences?.loadImageAdjustments() ?: ComicImageAdjustments())
        private set
    var loupeConfig by mutableStateOf(preferences?.loadLoupeConfig() ?: ComicLoupeConfig())
        private set
    var isLoupeActive by mutableStateOf(false)
        private set
    var isFilmstripOpen by mutableStateOf(false)
        private set
    var isPageGridOpen by mutableStateOf(false)
        private set
    var isCropModeActive by mutableStateOf(false)
        private set
    var activePopover by mutableStateOf(ComicReaderPopover.NONE)
        private set

    var currentPageIndex by mutableIntStateOf(initialPage.coerceAtLeast(0))
        private set
    var bookmarks by mutableStateOf(initialBookmarks.distinct().sorted())
        private set

    // Free zoom & pan on top of current fit mode
    var zoomScale by mutableFloatStateOf(1f)
    var panOffset by mutableStateOf(Offset.Zero)

    // Scroll position for tall pages (Fit Width / Original / zoomed)
    var pageScrollY by mutableFloatStateOf(0f)
    var pageMaxScrollY by mutableFloatStateOf(0f)
    var viewportWidthPx by mutableFloatStateOf(0f)
    var viewportHeightPx by mutableFloatStateOf(0f)

    // Signals for Webtoon keyboard scrolling and explicit page jumps
    var pageJumpSeq by mutableIntStateOf(0)
        private set
    var webtoonScrollDeltaPx by mutableFloatStateOf(0f)
        private set
    var webtoonScrollSeq by mutableIntStateOf(0)
        private set

    // Probed natural dimensions per page index (drives smart double-page isolation)
    val pageDimensions = mutableStateMapOf<Int, Pair<Int, Int>>()

    // Rendered images currently displayed in the active spread (pageIndex -> bitmap)
    val renderedPages = mutableStateMapOf<Int, ComicPageImage>()

    private var prefetchJob: Job? = null

    val pageCount: Int get() = session?.pageCount ?: 0

    val spreads: List<ComicSpread> by derivedStateOf {
        val s = session ?: return@derivedStateOf emptyList()
        computeComicSpreads(
            pages = s.pages,
            layoutMode = layoutMode,
            coverPageAlone = coverPageAlone,
            spreadOffset = spreadOffset,
            dimensionsByPage = pageDimensions,
        )
    }

    val currentSpreadIndex: Int by derivedStateOf {
        findSpreadIndexForPage(spreads, currentPageIndex)
    }

    val currentSpread: ComicSpread?
        get() = spreads.getOrNull(currentSpreadIndex)

    val isCurrentPageBookmarked: Boolean
        get() = currentPageIndex in bookmarks

    val isOnLastSpread: Boolean
        get() {
            val list = spreads
            return list.isNotEmpty() && currentSpreadIndex >= list.lastIndex
        }

    val canStepBackward: Boolean
        get() = spreads.isNotEmpty() && currentSpreadIndex > 0

    val canStepForward: Boolean
        get() = spreads.isNotEmpty() && currentSpreadIndex < spreads.lastIndex

    val canNavigateVisualLeft: Boolean
        get() = if (readingDirection == ComicReadingDirection.RTL) canStepForward else canStepBackward

    val canNavigateVisualRight: Boolean
        get() = if (readingDirection == ComicReadingDirection.RTL) canStepBackward else canStepForward

    fun attachSession(newSession: ComicBookSession?) {
        scope.launch {
            pageCache?.clear()
            runCatching { session?.close() }
            renderedPages.clear()
            pageDimensions.clear()
            session = newSession
            isLoadingSession = false
            if (newSession == null || newSession.pageCount <= 0) {
                loadError = "unavailable"
                return@launch
            }
            loadError = null
            // Auto-detect Manga RTL from ComicInfo.xml unless user set an explicit override
            if (explicitDirectionOverride == null && newSession.metadata?.manga?.isRightToLeft == true) {
                readingDirection = ComicReadingDirection.RTL
            }
            // Seed dimensions already declared in ComicInfo.xml
            newSession.pages.forEach { page ->
                val pw = page.imageWidth
                val ph = page.imageHeight
                if (pw != null && ph != null) {
                    pageDimensions[page.index] = pw to ph
                }
            }
            val cache = ComicPageCache(newSession, scope) { idx, dims ->
                scope.launch(Dispatchers.Main) {
                    pageDimensions[idx] = dims
                }
            }
            pageCache = cache
            currentPageIndex = currentPageIndex.coerceIn(0, (newSession.pageCount - 1).coerceAtLeast(0))
            loadVisiblePages()
            emitProgress()
        }
    }

    fun setDownloadState(progress: Float?) {
        downloadProgress = progress
        if (progress != null) {
            isLoadingSession = true
            loadError = null
        }
    }

    fun setError(message: String) {
        isLoadingSession = false
        downloadProgress = null
        loadError = message
    }

    fun close() {
        prefetchJob?.cancel()
        val oldCache = pageCache
        val oldSession = session
        pageCache = null
        session = null
        scope.launch {
            oldCache?.clear()
            runCatching { oldSession?.close() }
        }
    }

    fun loadVisiblePages(targetWidthPx: Int = 2_400) {
        val cache = pageCache ?: return
        val allSpreads = spreads
        val curSpreadIdx = currentSpreadIndex
        val visible = allSpreads.getOrNull(curSpreadIdx)?.pageIndices ?: listOf(currentPageIndex)
        val adjacent = buildList {
            allSpreads.getOrNull(curSpreadIdx + 1)?.pageIndices?.forEach { if (it !in visible) add(it) }
            allSpreads.getOrNull(curSpreadIdx - 1)?.pageIndices?.forEach { if (it !in visible && it !in this) add(it) }
        }
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            for (idx in visible) {
                if (renderedPages[idx] == null) {
                    val img = cache.getFullPage(idx, targetWidthPx)
                    if (img != null) {
                        renderedPages[idx] = img
                    }
                }
            }
            for (idx in adjacent) {
                if (renderedPages[idx] == null) {
                    val img = cache.getFullPage(idx, targetWidthPx)
                    if (img != null) {
                        renderedPages[idx] = img
                    }
                }
            }
            // Evict distant rendered entries while keeping active + immediate neighbor spreads hot
            val keep = (currentPageIndex - 4)..(currentPageIndex + 5)
            renderedPages.keys.filter { it !in keep }.forEach { renderedPages.remove(it) }
            cache.prefetchAround(
                currentPageIndex,
                targetWidthPx,
                probeAheadDimensions = layoutMode == ComicLayoutMode.DOUBLE_SMART,
            )
        }
    }

    fun goToPage(pageIndex: Int, scrollToBottom: Boolean = false) {
        val total = pageCount
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        currentPageIndex = clamped
        pageJumpSeq += 1
        resetViewTransform(scrollToBottom = scrollToBottom)
        loadVisiblePages()
        emitProgress()
    }

    fun goToSpread(spreadIdx: Int, scrollToBottom: Boolean = false) {
        val list = spreads
        if (list.isEmpty()) return
        val clamped = spreadIdx.coerceIn(0, list.lastIndex)
        currentPageIndex = list[clamped].firstPageIndex
        pageJumpSeq += 1
        resetViewTransform(scrollToBottom = scrollToBottom)
        loadVisiblePages()
        emitProgress()
    }

    fun stepForward(useSmartScroll: Boolean = false): Boolean {
        if (layoutMode == ComicLayoutMode.WEBTOON && useSmartScroll) {
            val step = (viewportHeightPx * 0.78f).coerceAtLeast(360f)
            webtoonScrollDeltaPx = step
            webtoonScrollSeq += 1
            return true
        }
        val usesVerticalSmartScroll = fitMode == ComicFitMode.FIT_WIDTH || fitMode == ComicFitMode.ORIGINAL
        if (useSmartScroll && usesVerticalSmartScroll && zoomScale <= 1.02f) {
            val decision = computeSmartVerticalStep(pageScrollY, pageMaxScrollY, viewportHeightPx, forward = true)
            if (decision.turnPageDelta == 0) {
                pageScrollY = decision.nextScrollY
                return true
            }
        }
        val list = spreads
        val next = currentSpreadIndex + 1
        if (next < list.size) {
            goToSpread(next, scrollToBottom = false)
            return true
        }
        emitProgress()
        return false
    }

    fun stepBackward(useSmartScroll: Boolean = false): Boolean {
        if (layoutMode == ComicLayoutMode.WEBTOON && useSmartScroll) {
            val step = (viewportHeightPx * 0.78f).coerceAtLeast(360f)
            webtoonScrollDeltaPx = -step
            webtoonScrollSeq += 1
            return true
        }
        val usesVerticalSmartScroll = fitMode == ComicFitMode.FIT_WIDTH || fitMode == ComicFitMode.ORIGINAL
        if (useSmartScroll && usesVerticalSmartScroll && zoomScale <= 1.02f) {
            val decision = computeSmartVerticalStep(pageScrollY, pageMaxScrollY, viewportHeightPx, forward = false)
            if (decision.turnPageDelta == 0) {
                pageScrollY = decision.nextScrollY
                return true
            }
        }
        val prev = currentSpreadIndex - 1
        if (prev >= 0) {
            goToSpread(prev, scrollToBottom = useSmartScroll && usesVerticalSmartScroll)
            return true
        }
        return false
    }

    /** Navigates according to visual left/right direction (reversed automatically in Manga RTL mode). */
    fun navigateVisualRight(): Boolean =
        if (readingDirection == ComicReadingDirection.RTL) stepBackward(false) else stepForward(false)

    fun navigateVisualLeft(): Boolean =
        if (readingDirection == ComicReadingDirection.RTL) stepForward(false) else stepBackward(false)

    fun onWebtoonPageVisible(pageIndex: Int) {
        if (pageIndex in 0 until pageCount && pageIndex != currentPageIndex) {
            currentPageIndex = pageIndex
            emitProgress()
        }
    }

    fun setLayout(mode: ComicLayoutMode) {
        if (layoutMode == mode) return
        layoutMode = mode
        preferences?.saveLayoutMode(mode)
        resetViewTransform()
        loadVisiblePages()
        emitProgress()
    }

    fun toggleDoublePage() {
        setLayout(if (layoutMode == ComicLayoutMode.DOUBLE_SMART) ComicLayoutMode.SINGLE else ComicLayoutMode.DOUBLE_SMART)
    }

    private fun persistFitMode(mode: ComicFitMode) {
        if (comicKey.isNotBlank()) {
            preferences?.saveFitMode(comicKey, mode)
        }
    }

    private fun persistManualTransform(transform: ComicManualViewTransform) {
        if (comicKey.isNotBlank()) {
            preferences?.saveManualTransform(comicKey, transform)
        }
    }

    fun setFit(mode: ComicFitMode) {
        if (mode == ComicFitMode.MANUAL) {
            if (fitMode == ComicFitMode.MANUAL) {
                beginManualAdjust(restoreFitOnCancel = null)
                return
            }
            val previousFit = fitMode
            val canSeedFromZoomedFitPage = previousFit == ComicFitMode.FIT_PAGE &&
                (zoomScale > 1.02f || panOffset != Offset.Zero) &&
                viewportWidthPx > 0f &&
                viewportHeightPx > 0f
            if (canSeedFromZoomedFitPage) {
                val seeded = ComicManualViewTransform(
                    scale = zoomScale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM),
                    offsetXNorm = (panOffset.x / viewportWidthPx).coerceIn(-4f, 4f),
                    offsetYNorm = (panOffset.y / viewportHeightPx).coerceIn(-4f, 4f),
                )
                fitMode = ComicFitMode.MANUAL
                persistFitMode(ComicFitMode.MANUAL)
                beginManualAdjust(restoreFitOnCancel = previousFit, initialDraft = seeded)
            } else if (manualTransform.isIdentity) {
                fitMode = ComicFitMode.MANUAL
                persistFitMode(ComicFitMode.MANUAL)
                beginManualAdjust(restoreFitOnCancel = previousFit)
            } else {
                fitMode = ComicFitMode.MANUAL
                persistFitMode(ComicFitMode.MANUAL)
                isManualAdjusting = false
                fitModeBeforeManualAdjust = null
                resetViewTransform()
            }
        } else {
            isManualAdjusting = false
            fitModeBeforeManualAdjust = null
            fitMode = mode
            persistFitMode(mode)
            resetViewTransform()
        }
    }

    fun beginManualAdjust(
        restoreFitOnCancel: ComicFitMode? = null,
        initialDraft: ComicManualViewTransform = manualTransform,
    ) {
        isLoupeActive = false
        isPageGridOpen = false
        isCropModeActive = false
        isFilmstripOpen = false
        activePopover = ComicReaderPopover.NONE
        if (fitMode != ComicFitMode.MANUAL) {
            fitModeBeforeManualAdjust = restoreFitOnCancel ?: fitMode
            fitMode = ComicFitMode.MANUAL
            persistFitMode(ComicFitMode.MANUAL)
        } else {
            fitModeBeforeManualAdjust = restoreFitOnCancel
        }
        manualAdjustDraft = sanitizeManualTransform(initialDraft)
        resetViewTransform()
        isManualAdjusting = true
    }

    fun updateManualAdjustDraft(transform: ComicManualViewTransform) {
        manualAdjustDraft = sanitizeManualTransform(transform)
    }

    fun adjustManualDraftZoom(factor: Float) {
        if (!factor.isFinite() || factor <= 0f) return
        val current = sanitizeManualTransform(manualAdjustDraft)
        val oldScale = current.scale
        val newScale = (oldScale * factor).coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
        val ratio = newScale / oldScale
        manualAdjustDraft = ComicManualViewTransform(
            scale = newScale,
            offsetXNorm = (current.offsetXNorm * ratio).coerceIn(-4f, 4f),
            offsetYNorm = (current.offsetYNorm * ratio).coerceIn(-4f, 4f),
        )
    }

    fun nudgeManualDraft(dxNorm: Float, dyNorm: Float) {
        val current = sanitizeManualTransform(manualAdjustDraft)
        val nextX = if (dxNorm.isFinite()) (current.offsetXNorm + dxNorm).coerceIn(-4f, 4f) else current.offsetXNorm
        val nextY = if (dyNorm.isFinite()) (current.offsetYNorm + dyNorm).coerceIn(-4f, 4f) else current.offsetYNorm
        manualAdjustDraft = current.copy(offsetXNorm = nextX, offsetYNorm = nextY)
    }

    fun resetManualAdjustDraft() {
        manualAdjustDraft = ComicManualViewTransform()
    }

    fun confirmManualAdjust() {
        val committed = sanitizeManualTransform(manualAdjustDraft)
        manualTransform = committed
        manualAdjustDraft = committed
        persistManualTransform(committed)
        persistFitMode(ComicFitMode.MANUAL)
        fitModeBeforeManualAdjust = null
        isManualAdjusting = false
        resetViewTransform()
    }

    fun cancelManualAdjust() {
        val revertFit = fitModeBeforeManualAdjust
        isManualAdjusting = false
        fitModeBeforeManualAdjust = null
        if (revertFit != null) {
            fitMode = revertFit
            persistFitMode(revertFit)
        }
        manualAdjustDraft = manualTransform
        resetViewTransform()
    }

    fun resetManualTransform() {
        val identity = ComicManualViewTransform()
        manualTransform = identity
        manualAdjustDraft = identity
        persistManualTransform(identity)
        resetViewTransform()
    }

    private fun sanitizeManualTransform(transform: ComicManualViewTransform): ComicManualViewTransform =
        ComicManualViewTransform(
            scale = if (transform.scale.isFinite()) {
                transform.scale.coerceIn(COMIC_MANUAL_MIN_ZOOM, COMIC_MANUAL_MAX_ZOOM)
            } else {
                1f
            },
            offsetXNorm = if (transform.offsetXNorm.isFinite()) transform.offsetXNorm.coerceIn(-4f, 4f) else 0f,
            offsetYNorm = if (transform.offsetYNorm.isFinite()) transform.offsetYNorm.coerceIn(-4f, 4f) else 0f,
        )

    fun toggleReadingDirection() {
        val next = if (readingDirection == ComicReadingDirection.LTR) ComicReadingDirection.RTL else ComicReadingDirection.LTR
        readingDirection = next
        explicitDirectionOverride = next
        emitProgress()
    }

    fun setCoverAlone(alone: Boolean) {
        coverPageAlone = alone
        preferences?.saveCoverAlone(alone)
        loadVisiblePages()
    }

    fun shiftDoublePageOffset() {
        spreadOffset = if (spreadOffset == 0) 1 else 0
        explicitOffsetOverride = spreadOffset
        loadVisiblePages()
        emitProgress()
    }

    fun setBackdropPreset(preset: ComicBackdropPreset) {
        backdrop = preset
        preferences?.saveBackdrop(preset)
    }

    fun updateAdjustments(transform: (ComicImageAdjustments) -> ComicImageAdjustments) {
        val next = transform(adjustments)
        adjustments = next
        preferences?.saveImageAdjustments(next)
    }

    fun resetAdjustments() {
        adjustments = ComicImageAdjustments()
        preferences?.saveImageAdjustments(adjustments)
    }

    fun rotateBy(deltaDegrees: Int) {
        val next = ((adjustments.rotationDegrees + deltaDegrees) % 360 + 360) % 360
        adjustments = adjustments.copy(rotationDegrees = next)
    }

    fun updateLoupeConfig(transform: (ComicLoupeConfig) -> ComicLoupeConfig) {
        val next = transform(loupeConfig)
        loupeConfig = next
        preferences?.saveLoupeConfig(next)
    }

    fun toggleLoupe() {
        if (isManualAdjusting) cancelManualAdjust()
        isLoupeActive = !isLoupeActive
        if (isLoupeActive) {
            isPageGridOpen = false
            isCropModeActive = false
            activePopover = ComicReaderPopover.NONE
        }
    }

    fun updateLoupeActive(active: Boolean) {
        isLoupeActive = active
    }

    fun toggleFilmstrip() {
        isFilmstripOpen = !isFilmstripOpen
        if (isFilmstripOpen) isPageGridOpen = false
    }

    fun togglePageGrid() {
        if (isManualAdjusting) cancelManualAdjust()
        isPageGridOpen = !isPageGridOpen
        if (isPageGridOpen) {
            isLoupeActive = false
            isCropModeActive = false
            activePopover = ComicReaderPopover.NONE
        }
    }

    fun openCropMode() {
        if (isManualAdjusting) cancelManualAdjust()
        isCropModeActive = true
        isLoupeActive = false
        isPageGridOpen = false
        activePopover = ComicReaderPopover.NONE
    }

    fun closeCropMode() {
        isCropModeActive = false
    }

    fun togglePopover(popover: ComicReaderPopover) {
        if (isManualAdjusting) cancelManualAdjust()
        activePopover = if (activePopover == popover) ComicReaderPopover.NONE else popover
        if (activePopover != ComicReaderPopover.NONE) {
            isLoupeActive = false
        }
    }

    fun dismissOverlays(): Boolean {
        if (isManualAdjusting) { cancelManualAdjust(); return true }
        if (isCropModeActive) { isCropModeActive = false; return true }
        if (isPageGridOpen) { isPageGridOpen = false; return true }
        if (isLoupeActive) { isLoupeActive = false; return true }
        if (activePopover != ComicReaderPopover.NONE) { activePopover = ComicReaderPopover.NONE; return true }
        return false
    }

    fun toggleBookmark() {
        val idx = currentPageIndex
        bookmarks = if (idx in bookmarks) bookmarks - idx else (bookmarks + idx).sorted()
        emitProgress()
    }

    fun zoomIn() {
        zoomScale = (zoomScale * 1.25f).coerceIn(1f, 5f)
    }

    fun zoomOut() {
        val next = (zoomScale / 1.25f).coerceIn(1f, 5f)
        zoomScale = next
        if (next <= 1.01f) {
            zoomScale = 1f
            panOffset = Offset.Zero
        }
    }

    fun resetViewTransform(scrollToBottom: Boolean = false) {
        zoomScale = 1f
        panOffset = Offset.Zero
        pageScrollY = if (scrollToBottom) Float.MAX_VALUE else 0f
    }

    private fun emitProgress() {
        val total = pageCount
        if (total <= 0) return
        val maxVisible = if (layoutMode == ComicLayoutMode.WEBTOON) {
            currentPageIndex
        } else {
            currentSpread?.lastPageIndex ?: currentPageIndex
        }
        val isRead = maxVisible >= total - 1
        onProgressChanged(
            currentPageIndex,
            total,
            isRead,
            bookmarks,
            explicitDirectionOverride,
            explicitOffsetOverride,
        )
    }
}
