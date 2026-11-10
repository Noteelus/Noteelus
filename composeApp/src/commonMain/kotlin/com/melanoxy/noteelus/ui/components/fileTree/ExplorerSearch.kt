package com.melanoxy.noteelus.ui.components.fileTree

private val ACCENT_MAP = mapOf(
    'à' to 'a', 'á' to 'a', 'â' to 'a', 'ã' to 'a', 'ä' to 'a', 'å' to 'a',
    'ç' to 'c',
    'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
    'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i',
    'ñ' to 'n',
    'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'õ' to 'o', 'ö' to 'o', 'ø' to 'o',
    'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u',
    'ý' to 'y', 'ÿ' to 'y',
)

// Lowercase with Latin accents stripped, so "ete" and "Été" match each other
internal fun String.unaccentedLowercase(): String = buildString(length) {
    for (char in this@unaccentedLowercase) {
        if (char in '\u0300'..'\u036f') continue
        val lower = char.lowercaseChar()
        append(ACCENT_MAP[lower] ?: lower)
    }
}

fun matchesExplorerQuery(text: String, query: String): Boolean {
    return text.unaccentedLowercase().contains(query.unaccentedLowercase())
}

// Keeps folders whose name matches (with all their notes) and folders that hold a matching note
fun filterExplorerFolders(
    folders: List<FolderElement>,
    query: String,
): List<FolderElement> {
    if (query.isEmpty()) return folders
    return folders.mapNotNull { folder ->
        if (matchesExplorerQuery(folder.name, query)) {
            folder
        } else {
            val matchingNotes = folder.children.filter { note ->
                matchesExplorerQuery(note.name, query)
            }
            if (matchingNotes.isNotEmpty()) {
                folder.copy(children = matchingNotes)
            } else {
                null
            }
        }
    }
}

// Only the favourite notes, under the folders that hold one
fun favouriteExplorerFolders(folders: List<FolderElement>): List<FolderElement> =
    folders.mapNotNull { folder ->
        val favourites = folder.children.filter { it.isFavorite }
        if (favourites.isEmpty()) null else folder.copy(children = favourites)
    }
