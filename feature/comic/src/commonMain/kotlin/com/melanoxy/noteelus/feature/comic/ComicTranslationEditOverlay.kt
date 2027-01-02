package com.melanoxy.noteelus.feature.comic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.comic_tr_edit_add_hint
import com.melanoxy.noteelus.core.resources.comic_tr_edit_done
import com.melanoxy.noteelus.core.resources.comic_tr_edit_hide
import com.melanoxy.noteelus.core.resources.comic_tr_edit_inpaint_sfx
import com.melanoxy.noteelus.core.resources.comic_tr_edit_save
import com.melanoxy.noteelus.core.resources.comic_tr_edit_show
import com.melanoxy.noteelus.core.resources.comic_tr_edit_title
import com.melanoxy.noteelus.data.comictranslation.ComicPageTranslation
import com.melanoxy.noteelus.data.comictranslation.NormRect
import com.melanoxy.noteelus.data.comictranslation.RegionKind
import com.melanoxy.noteelus.data.comictranslation.RegionStyle
import com.melanoxy.noteelus.data.comictranslation.TranslatedRegion
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive Phase-2 inline retouch overlay for a translated comic page.
 * Allows selecting any detected region to edit its text/gloss, toggle visibility, trigger
 * 1-click LaMa inpainting on a drawn SFX, move a region, or drag-create a brand new manual box.
 * All edited regions are marked `userEdited = true` so future re-translations preserve them.
 */
@Composable
internal fun ComicTranslationEditOverlay(
    page: ComicPageTranslation,
    onSavePage: (ComicPageTranslation) -> Unit,
    onForceInpaintSfx: (regionId: String) -> Unit,
    onExitEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedRegionId by remember(page.pageIndex) { mutableStateOf<String?>(null) }
    var draftStart by remember { mutableStateOf<Offset?>(null) }
    var draftEnd by remember { mutableStateOf<Offset?>(null) }

    val selected = page.regions.firstOrNull { it.id == selectedRegionId }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(page.pageIndex, page.regions.size) {
                detectDragGestures(
                    onDragStart = { start ->
                        draftStart = start
                        draftEnd = start
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        draftEnd = change.position
                    },
                    onDragEnd = {
                        val s = draftStart
                        val e = draftEnd
                        draftStart = null
                        draftEnd = null
                        if (s != null && e != null && size.width > 0 && size.height > 0) {
                            val left = min(s.x, e.x) / size.width
                            val top = min(s.y, e.y) / size.height
                            val right = max(s.x, e.x) / size.width
                            val bottom = max(s.y, e.y) / size.height
                            if (right - left > 0.04f && bottom - top > 0.025f) {
                                val newId = "m${page.regions.size.toString().padStart(2, '0')}"
                                val rect = NormRect(left, top, right, bottom).clamped()
                                val newRegion = TranslatedRegion(
                                    id = newId,
                                    kind = RegionKind.SPEECH_BUBBLE,
                                    bubblePolygon = rect.toPolygon(),
                                    textBox = rect,
                                    style = RegionStyle(),
                                    sourceText = "",
                                    translatedText = "…",
                                    userEdited = true,
                                )
                                onSavePage(page.copy(regions = page.regions + newRegion))
                                selectedRegionId = newId
                            }
                        }
                    },
                    onDragCancel = {
                        draftStart = null
                        draftEnd = null
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Draw selectable outlines for all regions
        for (region in page.regions) {
            val isSel = region.id == selectedRegionId
            val borderColor = when {
                isSel -> Notee.colors.accent
                region.hidden -> Color(0x999E9E9E)
                region.kind == RegionKind.SFX_DRAWN && !region.forceInpaint -> Color(0xFFFFB74D)
                else -> Color(0xFF4FC3F7)
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (region.textBox.left * wPx).roundToInt(),
                            (region.textBox.top * hPx).roundToInt(),
                        )
                    }
                    .size(
                        width = with(androidx.compose.ui.platform.LocalDensity.current) {
                            (region.textBox.width * wPx).toDp()
                        },
                        height = with(androidx.compose.ui.platform.LocalDensity.current) {
                            (region.textBox.height * hPx).toDp()
                        },
                    )
                    .border(if (isSel) 2.dp else 1.dp, borderColor, RoundedCornerShape(4.dp))
                    .background(borderColor.copy(alpha = if (isSel) 0.14f else 0.06f))
                    .clickable { selectedRegionId = region.id },
            )
        }

        // Top mini hint + Done pill
        Surface(
            color = Color(0xE615181F),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${stringResource(Res.string.comic_tr_edit_title)} · ${stringResource(Res.string.comic_tr_edit_add_hint)}",
                    style = NoteeStyle().copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.88f)),
                )
                Text(
                    text = stringResource(Res.string.comic_tr_edit_done),
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.accent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onExitEdit)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        // Floating inline region editor card
        if (selected != null) {
            var draftText by remember(selected.id, selected.translatedText, selected.sfxGloss) {
                mutableStateOf(
                    if (selected.kind == RegionKind.SFX_DRAWN && !selected.forceInpaint) {
                        selected.sfxGloss ?: selected.translatedText
                    } else selected.translatedText,
                )
            }
            Surface(
                color = Color(0xF0181C24),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
                    .widthIn(min = 260.dp, max = 420.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${selected.id} · ${selected.kind.name}",
                        style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.65f)),
                    )
                    BasicTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        cursorBrush = SolidColor(Notee.colors.accent),
                        textStyle = NoteeStyle().copy(fontSize = 14.sp, color = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(10.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected.kind == RegionKind.SFX_DRAWN && !selected.forceInpaint) {
                            Text(
                                text = stringResource(Res.string.comic_tr_edit_inpaint_sfx),
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFFFFB74D)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onForceInpaintSfx(selected.id) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                        Text(
                            text = stringResource(if (selected.hidden) Res.string.comic_tr_edit_show else Res.string.comic_tr_edit_hide),
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    val updated = page.regions.map { r ->
                                        if (r.id == selected.id) r.copy(hidden = !r.hidden, userEdited = true) else r
                                    }
                                    onSavePage(page.copy(regions = updated))
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                        Surface(
                            color = Notee.colors.accent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val updated = page.regions.map { r ->
                                    if (r.id == selected.id) {
                                        if (r.kind == RegionKind.SFX_DRAWN && !r.forceInpaint) {
                                            r.copy(sfxGloss = draftText, translatedText = draftText, userEdited = true)
                                        } else {
                                            r.copy(translatedText = draftText, userEdited = true)
                                        }
                                    } else r
                                }
                                onSavePage(page.copy(regions = updated))
                                selectedRegionId = null
                            },
                        ) {
                            Text(
                                text = stringResource(Res.string.comic_tr_edit_save),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
