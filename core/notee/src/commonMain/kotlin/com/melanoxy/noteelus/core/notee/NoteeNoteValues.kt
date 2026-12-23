package com.melanoxy.noteelus.core.notee

// The values of a note (4.7, 4.9, 4.11): its fields and its named tables, one namespace compared in
// any case, where a name defined a second time names nothing and its definition gets a chip. Each
// value is computed once, after the values it reads: the order is found with Kahn's algorithm, so a
// chain of 10,000 fields never goes deeper either. The values left once the order is found read
// themselves, through others or not, and are #CYCLE

// The values of the note of these blocks. answerOf gives the last answer of an api on this device,
// read as JSON, or null before its first one. linkedOf gives the note a ::note line links to, as
// this device holds it: none by default
fun noteeValuesOf(
    blocks: List<NoteeBlock>,
    linkedOf: (NoteeNoteLink) -> NoteeLinked = { NoteeLinked.Absent },
    answerOf: (String) -> NoteeData? = { null },
): NoteeNoteValues = NoteeNoteValues(blocks, answerOf, linkedOf)

// The values of a note another one links to, read one note deep (4.18): its apis are never read,
// and what reads a third note is a chip that names the link, readerName, of the note that reads it
fun noteeLinkedValuesOf(blocks: List<NoteeBlock>, readerName: String): NoteeNoteValues = NoteeNoteValues(
    blocks,
    answerOf = { NoteeData.Error(NoteeFormulaProblem.OtherNoteApi) },
    linkedOf = { NoteeLinked.NotFollowed(readerName) },
)

// The note a ::note line links to
sealed interface NoteeLinked {
    // On this device: its title now, whether it is in the Corbeille, and its values on their own
    class Found(val noteId: Long, val title: String, val isTrashed: Boolean, val values: NoteeNoteValues) : NoteeLinked

    // Deleted for good, or not synced to this device yet
    data object Absent : NoteeLinked

    // In an encrypted container that is locked: nothing of it is read
    data object Locked : NoteeLinked

    // The note the line is in
    data object Itself : NoteeLinked

    // A link of a linked note, never followed: readerName is the link that reached that note
    class NotFollowed(val readerName: String) : NoteeLinked
}

private val COLUMN_PENDING: NoteeData = NoteeData.Items(emptyList())
private val TABLE_PENDING: NoteeData = NoteeData.Items(emptyList())

class NoteeNoteValues internal constructor(
    blocks: List<NoteeBlock>,
    private val answerOf: (String) -> NoteeData?,
    private val linkedOf: (NoteeNoteLink) -> NoteeLinked,
) : NoteeNames() {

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
        private val width = names.size
        private val cellCache = arrayOfNulls<NoteeData>(block.rows.size * width)
        val cellNodes = HashMap<Int, Int>() // row * width + column -> its node
        val columnNodes = IntArray(width) { -1 }
        var tableNode = -1
        private val columnsByName = HashMap<String, Int>().also { columns ->
            names.forEachIndexed { index, name -> if (name != null) columns[name.lowercase()] = index }
        }
        private val lazyColumns = arrayOfNulls<NoteeData.Items>(width)
        val wholeTable: NoteeData.Items by lazy {
            val rows = block.rows
            val items = ArrayList<NoteeData.Record>(rows.size)
            for (row in rows.indices) {
                if (rows[row].isFooter) continue
                val fields = LinkedHashMap<String, NoteeData>(width)
                for (column in 0 until width) {
                    val name = names[column]
                    if (name != null) fields[name] = cellValueOf(row, column)
                }
                items += NoteeData.Record(fields, ignoresCase = true)
            }
            NoteeData.Items(items)
        }

        // The column of a name, in any case, or -1
        fun columnOf(name: String): Int = columnsByName[name.lowercase()] ?: -1

        fun cellValueOf(row: Int, column: Int): NoteeData {
            val idx = row * width + column
            cellCache[idx]?.let { return it }
            val cell = block.rows[row].cells[column]
            val value = if (cell.isFormula) {
                valueOfNode(cellNodes.getValue(idx))
            } else {
                noteeCellValueOf(cell.text)
            }
            cellCache[idx] = value
            return value
        }

        fun columnItems(column: Int): NoteeData.Items {
            lazyColumns[column]?.let { return it }
            val rows = block.rows
            val items = ArrayList<NoteeData>(rows.size)
            for (row in rows.indices) {
                if (!rows[row].isFooter) items += cellValueOf(row, column)
            }
            return NoteeData.Items(items).also { lazyColumns[column] = it }
        }
    }

    private val nodes = mutableListOf<Node>()
    private val values = ArrayList<NoteeData?>()
    private val fields = HashMap<String, Int>() // a name in small letters -> the node of its field
    private val tables = HashMap<String, TableValues>() // a name in small letters -> its table
    // By where they start in the note: a block is a data class, whose hash would go through all it holds
    private val tablesOfBlocks = HashMap<Int, TableValues>()
    private val fieldsOfBlocks = HashMap<Int, Int>()

    // Where each definition of a name already defined starts in the note: a ::var, a ::note, an api
    // or a Table: line
    val definedTwice = mutableSetOf<Int>()

    // The notes the ::note lines link to, by name in small letters, and what each line reads as, by
    // where it starts in the note
    private val links = HashMap<String, NoteeLinked>()
    private val linksOfBlocks = HashMap<Int, NoteeLinkOrCard>()
    private val linkedOfBlocks = HashMap<Int, NoteeLinked>()
    private var linkCount = 0

    // The uuids of the notes the lines link to, followed or not, in the order of the note
    val linkedUuids = LinkedHashSet<String>()

    private fun isDefined(name: String) = name in fields || name in tables || name in links

    // Each name as typed, in the order the note defines them, for the editor's suggestions
    private val definedOrder = mutableListOf<String>()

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
                    if (isDefined(name.lowercase())) definedTwice += block.start else {
                        fields[name.lowercase()] = nodes.lastIndex
                        definedOrder += name
                    }
                }
                is NoteeBlock.Directive -> if (isNoteeNoteLink(block)) {
                    collectLink(block)
                } else if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                    val field = readNoteeField(block) as? NoteeField ?: continue
                    val name = field.name.lowercase()
                    nodes += Node.Field(field)
                    fieldsOfBlocks[block.start] = nodes.lastIndex
                    if (isDefined(name)) definedTwice += block.start else {
                        fields[name] = nodes.lastIndex
                        definedOrder += field.name
                    }
                }
                is NoteeBlock.Table -> {
                    val table = TableValues(block)
                    tablesOfBlocks[block.start] = table
                    addNodesOf(table)
                    val typedName = block.caption?.name ?: continue
                    val name = typedName.lowercase()
                    if (isDefined(name)) definedTwice += block.start else {
                        tables[name] = table
                        definedOrder += typedName
                    }
                }
                else -> {}
            }
        }
    }

    // A ::note line: a link that names the other note, or a card. Past NOTEE_MAX_LINKS links, or for
    // the note itself, the line names nothing
    private fun collectLink(block: NoteeBlock.Directive) {
        val reading = readNoteeNoteLink(block)
        if (reading !is NoteeNoteLink) {
            linksOfBlocks[block.start] = reading
            return
        }
        linkedUuids += reading.uuid
        if (linkCount >= NOTEE_MAX_LINKS) {
            linksOfBlocks[block.start] = NoteeLinkCard(NoteeLinkProblem.TooMany, listOf(NOTEE_MAX_LINKS.toString()))
            return
        }
        val linked = linkedOf(reading)
        if (linked == NoteeLinked.Itself) {
            linksOfBlocks[block.start] = NoteeLinkCard(NoteeLinkProblem.ItselfLinked)
            return
        }
        linkCount++
        linksOfBlocks[block.start] = reading
        linkedOfBlocks[block.start] = linked
        val name = reading.name.lowercase()
        if (isDefined(name)) definedTwice += block.start else {
            links[name] = linked
            definedOrder += reading.name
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
        is Node.Column -> if (node.table.cellNodes.isEmpty()) emptyList() else node.table.block.rows.indices.mapNotNull { row ->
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
        val readers = arrayOfNulls<MutableList<Int>>(nodes.size)
        val waitingFor = IntArray(nodes.size)
        for (index in nodes.indices) {
            for (read in readsOf(nodes[index])) {
                val list = readers[read] ?: ArrayList<Int>(4).also { readers[read] = it }
                list += index
                waitingFor[index]++
            }
        }
        values.ensureCapacity(nodes.size)
        repeat(nodes.size) { values.add(null) }
        val ready = ArrayDeque<Int>(nodes.size)
        for (i in waitingFor.indices) if (waitingFor[i] == 0) ready.addLast(i)
        while (ready.isNotEmpty()) {
            val index = ready.removeFirst()
            values[index] = compute(nodes[index])
            readers[index]?.forEach { reader -> if (--waitingFor[reader] == 0) ready.addLast(reader) }
        }
        for (i in values.indices) if (values[i] == null) values[i] = NoteeData.Error(NoteeFormulaProblem.Cycle)
    }

    private fun compute(node: Node): NoteeData = when (node) {
        is Node.Field -> formulaOf(node.field)?.valueIn(this) ?: literalValueOf(node.field)
        is Node.Api -> answerOf(node.name) ?: NoteeData.Waiting
        is Node.Cell -> node.formula.valueIn(RowNames(node.table, node.row))
        is Node.Column -> COLUMN_PENDING
        is Node.Table -> TABLE_PENDING
    }

    private fun valueOfNode(index: Int): NoteeData {
        val v = values[index] ?: return NoteeData.Error(NoteeFormulaProblem.Cycle)
        return when {
            v === COLUMN_PENDING -> {
                val node = nodes[index] as Node.Column
                node.table.columnItems(node.column)
            }
            v === TABLE_PENDING -> {
                val node = nodes[index] as Node.Table
                node.table.wholeTable
            }
            else -> v
        }
    }

    override fun valueOf(name: String): NoteeData? {
        fields[name.lowercase()]?.let { return valueOfNode(it) }
        links[name.lowercase()]?.let { linked ->
            return if (linked is NoteeLinked.Found) NoteeData.Error(NoteeFormulaProblem.IsANote, listOf(name)) else valueThrough(name, linked, null)
        }
        return tables[name.lowercase()]?.let { valueOfNode(it.tableNode) }
    }

    override fun columnOf(table: String, column: String): NoteeData? {
        links[table.lowercase()]?.let { return valueThrough(table, it, column) }
        val named = tables[table.lowercase()] ?: return null
        return named.columnOf(column).takeIf { it >= 0 }?.let { valueOfNode(named.columnNodes[it]) }
    }

    // What name.key reads in the note a link names: a value of that note, computed on its own
    private fun valueThrough(name: String, linked: NoteeLinked, key: String?): NoteeData = when (linked) {
        is NoteeLinked.Found -> key?.let { linked.values.valueOf(it) } ?: NoteeData.Error(NoteeFormulaProblem.UnknownName, listOf("$name.$key"))
        is NoteeLinked.NotFollowed -> NoteeData.Error(NoteeFormulaProblem.LinkNotFollowed, listOf(linked.readerName))
        NoteeLinked.Absent, NoteeLinked.Itself -> NoteeData.Error(NoteeFormulaProblem.NoteAbsent, listOf(name))
        NoteeLinked.Locked -> NoteeData.Error(NoteeFormulaProblem.NoteLocked, listOf(name))
    }

    // What this ::note line reads as: its link or the card that says why it has none
    fun linkOf(directive: NoteeBlock.Directive): NoteeLinkOrCard? = linksOfBlocks[directive.start]

    // The note this ::note line links to, when it is followed
    fun linkedOf(directive: NoteeBlock.Directive): NoteeLinked? = linkedOfBlocks[directive.start]

    // Whether the note defines this name: a field, a table, an api or a link, in any case
    fun defines(name: String): Boolean = isDefined(name.lowercase())

    // The names the note defines, in its order, each with the names one level down: the columns of
    // a table, the keys of a field or an api whose value is an object, the fields and tables of a
    // linked note. What the editor offers while a formula is typed
    fun definedNames(): List<NoteeDefinedName> = definedOrder.map { name ->
        val key = name.lowercase()
        fields[key]?.let { index ->
            val value = valueOfNode(index)
            val keys = (value as? NoteeData.Record)?.fields?.keys?.toList().orEmpty()
            val kind = if (nodes[index] is Node.Api) NoteeDefinedKind.Api else NoteeDefinedKind.Field
            return@map NoteeDefinedName(name, kind, keys, isList = value is NoteeData.Items)
        }
        tables[key]?.let { table -> return@map NoteeDefinedName(name, NoteeDefinedKind.Table, table.names.filterNotNull(), isList = true) }
        // A linked note is read one note deep: its apis and its own links are never read
        val linked = links[key] as? NoteeLinked.Found
        val keys = linked?.values?.definedNames().orEmpty()
            .filter { it.kind == NoteeDefinedKind.Field || it.kind == NoteeDefinedKind.Table }.map { it.name }
        NoteeDefinedName(name, NoteeDefinedKind.Link, keys)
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

// A cell as a value: empty, a checkbox ([ ] / [x]) as a boolean, a number as typed when it is
// exactly one (1.20 and 1,20 both are), and text otherwise
fun noteeCellValueOf(text: String): NoteeData = when {
    text.isEmpty() -> NoteeData.Empty
    else -> noteeTableCellCheckboxOf(text)?.let { NoteeData.Bool(it) }
        ?: numberOf(text)
        ?: NoteeData.Text(text)
}

private fun numberOf(text: String): NoteeData.Number? =
    if (isNoteeNumber(text)) NoteeData.Number(text.replace(',', '.').replace('−', '-').toDouble(), typed = text) else null

// What a name of a note is, for the editor's suggestions
enum class NoteeDefinedKind { Field, Table, Api, Link }

// A name a note defines, as typed, with the names one level down it, as the columns of a table.
// isList: its value is a list, which a graph's x: or y: line can read
data class NoteeDefinedName(
    val name: String,
    val kind: NoteeDefinedKind,
    val keys: List<String> = emptyList(),
    val isList: Boolean = false,
)
