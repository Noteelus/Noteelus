package com.melanoxy.noteelus.notee

// A line directive: ::name[label]{attributes} alone on its line, from its start, as
// ::var[Budget]{budget=80}. The label and the braces can each be left out, and a space can go
// between ] and {, and after }. A line that starts with :: and a letter but does not read so is a
// card that says why, so that a typo never turns a field into a paragraph without a word

// The version of Notee this app reads. A note written for a newer one says so on its first line, as
// ::notee{v=2}
const val NOTEE_VERSION = 1

// The directives Notee 1 writes inside a line, as :red[mot]: the colours of a text, a highlight
// and an underline
val NOTEE_INLINE_DIRECTIVES = setOf("red", "green", "blue", "hl", "u")

// The directives Notee 1 writes alone on their line, as ::var[Budget]{budget=80}
val NOTEE_LINE_DIRECTIVES = setOf("var", "notee")

// The directives Notee 1 writes around other lines, as :::details[Titre] … ::: and :::webclip[Titre]{...} … :::
val NOTEE_CONTAINER_DIRECTIVES = setOf("details", "webclip")

// The flag of a :::details that shows it open by default
const val NOTEE_SECTION_OPEN = "open"

// One attribute between the braces of a directive: a name and its value, or a name alone, a flag
data class NoteeAttribute(
    val name: String, // as typed: names are compared in any case
    val value: NoteeValue?, // null for a flag
    val start: Int = 0, // where the name is in the text: what a picture's writer writes over for a flag
)

// A value after the = of an attribute
data class NoteeValue(
    val kind: NoteeValueKind,
    val text: String, // what a string holds, without its quotes and its escapes; any other value as typed
    val typed: String, // the value as typed, its quotes in
    val start: Int, // where the value is in the text, its quotes in: what a field writes over
    val end: Int,
)

enum class NoteeValueKind {
    Empty, // nom= then the } or another name=
    Bare, // no quote: a word whose type comes from what it is, as 80, true or Paul
    Quoted, // one string, as "Jean Paul": always text
    Mixed, // strings and characters, as "Super U",marché: a list for a setting such as options=
    Computed, // ${…}: a formula
}

// Why a ::name line is no directive, or a ::var line no field. The words in brackets are what the
// card names
enum class NoteeDirectiveProblem {
    UnclosedLabel, // a [ that its line never closes
    UnclosedAttributes, // a { that its line never closes
    UnclosedQuote, // a string that its line never closes
    TextAfter, // something after the directive on its line
    NotInAName, // a name followed by [the character], as the - of nb-personnes
    NotAName, // [a word] where a name goes, as 200 in {p=1 200}
    NotInAValue, // [the character] in a value, as { or `
    QuotesInsideValue, // strings and characters in the value of [a field], as "Jean"Paul
    NoField, // a ::var with no name=value
}

// The directive of the line from start to end, or the card that says why it is none. null when the
// line does not start with :: and a letter: ::: opens a section, and :: alone or ::1 are text
fun readNoteeDirective(text: String, start: Int, end: Int): NoteeBlock? {
    if (!isNoteeDirectiveLine(text, start, end)) return null
    return DirectiveReader(text, end).read(start)
}

// Whether the line from start starts with :: and a letter, as a directive and its card do
internal fun isNoteeDirectiveLine(text: String, start: Int, end: Int) =
    start + 2 < end && text[start] == ':' && text[start + 1] == ':' && text[start + 2].isAsciiLetter()

// The directive whose line starts at start in this text, or null when none does there: a field
// finds its line again with it before it writes
fun noteeDirectiveAt(text: String, start: Int): NoteeBlock.Directive? {
    if (start > text.length || !isNoteeLineStart(text, start)) return null
    var end = start
    while (!isNoteeLineEnd(text, end)) end++
    return readNoteeDirective(text, start, end) as? NoteeBlock.Directive
}

// The N of the ::notee{v=N} on the first line of the note, or null when it has none
fun noteeVersionOf(text: String): Int? {
    val start = noteeFirstLineStart(text)
    var end = start
    while (!isNoteeLineEnd(text, end)) end++
    return (readNoteeDirective(text, start, end) as? NoteeBlock.Directive)?.let(::noteeVersionOf)
}

// The N of ::notee{v=N}, or null for another directive or a v that is no whole number
fun noteeVersionOf(directive: NoteeBlock.Directive): Int? {
    if (directive.name != "notee") return null
    val v = directive.attributes.firstOrNull { it.name.equals("v", ignoreCase = true) }?.value ?: return null
    if (v.kind != NoteeValueKind.Bare || v.text.any { it !in '0'..'9' }) return null
    return v.text.toIntOrNull() ?: Int.MAX_VALUE
}

// Whether the braces at open hold attributes that read, closed just before end, as the settings that
// end the fence line of a graph: ```graph-bar Dépenses {height=200}
internal fun isNoteeAttributes(text: String, open: Int, end: Int): Boolean =
    DirectiveReader(text, end).attributesEnd(open) == end

// The attributes of a group of braces as typed, {w=60% align=center}, in the order typed and with
// their places in it, and whether it holds a #word or a .word kept for later. null when it does not
// read as attributes
internal class NoteeAttributeGroup(val attributes: List<NoteeAttribute>, val hasReservedWords: Boolean)

internal fun readNoteeAttributeGroup(group: String): NoteeAttributeGroup? {
    if (!group.startsWith('{')) return null
    val reader = DirectiveReader(group, group.length)
    val attributes = mutableListOf<NoteeAttribute>()
    if (reader.readAttributes(0, attributes) != group.length) return null
    return NoteeAttributeGroup(attributes, reader.reservedWords > 0)
}

// The attributes between the braces at open, closed just before end, with where each value is in
// the text: what the settings panel of a graph writes over. null when they do not read
internal fun readNoteeAttributes(text: String, open: Int, end: Int): List<NoteeAttribute>? {
    val attributes = mutableListOf<NoteeAttribute>()
    return attributes.takeIf { DirectiveReader(text, end).attributesEnd(open, it) == end }
}

// The text without the {settings} that may end it, read as the attributes of a directive: the
// title of a graph, the text of a Table: line, a header of a table. A {…} that holds no settings, as
// {2026}, is part of the text
internal fun String.withoutNoteeSettings(): String {
    val open = lastIndexOf('{')
    val hasSettings = open >= 0 && isNoteeAttributes(this, open, length)
    return if (hasSettings) substring(0, open).trimNoteeSpaces() else this
}

// Whether the note is written for a newer version of Notee than this app: the pane writes nothing
// into it, so that nothing this app does not know is lost
fun isNoteeOfANewerVersion(text: String) = (noteeVersionOf(text) ?: NOTEE_VERSION) > NOTEE_VERSION

// Reads a directive on one line, up to end. Each step gives null when the line does not read, with
// the problem that says why. Plain loops: a line of any length takes no room on the stack
private class DirectiveReader(private val text: String, private val end: Int) {

    private var problem = NoteeDirectiveProblem.TextAfter
    private var problemArgs = emptyList<String>()

    private fun <T> fail(problem: NoteeDirectiveProblem, vararg args: String): T? {
        this.problem = problem
        problemArgs = args.toList()
        return null
    }

    fun read(start: Int): NoteeBlock =
        directive(start) ?: NoteeBlock.DirectiveError(start, end, problem, problemArgs)

    fun attributesEnd(open: Int, attributes: MutableList<NoteeAttribute> = mutableListOf()): Int? = readAttributes(open, attributes)

    // How many #word and .word the attributes read held
    var reservedWords = 0
        private set

    private fun directive(start: Int): NoteeBlock.Directive? {
        // The name: letters, digits, - and _, with no - or _ at its end
        var index = start + 2
        while (index < end && (text[index].isAsciiLetter() || text[index] in '0'..'9' || text[index] == '-' || text[index] == '_')) index++
        while (text[index - 1] == '-' || text[index - 1] == '_') index--
        val name = text.substring(start + 2, index).lowercase()

        var label: String? = null
        if (index < end && text[index] == '[') {
            val close = labelEnd(index) ?: return fail(NoteeDirectiveProblem.UnclosedLabel)
            label = text.substring(index + 1, close)
            index = close + 1
        }

        val attributes = mutableListOf<NoteeAttribute>()
        val open = indexAfterSpaces(index)
        if (open < end && text[open] == '{') index = readAttributes(open, attributes) ?: return null

        if (indexAfterSpaces(index) != end) return fail(NoteeDirectiveProblem.TextAfter)
        return NoteeBlock.Directive(start, index, name, label, attributes)
    }

    // Where the ] that closes the [ at open is: the [ ] inside it are counted, and a \] is a ]. null
    // when the line never closes it
    private fun labelEnd(open: Int): Int? {
        var depth = 0
        var index = open
        while (index < end) {
            when (text[index]) {
                '\\' -> if (index + 1 < end && text[index + 1] in ASCII_PUNCTUATION) index++
                '[' -> depth++
                ']' -> if (--depth == 0) return index
            }
            index++
        }
        return null
    }

    // The attributes between the { at open and the } that closes it, apart by spaces. Gives where
    // they end, just after the }. A \ is a character of its own there: {d=C:\Users} is a folder
    fun readAttributes(open: Int, attributes: MutableList<NoteeAttribute>): Int? {
        var index = open + 1
        while (true) {
            index = indexAfterSpaces(index)
            if (index == end) return fail(NoteeDirectiveProblem.UnclosedAttributes)
            val char = text[index]
            index = when {
                char == '}' -> return index + 1
                // #word and .word are kept for later, and read as nothing
                char == '#' || char == '.' -> wordEnd(index).also { reservedWords++ }
                char.isLetter() || char == '_' -> readAttribute(index, attributes) ?: return null
                else -> return fail(NoteeDirectiveProblem.NotAName, text.substring(index, wordEnd(index)))
            }
        }
    }

    // One attribute from its name at start, name=value or a name alone, with spaces around the = or
    // not. Gives where it ends
    private fun readAttribute(start: Int, attributes: MutableList<NoteeAttribute>): Int? {
        val nameEnd = nameEnd(start)
        val name = text.substring(start, nameEnd)
        val equals = indexAfterSpaces(nameEnd)
        if (equals == end) return fail(NoteeDirectiveProblem.UnclosedAttributes)
        if (text[equals] != '=') {
            // A flag ends at a space or at the }
            if (equals == nameEnd && text[nameEnd] != '}') return fail(NoteeDirectiveProblem.NotInAName, text[nameEnd].toString())
            attributes += NoteeAttribute(name, null, start)
            return nameEnd
        }
        val value = readValue(equals + 1) ?: return null
        attributes += NoteeAttribute(name, value, start)
        return value.end
    }

    // The value after an =. nom= then the }, or a space and another name=, holds nothing
    private fun readValue(afterEquals: Int): NoteeValue? {
        val start = indexAfterSpaces(afterEquals)
        if (start == end) return fail(NoteeDirectiveProblem.UnclosedAttributes)
        if (text[start] == '}' || (start > afterEquals && startsANameAndAnEquals(start))) {
            return NoteeValue(NoteeValueKind.Empty, "", "", afterEquals, afterEquals)
        }
        if (text[start] == '=') return fail(NoteeDirectiveProblem.NotInAValue, "=")

        var index = start
        var kind = NoteeValueKind.Bare
        if (text.startsWith("\${", start)) {
            index = formulaEnd(start + 1) ?: return null
            kind = NoteeValueKind.Computed
        }
        // Strings and characters up to a space or the }
        var strings = 0
        var characters = 0
        var held = ""
        while (index < end && !text[index].isNoteeSpace() && text[index] != '}') {
            val char = text[index]
            when {
                kind == NoteeValueKind.Computed -> return fail(NoteeDirectiveProblem.NotInAValue, char.toString())
                char in NOTEE_OPENING_QUOTES -> {
                    val (string, stringEnd) = readNoteeString(text, index, end) ?: return fail(NoteeDirectiveProblem.UnclosedQuote)
                    held = string
                    strings++
                    index = stringEnd
                }
                char == '»' || char == '{' || char == '`' -> return fail(NoteeDirectiveProblem.NotInAValue, char.toString())
                else -> {
                    characters++
                    index++
                }
            }
        }
        if (index == end) return fail(NoteeDirectiveProblem.UnclosedAttributes)

        val typed = text.substring(start, index)
        if (kind == NoteeValueKind.Bare && strings > 0) {
            kind = if (strings == 1 && characters == 0) NoteeValueKind.Quoted else NoteeValueKind.Mixed
        }
        return NoteeValue(kind, if (kind == NoteeValueKind.Quoted) held else typed, typed, start, index)
    }

    // Where the formula whose { is at open ends, just after the } that closes it: the braces inside
    // it are counted and its strings skipped
    private fun formulaEnd(open: Int): Int? {
        var depth = 0
        var index = open
        while (index < end) {
            when (text[index]) {
                in NOTEE_OPENING_QUOTES -> index = (readNoteeString(text, index, end)?.second ?: return fail(NoteeDirectiveProblem.UnclosedQuote)) - 1
                '{' -> depth++
                '}' -> if (--depth == 0) return index + 1
            }
            index++
        }
        return fail(NoteeDirectiveProblem.UnclosedAttributes)
    }

    // Whether a name then an = start at index, as prenom= after nom= in {nom= prenom=Jean}
    private fun startsANameAndAnEquals(index: Int): Boolean {
        if (!text[index].isLetter() && text[index] != '_') return false
        val equals = indexAfterSpaces(nameEnd(index))
        return equals < end && text[equals] == '='
    }

    // A name is letters, digits and _: budget, qté, temperature_2m
    private fun nameEnd(start: Int): Int {
        var index = start
        while (index < end && (text[index].isLetter() || text[index] in '0'..'9' || text[index] == '_')) index++
        return index
    }

    private fun wordEnd(start: Int): Int {
        var index = start
        while (index < end && !text[index].isNoteeSpace() && text[index] != '}') index++
        return index
    }

    private fun indexAfterSpaces(from: Int): Int {
        var index = from
        while (index < end && text[index].isNoteeSpace()) index++
        return index
    }
}

// ", “ and ” open and close one kind of string, in any order, as a phone types them. « and »
// another
internal const val NOTEE_OPENING_QUOTES = "\"“”«"

// What the string that starts at start holds, and where it ends, just after its closing quote. A \
// before a closing quote of its kind or before a \ is an escape, any other \ is a \. The spaces just
// inside « » are left out. null when the text never closes it before end
internal fun readNoteeString(text: String, start: Int, end: Int = text.length): Pair<String, Int>? {
    val closing = if (text[start] == '«') "»" else "\"“”"
    val string = StringBuilder()
    var index = start + 1
    while (index < end) {
        val char = text[index]
        when {
            char in closing -> {
                val held = if (text[start] == '«') string.toString().trimNoteeSpaces() else string.toString()
                return held to index + 1
            }
            char == '\\' && index + 1 < end && (text[index + 1] in closing || text[index + 1] == '\\') -> {
                string.append(text[index + 1])
                index++
            }
            else -> string.append(char)
        }
        index++
    }
    return null
}

internal fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'
