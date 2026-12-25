package com.melanoxy.noteelus.data.notes.demo

import com.melanoxy.noteelus.core.notee.NOTEE_BOARD_FENCES
import com.melanoxy.noteelus.core.notee.NOTEE_FIELD_MODES
import com.melanoxy.noteelus.core.notee.NOTEE_FIELD_TYPES
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_FENCES
import com.melanoxy.noteelus.core.notee.NOTEE_MAP_FENCES
import com.melanoxy.noteelus.core.notee.NOTEE_SECTION_OPEN
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeField
import com.melanoxy.noteelus.core.notee.NoteeFunction
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.NoteeValueKind
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeCallout
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.readNoteeField
import com.melanoxy.noteelus.core.notee.readNoteeGraphSettings
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.common.FileType
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The demonstration notes show every kind of the language. The table below names each kind and how
// a note shows it; the lists of the parser itself (callout types, colours, field levels, graph
// fences, alignments, functions) give their rows, so a kind added to the language fails this test
// until a demo note shows it
class DemoCoverageTest {

    private val notes: Map<DemoNote, String> = runBlocking {
        DEMO_NOTES.associateWith { Res.readBytes("$DEMO_FOLDER/${it.file}").decodeToString() }
    }

    // Everything the notes hold, read once, as the parser reads it
    private class Seen {
        val kinds = mutableSetOf<String>()
        val formulas = mutableListOf<String>() // every formula: of ${…}, of a cell, of a field, of a graph line
    }

    private val seen = Seen().also { seen -> notes.forEach { (_, text) -> inventory(text, seen) } }

    private fun inventory(text: String, seen: Seen) {
        val blocks = parseNoteeBlocks(text)
        if (blocks.firstOrNull { it !is NoteeBlock.Blank }.let { it is NoteeBlock.Directive && it.name == "notee" }) seen.kinds += "version marker"
        val linkNames = mutableSetOf<String>()
        fun inline(shown: String) {
            val sources = mutableListOf<String>()
            val read = parseNoteeInline(shown) { source -> sources += source; NoteeShownValue("1", isChip = false) }
            read.spans.forEach { span ->
                when (span) {
                    is NoteeSpan.Bold -> {
                        seen.kinds += "bold"
                        if (read.spans.any { it is NoteeSpan.Italic && it.start == span.start && it.end == span.end }) seen.kinds += "bold and italic"
                    }
                    is NoteeSpan.Italic -> seen.kinds += "italic"
                    is NoteeSpan.Strike -> seen.kinds += "strike"
                    is NoteeSpan.Code -> seen.kinds += "inline code"
                    is NoteeSpan.Colored -> seen.kinds += "colour ${span.color.code}"
                    is NoteeSpan.Highlight -> seen.kinds += "highlight"
                    is NoteeSpan.Underline -> seen.kinds += "underline"
                    is NoteeSpan.Link -> seen.kinds += if (read.text.substring(span.start, span.end) == span.url) "bare address" else "link on a word"
                    is NoteeSpan.UnknownDirective, is NoteeSpan.Value -> {}
                }
            }
            if ("→" in read.text) seen.kinds += "arrow"
            if (Regex("""\\[$*:]""").containsMatchIn(shown)) seen.kinds += "escape"
            sources.forEach { source ->
                seen.formulas += source
                val isName = Regex("""[\p{L}_][\p{L}\p{N}_]*(\.[\p{L}_][\p{L}\p{N}_]*|\[\d+])*""").matches(source)
                seen.kinds += if (isName) "\$name" else "\${formula}"
                if (isName && source.substringBefore('.') in linkNames && '.' in source) seen.kinds += "value of a linked note"
            }
        }
        // The link names first: a value may read a link written below it
        fun links(blocks: List<NoteeBlock>) {
            blocks.forEach { block ->
                if (block is NoteeBlock.Directive && isNoteeNoteLink(block)) (readNoteeNoteLink(block) as? NoteeNoteLink)?.let { linkNames += it.name }
                if (block is NoteeBlock.Container) links(block.blocks)
            }
        }
        links(blocks)

        fun walk(blocks: List<NoteeBlock>) {
            blocks.forEach { block ->
                when (block) {
                    is NoteeBlock.Title -> {
                        seen.kinds += "title level ${block.level}"
                        inline(block.text)
                    }
                    is NoteeBlock.Paragraph -> {
                        val raw = text.substring(block.start, block.end)
                        val lines = raw.lines()
                        val embeds = lines.map { readNoteeEmbeds(it) }
                        if (embeds.all { it == null }) {
                            seen.kinds += "paragraph"
                            if (lines.size > 1) seen.kinds += "line break in a paragraph"
                            inline(raw)
                        }
                        embeds.filterNotNull().forEach { line ->
                            val pictures = line.filter { FileType.fromExtension(it.dest.substringAfterLast('.')) == FileType.PICTURE }
                            if (pictures.size > 1) seen.kinds += "gallery"
                            line.forEach { embed ->
                                when (FileType.fromExtension(embed.dest.substringAfterLast('.'))) {
                                    FileType.PICTURE -> {
                                        seen.kinds += "picture"
                                        if (line.size == 1) {
                                            if (embed.look.width != null) seen.kinds += "picture with a width"
                                            if (embed.look.align != null) seen.kinds += "picture aligned"
                                        }
                                        if (embed.look.crop != null) seen.kinds += "picture cropped"
                                        if (embed.look.rotation != 0) seen.kinds += "picture turned"
                                    }
                                    FileType.AUDIO -> seen.kinds += "sound"
                                    FileType.VIDEO -> seen.kinds += "video"
                                    FileType.PDF, FileType.COMIC, FileType.RAW -> seen.kinds += "attached file"
                                }
                            }
                        }
                    }
                    is NoteeBlock.Divider -> seen.kinds += "divider"
                    is NoteeBlock.Quote -> {
                        val callout = readNoteeCallout(block.text)
                        if (callout == null) {
                            seen.kinds += "quote"
                            inline(block.text)
                        } else {
                            seen.kinds += "callout ${callout.type.name.lowercase()}"
                            if (callout.title != null) seen.kinds += "callout with a title"
                            inline(callout.text)
                        }
                    }
                    is NoteeBlock.ItemList -> block.items.forEach { item ->
                        seen.kinds += if (item.number != null) "numbered list" else "bulleted list"
                        if (item.level > 0) seen.kinds += "nested item"
                        if (item.box != null) seen.kinds += if (item.isChecked) "ticked box" else "box to tick"
                        inline(item.text)
                    }
                    is NoteeBlock.Table -> {
                        seen.kinds += "table"
                        if (block.caption?.name != null) seen.kinds += "table name"
                        block.columns.forEach { column ->
                            if (column.alignment != NoteeTableAlignment.None) seen.kinds += "column aligned ${column.alignment.name.lowercase()}"
                            column.header.background?.let { seen.kinds += "header colour" }
                            inline(column.header.text)
                        }
                        block.rows.forEach { row ->
                            if (row.isFooter) seen.kinds += "totals row"
                            row.cells.forEach { cell ->
                                cell.background?.let { seen.kinds += "cell colour ${it.code}" }
                                if (cell.isFormula) {
                                    seen.kinds += "formula cell"
                                    seen.formulas += cell.text.removePrefix("=")
                                } else {
                                    inline(cell.text)
                                }
                            }
                        }
                    }
                    is NoteeBlock.Directive -> when {
                        block.name.substringBefore('-') == "var" -> (readNoteeField(block) as? NoteeField)?.let { field ->
                            seen.kinds += "field ${field.type}"
                            seen.kinds += "field mode ${field.mode}"
                            if (field.value.kind == NoteeValueKind.Computed) {
                                seen.kinds += "computed field"
                                seen.formulas += field.value.text
                            }
                            if (field.value.kind == NoteeValueKind.Quoted) seen.kinds += "text field in quotes"
                            block.label?.let { inline(it) }
                        }
                        isNoteeNoteLink(block) -> seen.kinds += "link to a note"
                        else -> {}
                    }
                    is NoteeBlock.Container -> {
                        if (block.name == "details") {
                            seen.kinds += "section"
                            if (block.attributes.any { it.name == NOTEE_SECTION_OPEN }) seen.kinds += "section open at first"
                        } else if (block.name.substringBefore('-').equals("webclip", ignoreCase = true)) {
                            seen.kinds += "webclip"
                        }
                        walk(block.blocks)
                    }
                    is NoteeBlock.Code -> when {
                        block.language in NOTEE_GRAPH_FENCES -> {
                            seen.kinds += "fence ${block.language}"
                            val settings = readNoteeGraphSettings(block.title)
                            if ("height=" in block.title) seen.kinds += "graph height"
                            if (settings.colors.isNotEmpty()) seen.kinds += "graph colours"
                            block.code.lines().filter { ':' in it }.forEach { line ->
                                val formula = line.substringAfter(':').trim()
                                seen.formulas += formula
                                if (Regex("""^[\p{L}_][\p{L}\p{N}_]*\.[\p{L}_]""").containsMatchIn(formula)) seen.kinds += "graph fed by a table"
                                // A list that names a value, once its strings are out: [10, 28, avancement]
                                if (formula.startsWith("[") && Regex("""[\p{L}_]""").containsMatchIn(formula.replace(Regex("\"[^\"]*\""), ""))) seen.kinds += "graph fed by fields"
                            }
                        }
                        block.language in NOTEE_MAP_FENCES -> {
                            seen.kinds += "fence ${block.language}"
                        }
                        block.language in NOTEE_BOARD_FENCES -> {
                            seen.kinds += "fence ${block.language}"
                        }
                        block.language == "api" -> seen.kinds += "api"
                        block.language.isNotEmpty() -> seen.kinds += "code block"
                        else -> {}
                    }
                    else -> {}
                }
            }
        }
        walk(blocks)
    }

    // Each kind of Notee 1 and what shows it. The rows that come from a list of the parser grow with it
    private val expected: List<String> = buildList {
        (1..4).forEach { add("title level $it") } // levels 5 and 6 are drawn as level 4
        addAll(listOf("paragraph", "line break in a paragraph", "divider", "quote"))
        NoteeCalloutType.entries.forEach { add("callout ${it.name.lowercase()}") }
        add("callout with a title")
        addAll(listOf("bulleted list", "numbered list", "nested item", "box to tick", "ticked box"))
        addAll(listOf("table", "table name", "formula cell", "totals row", "header colour"))
        NoteeTableAlignment.entries.filter { it != NoteeTableAlignment.None }.forEach { add("column aligned ${it.name.lowercase()}") }
        NoteeColor.entries.forEach { add("cell colour ${it.code}") }
        add("code block")
        addAll(listOf("section", "section open at first"))
        NOTEE_GRAPH_FENCES.forEach { add("fence $it") }
        addAll(listOf("graph fed by a table", "graph fed by fields", "graph height", "graph colours"))
        NOTEE_MAP_FENCES.filter { it != "map" }.forEach { add("fence $it") }
        add("fence board")
        add("webclip")
        add("api")
        NOTEE_FIELD_TYPES.forEach { add("field $it") }
        NOTEE_FIELD_MODES.forEach { add("field mode $it") }
        addAll(listOf("computed field", "text field in quotes"))
        addAll(listOf("link to a note", "value of a linked note", "version marker"))
        addAll(listOf("picture", "picture with a width", "picture aligned", "picture cropped", "picture turned", "gallery"))
        addAll(listOf("sound", "video", "attached file"))
        addAll(listOf("bold", "italic", "bold and italic", "strike", "inline code", "highlight", "underline"))
        NoteeColor.entries.forEach { add("colour ${it.code}") }
        addAll(listOf("link on a word", "bare address", "arrow", "escape", "\$name", "\${formula}"))
        NoteeFunction.entries.forEach { add("function ${it.name.lowercase()}") }
    }

    @Test
    fun theDemoShowsEveryKindOfTheLanguage() {
        NoteeFunction.entries.forEach { function ->
            val call = Regex("""(^|[^\p{L}\p{N}_.])${function.name}\s*\(""", RegexOption.IGNORE_CASE)
            if (seen.formulas.any { call.containsMatchIn(it) }) seen.kinds += "function ${function.name.lowercase()}"
        }
        val missing = expected.filter { it !in seen.kinds }
        assertEquals(emptyList(), missing, "Kinds no demo note shows. Seen: ${seen.kinds.sorted()}")
    }

    // The reference note is the place to learn: every kind is in it alone. ```graph is ```graph-line
    // under a shorter word, and the other notes show it
    @Test
    fun theReferenceNoteShowsEveryKindOnItsOwn() {
        val reference = Seen()
        inventory(notes.entries.single { it.key.file == "syntaxe.md" }.value, reference)
        NoteeFunction.entries.forEach { function ->
            val call = Regex("""(^|[^\p{L}\p{N}_.])${function.name}\s*\(""", RegexOption.IGNORE_CASE)
            if (reference.formulas.any { call.containsMatchIn(it) }) reference.kinds += "function ${function.name.lowercase()}"
        }
        val missing = expected.filter { it !in reference.kinds && it != "fence graph" }
        assertEquals(emptyList(), missing, "Kinds « Syntaxe en un coup d'œil » does not show")
    }

    @Test
    fun theTreeHoldsWhatTheOwnerAskedFor() {
        assertTrue(DEMO_NOTES.size in 12..16, "${DEMO_NOTES.size} notes")
        assertEquals(1, DEMO_CONTAINERS.size, "${DEMO_CONTAINERS.size} containers")
        assertTrue(DEMO_ROOT_FOLDERS.isEmpty(), "root folders should be empty")
        val folders = DEMO_CONTAINERS.sumOf { it.folders.size } + DEMO_ROOT_FOLDERS.size
        assertTrue(folders in 4..6, "$folders folders")
        assertTrue(DEMO_CONTAINERS.any { it.notes.isNotEmpty() }, "no note directly in a container")
        assertEquals(DEMO_NOTES.size, DEMO_NOTES.map { it.uuid }.toSet().size, "two notes share a uuid")
        assertTrue(DEMO_NOTES.any { it.isFavorite }, "no favourite")
    }
}
