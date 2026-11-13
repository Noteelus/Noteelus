package com.melanoxy.noteelus.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// The identifiers the editor folds: what it shows of a ::note line and of a file's line, and the
// guard that keeps every edit of the field from cutting one, at every caret
class NoteeEditorFoldsTest {

    private val words = NoteeFoldWords("image", "vidéo", "son", "fichier")
    private val link = "e7f2880a-6950-4820-8328-3d3663528768"
    private val file = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"

    private fun shownOf(text: String, names: Map<String, String> = emptyMap(), isShort: Boolean = false, columns: Int = 0): String {
        val folds = noteeFoldsOf(text, { names[it] }, words, isShort)
        val results = folds.map { NoteeShownResult(it.start, it.end, it.shown, isError = false, isBefore = true, way = NoteeResultWay.Fold) }
        return NoteeTableAligner().viewOf(text, columns, results).shown?.text ?: text
    }

    @Test
    fun theLinksAndTheFilesShowTheirNamesAndTheNoteKeepsItsIdentifiers() {
        val note = "::note[Projet Atlas : suivi]{suivi=$link}\n\n![oui]($file.mp4){w=33%}\n\nVoir [le devis](${file.replace('4', '5')}.pdf) et ![]($file) ici."
        assertEquals(
            "::note[Projet Atlas : suivi]{suivi}\n\n![oui](concert.mp4){w=33%}\n\nVoir [le devis](fichier.pdf) et ![](fichier) ici.",
            shownOf(note, mapOf("$file.mp4" to "concert.mp4")),
        )
        // Unknown on this device: by its kind
        assertEquals("![oui](vidéo.mp4){w=33%}", shownOf("![oui]($file.mp4){w=33%}"))
        assertEquals("![a](image.PNG) ![b](son.m4a)", shownOf("![a]($file.PNG) ![b](${file.replace('a', 'b')}.m4a)"))
        // The other way: the identifiers shortened
        assertEquals("::note[x]{suivi=e7f2…}\n![oui](4a64….mp4)", shownOf("::note[x]{suivi=$link}\n![oui]($file.mp4)", isShort = true))
        // A link with settings after it, a uuid in capitals
        assertEquals("::note{suivi carte}", shownOf("::note{suivi=${link.uppercase()} carte}"))
    }

    @Test
    fun onlyTheShapesTheAppWritesAreFoldedAndNeverInCode() {
        val kept = listOf(
            "::note[x]{suivi=pas-un-uuid}",
            "::note[x]{suivi=\"$link\"}",
            "::notes[x]{suivi=$link}",
            "texte ::note[x]{suivi=$link}",
            "![a](plage.png)",
            "![a]($file.mp4 \"titre\")",
            "![a](https://exemple.fr/$file.png)",
            "```\n::note[x]{suivi=$link}\n![a]($file.png)\n```",
        )
        for (text in kept) assertEquals(text, shownOf(text), text)
        // A table's cell: the column lined up with the name
        val table = "| Pièce | Photo |\n|---|---|\n| Cuisine | ![a]($file.png) |\n| Salon | rien |"
        assertEquals(
            "| Pièce   | Photo           |\n|---------|-----------------|\n| Cuisine | ![a](image.png) |\n| Salon   | rien            |",
            shownOf(table, columns = 200),
        )
    }

    // ---- THE GUARD, AT EVERY CARET ----

    private fun Random.uuid(): String {
        val hex = "0123456789abcdef"
        fun part(length: Int) = (0 until length).map { hex[nextInt(16)] }.joinToString("")
        val uuid = "${part(8)}-${part(4)}-${part(4)}-${part(4)}-${part(12)}"
        return if (nextInt(6) == 0) uuid.uppercase() else uuid
    }

    private fun Random.note(): Pair<String, List<String>> {
        val uuids = mutableListOf<String>()
        fun fresh() = uuid().also { uuids += it }
        val eol = if (nextInt(4) == 0) "\r\n" else "\n"
        val lines = (0 until nextInt(3, 9)).map {
            when (nextInt(9)) {
                0 -> "::note[Projet Atlas : suivi]{suivi=${fresh()}}"
                1 -> "::note{lien=${fresh()} carte}"
                2 -> "![oui](${fresh()}.mp4){w=33%}"
                3 -> "![${listOf("", "photo", "a]b".replace("]", "\\]")).random(this)}](${fresh()})"
                4 -> "Voir ![a](${fresh()}.png) et [le devis](${fresh()}.pdf) ici."
                5 -> "| Pièce | ![a](${fresh()}.jpg) |"
                6 -> "```$eol![a](${fresh()}.png)$eol```"
                7 -> ""
                else -> "Du texte, des accents : é, et un } et un ( pour voir."
            }
        }
        return lines.joinToString(eol) to uuids
    }

    // Whether a uuid of the note is cut in the text: a part of it there without the rest
    private fun cutIn(text: String, uuids: List<String>): String? {
        for (uuid in uuids) {
            val head = uuid.take(9)
            val tail = uuid.takeLast(13)
            var at = text.indexOf(head)
            while (at >= 0) {
                if (!text.startsWith(uuid, at)) return uuid
                at = text.indexOf(head, at + 1)
            }
            at = text.indexOf(tail)
            while (at >= 0) {
                if (at < 23 || !text.startsWith(uuid, at - 23)) return uuid
                at = text.indexOf(tail, at + 1)
            }
        }
        return null
    }

    @Test
    fun noEditAtAnyCaretCutsAnIdentifierAndTheEditsAwayFromThemAreAsTyped() {
        val random = Random(13_11_21)
        var edits = 0
        var guarded = 0
        val foldsOf = { text: String -> noteeFoldsOf(text, { null }, words) }
        repeat(250) { round ->
            val (note, allUuids) = random.note()
            val folds = foldsOf(note)
            // The identifiers folded are kept whole; one in code is the note's text as any other
            val uuids = folds.map { note.substring(it.idStart, it.idStart + 36) }
            // The note shows no identifier it folds
            val shown = shownOf(note)
            for (fold in folds) assertTrue(note.substring(fold.idStart, fold.idEnd) !in shown, "round $round: ${note.substring(fold.idStart, fold.idEnd)} shown in\n$shown")
            fun touches(from: Int, to: Int) = folds.any { fold ->
                if (from == to) from > fold.start && from < fold.end else from < fold.end && to > fold.start && (from > fold.start || to < fold.end)
            }
            for (caret in 0..note.length) {
                val selectionEnd = (caret + random.nextInt(0, 60)).coerceAtMost(note.length)
                val cases = listOf(
                    Triple("a letter", caret to caret, Triple(note.substring(0, caret) + "x" + note.substring(caret), caret + 1, caret + 1)),
                    Triple("⌫", caret to caret, if (caret == 0) null else Triple(note.removeRange(caret - 1, caret), caret - 1, caret - 1)),
                    Triple("⌦", caret to caret, if (caret == note.length) null else Triple(note.removeRange(caret, caret + 1), caret, caret)),
                    Triple("a paste over a selection", caret to selectionEnd, Triple(note.substring(0, caret) + "yz" + note.substring(selectionEnd), caret + 2, caret + 2)),
                    Triple("Couper", caret to selectionEnd, Triple(note.removeRange(caret, selectionEnd), caret, caret)),
                )
                for ((name, old, raw) in cases) {
                    if (raw == null) continue
                    val (rawText, rawStart, rawEnd) = raw
                    val (text, start, end) = noteeGuardedEdit(note, old, rawText, rawStart to rawEnd, foldsOf)
                    edits++
                    val where = "round $round, $name at $caret..${old.second}"
                    cutIn(text, uuids)?.let { fail("$where cuts $it:\n$text") }
                    // Every identifier left is one of the note's, whole
                    for (fold in foldsOf(text)) {
                        val id = text.substring(fold.idStart, fold.idEnd)
                        if (allUuids.none { id.startsWith(it) }) fail("$where: $id is new")
                    }
                    // The selection is never inside a fold
                    for (fold in foldsOf(text)) if ((start > fold.start && start < fold.end) || (end > fold.start && end < fold.end)) fail("$where: the selection $start..$end is inside $fold")
                    // An edit that touches no fold is as typed
                    val (from, to) = when (name) {
                        "a letter" -> caret to caret
                        "⌫" -> caret - 1 to caret
                        "⌦" -> caret to caret + 1
                        else -> caret to selectionEnd
                    }
                    if (!touches(from, to)) {
                        if (text != rawText) fail("$where touches no fold, yet gives\n$text\nnot\n$rawText")
                    } else guarded++
                }
            }
        }
        assertTrue(edits > 50_000 && guarded > 2_000, "$edits edits, $guarded guarded")
    }

    // The caret moved by the arrows: one step over a fold, both ways, never inside
    @Test
    fun theArrowsStepOverAFoldInOneStep() {
        val note = "::note[x]{suivi=$link}\n![oui]($file.mp4){w=33%}"
        val foldsOf = { text: String -> noteeFoldsOf(text, { null }, words) }
        val (first, second) = foldsOf(note)
        // → from the start of a fold, as the field moves it, one character on: its end
        for (fold in listOf(first, second)) {
            assertEquals(fold.end, noteeGuardedEdit(note, fold.start to fold.start, note, fold.start + 1 to fold.start + 1, foldsOf).second)
            assertEquals(fold.start, noteeGuardedEdit(note, fold.end to fold.end, note, fold.end - 1 to fold.end - 1, foldsOf).second)
            // ⇧→ from its start: the selection takes it whole
            val (_, start, end) = noteeGuardedEdit(note, fold.start to fold.start, note, fold.start to fold.start + 1, foldsOf)
            assertEquals(fold.start to fold.end, start to end)
        }
        // ⌫ just after a link takes its =<uuid>} whole, and nothing else
        val (afterBackspace) = noteeGuardedEdit(note, first.end to first.end, note.removeRange(first.end - 1, first.end), first.end - 1 to first.end - 1, foldsOf)
        assertEquals(note.removeRange(first.start, first.end), afterBackspace)
    }
}
