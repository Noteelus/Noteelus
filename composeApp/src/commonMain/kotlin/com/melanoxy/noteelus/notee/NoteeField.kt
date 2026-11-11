package com.melanoxy.noteelus.notee

// A field: ::var[label]{name=value settings}, as ::var-ro-num[Budget (€)]{budget=80}. Its levels
// can go in any order and any case: edit, ro or hide for its mode, str, num, int, bool or choice for
// its type, and none is needed. The field is the first name=value, the attributes after it are its
// settings

// What a ::var line gives: a field, or a card that says why it gives none
sealed interface NoteeFieldOrCard

data class NoteeField(
    val name: String,
    val label: String, // the name when the line has no label
    val mode: String, // edit, ro or hide
    val type: String, // str, num, int, bool or choice
    val value: NoteeValue,
    // The flags just after a value written without quotes, as Paul in {nom=Jean Paul}: a space ends
    // a value
    val ignoredWords: List<String>,
    // The items of options=, for a choice: options=marché,supérette or options="0,5 L","1 L"
    val options: List<String> = emptyList(),
    // Whether the line says -edit for a computed value, which is never written
    val isEditIgnored: Boolean = false,
) : NoteeFieldOrCard

data class NoteeFieldCard(val problem: NoteeDirectiveProblem, val args: List<String> = emptyList()) : NoteeFieldOrCard

// The levels of a ::var line: its modes, then its types. The editor offers them as it is typed
internal val NOTEE_FIELD_MODES = listOf("edit", "ro", "hide")
internal val NOTEE_FIELD_TYPES = listOf("str", "num", "int", "bool", "choice")

// The setting of a ::var that lists its choices, after its name=value
const val NOTEE_FIELD_OPTIONS = "options"

fun readNoteeField(directive: NoteeBlock.Directive): NoteeFieldOrCard {
    // An unknown level is left out
    val levels = directive.name.split('-').drop(1)
    val fieldIndex = directive.attributes.indexOfFirst { it.value != null }
    if (fieldIndex < 0) return NoteeFieldCard(NoteeDirectiveProblem.NoField)
    val name = directive.attributes[fieldIndex].name
    val value = directive.attributes[fieldIndex].value!!
    if (value.kind == NoteeValueKind.Mixed) return NoteeFieldCard(NoteeDirectiveProblem.QuotesInsideValue, listOf(name))
    val settings = directive.attributes.drop(fieldIndex + 1)
    val mode = levels.firstOrNull { it in NOTEE_FIELD_MODES } ?: "edit"
    val options = settings.firstOrNull { it.isOptions() }?.value?.let { noteeListItems(it.typed) }.orEmpty()

    return NoteeField(
        name = name,
        label = directive.label ?: name,
        // A computed value is never written: it is read-only, or hidden with -hide
        mode = if (value.kind == NoteeValueKind.Computed && mode == "edit") "ro" else mode,
        type = levels.firstOrNull { it in NOTEE_FIELD_TYPES } ?: typeOf(value, hasOptions = settings.any { it.isOptions() }),
        value = value,
        ignoredWords = if (value.kind == NoteeValueKind.Bare) settings.takeWhile { it.value == null }.map { it.name } else emptyList(),
        options = options,
        isEditIgnored = value.kind == NoteeValueKind.Computed && levels.any { it.equals("edit", ignoreCase = true) },
    )
}

// The items of a list setting (4.10): a comma list, each item trimmed, and an item holding a space or
// a comma quoted on its own, as marché,supérette or "Super U","0,5 L". One pass over the text
internal fun noteeListItems(raw: String): List<String> {
    val items = mutableListOf<String>()
    var index = 0
    while (index < raw.length) {
        while (index < raw.length && raw[index].isNoteeSpace()) index++
        if (index >= raw.length) break
        val string = if (raw[index] in NOTEE_OPENING_QUOTES) readNoteeString(raw, index, raw.length) else null
        if (string != null) {
            items += string.first
            index = string.second
            // Anything between the closing quote and the next comma is not part of an item
            while (index < raw.length && raw[index] != ',') index++
            index++
        } else {
            val comma = raw.indexOf(',', index).let { if (it < 0) raw.length else it }
            raw.substring(index, comma).trimNoteeSpaces().takeIf { it.isNotEmpty() }?.let { items += it }
            index = comma + 1
        }
    }
    return items
}

private fun NoteeAttribute.isOptions() = value != null && name.equals(NOTEE_FIELD_OPTIONS, ignoreCase = true)

// Whether the field is named as a setting of Notee 1, as in ::var{options=a,b m=a}: the setting was
// written first, where the field goes
fun NoteeField.isNamedAsASetting() = name.equals(NOTEE_FIELD_OPTIONS, ignoreCase = true)

// The type a value gives a field that has no type level: a choice with options=, text in quotes, and
// for a value without quotes, yes/no for true or false, a number for a number, text for anything
// else. These are frozen: 2026-11-03, 10:30 and 20% are text forever, and a new type needs its level
private fun typeOf(value: NoteeValue, hasOptions: Boolean): String = when {
    hasOptions -> "choice"
    value.kind != NoteeValueKind.Bare -> "str"
    value.text.equals("true", ignoreCase = true) || value.text.equals("false", ignoreCase = true) -> "bool"
    isNoteeNumber(value.text) -> "num"
    else -> "str"
}

// Whether text is a number as a field or a cell holds one: 12, -0,5 or 1.20, with a point or a comma.
// 06000 and 0612 are text, so that a postal code or a phone number stays one, and so are 1 200, 20%
// and 1.20 €. A whole number has no point and no comma
fun isNoteeNumber(text: String, isWhole: Boolean = false): Boolean {
    var index = if (text.startsWith('-') || text.startsWith('−')) 1 else 0
    val digits = index
    while (index < text.length && text[index] in '0'..'9') index++
    if (index == digits || (text[digits] == '0' && index > digits + 1)) return false
    if (!isWhole && index < text.length && (text[index] == '.' || text[index] == ',')) {
        val decimals = ++index
        while (index < text.length && text[index] in '0'..'9') index++
        if (index == decimals) return false
    }
    return index == text.length
}

// What the field of this ::var line writes over its value for a text typed in it, or null when it
// writes nothing: a field that is not for editing, a computed value, or a text its type cannot
// take, as abc or nothing in a number field. line is the directive, from its ::.
// The kind of the value, its quotes and its decimal separator stay as they were: {budget=12,50} and
// 13.5 write 13,5, “Jean” and Marie write “Marie”. A value without quotes keeps none when it reads
// back as the same text of the same type: {nom=Paul} and 80 write "80", or the field would be a
// number. A line break is written as a space, since a directive holds one line
fun noteeFieldValueOf(line: String, typed: String): String? {
    val directive = readNoteeDirective(line, 0, line.length) as? NoteeBlock.Directive ?: return null
    val field = readNoteeField(directive) as? NoteeField ?: return null
    if (field.mode != "edit") return null
    val value = field.value

    val text = when (field.type) {
        "num" -> typed.takeIf { isNoteeNumber(it) }?.let { if (',' in value.text) it.replace('.', ',') else it.replace(',', '.') }
        "int" -> typed.takeIf { isNoteeNumber(it, isWhole = true) }
        "bool" -> typed.lowercase().takeIf { it == "true" || it == "false" }
        else -> typed.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')
    } ?: return null

    val written = buildList {
        // A \ is always written in quotes, where it reads the same wherever a value is written
        if (value.kind != NoteeValueKind.Quoted && '\\' !in text) add(text)
        if (value.kind == NoteeValueKind.Quoted) add(text.quoted(open = value.typed.first(), close = value.typed.last()))
        // Where the quotes it had would lose some of it: the spaces just inside « » are left out
        add(text.quoted(open = '"', close = '"'))
    }
    return written.firstOrNull { readsBack(line, field, it, text) }
}

// Between these quotes, with a \ before a \ and before each quote that would close it
internal fun String.quoted(open: Char, close: Char): String {
    val closing = if (open == '«') "»" else "\"“”"
    return buildString {
        append(open)
        this@quoted.forEach { char ->
            if (char == '\\' || char in closing) append('\\')
            append(char)
        }
        append(close)
    }
}

// Whether the line, with written in place of the value of its field, holds the same field with text
// as its value, of the same type and mode: ${x} written without quotes would be computed
private fun readsBack(line: String, field: NoteeField, written: String, text: String): Boolean {
    val writtenLine = line.replaceRange(field.value.start, field.value.end, written)
    val directive = readNoteeDirective(writtenLine, 0, writtenLine.length) as? NoteeBlock.Directive ?: return false
    val readBack = readNoteeField(directive) as? NoteeField ?: return false
    return readBack.name == field.name && readBack.value.text == text && readBack.type == field.type &&
        readBack.mode == field.mode && readBack.value.start == field.value.start
}
