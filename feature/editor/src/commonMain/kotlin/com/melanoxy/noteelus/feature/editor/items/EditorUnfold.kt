package com.melanoxy.noteelus.feature.editor.items

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltipLook
import com.melanoxy.noteelus.core.designsystem.components.TooltipCard
import com.melanoxy.noteelus.core.designsystem.components.TooltipPlacement
import com.melanoxy.noteelus.core.notee.NoteeFold
import com.melanoxy.noteelus.core.notee.NoteeFoldKind
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.noteeUnfoldedCaret
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.editor_fold_click_hint
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// A click or a tap on a folded identifier shows it again, that one alone (the owner's « 1-a », 14
// November): the {suivi} of a ::note line, the (concert.mp4) of a file's line. The caret lands on the
// character under the pointer, as far as the identifier allows. Moving the caret onto it with a key,
// a click beside it or typing next to it shows nothing: only the click does. A double click selects
// the whole identifier, which can then be copied. Over a fold the pointer is a hand and, at rest, a
// tooltip says what a click does; a phone has neither

// The fold under a pointer, in the text it was found in: where the caret goes once it shows again,
// and where it is drawn, in the text's own place
internal class EditorFoldHit(val text: String, val fold: NoteeFold, val caret: Int, val rect: Rect)

// The fold whose text is under the pointer, at in the text's place: the name and the } of a link,
// the ( the name and the ) of a file. Read only from the folds of the pointer's line
internal fun editorFoldHitAt(layout: TextLayoutResult, shown: NoteeShownText, text: String, folds: List<NoteeFold>, at: Offset): EditorFoldHit? {
    val shownText = layout.layoutInput.text.text
    if (folds.isEmpty() || shownText != shown.text || at.y < 0f || at.y >= layout.size.height) return null
    val line = layout.getLineForVerticalPosition(at.y)
    val lineStart = layout.getLineStart(line)
    val lineEnd = layout.getLineEnd(line)
    val noteLineStart = shown.toNote(lineStart)
    val noteLineEnd = shown.toNote(lineEnd)
    for (fold in folds) {
        if (fold.areaStart > noteLineEnd) break
        if (fold.shown.isEmpty() || fold.end < noteLineStart) continue
        // What the fold shows ends where the caret after it is drawn
        val end = shown.toShown(fold.end)
        val foldStart = end - fold.shown.length
        if (foldStart < 0 || !shownText.regionMatches(foldStart, fold.shown, 0, fold.shown.length)) continue
        val from = if (fold.areaStart < fold.start) shown.toShown(fold.areaStart) else foldStart
        if (end <= lineStart || from >= lineEnd) continue
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var isUnder = false
        for (index in maxOf(from, lineStart) until minOf(end, lineEnd)) {
            val box = layout.getBoundingBox(index)
            left = minOf(left, box.left)
            right = maxOf(right, box.right)
            if (at.x >= box.left && at.x < box.right) isUnder = true
        }
        if (!isUnder) continue
        val place = layout.getOffsetForPosition(at).coerceIn(from, end)
        val caret = if (place < foldStart) shown.toNote(place).coerceIn(fold.areaStart + 1, fold.end - 1) else noteeUnfoldedCaret(fold, place - foldStart)
        return EditorFoldHit(text, fold, caret, Rect(left, layout.getLineTop(line), right, layout.getLineBottom(line)))
    }
    return null
}

// What the pointer over the editor reads and does, as now
internal class EditorFoldInput {
    var hitAt: (Offset) -> EditorFoldHit? = { null }
    var onTap: (EditorFoldHit) -> Unit = {}
    var onDoubleTap: (EditorFoldHit) -> Unit = {}
    var onHover: (EditorFoldHit?) -> Unit = {}
}

// A tap on a fold: a press and a release in place, before a long press, with no key held and the
// main button. Seen after the field took it, never taken from it: the field puts the caret first, the
// tap then shows the identifier and puts the caret in it. A long press keeps the system's selection;
// a drag selects as before
internal fun Modifier.editorFoldClicks(input: EditorFoldInput): Modifier = pointerInput(input) {
    awaitPointerEventScope {
        var downAt: Offset? = null
        var downTime = 0L
        var downHit: EditorFoldHit? = null
        var isMoved = false
        var isSecond = false
        var lastTap: EditorFoldHit? = null
        var lastTapTime = 0L
        var lastTapAt = Offset.Zero
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull() ?: continue
            val isMouse = change.type == PointerType.Mouse
            when (event.type) {
                PointerEventType.Press -> {
                    input.onHover(null)
                    val keys = event.keyboardModifiers
                    val isPlain = event.changes.size == 1 && (!isMouse || event.buttons.isPrimaryPressed) &&
                        !keys.isShiftPressed && !keys.isCtrlPressed && !keys.isMetaPressed && !keys.isAltPressed
                    downAt = change.position.takeIf { isPlain }
                    downTime = change.uptimeMillis
                    isMoved = false
                    // The second click of a double click on the identifier just shown again
                    isSecond = isPlain && lastTap != null && change.uptimeMillis - lastTapTime < viewConfiguration.doubleTapTimeoutMillis &&
                        (change.position - lastTapAt).getDistance() < viewConfiguration.touchSlop
                    downHit = if (isPlain) input.hitAt(change.position) else null
                }
                PointerEventType.Move -> {
                    val start = downAt
                    if (start != null && change.pressed) {
                        if ((change.position - start).getDistance() > viewConfiguration.touchSlop) isMoved = true
                    } else if (isMouse && !change.pressed) input.onHover(input.hitAt(change.position))
                }
                PointerEventType.Enter -> if (isMouse && !change.pressed) input.onHover(input.hitAt(change.position))
                PointerEventType.Exit -> input.onHover(null)
                PointerEventType.Release -> {
                    val isTap = downAt != null && !isMoved && change.uptimeMillis - downTime < viewConfiguration.longPressTimeoutMillis
                    val first = lastTap
                    val hit = downHit
                    lastTap = null
                    when {
                        // A double click, as the system counts one: the identifier whole. Read from the
                        // clicks alone: when both come before a frame, the field's own double click
                        // meets the fold still folded and selects nothing
                        isTap && isSecond && first != null -> input.onDoubleTap(first)
                        isTap && hit != null -> {
                            input.onTap(hit)
                            lastTap = hit
                            lastTapTime = change.uptimeMillis
                            lastTapAt = change.position
                        }
                    }
                    downAt = null
                    downHit = null
                }
            }
        }
    }
}

// « Cliquer pour voir l'identifiant », under the fold the pointer rests on, as the app's tooltips:
// after half a second, gone at once when it leaves or presses. startX is where the text starts in
// the editor, after the line numbers
@Composable
internal fun EditorFoldTooltip(hit: EditorFoldHit, startX: Float) {
    val shown = remember(hit) { MutableTransitionState(false) }
    LaunchedEffect(hit) {
        delay(NoteeTooltipLook.DelayMillis)
        shown.targetState = true
    }
    val density = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset((startX + hit.rect.left).roundToInt(), hit.rect.top.roundToInt()) }
            .size(with(density) { hit.rect.width.toDp() }, with(density) { hit.rect.height.toDp() })
    ) {
        if (shown.currentState || shown.targetState) {
            val gap = with(density) { NoteeTooltipLook.Gap.roundToPx() }
            val margin = with(density) { NoteeTooltipLook.WindowMargin.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap, margin) { TooltipPlacement(gap, margin) },
                properties = PopupProperties(focusable = false),
            ) {
                AnimatedVisibility(visibleState = shown, enter = fadeIn(tween(NoteeTooltipLook.FadeMillis)), exit = fadeOut(tween(0))) {
                    val tooltip = hit.fold.tooltip
                    val label = when {
                        tooltip != null -> tooltip
                        hit.fold.kind == NoteeFoldKind.TableUrl -> {
                            val target = hit.text.substring(hit.fold.idStart, hit.fold.idEnd)
                            if (target.length <= 72) target else target.take(71) + "…"
                        }
                        else -> stringResource(Res.string.editor_fold_click_hint)
                    }
                    TooltipCard(label, null)
                }
            }
        }
    }
}
