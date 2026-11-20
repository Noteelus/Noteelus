package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.notee.MapPlaceIndex
import com.melanoxy.noteelus.notee.NoteeMapPlaces
import com.melanoxy.noteelus.notee.NoteeMapStop
import com.melanoxy.noteelus.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.NoteeMapView
import com.melanoxy.noteelus.notee.NoteeMapWorldData
import com.melanoxy.noteelus.notee.WorldAtlas
import com.melanoxy.noteelus.notee.formatMapDistance
import com.melanoxy.noteelus.notee.haversineDistanceKm
import com.melanoxy.noteelus.notee.normalizeNoteeMapView
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.LocalAppLocale
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_map_add_step
import noteelus.composeapp.generated.resources.composition_map_close
import noteelus.composeapp.generated.resources.composition_map_custom_point
import noteelus.composeapp.generated.resources.composition_map_fullscreen
import noteelus.composeapp.generated.resources.composition_map_mode_2d
import noteelus.composeapp.generated.resources.composition_map_mode_3d
import noteelus.composeapp.generated.resources.composition_map_move_globe
import noteelus.composeapp.generated.resources.composition_map_place_banner
import noteelus.composeapp.generated.resources.composition_map_recenter
import noteelus.composeapp.generated.resources.composition_map_settings
import noteelus.composeapp.generated.resources.composition_map_stat_countries
import noteelus.composeapp.generated.resources.composition_map_stat_days
import noteelus.composeapp.generated.resources.composition_map_stat_stops
import noteelus.composeapp.generated.resources.composition_map_unresolved_place
import noteelus.composeapp.generated.resources.composition_map_zoom_in
import noteelus.composeapp.generated.resources.composition_map_zoom_out
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

private val SplitThresholdWidth = 620.dp
private val TimelineSideWidth = 260.dp
private val PlateHoverOutsetX = 12.dp
private val PlateHoverOutsetY = 4.dp

@Composable
fun NoteeMap(
    uiState: NoteeMapUiState,
    isSettingsOpen: Boolean = false,
    onSettingsOpenChange: ((Boolean) -> Unit)? = null,
    onEditData: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val forPdf = LocalDrawsPdf.current
    val isFrench = LocalAppLocale.current.startsWith("fr", ignoreCase = true)
    val palette = mapPaletteOf(Notee.colors, uiState.accentColor)

    var atlas by remember { mutableStateOf(NoteeMapWorldData.cachedOrNull() ?: WorldAtlas.Empty) }
    var placeIndex by remember { mutableStateOf(NoteeMapPlaces.cachedOrNull() ?: MapPlaceIndex.Empty) }

    LaunchedEffect(Unit) {
        if (atlas.landRings.isEmpty()) {
            atlas = runCatching { NoteeMapWorldData.load() }.getOrElse { WorldAtlas.Empty }
        }
        if (placeIndex.entries.isEmpty()) {
            placeIndex = runCatching { NoteeMapPlaces.load() }.getOrElse { MapPlaceIndex.Empty }
        }
    }

    val camera = remember(uiState.itemKey) { NoteeMapCameraState(uiState.savedView) }
    var activeIndex by remember(uiState.itemKey) { mutableIntStateOf(if (uiState.steps.isNotEmpty()) uiState.steps.lastIndex else -1) }
    var cardOpen by remember(uiState.itemKey) { mutableStateOf(false) }
    var cardStartsEditing by remember(uiState.itemKey) { mutableStateOf(false) }
    var isFullscreen by remember(uiState.itemKey) { mutableStateOf(false) }
    var fullscreenSettingsOpen by remember(uiState.itemKey) { mutableStateOf(false) }
    var readOnlyKind by remember(uiState.itemKey, uiState.kind) { mutableStateOf(uiState.kind) }
    val effectiveKind = if (uiState.settings != null) uiState.kind else readOnlyKind

    // Keep camera synced when the note's saved view= changes externally (e.g. raw editor edit or Undo)
    LaunchedEffect(uiState.savedView) {
        if (uiState.savedView == camera.lastWrittenView) return@LaunchedEffect
        camera.lastWrittenView = uiState.savedView
        val saved = uiState.savedView
        if (saved != null) {
            camera.applySavedView(saved)
        } else {
            camera.fitToStops(uiState.steps.map { it.stop }, activeIndex.coerceAtLeast(0), cardOpen, animate = !forPdf)
        }
    }

    var cameraBurst by remember(uiState.itemKey) { mutableStateOf<Any?>(null) }
    var lastCameraMark by remember(uiState.itemKey) { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    val commitView: (NoteeMapView?) -> Unit = commitView@{ view ->
        if (forPdf) return@commitView
        val settings = uiState.settings ?: return@commitView
        val normalized = view?.let(::normalizeNoteeMapView)
        if (normalized == camera.lastWrittenView && normalized == uiState.savedView) return@commitView
        camera.lastWrittenView = normalized
        val burst = if (normalized == null) {
            cameraBurst = null
            lastCameraMark = null
            null
        } else {
            val prevMark = lastCameraMark
            val fresh = prevMark == null || prevMark.elapsedNow() > 1500.milliseconds
            if (fresh || cameraBurst == null) cameraBurst = Any()
            lastCameraMark = TimeSource.Monotonic.markNow()
            cameraBurst
        }
        settings.onView(normalized, burst)
    }

    var previousCount by remember(uiState.itemKey) { mutableIntStateOf(uiState.steps.size) }
    LaunchedEffect(uiState.steps.size) {
        val count = uiState.steps.size
        when {
            count == 0 -> {
                activeIndex = -1
                cardOpen = false
                cardStartsEditing = false
            }
            count > previousCount -> {
                activeIndex = count - 1
            }
            activeIndex !in 0 until count -> {
                activeIndex = count - 1
            }
        }
        previousCount = count
    }

    val rootScope = rememberCoroutineScope()
    val switchKind: (String) -> Unit = { nextKind ->
        if (uiState.settings != null) uiState.settings.onKind(nextKind) else readOnlyKind = nextKind
        uiState.savedView?.let { saved -> rootScope.launch { camera.applySavedView(saved) } }
    }

    NoteeMapSurface(
        uiState = uiState,
        atlas = atlas,
        placeIndex = placeIndex,
        effectiveKind = effectiveKind,
        onKindChange = switchKind,
        activeIndex = activeIndex,
        onActiveIndexChange = { idx, openCard, editMode ->
            activeIndex = idx
            cardOpen = openCard
            cardStartsEditing = editMode
        },
        cardOpen = cardOpen && !forPdf,
        cardStartsEditing = cardStartsEditing,
        onCardOpenChange = { open ->
            cardOpen = open
            if (!open) cardStartsEditing = false
        },
        isFullscreen = false,
        onToggleFullscreen = {
            onSettingsOpenChange?.invoke(false)
            isFullscreen = true
        },
        isSettingsOpen = isSettingsOpen && !isFullscreen,
        onSettingsOpenChange = onSettingsOpenChange,
        onEditData = onEditData,
        camera = camera,
        onCommitView = commitView,
        palette = palette,
        isFrench = isFrench,
        forPdf = forPdf,
        modifier = modifier,
    )

    if (isFullscreen && !forPdf) {
        NoteeFullWindow(onClose = {
            fullscreenSettingsOpen = false
            isFullscreen = false
        }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Notee.colors.cardBg)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .onPreviewKeyEvent { event ->
                        val isEsc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                        if (isEsc) {
                            if (fullscreenSettingsOpen) fullscreenSettingsOpen = false
                            else if (cardOpen) { cardOpen = false; cardStartsEditing = false }
                            else isFullscreen = false
                        }
                        isEsc
                    }
                    .padding(18.dp),
            ) {
                NoteeMapSurface(
                    uiState = uiState,
                    atlas = atlas,
                    placeIndex = placeIndex,
                    effectiveKind = effectiveKind,
                    onKindChange = switchKind,
                    activeIndex = activeIndex,
                    onActiveIndexChange = { idx, openCard, editMode ->
                        activeIndex = idx
                        cardOpen = openCard
                        cardStartsEditing = editMode
                    },
                    cardOpen = cardOpen,
                    cardStartsEditing = cardStartsEditing,
                    onCardOpenChange = { open ->
                        cardOpen = open
                        if (!open) cardStartsEditing = false
                    },
                    isFullscreen = true,
                    onToggleFullscreen = {
                        fullscreenSettingsOpen = false
                        isFullscreen = false
                    },
                    isSettingsOpen = fullscreenSettingsOpen,
                    onSettingsOpenChange = if (uiState.settings != null) {
                        { fullscreenSettingsOpen = it }
                    } else null,
                    onEditData = onEditData?.let { edit ->
                        {
                            fullscreenSettingsOpen = false
                            isFullscreen = false
                            edit()
                        }
                    },
                    camera = camera,
                    onCommitView = commitView,
                    palette = palette,
                    isFrench = isFrench,
                    forPdf = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteeMapSurface(
    uiState: NoteeMapUiState,
    atlas: WorldAtlas,
    placeIndex: MapPlaceIndex,
    effectiveKind: String,
    onKindChange: (String) -> Unit,
    activeIndex: Int,
    onActiveIndexChange: (Int, openCard: Boolean, editMode: Boolean) -> Unit,
    cardOpen: Boolean,
    cardStartsEditing: Boolean,
    onCardOpenChange: (Boolean) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    isSettingsOpen: Boolean,
    onSettingsOpenChange: ((Boolean) -> Unit)?,
    onEditData: (() -> Unit)?,
    camera: NoteeMapCameraState,
    onCommitView: (NoteeMapView?) -> Unit,
    palette: NoteeMapPalette,
    isFrench: Boolean,
    forPdf: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val is3d = effectiveKind == "3d"
    val stops = remember(uiState.steps) { uiState.steps.map { it.stop } }

    var addOpen by remember { mutableStateOf(false) }
    var countriesOpen by remember { mutableStateOf(false) }
    var placingMode by remember { mutableStateOf(false) }
    var panMode3d by remember(is3d) { mutableStateOf(false) }
    var isMouseHovered by remember { mutableStateOf(false) }
    var touchControlsVisible by remember { mutableStateOf(false) }
    val customPointLabel = stringResource(Res.string.composition_map_custom_point)

    val hasActiveOverlay = addOpen || isSettingsOpen || placingMode || cardOpen || countriesOpen

    // Reset hover when a focusable popup closes so controls never stick if the cursor moved away while it was open
    var wasOverlayOpen by remember { mutableStateOf(false) }
    LaunchedEffect(hasActiveOverlay) {
        if (wasOverlayOpen && !hasActiveOverlay) {
            isMouseHovered = false
            touchControlsVisible = false
        }
        wasOverlayOpen = hasActiveOverlay
    }

    // On touch devices, auto-hide tap-revealed controls after a short idle pause
    LaunchedEffect(touchControlsVisible, hasActiveOverlay) {
        if (touchControlsVisible && !hasActiveOverlay) {
            delay(4000)
            touchControlsVisible = false
        }
    }

    val showHoverChrome = !forPdf && (isFullscreen || isMouseHovered || touchControlsVisible || hasActiveOverlay)
    val chromeAlpha by animateFloatAsState(
        targetValue = if (showHoverChrome) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
    )
    val hoverGround by animateColorAsState(
        targetValue = if (!forPdf && !isFullscreen && (isMouseHovered || hasActiveOverlay)) Notee.colors.insetBgSoft else Color.Transparent,
        animationSpec = tween(durationMillis = 160),
    )
    val hairlineAlpha by animateFloatAsState(
        targetValue = if (!forPdf && !isFullscreen && (isMouseHovered || hasActiveOverlay)) 0f else 1f,
        animationSpec = tween(durationMillis = 160),
    )

    val resolvedTimelineMode = if (!uiState.showTimeline) {
        NoteeMapTimelineMode.Off
    } else {
        effectiveMapTimelineMode(uiState.timelineMode, uiState.steps)
    }

    val selectStop: (Int) -> Unit = { idx ->
        if (idx in stops.indices) {
            val step = uiState.steps[idx]
            val hasDetails = step.stop.note.isNotBlank() || step.photos.isNotEmpty()
            val openDetails = when {
                isFullscreen -> true
                resolvedTimelineMode == NoteeMapTimelineMode.Minimal && idx == activeIndex && hasDetails -> !cardOpen
                else -> false
            }
            onActiveIndexChange(idx, openDetails, false)
            camera.focusStop(scope, stops[idx], is3d, onCommitView)
        }
    }
    val editStop: (Int) -> Unit = { idx ->
        if (idx in stops.indices) {
            onActiveIndexChange(idx, true, true)
            camera.focusStop(scope, stops[idx], is3d, onCommitView)
        }
    }

    // Frameless printed editorial plate: sits directly on page background with thin typographic
    // hairlines (like NoteeGraph), revealing a subtle hover ground + translucent micro-bar only
    // when the pointer hovers in-app.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (forPdf || isFullscreen) Modifier else Modifier
                    .drawBehind {
                        if (hoverGround.alpha > 0f) {
                            val ox = PlateHoverOutsetX.toPx()
                            val oy = PlateHoverOutsetY.toPx()
                            drawRoundRect(
                                color = hoverGround,
                                topLeft = Offset(-ox, -oy),
                                size = Size(size.width + 2f * ox, size.height + 2f * oy),
                                cornerRadius = CornerRadius(CornerShapeInSize.toPx()),
                            )
                        }
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val first = event.changes.firstOrNull() ?: continue
                                when (first.type) {
                                    PointerType.Mouse -> when (event.type) {
                                        PointerEventType.Enter, PointerEventType.Move -> {
                                            val pos = first.position
                                            isMouseHovered = pos.x in 0f..size.width.toFloat() && pos.y in 0f..size.height.toFloat()
                                            if (touchControlsVisible) touchControlsVisible = false
                                        }
                                        PointerEventType.Exit -> {
                                            isMouseHovered = false
                                            touchControlsVisible = false
                                        }
                                        PointerEventType.Release -> {
                                            val pos = first.position
                                            if (pos.x !in 0f..size.width.toFloat() || pos.y !in 0f..size.height.toFloat()) {
                                                isMouseHovered = false
                                            }
                                        }
                                    }
                                    PointerType.Touch -> if (event.type == PointerEventType.Press) {
                                        touchControlsVisible = true
                                    }
                                }
                            }
                        }
                    },
            ),
    ) {
        if (!isFullscreen) {
            HorizontalDivider(thickness = 0.75.dp, color = palette.border.copy(alpha = palette.border.alpha * hairlineAlpha))
        }

        // Single clean editorial header (title left, quiet monospace meta-stats right)
        MapHeaderStrip(
            title = uiState.title,
            stats = uiState.stats,
            stopCount = uiState.steps.size,
            unit = uiState.unit,
            atlas = atlas,
            isFrench = isFrench,
            palette = palette,
            forPdf = forPdf,
            countriesOpen = countriesOpen,
            onCountriesOpenChange = { countriesOpen = it },
        )

        // Subtle unresolved-place warnings (if user hand-typed an unknown place name)
        if (uiState.unresolvedNames.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                uiState.unresolvedNames.forEach { unknown ->
                    Text(
                        text = stringResource(Res.string.composition_map_unresolved_place, unknown),
                        style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.accent.copy(alpha = 0.10f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.border.copy(alpha = palette.border.alpha * 0.65f))

        val stageContent: @Composable (Modifier) -> Unit = { stageModifier ->
            Box(modifier = stageModifier) {
                NoteeMapCanvas(
                    atlas = atlas,
                    stops = stops,
                    activeIndex = activeIndex.coerceAtLeast(0),
                    is3d = is3d,
                    style3d = uiState.style,
                    showRoute = uiState.showRoute,
                    showVisited = uiState.showVisited,
                    showGraticule = uiState.showGraticule,
                    showShadow = uiState.showShadow,
                    cardVisible = cardOpen && activeIndex in uiState.steps.indices,
                    placingMode = placingMode,
                    panMode3d = panMode3d && is3d && !placingMode,
                    interactive = !forPdf,
                    palette = palette,
                    camera = camera,
                    onSelectStop = selectStop,
                    onCommitView = onCommitView,
                    onPlaceAt = { lat, lon ->
                        placingMode = false
                        val actions = uiState.actions ?: return@NoteeMapCanvas
                        val iso = atlas.findCountryIso(lon.toFloat(), lat.toFloat())
                        val nearName = nearestCityName(lat, lon, placeIndex)
                        val name = nearName
                            ?: atlas.countryName(iso, isFrench).takeIf { it.isNotEmpty() && it != iso }
                            ?: customPointLabel
                        actions.onAddStop(
                            NoteeMapStop(
                                name = name,
                                lat = lat,
                                lon = lon,
                                iso = iso,
                            ),
                        )
                    },
                )

                if (!forPdf) {
                    // Click-to-place active banner
                    if (placingMode) {
                        val bannerShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                                .shadow(4.dp, bannerShape)
                                .clip(bannerShape)
                                .background(palette.accent)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.composition_map_place_banner),
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White),
                            )
                            val closeLabel = stringResource(Res.string.composition_map_close)
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(role = Role.Button) { placingMode = false }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = closeLabel },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(NoteeIconPack.X, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                            }
                        }
                    }

                    // Hover-only translucent unified micro-bar (TopEnd) + discreet horizontal zoom strip (BottomStart)
                    if (chromeAlpha > 0.01f || hasActiveOverlay) {
                        HoverMicroToolbar(
                            is3d = is3d,
                            isFullscreen = isFullscreen,
                            palette = palette,
                            canAddStep = uiState.actions != null,
                            addOpen = addOpen,
                            onToggleAdd = {
                                placingMode = false
                                addOpen = !addOpen
                            },
                            addPopoverContent = {
                                if (uiState.actions != null) {
                                    NoteeMapAddPopover(
                                        isOpen = addOpen,
                                        atlas = atlas,
                                        placeIndex = placeIndex,
                                        isFrench = isFrench,
                                        actions = uiState.actions,
                                        palette = palette,
                                        onStartPlaceOnMap = { placingMode = true },
                                        onAdded = { stop -> uiState.actions.onAddStop(stop) },
                                        onClose = { addOpen = false },
                                    )
                                }
                            },
                            canOpenSettings = uiState.settings != null && onSettingsOpenChange != null,
                            onToggleSettings = {
                                addOpen = false
                                placingMode = false
                                onSettingsOpenChange?.invoke(!isSettingsOpen)
                            },
                            settingsPopoverContent = {
                                if (uiState.settings != null && onSettingsOpenChange != null) {
                                    NoteeMapSettingsPanel(
                                        isOpen = isSettingsOpen,
                                        settings = uiState.settings,
                                        onEditData = {
                                            onSettingsOpenChange(false)
                                            onEditData?.invoke()
                                        },
                                        onClose = { onSettingsOpenChange(false) },
                                    )
                                }
                            },
                            onSelect3d = { onKindChange("3d") },
                            onSelect2d = { onKindChange("2d") },
                            onToggleFullscreen = onToggleFullscreen,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .alpha(chromeAlpha),
                        )

                        // Bottom-left discreet horizontal pan (3D), zoom (Z) & recenter strip (hover-only)
                        val zoomShape = RoundedCornerShape(7.dp)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .alpha(chromeAlpha)
                                .shadow(2.dp, zoomShape, ambientColor = Color.Black.copy(alpha = 0.06f))
                                .clip(zoomShape)
                                .background(palette.pillBg)
                                .border(0.65.dp, palette.border, zoomShape),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (is3d) {
                                val moveDesc = stringResource(Res.string.composition_map_move_globe)
                                MoveGlobeMiniBtn(
                                    active = panMode3d,
                                    a11yLabel = moveDesc,
                                    palette = palette,
                                    onClick = {
                                        placingMode = false
                                        panMode3d = !panMode3d
                                    },
                                )
                                VerticalDivider(Modifier.height(16.dp), thickness = 0.5.dp, color = palette.border)
                            }
                            val zoomInDesc = stringResource(Res.string.composition_map_zoom_in)
                            ZoomMiniBtn("+", zoomInDesc, palette) { camera.zoomBy(scope, 1.38f, is3d, onCommitView) }
                            VerticalDivider(Modifier.height(16.dp), thickness = 0.5.dp, color = palette.border)
                            val zoomOutDesc = stringResource(Res.string.composition_map_zoom_out)
                            ZoomMiniBtn("−", zoomOutDesc, palette) { camera.zoomBy(scope, 1f / 1.38f, is3d, onCommitView) }
                            VerticalDivider(Modifier.height(16.dp), thickness = 0.5.dp, color = palette.border)
                            val recenterDesc = stringResource(Res.string.composition_map_recenter)
                            Box(
                                modifier = Modifier
                                    .size(width = 26.dp, height = 24.dp)
                                    .clickable(role = Role.Button) {
                                        panMode3d = false
                                        camera.recenterOrWorld(scope, stops, activeIndex.coerceAtLeast(0), cardOpen, is3d, onCommitView)
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .semantics { contentDescription = recenterDesc },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(ActionbarIconPack.Focus2, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(12.dp))
                            }
                        }
                    }

                    // Step edit/detail card (opened explicitly via "Modifier" or fullscreen pin click)
                    val activeStep = uiState.steps.getOrNull(activeIndex)
                    if (cardOpen && activeStep != null) {
                        NoteeMapStepCard(
                            itemKey = uiState.itemKey,
                            index = activeIndex,
                            stepUi = activeStep,
                            atlas = atlas,
                            unit = uiState.unit,
                            isFrench = isFrench,
                            actions = uiState.actions,
                            palette = palette,
                            startInEditMode = cardStartsEditing,
                            onClose = { onCardOpenChange(false) },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        )
                    }
                }
            }
        }

        val bodyModifier = if (isFullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()

        // Timeline layout modes:
        // - Off: map stage only
        // - Minimal: sleek compact side-by-side list on wide panes (>= 620dp) or below on narrow panes
        // - Full: full-width Neat Premium alternating centered timeline below the map (or side drawer in fullscreen)
        BoxWithConstraints(modifier = bodyModifier) {
            val isMinimal = resolvedTimelineMode == NoteeMapTimelineMode.Minimal
            val sideBySide = resolvedTimelineMode != NoteeMapTimelineMode.Off &&
                maxWidth >= SplitThresholdWidth &&
                (isFullscreen || isMinimal)
            val stageHeight = uiState.height.dp
            when {
                resolvedTimelineMode == NoteeMapTimelineMode.Off -> {
                    stageContent(if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(stageHeight))
                }
                sideBySide -> {
                    val rowMod = if (isFullscreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = stageHeight.coerceAtMost(360.dp))
                    }
                    Row(modifier = rowMod) {
                        stageContent(Modifier.weight(1f).fillMaxHeight())
                        VerticalDivider(thickness = 0.5.dp, color = palette.border.copy(alpha = palette.border.alpha * 0.65f))
                        val sideMod = if (isFullscreen) {
                            Modifier.width(if (isMinimal) TimelineSideWidth else 290.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                        } else {
                            Modifier.width(TimelineSideWidth)
                        }
                        NoteeMapTimeline(
                            itemKey = uiState.itemKey,
                            steps = uiState.steps,
                            unit = uiState.unit,
                            activeIndex = activeIndex.coerceAtLeast(0),
                            compactSide = isMinimal || !isFullscreen,
                            showQuickActions = showHoverChrome,
                            canEdit = uiState.actions != null,
                            forPdf = forPdf,
                            isFrench = isFrench,
                            palette = palette,
                            actions = uiState.actions,
                            onSelect = selectStop,
                            onEditStep = editStop,
                            modifier = sideMod,
                        )
                    }
                }
                else -> {
                    Column(modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                        stageContent(
                            if (isFullscreen) Modifier.weight(1f).fillMaxWidth()
                            else Modifier.fillMaxWidth().height(stageHeight.coerceAtMost(340.dp)),
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = palette.border.copy(alpha = palette.border.alpha * 0.65f))
                        val belowMod = if (isFullscreen) {
                            Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                        } else {
                            // Completely non-scrollable in the document so every step, note, and photo prints cleanly!
                            Modifier.fillMaxWidth()
                        }
                        NoteeMapTimeline(
                            itemKey = uiState.itemKey,
                            steps = uiState.steps,
                            unit = uiState.unit,
                            activeIndex = activeIndex.coerceAtLeast(0),
                            compactSide = isMinimal,
                            showQuickActions = showHoverChrome,
                            canEdit = uiState.actions != null,
                            forPdf = forPdf,
                            isFrench = isFrench,
                            palette = palette,
                            actions = uiState.actions,
                            onSelect = selectStop,
                            onEditStep = editStop,
                            modifier = belowMod,
                        )
                    }
                }
            }
        }

        if (!isFullscreen) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.75.dp, color = palette.border.copy(alpha = palette.border.alpha * hairlineAlpha))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapHeaderStrip(
    title: String,
    stats: com.melanoxy.noteelus.notee.NoteeMapStats,
    stopCount: Int,
    unit: NoteeMapUnit,
    atlas: WorldAtlas,
    isFrench: Boolean,
    palette: NoteeMapPalette,
    forPdf: Boolean,
    countriesOpen: Boolean,
    onCountriesOpenChange: (Boolean) -> Unit,
) {
    val unitLabel = if (unit == NoteeMapUnit.Mi) "mi" else "km"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = NoteeStyle().copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.25).sp,
                    color = palette.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
            )
        } else {
            Spacer(Modifier.width(1.dp))
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            StatReadout(formatMapDistance(stats.totalKm, unit), unitLabel, palette)
            StatSeparator(palette)
            StatReadout(stopCount.toString(), stringResource(Res.string.composition_map_stat_stops), palette)

            if (stats.visitedCountryIsos.isNotEmpty()) {
                StatSeparator(palette)
                Box {
                    val clickableCountries = !forPdf
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .then(
                                if (clickableCountries) {
                                    Modifier
                                        .clickable(role = Role.Button) { onCountriesOpenChange(!countriesOpen) }
                                        .pointerHoverIcon(PointerIcon.Hand)
                                } else Modifier,
                            )
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = stats.visitedCountryIsos.size.toString(),
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                color = palette.accent,
                            ),
                        )
                        Text(
                            text = stringResource(Res.string.composition_map_stat_countries),
                            style = NoteeStyle().copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = palette.textMuted,
                            ),
                        )
                    }
                    NoteeMapCountriesPopover(
                        isOpen = countriesOpen && clickableCountries,
                        isos = stats.visitedCountryIsos,
                        atlas = atlas,
                        isFrench = isFrench,
                        palette = palette,
                        onClose = { onCountriesOpenChange(false) },
                    )
                }
            }

            stats.durationDays?.let { days ->
                StatSeparator(palette)
                StatReadout(days.toString(), stringResource(Res.string.composition_map_stat_days), palette)
            }
        }
    }
}

@Composable
private fun StatReadout(
    value: String,
    label: String,
    palette: NoteeMapPalette,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(vertical = 1.dp),
    ) {
        Text(
            text = value,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
                color = palette.text,
            ),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                color = palette.textMuted,
            ),
        )
    }
}

@Composable
private fun StatSeparator(palette: NoteeMapPalette) {
    Text(
        text = "·",
        style = NoteeStyle().copy(fontSize = 11.5.sp, color = palette.textHint.copy(alpha = 0.55f)),
    )
}

// Single quiet translucent micro-bar revealed ONLY on hover (or tap/fullscreen):
//   [ 3D | 2D  |  + Étape  |  ⚙  ⤢ ]
@Composable
private fun HoverMicroToolbar(
    is3d: Boolean,
    isFullscreen: Boolean,
    palette: NoteeMapPalette,
    canAddStep: Boolean,
    addOpen: Boolean,
    onToggleAdd: () -> Unit,
    addPopoverContent: @Composable () -> Unit,
    canOpenSettings: Boolean,
    onToggleSettings: () -> Unit,
    settingsPopoverContent: @Composable () -> Unit,
    onSelect3d: () -> Unit,
    onSelect2d: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barShape = RoundedCornerShape(8.dp)

    Row(
        modifier = modifier
            .shadow(3.dp, barShape, ambientColor = Color.Black.copy(alpha = 0.08f))
            .clip(barShape)
            .background(palette.pillBg)
            .border(0.65.dp, palette.border, barShape)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ModeChip(stringResource(Res.string.composition_map_mode_3d), is3d, palette, onSelect3d)
        ModeChip(stringResource(Res.string.composition_map_mode_2d), !is3d, palette, onSelect2d)

        if (canAddStep) {
            VerticalDivider(Modifier.height(13.dp).padding(horizontal = 3.dp), thickness = 0.65.dp, color = palette.border)
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (addOpen) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable(role = Role.Button, onClick = onToggleAdd)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(ActionbarIconPack.Plus, contentDescription = null, tint = palette.accent, modifier = Modifier.size(11.dp))
                    Text(
                        text = stringResource(Res.string.composition_map_add_step),
                        style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = palette.text),
                    )
                }
                addPopoverContent()
            }
        }

        VerticalDivider(Modifier.height(13.dp).padding(horizontal = 3.dp), thickness = 0.65.dp, color = palette.border)

        if (canOpenSettings) {
            Box {
                val settingsDesc = stringResource(Res.string.composition_map_settings)
                MicroBarIconBtn(settingsDesc, onToggleSettings) {
                    Icon(ActionbarIconPack.Settings, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(13.dp))
                }
                settingsPopoverContent()
            }
        }

        val fsDesc = stringResource(if (isFullscreen) Res.string.composition_map_close else Res.string.composition_map_fullscreen)
        MicroBarIconBtn(fsDesc, onToggleFullscreen) {
            Icon(
                imageVector = if (isFullscreen) NoteeIconPack.X else NoteeIconPack.FullWindow,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = active }
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) palette.accent else palette.textMuted,
            ),
        )
    }
}

@Composable
private fun MicroBarIconBtn(
    a11yLabel: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MoveGlobeMiniBtn(
    active: Boolean,
    a11yLabel: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 26.dp, height = 24.dp)
            .background(if (active) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = a11yLabel
                selected = active
            },
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (active) palette.accent else palette.textMuted
        Canvas(modifier = Modifier.size(12.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val sw = 1.25.dp.toPx()
            val head = 2.2.dp.toPx()
            val pad = 1.dp.toPx()
            // Horizontal & vertical cross axes
            drawLine(tint, Offset(pad, cy), Offset(w - pad, cy), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx, pad), Offset(cx, h - pad), sw, cap = StrokeCap.Round)
            // 4 crisp arrowheads
            drawLine(tint, Offset(cx - head, pad + head), Offset(cx, pad), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx + head, pad + head), Offset(cx, pad), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx - head, h - pad - head), Offset(cx, h - pad), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(cx + head, h - pad - head), Offset(cx, h - pad), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(pad + head, cy - head), Offset(pad, cy), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(pad + head, cy + head), Offset(pad, cy), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w - pad - head, cy - head), Offset(w - pad, cy), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w - pad - head, cy + head), Offset(w - pad, cy), sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun ZoomMiniBtn(
    glyph: String,
    a11yLabel: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 25.dp, height = 24.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
        )
    }
}

private fun nearestCityName(lat: Double, lon: Double, index: MapPlaceIndex): String? {
    var bestName: String? = null
    var bestKm = 60.0
    for (entry in index.entries) {
        if (entry.isCountry) continue
        if (abs(entry.lat - lat) > 1.0 || abs(entry.lon - lon) > 1.5) continue
        val d = haversineDistanceKm(lat, lon, entry.lat, entry.lon)
        if (d < bestKm) {
            bestKm = d
            bestName = entry.name
        }
    }
    return bestName
}
