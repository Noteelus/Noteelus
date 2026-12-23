package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeData
import com.melanoxy.noteelus.core.notee.NoteeField
import com.melanoxy.noteelus.core.notee.NoteeFieldCard
import com.melanoxy.noteelus.core.notee.NoteeLinkCard
import com.melanoxy.noteelus.core.notee.NoteeLinked
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.noteeCellWrite
import com.melanoxy.noteelus.core.notee.noteeColumnNamesOf
import com.melanoxy.noteelus.core.notee.noteeFieldValueOf
import com.melanoxy.noteelus.core.notee.noteeRowAdded
import com.melanoxy.noteelus.core.notee.noteeRowAddedIndex
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import com.melanoxy.noteelus.core.notee.readNoteeField
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs

data class NoteeFieldInfo(
    val name: String,
    val label: String,
    val type: String,
    val mode: String,
    val rawValue: String,
    val evaluated: JsonElement,
    val options: List<String>,
    val line: Int,
    val error: String? = null,
)

data class NoteeTableCellInfo(
    val raw: String,
    val evaluated: JsonElement,
    val isFormula: Boolean,
    val error: String? = null,
)

data class NoteeTableRowInfo(
    val rowIndex: Int,
    val isFooter: Boolean,
    val cells: List<NoteeTableCellInfo>,
)

data class NoteeTableInfo(
    val index: Int,
    val name: String?,
    val caption: String?,
    val headers: List<String>,
    val columnSlugs: List<String?>,
    val rows: List<NoteeTableRowInfo>,
    val line: Int,
)

data class NoteeDiagnostic(
    val severity: String,
    val code: String,
    val line: Int,
    val message: String,
)

data class NoteeInspectionResult(
    val fields: List<NoteeFieldInfo>,
    val tables: List<NoteeTableInfo>,
    val diagnostics: List<NoteeDiagnostic>,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("fields", buildJsonArray {
            fields.forEach { f ->
                add(buildJsonObject {
                    put("name", f.name)
                    put("label", f.label)
                    put("type", f.type)
                    put("mode", f.mode)
                    put("raw_value", f.rawValue)
                    put("evaluated", f.evaluated)
                    if (f.options.isNotEmpty()) {
                        put("options", buildJsonArray { f.options.forEach { add(JsonPrimitive(it)) } })
                    }
                    put("line", f.line)
                    if (f.error != null) put("error", f.error)
                })
            }
        })
        put("tables", buildJsonArray {
            tables.forEach { t ->
                add(buildJsonObject {
                    put("index", t.index)
                    if (t.name != null) put("name", t.name)
                    if (t.caption != null) put("caption", t.caption)
                    put("line", t.line)
                    put("headers", buildJsonArray { t.headers.forEach { add(JsonPrimitive(it)) } })
                    put("column_slugs", buildJsonArray {
                        t.columnSlugs.forEach { slug -> add(if (slug != null) JsonPrimitive(slug) else JsonNull) }
                    })
                    put("rows", buildJsonArray {
                        t.rows.forEach { r ->
                            add(buildJsonObject {
                                put("row_index", r.rowIndex)
                                put("is_footer", r.isFooter)
                                put("cells", buildJsonArray {
                                    r.cells.forEach { c ->
                                        add(buildJsonObject {
                                            put("raw", c.raw)
                                            put("evaluated", c.evaluated)
                                            put("is_formula", c.isFormula)
                                            if (c.error != null) put("error", c.error)
                                        })
                                    }
                                })
                            })
                        }
                    })
                })
            }
        })
        put("diagnostics", diagnosticsToJson())
    }

    fun diagnosticsToJson(): JsonArray = buildJsonArray {
        diagnostics.forEach { d ->
            add(buildJsonObject {
                put("severity", d.severity)
                put("code", d.code)
                put("line", d.line)
                put("message", d.message)
            })
        }
    }
}

sealed interface NoteeEditOutcome {
    data class Updated(val newContent: String, val summary: String) : NoteeEditOutcome
    data class Failed(val message: String) : NoteeEditOutcome
}

object NoteeMcpInspector {

    fun inspect(
        content: String,
        linkedOf: (NoteeNoteLink) -> NoteeLinked = { NoteeLinked.Absent },
    ): NoteeInspectionResult {
        val blocks = parseNoteeBlocksUnprobed(content)
        val values = noteeValuesOf(blocks, linkedOf = linkedOf)
        val fields = mutableListOf<NoteeFieldInfo>()
        val tables = mutableListOf<NoteeTableInfo>()
        val diagnostics = mutableListOf<NoteeDiagnostic>()

        fun lineAt(offset: Int): Int {
            var line = 1
            val limit = offset.coerceIn(0, content.length)
            for (i in 0 until limit) {
                if (content[i] == '\n') line++
            }
            return line
        }

        var tableIndex = 0
        fun walk(list: List<NoteeBlock>) {
            for (block in list) {
                when (block) {
                    is NoteeBlock.Container -> walk(block.blocks)
                    is NoteeBlock.DirectiveError -> {
                        diagnostics += NoteeDiagnostic(
                            severity = "error",
                            code = block.problem.name,
                            line = lineAt(block.start),
                            message = "Directive error (${block.problem.name})${if (block.args.isNotEmpty()) ": ${block.args.joinToString(", ")}" else ""}",
                        )
                    }
                    is NoteeBlock.ContainerCard -> {
                        diagnostics += NoteeDiagnostic(
                            severity = "error",
                            code = block.problem.name,
                            line = lineAt(block.start),
                            message = "Section error (${block.problem.name}) at '${block.mark}'",
                        )
                    }
                    is NoteeBlock.UnclosedFence -> {
                        diagnostics += NoteeDiagnostic(
                            severity = "error",
                            code = "UnclosedFence",
                            line = lineAt(block.start),
                            message = "Unclosed code/block fence",
                        )
                    }
                    is NoteeBlock.Directive -> {
                        val line = lineAt(block.start)
                        if (block.start in values.definedTwice) {
                            diagnostics += NoteeDiagnostic(
                                severity = "warning",
                                code = "DuplicateName",
                                line = line,
                                message = "Duplicate definition name in directive",
                            )
                        }
                        if (isNoteeNoteLink(block)) {
                            when (val link = values.linkOf(block)) {
                                is NoteeLinkCard -> diagnostics += NoteeDiagnostic(
                                    severity = "warning",
                                    code = link.problem.name,
                                    line = line,
                                    message = "Note link problem (${link.problem.name})",
                                )
                                else -> {
                                    when (values.linkedOf(block)) {
                                        NoteeLinked.Absent -> diagnostics += NoteeDiagnostic(
                                            severity = "warning",
                                            code = "NoteAbsent",
                                            line = line,
                                            message = "Linked note not found or not accessible",
                                        )
                                        NoteeLinked.Locked -> diagnostics += NoteeDiagnostic(
                                            severity = "info",
                                            code = "NoteLocked",
                                            line = line,
                                            message = "Linked note is inside a locked encrypted container",
                                        )
                                        else -> {}
                                    }
                                }
                            }
                        } else if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                            when (val read = readNoteeField(block)) {
                                is NoteeFieldCard -> diagnostics += NoteeDiagnostic(
                                    severity = "error",
                                    code = read.problem.name,
                                    line = line,
                                    message = "Field error (${read.problem.name})${if (read.args.isNotEmpty()) ": ${read.args.joinToString(", ")}" else ""}",
                                )
                                is NoteeField -> {
                                    val data = values.valueOfField(block) ?: NoteeData.Empty
                                    val err = errorTextOf(data)
                                    if (err != null) {
                                        diagnostics += NoteeDiagnostic(
                                            severity = "error",
                                            code = (data as NoteeData.Error).problem.code,
                                            line = line,
                                            message = "Field '${read.name}' evaluated to $err",
                                        )
                                    }
                                    fields += NoteeFieldInfo(
                                        name = read.name,
                                        label = read.label,
                                        type = read.type,
                                        mode = read.mode,
                                        rawValue = read.value.text,
                                        evaluated = noteeDataToJson(data),
                                        options = read.options,
                                        line = line,
                                        error = err,
                                    )
                                }
                            }
                        }
                    }
                    is NoteeBlock.Table -> {
                        val line = lineAt(block.start)
                        if (block.start in values.definedTwice) {
                            diagnostics += NoteeDiagnostic(
                                severity = "warning",
                                code = "DuplicateName",
                                line = line,
                                message = "Duplicate table name '${block.caption?.name.orEmpty()}'",
                            )
                        }
                        val headers = block.columns.map { it.header.text }
                        val slugs = noteeColumnNamesOf(headers)
                        val rows = block.rows.mapIndexed { rIdx, row ->
                            val cells = row.cells.mapIndexed { cIdx, cell ->
                                val data = values.valueOfCell(block, rIdx, cIdx) ?: NoteeData.Empty
                                val err = errorTextOf(data)
                                if (err != null) {
                                    diagnostics += NoteeDiagnostic(
                                        severity = "error",
                                        code = (data as NoteeData.Error).problem.code,
                                        line = lineAt(row.start),
                                        message = "Table '${block.caption?.name ?: "#$tableIndex"}' row $rIdx col ${slugs.getOrNull(cIdx) ?: cIdx}: $err",
                                    )
                                }
                                NoteeTableCellInfo(
                                    raw = cell.text,
                                    evaluated = noteeDataToJson(data),
                                    isFormula = cell.isFormula,
                                    error = err,
                                )
                            }
                            NoteeTableRowInfo(rowIndex = rIdx, isFooter = row.isFooter, cells = cells)
                        }
                        tables += NoteeTableInfo(
                            index = tableIndex,
                            name = block.caption?.name,
                            caption = block.caption?.text,
                            headers = headers,
                            columnSlugs = slugs,
                            rows = rows,
                            line = line,
                        )
                        tableIndex++
                    }
                    else -> {}
                }
            }
        }
        walk(blocks)
        return NoteeInspectionResult(fields = fields, tables = tables, diagnostics = diagnostics)
    }

    fun setFieldValue(content: String, fieldName: String, newValue: String): NoteeEditOutcome {
        val target = fieldName.trim()
        if (target.isEmpty()) return NoteeEditOutcome.Failed("field_name must not be empty.")
        val blocks = parseNoteeBlocksUnprobed(content)
        val directive = findFieldDirective(blocks, target)
            ?: return NoteeEditOutcome.Failed("Field '$target' not found in note.")
        val line = content.substring(directive.start, directive.end)
        val field = readNoteeField(directive) as? NoteeField
            ?: return NoteeEditOutcome.Failed("Directive for '$target' is not a valid ::var field.")
        if (field.mode != "edit") {
            return NoteeEditOutcome.Failed("Field '${field.name}' is read-only or computed (mode=${field.mode}) and cannot be set.")
        }
        if (field.type == "choice" && field.options.isNotEmpty() && field.options.none { it == newValue }) {
            return NoteeEditOutcome.Failed(
                "Value '$newValue' is not in allowed options for choice field '${field.name}': ${field.options.joinToString(", ")}"
            )
        }
        val written = noteeFieldValueOf(line, newValue)
            ?: return NoteeEditOutcome.Failed("Value '$newValue' is not valid for field '${field.name}' of type '${field.type}'.")
        val absStart = directive.start + field.value.start
        val absEnd = directive.start + field.value.end
        val updated = content.replaceRange(absStart, absEnd, written)
        return NoteeEditOutcome.Updated(updated, "Updated field ${field.name} = $newValue")
    }

    fun appendTableRow(
        content: String,
        tableName: String?,
        tableIndex: Int?,
        valuesByColumn: Map<String, String>?,
        valuesList: List<String>?,
    ): NoteeEditOutcome {
        val blocks = parseNoteeBlocksUnprobed(content)
        val table = findTable(blocks, tableName, tableIndex)
            ?: return NoteeEditOutcome.Failed("Target table not found (table_name=${tableName ?: "null"}, table_index=${tableIndex ?: "null"}).")
        val tableText = content.substring(table.start, table.end)
        val addedIndex = noteeRowAddedIndex(tableText)
            ?: return NoteeEditOutcome.Failed("Unable to determine insertion index for table.")
        val addEdits = noteeRowAdded(tableText)
            ?: return NoteeEditOutcome.Failed("Unable to insert row into table.")
        var workingTable = tableText.withNoteeEdits(addEdits)
        val headers = table.columns.map { it.header.text }
        val slugs = noteeColumnNamesOf(headers)

        val cellValues: List<Pair<Int, String>> = when {
            valuesByColumn != null && valuesByColumn.isNotEmpty() -> {
                valuesByColumn.entries.map { (colKey, cellVal) ->
                    val colIdx = resolveColumnIndex(headers, slugs, colKey)
                        ?: return NoteeEditOutcome.Failed("Unknown column '$colKey'. Available columns: ${slugs.mapIndexed { i, s -> s ?: headers[i] }.joinToString(", ")}")
                    colIdx to cellVal
                }
            }
            valuesList != null -> {
                if (valuesList.size > headers.size) {
                    return NoteeEditOutcome.Failed("Too many cell values (${valuesList.size}) for table with ${headers.size} columns.")
                }
                valuesList.mapIndexed { idx, value -> idx to value }
            }
            else -> emptyList()
        }

        for ((colIdx, cellVal) in cellValues) {
            if (cellVal.isEmpty()) continue
            val write = noteeCellWrite(workingTable, addedIndex, colIdx, cellVal)
                ?: return NoteeEditOutcome.Failed("Failed to write value '$cellVal' in column $colIdx.")
            workingTable = workingTable.withNoteeEdits(write.edits)
        }
        val updated = content.replaceRange(table.start, table.end, workingTable)
        val label = table.caption?.name ?: "#${tableIndex ?: 0}"
        return NoteeEditOutcome.Updated(updated, "Appended row $addedIndex to table $label")
    }

    fun updateTableCell(
        content: String,
        tableName: String?,
        tableIndex: Int?,
        rowIndex: Int,
        column: String,
        value: String,
    ): NoteeEditOutcome {
        val blocks = parseNoteeBlocksUnprobed(content)
        val table = findTable(blocks, tableName, tableIndex)
            ?: return NoteeEditOutcome.Failed("Target table not found (table_name=${tableName ?: "null"}, table_index=${tableIndex ?: "null"}).")
        if (rowIndex !in table.rows.indices) {
            return NoteeEditOutcome.Failed("row_index $rowIndex out of range (0..${table.rows.lastIndex}).")
        }
        val headers = table.columns.map { it.header.text }
        val slugs = noteeColumnNamesOf(headers)
        val colIdx = resolveColumnIndex(headers, slugs, column)
            ?: return NoteeEditOutcome.Failed("Unknown column '$column'. Available columns: ${slugs.mapIndexed { i, s -> s ?: headers[i] }.joinToString(", ")}")
        val tableText = content.substring(table.start, table.end)
        val write = noteeCellWrite(tableText, rowIndex, colIdx, value)
            ?: return NoteeEditOutcome.Failed("Failed to update cell ($rowIndex, $column) with '$value'.")
        val workingTable = tableText.withNoteeEdits(write.edits)
        val updated = content.replaceRange(table.start, table.end, workingTable)
        val label = table.caption?.name ?: "#${tableIndex ?: 0}"
        return NoteeEditOutcome.Updated(updated, "Updated cell ($rowIndex, $column) in table $label")
    }

    private fun findFieldDirective(blocks: List<NoteeBlock>, fieldName: String): NoteeBlock.Directive? {
        for (block in blocks) {
            when (block) {
                is NoteeBlock.Container -> findFieldDirective(block.blocks, fieldName)?.let { return it }
                is NoteeBlock.Directive -> {
                    if (!isNoteeNoteLink(block) && block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                        val field = readNoteeField(block) as? NoteeField ?: continue
                        if (field.name.equals(fieldName, ignoreCase = true)) return block
                    }
                }
                else -> {}
            }
        }
        return null
    }

    private fun collectTables(blocks: List<NoteeBlock>, out: MutableList<NoteeBlock.Table>) {
        for (block in blocks) {
            when (block) {
                is NoteeBlock.Container -> collectTables(block.blocks, out)
                is NoteeBlock.Table -> out += block
                else -> {}
            }
        }
    }

    private fun findTable(blocks: List<NoteeBlock>, tableName: String?, tableIndex: Int?): NoteeBlock.Table? {
        val tables = mutableListOf<NoteeBlock.Table>()
        collectTables(blocks, tables)
        if (!tableName.isNullOrBlank()) {
            val wanted = tableName.trim()
            tables.firstOrNull { it.caption?.name?.equals(wanted, ignoreCase = true) == true }?.let { return it }
            tables.firstOrNull { it.caption?.text?.equals(wanted, ignoreCase = true) == true }?.let { return it }
            return null
        }
        val idx = tableIndex ?: 0
        return tables.getOrNull(idx)
    }

    private fun resolveColumnIndex(headers: List<String>, slugs: List<String?>, column: String): Int? {
        val trimmed = column.trim()
        slugs.indexOfFirst { it != null && it.equals(trimmed, ignoreCase = true) }.takeIf { it >= 0 }?.let { return it }
        headers.indexOfFirst { it.trim().equals(trimmed, ignoreCase = true) }.takeIf { it >= 0 }?.let { return it }
        trimmed.toIntOrNull()?.takeIf { it in headers.indices }?.let { return it }
        return null
    }

    private fun errorTextOf(data: NoteeData): String? {
        val err = data as? NoteeData.Error ?: return null
        return if (err.args.isEmpty()) err.problem.code else "${err.problem.code} (${err.args.joinToString(", ")})"
    }

    fun noteeDataToJson(data: NoteeData): JsonElement = when (data) {
        is NoteeData.Number -> {
            val v = data.value
            if (v.isFinite() && abs(v - v.toLong().toDouble()) < 1e-12 && v in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble()) {
                JsonPrimitive(v.toLong())
            } else {
                JsonPrimitive(v)
            }
        }
        is NoteeData.Text -> JsonPrimitive(data.text)
        is NoteeData.Bool -> JsonPrimitive(data.value)
        is NoteeData.Items -> buildJsonArray { data.items.forEach { add(noteeDataToJson(it)) } }
        is NoteeData.Record -> buildJsonObject {
            data.fields.forEach { (k, v) -> put(k, noteeDataToJson(v)) }
        }
        NoteeData.Empty -> JsonNull
        NoteeData.Waiting -> JsonPrimitive("…")
        is NoteeData.Error -> JsonPrimitive(errorTextOf(data) ?: data.problem.code)
    }
}
