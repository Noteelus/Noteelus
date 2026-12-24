package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Swiss Topographic SkSL / AGSL runtime shader for Noteelus's Notes Map:
 *
 * [TOPOGRAPHIC_CLUSTER_SHADER_SKSL] evaluates a smooth analytic-gradient metaball elevation
 * field per semantic cluster, rendering razor-sharp constant-pixel-width concentric contour
 * hairlines with subtle plateau tint and soft outer glow (IGN-dithered to avoid banding).
 * Cluster peak elevation is normalized by member count so small 2-node groups show only 2–3
 * quiet rings while larger clusters show fuller topographic relief (up to 5–6 rings).
 */
internal object NotesMapShaders {

    const val TOPOGRAPHIC_CLUSTER_SHADER_SKSL: String = """
uniform float4 uColor;
uniform float uIsDark;
uniform float uFocusBoost;
uniform float uDensity;
uniform float2 uFocusPos;
uniform float4 uP0;
uniform float4 uP1;
uniform float4 uP2;
uniform float4 uP3;
uniform float4 uP4;
uniform float4 uP5;
uniform float4 uP6;
uniform float4 uP7;
uniform float4 uP8;
uniform float4 uP9;
uniform float4 uP10;
uniform float4 uP11;

// Returns float3(elevation, dE/dx, dE/dy) for one smooth rational elevation lobe.
// lobe.xy = centerPx, lobe.z = invSigmaSq, lobe.w = weight
float3 evalLobe(float2 p, float4 lobe) {
    if (lobe.w <= 0.0) return float3(0.0);
    float2 d = p - lobe.xy;
    float r2 = dot(d, d) * lobe.z;
    if (r2 > 14.0) return float3(0.0);
    float t = 1.0 / (1.0 + 0.52 * r2);
    float t2 = t * t;
    float val = lobe.w * t2 * t;
    float k = -3.12 * lobe.w * lobe.z * t2 * t2;
    return float3(val, d.x * k, d.y * k);
}

half4 main(float2 fragCoord) {
    float3 acc = float3(0.0);
    acc += evalLobe(fragCoord, uP0);
    acc += evalLobe(fragCoord, uP1);
    acc += evalLobe(fragCoord, uP2);
    acc += evalLobe(fragCoord, uP3);
    acc += evalLobe(fragCoord, uP4);
    acc += evalLobe(fragCoord, uP5);
    acc += evalLobe(fragCoord, uP6);
    acc += evalLobe(fragCoord, uP7);
    acc += evalLobe(fragCoord, uP8);
    acc += evalLobe(fragCoord, uP9);
    acc += evalLobe(fragCoord, uP10);
    acc += evalLobe(fragCoord, uP11);

    float E = acc.x;
    if (E <= 0.015) return half4(0.0);

    // Bounded smooth elevation h in [0, 1) via fast rational curve (zero exp(), exact chain-rule gradient)
    float ek = E * 1.15;
    float invDen = 1.0 / (1.0 + ek);
    float h = ek * invDen;
    float2 gradH = acc.yz * (1.15 * invDen * invDen);
    float gLen = length(gradH);

    // Subtle tonal refinement of Space color for Dark vs Light architectural legibility
    float3 baseCol = uColor.rgb;
    float lum = dot(baseCol, float3(0.299, 0.587, 0.114));
    baseCol = clamp(mix(float3(lum), baseCol, uIsDark > 0.5 ? 1.12 : 1.08), 0.0, 1.0);
    float3 lineCol = uIsDark > 0.5
        ? mix(baseCol, float3(1.0), 0.14 + 0.12 * uFocusBoost)
        : mix(baseCol, baseCol * 0.68, 0.24);
    float3 fillCol = uIsDark > 0.5
        ? mix(baseCol, float3(1.0), 0.04)
        : baseCol;

    // 1. Soft outer atmospheric halo + delicate terraced plateau fill
    float outerHalo = smoothstep(0.04, 0.22, h) * (1.0 - smoothstep(0.21, 0.42, h));
    float innerFill = smoothstep(0.19, 0.85, h);
    float fillAlpha = uIsDark > 0.5
        ? (outerHalo * (0.068 + 0.038 * uFocusBoost) + innerFill * (0.082 + 0.048 * uFocusBoost))
        : (outerHalo * (0.034 + 0.018 * uFocusBoost) + innerFill * (0.048 + 0.024 * uFocusBoost));

    // Gentle local illumination near the focused node's summit
    if (uFocusPos.x > -5000.0 && uFocusBoost > 0.01) {
        float2 fd = (fragCoord - uFocusPos) / max(100.0 * uDensity, 1.0);
        float fFall = 1.0 / (1.0 + dot(fd, fd) * 2.2);
        fillAlpha += (fFall * fFall) * (uIsDark > 0.5 ? 0.078 : 0.036) * uFocusBoost;
    }

    // 2. Crisp constant-pixel-width Swiss topographic contour hairlines (2-6 adaptive levels)
    float hMin = 0.22;
    float stepH = 0.106;
    float u = (h - hMin) / stepH;
    float idx = floor(u + 0.5);
    float lineAlpha = 0.0;

    if (idx >= 0.0 && idx <= 5.0 && h >= hMin - 0.035) {
        float dh = abs(u - idx) * stepH;
        float distPx = dh / max(gLen, 0.00015);
        // Taper gently only on completely flat zero-gradient cores while staying crisp at high zoom
        float gradCrisp = smoothstep(0.00006, 0.00032, gLen);
        float isIndexLine = (idx < 0.5 || abs(idx - 3.0) < 0.5) ? 1.0 : 0.0;
        float halfW = (0.54 + 0.12 * isIndexLine) * uDensity;
        float aa = max(0.95, 0.90 * uDensity);
        float lineMask = (1.0 - smoothstep(halfW - aa * 0.55, halfW + aa * 0.55, distPx)) * gradCrisp;

        float levelWeight = idx < 0.5
            ? 1.05
            : (0.80 + 0.18 * isIndexLine + 0.12 * (idx / 5.0));
        float baseLineOpacity = uIsDark > 0.5
            ? (0.31 + 0.15 * uFocusBoost)
            : (0.28 + 0.14 * uFocusBoost);
        lineAlpha = clamp(lineMask * baseLineOpacity * levelWeight, 0.0, 0.76);
    }

    // Subtle IGN dither on soft fill to prevent 8-bit gradient banding
    float ign = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
    fillAlpha = clamp(fillAlpha + (ign - 0.5) * (0.7 / 255.0), 0.0, 0.36);

    // Composite crisp contour line over translucent topographic fill (premultiplied alpha)
    float3 outRgb = lineCol * lineAlpha + fillCol * fillAlpha * (1.0 - lineAlpha);
    float outAlpha = lineAlpha + fillAlpha * (1.0 - lineAlpha);
    return half4(half3(clamp(outRgb, 0.0, 1.0)), half(clamp(outAlpha, 0.0, 1.0)));
}
"""
}

internal data class TopographicLobe(
    val center: Offset,
    val invSigmaSq: Float,
    val weight: Float,
)

/**
 * Holds compiled runtime shaders for a [NotesMapContent] session.
 * Returns null when runtime shaders are unsupported on the current platform
 * so the caller can seamlessly use a Compose Canvas fallback.
 */
internal class NotesMapShaderKit(
    private val topographicCluster: NotesMapShaderHandle? = compileNotesMapShader(NotesMapShaders.TOPOGRAPHIC_CLUSTER_SHADER_SKSL),
) {
    val isAvailable: Boolean get() = topographicCluster != null
    val supportsOffscreenBitmap: Boolean get() = topographicCluster?.supportsOffscreenBitmap == true

    fun topographicClusterBrush(
        color: Color,
        isDark: Boolean,
        focusBoost: Float,
        density: Float,
        focusPos: Offset?,
        lobes: List<TopographicLobe>,
    ): ShaderBrush? {
        val h = topographicCluster ?: return null
        h.setFloat4("uColor", color.red, color.green, color.blue, 1f)
        h.setFloat("uIsDark", if (isDark) 1f else 0f)
        h.setFloat("uFocusBoost", focusBoost.coerceIn(0f, 1f))
        h.setFloat("uDensity", density.coerceAtLeast(0.5f))
        h.setFloat2("uFocusPos", focusPos?.x ?: -10000f, focusPos?.y ?: -10000f)
        for (i in 0 until 12) {
            val l = lobes.getOrNull(i)
            if (l != null && l.weight > 0f) {
                h.setFloat4("uP$i", l.center.x, l.center.y, l.invSigmaSq, l.weight)
            } else {
                h.setFloat4("uP$i", 0f, 0f, 1f, 0f)
            }
        }
        return h.toBrush()
    }
}
