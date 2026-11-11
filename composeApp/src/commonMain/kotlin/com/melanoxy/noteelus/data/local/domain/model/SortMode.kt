package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlin.jvm.JvmName
import kotlin.time.Instant

// How the explorer lists each level: the containers, the folders, the notes. One mode for the whole tree, kept on
// this device. Manual is the order of the rows' position: the order of creation until a move
enum class SortMode {
    Manual,
    Name,
    Date,
}

// The order shown, which a move freezes into the positions. Nom goes from A to Z without minding
// case or accents, Date shows the newest created first. Twins stay in their order of creation
@JvmName("containersInExplorerOrder")
fun List<ContainerEntity>.inExplorerOrder(sortMode: SortMode): List<ContainerEntity> {
    return sortedWith(explorerOrder(sortMode, { it.id }, { it.position }, { it.name }, { it.creationInstant }))
}

@JvmName("foldersInExplorerOrder")
fun List<FolderEntity>.inExplorerOrder(sortMode: SortMode): List<FolderEntity> {
    return sortedWith(explorerOrder(sortMode, { it.id }, { it.position }, { it.name }, { it.creationInstant }))
}

@JvmName("notesInExplorerOrder")
fun List<NoteEntity>.inExplorerOrder(sortMode: SortMode): List<NoteEntity> {
    return sortedWith(explorerOrder(sortMode, { it.id }, { it.position }, { it.title }, { it.creationInstant }))
}

private fun <T> explorerOrder(
    sortMode: SortMode,
    id: (T) -> Long,
    position: (T) -> Int,
    name: (T) -> String,
    creation: (T) -> Instant,
): Comparator<T> = when (sortMode) {
    SortMode.Manual -> compareBy<T> { position(it) }.thenBy { id(it) }
    SortMode.Name -> compareBy<T> { nameSortKey(name(it)) }.thenBy { id(it) }
    SortMode.Date -> compareByDescending<T> { creation(it) }.thenByDescending { id(it) }
}

// No Unicode normalizer exists on every platform, so the accented letters are spelled out: those
// of French and its neighbours, each sorted with the letter it carries an accent on
private val baseLetters: Map<Char, String> = buildMap {
    fun letters(accented: String, base: String) = accented.forEach { put(it, base) }
    letters("àáâãäåāăą", "a")
    letters("çćĉċč", "c")
    letters("ďđ", "d")
    letters("èéêëēĕėęě", "e")
    letters("ĝğġģ", "g")
    letters("ĥħ", "h")
    letters("ìíîïĩīĭįı", "i")
    letters("ĵ", "j")
    letters("ķ", "k")
    letters("ĺļľŀł", "l")
    letters("ñńņň", "n")
    letters("òóôõöøōŏő", "o")
    letters("ŕŗř", "r")
    letters("śŝşš", "s")
    letters("ţťŧ", "t")
    letters("ùúûüũūŭůűų", "u")
    letters("ŵ", "w")
    letters("ýÿŷ", "y")
    letters("źżž", "z")
    letters("æ", "ae")
    letters("œ", "oe")
    letters("ß", "ss")
}

internal fun nameSortKey(name: String): String {
    return buildString { name.lowercase().forEach { append(baseLetters[it] ?: it) } }
}
