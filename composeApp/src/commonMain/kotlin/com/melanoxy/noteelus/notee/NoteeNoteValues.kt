package com.melanoxy.noteelus.notee

// The values of a note (4.7, 4.9, 4.11): its fields and its named tables, one namespace compared in
// any case, where a name defined a second time names nothing and its definition gets a chip. Each
// value is computed once, after the values it reads: the order is found with Kahn's algorithm, so a
// chain of 10,000 fields never goes deeper either. The values left once the order is found read
// themselves, through others or not, and are #CYCLE

// The values of the note of these blocks. answerOf gives the last answer of an api on this device,
// read as JSON, or null before its first one
fun noteeValuesOf(blocks: List<NoteeBlock>, answerOf: (String) -> NoteeData? = { null }): NoteeNoteValues =
    NoteeNoteValues(blocks, answerOf)

class NoteeNoteValues internal constructor(blocks: List<NoteeBlock>, private val answerOf: (String) -> NoteeData?) : NoteeNames() {

    // What can be computed: a field, a cell that holds a formula, a column of a table, a whole table,
    // its rows that are no footer, or the answer of an api
    private sealed interface Node {
        class Field(val field: NoteeField) : Node
        class Api(val name: String) : Node
        class Cell(val table: TableValues, val row: Int, val column: Int, val formula: NoteeFormula) : Node
        class Column(val table: TableValues, val column: Int) : Node
        class Table(val table: TableValues) : Node
    }

    // A table, its column names, and the value of each cell: a number, a text, empty, or the node of
    // its formula
    private inner class TableValues(val block: NoteeBlock.Table) {
        val names = noteeColumnNamesOf(block.columns.map { it.header.text })
        val cells: List<List<NoteeData?>> = block.rows.map { row -> row.cells.map { cell -> if (cell.isFormula) null else noteeCellValueOf(cell.text) } }
        val cellNodes = HashMap<Int, Int>() // row * width + column -> its node
        val columnNodes = IntArray(names.size) { -1 }
        var tableNode = -1
        private val columnsByName = HashMap<String, Int>().also { columns ->
            names.forEachIndexed { index, name -> if (name != null) columns[name.lowercase()] = index }
        }

        // The column of a name, in any case, or -1
        fun columnOf(name: String): Int = columnsByName[name.lowercase()] ?: -1

        fun cellValueOf(row: Int, column: Int): NoteeData =
            cells[row][column] ?: valueOfNode(cellNodes.getValue(row * names.size + column))
    }

    private val nodes = mutableListOf<Node>()
    private val values = ArrayList<NoteeData?>()
    private val fields = HashMap<String, Int>() // a name in small letters -> the node of its field
    private val tables = HashMap<String, TableValues>() // a name in small letters -> its table
    // By where they start in the note: a block is a data class, whose hash would go through all it holds
    private val tablesOfBlocks = HashMap<Int, TableValues>()
    private val fieldsOfBlocks = HashMap<Int, Int>()

    // Where each definition of a name already defined starts in the note: a ::var or a Table: line
    val definedTwice = mutableSetOf<Int>()

    init {
        collect(blocks)
        computeInOrder()
    }

    // The fields and the tables of the blocks, sections included, in the order of the note. The
    // sections are gone through with a stack of their own
    private fun collect(blocks: List<NoteeBlock>) {
        val toSee = ArrayDeque<Iterator<NoteeBlock>>()
        toSee.addLast(blocks.iterator())
        while (toSee.isNotEmpty()) {
            val blocksLeft = toSee.last()
            if (!blocksLeft.hasNext()) {
                toSee.removeLast()
                continue
            }
            when (val block = blocksLeft.next()) {
                is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
                // ```api meteo names its answer meteo
                is NoteeBlock.Code -> if (block.language.equals("api", ignoreCase = true)) {
                    val name = noteeApiNameOf(block.title) ?: continue
                    nodes += Node.Api(name)
                    if (name.lowercase() in fields || name.lowercase() in tables) definedTwice += block.start else fields[name.lowercase()] = nodes.lastIndex
                }
                is NoteeBlock.Directive -> if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                    val field = readNoteeField(block) as? NoteeField ?: continue
                    val name = field.name.lowercase()
                    nodes += Node.Field(field)
                    fieldsOfBlocks[block.start] = nodes.lastIndex
                    if (name in fields || name in tables) definedTwice += block.start else fields[name] = nodes.lastIndex
                }
                is NoteeBlock.Table -> {
                    val table = TableValues(block)
                    tablesOfBlocks[block.start] = table
                    addNodesOf(table)
                    val name = block.caption?.name?.lowercase() ?: continue
                    if (name in fields || name in tables) definedTwice += block.start else tables[name] = table
                }
                else -> {}
            }
        }
    }

    private fun addNodesOf(table: TableValues) {
        val width = table.names.size
        table.block.rows.forEachIndexed { row, cells ->
            cells.cells.forEachIndexed { column, cell ->
                if (cell.isFormula) {
                    nodes += Node.Cell(table, row, column, readNoteeFormula(cell.text.substring(1)))
                    table.cellNodes[row * width + column] = nodes.lastIndex
                }
            }
        }
        for (column in 0 until width) {
            nodes += Node.Column(table, column)
            table.columnNodes[column] = nodes.lastIndex
        }
        nodes += Node.Table(table)
        table.tableNode = nodes.lastIndex
    }

    // What each node reads: the nodes that are computed before it
    private fun readsOf(node: Node): List<Int> = when (node) {
        is Node.Field -> formulaOf(node.field)?.let { readsOf(it, null, -1) }.orEmpty()
        is Node.Api -> emptyList()
        is Node.Cell -> readsOf(node.formula, node.table, node.row)
        // A column holds its rows that are no footer: a footer reads the column, and comes after it
        is Node.Column -> node.table.block.rows.indices.mapNotNull { row ->
            node.table.cellNodes[row * node.table.names.size + node.column].takeUnless { node.table.block.rows[row].isFooter }
        }
        is Node.Table -> node.table.columnNodes.toList()
    }

    // The nodes a formula reads, in a cell of a row of a table or not: the columns of its row first,
    // then the fields and the tables of the note. table.column reads that column only
    private fun readsOf(formula: NoteeFormula, table: TableValues?, row: Int): List<Int> = formula.names.mapNotNull { read ->
        if (table != null) {
            val column = table.columnOf(read.name)
            if (column >= 0) return@mapNotNull table.cellNodes[row * table.names.size + column]
        }
        fields[read.name.lowercase()]?.let { return@mapNotNull it }
        val named = tables[read.name.lowercase()] ?: return@mapNotNull null
        val column = read.key?.let { named.columnOf(it) } ?: -1
        if (column >= 0) named.columnNodes[column] else named.tableNode
    }

    // Kahn's algorithm: a node is computed once every node it reads is
    private fun computeInOrder() {
        val readers = List(nodes.size) { mutableListOf<Int>() }
        val waitingFor = IntArray(nodes.size)
        nodes.forEachIndexed { index, node ->
            readsOf(node).forEach { read ->
                readers[read] += index
                waitingFor[index]++
            }
        }
        values.addAll(arrayOfNulls<NoteeData>(nodes.size))
        val ready = ArrayDeque(nodes.indices.filter { waitingFor[it] == 0 })
        while (ready.isNotEmpty()) {
            val index = ready.removeFirst()
            values[index] = compute(nodes[index])
            readers[index].forEach { reader -> if (--waitingFor[reader] == 0) ready.addLast(reader) }
        }
        values.indices.forEach { if (values[it] == null) values[it] = NoteeData.Error(NoteeFormulaProblem.Cycle) }
    }

    private fun compute(node: Node): NoteeData = when (node) {
        is Node.Field -> formulaOf(node.field)?.valueIn(this) ?: literalValueOf(node.field)
        is Node.Api -> answerOf(node.name) ?: NoteeData.Waiting
        is Node.Cell -> node.formula.valueIn(RowNames(node.table, node.row))
        is Node.Column -> NoteeData.Items(
            node.table.block.rows.indices.filterNot { node.table.block.rows[it].isFooter }.map { node.table.cellValueOf(it, node.column) }
        )
        is Node.Table -> NoteeData.Items(
            node.table.block.rows.indices.filterNot { node.table.block.rows[it].isFooter }.map { row ->
                NoteeData.Record(
                    node.table.names.withIndex().filter { it.value != null }.associate { (column, name) -> name!! to node.table.cellValueOf(row, column) },
                    ignoresCase = true
                )
            }
        )
    }

    private fun valueOfNode(index: Int): NoteeData = values[index] ?: NoteeData.Error(NoteeFormulaProblem.Cycle)

    override fun valueOf(name: String): NoteeData? {
        fields[name.lowercase()]?.let { return valueOfNode(it) }
        return tables[name.lowercase()]?.let { valueOfNode(it.tableNode) }
    }

    override fun columnOf(table: String, column: String): NoteeData? {
        val named = tables[table.lowercase()] ?: return null
        return named.columnOf(column).takeIf { it >= 0 }?.let { valueOfNode(named.columnNodes[it]) }
    }

    // The value of the field of this ::var line
    fun valueOfField(directive: NoteeBlock.Directive): NoteeData? = fieldsOfBlocks[directive.start]?.let { valueOfNode(it) }

    // The value of a cell of this table: a number, a text, empty, or what its formula gives
    fun valueOfCell(table: NoteeBlock.Table, row: Int, column: Int): NoteeData? = tablesOfBlocks[table.start]?.cellValueOf(row, column)

    // What a formula of the text gives, as ${reste / 3}, or $reste written as the formula reste
    fun valueOfFormula(source: String): NoteeData = readNoteeFormula(source).valueIn(this)

    // The names a formula in a cell reads: the columns of its row first. table.column, when table
    // is a column of the row, is the key column of that cell
    private inner class RowNames(private val table: TableValues, private val row: Int) : NoteeNames(ofLists) {
        override fun valueOf(name: String): NoteeData? {
            val column = table.columnOf(name)
            return if (column >= 0) table.cellValueOf(row, column) else this@NoteeNoteValues.valueOf(name)
        }

        override fun columnOf(table: String, column: String): NoteeData? =
            if (this.table.columnOf(table) >= 0) null else this@NoteeNoteValues.columnOf(table, column)
    }
}

// The formula of a field written ${…}, null for a field of a value as typed
internal fun formulaOf(field: NoteeField): NoteeFormula? =
    if (field.value.kind == NoteeValueKind.Computed) readNoteeFormula(field.value.text.removePrefix("\${").removeSuffix("}")) else null

// The value a field writes as typed, read as its type says: a number for num and int, yes or no for
// bool, and text for the others. A num field holding no number is text, which arithmetic says so of
private fun literalValueOf(field: NoteeField): NoteeData {
    val text = field.value.text
    if (field.value.kind == NoteeValueKind.Empty) return NoteeData.Empty
    return when (field.type) {
        "num", "int" -> numberOf(text) ?: NoteeData.Text(text)
        "bool" -> if (text.equals("true", ignoreCase = true) || text.equals("false", ignoreCase = true)) NoteeData.Bool(text.equals("true", ignoreCase = true)) else NoteeData.Text(text)
        else -> NoteeData.Text(text)
    }
}

// A cell as a value: empty, a number as typed when it is exactly one (1.20 and 1,20 both are), and
// text otherwise
fun noteeCellValueOf(text: String): NoteeData = when {
    text.isEmpty() -> NoteeData.Empty
    else -> numberOf(text) ?: NoteeData.Text(text)
}

private fun numberOf(text: String): NoteeData.Number? =
    if (isNoteeNumber(text)) NoteeData.Number(text.replace(',', '.').replace('−', '-').toDouble(), typed = text) else null
