package com.melanoxy.noteelus.notee

// The names of a table and of its columns, the rows that hold its totals, and what the editor says
// about a table typed nearly right. Formulas themselves come with M4

// The words a formula keeps for itself: no table and no column is named so
internal val NOTEE_RESERVED_WORDS = setOf("true", "false", "null", "and", "or", "not", "in", "mod")

// The name a text gives a table or a column: in small letters, without its (…) parts unless asked,
// each run of characters that are no letter or digit turned into one _, with no _ at its ends, and
// a _ before a first digit. "Prix (€)" is prix, "Prix unitaire" prix_unitaire, "2025" _2025. Empty
// when the text holds no letter or digit
fun noteeSlugOf(text: String, keepsBrackets: Boolean = false): String {
    val slug = StringBuilder()
    var depth = 0 // how many ( are open, when they are left out
    var isAfterOther = false // a character that is no letter or digit came after the last one kept
    text.lowercase().forEach { char ->
        when {
            !keepsBrackets && char == '(' -> depth++
            !keepsBrackets && char == ')' && depth > 0 -> depth--
            depth > 0 -> {}
            char.isLetterOrDigit() -> {
                if (isAfterOther && slug.isNotEmpty()) slug.append('_')
                slug.append(char)
                isAfterOther = false
            }
            else -> isAfterOther = true
        }
    }
    if (slug.firstOrNull()?.isDigit() == true) slug.insert(0, '_')
    return slug.toString()
}

// The name of a table its Table: line gives, null when it gives none
internal fun noteeTableNameOf(caption: String): String? = noteeSlugOf(caption).takeIf { it.isNotEmpty() }

// The name each column is read by, from its header without the {settings} that may end it. Two
// headers that would have one name keep their (…) part: Prix (HT) and Prix (TTC) are prix_ht and
// prix_ttc. A name still repeated has none after its first column, and an empty or reserved one none
internal fun noteeColumnNamesOf(headers: List<String>): List<String?> {
    val texts = headers.map { it.withoutNoteeSettings() }
    val slugs = texts.map { noteeSlugOf(it) }
    val counts = slugs.groupingBy { it }.eachCount()
    val names = texts.mapIndexed { index, text -> if (counts.getValue(slugs[index]) > 1) noteeSlugOf(text, keepsBrackets = true) else slugs[index] }
    val taken = mutableSetOf<String>()
    return names.map { name -> name.takeIf { it.isNotEmpty() && it !in NOTEE_RESERVED_WORDS && taken.add(it) } }
}

// Whether a row holds the total of its table: one of its cells, in a column of a name, holds a
// formula that reads that column of this table, as =sum(t.prix) in the Prix column of t. A formula
// that reads another column, as =prix / sum(t.prix) in Part, makes no footer
internal fun isNoteeTableFooter(cells: List<NoteeTableCell>, columnNames: List<String?>, tableName: String?): Boolean {
    if (tableName == null) return false
    return cells.indices.any { index ->
        val column = columnNames.getOrNull(index)
        column != null && cells[index].isFormula && noteeFormulaReads(cells[index].text, tableName, column)
    }
}

// Whether a formula reads table.column, as sum(t.prix), in any case: a name, a point, then a name,
// none of them inside a string. A $ before the name changes nothing, and a name after a point is a
// key of what is before it, never a table. One scan of the formula
internal fun noteeFormulaReads(formula: String, table: String, column: String): Boolean {
    var index = 0
    var previousNameEnd = -1 // where the name just read ends, when a point follows it
    var previousName = ""
    while (index < formula.length) {
        val char = formula[index]
        when {
            char in NOTEE_OPENING_QUOTES -> {
                index = readNoteeString(formula, index)?.second ?: return false
                previousNameEnd = -1
            }
            char.isLetter() || char == '_' -> {
                val start = index
                while (index < formula.length && formula[index].isNoteeNameChar()) index++
                val name = formula.substring(start, index)
                val isAfterAPoint = start > 0 && formula[start - 1] == '.'
                if (isAfterAPoint && previousNameEnd == start - 1 && previousName.equals(table, ignoreCase = true) &&
                    name.equals(column, ignoreCase = true)
                ) return true
                // A name after a point is a key: it is never the table of the next point
                previousName = if (isAfterAPoint) "" else name
                previousNameEnd = index
            }
            // A number, letters after it included, as 2t or 1e3: no name starts inside it
            char.isDigit() -> {
                while (index < formula.length && formula[index].isNoteeNameChar()) index++
                previousNameEnd = -1
            }
            else -> index++
        }
    }
    return false
}

private fun Char.isNoteeNameChar() = isLetterOrDigit() || this == '_'

// What the editor says about lines that a table nearly holds, from start to end in the note
data class NoteeEditorHint(
    val start: Int,
    val end: Int,
    val kind: NoteeEditorHintKind,
    val args: List<String> = emptyList(),
)

enum class NoteeEditorHintKind {
    CellCounts, // a header over a |---| line of another number of cells: [header cells, delimiter cells]
    RowAfterBlankLine, // a | line kept apart from the table above it by a blank line
    CaptionAfterBlankLine, // a Table: line kept apart from the table below it by a blank line
    NumberForAColumn, // a number in a cell formula that is a header: [the number, the column name]
    DollarInAnApi, // a $name in an api that names a value of the note: [the name], which ${name} fills in
}

// The numbers a formula writes, as 2026 and 2025 in =2026 - 2025, outside its strings and its names:
// t2025 and 1.5 write none of 2025 and 5
internal fun noteeNumbersOf(formula: String): List<String> {
    val numbers = mutableListOf<String>()
    var index = 0
    while (index < formula.length) {
        val char = formula[index]
        when {
            char in NOTEE_OPENING_QUOTES -> index = readNoteeString(formula, index)?.second ?: return numbers
            char.isLetter() || char == '_' -> while (index < formula.length && formula[index].isNoteeNameChar()) index++
            char in '0'..'9' -> {
                val start = index
                while (index < formula.length && (formula[index] in '0'..'9' || formula[index] == '.')) index++
                numbers += formula.substring(start, index)
            }
            else -> index++
        }
    }
    return numbers
}

// The hints of the editor for this note, in the order of the note
fun noteeEditorHints(text: String): List<NoteeEditorHint> {
    val (blocks, hints) = noteeBlocksAndHintsOf(text)
    return (hints + dollarsInApisOf(text, blocks)).sortedBy { it.start }
}

// In the body of an api, a $name is sent as typed, as $top in ?$top=10. When it names a value of the
// note, it was meant to be filled in: the editor says to write ${name}
private fun dollarsInApisOf(text: String, blocks: List<NoteeBlock>): List<NoteeEditorHint> {
    val apis = blocks.filterIsInstance<NoteeBlock.Code>().filter { it.language.equals("api", ignoreCase = true) }
    if (apis.isEmpty()) return emptyList()
    val values = noteeValuesOf(blocks)
    return apis.flatMap { api ->
        val body = text.substring(api.start, api.end)
        var index = body.indexOf('$')
        val hints = mutableListOf<NoteeEditorHint>()
        while (index >= 0) {
            var end = index + 1
            while (end < body.length && body[end].isNoteeNameChar()) end++
            val name = body.substring(index + 1, end)
            if (name.isNotEmpty() && (name[0].isLetter() || name[0] == '_') && values.valueOf(name) != null) {
                var lineStart = index
                while (lineStart > 0 && body[lineStart - 1] != '\n' && body[lineStart - 1] != '\r') lineStart--
                var lineEnd = index
                while (lineEnd < body.length && body[lineEnd] != '\n' && body[lineEnd] != '\r') lineEnd++
                hints += NoteeEditorHint(api.start + lineStart, api.start + lineEnd, NoteeEditorHintKind.DollarInAnApi, listOf(name))
            }
            index = body.indexOf('$', end)
        }
        hints
    }
}

// Whether a table cell writes a checkbox: [ ] is false, [x] or [X] is true, null otherwise
fun noteeTableCellCheckboxOf(text: String): Boolean? {
    if (text.length == 3) {
        return if (text[0] == '[' && text[2] == ']') {
            when (text[1]) {
                ' ' -> false
                'x', 'X' -> true
                else -> null
            }
        } else null
    }
    if (text.length < 3) return null
    var s = 0
    var e = text.length
    while (s < e && text[s].isNoteeSpace()) s++
    while (e > s && text[e - 1].isNoteeSpace()) e--
    if (e - s != 3 || text[s] != '[' || text[s + 2] != ']') return null
    return when (text[s + 1]) {
        ' ' -> false
        'x', 'X' -> true
        else -> null
    }
}

// Extracts all embeds referenced inside table header or body cells (including tables inside
// :::details sections) so Drive sync, Vault encryption, galleries, and exports track them.
fun noteeTableEmbedsIn(content: String): List<NoteeEmbed> {
    if ("![" !in content || '|' !in content) return emptyList()
    val result = mutableListOf<NoteeEmbed>()
    val stack = ArrayDeque<Iterator<NoteeBlock>>()
    stack.addLast(parseNoteeBlocks(content).iterator())
    while (stack.isNotEmpty()) {
        val it = stack.last()
        if (!it.hasNext()) {
            stack.removeLast()
            continue
        }
        when (val block = it.next()) {
            is NoteeBlock.Container -> stack.addLast(block.blocks.iterator())
            is NoteeBlock.Table -> {
                block.columns.forEach { col ->
                    if ("![" in col.header.text) readNoteeEmbeds(col.header.text)?.let { embeds -> result += embeds }
                }
                block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        if ("![" in cell.text) readNoteeEmbeds(cell.text)?.let { embeds -> result += embeds }
                    }
                }
            }
            else -> Unit
        }
    }
    return result
}
