package com.melanoxy.noteelus.core.notee

// The types of callout of Notee 1, the five of GitHub
enum class NoteeCalloutType { Note, Tip, Important, Warning, Caution }

// A quote whose first line is [!type], as GitHub and Obsidian write one: > [!tip], then
// > Prendre les sacs.
data class NoteeCallout(
    val type: NoteeCalloutType,
    val title: String?, // what follows [!type] on its line, or null: the pane then shows the type
    val text: String, // the lines of the quote after the first
)

// The callout the text of a quote is, or null when its first line is no [!type]. The type ignores
// case, and one Notee 1 does not know is a note, as Obsidian draws it. A + or a - after it folds the
// callout in Obsidian: it is read and left out, since a section folds with :::details
fun readNoteeCallout(quote: String): NoteeCallout? {
    var lineEnd = 0
    while (!isNoteeLineEnd(quote, lineEnd)) lineEnd++
    val close = quote.indexOf(']')
    if (!quote.startsWith("[!") || close !in 3 until lineEnd + 1) return null
    val name = quote.substring(2, close)
    if (!name.all { it.isAsciiLetter() || it in '0'..'9' || it == '-' || it == '_' }) return null

    var title = quote.substring(close + 1, lineEnd)
    if (title.startsWith('+') || title.startsWith('-')) title = title.substring(1)
    else if (title.isNotEmpty() && !title[0].isNoteeSpace()) return null
    val type = NoteeCalloutType.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NoteeCalloutType.Note
    val textStart = if (quote.startsWith("\r\n", lineEnd)) lineEnd + 2 else minOf(lineEnd + 1, quote.length)
    return NoteeCallout(type, title.trimNoteeSpaces().ifEmpty { null }, quote.substring(textStart))
}
