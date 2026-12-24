package com.melanoxy.noteelus.feature.pane.items.noteeMap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.notee.MapPlace
import com.melanoxy.noteelus.core.notee.MapPlaceIndex
import com.melanoxy.noteelus.core.notee.NOTEE_MAP_COLORS
import com.melanoxy.noteelus.core.notee.NOTEE_MAP_HEIGHTS
import com.melanoxy.noteelus.core.notee.NOTEE_MAP_KINDS
import com.melanoxy.noteelus.core.notee.NoteeMapPhotoRef
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.WorldAtlas
import com.melanoxy.noteelus.core.notee.mergeMapPlaces
import com.melanoxy.noteelus.core.filekit.exif.readMapPhotoExif
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.rememberFilePickerLauncher
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAccentDots
import com.melanoxy.noteelus.core.designsystem.settings.SettingsCard
import com.melanoxy.noteelus.core.designsystem.settings.SettingsRow
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSectionHeader
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSegmented
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.core.designsystem.theme.BigElevation
import com.melanoxy.noteelus.core.designsystem.theme.EditorFontFamily
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.common.normalizeHexColor
import com.melanoxy.noteelus.core.designsystem.theme.toNoteeColorCode
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.BelowOrAbove
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.HeightRow
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.SheetPosition
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.TitleField
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.colorNameOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_graph_edit_data
import com.melanoxy.noteelus.core.resources.composition_graph_title
import com.melanoxy.noteelus.core.resources.composition_map_add_step
import com.melanoxy.noteelus.core.resources.composition_map_close
import com.melanoxy.noteelus.core.resources.composition_map_color
import com.melanoxy.noteelus.core.resources.composition_map_custom_point
import com.melanoxy.noteelus.core.resources.composition_map_display
import com.melanoxy.noteelus.core.resources.composition_map_exif_no_gps
import com.melanoxy.noteelus.core.resources.composition_map_from_exif
import com.melanoxy.noteelus.core.resources.composition_map_kind_2d
import com.melanoxy.noteelus.core.resources.composition_map_kind_3d
import com.melanoxy.noteelus.core.resources.composition_map_place_on_map
import com.melanoxy.noteelus.core.resources.composition_map_search_no_results
import com.melanoxy.noteelus.core.resources.composition_map_search_online
import com.melanoxy.noteelus.core.resources.composition_map_search_online_failed
import com.melanoxy.noteelus.core.resources.composition_map_search_online_loading
import com.melanoxy.noteelus.core.resources.composition_map_search_online_none
import com.melanoxy.noteelus.core.resources.composition_map_search_placeholder
import com.melanoxy.noteelus.core.resources.composition_map_settings
import com.melanoxy.noteelus.core.resources.composition_map_show_graticule
import com.melanoxy.noteelus.core.resources.composition_map_show_route
import com.melanoxy.noteelus.core.resources.composition_map_show_shadow
import com.melanoxy.noteelus.core.resources.composition_map_show_timeline
import com.melanoxy.noteelus.core.resources.composition_map_show_visited
import com.melanoxy.noteelus.core.resources.composition_map_source_local
import com.melanoxy.noteelus.core.resources.composition_map_source_online
import com.melanoxy.noteelus.core.resources.composition_map_style_3d
import com.melanoxy.noteelus.core.resources.composition_map_style_dots
import com.melanoxy.noteelus.core.resources.composition_map_style_wireframe
import com.melanoxy.noteelus.core.resources.composition_map_timeline_full
import com.melanoxy.noteelus.core.resources.composition_map_timeline_minimal
import com.melanoxy.noteelus.core.resources.composition_map_timeline_off
import com.melanoxy.noteelus.core.resources.composition_map_unit
import com.melanoxy.noteelus.core.resources.composition_map_delete
import com.melanoxy.noteelus.core.resources.composition_map_visited_countries
import org.jetbrains.compose.resources.stringResource

private val SheetWindowWidth = 600.dp
private val SettingsPanelWidth = 340.dp
private val PanelShape = RoundedCornerShape(12.dp)
private val SheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

// How the online search of what is typed ended
private enum class OnlineOutcome { Found, Nothing, Failed }

// ---- ADD STEP POPOVER (HYBRID CITY/COUNTRY SEARCH + PLACE ON MAP + EXIF PHOTO) ----

@Composable
internal fun NoteeMapAddPopover(
    isOpen: Boolean,
    atlas: WorldAtlas,
    placeIndex: MapPlaceIndex,
    isFrench: Boolean,
    actions: NoteeMapActions,
    palette: NoteeMapPalette,
    onStartPlaceOnMap: () -> Unit,
    onAdded: (NoteeMapStop) -> Unit,
    onClose: () -> Unit,
) {
    if (!isOpen) return
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val monoFont = EditorFontFamily()
    val gap = with(density) { 8.dp.roundToPx() }
    val customPointLabel = stringResource(Res.string.composition_map_custom_point)

    var query by remember { mutableStateOf("") }
    var onlineResults by remember { mutableStateOf<List<MapPlace>>(emptyList()) }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineOutcome by remember { mutableStateOf<OnlineOutcome?>(null) }
    val resultsScroll = rememberScrollState()
    var exifError by remember { mutableStateOf(false) }

    val localResults = remember(query, placeIndex, atlas, isFrench) {
        placeIndex.search(query, limit = 7) { iso -> atlas.countryName(iso, isFrench) }
    }

    val exifPhotoPicker = rememberFilePickerLauncher(
        type = PickerType.ImageWithMetadata,
        mode = PickerMode.Single,
        platformSettings = LocalAppConfiguration.current.platformSettings,
    ) { picked ->
        if (picked == null) return@rememberFilePickerLauncher
        scope.launch {
            exifError = false
            val bytes = runCatching { picked.readBytes() }.getOrNull() ?: return@launch
            // Inspect EXIF GPS BEFORE storing so a photo without GPS never creates an orphan attachment
            val preExif = withContext(Dispatchers.Default) { readMapPhotoExif(bytes) }
            if (!preExif.hasCoordinates) {
                exifError = true
                return@launch
            }
            val lat = preExif.lat!!
            val lon = preExif.lon!!
            val fileName = runCatching { picked.name }.getOrNull()?.ifBlank { null } ?: "photo.jpg"
            val stored = actions.onStorePhoto(fileName, bytes) ?: return@launch
            val iso = atlas.findCountryIso(lon.toFloat(), lat.toFloat())
            val nearest = placeIndex.nearestCity(lat, lon, withinKm = 75.0)?.name
            val stopName = nearest
                ?: atlas.countryName(iso, isFrench).takeIf { it.isNotEmpty() && it != iso }
                ?: stored.caption.ifBlank { customPointLabel }
            val stop = NoteeMapStop(
                name = stopName,
                lat = lat,
                lon = lon,
                iso = iso,
                date = preExif.date.orEmpty().ifBlank { stored.exif.date.orEmpty() },
                photos = listOf(NoteeMapPhotoRef(alt = stored.caption, dest = stored.storedName)),
            )
            onAdded(stop)
            onClose()
        }
    }

    Popup(
        popupPositionProvider = BelowOrAbove(gap),
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(11.dp)
        Column(
            modifier = Modifier
                .width(296.dp)
                .heightIn(max = 420.dp)
                .shadow(BigElevation, shape)
                .clip(shape)
                .background(Notee.colors.cardBg)
                .border(0.75.dp, palette.border, shape)
                .onPreviewKeyEvent { event ->
                    val isEsc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                    if (isEsc) onClose()
                    isEsc
                }
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.composition_map_add_step),
                    style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.text),
                )
                val closeLabel = stringResource(Res.string.composition_map_close)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = onClose)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = closeLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NoteeIconPack.X, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(13.dp))
                }
            }

            CompactMapField(
                value = query,
                onValueChange = {
                    query = it
                    exifError = false
                    onlineResults = emptyList()
                    onlineOutcome = null
                },
                placeholder = stringResource(Res.string.composition_map_search_placeholder),
                palette = palette,
            )

            // What was just searched online comes first: under the local results it would be out of sight
            val combined = remember(localResults, onlineResults) { mergeMapPlaces(onlineResults, localResults) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 216.dp)
                    .verticalScroll(resultsScroll),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val message = when {
                    onlineOutcome == OnlineOutcome.Failed -> stringResource(Res.string.composition_map_search_online_failed)
                    onlineOutcome == OnlineOutcome.Nothing -> stringResource(Res.string.composition_map_search_online_none, query.trim())
                    combined.isEmpty() && query.trim().isNotEmpty() -> stringResource(Res.string.composition_map_search_no_results, query.trim())
                    else -> null
                }
                if (message != null) {
                    Text(
                        text = message,
                        style = NoteeStyle().copy(fontSize = 11.sp, color = palette.textMuted),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                combined.forEach { place ->
                    val subtitle = place.countryLabel.ifEmpty {
                        if (place.isCountry) place.iso else atlas.countryName(place.iso, isFrench)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(role = Role.Button) {
                                val resolvedIso = place.iso.ifEmpty {
                                    atlas.findCountryIso(place.lon.toFloat(), place.lat.toFloat())
                                }
                                onAdded(
                                    NoteeMapStop(
                                        name = place.name,
                                        lat = place.lat,
                                        lon = place.lon,
                                        iso = resolvedIso,
                                    ),
                                )
                                onClose()
                            }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = place.name,
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    style = NoteeStyle().copy(fontSize = 10.sp, color = palette.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        val badgeLabel = stringResource(
                            if (place.isOnlineResult) Res.string.composition_map_source_online
                            else Res.string.composition_map_source_local,
                        )
                        Text(
                            text = badgeLabel,
                            style = NoteeStyle().copy(
                                fontFamily = monoFont,
                                fontSize = 9.sp,
                                color = if (place.isOnlineResult) palette.accent else palette.textHint,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .border(0.5.dp, if (place.isOnlineResult) palette.accent.copy(alpha = 0.45f) else palette.border, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Once Photon has answered for this name, asking again would show the same places
            if (query.trim().length >= 2 && (onlineOutcome == null || onlineOutcome == OnlineOutcome.Failed)) {
                val searchShape = RoundedCornerShape(7.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(searchShape)
                        .background(palette.ocean.copy(alpha = 0.7f))
                        .border(0.6.dp, palette.border, searchShape)
                        .clickable(enabled = !onlineLoading, role = Role.Button) {
                            val q = query.trim()
                            onlineLoading = true
                            scope.launch {
                                val found = try {
                                    actions.onSearchOnline(q, isFrench)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                                if (query.trim() == q) {
                                    onlineResults = found.orEmpty()
                                    onlineOutcome = when {
                                        found == null -> OnlineOutcome.Failed
                                        found.isEmpty() -> OnlineOutcome.Nothing
                                        else -> OnlineOutcome.Found
                                    }
                                    resultsScroll.scrollTo(0)
                                }
                                onlineLoading = false
                            }
                        }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(NoteeIconPack.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                    Text(
                        text = stringResource(
                            if (onlineLoading) Res.string.composition_map_search_online_loading
                            else Res.string.composition_map_search_online,
                        ),
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (exifError) {
                Text(
                    text = stringResource(Res.string.composition_map_exif_no_gps),
                    style = NoteeStyle().copy(fontSize = 10.5.sp, color = palette.accent),
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = palette.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PopoverActionButton(
                    icon = ActionbarIconPack.Focus2,
                    label = stringResource(Res.string.composition_map_place_on_map),
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onClose()
                        onStartPlaceOnMap()
                    },
                )
                PopoverActionButton(
                    icon = ToolbarIconPack.Polaroid,
                    label = stringResource(Res.string.composition_map_from_exif),
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = { exifPhotoPicker.launch() },
                )
            }
        }
    }
}

@Composable
private fun PopoverActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    palette: NoteeMapPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .border(0.65.dp, palette.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = palette.textMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---- VISITED COUNTRIES POPOVER ----

@Composable
internal fun NoteeMapCountriesPopover(
    isOpen: Boolean,
    isos: List<String>,
    atlas: WorldAtlas,
    isFrench: Boolean,
    palette: NoteeMapPalette,
    onClose: () -> Unit,
) {
    if (!isOpen || isos.isEmpty()) return
    val density = LocalDensity.current
    val monoFont = EditorFontFamily()
    val gap = with(density) { 6.dp.roundToPx() }
    Popup(
        popupPositionProvider = BelowOrAbove(gap),
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .width(220.dp)
                .heightIn(max = 260.dp)
                .shadow(BigElevation, shape)
                .clip(shape)
                .background(Notee.colors.cardBg)
                .border(0.75.dp, palette.border, shape)
                .onPreviewKeyEvent { event ->
                    val isEsc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                    if (isEsc) onClose()
                    isEsc
                }
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(Res.string.composition_map_visited_countries).uppercase(),
                style = NoteeStyle().copy(
                    fontFamily = monoFont,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                    color = palette.textMuted,
                ),
            )
            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                isos.forEach { iso ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = atlas.countryName(iso, isFrench),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = palette.text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = iso,
                            style = NoteeStyle().copy(fontFamily = monoFont, fontSize = 10.sp, color = palette.accent),
                        )
                    }
                }
            }
        }
    }
}

// ---- MAP SETTINGS PANEL (MIRRORS NoteeGraphPanel.kt) ----

@Composable
fun NoteeMapSettingsPanel(
    isOpen: Boolean,
    settings: NoteeMapSettingsUiState,
    onEditData: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = isOpen
    if (!visibility.currentState && !visibility.targetState) return

    val density = LocalDensity.current
    val isSheet = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } < SheetWindowWidth
    val gap = with(density) { 10.dp.roundToPx() }
    Popup(
        popupPositionProvider = if (isSheet) SheetPosition else BelowOrAbove(gap),
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = if (isSheet) slideInVertically(tween(220)) { it } + fadeIn(tween(220))
            else fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.85f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = if (isSheet) slideOutVertically(tween(160)) { it } + fadeOut(tween(160))
            else fadeOut(tween(75)) + scaleOut(tween(75), targetScale = 0.85f, transformOrigin = TransformOrigin(1f, 0f)),
        ) {
            val shape = if (isSheet) SheetShape else PanelShape
            Box(
                Modifier
                    .then(if (isSheet) Modifier.fillMaxWidth() else Modifier.width(SettingsPanelWidth))
                    .heightIn(max = with(density) { (LocalWindowInfo.current.containerSize.height * 0.85f).toDp() })
                    .padding(if (isSheet) 0.dp else 4.dp)
                    .shadow(BigElevation, shape)
                    .clip(shape)
                    .background(Notee.colors.screenBg)
                    .border(0.5.dp, Notee.colors.border, shape)
                    .onPreviewKeyEvent { event ->
                        val isEsc = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                        if (isEsc) onClose()
                        isEsc
                    },
            ) {
                Column(if (isSheet) Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)) else Modifier) {
                    if (isSheet) Box(
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp)
                            .size(width = 36.dp, height = 4.dp)
                            .background(Notee.colors.textHint.copy(alpha = 0.5f), CircleShape),
                    )
                    MapSettingsContent(
                        settings = settings,
                        onEditData = onEditData,
                        onDelete = onDelete?.let { delete ->
                            {
                                onClose()
                                delete()
                            }
                        },
                        isSheet = isSheet,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MapSettingsContent(
    settings: NoteeMapSettingsUiState,
    onEditData: () -> Unit,
    onDelete: (() -> Unit)? = null,
    isSheet: Boolean = false,
) {
    val swatches = NOTEE_MAP_COLORS.map { name -> noteeGraphColorOf(name)!! to stringResource(colorNameOf(name)) }
    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = if (isSheet) 18.dp else 12.dp),
    ) {
        SettingsSectionHeader(stringResource(Res.string.composition_map_settings))
        SettingsCard(
            {
                SettingsRow(label = stringResource(Res.string.composition_map_display), below = {
                    SettingsSegmented(
                        options = listOf(
                            stringResource(Res.string.composition_map_kind_3d),
                            stringResource(Res.string.composition_map_kind_2d),
                        ),
                        selectedIndex = NOTEE_MAP_KINDS.indexOf(settings.kind).coerceAtLeast(0),
                        onSelect = { idx -> settings.onKind(NOTEE_MAP_KINDS[idx]) },
                    )
                })
            },
            if (settings.kind == "3d") {
                {
                    SettingsRow(label = stringResource(Res.string.composition_map_style_3d), below = {
                        SettingsSegmented(
                            options = listOf(
                                stringResource(Res.string.composition_map_style_dots),
                                stringResource(Res.string.composition_map_style_wireframe),
                            ),
                            selectedIndex = if (settings.style == NoteeMapStyle.Wireframe) 1 else 0,
                            onSelect = { idx -> settings.onStyle(if (idx == 1) NoteeMapStyle.Wireframe else NoteeMapStyle.Dots) },
                        )
                    })
                }
            } else null,
            {
                SettingsRow(label = stringResource(Res.string.composition_graph_title), below = {
                    TitleField(settings.title, settings.onTitle)
                })
            },
            { HeightRow(settings.height, settings.onHeight, NOTEE_MAP_HEIGHTS) },
            {
                SettingsRow(
                    label = stringResource(Res.string.composition_map_unit),
                    trailing = {
                        SettingsSegmented(
                            options = listOf("km", "mi"),
                            selectedIndex = if (settings.unit == NoteeMapUnit.Mi) 1 else 0,
                            onSelect = { idx -> settings.onUnit(if (idx == 1) NoteeMapUnit.Mi else NoteeMapUnit.Km) },
                            fillsWidth = false,
                        )
                    },
                )
            },
            {
                SettingsRow(
                    label = stringResource(Res.string.composition_map_color),
                    trailing = {
                        val customHex = normalizeHexColor(settings.colorName)
                        SettingsAccentDots(
                            swatches = swatches,
                            selectedIndex = if (customHex != null) -1 else NOTEE_MAP_COLORS.indexOf(settings.colorName).coerceAtLeast(0),
                            onSelect = { idx -> settings.onColor(NOTEE_MAP_COLORS[idx]) },
                            selectedCustomHex = customHex,
                            onSelectCustomHex = { hex -> settings.onColor(toNoteeColorCode(hex) ?: hex) },
                        )
                    },
                )
            },
        )

        Spacer(Modifier.height(10.dp))

        SettingsCard(
            {
                val timelineModes = listOf(
                    NoteeMapTimelineMode.Full,
                    NoteeMapTimelineMode.Minimal,
                    NoteeMapTimelineMode.Off,
                )
                SettingsRow(label = stringResource(Res.string.composition_map_show_timeline), below = {
                    SettingsSegmented(
                        options = listOf(
                            stringResource(Res.string.composition_map_timeline_full),
                            stringResource(Res.string.composition_map_timeline_minimal),
                            stringResource(Res.string.composition_map_timeline_off),
                        ),
                        selectedIndex = timelineModes.indexOf(settings.timelineMode).coerceAtLeast(0),
                        onSelect = { idx -> settings.onTimelineMode(timelineModes[idx]) },
                    )
                })
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.composition_map_show_route),
                    checked = settings.showRoute,
                    onCheckedChange = settings.onToggleRoute,
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.composition_map_show_visited),
                    checked = settings.showVisited,
                    onCheckedChange = settings.onToggleVisited,
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.composition_map_show_graticule),
                    checked = settings.showGraticule,
                    onCheckedChange = settings.onToggleGraticule,
                )
            },
            {
                SettingsSwitchRow(
                    label = stringResource(Res.string.composition_map_show_shadow),
                    checked = settings.showShadow,
                    onCheckedChange = settings.onToggleShadow,
                )
            },
        )

        Spacer(Modifier.height(10.dp))
        MapEditDataCard(onEditData = onEditData)

        if (onDelete != null) {
            Spacer(Modifier.height(10.dp))
            MapDeleteCard(onDelete = onDelete)
        }
    }
}

@Composable
private fun MapEditDataCard(onEditData: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val hoverBg by animateColorAsState(
        targetValue = if (isHovered) Notee.colors.accent.copy(alpha = 0.06f) else Color.Transparent,
        animationSpec = tween(120),
    )
    val chevronColor = Notee.colors.accent.copy(alpha = 0.65f)
    SettingsCard(
        {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(hoverBg)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onEditData)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 12.dp, vertical = 10.5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.composition_graph_edit_data),
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.accent,
                    ),
                )
                Canvas(modifier = Modifier.size(width = 6.dp, height = 10.dp)) {
                    val path = Path().apply {
                        moveTo(1.dp.toPx(), 1.dp.toPx())
                        lineTo(5.dp.toPx(), 5.dp.toPx())
                        lineTo(1.dp.toPx(), 9.dp.toPx())
                    }
                    drawPath(
                        path = path,
                        color = chevronColor,
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        },
    )
}

@Composable
private fun MapDeleteCard(onDelete: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val hoverBg by animateColorAsState(
        targetValue = if (isHovered) Notee.colors.error.copy(alpha = 0.06f) else Color.Transparent,
        animationSpec = tween(120),
    )
    SettingsCard(
        {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(hoverBg)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onDelete)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 12.dp, vertical = 10.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.Trash,
                    contentDescription = null,
                    tint = Notee.colors.error,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(Res.string.composition_map_delete),
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.error,
                    ),
                )
            }
        },
    )
}
