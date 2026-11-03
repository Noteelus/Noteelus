package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.notee.NoteeSpan
import com.melanoxy.noteelus.notee.parseNoteeInline
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor

// A link of the note: underlined, so that it is seen as one
private val linkStyles = TextLinkStyles(
    style = SpanStyle(color = SteelBlueColor, textDecoration = TextDecoration.Underline)
)

// A part of the note as the rendered pane shows it: its marks read into styles. A tap on a link
// opens it through the LocalUriHandler of the pane
internal fun noteeStyledText(text: String): AnnotatedString {
    val inline = parseNoteeInline(text)
    return buildAnnotatedString {
        append(inline.text)
        inline.spans.forEach { span ->
            when (span) {
                is NoteeSpan.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
                is NoteeSpan.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
                is NoteeSpan.Strike -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), span.start, span.end)
                is NoteeSpan.Code -> addStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = SteamyGrayColor), span.start, span.end
                )
                is NoteeSpan.Colored -> addStyle(SpanStyle(color = span.color.tint()), span.start, span.end)
                is NoteeSpan.Link -> addLink(LinkAnnotation.Url(span.url, linkStyles), span.start, span.end)
            }
        }
    }
}

// The tint the toolbar shows for each colour
private fun NoteeColor.tint() = when (this) {
    NoteeColor.Red -> PhoenixRedColor
    NoteeColor.Green -> ForestGreenColor
    NoteeColor.Blue -> ElectricBlueColor
}
