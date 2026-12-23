package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTransport
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.core.notee.WorldAtlas
import com.melanoxy.noteelus.core.notee.haversineDistanceKm
import com.melanoxy.noteelus.core.notee.normalizeNoteeMapView
import com.melanoxy.noteelus.core.designsystem.theme.EditorFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val DEG = PI / 180.0

@Stable
internal class NoteeMapCameraState(initialView: NoteeMapView? = null) {
    // 3D orthographic globe camera (rotation + Z depth zoom + X/Y canvas offset)
    val yaw = Animatable(if (initialView != null) normDeg(-initialView.lon) else -20f)
    val pitch = Animatable(if (initialView != null) initialView.lat.coerceIn(-72f, 72f) else 24f)
    val zoom3d = Animatable(if (initialView != null) initialView.zoom.coerceIn(0.50f, 6.5f) else 1.04f)
    val panX = Animatable(initialView?.panX?.coerceIn(-0.85f, 0.85f) ?: 0f)
    val panY = Animatable(initialView?.panY?.coerceIn(-0.85f, 0.85f) ?: 0f)

    // 2D Mercator Blueprint camera
    val lon2d = Animatable(if (initialView != null) normDeg(initialView.lon) else 10f)
    val lat2d = Animatable(if (initialView != null) initialView.lat.coerceIn(-68f, 68f) else 36f)
    val zoom2d = Animatable(if (initialView != null) initialView.zoom.coerceIn(1.0f, 14.0f) else 1.4f)
    var isWorld2d by mutableStateOf(false)
    var lastCanvasSize by mutableStateOf(Size.Zero)
    var initialized by mutableStateOf(initialView != null)
    // Tracks the last view persisted by this widget so the fence-echo doesn't snap-jitter an active drag
    var lastWrittenView: NoteeMapView? = initialView
    private var scrollCommitJob: Job? = null

    fun currentView(is3d: Boolean): NoteeMapView = if (is3d) {
        normalizeNoteeMapView(
            NoteeMapView(
                lat = pitch.value,
                lon = normDeg(-yaw.value),
                zoom = zoom3d.value,
                panX = panX.value,
                panY = panY.value,
            ),
        )
    } else {
        normalizeNoteeMapView(
            NoteeMapView(
                lat = lat2d.value,
                lon = normDeg(lon2d.value),
                zoom = zoom2d.value,
            ),
        )
    }

    suspend fun applySavedView(view: NoteeMapView) {
        yaw.snapTo(normDeg(-view.lon))
        pitch.snapTo(view.lat.coerceIn(-72f, 72f))
        zoom3d.snapTo(view.zoom.coerceIn(0.50f, 6.5f))
        panX.snapTo(view.panX.coerceIn(-0.85f, 0.85f))
        panY.snapTo(view.panY.coerceIn(-0.85f, 0.85f))
        lon2d.snapTo(normDeg(view.lon))
        lat2d.snapTo(view.lat.coerceIn(-68f, 68f))
        zoom2d.snapTo(view.zoom.coerceIn(1.0f, 14.0f))
        isWorld2d = false
        initialized = true
    }

    suspend fun fitToStops(
        stops: List<NoteeMapStop>,
        activeIndex: Int,
        cardVisible: Boolean,
        animate: Boolean,
    ) {
        if (stops.isEmpty()) {
            if (!animate) {
                yaw.snapTo(-10f)
                pitch.snapTo(24f)
                zoom3d.snapTo(1.02f)
                lon2d.snapTo(10f)
                lat2d.snapTo(26f)
                zoom2d.snapTo(1.06f)
            }
            initialized = true
            return
        }

        val active = stops.getOrElse(activeIndex) { stops.first() }
        var sx = 0.0
        var sy = 0.0
        var sz = 0.0
        stops.forEach { s ->
            val lr = s.lat * DEG
            val lo = s.lon * DEG
            sx += cos(lr) * sin(lo)
            sy += sin(lr)
            sz += cos(lr) * cos(lo)
        }
        val len = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6)
        val cLat = (asin((sy / len).coerceIn(-1.0, 1.0)) / DEG).toFloat()
        val cLon = (atan2(sx, sz) / DEG).toFloat()

        val focusLon = if (!animate) (active.lon.toFloat() * 0.48f + cLon * 0.52f) else active.lon.toFloat()
        val focusLat = if (!animate) (active.lat.toFloat() * 0.48f + cLat * 0.52f) else active.lat.toFloat()
        val targetYaw = normDeg(-focusLon)
        val targetPitch = (focusLat * 0.85f).coerceIn(-52f, 52f)

        // 2D smart bounding-box framing with airy blueprint margin
        val minLon = stops.minOf { it.lon }.toFloat()
        val maxLon = stops.maxOf { it.lon }.toFloat()
        val minLat = stops.minOf { it.lat }.toFloat()
        val maxLat = stops.maxOf { it.lat }.toFloat()
        val spanLon = max(26f, maxLon - minLon)
        val spanMercY = max(0.42f, mercY(maxLat) - mercY(minLat))
        val w = lastCanvasSize.width.takeIf { it > 40f } ?: 680f
        val h = lastCanvasSize.height.takeIf { it > 40f } ?: 440f
        val zoomLon = 360f / (spanLon * 1.92f)
        val zoomLat = (h * 0.52f) / (spanMercY * (w / (2f * PI.toFloat())))
        val targetZ2d = min(zoomLon, zoomLat).coerceIn(1.04f, 5.4f)
        val targetLon2d = (minLon + maxLon) * 0.5f + if (cardVisible) spanLon * 0.12f else 0f
        val targetLat2d = (invMercY((mercY(minLat) + mercY(maxLat)) * 0.5f) -
            if (cardVisible) (maxLat - minLat) * 0.14f + 2.0f / targetZ2d else 0f).coerceIn(-62f, 62f)
        isWorld2d = false
        initialized = true

        if (!animate) {
            yaw.snapTo(targetYaw)
            pitch.snapTo(targetPitch)
            zoom3d.snapTo(1.04f)
            panX.snapTo(0f)
            panY.snapTo(0f)
            lon2d.snapTo(targetLon2d)
            lat2d.snapTo(targetLat2d)
            zoom2d.snapTo(targetZ2d)
        } else {
            val spec = tween<Float>(520, easing = FastOutSlowInEasing)
            val animYaw = yaw.value + shortestDegDelta(yaw.value, targetYaw)
            kotlinx.coroutines.coroutineScope {
                launch {
                    yaw.animateTo(animYaw, spec)
                    yaw.snapTo(normDeg(yaw.value))
                }
                launch { pitch.animateTo(targetPitch, spec) }
                launch { zoom3d.animateTo(1.04f, spec) }
                launch { panX.animateTo(0f, spec) }
                launch { panY.animateTo(0f, spec) }
                launch { lon2d.animateTo(targetLon2d, spec) }
                launch { lat2d.animateTo(targetLat2d, spec) }
                launch { zoom2d.animateTo(targetZ2d, spec) }
            }
        }
    }

    fun focusStop(
        scope: CoroutineScope,
        stop: NoteeMapStop,
        is3d: Boolean,
        onCommitView: (NoteeMapView?) -> Unit = {},
    ) {
        scope.launch {
            val spec = tween<Float>(520, easing = FastOutSlowInEasing)
            if (is3d) {
                val targetYaw = normDeg(-stop.lon.toFloat())
                val animYaw = yaw.value + shortestDegDelta(yaw.value, targetYaw)
                val targetPitch = (stop.lat.toFloat() * 0.85f).coerceIn(-55f, 55f)
                onCommitView(
                    normalizeNoteeMapView(
                        NoteeMapView(
                            lat = targetPitch,
                            lon = normDeg(-targetYaw),
                            zoom = zoom3d.value,
                            panX = panX.value,
                            panY = panY.value,
                        ),
                    ),
                )
                launch {
                    yaw.animateTo(animYaw, spec)
                    yaw.snapTo(normDeg(yaw.value))
                }
                launch { pitch.animateTo(targetPitch, spec) }
            } else if (zoom2d.value > 2.2f) {
                val targetLon = stop.lon.toFloat()
                val targetLat = stop.lat.toFloat().coerceIn(-62f, 62f)
                onCommitView(
                    normalizeNoteeMapView(
                        NoteeMapView(lat = targetLat, lon = targetLon, zoom = zoom2d.value),
                    ),
                )
                launch { lon2d.animateTo(targetLon, spec) }
                launch { lat2d.animateTo(targetLat, spec) }
            }
        }
    }

    fun zoomBy(
        scope: CoroutineScope,
        factor: Float,
        is3d: Boolean,
        onCommitView: (NoteeMapView?) -> Unit = {},
    ) {
        scope.launch {
            val spec = tween<Float>(240, easing = FastOutSlowInEasing)
            if (is3d) {
                val targetZoom = (zoom3d.value * factor).coerceIn(0.50f, 6.5f)
                onCommitView(
                    normalizeNoteeMapView(
                        NoteeMapView(
                            lat = pitch.value,
                            lon = normDeg(-yaw.value),
                            zoom = targetZoom,
                            panX = panX.value,
                            panY = panY.value,
                        ),
                    ),
                )
                zoom3d.animateTo(targetZoom, spec)
            } else {
                val targetZoom = (zoom2d.value * factor).coerceIn(1.0f, 14.0f)
                onCommitView(
                    normalizeNoteeMapView(
                        NoteeMapView(lat = lat2d.value, lon = normDeg(lon2d.value), zoom = targetZoom),
                    ),
                )
                zoom2d.animateTo(targetZoom, spec)
            }
        }
    }

    fun zoomInstant(
        scope: CoroutineScope,
        factor: Float,
        is3d: Boolean,
        onCommitView: (NoteeMapView?) -> Unit = {},
    ) {
        scope.launch {
            if (is3d) {
                zoom3d.snapTo((zoom3d.value * factor).coerceIn(0.50f, 6.5f))
            } else {
                zoom2d.snapTo((zoom2d.value * factor).coerceIn(1.0f, 14.0f))
            }
        }
        scrollCommitJob?.cancel()
        scrollCommitJob = scope.launch {
            delay(320)
            onCommitView(currentView(is3d))
        }
    }

    fun recenterOrWorld(
        scope: CoroutineScope,
        stops: List<NoteeMapStop>,
        activeIndex: Int,
        cardVisible: Boolean,
        is3d: Boolean,
        onCommitView: (NoteeMapView?) -> Unit = {},
    ) {
        scope.launch {
            if (!is3d && !isWorld2d && stops.isNotEmpty()) {
                val spec = tween<Float>(420, easing = FastOutSlowInEasing)
                isWorld2d = true
                onCommitView(normalizeNoteeMapView(NoteeMapView(lat = 22f, lon = 12f, zoom = 1.04f)))
                launch { lon2d.animateTo(12f, spec) }
                launch { lat2d.animateTo(22f, spec) }
                launch { zoom2d.animateTo(1.04f, spec) }
            } else {
                onCommitView(null)
                fitToStops(stops, activeIndex, cardVisible, animate = true)
            }
        }
    }

    suspend fun stopAnimations() {
        yaw.stop()
        pitch.stop()
        zoom3d.stop()
        panX.stop()
        panY.stop()
        lon2d.stop()
        lat2d.stop()
        zoom2d.stop()
    }

    suspend fun pan3dBy(dx: Float, dy: Float, width: Float, height: Float) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        panX.snapTo((panX.value + dx / w).coerceIn(-0.85f, 0.85f))
        panY.snapTo((panY.value + dy / h).coerceIn(-0.85f, 0.85f))
    }

    suspend fun rotate3dBy(dx: Float, dy: Float) {
        val sens = 0.28f / zoom3d.value
        yaw.snapTo(normDeg(yaw.value + dx * sens))
        pitch.snapTo((pitch.value + dy * sens * 0.8f).coerceIn(-72f, 72f))
    }

    suspend fun pan2dBy(dx: Float, dy: Float, width: Float) {
        val w = width.coerceAtLeast(1f)
        val scale = (w / (2f * PI.toFloat())) * zoom2d.value
        val dLon = dx / (scale * DEG.toFloat())
        lon2d.snapTo(normDeg(lon2d.value - dLon))
        val nextLat = invMercY(mercY(lat2d.value) + dy / scale).coerceIn(-68f, 68f)
        lat2d.snapTo(nextLat)
    }

    suspend fun transformBy(
        zoomChange: Float,
        pan: Offset,
        centroid: Offset,
        width: Float,
        height: Float,
        is3d: Boolean,
    ) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val safePanX = if (pan.x.isFinite()) pan.x else 0f
        val safePanY = if (pan.y.isFinite()) pan.y else 0f
        val hasCentroid = centroid != Offset.Unspecified && centroid.x.isFinite() && centroid.y.isFinite()

        if (is3d) {
            val oldZoom = zoom3d.value
            val newZoom = (oldZoom * safeZoom).coerceIn(0.50f, 6.5f)
            val effZoom = if (oldZoom > 0f) newZoom / oldZoom else 1f
            val oldCx = w * (0.5f + panX.value)
            val oldCy = h * (0.5f + panY.value)
            val newCx: Float
            val newCy: Float
            if (hasCentroid) {
                val prevCx = centroid.x - safePanX
                val prevCy = centroid.y - safePanY
                newCx = centroid.x + (oldCx - prevCx) * effZoom
                newCy = centroid.y + (oldCy - prevCy) * effZoom
            } else {
                newCx = oldCx + safePanX
                newCy = oldCy + safePanY
            }
            zoom3d.snapTo(newZoom)
            panX.snapTo((newCx / w - 0.5f).coerceIn(-0.85f, 0.85f))
            panY.snapTo((newCy / h - 0.5f).coerceIn(-0.85f, 0.85f))
        } else {
            val oldZoom = zoom2d.value
            val newZoom = (oldZoom * safeZoom).coerceIn(1.0f, 14.0f)
            val oldScale = (w / (2f * PI.toFloat())) * oldZoom
            val newScale = (w / (2f * PI.toFloat())) * newZoom
            val nextLon: Float
            val nextLat: Float
            if (hasCentroid) {
                val prevX = centroid.x - safePanX
                val prevY = centroid.y - safePanY
                val focusLon = lon2d.value + (prevX - w * 0.5f) / (oldScale * DEG.toFloat())
                val focusMercY = mercY(lat2d.value) - (prevY - h * 0.5f) / oldScale
                nextLon = normDeg(focusLon - (centroid.x - w * 0.5f) / (newScale * DEG.toFloat()))
                nextLat = invMercY(focusMercY + (centroid.y - h * 0.5f) / newScale).coerceIn(-68f, 68f)
            } else {
                val dLon = safePanX / (newScale * DEG.toFloat())
                nextLon = normDeg(lon2d.value - dLon)
                nextLat = invMercY(mercY(lat2d.value) + safePanY / newScale).coerceIn(-68f, 68f)
            }
            zoom2d.snapTo(newZoom)
            lon2d.snapTo(nextLon)
            lat2d.snapTo(nextLat)
        }
    }
}

@Composable
internal fun NoteeMapCanvas(
    atlas: WorldAtlas,
    stops: List<NoteeMapStop>,
    activeIndex: Int,
    is3d: Boolean,
    style3d: NoteeMapStyle,
    showRoute: Boolean,
    showVisited: Boolean,
    showGraticule: Boolean,
    showShadow: Boolean = true,
    cardVisible: Boolean,
    placingMode: Boolean,
    panMode3d: Boolean = false,
    interactive: Boolean,
    palette: NoteeMapPalette,
    camera: NoteeMapCameraState,
    onSelectStop: (Int) -> Unit,
    onPlaceAt: (lat: Double, lon: Double) -> Unit,
    onCommitView: (NoteeMapView?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()
    val monoFont = EditorFontFamily()

    val visitedIsos = remember(stops) { stops.mapNotNull { it.iso.uppercase().takeIf(String::isNotEmpty) }.toSet() }
    val visitedCountryIndices = remember(atlas, visitedIsos) {
        if (visitedIsos.isEmpty()) emptySet()
        else atlas.countries.indices.filterTo(HashSet()) { atlas.countries[it].iso in visitedIsos }
    }

    // Keep latest values for pointer gestures without restarting pointerInput mid-drag
    val latestStops by rememberUpdatedState(stops)
    val latestIs3d by rememberUpdatedState(is3d)
    val latestPlacing by rememberUpdatedState(placingMode)
    val latestPanMode3d by rememberUpdatedState(panMode3d)
    val latestOnSelect by rememberUpdatedState(onSelectStop)
    val latestOnPlace by rememberUpdatedState(onPlaceAt)
    val latestOnCommitView by rememberUpdatedState(onCommitView)
    var altDragActive by remember { mutableStateOf(false) }

    // Initial auto-fit once atlas / stops appear (skipped when a saved view= is present)
    LaunchedEffect(stops.size, stops.firstOrNull()?.lat, stops.lastOrNull()?.lon) {
        if (!camera.initialized) {
            camera.fitToStops(stops, activeIndex, cardVisible, animate = false)
        }
    }

    val gestureModifier = if (!interactive) {
        Modifier
    } else {
        Modifier
            .pointerHoverIcon(if (placingMode) PointerIcon.Crosshair else PointerIcon.Hand)
            // Option/Alt + Drag or Middle-button Drag translates the 3D globe in X/Y;
            // Cmd/Ctrl + Scroll (incl. macOS trackpad pinch) smoothly zooms in Z without trapping page scroll.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var middlePrev: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val first = event.changes.firstOrNull() ?: continue
                        when (event.type) {
                            PointerEventType.Press -> {
                                altDragActive = event.keyboardModifiers.isAltPressed
                                if (latestIs3d && event.buttons.isTertiaryPressed) {
                                    middlePrev = first.position
                                    first.consume()
                                }
                            }
                            PointerEventType.Move -> {
                                val prev = middlePrev
                                if (latestIs3d && prev != null && event.buttons.isTertiaryPressed) {
                                    val delta = first.position - prev
                                    middlePrev = first.position
                                    first.consume()
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    scope.launch {
                                        camera.pan3dBy(delta.x, delta.y, w, h)
                                    }
                                }
                            }
                            PointerEventType.Release -> {
                                altDragActive = false
                                if (middlePrev != null) {
                                    middlePrev = null
                                    scope.launch { latestOnCommitView(camera.currentView(latestIs3d)) }
                                }
                            }
                            PointerEventType.Scroll -> {
                                if (event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed) {
                                    val dy = first.scrollDelta.y
                                    if (dy != 0f) {
                                        first.consume()
                                        val factor = (1f - dy * 0.14f).coerceIn(0.72f, 1.38f)
                                        camera.zoomInstant(scope, factor, latestIs3d, latestOnCommitView)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val cx3d = w * (0.5f + camera.panX.value)
                    val cy3d = h * (0.5f + camera.panY.value)
                    if (latestPlacing) {
                        val coord = if (latestIs3d) {
                            val r = min(w, h) * 0.415f * camera.zoom3d.value
                            unproject3D(tap.x, tap.y, cx3d, cy3d, r, camera.yaw.value, camera.pitch.value)
                        } else {
                            unproject2D(tap.x, tap.y, w, h, camera.lon2d.value, camera.lat2d.value, camera.zoom2d.value)
                        }
                        if (coord != null) latestOnPlace(coord.first, coord.second)
                        return@detectTapGestures
                    }

                    // Pin hit-testing
                    val hitRadiusPx = 22.dp.toPx()
                    val maxD2 = hitRadiusPx * hitRadiusPx
                    var bestIdx = -1
                    var bestD2 = maxD2
                    latestStops.forEachIndexed { idx, s ->
                        val pt = if (latestIs3d) {
                            val p = project3D(s.lat.toFloat(), s.lon.toFloat(), camera.yaw.value, camera.pitch.value)
                            if (p.z <= 0.04f) return@forEachIndexed
                            val r = min(w, h) * 0.415f * camera.zoom3d.value
                            Offset(cx3d + p.x * r, cy3d - p.y * r)
                        } else {
                            project2D(s.lat.toFloat(), s.lon.toFloat(), w, h, camera.lon2d.value, camera.lat2d.value, camera.zoom2d.value)
                        }
                        val dx = pt.x - tap.x
                        val dy = pt.y - tap.y
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestD2) {
                            bestD2 = d2
                            bestIdx = idx
                        }
                    }
                    if (bestIdx >= 0) latestOnSelect(bestIdx)
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = true)
                    if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) {
                        return@awaitEachGesture
                    }
                    var singleDragging = false
                    var multiTouch = false
                    var stoppedAnimations = false
                    var didMutate = false
                    var singleAccum = Offset.Zero
                    val touchSlop = viewConfiguration.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) {
                            if (multiTouch || singleDragging) {
                                event.changes.forEach { it.consume() }
                            }
                            break
                        }

                        if (pressedChanges.size >= 2) {
                            multiTouch = true
                            singleDragging = false
                            if (!stoppedAnimations) {
                                stoppedAnimations = true
                                scope.launch { camera.stopAnimations() }
                            }
                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoomChange != 1f || pan != Offset.Zero) {
                                didMutate = true
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val is3dNow = latestIs3d
                                scope.launch {
                                    camera.transformBy(zoomChange, pan, centroid, w, h, is3dNow)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (multiTouch) {
                            // Keep consuming until all fingers lift so staggered release never jerks rotation or 2D pan
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = pressedChanges.first()
                            if (change.isConsumed) continue
                            val drag = change.positionChange()
                            if (!singleDragging) {
                                singleAccum += drag
                                if (singleAccum.getDistance() > touchSlop) {
                                    singleDragging = true
                                    if (!stoppedAnimations) {
                                        stoppedAnimations = true
                                        scope.launch { camera.stopAnimations() }
                                    }
                                }
                            }
                            if (singleDragging) {
                                change.consume()
                                if (drag != Offset.Zero) {
                                    didMutate = true
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val is3dNow = latestIs3d
                                    val doPan3d = is3dNow && (latestPanMode3d || altDragActive)
                                    scope.launch {
                                        when {
                                            doPan3d -> camera.pan3dBy(drag.x, drag.y, w, h)
                                            is3dNow -> camera.rotate3dBy(drag.x, drag.y)
                                            else -> camera.pan2dBy(drag.x, drag.y, w)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (didMutate) {
                        val is3dNow = latestIs3d
                        scope.launch {
                            latestOnCommitView(camera.currentView(is3dNow))
                        }
                    }
                }
            }
    }

    Canvas(modifier = modifier.fillMaxSize().clipToBounds().then(gestureModifier)) {
        camera.lastCanvasSize = size
        if (is3d) {
            drawGlobe3D(
                atlas = atlas,
                stops = stops,
                activeIndex = activeIndex,
                style3d = style3d,
                showRoute = showRoute,
                showVisited = showVisited,
                showGraticule = showGraticule,
                showShadow = showShadow,
                cardVisible = cardVisible,
                visitedIsos = visitedIsos,
                visitedCountryIndices = visitedCountryIndices,
                yaw = camera.yaw.value,
                pitch = camera.pitch.value,
                zoom = camera.zoom3d.value,
                panX = camera.panX.value,
                panY = camera.panY.value,
                palette = palette,
                textMeasurer = textMeasurer,
                monoFont = monoFont,
            )
        } else {
            drawBlueprint2D(
                atlas = atlas,
                stops = stops,
                activeIndex = activeIndex,
                showRoute = showRoute,
                showVisited = showVisited,
                showGraticule = showGraticule,
                showShadow = showShadow,
                cardVisible = cardVisible,
                visitedIsos = visitedIsos,
                camLon = camera.lon2d.value,
                camLat = camera.lat2d.value,
                zoom = camera.zoom2d.value,
                palette = palette,
                textMeasurer = textMeasurer,
                monoFont = monoFont,
            )
        }
    }
}

// ---- 3D GLOBE RENDERER (DOT-MATRIX DEFAULT + PURE WIREFRAME ALTERNATE) ----

private fun DrawScope.drawGlobe3D(
    atlas: WorldAtlas,
    stops: List<NoteeMapStop>,
    activeIndex: Int,
    style3d: NoteeMapStyle,
    showRoute: Boolean,
    showVisited: Boolean,
    showGraticule: Boolean,
    showShadow: Boolean = true,
    cardVisible: Boolean,
    visitedIsos: Set<String>,
    visitedCountryIndices: Set<Int>,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    panX: Float = 0f,
    panY: Float = 0f,
    palette: NoteeMapPalette,
    textMeasurer: TextMeasurer,
    monoFont: androidx.compose.ui.text.font.FontFamily,
) {
    val cx = size.width * (0.5f + panX)
    val cy = size.height * (0.5f + panY)
    val radius = min(size.width, size.height) * 0.415f * zoom
    val center = Offset(cx, cy)
    val cosPitch = cos(pitch * DEG)
    val sinPitch = sin(pitch * DEG)

    // Quiet architectural contact shadow below sphere
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                if (palette.isDark) Color.Black.copy(alpha = 0.34f) else Color(0xFF28241E).copy(alpha = 0.08f),
                Color.Transparent,
            ),
            center = Offset(cx, cy + radius * 0.96f),
            radius = radius * 0.78f,
        ),
        topLeft = Offset(cx - radius * 0.72f, cy + radius * 0.84f),
        size = Size(radius * 1.44f, radius * 0.24f),
    )

    val sphereClip = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(cx - radius, cy - radius, cx + radius, cy + radius))
    }

    clipPath(sphereClip) {
        // Tactile ceramic/paper matte sphere shading
        drawCircle(
            brush = Brush.radialGradient(
                0f to palette.sphereHighlight,
                0.70f to palette.ocean,
                1f to palette.oceanDeep,
                center = Offset(cx - radius * 0.34f, cy - radius * 0.34f),
                radius = radius * 1.15f,
            ),
            radius = radius,
            center = center,
        )

        // Ultra-fine adaptive graticule (refines automatically when zooming into a country)
        if (showGraticule) {
            val gridStroke = 0.7.dp.toPx()
            val step = when {
                zoom >= 3.2f -> 5
                zoom >= 1.7f -> 15
                else -> 30
            }
            val sampleStep = if (zoom >= 2.2f) 2 else 5
            for (lat in -60..60 step step) {
                val path = Path()
                var pen = false
                for (lon in -180..180 step sampleStep) {
                    val p = project3D(lat.toFloat(), lon.toFloat(), yaw, cosPitch, sinPitch)
                    if (p.z > 0.01f) {
                        val sx = cx + p.x * radius
                        val sy = cy - p.y * radius
                        if (!pen) { path.moveTo(sx, sy); pen = true } else path.lineTo(sx, sy)
                    } else pen = false
                }
                drawPath(path, palette.grid, style = Stroke(gridStroke))
            }
            for (lon in -180 until 180 step step) {
                val path = Path()
                var pen = false
                for (lat in -84..84 step sampleStep) {
                    val p = project3D(lat.toFloat(), lon.toFloat(), yaw, cosPitch, sinPitch)
                    if (p.z > 0.01f) {
                        val sx = cx + p.x * radius
                        val sy = cy - p.y * radius
                        if (!pen) { path.moveTo(sx, sy); pen = true } else path.lineTo(sx, sy)
                    } else pen = false
                }
                drawPath(path, palette.grid, style = Stroke(gridStroke))
            }
        }

        // Option 3 Hybrid 3D:
        // - style3d == Dots: dot-matrix globe over quiet land silhouette at world scale, smoothly
        //   crossfading into architectural cut-paper relief + fine coastlines when zooming into a country!
        // - style3d == Wireframe: architectural cut-paper relief + crisp coastlines at every zoom level.
        val reliefBlend = if (style3d == NoteeMapStyle.Wireframe) {
            1f
        } else {
            ((zoom - 1.35f) / 1.15f).coerceIn(0f, 1f)
        }
        val dotsBlend = if (style3d == NoteeMapStyle.Dots) {
            (1f - reliefBlend * 1.15f).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Subtle base landmass silhouette at world scale + full cut-paper relief shadow/fill/coast as reliefBlend rises
        if (reliefBlend > 0.02f) {
            if (showShadow) {
                val shDx = (2.8f * reliefBlend).dp.toPx()
                val shDy = (3.4f * reliefBlend).dp.toPx()
                val shadowCol = palette.paperShadow.copy(alpha = palette.paperShadow.alpha * 0.52f * reliefBlend)
                for (ring in atlas.landRings) {
                    drawProjected3DRing(ring.subdivided, cx + shDx, cy + shDy, radius, yaw, cosPitch, sinPitch, shadowCol, null, 0f)
                }
            }
            val landCol = palette.landFill.copy(alpha = reliefBlend)
            val coastCol = palette.coast.copy(alpha = palette.coast.alpha * reliefBlend)
            val coastW = (0.75.dp + 0.15.dp * reliefBlend).toPx()
            for (ring in atlas.landRings) {
                drawProjected3DRing(ring.subdivided, cx, cy, radius, yaw, cosPitch, sinPitch, landCol, coastCol, coastW)
            }
            if (showVisited && visitedIsos.isNotEmpty()) {
                val visFill = palette.accent.copy(alpha = (if (palette.isDark) 0.24f else 0.20f) * reliefBlend)
                for (country in atlas.countries) {
                    if (country.iso !in visitedIsos) continue
                    for (ring in country.rings) {
                        drawProjected3DRing(ring.subdivided, cx, cy, radius, yaw, cosPitch, sinPitch, visFill, null, 0f)
                    }
                }
            }
        } else {
            // Very soft land tint underneath world dots so continents hold cohesive presence
            for (ring in atlas.landRings) {
                drawProjected3DRing(ring.subdivided, cx, cy, radius, yaw, cosPitch, sinPitch, palette.landWash, null, 0f)
            }
        }

        if (dotsBlend > 0.02f) {
            val dotR = (radius / 148f).coerceIn(1.0.dp.toPx(), 1.8.dp.toPx())
            val visColor = palette.accent.copy(alpha = (if (palette.isDark) 0.85f else 0.78f) * dotsBlend)
            val baseColor = palette.dotBase.copy(alpha = palette.dotBase.alpha * dotsBlend)
            for (dot in atlas.dots) {
                val p = project3D(dot.lat, dot.lon, yaw, cosPitch, sinPitch)
                if (p.z <= 0.03f) continue
                val fade = (p.z * 2.3f).coerceIn(0f, 1f)
                val isVis = showVisited && dot.countryIndex in visitedCountryIndices
                val alpha = 0.35f + 0.65f * fade
                val col = if (isVis) visColor.copy(alpha = visColor.alpha * alpha) else baseColor.copy(alpha = baseColor.alpha * alpha)
                val r = dotR * (if (isVis) 1.16f else 1.0f) * (0.72f + 0.30f * fade)
                drawCircle(color = col, radius = r, center = Offset(cx + p.x * radius, cy - p.y * radius))
            }
        }

        // Subtle limb depth vignette
        drawCircle(
            brush = Brush.radialGradient(
                0.68f to Color.Transparent,
                1f to if (palette.isDark) Color.Black.copy(alpha = 0.26f) else Color(0xFF322D26).copy(alpha = 0.065f),
                center = Offset(cx - radius * 0.22f, cy - radius * 0.22f),
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }

    // Crisp outer rim hairline
    drawCircle(
        color = if (palette.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF313131).copy(alpha = 0.16f),
        radius = radius,
        center = center,
        style = Stroke(0.9.dp.toPx()),
    )

    // 3D Routes (drawn outside clip so graceful lifted flight arcs can rise slightly past the limb)
    if (showRoute && stops.size > 1) {
        val dashFlight = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
        val dashBoat = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 4.dp.toPx()), 0f)
        for (i in 0 until stops.lastIndex) {
            val a = stops[i]
            val b = stops[i + 1]
            val distKm = haversineDistanceKm(a.lat, a.lon, b.lat, b.lon)
            val isFlight = a.transport == NoteeMapTransport.Flight || (a.transport == NoteeMapTransport.Auto && distKm > 1200.0)
            val isBoat = a.transport == NoteeMapTransport.Boat
            val isCompleted = i < activeIndex
            val lift = if (isFlight) (0.045f + (distKm / 55000.0).toFloat()).coerceAtMost(0.16f) else 0.006f
            val arc = slerpArcPoints(a.lat, a.lon, b.lat, b.lon, samples = 48, liftMax = lift)

            if (isFlight) {
                clipPath(sphereClip) {
                    val shadowPath = Path()
                    var pen = false
                    for (pt in arc) {
                        val p = project3D(pt.lat, pt.lon, yaw, cosPitch, sinPitch)
                        if (p.z > 0.01f) {
                            val sx = cx + p.x * radius
                            val sy = cy - p.y * radius
                            if (!pen) { shadowPath.moveTo(sx, sy); pen = true } else shadowPath.lineTo(sx, sy)
                        } else pen = false
                    }
                    drawPath(
                        path = shadowPath,
                        color = if (palette.isDark) Color.Black.copy(alpha = 0.30f) else Color(0xFF313131).copy(alpha = 0.09f),
                        style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            val routePath = Path()
            var pen = false
            for (pt in arc) {
                val p = project3D(pt.lat, pt.lon, yaw, cosPitch, sinPitch)
                val minZ = if (pt.alt > 0.01f) -sqrt(2f * pt.alt) * 0.45f else 0.01f
                if (p.z > minZ) {
                    val rLift = radius * (1f + pt.alt)
                    val sx = cx + p.x * rLift
                    val sy = cy - p.y * rLift
                    if (!pen) { routePath.moveTo(sx, sy); pen = true } else routePath.lineTo(sx, sy)
                } else pen = false
            }
            drawPath(
                path = routePath,
                color = if (isCompleted) palette.accent else palette.textMuted.copy(alpha = 0.58f),
                style = Stroke(
                    width = (if (isCompleted) 1.85.dp else 1.3.dp).toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = when {
                        isFlight -> dashFlight
                        isBoat -> dashBoat
                        else -> null
                    },
                ),
            )
        }
    }

    // 3D Pins + non-overlapping editorial leader labels
    val visiblePins = ArrayList<ProjectedPin>(stops.size)
    stops.forEachIndexed { idx, s ->
        val p = project3D(s.lat.toFloat(), s.lon.toFloat(), yaw, cosPitch, sinPitch)
        if (p.z <= 0.04f) return@forEachIndexed
        val pt = Offset(cx + p.x * radius, cy - p.y * radius)
        drawGeoPin(pt, idx, activeIndex, palette, alpha = (p.z * 3.0f).coerceIn(0f, 1f))
        if (p.z > 0.08f) visiblePins += ProjectedPin(idx, s.name, pt)
    }
    drawEditorialStopLabels(visiblePins, activeIndex, cardVisible, palette, textMeasurer, monoFont)
}

private fun DrawScope.drawProjected3DRing(
    ring: FloatArray,
    cx: Float,
    cy: Float,
    radius: Float,
    yaw: Float,
    cosPitch: Double,
    sinPitch: Double,
    fill: Color?,
    stroke: Color?,
    strokeWidth: Float,
) {
    val n = ring.size / 2
    if (n < 3) return
    var anyFront = false
    val xs = FloatArray(n)
    val ys = FloatArray(n)
    for (i in 0 until n) {
        val p = project3D(ring[i * 2 + 1], ring[i * 2], yaw, cosPitch, sinPitch)
        if (p.z > 0.001f) anyFront = true
        var px = p.x
        var py = p.y
        if (p.z < 0f) {
            val h = hypot(px, py).coerceAtLeast(1e-5f)
            px = (px / h) * 1.004f
            py = (py / h) * 1.004f
        }
        xs[i] = cx + px * radius
        ys[i] = cy - py * radius
    }
    if (!anyFront) return
    val path = Path()
    path.moveTo(xs[0], ys[0])
    for (i in 1 until n) path.lineTo(xs[i], ys[i])
    path.close()
    if (fill != null) drawPath(path, fill)
    if (stroke != null) drawPath(path, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
}

// ---- 2D PURE MINIMALIST BLUEPRINT RENDERER ----

private fun DrawScope.drawBlueprint2D(
    atlas: WorldAtlas,
    stops: List<NoteeMapStop>,
    activeIndex: Int,
    showRoute: Boolean,
    showVisited: Boolean,
    showGraticule: Boolean,
    showShadow: Boolean = true,
    cardVisible: Boolean,
    visitedIsos: Set<String>,
    camLon: Float,
    camLat: Float,
    zoom: Float,
    palette: NoteeMapPalette,
    textMeasurer: TextMeasurer,
    monoFont: androidx.compose.ui.text.font.FontFamily,
) {
    val w = size.width
    val h = size.height
    val scale = (w / (2f * PI.toFloat())) * zoom
    val worldW = 2f * PI.toFloat() * scale
    val camMercY = mercY(camLat)
    val offsets = floatArrayOf(-worldW, 0f, worldW)

    // 1. Blueprint Drafting Grid + '+' intersection ticks + subtle degree labels
    if (showGraticule) {
        val step = when {
            zoom >= 4.2f -> 10
            zoom >= 2.0f -> 15
            else -> 30
        }
        val latYs = ArrayList<Pair<Int, Float>>()
        for (lat in -60..75 step step) {
            val py = h * 0.5f - (mercY(lat.toFloat()) - camMercY) * scale
            if (py > 10f && py < h - 10f) latYs += lat to py
        }
        val lonXs = ArrayList<Float>()
        for (lon in -180..180 step step) {
            for (ox in offsets) {
                val px = w * 0.5f + (lon - camLon) * DEG.toFloat() * scale + ox
                if (px > 10f && px < w - 10f) lonXs += px
            }
        }
        val gridW = 0.65.dp.toPx()
        for ((_, py) in latYs) drawLine(palette.grid, Offset(0f, py), Offset(w, py), gridW)
        for (px in lonXs) drawLine(palette.grid, Offset(px, 0f), Offset(px, h), gridW)

        val tickArm = 2.5.dp.toPx()
        val tickW = 0.75.dp.toPx()
        for ((_, py) in latYs) {
            for (px in lonXs) {
                drawLine(palette.gridTick, Offset(px - tickArm, py), Offset(px + tickArm, py), tickW)
                drawLine(palette.gridTick, Offset(px, py - tickArm), Offset(px, py + tickArm), tickW)
            }
        }

        val coordStyle = TextStyle(
            fontFamily = monoFont,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textHint.copy(alpha = 0.68f),
        )
        val marginX = 10.dp.toPx()
        val safeTop = 52.dp.toPx()
        val safeBottom = h - 108.dp.toPx()
        for ((lat, py) in latYs) {
            if (py < safeTop || py > safeBottom) continue
            val lbl = if (lat == 0) "0°" else "${abs(lat)}°${if (lat > 0) "N" else "S"}"
            val measured = textMeasurer.measure(lbl, coordStyle)
            drawText(measured, topLeft = Offset(marginX, py - measured.size.height - 2.dp.toPx()))
        }
    }

    // 2. Build visible outer Natural Earth 50m landmass paths once
    val landPaths = ArrayList<Path>(atlas.landRings.size)
    for (ring in atlas.landRings) {
        for (ox in offsets) {
            val xMin = w * 0.5f + (ring.minLon - camLon) * DEG.toFloat() * scale + ox
            val xMax = w * 0.5f + (ring.maxLon - camLon) * DEG.toFloat() * scale + ox
            if (xMax < -36f || xMin > w + 36f) continue
            landPaths += buildSmooth2DPath(ring.raw, w, h, camLon, camMercY, scale, ox)
        }
    }

    // 2a. Optional architectural cut-paper drop-shadow under all landmasses BEFORE land fill
    // (drawn first so shadows cast cleanly into the ocean and never bleed across landmasses)
    if (showShadow && landPaths.isNotEmpty()) {
        val lift = 0.90f + (zoom - 1f).coerceIn(0f, 5f) * 0.14f
        val outerShadow = palette.paperShadow.copy(alpha = palette.paperShadow.alpha * 0.45f)
        val innerShadow = palette.paperShadow.copy(alpha = palette.paperShadow.alpha * 0.92f)
        translate(left = (4.2f * lift).dp.toPx(), top = (5.0f * lift).dp.toPx()) {
            for (path in landPaths) drawPath(path, outerShadow)
        }
        translate(left = (2.0f * lift).dp.toPx(), top = (2.4f * lift).dp.toPx()) {
            for (path in landPaths) drawPath(path, innerShadow)
        }
    }

    // 2b. Clean landmass fill (opaque cardstock when shadow is active; airy wash when flat)
    val landFillCol = if (showShadow) palette.landFill else palette.landWash
    for (path in landPaths) drawPath(path, landFillCol)

    // 3. Subtle visited-country wash ON TOP of land fill (zero cluttered internal borders for non-visited countries)
    if (showVisited && visitedIsos.isNotEmpty()) {
        val visFill = palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
        for (country in atlas.countries) {
            if (country.iso !in visitedIsos) continue
            for (ring in country.rings) {
                for (ox in offsets) {
                    val xMin = w * 0.5f + (ring.minLon - camLon) * DEG.toFloat() * scale + ox
                    val xMax = w * 0.5f + (ring.maxLon - camLon) * DEG.toFloat() * scale + ox
                    if (xMax < -20f || xMin > w + 20f) continue
                    val path = buildSmooth2DPath(ring.raw, w, h, camLon, camMercY, scale, ox)
                    drawPath(path, visFill)
                }
            }
        }
    }

    // 4. Smooth high-res Natural Earth 50m outer coastlines ONLY
    val coastStroke = Stroke(width = 0.9.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
    for (path in landPaths) drawPath(path, palette.coast, style = coastStroke)

    // 4. Flowing smooth curved routes (ZERO angular polyline kinks)
    if (showRoute && stops.size > 1) {
        val dashFlight = PathEffect.dashPathEffect(floatArrayOf(4.5.dp.toPx(), 4.dp.toPx()), 0f)
        val dashBoat = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
        val projected = stops.map { project2D(it.lat.toFloat(), it.lon.toFloat(), w, h, camLon, camLat, zoom) }
        for (i in 0 until stops.lastIndex) {
            val a = stops[i]
            val b = stops[i + 1]
            val pa = projected[i]
            val pb = projected[i + 1]
            val distKm = haversineDistanceKm(a.lat, a.lon, b.lat, b.lon)
            val isFlight = a.transport == NoteeMapTransport.Flight || (a.transport == NoteeMapTransport.Auto && distKm > 1200.0)
            val isBoat = a.transport == NoteeMapTransport.Boat
            val isCompleted = i < activeIndex

            val dx = pb.x - pa.x
            val dy = pb.y - pa.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val mx = (pa.x + pb.x) * 0.5f
            val my = (pa.y + pb.y) * 0.5f
            val nx = -dy / len
            val ny = dx / len
            val arch = when {
                isFlight -> -min(76.dp.toPx(), len * 0.22f)
                isBoat -> min(28.dp.toPx(), len * 0.16f)
                else -> -min(18.dp.toPx(), len * 0.12f)
            }
            val ctrlX = if (isFlight) mx + nx * arch * 0.2f else mx + nx * arch
            val ctrlY = if (isFlight) my + arch else my + ny * arch

            val path = Path().apply {
                moveTo(pa.x, pa.y)
                quadraticTo(ctrlX, ctrlY, pb.x, pb.y)
            }
            drawPath(
                path = path,
                color = if (isCompleted) palette.accent else palette.textMuted.copy(alpha = 0.56f),
                style = Stroke(
                    width = (if (isCompleted) 1.9.dp else 1.3.dp).toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = when {
                        isFlight -> dashFlight
                        isBoat -> dashBoat
                        else -> null
                    },
                ),
            )
        }
    }

    // 5. Minimal geometric pins + non-overlapping editorial leader labels
    val visiblePins = ArrayList<ProjectedPin>(stops.size)
    stops.forEachIndexed { idx, s ->
        val pt = project2D(s.lat.toFloat(), s.lon.toFloat(), w, h, camLon, camLat, zoom)
        drawGeoPin(pt, idx, activeIndex, palette, alpha = 1f)
        if (pt.x in 8f..(w - 8f) && pt.y in 8f..(h - 8f)) {
            visiblePins += ProjectedPin(idx, s.name, pt)
        }
    }
    drawEditorialStopLabels(visiblePins, activeIndex, cardVisible, palette, textMeasurer, monoFont)
}

private fun buildSmooth2DPath(
    pts: FloatArray,
    w: Float,
    h: Float,
    camLon: Float,
    camMercY: Float,
    scale: Float,
    ox: Float,
): Path {
    val n = pts.size / 2
    val path = Path()
    if (n < 3) return path
    fun sx(i: Int) = w * 0.5f + (pts[i * 2] - camLon) * DEG.toFloat() * scale + ox
    fun sy(i: Int) = h * 0.5f - (mercY(pts[i * 2 + 1]) - camMercY) * scale

    val xLast = sx(n - 1)
    val yLast = sy(n - 1)
    val xFirst = sx(0)
    val yFirst = sy(0)
    path.moveTo((xLast + xFirst) * 0.5f, (yLast + yFirst) * 0.5f)
    // Each vertex is projected once: the next one of a segment is the current one of the following
    var cx = xFirst
    var cy = yFirst
    for (i in 0 until n) {
        val next = i + 1
        val nx = if (next == n) xFirst else sx(next)
        val ny = if (next == n) yFirst else sy(next)
        path.quadraticTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
        cx = nx
        cy = ny
    }
    path.close()
    return path
}

private fun DrawScope.drawGeoPin(
    pt: Offset,
    idx: Int,
    activeIndex: Int,
    palette: NoteeMapPalette,
    alpha: Float,
) {
    val isActive = idx == activeIndex
    val isPast = idx <= activeIndex
    when {
        isActive -> {
            drawCircle(palette.accent.copy(alpha = 0.14f * alpha), radius = 10.dp.toPx(), center = pt)
            drawCircle(palette.accent.copy(alpha = 0.54f * alpha), radius = 10.dp.toPx(), center = pt, style = Stroke(0.95.dp.toPx()))
            drawCircle(palette.accent.copy(alpha = alpha), radius = 4.4.dp.toPx(), center = pt)
            drawCircle(palette.pageBg.copy(alpha = alpha), radius = 4.4.dp.toPx(), center = pt, style = Stroke(1.5.dp.toPx()))
        }
        isPast -> {
            drawCircle(palette.accent.copy(alpha = alpha), radius = 3.5.dp.toPx(), center = pt)
            drawCircle(palette.pageBg.copy(alpha = alpha), radius = 3.5.dp.toPx(), center = pt, style = Stroke(1.3.dp.toPx()))
        }
        else -> {
            drawCircle(palette.pageBg.copy(alpha = alpha), radius = 3.3.dp.toPx(), center = pt)
            drawCircle(palette.textMuted.copy(alpha = alpha), radius = 3.3.dp.toPx(), center = pt, style = Stroke(1.4.dp.toPx()))
        }
    }
}

private data class ProjectedPin(
    val index: Int,
    val name: String,
    val pt: Offset,
)

// Editorial hairline leader callouts: active stop first, then start/end, then intermediate stops
// placed along clean angled leader stems with automatic rectangle collision avoidance so city labels
// never overlap on country zoom or compact maps.
private fun DrawScope.drawEditorialStopLabels(
    pins: List<ProjectedPin>,
    activeIndex: Int,
    cardVisible: Boolean,
    palette: NoteeMapPalette,
    textMeasurer: TextMeasurer,
    monoFont: androidx.compose.ui.text.font.FontFamily,
) {
    if (pins.isEmpty()) return
    val margin = 10.dp.toPx()
    val cardLeft = size.width - 306.dp.toPx()
    val cardTop = size.height - 208.dp.toPx()

    // Order by visual priority: active stop -> first -> last -> remaining stops
    val ordered = pins.sortedBy { pin ->
        when (pin.index) {
            activeIndex -> 0
            0 -> 1
            pins.maxOf { it.index } -> 2
            else -> 3 + pin.index
        }
    }

    // Reserve pin dot footprints so labels never cover another stop marker
    val occupied = ArrayList<androidx.compose.ui.geometry.Rect>(pins.size * 2)
    val pinPad = 9.dp.toPx()
    for (pin in pins) {
        occupied += androidx.compose.ui.geometry.Rect(
            pin.pt.x - pinPad,
            pin.pt.y - pinPad,
            pin.pt.x + pinPad,
            pin.pt.y + pinPad,
        )
    }

    val candidates = listOf(
        Triple(16f, -18f, 12f),  // top-right
        Triple(-16f, -18f, -12f), // top-left
        Triple(16f, 18f, 12f),   // bottom-right
        Triple(-16f, 18f, -12f), // bottom-left
        Triple(24f, -30f, 14f),  // higher right
        Triple(-24f, -30f, -14f), // higher left
        Triple(24f, 30f, 14f),   // lower right
        Triple(-24f, 30f, -14f), // lower left
    )

    val labelGap = 4.dp.toPx()
    val strokeW = 0.85.dp.toPx()
    val padBox = 3.dp.toPx()

    for (pin in ordered) {
        val isActive = pin.index == activeIndex
        val label = pin.name.uppercase()
        val style = TextStyle(
            fontFamily = monoFont,
            fontSize = if (isActive) 9.5.sp else 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.55.sp,
            color = if (isActive) palette.accent else palette.text.copy(alpha = 0.88f),
            shadow = Shadow(
                color = palette.ocean.copy(alpha = 0.90f),
                offset = Offset.Zero,
                blurRadius = 6f,
            ),
        )
        val measured = textMeasurer.measure(label, style)
        val tw = measured.size.width.toFloat()
        val th = measured.size.height.toFloat()

        var chosen: Pair<Offset, Pair<Offset, Offset>>? = null // textTopLeft to (elbow, tailEnd)
        var chosenRect: androidx.compose.ui.geometry.Rect? = null

        for ((dxDp, dyDp, tailDp) in candidates) {
            val elbow = Offset(pin.pt.x + dxDp.dp.toPx(), pin.pt.y + dyDp.dp.toPx())
            val tailEnd = Offset(elbow.x + tailDp.dp.toPx(), elbow.y)
            val textX = if (tailDp >= 0f) tailEnd.x + labelGap else tailEnd.x - labelGap - tw
            val textY = tailEnd.y - th * 0.5f
            val rect = androidx.compose.ui.geometry.Rect(
                textX - padBox,
                textY - padBox,
                textX + tw + padBox,
                textY + th + padBox,
            )
            if (rect.left < margin || rect.right > size.width - margin || rect.top < margin || rect.bottom > size.height - margin) continue
            if (cardVisible && rect.right > cardLeft && rect.bottom > cardTop) continue
            val collides = occupied.any { it.overlaps(rect) }
            if (!collides) {
                chosen = Offset(textX, textY) to (elbow to tailEnd)
                chosenRect = rect
                break
            }
        }

        if (chosen != null && chosenRect != null) {
            val (textPos, stem) = chosen
            val (elbow, tailEnd) = stem
            val stemColor = if (isActive) palette.accent.copy(alpha = 0.72f) else palette.textMuted.copy(alpha = 0.42f)
            drawLine(stemColor, pin.pt, elbow, strokeW)
            drawLine(stemColor, elbow, tailEnd, strokeW)
            drawText(measured, topLeft = textPos)
            occupied += chosenRect
        }
    }
}

// ---- MATH HELPERS ----

private data class Vec3(val x: Float, val y: Float, val z: Float)
private data class ArcPoint(val lat: Float, val lon: Float, val alt: Float)

private fun project3D(lat: Float, lon: Float, yaw: Float, pitch: Float): Vec3 {
    val pr = pitch * DEG
    return project3D(lat, lon, yaw, cos(pr), sin(pr))
}

/** [cosPitch] and [sinPitch] are the same for every point of a frame: the caller computes them once. */
private fun project3D(lat: Float, lon: Float, yaw: Float, cosPitch: Double, sinPitch: Double): Vec3 {
    val lr = lat * DEG
    val lo = (lon + yaw) * DEG
    val cosL = cos(lr)
    val x = cosL * sin(lo)
    val y0 = sin(lr)
    val z0 = cosL * cos(lo)
    return Vec3(
        x = x.toFloat(),
        y = (y0 * cosPitch - z0 * sinPitch).toFloat(),
        z = (y0 * sinPitch + z0 * cosPitch).toFloat(),
    )
}

private fun unproject3D(px: Float, py: Float, cx: Float, cy: Float, r: Float, yaw: Float, pitch: Float): Pair<Double, Double>? {
    if (r <= 1f) return null
    val x = ((px - cx) / r).toDouble()
    val y = (-(py - cy) / r).toDouble()
    val r2 = x * x + y * y
    if (r2 > 1.0) return null
    val z = sqrt(1.0 - r2)
    val pr = pitch * DEG
    val y0 = y * cos(pr) + z * sin(pr)
    val z0 = -y * sin(pr) + z * cos(pr)
    val lat = asin(y0.coerceIn(-1.0, 1.0)) / DEG
    val lon = normDeg((atan2(x, z0) / DEG).toFloat() - yaw).toDouble()
    return lat to lon
}

private fun mercY(lat: Float): Float {
    val rad = lat.coerceIn(-84.5f, 84.5f) * DEG
    return ln(tan(PI / 4.0 + rad / 2.0)).toFloat()
}

private fun invMercY(my: Float): Float =
    ((2.0 * atan(exp(my.toDouble())) - PI / 2.0) / DEG).toFloat()

private fun project2D(lat: Float, lon: Float, w: Float, h: Float, camLon: Float, camLat: Float, zoom: Float): Offset {
    val scale = (w / (2f * PI.toFloat())) * zoom
    var dLon = lon - camLon
    if (dLon > 180f) dLon -= 360f
    if (dLon < -180f) dLon += 360f
    return Offset(
        x = w * 0.5f + dLon * DEG.toFloat() * scale,
        y = h * 0.5f - (mercY(lat) - mercY(camLat)) * scale,
    )
}

private fun unproject2D(px: Float, py: Float, w: Float, h: Float, camLon: Float, camLat: Float, zoom: Float): Pair<Double, Double> {
    val scale = (w / (2f * PI.toFloat())) * zoom
    val lon = normDeg(camLon + (px - w * 0.5f) / (scale * DEG.toFloat())).toDouble()
    val lat = invMercY(mercY(camLat) - (py - h * 0.5f) / scale).coerceIn(-76f, 76f).toDouble()
    return lat to lon
}

private fun slerpArcPoints(lat1: Double, lon1: Double, lat2: Double, lon2: Double, samples: Int, liftMax: Float): List<ArcPoint> {
    val vaX = cos(lat1 * DEG) * sin(lon1 * DEG)
    val vaY = sin(lat1 * DEG)
    val vaZ = cos(lat1 * DEG) * cos(lon1 * DEG)
    val vbX = cos(lat2 * DEG) * sin(lon2 * DEG)
    val vbY = sin(lat2 * DEG)
    val vbZ = cos(lat2 * DEG) * cos(lon2 * DEG)
    val dot = (vaX * vbX + vaY * vbY + vaZ * vbZ).coerceIn(-1.0, 1.0)
    val omega = acos(dot)
    val sinO = sin(omega)
    return List(samples + 1) { i ->
        val t = i.toDouble() / samples
        var x: Double
        var y: Double
        var z: Double
        if (sinO < 0.0005) {
            x = vaX + (vbX - vaX) * t
            y = vaY + (vbY - vaY) * t
            z = vaZ + (vbZ - vaZ) * t
        } else {
            val s0 = sin((1.0 - t) * omega) / sinO
            val s1 = sin(t * omega) / sinO
            x = vaX * s0 + vbX * s1
            y = vaY * s0 + vbY * s1
            z = vaZ * s0 + vbZ * s1
        }
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6)
        x /= len; y /= len; z /= len
        ArcPoint(
            lat = (asin(y.coerceIn(-1.0, 1.0)) / DEG).toFloat(),
            lon = (atan2(x, z) / DEG).toFloat(),
            alt = (liftMax * sin(t * PI)).toFloat(),
        )
    }
}

internal fun normDeg(d: Float): Float {
    var v = ((d + 180f) % 360f + 360f) % 360f - 180f
    if (v <= -180f) v += 360f
    return v
}

private fun shortestDegDelta(from: Float, to: Float): Float = normDeg(to - normDeg(from))
