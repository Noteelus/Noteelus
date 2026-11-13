package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.repository.noteRepository.EditKind
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.TextColor
import com.melanoxy.noteelus.notee.format.toggleTextColor
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What the menu of a text of the pane writes into the note (the backlog's row R), through the calls
// its entries make on the text being typed in, in every kind of text the pane types in: a title, a
// paragraph, a quote of two lines, items with a box or a number, the title and the texts of a
// section, and a paragraph that ends the note with no line end. With accents and emoji, values and
// marks of every kind around, lines ending \n or \r\n. Each write stays in its own block, the rest
// of the note byte for byte what it was; the text shows what was meant; Annuler takes it back in one
// step, and Rétablir gives the same bytes again
class PaneTextMenuWritesTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    @AfterTest
    fun close() {
        app.close()
    }

    // The value of $prix shows as two characters, so that a caret has a place it never goes: inside
    private fun noteOf(nl: String) = listOf(
        "# Titre **gras** 😀 é fin",
        "",
        "Un *mot* et \$prix 😀 café ~~barré~~ :red[rouge] :hl[fluo] :u[trait] `code` [lien](https://a.b) fin",
        "",
        "> une *citation* é😀 ici",
        "> deuxième **ligne** là",
        "",
        "- [ ] une **case** à cocher 😀",
        "- [x] faite \$prix ici",
        "",
        "1. numéro *un* é",
        "",
        ":::details[Section **titre** é]{open}",
        "Dedans un *texte* é😀 ici",
        "",
        "- item *dedans* là",
        ":::",
        "",
        "::var[Prix]{prix=30}",
        "",
        "Dernier *paragraphe* é😀 fin",
    ).joinToString(nl)

    private val shownTexts = listOf(
        "Titre gras 😀 é fin",
        "Un mot et 30 😀 café barré rouge fluo trait code lien fin",
        "une citation é😀 ici\ndeuxième ligne là",
        "une case à cocher 😀",
        "faite 30 ici",
        "numéro un é",
        "Section titre é",
        "Dedans un texte é😀 ici",
        "item dedans là",
        "Dernier paragraphe é😀 fin",
    )

    private class Shown(val text: AnnotatedString, val editing: NoteeShownEditing, val block: NoteePaneBlock)

    private fun textsOf(items: List<CompositionItem>): List<Pair<AnnotatedString, NoteeShownEditing?>> = items.flatMap { item ->
        when (item) {
            is CompositionItem.Title -> listOf(item.uiState.title to item.uiState.editing)
            is CompositionItem.Text -> listOf(item.text to item.editing)
            is CompositionItem.Quote -> listOf(item.quote to item.editing)
            is CompositionItem.ItemList -> item.uiState.items.map { it.text to it.editing }
            is CompositionItem.Details -> listOfNotNull(item.title?.let { it to item.titleEditing }) + textsOf(item.items)
            else -> emptyList()
        }
    }

    private suspend fun open(name: String, note: String): List<Shown> {
        val (folder, notes) = app.folder(name, "Note" to note)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(note)
        // A quote of several lines shows the line ends its note has
        val nl = if ("\r\n" in note) "\r\n" else "\n"
        app.waitUntil("the pane is built") { textsOf(app.renderedItems).map { it.first.text.replace(nl, "\n") } == shownTexts }
        return textsOf(app.renderedItems).map { (text, editing) -> Shown(text, editing!!, editing.blockNow()!!) }
    }

    // The text as its field holds it once it has the caret. Its lines are those the note has now,
    // which every Annuler gives back: a later reading of a write made in between would have them
    // elsewhere
    private fun editorOf(shown: Shown) = NoteeShownTextEditor(shown.text, shown.block, shown.editing.copy(block = shown.block, blockNow = { shown.block }))

    // The styles and the tags of each character
    private fun looksOf(text: AnnotatedString): List<Set<Any>> = text.text.indices.map { index ->
        (text.spanStyles.filter { it.start <= index && index < it.end }.map { it.item } +
            text.getStringAnnotations(index, index + 1).map { it.tag to it.item }).toSet()
    }

    // The places a caret goes: not in the middle of an emoji, not inside a value
    private fun caretsOf(text: AnnotatedString, editor: NoteeShownTextEditor): List<Int> = (0..text.length).filter { at ->
        val isInAPair = at in 1 until text.length && (text.text[at - 1].isHighSurrogate() && text.text[at].isLowSurrogate() || text.text[at - 1] == '\r' && text.text[at] == '\n')
        !isInAPair && run { editor.startAt(at); editor.value.selection == TextRange(at) }
    }

    // What went wrong, each said once the whole note was gone through
    private val problems = mutableListOf<String>()

    private fun expect(isRight: Boolean, what: () -> String) {
        if (!isRight) problems += what()
    }

    private fun assertNoProblem() = assertTrue(
        problems.isEmpty(),
        "${problems.size} writes went wrong:\n" + problems.groupBy { it.substringBefore(' ') + it.substringAfter("' of '").substringAfter("' ").substringBefore(':') }
            .map { (kind, those) -> "${those.size} $kind, as\n  " + those.take(3).joinToString("\n  ") }.joinToString("\n"),
    )

    // The words a selection touches, whole: a mark of the toolbar takes them whole
    private fun wordsOf(text: String, from: Int, to: Int): IntRange {
        var start = from
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        var end = to
        while (end < text.length && !text[end].isWhitespace()) end++
        return start until end
    }

    private fun kindsOf(note: String) = parseNoteeBlocks(note).map { it::class }

    private fun show(text: String) = text.replace("\r", "\\r").replace("\n", "\\n")

    // The note is what it was but for one piece of text, inside the block's own lines
    private fun assertOnlyTheBlockChanged(before: String, after: String, block: NoteePaneBlock, what: String) {
        val end = block.start + block.text.length
        expect(before.substring(0, block.start) == after.take(block.start)) { "$what wrote before its block: '${show(after)}'" }
        expect(after.length >= block.start + (before.length - end)) { "$what ate into the note: '${show(after)}'" }
        expect(before.substring(end) == after.takeLast(before.length - end)) { "$what wrote after its block: '${show(after)}'" }
        expect(kindsOf(before) == kindsOf(after)) { "$what changed the blocks of the note: '${show(after)}'" }
        expect(after.replace("\r\n", "").none { it == '\r' } && ("\r\n" !in before || after.replace("\r\n", "").none { it == '\n' })) { "$what mixed the line ends: '${show(after)}'" }
    }

    // Annuler gives the note back in one step, Rétablir the same bytes as written, and Annuler again
    private fun assertOneStep(before: String, after: String, what: String) {
        app.ui { session.undo(app.bufferId) }
        assertEquals(before, app.editorText, "Annuler after $what")
        app.ui { session.redo(app.bufferId) }
        assertEquals(after, app.editorText, "Rétablir after $what")
        app.ui { session.undo(app.bufferId) }
        assertEquals(before, app.editorText, "Annuler again after $what")
    }

    // ---- A CARET: A FIELD'S VALUE, A FORMULA, CODE ----

    private fun inlineWritesAtEveryCaret(nl: String) = runBlocking {
        val note = noteOf(nl)
        val texts = open("Carets ${nl.length}", note)
        var written = 0
        val refused = mutableListOf<String>()
        for (shown in texts) {
            val text = shown.text.text
            val looks = looksOf(shown.text)
            for (caret in caretsOf(shown.text, editorOf(shown))) {
                // What the menu's « Valeur d'un champ » and its formula's card call, and what shows
                val writes: List<Triple<String, (NoteeShownTextEditor) -> Boolean, String>> = listOf(
                    Triple("value", { editor -> editor.writeAt(TextRange(caret)) { next -> paneValueSources("prix", next) } }, "30"),
                    Triple("formula", { editor -> editor.openFormulaField(TextRange(caret)); editor.writeFormula(" prix * 2 ") }, "60"),
                )
                for ((name, write, value) in writes) {
                    val what = "$name at $caret of '${show(text)}'"
                    val editor = editorOf(shown)
                    var isWritten = false
                    app.ui { isWritten = write(editor) }
                    val after = app.editorText
                    if (!isWritten) {
                        assertEquals(note, after, "$what was refused and wrote")
                        refused += what
                        continue
                    }
                    written++
                    // One source, written whole, nothing else touched
                    val sources = if (name == "value") listOf("\$prix", "\${prix}") else listOf("\${prix * 2}")
                    val start = shown.block.start
                    val isOneSource = sources.any { source ->
                        after.length == note.length + source.length && (start..start + shown.block.text.length).any { at ->
                            after.startsWith(source, at) && after.take(at) == note.take(at) && after.substring(at + source.length) == note.substring(at)
                        }
                    }
                    expect(isOneSource) { "$what wrote '${show(after)}'" }
                    // $prix is never written against a letter, a digit or a _ of the note, which its name would take
                    val bare = (start..start + shown.block.text.length).firstOrNull { at -> after.length == note.length + 5 && after.startsWith("\$prix", at) && after.take(at) == note.take(at) && after.substring(at + 5) == note.substring(at) }
                    expect(bare == null || after.getOrNull(bare + 5)?.let { it.isLetterOrDigit() || it == '_' } != true) { "$what, before a letter, has no braces: '${show(after)}'" }
                    assertOnlyTheBlockChanged(note, after, shown.block, what)
                    // The value where the caret was, the caret after it, the rest as it showed
                    expect(text.substring(0, caret) + value + text.substring(caret) == editor.value.text) { "$what shows '${show(editor.value.text)}': '${show(after)}'" }
                    expect(TextRange(caret + value.length) == editor.value.selection) { "$what left the caret at ${editor.value.selection}" }
                    val looksAfter = looksOf(editor.value.annotatedString)
                    expect(looks == looksAfter.take(caret) + looksAfter.drop(caret + value.length)) { "$what changed how the text around it looks: '${show(after)}'" }
                    assertOneStep(note, after, what)
                }

                // Code: offered in a word, which it wraps or unwraps
                val editor = editorOf(shown)
                if (!editor.isInAWord(TextRange(caret))) continue
                val what = "code at $caret of '${show(text)}'"
                app.ui { editor.formatAt(TextRange(caret), PaneMark.Code.function) }
                val after = app.editorText
                if (after == note) {
                    refused += what
                    continue
                }
                written++
                expect(note.filter { it != '`' } == after.filter { it != '`' } && kotlin.math.abs(after.length - note.length) == 2) { "$what wrote more than its two marks: '${show(after)}'" }
                assertOnlyTheBlockChanged(note, after, shown.block, what)
                expect(text == editor.value.text) { "$what shows other words: '${show(editor.value.text)}'" }
                // The word at the caret and no other changed its look
                val word = wordsOf(text, caret, caret)
                val looksAfter = looksOf(editor.value.annotatedString)
                expect(looks.take(word.first) + looks.drop(word.last + 1) == looksAfter.take(word.first) + looksAfter.drop(word.last + 1)) { "$what changed the look of other words: '${show(after)}'" }
                expect(looks.subList(word.first, word.last + 1) != looksAfter.subList(word.first, word.last + 1)) { "$what changed nothing that shows: '${show(after)}'" }
                assertOneStep(note, after, what)
            }
        }
        println("PaneTextMenuWritesTest carets ${nl.length}: $written written, ${refused.size} refused")
        assertNoProblem()
        // Refused only against a mark no way of writing keeps, or code where its marks would show
        assertTrue(written > 400, "only $written writes")
        assertTrue(refused.size * 5 <= written, "refused ${refused.size} for $written written: $refused")
    }

    @Test
    fun aValueAFormulaAndCodeAtEveryCaretOfEveryKindOfText() = inlineWritesAtEveryCaret("\n")

    @Test
    fun aValueAFormulaAndCodeAtEveryCaretOfANoteOfCrLfLines() = inlineWritesAtEveryCaret("\r\n")

    // ---- A SELECTION: THE MARKS AND A COLOUR ----

    // Where a selection starts and ends: the ends of the text, and by each change of look, each
    // emoji, each line end
    private fun selectionEndsOf(text: AnnotatedString, carets: List<Int>): List<Int> {
        val looks = looksOf(text)
        val changes = (1 until text.length).filter { looks[it] != looks[it - 1] || text.text[it] == '\n' || text.text[it - 1] == '\n' || text.text[it].isHighSurrogate() || text.text[it - 1].isLowSurrogate() }
        val around = changes.flatMap { listOf(it - 2, it, it + 1) }
        return (listOf(0, 2, text.length - 1, text.length) + around).filter { it in carets }.distinct().sorted()
    }

    private fun marksOnSelections(nl: String) = runBlocking {
        val note = noteOf(nl)
        val texts = open("Selections ${nl.length}", note)
        val actions: List<Pair<String, (TextAndSelection) -> TextAndSelection>> =
            PaneMark.entries.map { it.name to it.function } + ("Red" to { text: TextAndSelection -> text.toggleTextColor(TextColor.Red) })
        var written = 0
        var tried = 0
        for (shown in texts) {
            val text = shown.text.text
            val looks = looksOf(shown.text)
            val ends = selectionEndsOf(shown.text, caretsOf(shown.text, editorOf(shown)))
            for (from in ends) for (to in ends) {
                if (from >= to) continue
                for ((name, function) in actions) {
                    val what = "$name on $from..$to '${show(text.substring(from, to))}' of '${show(text)}'"
                    tried++
                    val editor = editorOf(shown)
                    app.ui { editor.formatAt(TextRange(from, to), function) }
                    val after = app.editorText
                    if (after == note) continue
                    written++
                    assertOnlyTheBlockChanged(note, after, shown.block, what)
                    expect(text == editor.value.text) { "$what shows other words: '${show(after)}'" }
                    expect(TextRange(from, to) == editor.value.selection) { "$what moved the selection to ${editor.value.selection}" }
                    // « Effacer » clears the lines the selection touches, as the toolbar's button does
                    val words = if (name != PaneMark.Clear.name) wordsOf(text, from, to) else
                        (text.lastIndexOf('\n', from - 1) + 1) until (text.indexOf('\n', to).takeIf { it >= 0 } ?: text.length)
                    val looksAfter = looksOf(editor.value.annotatedString)
                    expect(looks.take(words.first) + looks.drop(words.last + 1) == looksAfter.take(words.first) + looksAfter.drop(words.last + 1)) { "$what changed the look of words it did not touch: '${show(after)}'" }
                    expect(looks.subList(words.first, words.last + 1) != looksAfter.subList(words.first, words.last + 1)) { "$what wrote and changed nothing that shows: '${show(after)}'" }
                    assertOneStep(note, after, what)
                }
            }
        }
        println("PaneTextMenuWritesTest marks ${nl.length}: $written written of $tried")
        assertNoProblem()
        assertTrue(written * 2 > tried, "only $written of $tried marks were written")
    }

    @Test
    fun eachMarkOnSelectionsOfEveryKindOfText() = marksOnSelections("\n")

    @Test
    fun eachMarkOnSelectionsOfANoteOfCrLfLines() = marksOnSelections("\r\n")

    // ---- A NOTE WITH NO BLOCK ----

    // Every kind, into every shape of a note with no block: the blank lines it had are all still
    // there, around one block, in the note's own line ends
    @Test
    fun aBlockWrittenIntoANoteWithNoBlockKeepsItsBlankLines() = runBlocking {
        val shapes = listOf("", "\n", "\n\n\n", "\r\n\r\n", "  ", "  \n", "\t\r\n", " \n \n ")
        val kinds = PaneInsertKind.entries.filter { it != PaneInsertKind.Text && it != PaneInsertKind.Picture && it != PaneInsertKind.File && it != PaneInsertKind.NoteLink }
        for ((index, text) in shapes.withIndex()) {
            val (_, notes) = app.folder("Shape $index", "Note" to text)
            session.openNote(notes.single().id)
            app.waitForEditorText(text)
            for (kind in kinds) {
                val what = "$kind into '${show(text)}'"
                val words = kind.words.map { getString(it) }
                var isWritten = false
                app.ui { isWritten = session.writePaneInsert(PanePlace(app.bufferId, text, IntRange.EMPTY), kind.toolbarWrite(words)!!) }
                val after = app.editorText
                assertTrue(isWritten, "nothing was written: $what")
                assertEquals(1, parseNoteeBlocks(after).count { it !is NoteeBlock.Blank }, "$what gave '${show(after)}'")
                assertTrue((0..text.length).any { at -> after.startsWith(text.take(at)) && after.endsWith(text.drop(at)) && after.length > text.length }, "$what lost a blank line: '${show(after)}'")
                if ("\r\n" in text) assertTrue(after.replace("\r\n", "").none { it == '\n' || it == '\r' }, "$what mixed the line ends: '${show(after)}'")
                assertOneStep(text, after, what)
            }
        }
    }

    // A block written into a note with no block right after keys typed in the editor is a step of
    // its own: Annuler takes the block away and leaves what the keys typed
    @Test
    fun aBlockWrittenIntoANoteWithNoBlockRightAfterKeysIsAStepOfItsOwn() = runBlocking {
        val (_, notes) = app.folder("Keys", "Note" to "\n")
        session.openNote(notes.single().id)
        app.waitForEditorText("\n")
        val typed = " \n"
        app.ui { session.edit(app.bufferId, EditKind.EditorKeys) { TextFieldValue(typed, TextRange(1)) } }
        var isWritten = false
        app.ui { isWritten = session.writePaneInsert(PanePlace(app.bufferId, typed, IntRange.EMPTY), PaneInsertKind.Divider.toolbarWrite(emptyList())!!) }
        assertTrue(isWritten && "---" in app.editorText, "no divider was written: '${show(app.editorText)}'")
        app.ui { session.undo(app.bufferId) }
        assertEquals(typed, app.editorText, "Annuler took the keys away with the block")
        app.ui { session.undo(app.bufferId) }
        assertEquals("\n", app.editorText)
    }
}
