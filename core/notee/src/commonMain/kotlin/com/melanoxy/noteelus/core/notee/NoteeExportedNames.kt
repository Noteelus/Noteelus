package com.melanoxy.noteelus.core.notee

// Declared schema of a plain note for external discovery (e.g. Google Drive INDEX.md):
// only the names of ::var fields and named Table: blocks (with their column slugs), never values.
data class NoteeExportedTable(
    val name: String,
    val columns: List<String>,
)

data class NoteeExportedSchema(
    val vars: List<String> = emptyList(),
    val tables: List<NoteeExportedTable> = emptyList(),
)

// Extracts declared ::var names and named Table: definitions without triggering noteeParseProbe
// and without evaluating formulas or reading field/cell values.
fun noteeExportedSchemaOf(text: String): NoteeExportedSchema {
    if ("::" !in text && '|' !in text) return NoteeExportedSchema()
    val blocks = parseNoteeBlocksUnprobed(text)
    val seen = HashSet<String>()
    val vars = mutableListOf<String>()
    val tables = mutableListOf<NoteeExportedTable>()
    val stack = ArrayDeque<Iterator<NoteeBlock>>()
    stack.addLast(blocks.iterator())
    while (stack.isNotEmpty()) {
        val current = stack.last()
        if (!current.hasNext()) {
            stack.removeLast()
            continue
        }
        when (val block = current.next()) {
            is NoteeBlock.Container -> stack.addLast(block.blocks.iterator())
            is NoteeBlock.Directive -> {
                if (!isNoteeNoteLink(block) && block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                    val field = readNoteeField(block) as? NoteeField ?: continue
                    val key = field.name.lowercase()
                    if (seen.add(key)) vars += field.name
                }
            }
            is NoteeBlock.Table -> {
                val typedName = block.caption?.name ?: continue
                val key = typedName.lowercase()
                if (seen.add(key)) {
                    val cols = noteeColumnNamesOf(block.columns.map { it.header.text }).filterNotNull()
                    tables += NoteeExportedTable(typedName, cols)
                }
            }
            else -> {}
        }
    }
    return NoteeExportedSchema(vars = vars, tables = tables)
}
