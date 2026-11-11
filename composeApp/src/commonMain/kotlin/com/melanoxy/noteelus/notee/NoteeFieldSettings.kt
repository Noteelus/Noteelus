package com.melanoxy.noteelus.notee

// What the settings dialog of a field shows and gives back: the parts of a ::var line it can change.
// The label is the inline source as typed, empty when the line has none. The value is never part of
// it: it stays as it is, whatever the new type is (4.17 rule 5)
data class NoteeFieldSettings(
    val name: String,
    val label: String,
    val type: String, // str, num, int, bool or choice
    val options: List<String> = emptyList(), // the items of options=, for a choice only
)

val NOTEE_FIELD_TYPES = listOf("str", "num", "int", "bool", "choice")

// The settings the ::var line holds now, or null when it holds no field. line is the directive from its ::
fun noteeFieldSettingsOf(line: String): NoteeFieldSettings? {
    val directive = readNoteeDirective(line, 0, line.length) as? NoteeBlock.Directive ?: return null
    val field = readNoteeField(directive) as? NoteeField ?: return null
    return NoteeFieldSettings(field.name, directive.label.orEmpty(), field.type, field.options)
}

// Whether a field name reads: a letter or _, then letters, digits and _ (4.4)
fun isNoteeFieldName(name: String) =
    name.isNotEmpty() && (name[0].isLetter() || name[0] == '_') && name.all { it.isLetterOrDigit() || it == '_' }

// Whether the value of a field fits a type. A value that does not fit is kept as it is and the field
// shows it as a box does when a wrong text is typed in it: nothing is converted or erased
fun noteeValueFitsType(value: String, type: String): Boolean = when (type) {
    "num" -> isNoteeNumber(value)
    "int" -> isNoteeNumber(value, isWhole = true)
    "bool" -> value.equals("true", ignoreCase = true) || value.equals("false", ignoreCase = true)
    else -> true
}

// The changes that give the line of a field these settings, in the line's offsets, only for what
// differs: the rest of the line, the value included, stays byte for byte. An empty list when nothing
// differs, null when the line holds no field, the settings do not read back as they are given (a name
// with a space, a label with a lone ]) or they hold a line break
fun noteeFieldSettingsEdits(line: String, to: NoteeFieldSettings): List<NoteeEdit>? {
    val directive = readNoteeDirective(line, 0, line.length) as? NoteeBlock.Directive ?: return null
    val field = readNoteeField(directive) as? NoteeField ?: return null
    if (to.type !in NOTEE_FIELD_TYPES || !isNoteeFieldName(to.name)) return null
    val options = if (to.type == "choice") to.options.map { it.trim() }.filter { it.isNotEmpty() } else emptyList()
    if ((listOf(to.label) + options).any { '\n' in it || '\r' in it }) return null

    val edits = mutableListOf<NoteeEdit>()
    val nameEnd = levelsEnd(line)
    // The type is a level of the directive's name, var-ro-num: it replaces the one there, or goes last
    if (to.type != field.type) {
        val level = levelsOf(line, nameEnd).firstOrNull { line.substring(it.first, it.last + 1).lowercase() in NOTEE_FIELD_TYPES }
        edits += if (level != null) NoteeEdit(level.first, level.last + 1, to.type) else NoteeEdit(nameEnd, nameEnd, "-${to.type}")
    }
    if (to.label != directive.label.orEmpty()) {
        val old = directive.label
        edits += when {
            old == null -> NoteeEdit(nameEnd, nameEnd, "[${to.label}]")
            to.label.isEmpty() -> NoteeEdit(nameEnd, nameEnd + old.length + 2, "")
            else -> NoteeEdit(nameEnd + 1, nameEnd + 1 + old.length, to.label)
        }
    }
    val fieldAttribute = directive.attributes.first { it.value != null }
    if (to.name != field.name) edits += NoteeEdit(fieldAttribute.start, fieldAttribute.start + fieldAttribute.name.length, to.name)

    val settings = directive.attributes.drop(directive.attributes.indexOf(fieldAttribute) + 1)
    val optionsAttribute = settings.firstOrNull { it.value != null && it.name.equals("options", ignoreCase = true) }
    val written = options.joinToString(",") { optionText(it) }
    if (optionsAttribute != null) {
        val value = optionsAttribute.value!!
        if (options.isEmpty()) {
            // The attribute goes with the spaces before it, so that no double space is left
            var start = optionsAttribute.start
            while (start > 0 && line[start - 1].isNoteeSpace()) start--
            edits += NoteeEdit(start, value.end, "")
        } else if (options != field.options) {
            edits += NoteeEdit(value.start, value.end, written)
        }
    } else if (options.isNotEmpty()) {
        val last = directive.attributes.last()
        val end = last.value?.end ?: (last.start + last.name.length)
        edits += NoteeEdit(end, end, " options=$written")
    }

    if (edits.isEmpty()) return edits
    val sorted = edits.sortedBy { it.start }
    if (!sorted.areApartWithin(line.length)) return null
    // It must read back as given, the value as it was
    val after = line.withNoteeEdits(sorted)
    val readBack = noteeFieldSettingsOf(after) ?: return null
    val newDirective = readNoteeDirective(after, 0, after.length) as? NoteeBlock.Directive ?: return null
    val newField = readNoteeField(newDirective) as? NoteeField ?: return null
    val isAsGiven = readBack == NoteeFieldSettings(to.name, to.label, to.type, options) &&
        newField.value.text == field.value.text && newField.value.kind == field.value.kind && newField.mode == field.mode
    return sorted.takeIf { isAsGiven }
}

// Where the name of the directive ends, after its levels: letters, digits, - and _, none of the last two last
private fun levelsEnd(line: String): Int {
    var index = 2
    while (index < line.length && (line[index].isAsciiLetter() || line[index] in '0'..'9' || line[index] == '-' || line[index] == '_')) index++
    while (line[index - 1] == '-' || line[index - 1] == '_') index--
    return index
}

// The places of the levels after var in the name, as typed
private fun levelsOf(line: String, nameEnd: Int): List<IntRange> {
    val levels = mutableListOf<IntRange>()
    var start = 2
    while (start < nameEnd) {
        var end = start
        while (end < nameEnd && line[end] != '-') end++
        if (start > 2 && end > start) levels += start until end
        start = end + 1
    }
    return levels
}

// An item of options= as it is written: bare when it reads back as it is, in quotes otherwise
private fun optionText(item: String): String =
    if (item.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }) item else item.quoted(open = '"', close = '"')
