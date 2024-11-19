package com.melanoxy.noteelus.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.jetbrains_mono_regular
import noteelus.composeapp.generated.resources.roboto_regular
import org.jetbrains.compose.resources.Font

// ---- FONT ----


@Composable
fun EditorFontFamily() = FontFamily(
    Font(
        resource = Res.font.jetbrains_mono_regular,
        weight = FontWeight.Normal
    ),
)

@Composable
fun NoteeFontFamily() = FontFamily(
    Font(
        resource = Res.font.roboto_regular,
        weight = FontWeight.Bold
    )
)


// ---- TYPOGRAPHY ----

// Set of Material typography styles to start with
@Composable
fun Typography() = androidx.compose.material3.Typography(
    bodyLarge = TextStyle(
        fontFamily = NoteeFontFamily(),
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)

// ---- TEXT STYLE ----
@Composable
fun EditorStyle() = TextStyle(
    fontSize = DefaultTextSize,
    fontFamily =  EditorFontFamily(),//FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    lineHeight = DefaultTextSize * 1.2,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None
    )
)