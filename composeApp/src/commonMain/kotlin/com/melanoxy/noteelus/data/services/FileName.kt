package com.melanoxy.noteelus.data.services

private const val FILE_NAME_MAX_LENGTH = 100
private const val FILE_NAME_MAX_BYTES = 255 // in UTF-8, with the extension: ext4 and f2fs take no more (Android, Linux)
private const val FORBIDDEN_IN_FILE_NAME = "/\\:*?\"<>|"

// Windows keeps these names for its devices, whatever comes after a dot and with the spaces
// before it dropped: « NUL.txt.md » and « NUL .txt » are NUL
private val WINDOWS_DEVICE_NAMES = setOf("CON", "PRN", "AUX", "NUL") +
        "0123456789¹²³".flatMap { listOf("COM$it", "LPT$it") }

// The name of the file of a note or a folder, short enough to take its extension. The same rule
// for every file the app writes (Télécharger, and later the Drive sync), so that a name works on
// Android, iOS, the Mac and Windows. untitled is the name of a title with nothing left
fun fileNameFor(title: String, untitled: String, extension: String): String {
    val safe = nfcOf(title)
        .map { if (it in FORBIDDEN_IN_FILE_NAME || it.isISOControl()) '-' else it }
        .joinToString("")
        .trimDotsAndSpaces()
    // About 100 characters, without cutting an emoji in two
    val cut = safe.take(FILE_NAME_MAX_LENGTH).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
    val name = cut.trimDotsAndSpaces().ifEmpty { untitled }
    val device = name.substringBefore('.').trimEnd(' ')
    val named = if (device.uppercase() in WINDOWS_DEVICE_NAMES) "$device-" + name.removePrefix(device) else name
    return named.cutToHoldWith(".$extension")
}

// The title of a note made from a file: its name without the extension. Only the trim of the
// rule above applies, the title keeps every character of the name
fun noteTitleFor(fileName: String, untitled: String): String {
    return fileName.substringBeforeLast('.').trimDotsAndSpaces().ifEmpty { untitled }
}

// A leading dot hides the file, Windows drops a trailing one
private fun String.trimDotsAndSpaces() = trim('.', ' ')

// The name, cut so that it holds in FILE_NAME_MAX_BYTES with what comes after it (« .md », or
// « (2).md » for a twin), without cutting an emoji in two
private fun String.cutToHoldWith(ending: String): String {
    val maxBytes = FILE_NAME_MAX_BYTES - ending.encodeToByteArray().size
    var name = this
    while (name.encodeToByteArray().size > maxBytes) {
        name = name.dropLast(if (name.last().isLowSurrogate()) 2 else 1)
    }
    return name.trimDotsAndSpaces()
}

// The text with each accent written as one character with its letter, « é » and not « e » then
// « ´ »: the form in which a phone types it (NFC). A name from the Mac may come the other way
expect fun nfcOf(text: String): String

// The names of files side by side in one folder: a twin gets « (2) », « (3) »… Compared without
// case and with the accents written one way, since the Mac and Windows would write « Note.md »
// and « note.md » to one file, and the Mac « Café.md » with its accent one way or the other too
class UniqueFileNames(private val untitled: String, private val extension: String) {

    private val takenNames = mutableSetOf<String>()

    fun next(title: String): String {
        val name = fileNameFor(title, untitled, extension)
        var uniqueName = name
        var number = 2
        while (!takenNames.add(uniqueName.lowercase())) {
            val twin = " (${number++})"
            uniqueName = name.cutToHoldWith("$twin.$extension") + twin
        }
        return uniqueName
    }
}
