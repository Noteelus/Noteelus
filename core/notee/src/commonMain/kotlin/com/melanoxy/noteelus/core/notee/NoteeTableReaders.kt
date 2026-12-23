package com.melanoxy.noteelus.core.notee

// How many formulas of a note read a table or one of its columns, so that the pane can say what a
// rename leaves unread. The formulas are the ones of the cells that start with =, of the computed
// ::var fields, of the $name and ${…} values in the text and of the x: and y: lines of the graphs,
// sections included

// A formula, and where the table whose cell holds it starts, null outside a table's formula cell
private class FormulaPlace(val tableStart: Int?, val names: List<NoteeFormulaName>)

private class NoteFormulas(val tables: List<NoteeBlock.Table>, val places: List<FormulaPlace>)

private fun formulasOf(note: String): NoteFormulas {
    val tables = mutableListOf<NoteeBlock.Table>()
    val places = mutableListOf<FormulaPlace>()
    fun formula(source: String) {
        places += FormulaPlace(null, readNoteeFormula(source).names)
    }
    // The inline reader gives the source of each $name and ${…} of a text
    fun valuesIn(text: String?) {
        if (text == null || '$' !in text) return
        parseNoteeInline(text) { source -> formula(source); NoteeShownValue("", isChip = false) }
    }
    val toSee = ArrayDeque(parseNoteeBlocks(note))
    while (toSee.isNotEmpty()) {
        when (val block = toSee.removeFirst()) {
            is NoteeBlock.Container -> { valuesIn(block.label); toSee.addAll(block.blocks) }
            is NoteeBlock.Table -> {
                tables += block
                valuesIn(block.caption?.text)
                block.columns.forEach { valuesIn(it.header.text) }
                block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        if (cell.isFormula) places += FormulaPlace(block.start, readNoteeFormula(cell.text.substring(1)).names)
                        else valuesIn(cell.text)
                    }
                }
            }
            is NoteeBlock.Directive -> if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                valuesIn(block.label)
                val field = readNoteeField(block) as? NoteeField
                field?.let(::formulaOf)?.let { places += FormulaPlace(null, it.names) }
            }
            is NoteeBlock.Title -> valuesIn(block.text)
            is NoteeBlock.Quote -> valuesIn(block.text)
            is NoteeBlock.Paragraph -> valuesIn(note.substring(block.start, block.end))
            is NoteeBlock.ItemList -> block.items.forEach { valuesIn(it.text) }
            is NoteeBlock.Code -> noteeGraphKindOf(block.language)?.let { kind ->
                readNoteeGraph(block.code, kind) { source -> formula(source); NoteeData.Empty }
            }
            else -> {}
        }
    }
    return NoteFormulas(tables, places)
}

// How many formulas read this column of the table that starts at tableStart: by table.column, or
// by the column's name alone in a cell of that table, which needs no Table: line. Names are
// compared in any case
fun noteeFormulasReadingColumn(note: String, tableStart: Int, column: String): Int {
    val formulas = formulasOf(note)
    val table = formulas.tables.firstOrNull { it.start == tableStart } ?: return 0
    val tableName = table.caption?.name
    return formulas.places.count { place ->
        place.names.any { read ->
            (tableName != null && read.name.equals(tableName, ignoreCase = true) && read.key.equals(column, ignoreCase = true)) ||
                (place.tableStart == tableStart && read.name.equals(column, ignoreCase = true))
        }
    }
}

// How many formulas read the table that starts at tableStart by its name, as sum(t.prix) or t alone
fun noteeFormulasReadingTable(note: String, tableStart: Int): Int {
    val formulas = formulasOf(note)
    val tableName = formulas.tables.firstOrNull { it.start == tableStart }?.caption?.name ?: return 0
    return formulas.places.count { place -> place.names.any { it.name.equals(tableName, ignoreCase = true) } }
}

// How many formulas read the field of this name, as budget in sum(courses.total) - budget or $budget in
// a text. Names are compared in any case
fun noteeFormulasReadingField(note: String, name: String): Int =
    formulasOf(note).places.count { place -> place.names.any { it.name.equals(name, ignoreCase = true) && it.key == null } }
