package com.melanoxy.noteelus.feature.pane

import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.utils.staysDownAndStill
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.core.notee.code.utils.highlightSearchText
import com.melanoxy.noteelus.core.notee.code.utils.SearchBarEditorUiState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeInline
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.mayHaveNoteeInlineMarkup
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.designsystem.theme.CanaryYellowColor
import com.melanoxy.noteelus.core.designsystem.theme.parseHexColor
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_hint_unknown_inline_directive
import org.jetbrains.compose.resources.stringResource

// A link of the note: underlined, so that it is seen as one, in the theme's link colour
private fun linkStylesOf(colors: NoteeColors) = TextLinkStyles(
    style = SpanStyle(color = colors.link, textDecoration = TextDecoration.Underline)
)

// The colour behind the text of :hl[text], as a highlighter leaves it
val NoteeHighlightColor = CanaryYellowColor.copy(alpha = 0.4f)

// The tag over the text of a directive whose name Notee 1 does not know, and its name. The text is
// shown plain, underlined with dots by NoteeInlineText
const val NOTEE_UNKNOWN_DIRECTIVE_TAG = "notee-unknown-directive"

// The tag over a chip in place of a value, as #NOM? budjet ?
const val NOTEE_CHIP_TAG = "notee-chip"

internal val LocalPaneSearch = staticCompositionLocalOf<SearchBarEditorUiState?> { null }

// A part of the note as the rendered pane shows it: its marks read into styles. A tap on a link
// opens it through the LocalUriHandler of the pane
// valueOf: what a $name or a ${formula} shows; without it, they show as typed
// colors: the theme's, built outside composition by the pane's ViewModel; light by default
fun noteeStyledText(
    text: String,
    valueOf: ((String) -> NoteeShownValue)? = null,
    colors: NoteeColors = lightNoteeColors(),
): AnnotatedString =
    if (!mayHaveNoteeInlineMarkup(text)) AnnotatedString(text)
    else noteeStyledTextOf(parseNoteeInline(text, valueOf), colors)

// The same, from the text once read
fun noteeStyledTextOf(inline: NoteeInline, colors: NoteeColors): AnnotatedString {
    if (inline.spans.isEmpty()) return AnnotatedString(inline.text)
    val linkStyles = linkStylesOf(colors)
    return buildAnnotatedString {
        append(inline.text)
        inline.spans.forEach { span ->
            when (span) {
                is NoteeSpan.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
                is NoteeSpan.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
                is NoteeSpan.Strike -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), span.start, span.end)
                is NoteeSpan.Code -> addStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = colors.borderSoft), span.start, span.end
                )
                is NoteeSpan.Colored -> addStyle(SpanStyle(color = span.color.tint()), span.start, span.end)
                is NoteeSpan.Highlight -> addStyle(SpanStyle(background = NoteeHighlightColor), span.start, span.end)
                is NoteeSpan.Underline -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), span.start, span.end)
                is NoteeSpan.UnknownDirective -> addStringAnnotation(NOTEE_UNKNOWN_DIRECTIVE_TAG, span.name, span.start, span.end)
                is NoteeSpan.Link -> addLink(LinkAnnotation.Url(span.url, linkStyles), span.start, span.end)
                is NoteeSpan.Value -> if (span.isChip) addChipStyle(span.start, span.end)
            }
        }
    }
}

// A chip in place of a value, red on a pale red: #NOM? budjet ?
private fun AnnotatedString.Builder.addChipStyle(start: Int, end: Int) {
    addStyle(SpanStyle(color = PhoenixRedColor, background = PhoenixRedColor.copy(alpha = 0.12f)), start, end)
    addStringAnnotation(NOTEE_CHIP_TAG, "", start, end)
}

// A chip on its own, as a cell shows it
fun noteeChipText(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    addChipStyle(0, text.length)
}

// The tint the toolbar shows for each colour, which a cell's background is a soft wash of
fun NoteeColor.tint() = when (this) {
    NoteeColor.Red -> PhoenixRedColor
    NoteeColor.Green -> ForestGreenColor
    NoteeColor.Blue -> ElectricBlueColor
    is NoteeColor.Custom -> parseHexColor(hex) ?: PhoenixRedColor
}

// A part of the note with its styles, as noteeStyledText gives it. The text of a directive Notee 1
// does not know is underlined with dots, and a tap on it says so under the text: a newer version of
// Notee wrote it. onTapAt, for a text that can be typed in, gets where in the text a tap fell that no
// link took: a tap, not a long press, which opens the item's menu, nor a drag, which scrolls
@Composable
internal fun NoteeInlineText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onTapAt: ((Int) -> Unit)? = null,
    onTouchLongPress: ((pointerId: PointerId, localPos: Offset, offsetAtDown: Int) -> Boolean)? = null,
    onMouseSelectionPress: ((pointerId: PointerId, localPos: Offset, offsetAtDown: Int, isShift: Boolean) -> Boolean)? = null,
    selectionRange: (() -> TextRange?)? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    remoteCursors: (() -> List<DrawnRemoteCursor>)? = null,
) {
    val unknown = remember(text) { text.getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, text.length) }
    // The name of the directive whose hint is shown, after a tap on its text. A second tap hides it
    var tapped by remember(text) { mutableStateOf<String?>(null) }
    val shown = remember(text) {
        if (unknown.isEmpty()) text else buildAnnotatedString {
            append(text)
            // Styles of its own that change nothing: Material3 draws a link without them in its colours
            unknown.forEach { directive ->
                val onTap = LinkAnnotation.Clickable(directive.item, TextLinkStyles()) {
                    tapped = directive.item.takeIf { it != tapped }
                }
                addLink(onTap, directive.start, directive.end)
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val activeSearch = LocalPaneSearch.current?.activeSearch
    val displayed = if (activeSearch == null || activeSearch.searchText.isBlank()) shown else remember(shown, activeSearch) {
        highlightSearchText(
            baseAnnotatedString = shown,
            searchOptions = activeSearch.searchOptions,
            searchText = activeSearch.searchText,
            theme = activeSearch.theme,
            selectedMatchIndex = -1,
        ).annotatedString
    }

    val dotsColor = Notee.colors.textFaded
    val selectionColor = LocalTextSelectionColors.current.backgroundColor
    val paneSelection = LocalPaneSelection.current
    val menuScope = LocalPaneMenuScope.current
    val paneBlocks = LocalPaneBlocks.current

    val latestOnTapAt by rememberUpdatedState(onTapAt)
    val latestOnTouchLongPress by rememberUpdatedState(onTouchLongPress)
    val latestOnMouseSelectionPress by rememberUpdatedState(onMouseSelectionPress)
    val latestShown by rememberUpdatedState(shown)
    // On touch, long-press directly on text starts cross-block word selection and synchronously
    // suppresses Noteelus's block menu & row drag for this press.
    val touchLongPress = if (onTouchLongPress == null) Modifier else Modifier.pointerInput(paneSelection, menuScope, paneBlocks) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Press) continue
                if (event.changes.count { it.pressed } != 1) continue
                val down = event.changes.firstOrNull { it.pressed } ?: continue
                if (down.type != PointerType.Touch) continue
                if (paneSelection?.hasAnySelection == true) {
                    menuScope?.menus?.suppressedDown = down.uptimeMillis
                    paneBlocks?.menus?.suppressedDown = down.uptimeMillis
                    continue
                }
                if (isPointOnLink(layout, latestShown, down.position)) continue
                menuScope?.menus?.suppressedDown = down.uptimeMillis
                paneBlocks?.menus?.suppressedDown = down.uptimeMillis
                if (!staysDownAndStill(down)) continue
                val at = if (latestShown.isEmpty()) 0 else layout?.getOffsetForPosition(down.position) ?: continue
                if (isPointOnLink(layout, latestShown, down.position)) continue
                latestOnTouchLongPress?.invoke(down.id, down.position, at)
            }
        }
    }
    // The whole width takes a tap, so that one after the end of a line puts the caret there
    val taps = if (onTapAt == null && onMouseSelectionPress == null) Modifier else Modifier.fillMaxWidth().pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture
            val isMouse = down.type == PointerType.Mouse
            val isShift = isMouse && currentEvent.keyboardModifiers.isShiftPressed
            if (isMouse && latestOnMouseSelectionPress != null) {
                val downAt = if (latestShown.isEmpty()) 0 else layout?.getOffsetForPosition(down.position) ?: 0
                if (isShift) menuScope?.menus?.suppressedDown = down.uptimeMillis
                val handled = latestOnMouseSelectionPress?.invoke(down.id, down.position, downAt, isShift) == true
                if (handled && isShift) {
                    waitForUpOrCancellation()
                    return@awaitEachGesture
                }
            }
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if (paneSelection?.isDraggingSelection == true || paneSelection?.isDraggingTouchHandle == true) return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) return@awaitEachGesture
            val at = if (latestShown.isEmpty()) 0 else layout?.getOffsetForPosition(up.position) ?: return@awaitEachGesture
            if (isPointOnLink(layout, latestShown, up.position)) return@awaitEachGesture
            if (latestOnTapAt != null) {
                paneSelection?.clear()
                latestOnTapAt?.invoke(at)
            }
        }
    }

    // The text is at the top left of the column: a tap there falls at the same place in the text
    Column(
        modifier = modifier
            .then(
                if (selectionRange == null) Modifier else Modifier.drawBehind {
                    val range = selectionRange() ?: return@drawBehind
                    val laidOut = layout
                    if (range.min < range.max && laidOut != null) {
                        val maxLen = laidOut.layoutInput.text.length
                        val start = range.min.coerceIn(0, maxLen)
                        val end = range.max.coerceIn(start, maxLen)
                        if (start < end) {
                            drawPath(laidOut.getPathForRange(start, end), selectionColor)
                        }
                    } else if (latestShown.isEmpty()) {
                        drawRect(selectionColor, topLeft = Offset.Zero, size = Size(6.dp.toPx(), size.height))
                    }
                }
            )
            .then(touchLongPress)
            .then(taps)
    ) {
        Text(
            modifier = Modifier
                .drawBehind {
                    layout?.let { laidOut ->
                        drawDotsUnder(laidOut, unknown, dotsColor)
                        remoteCursors?.invoke()?.let { cursors ->
                            drawRemoteCursorSelections(laidOut, cursors)
                        }
                    }
                }
                .then(
                    if (remoteCursors == null) Modifier
                    else Modifier.drawWithContent {
                        drawContent()
                        val cursors = remoteCursors.invoke()
                        if (cursors.isNotEmpty()) {
                            drawRemoteCursorCarets(layout, cursors)
                        }
                    }
                ),
            text = displayed,
            style = style,
            onTextLayout = { layout = it; onTextLayout(it) },
        )
        tapped?.let { name ->
            Text(
                text = stringResource(Res.string.composition_hint_unknown_inline_directive, name),
                style = NoteeStyle().copy(
                    color = Notee.colors.textFaded,
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }
    }
}

private fun isPointOnLink(layout: TextLayoutResult?, shown: AnnotatedString, pos: Offset): Boolean {
    val laidOut = layout ?: return false
    if (shown.isEmpty()) return false
    val at = laidOut.getOffsetForPosition(pos).coerceIn(0, shown.length)
    val candidates = buildList {
        if (at < shown.length) addAll(shown.getLinkAnnotations(at, at + 1))
        if (at > 0) addAll(shown.getLinkAnnotations(at - 1, at))
    }
    val maxLen = laidOut.layoutInput.text.length
    return candidates.any { link ->
        val start = link.start.coerceIn(0, maxLen)
        val end = link.end.coerceIn(start, maxLen)
        (start until end).any { i -> laidOut.getBoundingBox(i).inflate(2f).contains(pos) }
    }
}

// A line of dots just under each of these parts of the text, on each line it runs over
internal fun DrawScope.drawDotsUnder(
    layout: TextLayoutResult,
    parts: List<AnnotatedString.Range<String>>,
    dotsColor: Color,
) {
    val dots = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 2.dp.toPx()))
    parts.forEach { part ->
        for (line in layout.getLineForOffset(part.start)..layout.getLineForOffset(part.end - 1)) {
            val start = maxOf(part.start, layout.getLineStart(line))
            val end = minOf(part.end, layout.getLineEnd(line, visibleEnd = true))
            if (start >= end) continue
            val y = layout.getLineBaseline(line) + 2.dp.toPx()
            drawLine(
                color = dotsColor,
                start = Offset(layout.getBoundingBox(start).left, y),
                end = Offset(layout.getBoundingBox(end - 1).right, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dots
            )
        }
    }
}
