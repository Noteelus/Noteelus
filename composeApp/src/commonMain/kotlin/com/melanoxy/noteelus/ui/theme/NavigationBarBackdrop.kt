package com.melanoxy.noteelus.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density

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
    // Where it ends, which the system's icons follow
    var goingTo by mutableStateOf(color)
}

@Stable
class NavigationBarBackdrop(private val insets: WindowInsets) {

    private val claims = mutableStateListOf<NavigationBarClaim>()

    // What is laid over the others wins; on the same layer, the last
    private val top: NavigationBarClaim?
        get() = claims.withIndex().maxWithOrNull(compareBy({ it.value.layer }, { it.index }))?.value

    internal fun add(claim: NavigationBarClaim) { claims.add(claim) }
    internal fun remove(claim: NavigationBarClaim) { claims.remove(claim) }

    // Read while drawing: a change of the claims or of the insets draws again, nothing composes
    fun drawStrip(scope: DrawScope) = with(scope) {
        val color = top?.color ?: return@with
        val height = insets.getBottom(this).toFloat()
        if (height > 0f) drawRect(color, topLeft = Offset(0f, size.height - height), size = Size(size.width, height))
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
// it, never take the strip back
@Composable
fun BehindTheNavigationBar(color: Color, layer: Int = 0) {
    val backdrop = LocalNavigationBarBackdrop.current ?: return
    val claim = remember(backdrop) { NavigationBarClaim(layer, color) }
    // Read here, in composition, so that each frame of the fade composes this again and hands the claim its colour
    val shown = animateColorAsState(color, tween(FadeMillis), label = "navigationBarBackdrop").value
    SideEffect {
        claim.color = shown
        claim.goingTo = color
    }
    DisposableEffect(backdrop, claim) {
        backdrop.add(claim)
        onDispose { backdrop.remove(claim) }
    }
}
