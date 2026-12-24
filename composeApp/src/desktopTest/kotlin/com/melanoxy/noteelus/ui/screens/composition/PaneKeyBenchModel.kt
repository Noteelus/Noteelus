package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.ASCII_PUNCTUATION
import com.melanoxy.noteelus.core.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.core.notee.NOTEE_CONTAINER_DIRECTIVES
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteeInline
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isUnknownNoteeComponent
import com.melanoxy.noteelus.core.notee.noteeCaptionText
import com.melanoxy.noteelus.core.notee.noteeCaptionWrite
import com.melanoxy.noteelus.core.notee.noteeCellText
import com.melanoxy.noteelus.core.notee.noteeCellWrite
import com.melanoxy.noteelus.core.notee.noteeGraphKindOf
import com.melanoxy.noteelus.core.notee.noteeKeepsItsBlocks
import com.melanoxy.noteelus.core.notee.noteeLineEndOf
import com.melanoxy.noteelus.core.notee.noteePaneTextEditOf
import com.melanoxy.noteelus.core.notee.noteeSourceEditOf
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeCallout
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.tableOf
import com.melanoxy.noteelus.core.notee.withNoteeLineEnds
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.feature.editor.composition.NoteeShownValues
import com.melanoxy.noteelus.feature.editor.composition.NoteeValueWords
import com.melanoxy.noteelus.feature.editor.composition.noteeEditableText
import com.melanoxy.noteelus.feature.pane.NOTEE_ATOMIC_TAG
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownTextEditor
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.currentBlockOf
import com.melanoxy.noteelus.feature.pane.noteePaneBlockOf
import com.melanoxy.noteelus.feature.pane.typed

internal enum class BenchKind(val label: String) {
    Paragraph("Paragraph"),
    Title("Title"),
    Quote("Quote"),
    CalloutTitle("CalloutTitle"),
    CalloutBody("CalloutBody"),
    ListBullet("ListBullet"),
    ListNumbered("ListNumbered"),
    ListCheckbox("ListCheckbox"),
    DetailsLabel("DetailsLabel"),
    Code("Code"),
    TableHeader("TableHeader"),
    TableCell("TableCell"),
    TableCaption("TableCaption"),
}

internal enum class BenchKey(val label: String, val isPhone: Boolean = false, val isNavigation: Boolean = false) {
    Backspace("Backspace"),
    Delete("Delete"),
    Letter("Letter"),
    Punct("Punct"),
    Paste2("Paste2"),
    Cut1("Cut1"),
    Replace("Replace"),
    Left("Left", isNavigation = true),
    Right("Right", isNavigation = true),
    Composing("Composing", isPhone = true),
    Commit("Commit", isPhone = true),
    Autocorrect("Autocorrect", isPhone = true),
    DeleteSurrounding("DeleteSurrounding", isPhone = true),
}

internal enum class HoleClass(val label: String) {
    Ok("ok"),
    Refused("refused"),
    RawMark("rawmark"),
    Wrong("wrong"),
    Exception("exception"),
    Stale("stale"),
    PaneDiffers("pane-differs"),
}

internal enum class MarkAtCaret(val label: String) {
    Plain("Plain"),
    Bold("Bold"),
    Italic("Italic"),
    Strike("Strike"),
    InlineCode("InlineCode"),
    Style("Style"),
    Link("Link"),
    Value("Value"),
    Chip("Chip"),
    CodeBlock("CodeBlock"),
    TableSource("TableSource"),
}

internal val BENCH_PUNCT_CHARS: List<String> = listOf(
    "*", "_", "~", "[", "]", "(", ")", "#", ">", "-", "$", "`", "\\", "{", "}", "|", ":"
)

internal data class BenchExpectation(
    val text: String,
    val caret: Int,
    val composition: TextRange? = null,
    val autocorrectStart: Int = -1,
    val autocorrectReplacement: String = "",
)

internal data class BenchHoleExample(
    val noteName: String,
    val kind: BenchKind,
    val key: BenchKey,
    val holeClass: HoleClass,
    val punct: String,
    val caret: Int,
    val markAtCaret: MarkAtCaret,
    val sourceBefore: String,
    val shownBefore: String,
    val expectedText: String,
    val actualText: String,
    val expectedCaret: Int,
    val actualCaret: Int,
    val shape: String,
)

internal data class BenchCellCounts(
    val plays: Int = 0,
    val holes: Int = 0,
    val refused: Int = 0,
    val rawMark: Int = 0,
    val wrong: Int = 0,
    val exception: Int = 0,
    val stale: Int = 0,
) {
    fun plus(holeClass: HoleClass): BenchCellCounts = when (holeClass) {
        HoleClass.Ok -> copy(plays = plays + 1)
        HoleClass.Refused -> copy(plays = plays + 1, holes = holes + 1, refused = refused + 1)
        HoleClass.RawMark -> copy(plays = plays + 1, holes = holes + 1, rawMark = rawMark + 1)
        HoleClass.Wrong -> copy(plays = plays + 1, holes = holes + 1, wrong = wrong + 1)
        HoleClass.Exception -> copy(plays = plays + 1, holes = holes + 1, exception = exception + 1)
        HoleClass.Stale -> copy(plays = plays + 1, holes = holes + 1, stale = stale + 1)
        HoleClass.PaneDiffers -> copy(plays = plays + 1, holes = holes + 1)
    }

    fun merge(other: BenchCellCounts) = BenchCellCounts(
        plays = plays + other.plays,
        holes = holes + other.holes,
        refused = refused + other.refused,
        rawMark = rawMark + other.rawMark,
        wrong = wrong + other.wrong,
        exception = exception + other.exception,
        stale = stale + other.stale,
    )
}

internal data class BenchSampledTargetPlay(
    val noteName: String,
    val kind: BenchKind,
    val key: BenchKey,
    val punct: String,
    val blockStart: Int,
    val targetSource: String,
    val shownBefore: String,
    val caret: Int,
    val pureClass: HoleClass,
    val expectedText: String,
    val expectedCaret: Int,
    val occurrenceInNote: Int,
)

internal data class BenchRunResult(
    val totalPlays: Int,
    val totalHoles: Int,
    val staleCount: Int,
    val targetCount: Int,
    val totalCarets: Int,
    val sampledCarets: Int,
    val countsByCell: Map<Pair<BenchKey, BenchKind>, BenchCellCounts>,
    val countsByClass: Map<HoleClass, Int>,
    val countsByMark: Map<Pair<MarkAtCaret, BenchKey>, BenchCellCounts>,
    val holes: List<BenchHoleExample>,
    val samplesForRealPane: List<BenchSampledTargetPlay>,
)

internal fun benchValuesOf(note: String, words: NoteeValueWords): (String) -> NoteeShownValue {
    val values = noteeValuesOf(parseNoteeBlocks(note))
    val shown = NoteeShownValues(values, words)
    return shown::of
}

private fun atomicSpansOf(shown: AnnotatedString): List<Pair<Int, Int>> =
    shown.getStringAnnotations(NOTEE_ATOMIC_TAG, 0, shown.length)
        .map { it.start to it.end }
        .sortedBy { it.first }

private fun atomicEndingAt(atomics: List<Pair<Int, Int>>, caret: Int): Pair<Int, Int>? =
    atomics.firstOrNull { it.second == caret }

private fun atomicStartingAt(atomics: List<Pair<Int, Int>>, caret: Int): Pair<Int, Int>? =
    atomics.firstOrNull { it.first == caret }

private fun charLenBefore(text: String, offset: Int): Int {
    if (offset <= 0) return 0
    return if (offset >= 2 && text[offset - 1].isLowSurrogate() && text[offset - 2].isHighSurrogate()) 2 else 1
}

private fun charLenAfter(text: String, offset: Int): Int {
    if (offset >= text.length) return 0
    return if (offset + 1 < text.length && text[offset].isHighSurrogate() && text[offset + 1].isLowSurrogate()) 2 else 1
}

internal fun benchNonAtomicCarets(shown: AnnotatedString): List<Int> {
    val text = shown.text
    val atomics = atomicSpansOf(shown)
    val result = ArrayList<Int>(text.length + 1)
    for (pos in 0..text.length) {
        if (pos in 1 until text.length && text[pos - 1].isHighSurrogate() && text[pos].isLowSurrogate()) continue
        if (atomics.any { (start, end) -> pos in (start + 1) until end }) continue
        result += pos
    }
    return result
}

internal fun BenchKind.isListItem() = this == BenchKind.ListBullet || this == BenchKind.ListNumbered || this == BenchKind.ListCheckbox

// The text of an item cannot start with a space (the parser skips the spaces after its mark), so the
// key that would leave one there takes it too: the text without it, the caret moved back by as many
internal fun BenchExpectation.withoutLeadingSpaces(): BenchExpectation {
    val spaces = text.length - text.trimStart { it == ' ' || it == '\t' }.length
    if (spaces == 0 || composition != null) return this
    return copy(text = text.substring(spaces), caret = maxOf(0, caret - spaces))
}

internal fun benchExpectedEdit(
    shown: AnnotatedString,
    caret: Int,
    key: BenchKey,
    punct: String = "",
): BenchExpectation? {
    val text = shown.text
    val atomics = atomicSpansOf(shown)
    return when (key) {
        BenchKey.Backspace -> {
            if (caret <= 0) return null
            val atomic = atomicEndingAt(atomics, caret)
            val start = atomic?.first ?: (caret - charLenBefore(text, caret))
            BenchExpectation(text.removeRange(start, caret), start)
        }
        BenchKey.Delete -> {
            if (caret >= text.length) return null
            val atomic = atomicStartingAt(atomics, caret)
            val end = atomic?.second ?: (caret + charLenAfter(text, caret))
            BenchExpectation(text.removeRange(caret, end), caret)
        }
        BenchKey.Letter -> BenchExpectation(
            text.substring(0, caret) + "x" + text.substring(caret),
            caret + 1,
        )
        BenchKey.Punct -> {
            require(punct.isNotEmpty()) { "Punct key requires punct string" }
            BenchExpectation(
                text.substring(0, caret) + punct + text.substring(caret),
                caret + punct.length,
            )
        }
        BenchKey.Paste2 -> BenchExpectation(
            text.substring(0, caret) + "xy" + text.substring(caret),
            caret + 2,
        )
        BenchKey.Cut1 -> {
            if (caret >= text.length) return null
            val atomic = atomicStartingAt(atomics, caret)
            val end = atomic?.second ?: (caret + charLenAfter(text, caret))
            BenchExpectation(text.removeRange(caret, end), caret)
        }
        BenchKey.Replace -> {
            if (caret >= text.length) return null
            val atomic = atomicStartingAt(atomics, caret)
            val end = atomic?.second ?: (caret + charLenAfter(text, caret))
            val replaced = text.substring(caret, end)
            val insert = if (replaced == "ab") "cd" else "ab"
            BenchExpectation(text.replaceRange(caret, end, insert), caret + insert.length)
        }
        BenchKey.Left -> {
            if (caret <= 0) return null
            val atomic = atomicEndingAt(atomics, caret)
            val next = atomic?.first ?: (caret - charLenBefore(text, caret))
            BenchExpectation(text, next)
        }
        BenchKey.Right -> {
            if (caret >= text.length) return null
            val atomic = atomicStartingAt(atomics, caret)
            val next = atomic?.second ?: (caret + charLenAfter(text, caret))
            BenchExpectation(text, next)
        }
        BenchKey.Composing -> BenchExpectation(
            text = text.substring(0, caret) + "ab" + text.substring(caret),
            caret = caret + 2,
            composition = TextRange(caret, caret + 2),
        )
        BenchKey.Commit -> BenchExpectation(
            text = text.substring(0, caret) + "bon" + text.substring(caret),
            caret = caret + 3,
            composition = null,
        )
        BenchKey.Autocorrect -> {
            if (caret <= 0 || atomicEndingAt(atomics, caret) != null) return null
            var wStart = caret
            var taken = 0
            while (wStart > 0 && taken < 3) {
                if (atomicEndingAt(atomics, wStart) != null) break
                val step = charLenBefore(text, wStart)
                val ch = text[wStart - 1]
                if (!ch.isLetterOrDigit()) break
                wStart -= step
                taken++
            }
            if (wStart == caret) return null
            val existing = text.substring(wStart, caret)
            val rep = if (existing == "mot") "ok" else "mot"
            BenchExpectation(
                text = text.replaceRange(wStart, caret, rep),
                caret = wStart + rep.length,
                autocorrectStart = wStart,
                autocorrectReplacement = rep,
            )
        }
        BenchKey.DeleteSurrounding -> {
            if (caret <= 0 || caret >= text.length) return null
            val delStart = atomicEndingAt(atomics, caret)?.first ?: (caret - charLenBefore(text, caret))
            val delEnd = atomicStartingAt(atomics, caret)?.second ?: (caret + charLenAfter(text, caret))
            BenchExpectation(text.removeRange(delStart, delEnd), delStart)
        }
    }
}

private val RAW_MARK_SEQUENCES = listOf(
    "**", "__", "~~", ":red[", ":green[", ":blue[", ":hl[", ":u[", "](", "\${", "\\",
)
private val RAW_MARK_CHARS = charArrayOf('*', '_', '~', '`', '[', ']', '$', '\\', '{', '}')

private fun countOccurrences(haystack: String, needle: String): Int {
    if (needle.isEmpty()) return 0
    var count = 0
    var index = 0
    while (true) {
        val found = haystack.indexOf(needle, index)
        if (found < 0) return count
        count++
        index = found + needle.length
    }
}

private fun countChar(haystack: String, ch: Char): Int {
    var count = 0
    for (c in haystack) if (c == ch) count++
    return count
}

internal fun benchHasExtraRawMark(
    actualShown: String,
    expectedText: String,
    beforeInline: NoteeInline? = null,
    afterInline: NoteeInline? = null,
): Boolean = hasExtraRawMark(actualShown, expectedText, beforeInline, afterInline)

private fun hasExtraRawMark(
    actualShown: String,
    expectedText: String,
    beforeInline: NoteeInline?,
    afterInline: NoteeInline?,
): Boolean {
    for (seq in RAW_MARK_SEQUENCES) {
        if (countOccurrences(actualShown, seq) > countOccurrences(expectedText, seq)) return true
    }
    for (ch in RAW_MARK_CHARS) {
        if (countChar(actualShown, ch) > countChar(expectedText, ch)) return true
    }
    if (beforeInline != null && afterInline != null) {
        val beforeChips = beforeInline.spans.count { it is NoteeSpan.Value && it.isChip }
        val afterChips = afterInline.spans.count { it is NoteeSpan.Value && it.isChip }
        if (afterChips > beforeChips) return true
    }
    return false
}

internal fun benchClassifyComposingResult(
    expected: BenchExpectation,
    beforeText: String,
    afterValue: TextFieldValue,
    writeCount: Int,
    wasStale: Boolean,
    wasRefused: Boolean,
    threw: Boolean,
): HoleClass = when {
    threw -> HoleClass.Exception
    wasStale -> HoleClass.Stale
    writeCount > 0 -> HoleClass.Wrong
    wasRefused || afterValue.text == beforeText -> HoleClass.Refused
    afterValue.text != expected.text ||
        afterValue.selection != TextRange(expected.caret) ||
        afterValue.composition != expected.composition -> HoleClass.Wrong
    else -> HoleClass.Ok
}

internal fun benchExecuteAndClassifyEditorPlay(
    editor: NoteeShownTextEditor,
    shownBefore: AnnotatedString,
    beforeInline: NoteeInline,
    caret: Int,
    key: BenchKey,
    punct: String,
    expected: BenchExpectation,
    isPlain: Boolean,
    valueOf: (String) -> NoteeShownValue,
    writeCount: () -> Int,
    wasStale: () -> Boolean,
    wasRefused: () -> Boolean,
    writtenBlockSource: () -> String?,
): HoleClass {
    val beforeText = shownBefore.text
    var threw = false
    try {
        when (key) {
            BenchKey.Backspace -> {
                val len = charLenBefore(beforeText, caret)
                editor.onValueChange(
                    TextFieldValue(beforeText.removeRange(caret - len, caret), TextRange(caret - len))
                )
            }
            BenchKey.Delete -> {
                val len = charLenAfter(beforeText, caret)
                editor.onValueChange(
                    TextFieldValue(beforeText.removeRange(caret, caret + len), TextRange(caret))
                )
            }
            BenchKey.Letter -> editor.onValueChange(
                TextFieldValue(expected.text, TextRange(expected.caret))
            )
            BenchKey.Punct -> editor.onValueChange(
                TextFieldValue(expected.text, TextRange(expected.caret))
            )
            BenchKey.Paste2 -> editor.onValueChange(
                TextFieldValue(expected.text, TextRange(expected.caret))
            )
            BenchKey.Cut1 -> {
                val len = charLenAfter(beforeText, caret)
                editor.onValueChange(editor.value.copy(selection = TextRange(caret, caret + len)))
                val sel = editor.value.selection
                val s = sel.min
                val e = sel.max
                editor.onValueChange(TextFieldValue(editor.value.text.removeRange(s, e), TextRange(s)))
            }
            BenchKey.Replace -> {
                val len = charLenAfter(beforeText, caret)
                editor.onValueChange(editor.value.copy(selection = TextRange(caret, caret + len)))
                val sel = editor.value.selection
                val s = sel.min
                val e = sel.max
                val replaced = editor.value.text.substring(s, e)
                val insert = if (replaced == "ab") "cd" else "ab"
                editor.onValueChange(TextFieldValue(editor.value.text.replaceRange(s, e, insert), TextRange(s + insert.length)))
            }
            BenchKey.Left -> {
                val len = charLenBefore(beforeText, caret)
                editor.onValueChange(editor.value.copy(selection = TextRange(caret - len)))
            }
            BenchKey.Right -> {
                val len = charLenAfter(beforeText, caret)
                editor.onValueChange(editor.value.copy(selection = TextRange(caret + len)))
            }
            BenchKey.Composing -> editor.onValueChange(
                TextFieldValue(expected.text, TextRange(expected.caret), composition = expected.composition)
            )
            BenchKey.Commit -> {
                val compText = beforeText.substring(0, caret) + "bo" + beforeText.substring(caret)
                editor.onValueChange(
                    TextFieldValue(compText, TextRange(caret + 2), composition = TextRange(caret, caret + 2))
                )
                editor.onValueChange(
                    TextFieldValue(expected.text, TextRange(expected.caret), composition = null)
                )
            }
            BenchKey.Autocorrect -> editor.onValueChange(
                TextFieldValue(expected.text, TextRange(expected.caret), composition = null)
            )
            BenchKey.DeleteSurrounding -> {
                val pre = charLenBefore(beforeText, caret)
                val post = charLenAfter(beforeText, caret)
                val rawStart = caret - pre
                val rawEnd = caret + post
                editor.onValueChange(
                    TextFieldValue(beforeText.removeRange(rawStart, rawEnd), TextRange(rawStart))
                )
            }
        }
    } catch (_: Throwable) {
        threw = true
    }

    if (key == BenchKey.Composing) {
        return benchClassifyComposingResult(
            expected = expected,
            beforeText = beforeText,
            afterValue = editor.value,
            writeCount = writeCount(),
            wasStale = wasStale(),
            wasRefused = wasRefused(),
            threw = threw,
        )
    }

    if (threw) return HoleClass.Exception
    if (wasStale()) return HoleClass.Stale

    if (key == BenchKey.Left || key == BenchKey.Right) {
        if (editor.value.text != beforeText) return HoleClass.Wrong
        val sel = editor.value.selection
        if (sel == TextRange(caret)) return HoleClass.Refused
        if (sel != TextRange(expected.caret)) return HoleClass.Wrong
        return HoleClass.Ok
    }

    if (wasRefused()) return HoleClass.Refused
    val actualText = editor.value.text
    if (writeCount() == 0 && expected.text != beforeText) return HoleClass.Refused

    if (actualText != expected.text) {
        if (!isPlain) {
            val writtenSource = writtenBlockSource()
            val afterInline = writtenSource?.let { src ->
                // Check whole target text if plain paragraph or re-parse raw shown.
                parseNoteeInline(src, valueOf)
            }
            if (hasExtraRawMark(actualText, expected.text, beforeInline, afterInline)) {
                return HoleClass.RawMark
            }
        }
        return HoleClass.Wrong
    }

    if (editor.value.selection != TextRange(expected.caret)) return HoleClass.Wrong
    if (editor.value.composition != expected.composition) return HoleClass.Wrong
    return HoleClass.Ok
}

private fun markAtCaretOf(
    kind: BenchKind,
    inline: NoteeInline?,
    caret: Int,
): MarkAtCaret {
    if (kind == BenchKind.Code) return MarkAtCaret.CodeBlock
    if (kind == BenchKind.TableHeader || kind == BenchKind.TableCell || kind == BenchKind.TableCaption) {
        return MarkAtCaret.TableSource
    }
    val spans = inline?.spans.orEmpty()
    fun rank(span: NoteeSpan): Int = when (span) {
        is NoteeSpan.Value -> if (span.isChip) 1 else 2
        is NoteeSpan.Code -> 3
        is NoteeSpan.Link -> 4
        is NoteeSpan.Bold -> 5
        is NoteeSpan.Italic -> 6
        is NoteeSpan.Strike -> 7
        is NoteeSpan.Colored, is NoteeSpan.Highlight, is NoteeSpan.Underline, is NoteeSpan.UnknownDirective -> 8
    }
    val best = spans
        .filter { caret in it.start..it.end }
        .minWithOrNull(
            compareBy<NoteeSpan>(
                { if (caret > it.start && caret < it.end) 0 else 1 },
                { it.end - it.start },
                { rank(it) },
            )
        )
    return when (best) {
        null -> MarkAtCaret.Plain
        is NoteeSpan.Value -> if (best.isChip) MarkAtCaret.Chip else MarkAtCaret.Value
        is NoteeSpan.Code -> MarkAtCaret.InlineCode
        is NoteeSpan.Link -> MarkAtCaret.Link
        is NoteeSpan.Bold -> MarkAtCaret.Bold
        is NoteeSpan.Italic -> MarkAtCaret.Italic
        is NoteeSpan.Strike -> MarkAtCaret.Strike
        is NoteeSpan.Colored, is NoteeSpan.Highlight, is NoteeSpan.Underline, is NoteeSpan.UnknownDirective -> MarkAtCaret.Style
    }
}

private sealed class BenchTarget {
    abstract val kind: BenchKind
    abstract val blockStart: Int
    abstract val sourceText: String
    abstract val occurrenceInNote: Int

    data class EditorTarget(
        override val kind: BenchKind,
        override val blockStart: Int,
        val initialBlock: NoteePaneBlock,
        val paneTextKind: NoteePaneText?, // null means Paragraph
        override val sourceText: String,
        val shown: AnnotatedString,
        val isPlain: Boolean,
        override val occurrenceInNote: Int,
    ) : BenchTarget()

    data class TableTarget(
        override val kind: BenchKind,
        override val blockStart: Int,
        val tableBlock: NoteePaneBlock,
        val read: NoteeBlock.Table,
        val row: Int,
        val column: Int,
        override val sourceText: String,
        override val occurrenceInNote: Int,
    ) : BenchTarget()
}

private fun hasEmbedLine(raw: String): Boolean {
    var start = 0
    while (true) {
        var end = start
        while (!isNoteeLineEnd(raw, end)) end++
        if (readNoteeEmbeds(raw.substring(start, end)) != null) return true
        if (end == raw.length) break
        start = if (raw.startsWith("\r\n", end)) end + 2 else end + 1
    }
    return false
}

// Reuses NoteePaneText kinds and table readers matching CompositionViewModel's pane items.
private fun collectTargets(
    note: String,
    blocks: List<NoteeBlock>,
    valueOf: (String) -> NoteeShownValue,
    colors: NoteeColors,
): List<BenchTarget> {
    val out = mutableListOf<BenchTarget>()
    val occurrenceByKindAndText = mutableMapOf<Pair<BenchKind, String>, Int>()

    fun nextOccurrence(kind: BenchKind, text: String): Int {
        val key = kind to text
        val n = occurrenceByKindAndText[key] ?: 0
        occurrenceByKindAndText[key] = n + 1
        return n
    }

    fun addPaneTextTarget(kind: BenchKind, block: NoteePaneBlock, paneKind: NoteePaneText, isPlain: Boolean = false) {
        val sourceText = paneKind.linesOf(block.text)?.textOf(block.text) ?: return
        val shown = if (isPlain) AnnotatedString(sourceText) else noteeEditableText(sourceText, valueOf, colors)
        out += BenchTarget.EditorTarget(
            kind = kind,
            blockStart = block.start,
            initialBlock = block,
            paneTextKind = paneKind,
            sourceText = sourceText,
            shown = shown,
            isPlain = isPlain,
            occurrenceInNote = nextOccurrence(kind, shown.text),
        )
    }

    fun visit(list: List<NoteeBlock>) {
        for (block in list) {
            when (block) {
                is NoteeBlock.Paragraph -> {
                    val raw = note.substring(block.start, block.end)
                    if (!hasEmbedLine(raw)) {
                        val paneBlock = noteePaneBlockOf(note, block.start, block.start + raw.length)
                        val shown = noteeEditableText(paneBlock.text, valueOf, colors)
                        out += BenchTarget.EditorTarget(
                            kind = BenchKind.Paragraph,
                            blockStart = paneBlock.start,
                            initialBlock = paneBlock,
                            paneTextKind = null,
                            sourceText = paneBlock.text,
                            shown = shown,
                            isPlain = false,
                            occurrenceInNote = nextOccurrence(BenchKind.Paragraph, shown.text),
                        )
                    }
                }
                is NoteeBlock.Title -> {
                    val lines = noteePaneBlockOf(note, block.start, block.end)
                    addPaneTextTarget(BenchKind.Title, lines, NoteePaneText.Title)
                }
                is NoteeBlock.Quote -> {
                    val lines = noteePaneBlockOf(note, block.start, block.end)
                    if (readNoteeCallout(block.text) != null) {
                        addPaneTextTarget(BenchKind.CalloutTitle, lines, NoteePaneText.CalloutTitle)
                        addPaneTextTarget(BenchKind.CalloutBody, lines, NoteePaneText.CalloutBody)
                    } else {
                        addPaneTextTarget(BenchKind.Quote, lines, NoteePaneText.Quote)
                    }
                }
                is NoteeBlock.Code -> {
                    if (!block.language.equals("api", ignoreCase = true) &&
                        noteeGraphKindOf(block.language) == null &&
                        !isUnknownNoteeComponent(block.language)
                    ) {
                        val lines = noteePaneBlockOf(note, block.start, block.end)
                        addPaneTextTarget(BenchKind.Code, lines, NoteePaneText.Code, isPlain = true)
                    }
                }
                is NoteeBlock.Container -> {
                    if (block.name.substringBefore('-') == "details") {
                        val opener = noteePaneBlockOf(note, block.start, block.start)
                        addPaneTextTarget(BenchKind.DetailsLabel, opener, NoteePaneText.DetailsLabel)
                    }
                    visit(block.blocks)
                }
                is NoteeBlock.ItemList -> {
                    val listBlock = noteePaneBlockOf(note, block.start, block.end)
                    block.items.forEachIndexed { index, item ->
                        val kind = when {
                            item.box != null -> BenchKind.ListCheckbox
                            item.number != null -> BenchKind.ListNumbered
                            else -> BenchKind.ListBullet
                        }
                        addPaneTextTarget(kind, listBlock, NoteePaneText.ListItem(index))
                    }
                }
                is NoteeBlock.Table -> {
                    val lines = noteePaneBlockOf(note, block.start, block.end)
                    val read = tableOf(lines.text) ?: continue
                    noteeCaptionText(lines.text, read)?.let { capText ->
                        out += BenchTarget.TableTarget(
                            kind = BenchKind.TableCaption,
                            blockStart = lines.start,
                            tableBlock = lines,
                            read = read,
                            row = NOTEE_CAPTION_ROW,
                            column = 0,
                            sourceText = capText,
                            occurrenceInNote = nextOccurrence(BenchKind.TableCaption, capText),
                        )
                    }
                    for (col in read.columns.indices) {
                        noteeCellText(read, NOTEE_HEADER_ROW, col)?.let { hText ->
                            out += BenchTarget.TableTarget(
                                kind = BenchKind.TableHeader,
                                blockStart = lines.start,
                                tableBlock = lines,
                                read = read,
                                row = NOTEE_HEADER_ROW,
                                column = col,
                                sourceText = hText,
                                occurrenceInNote = nextOccurrence(BenchKind.TableHeader, hText),
                            )
                        }
                    }
                    for (r in read.rows.indices) {
                        for (c in read.columns.indices) {
                            noteeCellText(read, r, c)?.let { cellText ->
                                out += BenchTarget.TableTarget(
                                    kind = BenchKind.TableCell,
                                    blockStart = lines.start,
                                    tableBlock = lines,
                                    read = read,
                                    row = r,
                                    column = c,
                                    sourceText = cellText,
                                    occurrenceInNote = nextOccurrence(BenchKind.TableCell, cellText),
                                )
                            }
                        }
                    }
                }
                is NoteeBlock.Directive,
                is NoteeBlock.DirectiveError,
                is NoteeBlock.ContainerCard,
                is NoteeBlock.Divider,
                is NoteeBlock.UnclosedFence,
                is NoteeBlock.Blank -> Unit
            }
        }
    }

    visit(blocks)
    return out
}

internal data class BenchTargetPreview(
    val kind: BenchKind,
    val shownText: String,
    val occurrenceInNote: Int,
)

internal fun benchTargetPreviews(
    note: String,
    valueOf: (String) -> NoteeShownValue,
): List<BenchTargetPreview> {
    val blocks = parseNoteeBlocks(note)
    return collectTargets(note, blocks, valueOf, lightNoteeColors()).map { t ->
        val shown = when (t) {
            is BenchTarget.EditorTarget -> t.shown.text
            is BenchTarget.TableTarget -> t.sourceText
        }
        BenchTargetPreview(kind = t.kind, shownText = shown, occurrenceInNote = t.occurrenceInNote)
    }
}

// Mirrors NoteeParagraphWriter.write without UI state or persistence side effects.
private fun mirrorParagraphWrite(
    note: String,
    blocksOf: (String) -> List<NoteeBlock>,
    valueOf: (String) -> NoteeShownValue,
    colors: NoteeColors,
    expected: NoteePaneBlock?,
    base: String,
    baseShown: String,
    from: Int,
    to: Int,
    typed: String,
): NoteeShownWritten {
    if (expected == null) return NoteeShownWritten.Stale
    val seen = currentBlockOf(note, expected, owned = null) ?: return NoteeShownWritten.Stale
    if (parseNoteeInline(base, valueOf).text != baseShown) return NoteeShownWritten.Stale
    val lineEnd = noteeLineEndOf(note)
    val edit = noteeSourceEditOf(
        source = base,
        from = from,
        to = to,
        typed = typed.withNoteeLineEnds(lineEnd),
        valueOf = valueOf,
    ) { changed ->
        val baseNote = note.substring(0, expected.start) + changed + note.substring(expected.start + seen.length)
        noteeKeepsItsBlocks(
            blocksOf(note),
            blocksOf(baseNote),
            expected.start,
            expected.start + seen.length,
            expected.start + changed.length,
        )
    } ?: return NoteeShownWritten.Refused
    val text = base.replaceRange(edit.start, edit.end, edit.text)
    return NoteeShownWritten.Written(
        block = NoteePaneBlock(expected.start, text),
        shown = noteeEditableText(text, valueOf, colors),
    )
}

// Mirrors NoteePaneTextWriter.write without UI state or persistence side effects.
private fun mirrorPaneTextWrite(
    note: String,
    blocksOf: (String) -> List<NoteeBlock>,
    kind: NoteePaneText,
    valueOf: (String) -> NoteeShownValue,
    colors: NoteeColors,
    expected: NoteePaneBlock?,
    base: String,
    baseShown: String,
    from: Int,
    to: Int,
    typed: String,
): NoteeShownWritten {
    if (expected == null) return NoteeShownWritten.Stale
    val current = currentBlockOf(note, expected, owned = null) ?: return NoteeShownWritten.Stale
    val text = kind.linesOf(base)?.textOf(base) ?: return NoteeShownWritten.Stale
    val shownNow = if (kind.isPlain) text else parseNoteeInline(text, valueOf).text
    if (shownNow != baseShown) return NoteeShownWritten.Stale
    val lineEnd = noteeLineEndOf(note)
    val baseNote = note.substring(0, expected.start) + base + note.substring(expected.start + current.length)
    val (block, newText) = noteePaneTextEditOf(
        note = baseNote,
        start = expected.start,
        block = base,
        kind = kind,
        from = from,
        to = to,
        typed = typed.withNoteeLineEnds(lineEnd),
        valueOf = valueOf,
        blocksOf = blocksOf,
    ) ?: return NoteeShownWritten.Refused
    val newShown = if (kind.isPlain) AnnotatedString(newText) else noteeEditableText(newText, valueOf, colors)
    return NoteeShownWritten.Written(
        block = NoteePaneBlock(expected.start, block),
        shown = newShown,
    )
}

private fun String.withEdits(edits: List<NoteeEdit>): String =
    edits.sortedByDescending { it.start }.fold(this) { acc, edit ->
        acc.replaceRange(edit.start, edit.end, edit.text)
    }

private fun String.trimNoteeSpaces(): String = trim { it == ' ' || it == '\t' }

internal class BenchCellShown(
    val text: String,
    private val rawOffsets: IntArray,
) {
    fun rawOffset(shownOffset: Int): Int = rawOffsets[shownOffset]
}

// Decodes only \| pairs as shown | while keeping every other escape pair (such as \=) visible,
// recording raw offsets at each shown boundary so shown splices map back to raw edits
internal fun benchCellShown(raw: String): BenchCellShown {
    val shown = StringBuilder(raw.length)
    val offsets = IntArray(raw.length + 1)
    var rawIndex = 0
    while (rawIndex < raw.length) {
        if (raw[rawIndex] == '\\' && rawIndex + 1 < raw.length && raw[rawIndex + 1] in ASCII_PUNCTUATION) {
            if (raw[rawIndex + 1] == '|') {
                offsets[shown.length] = rawIndex
                shown.append('|')
                rawIndex += 2
                continue
            }
            offsets[shown.length] = rawIndex
            shown.append('\\')
            offsets[shown.length] = rawIndex + 1
            shown.append(raw[rawIndex + 1])
            rawIndex += 2
            continue
        }
        offsets[shown.length] = rawIndex
        shown.append(raw[rawIndex])
        rawIndex++
    }
    offsets[shown.length] = raw.length
    return BenchCellShown(shown.toString(), offsets.copyOf(shown.length + 1))
}

private fun runTablePlay(
    target: BenchTarget.TableTarget,
    cellShown: BenchCellShown?,
    shownBefore: String,
    key: BenchKey,
    punct: String,
    expected: BenchExpectation,
): Pair<HoleClass, String> {
    return try {
        var splicePrefix = 0
        val typedToWrite = if (cellShown == null) {
            expected.text
        } else {
            val minLen = minOf(shownBefore.length, expected.text.length)
            while (splicePrefix < minLen && shownBefore[splicePrefix] == expected.text[splicePrefix]) splicePrefix++
            var suffix = 0
            while (suffix < minLen - splicePrefix &&
                shownBefore[shownBefore.length - 1 - suffix] == expected.text[expected.text.length - 1 - suffix]
            ) {
                suffix++
            }
            val inserted = expected.text.substring(splicePrefix, expected.text.length - suffix)
            target.sourceText.replaceRange(
                cellShown.rawOffset(splicePrefix),
                cellShown.rawOffset(shownBefore.length - suffix),
                inserted,
            )
        }
        val write = if (target.row == NOTEE_CAPTION_ROW) {
            noteeCaptionWrite(target.tableBlock.text, typedToWrite)
        } else {
            noteeCellWrite(target.tableBlock.text, target.read, target.row, target.column, typedToWrite)
        } ?: return HoleClass.Refused to shownBefore

        val actualShown = if (cellShown == null) write.text else benchCellShown(write.text).text
        val updatedTable = target.tableBlock.text.withEdits(write.edits)
        val after = tableOf(updatedTable) ?: return HoleClass.Wrong to actualShown

        if ((target.read.caption == null) != (after.caption == null)) return HoleClass.Wrong to actualShown
        if (after.columns.size != target.read.columns.size || after.rows.size != target.read.rows.size) {
            return HoleClass.Wrong to actualShown
        }
        if (target.row != NOTEE_CAPTION_ROW) {
            if (noteeCaptionText(updatedTable, after) != noteeCaptionText(target.tableBlock.text, target.read)) {
                return HoleClass.Wrong to actualShown
            }
        }
        for (c in target.read.columns.indices) {
            if (target.row != NOTEE_HEADER_ROW || c != target.column) {
                if (noteeCellText(after, NOTEE_HEADER_ROW, c) != noteeCellText(target.read, NOTEE_HEADER_ROW, c)) {
                    return HoleClass.Wrong to actualShown
                }
            }
        }
        for (r in target.read.rows.indices) {
            for (c in target.read.columns.indices) {
                if (r != target.row || c != target.column) {
                    if (noteeCellText(after, r, c) != noteeCellText(target.read, r, c)) {
                        return HoleClass.Wrong to actualShown
                    }
                }
            }
        }
        val matchesShown = actualShown == expected.text ||
            (cellShown != null && key == BenchKey.Punct && punct == "`" &&
                actualShown == expected.text.replaceRange(splicePrefix, splicePrefix + 1, "\\`"))
        if (!matchesShown) return HoleClass.Wrong to actualShown
        val reRead = if (target.row == NOTEE_CAPTION_ROW) {
            noteeCaptionText(updatedTable, after)
        } else {
            noteeCellText(after, target.row, target.column)
        }
        if (reRead != write.text.trimNoteeSpaces()) return HoleClass.Wrong to actualShown
        HoleClass.Ok to actualShown
    } catch (_: Throwable) {
        HoleClass.Exception to "<exception>"
    }
}

private fun holeShapeOf(
    kind: BenchKind,
    key: BenchKey,
    punct: String,
    holeClass: HoleClass,
    markAtCaret: MarkAtCaret,
    caret: Int,
    shownBefore: String,
): String {
    val keyDesc = if (key == BenchKey.Punct) "Punct($punct)" else key.label
    val position = when {
        shownBefore.isEmpty() -> "empty"
        caret == 0 -> "start"
        caret == shownBefore.length -> "end"
        else -> "middle"
    }
    return "${holeClass.label} | ${kind.label} | $keyDesc | ${markAtCaret.label} | $position"
}

// Small per-note memoized block parser (note -> pre-parsed blocks + last mutated candidate)
// because each write checks both the original note and the edited candidate.
private class NoteBlocksCache(
    private val note: String,
    private val initialBlocks: List<NoteeBlock>,
) : (String) -> List<NoteeBlock> {
    private var lastNote: String? = null
    private var lastBlocks: List<NoteeBlock>? = null

    override fun invoke(text: String): List<NoteeBlock> {
        if (text === note || text == note) return initialBlocks
        if (text == lastNote) return lastBlocks!!
        val parsed = parseNoteeBlocks(text)
        lastNote = text
        lastBlocks = parsed
        return parsed
    }
}

internal fun sampleEvenCarets(carets: List<Int>, maxCarets: Int): List<Int> {
    if (maxCarets <= 0 || carets.size <= maxCarets) return carets
    if (maxCarets == 1) return listOf(carets.first())
    val out = ArrayList<Int>(maxCarets)
    val last = carets.lastIndex
    var prevIdx = -1
    for (i in 0 until maxCarets) {
        val idx = (i.toLong() * last / (maxCarets - 1)).toInt()
        if (idx != prevIdx) {
            out += carets[idx]
            prevIdx = idx
        }
    }
    return out
}

internal fun benchRunNotePure(
    noteName: String,
    note: String,
    valueOf: (String) -> NoteeShownValue,
    includePhonePlays: Boolean = true,
    maxCaretsPerTarget: Int = 0,
    collectRealPaneSamples: Boolean = false,
): BenchRunResult {
    val colors = lightNoteeColors()
    val initialBlocks = parseNoteeBlocks(note)
    val blocksOf = NoteBlocksCache(note, initialBlocks)
    val targets = collectTargets(note, initialBlocks, valueOf, colors)

    var totalPlays = 0
    var totalHoles = 0
    var staleCount = 0
    var totalCarets = 0
    var sampledCarets = 0
    val countsByCell = mutableMapOf<Pair<BenchKey, BenchKind>, BenchCellCounts>()
    val countsByClass = mutableMapOf<HoleClass, Int>()
    val countsByMark = mutableMapOf<Pair<MarkAtCaret, BenchKey>, BenchCellCounts>()
    val holes = mutableListOf<BenchHoleExample>()
    val samples = mutableListOf<BenchSampledTargetPlay>()

    fun record(
        kind: BenchKind,
        key: BenchKey,
        punct: String,
        caret: Int,
        markAtCaret: MarkAtCaret,
        holeClass: HoleClass,
        target: BenchTarget,
        shownBefore: String,
        expected: BenchExpectation,
        actualText: String,
        actualCaret: Int,
    ) {
        totalPlays++
        if (holeClass != HoleClass.Ok) totalHoles++
        if (holeClass == HoleClass.Stale) staleCount++
        countsByClass[holeClass] = (countsByClass[holeClass] ?: 0) + 1
        val cellKey = key to kind
        countsByCell[cellKey] = (countsByCell[cellKey] ?: BenchCellCounts()).plus(holeClass)
        val markKey = markAtCaret to key
        countsByMark[markKey] = (countsByMark[markKey] ?: BenchCellCounts()).plus(holeClass)
        if (holeClass != HoleClass.Ok) {
            holes += BenchHoleExample(
                noteName = noteName,
                kind = kind,
                key = key,
                holeClass = holeClass,
                punct = punct,
                caret = caret,
                markAtCaret = markAtCaret,
                sourceBefore = target.sourceText,
                shownBefore = shownBefore,
                expectedText = expected.text,
                actualText = actualText,
                expectedCaret = expected.caret,
                actualCaret = actualCaret,
                shape = holeShapeOf(kind, key, punct, holeClass, markAtCaret, caret, shownBefore),
            )
        }
        if (collectRealPaneSamples && !key.isPhone && !key.isNavigation && key != BenchKey.Punct) {
            samples += BenchSampledTargetPlay(
                noteName = noteName,
                kind = kind,
                key = key,
                punct = punct,
                blockStart = target.blockStart,
                targetSource = target.sourceText,
                shownBefore = shownBefore,
                caret = caret,
                pureClass = holeClass,
                expectedText = expected.text,
                expectedCaret = expected.caret,
                occurrenceInNote = target.occurrenceInNote,
            )
        }
    }

    for (target in targets) {
        when (target) {
            is BenchTarget.EditorTarget -> {
                val beforeInline = if (target.isPlain) null else parseNoteeInline(target.sourceText, valueOf)
                val allCarets = benchNonAtomicCarets(target.shown)
                totalCarets += allCarets.size
                val playCarets = sampleEvenCarets(allCarets, maxCaretsPerTarget)
                sampledCarets += playCarets.size
                val phoneCarets = if (includePhonePlays) {
                    sampleEvenCarets(playCarets, 5)
                } else {
                    emptyList()
                }
                val phoneSet = phoneCarets.toSet()

                for (caret in playCarets) {
                    val mark = markAtCaretOf(target.kind, beforeInline, caret)
                    val keysToRun = buildList {
                        add(BenchKey.Backspace to "")
                        add(BenchKey.Delete to "")
                        add(BenchKey.Letter to "")
                        for (p in BENCH_PUNCT_CHARS) add(BenchKey.Punct to p)
                        add(BenchKey.Paste2 to "")
                        add(BenchKey.Cut1 to "")
                        add(BenchKey.Replace to "")
                        add(BenchKey.Left to "")
                        add(BenchKey.Right to "")
                        if (caret in phoneSet) {
                            add(BenchKey.Composing to "")
                            add(BenchKey.Commit to "")
                            add(BenchKey.Autocorrect to "")
                            add(BenchKey.DeleteSurrounding to "")
                        }
                    }

                    for ((key, punct) in keysToRun) {
                        val expected = benchExpectedEdit(target.shown, caret, key, punct)
                            ?.let { if (target.kind.isListItem()) it.withoutLeadingSpaces() else it } ?: continue
                        var writeCalls = 0
                        var wasStale = false
                        var wasRefused = false
                        var writtenSource: String? = null
                        val editing = NoteeShownEditing(
                            block = target.initialBlock,
                            write = { expectedBlock, base, baseShown, from, to, typed, _ ->
                                writeCalls++
                                val res = if (target.paneTextKind == null) {
                                    mirrorParagraphWrite(
                                        note = note,
                                        blocksOf = blocksOf,
                                        valueOf = valueOf,
                                        colors = colors,
                                        expected = expectedBlock,
                                        base = base,
                                        baseShown = baseShown,
                                        from = from,
                                        to = to,
                                        typed = typed,
                                    )
                                } else {
                                    mirrorPaneTextWrite(
                                        note = note,
                                        blocksOf = blocksOf,
                                        kind = target.paneTextKind,
                                        valueOf = valueOf,
                                        colors = colors,
                                        expected = expectedBlock,
                                        base = base,
                                        baseShown = baseShown,
                                        from = from,
                                        to = to,
                                        typed = typed,
                                    )
                                }
                                when (res) {
                                    is NoteeShownWritten.Written -> {
                                        writtenSource = if (target.paneTextKind == null) {
                                            res.block.text
                                        } else {
                                            target.paneTextKind.linesOf(res.block.text)?.textOf(res.block.text) ?: res.block.text
                                        }
                                    }
                                    NoteeShownWritten.Refused -> wasRefused = true
                                    NoteeShownWritten.Stale -> wasStale = true
                                }
                                res
                            },
                            isInNote = { true },
                            onUndo = {},
                            onRedo = {},
                            onFocusChange = { _, _ -> },
                        )
                        val editor = NoteeShownTextEditor(target.shown, target.initialBlock, editing)
                        editor.startAt(caret)
                        val holeClass = benchExecuteAndClassifyEditorPlay(
                            editor = editor,
                            shownBefore = target.shown,
                            beforeInline = beforeInline ?: NoteeInline(target.sourceText, emptyList()),
                            caret = caret,
                            key = key,
                            punct = punct,
                            expected = expected,
                            isPlain = target.isPlain,
                            valueOf = valueOf,
                            writeCount = { writeCalls },
                            wasStale = { wasStale },
                            wasRefused = { wasRefused },
                            writtenBlockSource = { writtenSource },
                        )
                        record(
                            kind = target.kind,
                            key = key,
                            punct = punct,
                            caret = caret,
                            markAtCaret = mark,
                            holeClass = holeClass,
                            target = target,
                            shownBefore = target.shown.text,
                            expected = expected,
                            actualText = editor.value.text,
                            actualCaret = editor.value.selection.start,
                        )
                    }
                }
            }
            is BenchTarget.TableTarget -> {
                val cellShown = if (target.kind == BenchKind.TableCaption) null else benchCellShown(target.sourceText)
                val shownBefore = cellShown?.text ?: target.sourceText
                val shown = AnnotatedString(shownBefore)
                val allCarets = benchNonAtomicCarets(shown)
                totalCarets += allCarets.size
                val playCarets = sampleEvenCarets(allCarets, maxCaretsPerTarget)
                sampledCarets += playCarets.size
                val keysToRun = buildList {
                    add(BenchKey.Backspace to "")
                    add(BenchKey.Delete to "")
                    add(BenchKey.Letter to "")
                    for (p in BENCH_PUNCT_CHARS) add(BenchKey.Punct to p)
                    add(BenchKey.Paste2 to "")
                    add(BenchKey.Cut1 to "")
                    add(BenchKey.Replace to "")
                }
                for (caret in playCarets) {
                    val mark = markAtCaretOf(target.kind, null, caret)
                    for ((key, punct) in keysToRun) {
                        val expected = benchExpectedEdit(shown, caret, key, punct) ?: continue
                        val (holeClass, actualText) = runTablePlay(target, cellShown, shownBefore, key, punct, expected)
                        record(
                            kind = target.kind,
                            key = key,
                            punct = punct,
                            caret = caret,
                            markAtCaret = mark,
                            holeClass = holeClass,
                            target = target,
                            shownBefore = shownBefore,
                            expected = expected,
                            actualText = actualText,
                            actualCaret = if (holeClass == HoleClass.Ok) expected.caret else caret,
                        )
                    }
                }
            }
        }
    }

    return BenchRunResult(
        totalPlays = totalPlays,
        totalHoles = totalHoles,
        staleCount = staleCount,
        targetCount = targets.size,
        totalCarets = totalCarets,
        sampledCarets = sampledCarets,
        countsByCell = countsByCell.toMap(),
        countsByClass = countsByClass.toMap(),
        countsByMark = countsByMark.toMap(),
        holes = holes,
        samplesForRealPane = samples,
    )
}
