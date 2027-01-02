package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.platform.decodeComicImageBitmap
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_neue_bold
import com.melanoxy.noteelus.core.resources.comic_neue_bold_italic
import com.melanoxy.noteelus.core.resources.comic_neue_italic
import com.melanoxy.noteelus.core.resources.comic_neue_regular
import com.melanoxy.noteelus.core.resources.literata_regular
import com.melanoxy.noteelus.core.resources.nunito_bold
import com.melanoxy.noteelus.core.resources.nunito_regular
import com.melanoxy.noteelus.core.resources.patrick_hand_regular
import com.melanoxy.noteelus.core.resources.patrick_hand_sc_regular
import com.melanoxy.noteelus.data.comictranslation.ComicFontPreset
import com.melanoxy.noteelus.data.comictranslation.ComicPageTranslation
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationBridge
import com.melanoxy.noteelus.data.comictranslation.RegionKind
import com.melanoxy.noteelus.data.comictranslation.SfxDisplayMode
import com.melanoxy.noteelus.data.comictranslation.TextAlignMode
import com.melanoxy.noteelus.data.comictranslation.TranslatedRegion
import org.jetbrains.compose.resources.Font
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Resolves the bundled SIL OFL comic lettering [FontFamily] matching [preset], [region.kind],
 * and detected typography style attributes.
 */
@Composable
internal fun rememberComicLetteringFont(
    preset: ComicFontPreset,
    region: TranslatedRegion,
): FontFamily {
    val patrickHand = FontFamily(Font(Res.font.patrick_hand_regular, FontWeight.Normal))
    val patrickHandSc = FontFamily(Font(Res.font.patrick_hand_sc_regular, FontWeight.Normal))
    val comicNeue = FontFamily(
        Font(Res.font.comic_neue_regular, FontWeight.Normal, FontStyle.Normal),
        Font(Res.font.comic_neue_bold, FontWeight.Bold, FontStyle.Normal),
        Font(Res.font.comic_neue_italic, FontWeight.Normal, FontStyle.Italic),
        Font(Res.font.comic_neue_bold_italic, FontWeight.Bold, FontStyle.Italic),
    )
    val literata = FontFamily(Font(Res.font.literata_regular, FontWeight.Normal))
    val nunito = FontFamily(
        Font(Res.font.nunito_regular, FontWeight.Normal),
        Font(Res.font.nunito_bold, FontWeight.Bold),
    )
    return when (preset) {
        ComicFontPreset.CLEAN_SANS -> nunito
        ComicFontPreset.FRANCO_BELGE -> when {
            region.kind == RegionKind.CAPTION_BOX -> literata
            region.style.isAllCaps -> patrickHandSc
            else -> patrickHand
        }
        ComicFontPreset.US_COMICS -> comicNeue
        ComicFontPreset.MANGA -> if (region.style.isBold) comicNeue else patrickHand
        ComicFontPreset.AUTO -> when {
            region.kind == RegionKind.CAPTION_BOX -> comicNeue
            region.style.isAllCaps -> patrickHandSc
            region.style.isBold -> comicNeue
            else -> patrickHand
        }
    }
}

/**
 * Non-destructive vector + local-patch VF overlay drawn in exact `[0..1]` normalized coordinates
 * over a rendered comic page image. Inherits parent `saveLayer` `ColorFilter` (brightness, contrast,
 * gamma) seamlessly!
 */
@Composable
internal fun ComicTranslatedPageLayer(
    comicKey: String,
    targetLang: String,
    sealedContainerUuid: String?,
    translation: ComicPageTranslation,
    fontPreset: ComicFontPreset,
    sfxMode: SfxDisplayMode,
    isPeekingVo: Boolean,
    onPeekVoChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (isPeekingVo || translation.regions.isEmpty()) return

    val patchBitmaps = remember(comicKey, targetLang, translation.pageIndex) {
        mutableStateMapOf<String, ImageBitmap>()
    }
    LaunchedEffect(comicKey, targetLang, translation) {
        for (region in translation.regions) {
            val ref = region.patchRef ?: continue
            if (ref in patchBitmaps) continue
            val bytes = ComicTranslationBridge.service.getPatchBytes(comicKey, targetLang, ref, sealedContainerUuid)
                ?: ComicTranslationBridge.readOnlyStore?.readPatch(comicKey, targetLang, ref, sealedContainerUuid)
                ?: continue
            val decoded = runCatching { decodeComicImageBitmap(bytes)?.picture }.getOrNull() ?: continue
            patchBitmaps[ref] = decoded
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Pass 1: Background cleaning + vector styled text
        val resolvedFonts = translation.regions.map { rememberComicLetteringFont(fontPreset, it) }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (onPeekVoChange != null) {
                        Modifier.pointerInput(translation.pageIndex) {
                            detectTapGestures(
                                onPress = {
                                    onPeekVoChange(true)
                                    tryAwaitRelease()
                                    onPeekVoChange(false)
                                },
                            )
                        }
                    } else Modifier,
                ),
        ) {
            val cw = size.width
            val ch = size.height

            // Clean Tier-1 vector fills & Tier-2 LaMa patches
            for (region in translation.regions) {
                if (!region.shouldCleanAndTypeset) continue
                val ref = region.patchRef
                val patchBmp = ref?.let { patchBitmaps[it] }
                if (patchBmp != null) {
                    val pRect = (region.patchBounds ?: region.textBox).clamped()
                    drawImage(
                        image = patchBmp,
                        dstOffset = IntOffset((pRect.left * cw).roundToInt(), (pRect.top * ch).roundToInt()),
                        dstSize = IntSize((pRect.width * cw).roundToInt().coerceAtLeast(1), (pRect.height * ch).roundToInt().coerceAtLeast(1)),
                    )
                } else {
                    val poly = region.effectivePolygon
                    if (poly.size >= 3) {
                        val path = Path().apply {
                            moveTo(poly[0].x * cw, poly[0].y * ch)
                            for (i in 1 until poly.size) lineTo(poly[i].x * cw, poly[i].y * ch)
                            close()
                        }
                        drawPath(path = path, color = Color(region.style.bgArgb))
                    }
                }
            }

            // Styled lettering inside each bubble's interior bounds
            translation.regions.forEachIndexed { idx, region ->
                if (!region.shouldCleanAndTypeset) return@forEachIndexed
                val rawText = region.translatedText.trim()
                if (rawText.isEmpty()) return@forEachIndexed
                val displayText = if (region.style.isAllCaps) rawText.uppercase() else rawText

                val box = region.textBox
                val wFactor = if (region.kind == RegionKind.SPEECH_BUBBLE) 0.72f else 0.86f
                val hFactor = if (region.kind == RegionKind.SPEECH_BUBBLE) 0.70f else 0.84f
                val maxW = (box.width * cw * wFactor).roundToInt().coerceAtLeast(16)
                val maxH = (box.height * ch * hFactor).roundToInt().coerceAtLeast(16)
                val cx = box.centerX * cw
                val cy = box.centerY * ch

                val weight = if (region.style.isBold) FontWeight.Bold else FontWeight.Normal
                val fontStyle = if (region.style.isItalic || region.kind == RegionKind.CAPTION_BOX) FontStyle.Italic else FontStyle.Normal
                val align = when (region.style.alignment) {
                    TextAlignMode.START -> TextAlign.Start
                    TextAlignMode.END -> TextAlign.End
                    TextAlignMode.CENTER -> TextAlign.Center
                }
                val family = resolvedFonts[idx]

                // Binary search largest font size that fits cleanly inside the bubble
                var lo = with(density) { 8f.toSp().toPx() }
                var hi = (min(cw, ch) * 0.044f).coerceIn(lo + 2f, with(density) { 42f.toSp().toPx() })
                var bestSp = with(density) { lo.toSp() }
                var bestLayout = textMeasurer.measure(
                    text = displayText,
                    style = TextStyle(fontFamily = family, fontSize = bestSp, fontWeight = weight, fontStyle = fontStyle, textAlign = align, lineHeight = bestSp * 1.15f),
                    constraints = Constraints(maxWidth = maxW),
                )
                repeat(8) {
                    val midPx = (lo + hi) * 0.5f
                    val midSp = with(density) { midPx.toSp() }
                    val m = textMeasurer.measure(
                        text = displayText,
                        style = TextStyle(fontFamily = family, fontSize = midSp, fontWeight = weight, fontStyle = fontStyle, textAlign = align, lineHeight = midSp * 1.15f),
                        constraints = Constraints(maxWidth = maxW),
                    )
                    if (!m.didOverflowWidth && m.size.height <= maxH) {
                        bestSp = midSp
                        bestLayout = m
                        lo = midPx
                    } else {
                        hi = midPx
                    }
                }

                val topLeft = Offset(
                    x = cx - bestLayout.size.width * 0.5f,
                    y = cy - bestLayout.size.height * 0.5f,
                )
                drawIntoCanvas { canvas ->
                    canvas.save()
                    if (region.style.rotationDeg != 0f) {
                        canvas.translate(cx, cy)
                        canvas.rotate(region.style.rotationDeg)
                        canvas.translate(-cx, -cy)
                    }
                    if (region.style.hasStroke) {
                        drawText(
                            textLayoutResult = bestLayout,
                            color = Color(region.style.strokeArgb),
                            topLeft = topLeft,
                            drawStyle = Stroke(width = (bestSp.value * 0.16f).coerceIn(1.5f, 5f)),
                        )
                    }
                    drawText(
                        textLayoutResult = bestLayout,
                        color = Color(region.style.fgArgb),
                        topLeft = topLeft,
                    )
                    canvas.restore()
                }
            }
        }

        // Pass 2: Discreet floating gloss pills for untouched SFX_DRAWN regions
        if (sfxMode != SfxDisplayMode.HIDDEN) {
            for (region in translation.regions) {
                if (region.hidden || region.kind != RegionKind.SFX_DRAWN || region.forceInpaint) continue
                val gloss = region.sfxGloss?.takeIf(String::isNotBlank)
                    ?: region.translatedText.takeIf(String::isNotBlank)
                    ?: continue
                val interaction = remember(region.id) { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val alphaVal = when (sfxMode) {
                    SfxDisplayMode.DISCREET_NOTE -> 0.86f
                    SfxDisplayMode.ON_HOVER -> if (hovered) 0.95f else 0.18f
                    SfxDisplayMode.HIDDEN -> 0f
                }
                val xPx = (region.textBox.right * wPx - 24f).coerceIn(4f, (wPx - 88f).coerceAtLeast(4f))
                val yPx = (region.textBox.bottom * hPx - 12f).coerceIn(4f, (hPx - 28f).coerceAtLeast(4f))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .hoverable(interaction)
                        .alpha(alphaVal)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xD91A1D24))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = gloss,
                        color = Color(0xFFF6F7FA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
