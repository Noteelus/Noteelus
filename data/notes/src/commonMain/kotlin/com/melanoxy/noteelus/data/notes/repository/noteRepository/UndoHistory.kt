package com.melanoxy.noteelus.data.notes.repository.noteRepository

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration.Companion.seconds

private const val MAX_UNDO_STEPS = 200
private val PAUSE_BETWEEN_STEPS = 1.seconds

// What an edit is to Annuler
enum class EditKind {
    Step, // a step of its own: a toolbar action, a replace, a box ticked in the rendered pane
    EditorKeys, // keys typed in the editor: those close together make one step
    FieldKeys, // keys typed in a field of the rendered pane, the same way
}

// The steps Annuler and Rétablir go through in the open note. Each one is the note as it was, with
// its cursor: text and cursor only, the colours are made again when it comes back
data class UndoHistory(
    val undoSteps: List<TextFieldValue> = emptyList(), // before each step, the latest last
    val redoSteps: List<TextFieldValue> = emptyList(), // before each undo, the latest last
    val openKeys: EditKind? = null, // keys of this kind still join the latest step...
    val lastKeyAt: ComparableTimeMark? = null, // ...until a pause after the last one
    // The burst of keys of the rendered pane that the latest step is, whatever its keys and pauses
    val openBurst: Any? = null,
) {
    val canUndo: Boolean get() = undoSteps.isNotEmpty()
    val canRedo: Boolean get() = redoSteps.isNotEmpty()

    // A new step, unless a key joins the one being typed. A cursor that moves starts the next
    // step but keeps what can be redone: on desktop the field drops its selection on a click
    // on Rétablir, before the click comes
    // A burst of the pane is one step: it is written again against its start at each key, so that a
    // key can change more than one character, as a typed $ that gets its \ with the next letter
    fun after(before: TextFieldValue, after: TextFieldValue, kind: EditKind, now: ComparableTimeMark, burst: Any? = null): UndoHistory {
        if (after.text == before.text) {
            return if (after.selection == before.selection) this else copy(openKeys = null, lastKeyAt = null)
        }
        if (burst != null) {
            if (burst === openBurst) return this
            return UndoHistory(undoSteps = (undoSteps + before.withoutColours()).takeLast(MAX_UNDO_STEPS), openBurst = burst)
        }
        val isAKey = kind != EditKind.Step && isOneKey(before.text, after.text)
        val joinsTheLatestStep = isAKey && kind == openKeys &&
            lastKeyAt != null && now - lastKeyAt < PAUSE_BETWEEN_STEPS
        if (joinsTheLatestStep) return copy(lastKeyAt = now)

        return UndoHistory(
            undoSteps = (undoSteps + before.withoutColours()).takeLast(MAX_UNDO_STEPS),
            openKeys = kind.takeIf { isAKey },
            lastKeyAt = now.takeIf { isAKey },
        )
    }

    // The steps from the from-th on, once the note now is tidied: each is tidied as the note is, and
    // one that shows the same as the one after it goes, since Annuler would show nothing new there.
    // Nothing is left to redo. The pane tidies so the empty lines it wrote under a note's last block
    // once the caret has left them, which show nothing there (docs/design/pane-enter.md)
    fun tidied(from: Int, now: String, tidy: (String) -> String, showsTheSame: (String, String) -> Boolean): UndoHistory {
        val start = from.coerceIn(0, undoSteps.size)
        val steps = undoSteps.drop(start).map { step ->
            val text = tidy(step.text)
            if (text == step.text) step else TextFieldValue(text, TextRange(step.selection.start.coerceAtMost(text.length), step.selection.end.coerceAtMost(text.length)))
        }
        val kept = undoSteps.take(start) + steps.filterIndexed { index, step -> !showsTheSame(step.text, steps.getOrNull(index + 1)?.text ?: now) }
        return UndoHistory(undoSteps = kept)
    }

    // The note before the latest step, and what is left. Null with nothing to undo
    fun undo(current: TextFieldValue): Pair<TextFieldValue, UndoHistory>? {
        val step = undoSteps.lastOrNull() ?: return null
        return step to UndoHistory(undoSteps = undoSteps.dropLast(1), redoSteps = redoSteps + current.withoutColours())
    }

    // The note as it was before the latest undo, and what is left. Null with nothing to redo
    fun redo(current: TextFieldValue): Pair<TextFieldValue, UndoHistory>? {
        val step = redoSteps.lastOrNull() ?: return null
        return step to UndoHistory(undoSteps = undoSteps + current.withoutColours(), redoSteps = redoSteps.dropLast(1))
    }
}

private fun TextFieldValue.withoutColours() = TextFieldValue(text, selection)

// A key types or deletes one character. A paste, a cut or a selection typed over changes more at
// once, and is a step of its own
private fun isOneKey(before: String, after: String): Boolean {
    var start = 0
    while (start < before.length && start < after.length && before[start] == after[start]) start++
    var end = 0
    while (end < before.length - start && end < after.length - start &&
        before[before.length - 1 - end] == after[after.length - 1 - end]
    ) end++
    return before.length - start - end <= 1 && after.length - start - end <= 1
}
