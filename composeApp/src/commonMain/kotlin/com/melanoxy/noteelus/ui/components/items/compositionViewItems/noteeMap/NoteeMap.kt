package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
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
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.notee.NoteeMapWorldData
import com.melanoxy.noteelus.notee.WorldAtlas
import com.melanoxy.noteelus.notee.formatMapDistance
import com.melanoxy.noteelus.notee.haversineDistanceKm
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.theme.EditorFontFamily
import com.melanoxy.noteelus.ui.theme.LocalAppLocale
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_map_add_step
import noteelus.composeapp.generated.resources.composition_map_close
import noteelus.composeapp.generated.resources.composition_map_custom_point
import noteelus.composeapp.generated.resources.composition_map_fullscreen
import noteelus.composeapp.generated.resources.composition_map_mode_2d
import noteelus.composeapp.generated.resources.composition_map_mode_3d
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

private val MapCornerRadius = 12.dp
private val SplitThresholdWidth = 620.dp
private val TimelineSideWidth = 244.dp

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

    // Shared interactive camera and selection state across inline & fullscreen modes
    val camera = remember(uiState.itemKey) { NoteeMapCameraState() }
    var activeIndex by remember(uiState.itemKey) { mutableIntStateOf(if (uiState.steps.isNotEmpty()) uiState.steps.lastIndex else -1) }
    var cardOpen by remember(uiState.itemKey) { mutableStateOf(false) }
    var isFullscreen by remember(uiState.itemKey) { mutableStateOf(false) }
    var fullscreenSettingsOpen by remember(uiState.itemKey) { mutableStateOf(false) }
    // Local 3D/2D override used only in read-only mode (editable mode writes directly to Markdown fence)
    var readOnlyKind by remember(uiState.itemKey, uiState.kind) { mutableStateOf(uiState.kind) }
    val effectiveKind = if (uiState.settings != null) uiState.kind else readOnlyKind

    // Keep activeIndex valid as stops are added/removed
    var previousCount by remember(uiState.itemKey) { mutableIntStateOf(uiState.steps.size) }
    LaunchedEffect(uiState.steps.size) {
        val count = uiState.steps.size
        when {
            count == 0 -> {
                activeIndex = -1
                cardOpen = false
            }
            count > previousCount -> {
                activeIndex = count - 1
                cardOpen = true
            }
            activeIndex !in 0 until count -> {
                activeIndex = count - 1
            }
        }
        previousCount = count
    }

    NoteeMapSurface(
        uiState = uiState,
        atlas = atlas,
        placeIndex = placeIndex,
        effectiveKind = effectiveKind,
        onKindChange = { nextKind ->
            if (uiState.settings != null) uiState.settings.onKind(nextKind) else readOnlyKind = nextKind
        },
        activeIndex = activeIndex,
        onActiveIndexChange = { idx, openCard ->
            activeIndex = idx
            if (openCard) cardOpen = true
        },
        cardOpen = cardOpen && !forPdf,
        onCardOpenChange = { cardOpen = it },
        isFullscreen = false,
        onToggleFullscreen = {
            onSettingsOpenChange?.invoke(false)
            isFullscreen = true
        },
        isSettingsOpen = isSettingsOpen && !isFullscreen,
        onSettingsOpenChange = onSettingsOpenChange,
        onEditData = onEditData,
        camera = camera,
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
                    .background(Notee.colors.windowBg.copy(alpha = 0.94f))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .onPreviewKeyEvent { event ->
                        val isEsc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                        if (isEsc) {
                            if (fullscreenSettingsOpen) fullscreenSettingsOpen = false
                            else isFullscreen = false
                        }
                        isEsc
                    }
                    .padding(14.dp),
            ) {
                NoteeMapSurface(
                    uiState = uiState,
                    atlas = atlas,
                    placeIndex = placeIndex,
                    effectiveKind = effectiveKind,
                    onKindChange = { nextKind ->
                        if (uiState.settings != null) uiState.settings.onKind(nextKind) else readOnlyKind = nextKind
                    },
                    activeIndex = activeIndex,
                    onActiveIndexChange = { idx, openCard ->
                        activeIndex = idx
                        if (openCard) cardOpen = true
                    },
                    cardOpen = cardOpen,
                    onCardOpenChange = { cardOpen = it },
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
    onActiveIndexChange: (Int, openCard: Boolean) -> Unit,
    cardOpen: Boolean,
    onCardOpenChange: (Boolean) -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    isSettingsOpen: Boolean,
    onSettingsOpenChange: ((Boolean) -> Unit)?,
    onEditData: (() -> Unit)?,
    camera: NoteeMapCameraState,
    palette: NoteeMapPalette,
    isFrench: Boolean,
    forPdf: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val is3d = effectiveKind == "3d"
    val stops = remember(uiState.steps) { uiState.steps.map { it.stop } }
    val shape = RoundedCornerShape(MapCornerRadius)

    var addOpen by remember { mutableStateOf(false) }
    var countriesOpen by remember { mutableStateOf(false) }
    var placingMode by remember { mutableStateOf(false) }
    val customPointLabel = stringResource(Res.string.composition_map_custom_point)

    val selectStop: (Int) -> Unit = { idx ->
        if (idx in stops.indices) {
            onActiveIndexChange(idx, true)
            camera.focusStop(scope, stops[idx], is3d)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardBg)
            .border(0.75.dp, palette.border, shape),
    ) {
        // Editorial header: Title on left + monospace clickable stats strip on right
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
                    .background(palette.timelineBg)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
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

        HorizontalDivider(thickness = 0.5.dp, color = palette.border)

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
                    cardVisible = cardOpen && activeIndex in uiState.steps.indices,
                    placingMode = placingMode,
                    interactive = !forPdf,
                    palette = palette,
                    camera = camera,
                    onSelectStop = selectStop,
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
                    // Top-left: crisp 3D | 2D segmented glass pill
                    ModeSwitchPill(
                        is3d = is3d,
                        palette = palette,
                        onSelect3d = { onKindChange("3d") },
                        onSelect2d = { onKindChange("2d") },
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                    )

                    // Top-center: click-to-place instruction banner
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

                    // Top-right: + Étape, Settings, Fullscreen controls
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (uiState.actions != null) {
                            Box {
                                val pillShape = RoundedCornerShape(8.dp)
                                Row(
                                    modifier = Modifier
                                        .shadow(2.dp, pillShape, ambientColor = Color.Black.copy(alpha = 0.08f))
                                        .clip(pillShape)
                                        .background(palette.pillBg)
                                        .border(0.65.dp, palette.border, pillShape)
                                        .clickable(role = Role.Button) {
                                            placingMode = false
                                            addOpen = !addOpen
                                        }
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(ActionbarIconPack.Plus, contentDescription = null, tint = palette.accent, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = stringResource(Res.string.composition_map_add_step),
                                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = palette.text),
                                    )
                                }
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
                        }

                        if (uiState.settings != null && onSettingsOpenChange != null) {
                            Box {
                                val settingsDesc = stringResource(Res.string.composition_map_settings)
                                FloatingIconPill(settingsDesc, palette, onClick = {
                                    addOpen = false
                                    placingMode = false
                                    onSettingsOpenChange(!isSettingsOpen)
                                }) {
                                    Icon(ActionbarIconPack.Settings, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                                }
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
                        }

                        val fsDesc = stringResource(if (isFullscreen) Res.string.composition_map_close else Res.string.composition_map_fullscreen)
                        FloatingIconPill(fsDesc, palette, onClick = onToggleFullscreen) {
                            Icon(
                                imageVector = if (isFullscreen) NoteeIconPack.X else NoteeIconPack.FullWindow,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    // Bottom-left: +, −, recenter stack (never hijacks note scrolling)
                    val zoomShape = RoundedCornerShape(8.dp)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .shadow(2.dp, zoomShape, ambientColor = Color.Black.copy(alpha = 0.08f))
                            .clip(zoomShape)
                            .background(palette.pillBg)
                            .border(0.65.dp, palette.border, zoomShape),
                    ) {
                        val zoomInDesc = stringResource(Res.string.composition_map_zoom_in)
                        ZoomMiniBtn("+", zoomInDesc, palette) { camera.zoomBy(scope, 1.32f, is3d) }
                        HorizontalDivider(Modifier.width(28.dp), thickness = 0.5.dp, color = palette.border)
                        val zoomOutDesc = stringResource(Res.string.composition_map_zoom_out)
                        ZoomMiniBtn("−", zoomOutDesc, palette) { camera.zoomBy(scope, 1f / 1.32f, is3d) }
                        HorizontalDivider(Modifier.width(28.dp), thickness = 0.5.dp, color = palette.border)
                        val recenterDesc = stringResource(Res.string.composition_map_recenter)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clickable(role = Role.Button) {
                                    camera.recenterOrWorld(scope, stops, activeIndex.coerceAtLeast(0), cardOpen, is3d)
                                }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .semantics { contentDescription = recenterDesc },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(ActionbarIconPack.Focus2, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(13.dp))
                        }
                    }

                    // Bottom-right: floating Step Card for active stop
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
                            onClose = { onCardOpenChange(false) },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        )
                    }
                }
            }
        }

        val bodyModifier = if (isFullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()

        BoxWithConstraints(modifier = bodyModifier) {
            val sideBySide = uiState.showTimeline && maxWidth >= SplitThresholdWidth
            val stageHeight = uiState.height.dp
            when {
                !uiState.showTimeline -> {
                    stageContent(if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(stageHeight))
                }
                sideBySide -> {
                    Row(modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(stageHeight)) {
                        stageContent(Modifier.weight(1f).fillMaxHeight())
                        VerticalDivider(thickness = 0.5.dp, color = palette.border)
                        NoteeMapTimeline(
                            steps = uiState.steps,
                            stats = uiState.stats,
                            unit = uiState.unit,
                            activeIndex = activeIndex.coerceAtLeast(0),
                            canEdit = uiState.actions != null && !forPdf,
                            isFrench = isFrench,
                            palette = palette,
                            onSelect = selectStop,
                            onReorder = uiState.actions?.onReorderStop,
                            onAddClick = if (uiState.actions != null) {
                                { addOpen = true }
                            } else null,
                            modifier = Modifier.width(TimelineSideWidth).fillMaxHeight(),
                        )
                    }
                }
                else -> {
                    Column(modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                        stageContent(
                            if (isFullscreen) Modifier.weight(1f).fillMaxWidth()
                            else Modifier.fillMaxWidth().height(stageHeight),
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                        NoteeMapTimeline(
                            steps = uiState.steps,
                            stats = uiState.stats,
                            unit = uiState.unit,
                            activeIndex = activeIndex.coerceAtLeast(0),
                            canEdit = uiState.actions != null && !forPdf,
                            isFrench = isFrench,
                            palette = palette,
                            onSelect = selectStop,
                            onReorder = uiState.actions?.onReorderStop,
                            onAddClick = if (uiState.actions != null) {
                                { addOpen = true }
                            } else null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 230.dp),
                        )
                    }
                }
            }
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
    val monoFont = EditorFontFamily()
    val unitLabel = if (unit == NoteeMapUnit.Mi) "MI" else "KM"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = NoteeStyle().copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = palette.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
            )
        } else {
            Spacer(Modifier.width(1.dp))
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            StatReadout(formatMapDistance(stats.totalKm, unit), unitLabel, palette, monoFont)
            StatSeparator(palette, monoFont)
            StatReadout(stopCount.toString(), stringResource(Res.string.composition_map_stat_stops), palette, monoFont)

            if (stats.visitedCountryIsos.isNotEmpty()) {
                StatSeparator(palette, monoFont)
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
                            style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.accent),
                        )
                        Text(
                            text = stringResource(Res.string.composition_map_stat_countries),
                            style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 9.5.sp, letterSpacing = 0.6.sp, color = palette.textMuted),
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
                StatSeparator(palette, monoFont)
                StatReadout(days.toString(), stringResource(Res.string.composition_map_stat_days), palette, monoFont)
            }
        }
    }
}

@Composable
private fun StatReadout(
    value: String,
    label: String,
    palette: NoteeMapPalette,
    monoFont: androidx.compose.ui.text.font.FontFamily,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(vertical = 1.dp),
    ) {
        Text(
            text = value,
            style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.text),
        )
        Text(
            text = label,
            style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 9.5.sp, letterSpacing = 0.6.sp, color = palette.textMuted),
        )
    }
}

@Composable
private fun StatSeparator(palette: NoteeMapPalette, monoFont: androidx.compose.ui.text.font.FontFamily) {
    Text(
        text = "·",
        style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 11.sp, color = palette.textHint),
    )
}

@Composable
private fun ModeSwitchPill(
    is3d: Boolean,
    palette: NoteeMapPalette,
    onSelect3d: () -> Unit,
    onSelect2d: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outerShape = RoundedCornerShape(8.dp)
    val monoFont = EditorFontFamily()
    Row(
        modifier = modifier
            .shadow(2.dp, outerShape, ambientColor = Color.Black.copy(alpha = 0.08f))
            .clip(outerShape)
            .background(palette.pillBg)
            .border(0.65.dp, palette.border, outerShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ModeChip(stringResource(Res.string.composition_map_mode_3d), is3d, palette, monoFont, onSelect3d)
        ModeChip(stringResource(Res.string.composition_map_mode_2d), !is3d, palette, monoFont, onSelect2d)
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    palette: NoteeMapPalette,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) palette.pillActiveBg else Color.Transparent)
            .then(if (active) Modifier.border(0.5.dp, palette.border, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = active }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(
                fontFamily = monoFont,
                fontSize = 10.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.5.sp,
                color = if (active) palette.accent else palette.textMuted,
            ),
        )
    }
}

@Composable
private fun FloatingIconPill(
    a11yLabel: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(28.dp)
            .shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.08f))
            .clip(shape)
            .background(palette.pillBg)
            .border(0.65.dp, palette.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        content()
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
            .size(28.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = a11yLabel },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.text),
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
