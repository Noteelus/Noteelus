package com.melanoxy.noteelus.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.PaneFont
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.cascadia_code_regular
import noteelus.composeapp.generated.resources.inter_bold
import noteelus.composeapp.generated.resources.inter_light
import noteelus.composeapp.generated.resources.inter_medium
import noteelus.composeapp.generated.resources.inter_regular
import noteelus.composeapp.generated.resources.inter_semi_bold
import noteelus.composeapp.generated.resources.jetbrains_mono_regular
import noteelus.composeapp.generated.resources.literata_bold
import noteelus.composeapp.generated.resources.literata_medium
import noteelus.composeapp.generated.resources.literata_regular
import noteelus.composeapp.generated.resources.literata_semi_bold
import noteelus.composeapp.generated.resources.nunito_bold
import noteelus.composeapp.generated.resources.nunito_light
import noteelus.composeapp.generated.resources.nunito_regular
import noteelus.composeapp.generated.resources.nunito_semi_bold
import noteelus.composeapp.generated.resources.space_mono_regular
import org.jetbrains.compose.resources.Font

/*

FontWeight.Thin       // W100
FontWeight.ExtraLight // W200
FontWeight.Light      // W300
FontWeight.Normal     // W400
FontWeight.Medium     // W500
FontWeight.SemiBold   // W600
FontWeight.Bold       // W700
FontWeight.ExtraBold  // W800
FontWeight.Black      // W900

*/

// ---- FONT ----

val LocalEditorFont = compositionLocalOf { EditorFont.Mono }
val LocalPaneFont = compositionLocalOf { PaneFont.Inter }

@Composable
fun EditorFontFamily(font: EditorFont = EditorFont.Mono) = FontFamily(
    Font(
        resource = when (font) {
            EditorFont.Mono -> Res.font.jetbrains_mono_regular
            EditorFont.SpaceMono -> Res.font.space_mono_regular
            EditorFont.CascadiaCode -> Res.font.cascadia_code_regular
        },
        weight = FontWeight.Normal,
    ),
)

@Composable
fun NoteeFontFamily(font: PaneFont = PaneFont.Inter) = when (font) {
    PaneFont.Inter -> FontFamily(
        Font(Res.font.inter_light, FontWeight.Light),
        Font(Res.font.inter_regular),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semi_bold, FontWeight.SemiBold),
        Font(Res.font.inter_bold, FontWeight.Bold),
    )
    PaneFont.Literata -> FontFamily(
        Font(Res.font.literata_regular, FontWeight.Normal),
        Font(Res.font.literata_medium, FontWeight.Medium),
        Font(Res.font.literata_semi_bold, FontWeight.SemiBold),
        Font(Res.font.literata_bold, FontWeight.Bold),
    )
    PaneFont.Nunito -> FontFamily(
        Font(Res.font.nunito_light, FontWeight.Light),
        Font(Res.font.nunito_regular, FontWeight.Normal),
        Font(Res.font.nunito_semi_bold, FontWeight.SemiBold),
        Font(Res.font.nunito_bold, FontWeight.Bold),
    )
}


// ---- TYPOGRAPHY ----

// Set of Material typography styles to start with
@Composable
fun Typography() = androidx.compose.material3.Typography(
    bodyLarge = TextStyle(
        fontFamily = NoteeFontFamily(),
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)

// ---- TEXT STYLE ----
@Composable
fun EditorStyle(
    font: EditorFont = EditorFont.Mono,
    lineSpacing: Float = EDITOR_LINE_SPACING_DEFAULT,
) = TextStyle(
    fontSize = DefaultTextSize,
    fontFamily = EditorFontFamily(font),
    fontWeight = FontWeight.SemiBold,
    lineHeight = DefaultTextSize * 1.2 * lineSpacing,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None
    ),
    fontFeatureSettings = pdfFontFeatures(),
)

// The rendered pane's line spacing, as a factor of the spacing it has by default (1.0 outside the pane)
val LocalPaneLineSpacing = compositionLocalOf { EDITOR_LINE_SPACING_DEFAULT }

@Composable
fun NoteeStyle(
    lineSpacing: Float = LocalPaneLineSpacing.current,
    font: PaneFont = LocalPaneFont.current,
) = TextStyle(
    fontSize = DefaultTextSize,
    fontFamily = NoteeFontFamily(font),
    fontWeight = FontWeight.SemiBold,
    lineHeight = DefaultTextSize * 1.2 * lineSpacing,
    fontFeatureSettings = pdfFontFeatures(),
)

// A PDF copies a character only from a glyph that stands for it alone: the glyphs Inter and
// JetBrains Mono swap in by context or join into one, as the raised colon of 10:42 or the arrow
// of ->, stand for none, and would be lost. The note a PDF draws keeps each character's own glyph
@Composable
private fun pdfFontFeatures(): String? = if (LocalDrawsPdf.current) "liga 0, clig 0, calt 0" else null