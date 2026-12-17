package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.math.cos
import kotlin.math.sin

/**
 * SkSL / AGSL runtime fragment shaders powering the sculptural 3D glossy Notes Map:
 *
 * 1. [ATMOSPHERE_SHADER_SKSL] — Full-canvas IGN-dithered atmospheric field with breathing
 *    chromatic cluster light-fields, interactive cursor light-well, and Local Radar sweep.
 *    Engineered with pure algebraic falloffs (zero per-pixel exp/sin/cos in global mode)
 *    for effortless 120 FPS GPU performance and crisp headless Skia rendering.
 * 2. [GEMINI_STAR_3D_SHADER_SKSL] — True ray-marched 3D pillowy 4-pointed liquid-glass star
 *    for hero/selected/hovered/local-center nodes, with precomputed 3D rotation matrix,
 *    thin-film iridescence anchored to the space color, clearcoat speculars, internal glass
 *    caustic crescent, and floating colored drop shadow.
 * 3. [GLASS_ORB_3D_SHADER_SKSL] — Analytic 3D glossy liquid-glass sphere (notes) and faceted
 *    prism crystal (media) with cursor-tracking specular highlights and chromatic Fresnel rims.
 * 4. [PRISMATIC_WAVEFORM_SHADER_SKSL] — Iridescent liquid-glass ribbon shader for the
 *    inspector's 256D vector fingerprint.
 */
internal object NotesMapShaders {

    const val ATMOSPHERE_SHADER_SKSL: String = """
uniform float2 uResolution;
uniform float uTime;
uniform float2 uPointer;
uniform float uIsDark;
uniform float uIsLocalRadar;
uniform float2 uRadarCenter;
uniform float uRadarRadius;
uniform float4 uBgColor;
uniform float4 uAccent;
uniform float4 uC0Pos;
uniform float4 uC0Col;
uniform float4 uC1Pos;
uniform float4 uC1Col;
uniform float4 uC2Pos;
uniform float4 uC2Col;
uniform float4 uC3Pos;
uniform float4 uC3Col;
uniform float4 uC4Pos;
uniform float4 uC4Col;

float3 fastPrismShift(float3 base, float shift) {
    float3 warm = float3(1.0, 0.72, 0.42);
    float3 cool = float3(0.30, 0.78, 1.0);
    float w = clamp(0.5 + 0.5 * shift, 0.0, 1.0);
    return mix(base, mix(cool, warm, w), 0.22);
}

float3 addClusterField(float2 p, float4 cPos, float4 cCol, float isDark) {
    if (cPos.w < 0.5) return float3(0.0);
    float2 d = (p - cPos.xy) / max(cPos.z, 1.0);
    float r2 = dot(d, d);
    if (r2 > 5.5) return float3(0.0);
    float inv1 = 1.0 / (1.0 + r2 * 1.45);
    float core = inv1 * inv1;
    float inv2 = 1.0 / (1.0 + r2 * 0.55);
    float wide = inv2 * inv2 * smoothstep(5.5, 1.4, r2);
    float3 tinted = fastPrismShift(cCol.rgb, d.x * 0.55 - d.y * 0.45);
    float strength = isDark > 0.5 ? (core * 0.21 + wide * 0.095) : (core * 0.14 + wide * 0.068);
    return tinted * strength;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float3 bg = uBgColor.rgb;

    float2 centered = uv - float2(0.5, 0.45);
    float radial = dot(centered, centered);
    if (uIsDark > 0.5) {
        float3 deepLift = mix(float3(0.045, 0.068, 0.125), uAccent.rgb * 0.14, 0.34);
        float centerFall = 1.0 / (1.0 + radial * 3.4);
        bg = bg + deepLift * (centerFall * centerFall) * 0.58;
        bg *= (1.0 - radial * 0.26);
    } else {
        float3 pearlCool = float3(0.92, 0.965, 1.00);
        float3 pearlWarm = float3(0.995, 0.96, 0.985);
        float sweep = clamp(0.5 + 0.45 * (uv.x - uv.y), 0.0, 1.0);
        float centerFall = 1.0 / (1.0 + radial * 2.2);
        bg = mix(bg, mix(pearlCool, pearlWarm, sweep), 0.28 * centerFall);
    }

    // Breathing chromatic cluster light-fields (drift precomputed in Kotlin)
    float3 field = float3(0.0);
    field += addClusterField(fragCoord, uC0Pos, uC0Col, uIsDark);
    field += addClusterField(fragCoord, uC1Pos, uC1Col, uIsDark);
    field += addClusterField(fragCoord, uC2Pos, uC2Col, uIsDark);
    field += addClusterField(fragCoord, uC3Pos, uC3Col, uIsDark);
    field += addClusterField(fragCoord, uC4Pos, uC4Col, uIsDark);

    if (uIsDark > 0.5) {
        bg += field;
    } else {
        float fLen = length(field);
        bg = mix(bg, bg * 0.80 + field * 1.95, clamp(fLen * 3.4, 0.0, 0.50));
    }

    // Local Radar luminous concentric light bloom + smooth angular sheen
    if (uIsLocalRadar > 0.5 && uRadarRadius > 8.0) {
        float2 rp = (fragCoord - uRadarCenter) / uRadarRadius;
        float r2 = dot(rp, rp);
        float dist = sqrt(r2 + 0.0001);
        float centerBloom = 1.0 / (1.0 + r2 * 2.8);
        centerBloom *= centerBloom;
        float2 dir = rp / dist;
        float2 sweepDir = float2(cos(uTime * 0.65), sin(uTime * 0.65));
        float sweepDot = clamp(dot(dir, sweepDir) * 0.5 + 0.5, 0.0, 1.0);
        float sweepWave = sweepDot * sweepDot * sweepDot * sweepDot;
        float dRing1 = abs(dist - 0.56);
        float dRing2 = abs(dist - 0.82);
        float ringMask = 1.0 / (1.0 + dRing1 * dRing1 * 42.0) + 0.65 / (1.0 + dRing2 * dRing2 * 52.0);
        float3 radarTint = fastPrismShift(uAccent.rgb, dir.x - dir.y);
        if (uIsDark > 0.5) {
            bg += radarTint * (centerBloom * 0.20 + sweepWave * ringMask * 0.11);
        } else {
            float amt = clamp(centerBloom * 0.18 + sweepWave * ringMask * 0.09, 0.0, 0.25);
            bg = mix(bg, radarTint * 0.38 + float3(0.66), amt);
        }
    }

    // Interactive pointer light-well
    if (uPointer.x > -5000.0) {
        float2 dp = (fragCoord - uPointer) / max(min(res.x, res.y) * 0.34, 120.0);
        float pr2 = dot(dp, dp);
        if (pr2 < 4.0) {
            float pFall = 1.0 / (1.0 + pr2 * 2.8);
            float pGlow = pFall * pFall;
            float3 pCol = fastPrismShift(uAccent.rgb, dp.x + dp.y);
            if (uIsDark > 0.5) {
                bg += pCol * pGlow * 0.095;
            } else {
                bg = mix(bg, float3(0.86) + pCol * 0.14, pGlow * 0.24);
            }
        }
    }

    // Interleaved Gradient Noise dither (zero trig, eliminates 8-bit gradient banding)
    float ign = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
    bg = clamp(bg + float3((ign - 0.5) * (0.9 / 255.0)), 0.0, 1.0);

    return half4(half3(bg), 1.0);
}
"""

    const val GEMINI_STAR_3D_SHADER_SKSL: String = """
uniform float2 uCenter;
uniform float uRadius;
uniform float uTime;
uniform float4 uRotRow0;
uniform float4 uRotRow1;
uniform float4 uRotRow2;
uniform float4 uBaseColor;
uniform float2 uLightPos;
uniform float uIsDark;
uniform float uIntensity;

float3 toLocalStar(float3 p) {
    return float3(
        dot(uRotRow0.xyz, p),
        dot(uRotRow1.xyz, p),
        dot(uRotRow2.xyz, p)
    );
}

float sdStar2D(float2 p) {
    float2 a = abs(p);
    // Four circular cutouts forming the sleek concave 4-pointed Gemini star
    float dCut = 0.85 - length(a - float2(1.01, 1.01));
    // Smooth outer cap so the 4 tips round off into luscious pillowy curves
    float dOuter = length(a) - 0.96;
    float k = 0.15;
    float h = max(k - abs(dCut - dOuter), 0.0) / k;
    return max(dCut, dOuter) + h * h * k * 0.25;
}

float mapStar(float3 p) {
    float3 q = toLocalStar(p);
    float d2 = sdStar2D(q.xy);
    // Pillowy lenticular 3D gem profile with plump center dome (algebraic, zero exp)
    float bulge = 0.15 / (1.0 + dot(q.xy, q.xy) * 2.2);
    float bevel = 0.165;
    float2 w = float2(d2 + bevel, abs(q.z) - (0.045 + bulge));
    return min(max(w.x, w.y), 0.0) + length(max(w, 0.0)) - bevel;
}

float3 calcNormal(float3 p) {
    float e = 0.0032;
    float d0 = mapStar(p);
    return normalize(float3(
        mapStar(p + float3(e, 0.0, 0.0)) - d0,
        mapStar(p + float3(0.0, e, 0.0)) - d0,
        mapStar(p + float3(0.0, 0.0, e)) - d0
    ));
}

float3 jewelSaturate(float3 c) {
    float lum = dot(c, float3(0.299, 0.587, 0.114));
    float3 sat = clamp(mix(float3(lum), c, 1.56), 0.0, 1.0);
    // Deepen midtones slightly so blown-glass core stays richly pigmented instead of milky
    return pow(max(sat, float3(0.001)), float3(1.12));
}

half4 main(float2 fragCoord) {
    float invR = 1.0 / max(uRadius, 1.0);
    float2 uv = (fragCoord - uCenter) * invR;
    float r2 = dot(uv, uv);
    if (r2 > 4.6) return half4(0.0);
    float rLen = sqrt(r2);

    float masterAlpha = uBaseColor.a;
    float3 spaceCol = jewelSaturate(uBaseColor.rgb);

    // Perspective camera for unmistakable 3D volume when tilting & spinning
    float3 ro = float3(0.0, 0.0, 3.35);
    float3 rd = normalize(float3(uv * 0.96, -2.55));

    float minD = max(rLen - 1.05, 0.0);
    float hitT = -1.0;

    // Bounding-sphere early skip: outer halo pixels skip the raymarch completely
    if (rLen < 1.38) {
        float t = 1.80;
        minD = 10.0;
        for (int i = 0; i < 18; i++) {
            float3 p = ro + rd * t;
            float d = mapStar(p);
            minD = min(minD, d);
            if (d < 0.004) {
                hitT = t;
                break;
            }
            t += d * 0.92;
            if (t > 4.8) break;
        }
    }

    // Soft colored floating drop shadow (light mode) & luminous chromatic halo (both modes)
    float2 shadowUv = (uv - float2(0.08, 0.22)) / 0.95;
    float3 shadowLocal = toLocalStar(float3(shadowUv, 0.0));
    float dShadow = sdStar2D(shadowLocal.xy);
    float sPos = max(dShadow, 0.0);
    float shadowMask = smoothstep(0.45, -0.16, dShadow) / (1.0 + sPos * sPos * 12.0);

    float haloDist = max(minD, 0.0);
    float haloK = uIsDark > 0.5 ? 5.2 : 8.5;
    float outerHalo = (1.0 / (1.0 + haloDist * haloDist * haloK)) * smoothstep(2.05, 0.78, rLen);
    float haloPhase = (uv.x * 0.24 - uv.y * 0.22) + uTime * 0.08;
    float3 haloPrism = 0.55 + 0.45 * cos(6.28318 * (haloPhase + float3(0.0, 0.33, 0.67)));
    float3 haloCol = mix(spaceCol, haloPrism, 0.44);

    float3 outRgb = float3(0.0);
    float outAlpha = 0.0;

    if (uIsDark > 0.5) {
        float hA = outerHalo * 0.62 * uIntensity;
        outRgb = haloCol * hA;
        outAlpha = hA;
    } else {
        float sA = shadowMask * 0.34 * uIntensity;
        float3 sCol = mix(spaceCol * 0.42, float3(0.14, 0.20, 0.38), 0.32);
        float hA = outerHalo * 0.26 * uIntensity;
        outRgb = sCol * sA + haloCol * hA;
        outAlpha = clamp(sA + hA, 0.0, 0.72);
    }

    float pxEdge = 1.65 * invR;
    float bodyCov = hitT > 0.0 ? 1.0 : smoothstep(pxEdge * 1.4, 0.0, minD);

    if (bodyCov > 0.001) {
        float useT = hitT > 0.0 ? hitT : 3.25;
        float3 p = ro + rd * useT;
        float3 N = calcNormal(p);
        float3 V = -rd;
        float3 q = toLocalStar(p);

        float ndv = clamp(dot(N, V), 0.0, 1.0);
        float fres = pow(1.0 - ndv, 2.35);

        // Rich Gemini-grade prismatic iridescence anchored to the Space/Container hue
        float phase = (q.x * 0.38 - q.y * 0.32) + fres * 0.48 + uTime * 0.055;
        float3 rawPrism = 0.50 + 0.50 * cos(6.28318 * (phase + float3(0.00, 0.33, 0.67)));
        float3 richPrism = pow(clamp(rawPrism * 1.12, 0.0, 1.0), float3(1.18));

        // Keep core deeply pigmented in Space color while wings & Fresnel rim refract prismatically
        float tipFactor = smoothstep(0.14, 0.88, length(q.xy));
        float iridMix = clamp(0.18 + tipFactor * 0.42 + fres * 0.34, 0.0, 0.76);
        float3 albedo = mix(spaceCol, richPrism, iridMix);

        // Studio 3-point clearcoat lighting responding to cursor
        float3 L1 = normalize(float3(-0.50 + uLightPos.x * 0.54, -0.60 + uLightPos.y * 0.54, 0.90));
        float3 L2 = normalize(float3(0.74, 0.68, 0.46));
        float3 L3 = normalize(float3(-0.76, 0.56, 0.34));

        float diff1 = max(dot(N, L1), 0.0);
        float diff2 = max(dot(N, L2), 0.0);

        float3 H1 = normalize(L1 + V);
        float3 H2 = normalize(L2 + V);
        float3 H3 = normalize(L3 + V);

        float specSharp = pow(max(dot(N, H1), 0.0), 72.0);
        float specMedium = pow(max(dot(N, H1), 0.0), 16.0);
        // Signature curved white-cyan liquid-glass caustic crescent along lower-right bevel
        float causticArc = pow(max(dot(N, H2), 0.0), 26.0) * (0.48 + 0.95 * fres);
        float rimGlint = pow(max(dot(N, H3), 0.0), 18.0) * fres;

        // Translucent blown-glass internal transmission (deep color, never washed out)
        float sss = pow(clamp(1.0 - ndv, 0.0, 1.0), 1.6) * (0.30 + 0.25 * diff1);
        float coreDepth = smoothstep(0.95, 0.0, length(q.xy));

        // 1. Pigmented glass body (deep & electric)
        float3 body = albedo * (0.42 + 0.66 * diff1 + 0.22 * diff2);
        body += mix(spaceCol, richPrism, 0.55) * (sss * 0.48 + coreDepth * 0.16);
        body += mix(richPrism, float3(1.0), 0.45) * fres * (uIsDark > 0.5 ? 0.62 : 0.44);

        // 2. Additive crisp clearcoat reflections (keeps underlying pigment vibrant & saturated!)
        float3 spec = float3(1.0, 0.995, 1.0) * (specSharp * 1.15 + specMedium * 0.24);
        spec += mix(float3(0.92, 0.99, 1.0), richPrism, 0.20) * (causticArc * 0.95 + rimGlint * 0.48);

        float3 lit = clamp(body + spec, 0.0, 1.0);

        outRgb = lit * bodyCov + outRgb * (1.0 - bodyCov);
        outAlpha = bodyCov + outAlpha * (1.0 - bodyCov);
    }

    outRgb *= masterAlpha;
    outAlpha *= masterAlpha;
    return half4(half3(clamp(outRgb, 0.0, 1.0)), half(clamp(outAlpha, 0.0, 1.0)));
}
"""

    const val GLASS_ORB_3D_SHADER_SKSL: String = """
uniform float2 uCenter;
uniform float uRadius;
uniform float4 uBaseColor;
uniform float2 uLightDir;
uniform float uTime;
uniform float uIsDark;
uniform float uShape;
uniform float uHighlight;

float3 jewelSaturate(float3 c) {
    float lum = dot(c, float3(0.299, 0.587, 0.114));
    float3 sat = clamp(mix(float3(lum), c, 1.50), 0.0, 1.0);
    return pow(max(sat, float3(0.001)), float3(1.10));
}

half4 main(float2 fragCoord) {
    float invR = 1.0 / max(uRadius, 1.0);
    float2 uv = (fragCoord - uCenter) * invR;
    float r2 = dot(uv, uv);
    if (r2 > 4.6) return half4(0.0);
    float rLen = sqrt(r2);

    float masterAlpha = uBaseColor.a;
    float3 baseCol = jewelSaturate(uBaseColor.rgb);
    float px = 1.35 * invR;

    float dShape;
    float3 N;
    if (uShape > 0.5) {
        float2 a = abs(uv);
        dShape = (a.x + a.y) * 0.78 - 0.96;
        float2 sgn = float2(uv.x >= 0.0 ? 1.0 : -1.0, uv.y >= 0.0 ? 1.0 : -1.0);
        N = normalize(float3(sgn * smoothstep(0.02, 0.45, a) * 0.68 + uv * 0.28, 0.86));
    } else {
        dShape = rLen - 1.0;
        float z = sqrt(max(1.0 - min(r2, 0.999), 0.001));
        N = normalize(float3(uv, z));
    }

    float2 sUv = uv - float2(0.07, 0.22);
    float dShadow = uShape > 0.5 ? ((abs(sUv.x) + abs(sUv.y)) * 0.78 - 0.94) : (length(sUv) - 0.98);
    float sPos = max(dShadow + 0.12, 0.0);
    float shadowMask = (1.0 / (1.0 + sPos * sPos * 16.0)) * smoothstep(0.78, -0.22, dShadow);
    float dPos = max(dShape, 0.0);
    float haloK = uIsDark > 0.5 ? 6.5 : 12.0;
    float haloMask = (1.0 / (1.0 + dPos * dPos * haloK)) * smoothstep(2.08, 0.85, rLen);

    float3 outRgb = float3(0.0);
    float outAlpha = 0.0;

    if (uIsDark > 0.5) {
        float hA = haloMask * (0.30 + 0.28 * uHighlight);
        outRgb = baseCol * hA;
        outAlpha = hA;
    } else {
        float sA = shadowMask * (0.26 + 0.08 * uHighlight);
        float3 sCol = mix(baseCol * 0.52, float3(0.16, 0.20, 0.30), 0.35);
        float hA = haloMask * (0.08 + 0.14 * uHighlight);
        outRgb = sCol * sA + baseCol * hA;
        outAlpha = clamp(sA + hA, 0.0, 0.58);
    }

    float bodyCov = 1.0 - smoothstep(-px * 0.65, px * 0.75, dShape);

    if (bodyCov > 0.001) {
        float3 V = float3(0.0, 0.0, 1.0);
        float ndv = clamp(dot(N, V), 0.0, 1.0);
        float fres = pow(1.0 - ndv, 2.3);

        float phase = (uv.x * 0.28 - uv.y * 0.26) + fres * 0.48 + uTime * 0.04;
        float3 rawPrism = 0.50 + 0.50 * cos(6.28318 * (phase + float3(0.0, 0.33, 0.67)));
        float3 prism = pow(clamp(rawPrism * 1.10, 0.0, 1.0), float3(1.14));
        float3 albedo = mix(baseCol, prism, clamp(0.12 + fres * 0.42 + uHighlight * 0.08, 0.0, 0.58));

        float3 L1 = normalize(float3(-0.48 + uLightDir.x * 0.48, -0.56 + uLightDir.y * 0.48, 0.90));
        float3 L2 = normalize(float3(0.70, 0.70, 0.40));

        float diff1 = max(dot(N, L1), 0.0);
        float diff2 = max(dot(N, L2), 0.0);

        float3 H1 = normalize(L1 + V);
        float3 H2 = normalize(L2 + V);

        float specSharp = pow(max(dot(N, H1), 0.0), 64.0);
        float specSoft = pow(max(dot(N, H1), 0.0), 14.0);
        float caustic = pow(max(dot(N, H2), 0.0), 22.0) * (0.40 + 0.90 * fres);

        float innerGlow = pow(clamp(1.0 - length(uv - float2(0.18, 0.22)), 0.0, 1.0), 2.1) * 0.30;

        float3 body = albedo * (0.42 + 0.64 * diff1 + 0.20 * diff2) + baseCol * innerGlow;
        body += mix(prism, float3(1.0), 0.42) * fres * (uIsDark > 0.5 ? 0.58 : 0.40);
        float3 spec = float3(1.0) * (specSharp * 1.10 + specSoft * 0.22);
        spec += mix(float3(0.92, 0.99, 1.0), prism, 0.22) * caustic * 0.80;

        float3 lit = clamp(body + spec, 0.0, 1.0);

        outRgb = lit * bodyCov + outRgb * (1.0 - bodyCov);
        outAlpha = bodyCov + outAlpha * (1.0 - bodyCov);
    }

    outRgb *= masterAlpha;
    outAlpha *= masterAlpha;
    return half4(half3(clamp(outRgb, 0.0, 1.0)), half(clamp(outAlpha, 0.0, 1.0)));
}
"""

    const val PRISMATIC_WAVEFORM_SHADER_SKSL: String = """
uniform float2 uSize;
uniform float uTime;
uniform float4 uBaseColor;
uniform float uIsDark;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0, 1.0));
    float3 baseCol = uBaseColor.rgb;
    float lum = dot(baseCol, float3(0.299, 0.587, 0.114));
    baseCol = clamp(mix(float3(lum), baseCol, 1.32), 0.0, 1.0);

    float phase = uv.x * 0.75 + uTime * 0.12;
    float3 prism = 0.54 + 0.46 * cos(6.28318 * (phase + float3(0.0, 0.33, 0.67)));
    float3 col = mix(baseCol, prism, 0.44);

    float shimmerPos = fract(uTime * 0.18);
    float sd = (uv.x - shimmerPos) * 5.2;
    float shimmer = (1.0 / (1.0 + sd * sd * 1.8)) * 0.42;

    float vertGlow = mix(1.0, 0.32, smoothstep(0.05, 0.95, uv.y));
    float alpha = mix(uIsDark > 0.5 ? 0.68 : 0.56, uIsDark > 0.5 ? 0.14 : 0.10, smoothstep(0.0, 1.0, uv.y));
    alpha = clamp(alpha + shimmer * 0.25, 0.0, 0.92);

    float3 rgb = clamp(col * (0.85 + 0.35 * vertGlow) + float3(1.0) * shimmer * 0.55, 0.0, 1.0);
    return half4(half3(rgb * alpha), half(alpha));
}
"""
}

internal data class ClusterShaderUniform(
    val center: Offset,
    val radiusPx: Float,
    val color: Color,
)

/**
 * Holds compiled runtime shaders for a [NotesMapContent] session.
 * Every brush method returns null when runtime shaders are unsupported on the current platform
 * so the caller can seamlessly use a Compose Canvas fallback.
 */
internal class NotesMapShaderKit {
    private val atmosphere: NotesMapShaderHandle? = compileNotesMapShader(NotesMapShaders.ATMOSPHERE_SHADER_SKSL)
    private val geminiStar: NotesMapShaderHandle? = compileNotesMapShader(NotesMapShaders.GEMINI_STAR_3D_SHADER_SKSL)
    private val glassOrb: NotesMapShaderHandle? = compileNotesMapShader(NotesMapShaders.GLASS_ORB_3D_SHADER_SKSL)
    private val waveform: NotesMapShaderHandle? = compileNotesMapShader(NotesMapShaders.PRISMATIC_WAVEFORM_SHADER_SKSL)

    val isAvailable: Boolean get() = atmosphere != null && geminiStar != null && glassOrb != null

    fun atmosphereBrush(
        width: Float,
        height: Float,
        timeSec: Float,
        pointer: Offset?,
        isDark: Boolean,
        isLocalRadar: Boolean,
        radarCenter: Offset,
        radarRadius: Float,
        bgColor: Color,
        accentColor: Color,
        clusters: List<ClusterShaderUniform>,
    ): ShaderBrush? {
        val h = atmosphere ?: return null
        h.setFloat2("uResolution", width, height)
        h.setFloat("uTime", timeSec)
        h.setFloat2("uPointer", pointer?.x ?: -10000f, pointer?.y ?: -10000f)
        h.setFloat("uIsDark", if (isDark) 1f else 0f)
        h.setFloat("uIsLocalRadar", if (isLocalRadar) 1f else 0f)
        h.setFloat2("uRadarCenter", radarCenter.x, radarCenter.y)
        h.setFloat("uRadarRadius", radarRadius)
        h.setFloat4("uBgColor", bgColor.red, bgColor.green, bgColor.blue, 1f)
        h.setFloat4("uAccent", accentColor.red, accentColor.green, accentColor.blue, 1f)
        for (i in 0 until 5) {
            val c = clusters.getOrNull(i)
            if (c != null) {
                val driftX = sin(timeSec * 0.42f + i * 1.7f) * (c.radiusPx * 0.045f)
                val driftY = cos(timeSec * 0.36f + i * 2.3f) * (c.radiusPx * 0.045f)
                h.setFloat4("uC${i}Pos", c.center.x + driftX, c.center.y + driftY, c.radiusPx, 1f)
                h.setFloat4("uC${i}Col", c.color.red, c.color.green, c.color.blue, 1f)
            } else {
                h.setFloat4("uC${i}Pos", 0f, 0f, 1f, 0f)
                h.setFloat4("uC${i}Col", 0f, 0f, 0f, 0f)
            }
        }
        return h.toBrush()
    }

    fun geminiStarBrush(
        center: Offset,
        radiusPx: Float,
        timeSec: Float,
        tiltY: Float,
        tiltX: Float,
        spinZ: Float,
        baseColor: Color,
        alpha: Float,
        lightPos: Offset,
        isDark: Boolean,
        intensity: Float,
    ): ShaderBrush? {
        val h = geminiStar ?: return null
        // Precompute exact 3D rotation matrix R = Rz(spinZ) * Rx(tiltX) * Ry(tiltY) once per star
        val cy = cos(tiltY)
        val sy = sin(tiltY)
        val cx = cos(tiltX)
        val sx = sin(tiltX)
        val cz = cos(spinZ)
        val sz = sin(spinZ)

        // Step 1: Ry(yaw) on (x, z), Step 2: Rx(pitch) on (y, z), Step 3: Rz(spin) on (x, y)
        // Row 0 of Rx * Ry: (cy, 0, -sy)
        // Row 1 of Rx * Ry: (sx * sy, cx, sx * cy)
        // Row 2 of Rx * Ry: (cx * sy, -sx, cx * cy)
        val m00 = cy
        val m01 = 0f
        val m02 = -sy
        val m10 = sx * sy
        val m11 = cx
        val m12 = sx * cy
        val m20 = cx * sy
        val m21 = -sx
        val m22 = cx * cy

        val r00 = cz * m00 - sz * m10
        val r01 = cz * m01 - sz * m11
        val r02 = cz * m02 - sz * m12
        val r10 = sz * m00 + cz * m10
        val r11 = sz * m01 + cz * m11
        val r12 = sz * m02 + cz * m12

        h.setFloat2("uCenter", center.x, center.y)
        h.setFloat("uRadius", radiusPx)
        h.setFloat("uTime", timeSec)
        h.setFloat4("uRotRow0", r00, r01, r02, 0f)
        h.setFloat4("uRotRow1", r10, r11, r12, 0f)
        h.setFloat4("uRotRow2", m20, m21, m22, 0f)
        h.setFloat4("uBaseColor", baseColor.red, baseColor.green, baseColor.blue, alpha)
        h.setFloat2("uLightPos", lightPos.x, lightPos.y)
        h.setFloat("uIsDark", if (isDark) 1f else 0f)
        h.setFloat("uIntensity", intensity)
        return h.toBrush()
    }

    fun glassOrbBrush(
        center: Offset,
        radiusPx: Float,
        baseColor: Color,
        alpha: Float,
        lightDir: Offset,
        timeSec: Float,
        isDark: Boolean,
        isFacetedDiamond: Boolean,
        highlight: Float,
    ): ShaderBrush? {
        val h = glassOrb ?: return null
        h.setFloat2("uCenter", center.x, center.y)
        h.setFloat("uRadius", radiusPx)
        h.setFloat4("uBaseColor", baseColor.red, baseColor.green, baseColor.blue, alpha)
        h.setFloat2("uLightDir", lightDir.x, lightDir.y)
        h.setFloat("uTime", timeSec)
        h.setFloat("uIsDark", if (isDark) 1f else 0f)
        h.setFloat("uShape", if (isFacetedDiamond) 1f else 0f)
        h.setFloat("uHighlight", highlight)
        return h.toBrush()
    }

    fun waveformBrush(
        width: Float,
        height: Float,
        timeSec: Float,
        baseColor: Color,
        isDark: Boolean,
    ): ShaderBrush? {
        val h = waveform ?: return null
        h.setFloat2("uSize", width, height)
        h.setFloat("uTime", timeSec)
        h.setFloat4("uBaseColor", baseColor.red, baseColor.green, baseColor.blue, 1f)
        h.setFloat("uIsDark", if (isDark) 1f else 0f)
        return h.toBrush()
    }
}
