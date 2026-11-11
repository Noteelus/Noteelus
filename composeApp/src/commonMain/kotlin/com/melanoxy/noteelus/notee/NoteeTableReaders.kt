package com.melanoxy.noteelus.notee

// How many formulas of a note read a table or one of its columns, so that the pane can say what a
// rename leaves unread. The formulas are the ones of the cells that start with = and of the
// computed ::var fields, sections included

// A formula and the table whose cell it is in, null for a field
private class FormulaPlace(val table: String?, val names: List<NoteeFormulaName>)

private fun formulasOf(note: String): List<FormulaPlace> {
    val places = mutableListOf<FormulaPlace>()
    val toSee = ArrayDeque(parseNoteeBlocks(note))
    while (toSee.isNotEmpty()) {
        when (val block = toSee.removeFirst()) {
            is NoteeBlock.Container -> toSee.addAll(block.blocks)
            is NoteeBlock.Table -> block.rows.forEach { row ->
                row.cells.filter { it.isFormula }.forEach { cell ->
                    places += FormulaPlace(block.caption?.name, readNoteeFormula(cell.text.substring(1)).names)
                }
            }
            is NoteeBlock.Directive -> if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                val field = readNoteeField(block) as? NoteeField
                val formula = field?.let(::formulaOf)
                if (formula != null) places += FormulaPlace(null, formula.names)
            }
            else -> {}
        }
    }
    return places
}

// How many formulas read this column of this table, by table.column or, in a cell of the table, by
// the column's name alone. Names are compared in any case
fun noteeFormulasReadingColumn(note: String, table: String, column: String): Int =
    formulasOf(note).count { place ->
        place.names.any { read ->
            (read.name.equals(table, ignoreCase = true) && read.key.equals(column, ignoreCase = true)) ||
                (place.table.equals(table, ignoreCase = true) && read.name.equals(column, ignoreCase = true))
        }
    }

// How many formulas read this table, as sum(t.prix) or t alone
fun noteeFormulasReadingTable(note: String, table: String): Int =
    formulasOf(note).count { place -> place.names.any { it.name.equals(table, ignoreCase = true) } }
