package com.melanoxy.noteelus.notee

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteePiece
import com.melanoxy.noteelus.core.notee.NoteePieceLanding
import com.melanoxy.noteelus.core.notee.isNoteeSpace
import com.melanoxy.noteelus.core.notee.noteePieceMoveEdits
import com.melanoxy.noteelus.core.notee.noteePieceMoved
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import com.melanoxy.noteelus.data.repository.noteRepository.FakeFolderDao
import com.melanoxy.noteelus.data.repository.noteRepository.FakeNoteDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.ui.screens.composition.writePanePieceMove
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// Random notes, random moves of a line or an item, and what each move must give, read from a model
// of the note written apart from the move: its parts in order, a paragraph by its lines, a list by
// each item's level and lines, any other part by its text. A move gives what the model gives, or
// writes nothing; in a note where nothing around a part can make it read otherwise it must write.
// Each move written loses no line, writes no line twice and joins none, keeps the note's line ends,
// is one edit, and Annuler gives the text back through the editor's own session
class NoteePieceMovePropertyTest {

    // ---- RANDOM NOTES ----

    // A clean note has no line that reads otherwise next to other lines, as a | line or an indented
    // one, an empty line at least between two parts, and lists indented two spaces a level
    private class Note(val text: String, val isClean: Boolean)

    private fun noteOf(random: Random): Note {
        val isClean = random.nextInt(3) == 0
        val eol = if (random.nextInt(3) == 0) "\r\n" else "\n"
        var counter = 0
        fun word() = "t${counter++}"
        fun trailing() = if (!isClean && random.nextInt(8) == 0) "  " else ""

        fun paragraph(): List<String> = List(1 + random.nextInt(4)) {
            if (!isClean && random.nextInt(7) == 0) {
                when (random.nextInt(8)) {
                    0 -> "${word()} | ${word()}"
                    1 -> "--|--"
                    2 -> "Table: ${word()}"
                    3 -> "  ${word()} indented"
                    4 -> "\t${word()} tabbed"
                    5 -> "  - ${word()}"
                    6 -> "|${word()}"
                    else -> "  1. ${word()}"
                }
            } else "${word()} ${word()}${trailing()}"
        }

        fun list(): List<String> {
            val lines = mutableListOf<String>()
            val isDeep = !isClean && random.nextInt(8) == 0
            val deepest = if (isDeep) 9 else 2
            val isNumbered = random.nextInt(3) == 0
            var level = 0
            repeat(1 + random.nextInt(if (isDeep) 10 else 5)) { index ->
                level = if (index == 0) 0 else random.nextInt(minOf(level + 1, deepest) + 1)
                val unit = if (isClean) 2 else listOf(2, 2, 2, 3, 4).random(random)
                val indent = if (!isClean && random.nextInt(12) == 0) "\t".repeat(level) else " ".repeat(level * unit)
                val mark = if (isNumbered) "${index + 1}. " else listOf("- ", "* ", "- [ ] ", "- [x] ", "1) ").random(random)
                val text = if (!isClean && random.nextInt(12) == 0) "--" else word()
                lines += "$indent$mark$text${trailing()}"
                if (random.nextInt(5) == 0) lines += "$indent  ${word()} more${trailing()}"
                if (!isClean && random.nextInt(15) == 0) lines += "$indent  # ${word()}"
            }
            return lines
        }

        fun other(): List<String> = when (random.nextInt(if (isClean) 6 else 10)) {
            0 -> listOf("# ${word()}")
            1 -> listOf("---")
            2 -> listOf("> ${word()}")
            3 -> (if (random.nextBoolean()) listOf("Table: ${word()}") else emptyList()) +
                listOf("| ${word()} | ${word()} |", "|---|---|", "| ${word()} | ${word()} |")
            4 -> listOf("```", word(), "```")
            5 -> listOf("::var[${word()}]{${word()}=1}")
            6 -> listOf("```")
            7 -> listOf(":::")
            8 -> listOf(":::details[${word()}]")
            else -> listOf("::${word()}[")
        }

        fun blocks(depth: Int, count: Int): List<String> {
            val lines = mutableListOf<String>()
            repeat(count) { index ->
                if (index > 0) {
                    val blanks = if (isClean) 1 + random.nextInt(3) else random.nextInt(4)
                    repeat(blanks) { lines += if (!isClean && random.nextInt(6) == 0) "  " else "" }
                }
                lines += when (random.nextInt(10)) {
                    in 0..3 -> paragraph()
                    in 4..6 -> list()
                    7 -> if (depth < 2) listOf(":::details[${word()}]", "") + blocks(depth + 1, 1 + random.nextInt(3)) + listOf("", ":::") else paragraph()
                    else -> other()
                }
            }
            return lines
        }

        val start = if (!isClean && random.nextInt(5) == 0) List(1 + random.nextInt(2)) { "" } else emptyList()
        val text = (start + blocks(0, 2 + random.nextInt(5))).joinToString(eol) + if (random.nextBoolean()) eol else ""
        val bom = if (!isClean && random.nextInt(20) == 0) "\uFEFF" else ""
        return Note(bom + text, isClean)
    }

    // ---- THE MODEL ----

    private sealed class Shape {
        data class Para(val lines: List<String>) : Shape()
        data class Items(val items: List<Item>) : Shape()
        data class Box(val opener: String, val closer: String, val inner: List<Shape>) : Shape()
        data class Other(val kind: String, val text: String) : Shape()
    }

    // An item by its level and its lines, each without its indent: the moves change only that
    private data class Item(val level: Int, val lines: List<String>)

    private class Group(val path: List<Int>, val parts: List<NoteeBlock>)

    private fun partsOf(blocks: List<NoteeBlock>) = blocks.filter { it !is NoteeBlock.Blank }

    private fun groupsOf(parts: List<NoteeBlock>, path: List<Int> = emptyList()): List<Group> =
        listOf(Group(path, parts)) + parts.withIndex().flatMap { (index, part) ->
            if (part is NoteeBlock.Container) groupsOf(partsOf(part.blocks), path + index) else emptyList()
        }

    // The lines from start to end without their line ends; a line end at end starts no line
    private fun linesIn(text: String, start: Int, end: Int): List<String> {
        val lines = mutableListOf<String>()
        var lineStart = start
        var index = start
        while (index < end) {
            val char = text[index]
            if (char == '\n' || char == '\r') {
                lines += text.substring(lineStart, index)
                index += if (char == '\r' && text.getOrNull(index + 1) == '\n') 2 else 1
                lineStart = index
            } else index++
        }
        if (lineStart < end || lines.isEmpty()) lines += text.substring(lineStart, end)
        return lines
    }

    private fun String.withoutIndent() = trimStart { it.isNoteeSpace() }

    private fun itemsOf(text: String, list: NoteeBlock.ItemList): List<Item> = list.items.mapIndexed { index, item ->
        Item(item.level, linesIn(text, item.start, list.items.getOrNull(index + 1)?.start ?: list.end).map { it.withoutIndent() })
    }

    private fun shapesOf(text: String, parts: List<NoteeBlock>): List<Shape> = parts.map { part ->
        when (part) {
            is NoteeBlock.Paragraph -> Shape.Para(linesIn(text, part.start, part.end))
            is NoteeBlock.ItemList -> Shape.Items(itemsOf(text, part))
            is NoteeBlock.Container -> linesIn(text, part.start, part.end).let { Shape.Box(it.first(), it.last(), shapesOf(text, partsOf(part.blocks))) }
            else -> Shape.Other(part::class.simpleName.orEmpty(), text.substring(part.start, part.end))
        }
    }

    // The whole note's shapes with the group at path replaced
    private fun treeWith(text: String, parts: List<NoteeBlock>, path: List<Int>, group: List<Shape>): List<Shape> {
        if (path.isEmpty()) return group
        val shapes = shapesOf(text, parts).toMutableList()
        val container = parts[path.first()] as NoteeBlock.Container
        shapes[path.first()] = (shapes[path.first()] as Shape.Box).copy(inner = treeWith(text, partsOf(container.blocks), path.drop(1), group))
        return shapes
    }

    // The group with the piece's part replaced by what it leaves, gone for null, and the new part
    // next to the target
    private fun placedNextTo(shapes: List<Shape>, sourceIndex: Int, left: Shape?, targetIndex: Int, after: Boolean, alone: Shape): List<Shape> {
        val result = shapes.toMutableList()
        val at = if (after) targetIndex + 1 else targetIndex
        result.add(at, alone)
        val source = if (at <= sourceIndex) sourceIndex + 1 else sourceIndex
        if (left == null) result.removeAt(source) else result[source] = left
        return result
    }

    // What the group must read once moved, by the rules of the pane-editable design, or null when
    // the move must write nothing
    private fun expectedOf(text: String, group: Group, sourceIndex: Int, piece: NoteePiece, targetIndex: Int, landing: NoteePieceLanding): List<Shape>? {
        val parts = group.parts
        val shapes = shapesOf(text, parts).toMutableList()
        val target = parts[targetIndex]
        val isFenceOrCard = target is NoteeBlock.UnclosedFence || target is NoteeBlock.ContainerCard
        fun isOwnPlace(after: Boolean) = targetIndex == sourceIndex || after && targetIndex == sourceIndex - 1 || !after && targetIndex == sourceIndex + 1
        when (piece) {
            is NoteePiece.Line -> {
                val lines = (shapes[sourceIndex] as? Shape.Para)?.lines ?: return null
                val line = lines[piece.line]
                val isWhole = lines.size == 1
                val left = lines.toMutableList().apply { removeAt(piece.line) }
                when (landing) {
                    is NoteePieceLanding.NextTo -> {
                        if (if (isWhole) isOwnPlace(landing.after) else isFenceOrCard) return null
                        return placedNextTo(shapes, sourceIndex, if (isWhole) null else Shape.Para(left), targetIndex, landing.after, Shape.Para(listOf(line)))
                    }
                    is NoteePieceLanding.IntoParagraph -> {
                        if (target !is NoteeBlock.Paragraph) return null
                        val into = (shapes[targetIndex] as Shape.Para).lines
                        if (landing.before !in 0..into.size) return null
                        if (targetIndex == sourceIndex) {
                            if (landing.before == piece.line || landing.before == piece.line + 1) return null
                            val rank = if (landing.before > piece.line) landing.before - 1 else landing.before
                            shapes[sourceIndex] = Shape.Para(left.toMutableList().apply { add(rank, line) })
                            return shapes
                        }
                        shapes[targetIndex] = Shape.Para(into.toMutableList().apply { add(landing.before, line) })
                        if (isWhole) shapes.removeAt(sourceIndex) else shapes[sourceIndex] = Shape.Para(left)
                        return shapes
                    }
                    is NoteePieceLanding.IntoList -> return null
                }
            }
            is NoteePiece.Item -> {
                val items = (shapes[sourceIndex] as? Shape.Items)?.items ?: return null
                val first = piece.item
                var last = first
                while (last < items.lastIndex && items[last + 1].level > items[first].level) last++
                val takenLevel = items[first].level
                val isWhole = first == 0 && last == items.lastIndex
                val taken = items.subList(first, last + 1)
                val left = items.subList(0, first) + items.subList(last + 1, items.size)
                // Its own items keep their depth under it, the eighth level at most
                fun movedAt(level: Int) = taken.map { it.copy(level = it.level - takenLevel + level) }.takeIf { moved -> moved.all { it.level <= 7 } }
                when (landing) {
                    is NoteePieceLanding.NextTo -> {
                        if (if (isWhole) isOwnPlace(landing.after) else isFenceOrCard) return null
                        return placedNextTo(shapes, sourceIndex, if (isWhole) null else Shape.Items(left), targetIndex, landing.after, Shape.Items(movedAt(0) ?: return null))
                    }
                    is NoteePieceLanding.IntoParagraph -> return null
                    is NoteePieceLanding.IntoList -> {
                        if (target !is NoteeBlock.ItemList) return null
                        val into = (shapes[targetIndex] as Shape.Items).items
                        val isOwn = targetIndex == sourceIndex
                        if (landing.before !in 0..into.size || isOwn && landing.before in first + 1..last) return null
                        val remaining = if (isOwn) left else into
                        val rank = if (isOwn && landing.before > last) landing.before - taken.size else landing.before
                        val lowest = remaining.getOrNull(rank)?.level ?: 0
                        val deepest = minOf(7, remaining.getOrNull(rank - 1)?.let { it.level + 1 } ?: 0)
                        if (landing.level !in lowest..deepest) return null
                        if (isOwn && rank == first && landing.level == takenLevel) return null
                        val joined = Shape.Items(remaining.toMutableList().apply { addAll(rank, movedAt(landing.level) ?: return null) })
                        if (isOwn) {
                            shapes[sourceIndex] = joined
                            return shapes
                        }
                        shapes[targetIndex] = joined
                        if (isWhole) shapes.removeAt(sourceIndex) else shapes[sourceIndex] = Shape.Items(left)
                        return shapes
                    }
                }
            }
        }
    }

    // The lines the piece takes, as the text has them
    private fun takenLinesOf(text: String, source: NoteeBlock, piece: NoteePiece): List<String> = when (piece) {
        is NoteePiece.Line -> listOf(linesIn(text, source.start, source.end)[piece.line])
        is NoteePiece.Item -> {
            val items = (source as NoteeBlock.ItemList).items
            var last = piece.item
            while (last < items.lastIndex && items[last + 1].level > items[piece.item].level) last++
            linesIn(text, items[piece.item].start, items.getOrNull(last + 1)?.start ?: source.end)
        }
    }

    private fun isBlank(line: String) = line.all { it.isNoteeSpace() || it == '\uFEFF' }

    private fun lineEndsOf(text: String) = Regex("\r\n|\r|\n").findAll(text).map { it.value }.toSet()

    // ---- THE MOVES ----

    private class Counts {
        var notes = 0
        var moves = 0
        var written = 0
        var refusedByTheRules = 0
        var refusedByTheReading = 0
        var undone = 0
        var refusedThroughTheSession = 0
        var behindTheEditor = 0
    }

    @Test
    fun randomMovesLoseNothingAndWriteWhatTheyMean() = runTest {
        val noteDao = FakeNoteDao()
        val session = NoteEditorSession(noteDao, FakeFolderDao(noteDao), backgroundScope, 500L, testTimeSource) { AnnotatedString(it) }
        runCurrent()
        val counts = Counts()
        val random = Random(20261112)
        repeat(NOTES) { noteIndex ->
            val note = noteOf(random)
            val text = note.text
            val parts = partsOf(parseNoteeBlocks(text))
            val groups = groupsOf(parts)
            val withPieces = groups.filter { group -> group.parts.any { it is NoteeBlock.Paragraph || it is NoteeBlock.ItemList } }
            if (withPieces.isEmpty()) return@repeat
            counts.notes++
            repeat(MOVES_PER_NOTE) { moveIndex ->
                val group = withPieces.random(random)
                val sources = group.parts.indices.filter { group.parts[it] is NoteeBlock.Paragraph || group.parts[it] is NoteeBlock.ItemList }
                val sourceIndex = sources.random(random)
                val source = group.parts[sourceIndex]
                val sourceRange = source.start until source.end
                val piece = if (source is NoteeBlock.Paragraph) {
                    NoteePiece.Line(sourceRange, random.nextInt(linesIn(text, source.start, source.end).size))
                } else NoteePiece.Item(sourceRange, random.nextInt((source as NoteeBlock.ItemList).items.size))
                fun anyOf(kind: (NoteeBlock) -> Boolean): Int {
                    val ofKind = group.parts.indices.filter { kind(group.parts[it]) }
                    return if (ofKind.isNotEmpty() && random.nextInt(6) > 0) ofKind.random(random) else group.parts.indices.random(random)
                }
                var targetIndex = group.parts.indices.random(random)
                var isElsewhere = false
                val landing: NoteePieceLanding = when (random.nextInt(12)) {
                    in 0..3 -> NoteePieceLanding.NextTo(group.parts[targetIndex].let { it.start until it.end }, random.nextBoolean())
                    in 4..6 -> {
                        targetIndex = anyOf { it is NoteeBlock.Paragraph }
                        val target = group.parts[targetIndex]
                        val count = if (target is NoteeBlock.Paragraph) linesIn(text, target.start, target.end).size else 2
                        NoteePieceLanding.IntoParagraph(target.start until target.end, random.nextInt(count + 2) - if (random.nextInt(20) == 0) 1 else 0)
                    }
                    in 7..10 -> {
                        targetIndex = anyOf { it is NoteeBlock.ItemList }
                        val target = group.parts[targetIndex]
                        val count = (target as? NoteeBlock.ItemList)?.items?.size ?: 2
                        val level = if (random.nextInt(10) == 0) random.nextInt(10) else random.nextInt(4)
                        NoteePieceLanding.IntoList(target.start until target.end, random.nextInt(count + 2), level)
                    }
                    else -> {
                        // Into a part of another list of parts: out of its section, or into one
                        val elsewhere = groups.filter { it !== group }.flatMap { it.parts }
                        if (elsewhere.isEmpty()) NoteePieceLanding.NextTo(sourceRange, true) else {
                            isElsewhere = true
                            val target = elsewhere.random(random)
                            when (target) {
                                is NoteeBlock.Paragraph -> NoteePieceLanding.IntoParagraph(target.start until target.end, 0)
                                is NoteeBlock.ItemList -> NoteePieceLanding.IntoList(target.start until target.end, 0, 0)
                                else -> NoteePieceLanding.NextTo(target.start until target.end, random.nextBoolean())
                            }
                        }
                    }
                }
                if (!isElsewhere && landing is NoteePieceLanding.NextTo && landing.block == sourceRange && targetIndex != sourceIndex) targetIndex = sourceIndex
                counts.moves++
                val what = "note $noteIndex, move $moveIndex: $piece to $landing in\n${text.visible()}"

                val result = noteePieceMoved(text, piece, landing)
                val edits = noteePieceMoveEdits(text, piece, landing)
                assertEquals(result == null, edits == null, "the edits and the text agree, $what")
                val expected = if (isElsewhere) null else expectedOf(text, group, sourceIndex, piece, targetIndex, landing)
                // A move refused writes nothing, through the session too
                fun writesNothing() {
                    if ((counts.refusedByTheRules + counts.refusedByTheReading) % 50 != 0) return
                    val bufferId = session.editorStateFlow.value.bufferId
                    session.edit(bufferId) { TextFieldValue(text) }
                    assertTrue(!session.writePanePieceMove(bufferId, text, piece, landing), "the session writes nothing, $what")
                    assertEquals(text, session.editorStateFlow.value.textFieldValue.text)
                    counts.refusedThroughTheSession++
                }
                if (expected == null) {
                    if (result != null) fail("a move the rules refuse wrote\n${result.visible()}\n$what")
                    counts.refusedByTheRules++
                    writesNothing()
                    return@repeat
                }
                if (result == null) {
                    if (note.isClean) fail("a clean note refused a move the rules allow, $what")
                    counts.refusedByTheReading++
                    writesNothing()
                    return@repeat
                }
                counts.written++

                // What the model says, the parts of the other sections as they were
                val tree = shapesOf(result, partsOf(parseNoteeBlocks(result)))
                assertEquals(treeWith(text, parts, group.path, expected), tree, "the note reads as the move means\n${result.visible()}\n$what")

                // No line lost, none twice, none joined: the lines the piece takes may change their
                // indent only, and only for an item
                val taken = takenLinesOf(text, source, piece).filterNot(::isBlank)
                val rest = text.removePrefix("\uFEFF").split(Regex("\r\n|\r|\n")).filterNot(::isBlank).toMutableList()
                taken.forEach { assertTrue(rest.remove(it), "the taken line $it is in the note") }
                val written = result.removePrefix("\uFEFF").split(Regex("\r\n|\r|\n")).filterNot(::isBlank).toMutableList()
                rest.forEach { line -> assertTrue(written.remove(line), "the line «$line» is still in the note as it was\n${result.visible()}\n$what") }
                if (piece is NoteePiece.Line) assertEquals(taken.sorted(), written.sorted(), "the line moved as it was, $what")
                else assertEquals(taken.map { it.withoutIndent() }.sorted(), written.map { it.withoutIndent() }.sorted(), "the items moved as they were, $what")

                // The note's own line ends, one edit, and Annuler gives the text back
                if (lineEndsOf(text).isNotEmpty()) assertTrue((lineEndsOf(result) - lineEndsOf(text)).isEmpty(), "the note's line ends only\n${result.visible()}\n$what")
                val edit = edits!!.single()
                assertEquals(result, text.withNoteeEdits(listOf(edit)))
                for (offset in listOf(edit.start, edit.end)) {
                    assertTrue(offset == 0 || offset >= text.length || !(text[offset - 1] == '\r' && text[offset] == '\n'), "no edit between a \\r and its \\n, $what")
                }
                if (counts.written % 25 == 0) {
                    val bufferId = session.editorStateFlow.value.bufferId
                    session.edit(bufferId) { TextFieldValue(text) }
                    assertTrue(session.writePanePieceMove(bufferId, text, piece, landing), "the session writes it, $what")
                    assertEquals(result, session.editorStateFlow.value.textFieldValue.text)
                    session.undo(bufferId)
                    assertEquals(text, session.editorStateFlow.value.textFieldValue.text, "Annuler gives the note back, $what")
                    counts.undone++
                    // The pane behind the editor, which has one more key: the move it saw writes nothing
                    val typed = text + "x"
                    session.edit(bufferId) { TextFieldValue(typed) }
                    assertTrue(!session.writePanePieceMove(bufferId, text, piece, landing), "a pane behind the editor writes nothing, $what")
                    assertEquals(typed, session.editorStateFlow.value.textFieldValue.text)
                    counts.behindTheEditor++
                }
            }
        }
        println(
            "NoteePieceMovePropertyTest: ${counts.notes} notes, ${counts.moves} moves: ${counts.written} written, " +
                "${counts.refusedByTheRules} refused by the rules, ${counts.refusedByTheReading} refused as the note would read otherwise, " +
                "${counts.undone} undone through the session, ${counts.refusedThroughTheSession} refused through the session, " +
                "${counts.behindTheEditor} seen by a pane behind the editor"
        )
        assertTrue(counts.written > counts.moves / 5, "enough moves are written to say something")
        assertTrue(counts.refusedThroughTheSession > 100 && counts.behindTheEditor > 100, "the session is asked often enough")
    }

    private fun String.visible() = replace("\r", "\\r").replace("\n", "\\n\n").replace("\t", "\\t")

    private companion object {
        const val NOTES = 4000
        const val MOVES_PER_NOTE = 25
    }
}
