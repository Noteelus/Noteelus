package com.melanoxy.noteelus.core.notee

// A linked note (4.18): ::note[label]{name=<uuid>}. The first name=value is the link: its name joins
// the note's names, and its value is the uuid of the other note. The attributes after it are
// settings, which v1 keeps and ignores. A note found by its uuid survives a rename and Drive sync

// At most this many ::note lines are followed in a note: one note then costs at most 17 parses
const val NOTEE_MAX_LINKS = 16

// What a ::note line gives: a link, or a card that says why it gives none
sealed interface NoteeLinkOrCard

data class NoteeNoteLink(
    val name: String, // as typed: names are compared in any case
    val uuid: String, // in small letters, as NoteEntity.uuid
    val label: String, // what the line says the other note is called, empty when it says nothing
    val hasIgnoredSettings: Boolean, // the attributes after the link, which v1 defines none of
) : NoteeLinkOrCard

enum class NoteeLinkProblem {
    NoLink, // no name=value
    UnreadableUuid, // [the value], which is no uuid
    ItselfLinked, // the uuid of the note the line is in
    TooMany, // past NOTEE_MAX_LINKS lines
}

data class NoteeLinkCard(val problem: NoteeLinkProblem, val args: List<String> = emptyList()) : NoteeLinkOrCard

// Whether this directive is a ::note line. No levels in v1: ::note-x is a directive of a later version
fun isNoteeNoteLink(directive: NoteeBlock.Directive) = directive.name == "note"

// The link of a ::note line, or the card of a line that names no note. Whether the note links itself
// or one link too many is known by the whole note: NoteeNoteValues says so
fun readNoteeNoteLink(directive: NoteeBlock.Directive): NoteeLinkOrCard {
    val index = directive.attributes.indexOfFirst { it.value != null }
    if (index < 0) return NoteeLinkCard(NoteeLinkProblem.NoLink)
    val attribute = directive.attributes[index]
    val value = attribute.value!!.text.trimNoteeSpaces()
    if (!isNoteeUuid(value)) return NoteeLinkCard(NoteeLinkProblem.UnreadableUuid, listOf(attribute.value.typed))
    return NoteeNoteLink(
        name = attribute.name,
        uuid = value.lowercase(),
        label = directive.label?.let(::unescapedLabel).orEmpty(),
        hasIgnoredSettings = index < directive.attributes.lastIndex,
    )
}

// 8-4-4-4-12 hexadecimal digits, in any case
fun isNoteeUuid(text: String): Boolean {
    if (text.length != 36) return false
    return text.indices.all { index ->
        if (index == 8 || index == 13 || index == 18 || index == 23) text[index] == '-'
        else text[index] in '0'..'9' || text[index] in 'a'..'f' || text[index] in 'A'..'F'
    }
}

// The label as the line writes it: a \ before ASCII punctuation makes it literal (5), as \] for ]
private fun unescapedLabel(label: String): String = buildString {
    var index = 0
    while (index < label.length) {
        if (label[index] == '\\' && index + 1 < label.length && label[index + 1] in ASCII_PUNCTUATION) index++
        append(label[index])
        index++
    }
}

// The line the picker writes for a note: its title as the label, with \, [ and ] written \\, \[
// and \], so that the label closes where it should, a line break as a space, and a name the note
// does not define yet
fun noteeNoteLinkLine(title: String, name: String, uuid: String): String {
    val label = title.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')
        .replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
    return "::note[$label]{$name=$uuid}"
}

// The name a link to a note of this title takes: slug(title), then _2, _3 and so on while the note
// already defines it. A title with no letter or digit gives note. A word formulas keep for
// themselves would name a link no formula reads: « Or » gives or_2
fun noteeNoteLinkName(title: String, isDefined: (String) -> Boolean): String {
    val base = noteeSlugOf(title).ifEmpty { "note" }
    if (base !in NOTEE_RESERVED_WORDS && !isDefined(base)) return base
    var rank = 2
    while (isDefined("${base}_$rank")) rank++
    return "${base}_$rank"
}

// The uuids the ::note lines of these blocks link to, sections included: the rows to read before
// the values of the note are computed. The followed links and the note itself need 17 uuids at
// most. The sections are gone through with a stack of their own
fun noteeLinkedUuidsOf(blocks: List<NoteeBlock>): List<String> {
    val uuids = LinkedHashSet<String>()
    val toSee = ArrayDeque<Iterator<NoteeBlock>>()
    toSee.addLast(blocks.iterator())
    while (toSee.isNotEmpty() && uuids.size <= NOTEE_MAX_LINKS) {
        val blocksLeft = toSee.last()
        if (!blocksLeft.hasNext()) {
            toSee.removeLast()
            continue
        }
        when (val block = blocksLeft.next()) {
            is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
            is NoteeBlock.Directive -> if (isNoteeNoteLink(block)) (readNoteeNoteLink(block) as? NoteeNoteLink)?.let { uuids += it.uuid }
            else -> {}
        }
    }
    return uuids.toList()
}
