package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// What a phone shows under its navigation bar: the strip the screens leave free, since the app pads
// its content clear of the system bars. It goes on with what the screen shows at its bottom edge, so
// that the bottom bar runs to the bottom of the screen and the handle floats on it, instead of a
// light band hanging under a dark bar. Only the Android activity provides one, with the navigation
// bar's insets; elsewhere the local is null, the claims below do nothing and nothing is drawn
val LocalNavigationBarBackdrop = compositionLocalOf<NavigationBarBackdrop?> { null }

// One screen's hold on the strip while it is composed: its colour, fading as it changes
@Stable
class NavigationBarClaim internal constructor(val layer: Int, color: Color) {
    // What is drawn now, on its way to goingTo
    var color by mutableStateOf(color)
    // The colour the system's icons are drawn over, which they follow: where the claim ends, unless
    // what is laid over the strip has a colour of its own (the drawer's panel, over the bar's strip)
    var goingTo by mutableStateOf(color)
}

// insets: the navigation bar's. tappable and ime, for how far the bottom bar may slide into the
// strip: the part of the strip the user presses (buttons) and the keyboard. Without them: no buttons,
// no keyboard
@Stable
class NavigationBarBackdrop(
    private val insets: WindowInsets,
    private val tappable: WindowInsets = WindowInsets(0, 0, 0, 0),
    private val ime: WindowInsets = WindowInsets(0, 0, 0, 0),
    private val statusBars: WindowInsets = WindowInsets(0, 0, 0, 0),
    private val allowBarSlide: Boolean = true,
) {

    private val claims = mutableStateListOf<NavigationBarClaim>()
    private val statusClaims = mutableStateListOf<NavigationBarClaim>()

    // What is laid over the others wins; on the same layer, the last
    private val top: NavigationBarClaim?
        get() = claims.withIndex().maxWithOrNull(compareBy({ it.value.layer }, { it.index }))?.value

    private val topStatus: NavigationBarClaim?
        get() = statusClaims.withIndex().maxWithOrNull(compareBy({ it.value.layer }, { it.index }))?.value

    // Whether a screen laid over the bottom bar (Réglages) holds the strip: the bar is hidden under it
    val isCovered: Boolean
        get() = claims.any { it.layer > 0 }

    internal fun add(claim: NavigationBarClaim) { claims.add(claim) }
    internal fun remove(claim: NavigationBarClaim) { claims.remove(claim) }
    internal fun addStatus(claim: NavigationBarClaim) { statusClaims.add(claim) }
    internal fun removeStatus(claim: NavigationBarClaim) { statusClaims.remove(claim) }

    // Read while drawing: a change of the claims or of the insets draws again, nothing composes
    fun drawStrip(scope: DrawScope) = with(scope) {
        topStatus?.color?.let { statusColor ->
            val topHeight = statusBars.getTop(this).toFloat()
            if (topHeight > 0f) drawRect(statusColor, topLeft = Offset.Zero, size = Size(size.width, topHeight))
        }
        val color = top?.color ?: return@with
        val height = insets.getBottom(this).toFloat()
        if (height > 0f) drawRect(color, topLeft = Offset(0f, size.height - height), size = Size(size.width, height))
    }

    // The part of the strip the keyboard does not cover, in pixels: what the drawer and its scrim reach
    // down over, to the screen's bottom edge, as the bottom bar does. Nothing while Réglages holds the
    // strip: it covers the screens only above the strip, and the drawer closing behind it, like the
    // bar, would show under it
    internal fun reach(density: Density): Int =
        if (isCovered) 0 else (insets.getBottom(density) - ime.getBottom(density)).coerceAtLeast(0)

    // The status bar's height, in pixels: what a tablet's panel laid over the window reaches up over,
    // to the screen's top edge. Nothing while Réglages holds the screen, as for the strip below: the
    // panel closing behind it would show over the status bar
    internal fun statusTop(density: Density): Int = if (isCovered) 0 else statusBars.getTop(density)

    // How far the bottom bar may slide down into the strip now, in pixels (see barSlide)
    internal fun slide(density: Density): Int = if (!allowBarSlide) 0 else with(density) {
        barSlide(
            navigationBottom = insets.getBottom(density).toDp(),
            tappableBottom = tappable.getBottom(density).toDp(),
            imeBottom = ime.getBottom(density).toDp(),
        ).roundToPx()
    }

    // Whether the system's icons must be light, over the strip as it will be. Where nothing claims
    // it, or where the navigation bar is not at the bottom (a phone on its side with three buttons),
    // it is the app's background: dark as the theme is
    fun isDark(density: Density, themeIsDark: Boolean): Boolean {
        if (insets.getBottom(density) == 0) return themeIsDark
        val color = top?.goingTo ?: return themeIsDark
        return color.luminance() < 0.5f
    }
}

fun Modifier.behindTheNavigationBar(backdrop: NavigationBarBackdrop?): Modifier =
    if (backdrop == null) this else drawBehind { backdrop.drawStrip(this) }

private const val FadeMillis = 180

// Claims the strip for as long as it is composed. A screen's own is layer 0; what is laid over the
// screens (Réglages, a sheet) takes a higher one, so that the screens below, composed again under
// it, never take the strip back. iconsOver: the colour the system's icons are drawn over when it is
// not the claim's own: the drawer's panel, which reaches down over the strip (reachingTheBottomEdge)
@Composable
fun BehindTheNavigationBar(color: Color, layer: Int = 0, iconsOver: Color = color) {
    val backdrop = LocalNavigationBarBackdrop.current ?: return
    val claim = remember(backdrop) { NavigationBarClaim(layer, color) }
    // Read here, in composition, so that each frame of the fade composes this again and hands the claim its colour
    val shown = animateColorAsState(color, tween(FadeMillis), label = "navigationBarBackdrop").value
    SideEffect {
        claim.color = shown
        claim.goingTo = iconsOver
    }
    DisposableEffect(backdrop, claim) {
        backdrop.add(claim)
        onDispose { backdrop.remove(claim) }
    }
}

@Composable
fun BehindTheStatusBar(color: Color, layer: Int = 0) {
    val backdrop = LocalNavigationBarBackdrop.current ?: return
    val claim = remember(backdrop) { NavigationBarClaim(layer, color) }
    val shown = animateColorAsState(color, tween(FadeMillis), label = "statusBarBackdrop").value
    SideEffect {
        claim.color = shown
        claim.goingTo = color
    }
    DisposableEffect(backdrop, claim) {
        backdrop.addStatus(claim)
        onDispose { backdrop.removeStatus(claim) }
    }
}

// How high the system's handle stands above the screen's bottom edge, its top edge: 4 dp thick, its
// top 13.7 dp up on a Pixel (measured on the owner's own screenshot) and 14 dp on the emulator. The
// handle is anchored to the edge, not to the strip. Where the strip is taller than 24 dp it is
// taken to be in its middle at the lowest, so that it never lies under the bar: that rule was only
// seen at 24 dp
internal val HandleTop = 14.dp

internal fun handleTop(navigationBottom: Dp): Dp = maxOf(HandleTop, navigationBottom / 2 + 2.dp)

// How far the bottom bar may slide down into the strip under the navigation bar, so that the handle
// floats in the bar's own bottom margin instead of in a strip of its own: the bar's bottom edge
// comes to the handle's top, the pill keeping as much room under it (the bar's padding, DefaultPadding)
// as there is above it. Only where the strip is a gesture bar: three buttons are drawn in it and
// pressed (the system says so, tappableElement has no bottom inset with gestures and has one with
// buttons; the strip's height tells nothing, a gesture bar and a button bar can be as tall). While
// the keyboard rises the bar rides on it as soon as it is higher than the handle's top, so that
// nothing jumps as it opens and closes
internal fun barSlide(navigationBottom: Dp, tappableBottom: Dp, imeBottom: Dp): Dp {
    if (tappableBottom > 0.dp || navigationBottom <= 0.dp) return 0.dp
    val rest = maxOf(navigationBottom, imeBottom) - maxOf(imeBottom, handleTop(navigationBottom))
    return rest.coerceAtLeast(0.dp)
}

// Lays what it is put on out taller than the room it is given by what extra says, in pixels (shorter
// when it is negative) and takes the room it was given: what it adds hangs over what lies below it,
// what it takes away is left free
private fun Modifier.hangingBy(extra: Density.() -> Int): Modifier = layout { measurable, constraints ->
    val by = if (constraints.hasBoundedHeight) extra() else 0
    val placeable = measurable.measure(
        constraints.copy(
            minHeight = (constraints.minHeight + by).coerceAtLeast(0),
            maxHeight = if (constraints.hasBoundedHeight) (constraints.maxHeight + by).coerceAtLeast(0) else constraints.maxHeight,
        )
    )
    layout(placeable.width, (placeable.height - by).coerceAtLeast(0)) { placeable.place(0, 0) }
}

// For what holds the screens and the drawer, its scrim and its panel included: it reaches down over
// the strip, to the screen's bottom edge where no keyboard covers it, so that the drawer and its
// scrim cover the strip as they cover the bar above it, in their own colours. Nothing without a
// backdrop (the Mac, iOS)
fun Modifier.reachingTheBottomEdge(backdrop: NavigationBarBackdrop?): Modifier =
    if (backdrop == null) this else hangingBy { backdrop.reach(this) }

// For what the drawer shows: it ends where it did, the panel's colour going on under it
fun Modifier.clearOfTheBottomEdge(backdrop: NavigationBarBackdrop?): Modifier =
    if (backdrop == null) this else hangingBy { -backdrop.reach(this) }

// For what is laid over a whole window (a tablet's panel over its panes, with its scrim): it reaches
// up over the status bar too, to the screen's top edge, and takes the room it was given. Nothing
// without a backdrop
fun Modifier.reachingTheTopEdge(backdrop: NavigationBarBackdrop?): Modifier =
    if (backdrop == null) this else layout { measurable, constraints ->
        val by = if (constraints.hasBoundedHeight) backdrop.statusTop(this) else 0
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = constraints.minHeight + by,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + by else constraints.maxHeight,
            )
        )
        layout(placeable.width, (placeable.height - by).coerceAtLeast(0)) { placeable.place(0, -by) }
    }

// For what such a panel shows: it starts where it did, under the status bar, the panel's colour
// going on above it
fun Modifier.clearOfTheTopEdge(backdrop: NavigationBarBackdrop?): Modifier =
    if (backdrop == null) this else layout { measurable, constraints ->
        val by = if (constraints.hasBoundedHeight) backdrop.statusTop(this) else 0
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight - by).coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) (constraints.maxHeight - by).coerceAtLeast(0) else constraints.maxHeight,
            )
        )
        layout(placeable.width, placeable.height + by) { placeable.place(0, by) }
    }

private const val SlideFadeMillis = 180

// For a screen put in what reachingTheBottomEdge gives: it ends above the strip, the bottom bar's
// bottom on the strip's top, less how far the bar may slide down into the strip (barSlide): its
// bottom, the bar, goes down by that and the rest of it, the note, has the height. While Réglages
// holds the strip, which it covers with its own colour, the bar is up at once, so that no piece of
// it shows under Réglages; when Réglages leaves, the bar slides down again over 180 ms. Only the
// layout reads the insets: nothing composes again for the keyboard. Nothing without a backdrop (the
// Mac, iOS)
@Composable
fun Modifier.slidingIntoTheNavigationStrip(backdrop: NavigationBarBackdrop?): Modifier {
    if (backdrop == null) return this
    // 1 while the bar is up, 0 when it has slid down
    val up = remember(backdrop) { Animatable(0f) }
    LaunchedEffect(backdrop) {
        snapshotFlow { backdrop.isCovered }.collect { if (it) up.snapTo(1f) else up.animateTo(0f, tween(SlideFadeMillis)) }
    }
    return hangingBy {
        val slide = if (backdrop.isCovered) 0 else (backdrop.slide(this) * (1f - up.value)).roundToInt()
        -(backdrop.reach(this) - slide)
    }
}
