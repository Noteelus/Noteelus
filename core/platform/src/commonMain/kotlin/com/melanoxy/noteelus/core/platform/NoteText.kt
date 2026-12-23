package com.melanoxy.noteelus.data.services

// The text of a note made from a file. It must be UTF-8: a file in another encoding cannot be
// read, rather than arrive with its letters replaced. The BOM some editors write first goes, and
// the line ends of Windows and of old Macs become the \n of the notes. Nothing else changes
fun noteTextOf(bytes: ByteArray): String {
    return bytes.decodeToString(throwOnInvalidSequence = true)
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
}
