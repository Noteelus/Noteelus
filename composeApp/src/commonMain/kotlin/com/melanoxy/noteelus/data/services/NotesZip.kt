package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import kotlin.time.Clock
import kotlin.time.Instant

private const val EXPORT_FILE_PREFIX = "Noteelus-"

// The files of a folder in a zip, as Télécharger dossier writes them: « <folderName>/<titre>.md »
// per note, its text as it is and its date. In the order of creation, so that the same twin
// always gets « (2) »
fun zipEntriesOfFolder(folderName: String, notes: List<NoteEntity>, untitled: String): List<ZipEntry> {
    val fileNames = UniqueFileNames(untitled, "md")
    return notes.sortedBy { it.id }.map { note ->
        ZipEntry(
            path = "$folderName/${fileNames.next(note.title)}.md",
            bytes = note.content.encodeToByteArray(),
            modifiedAt = note.updatedInstant,
        )
    }
}

// Tout exporter: each folder with its notes, under the name its own download gives it. Finder and
// Windows would write two folders of one name, or of one name but for the case, into one: the
// second gets « (2) », in the order of creation. A folder with no note is an empty folder
fun zipEntriesOfAllFolders(folders: List<Pair<FolderEntity, List<NoteEntity>>>, untitled: String): List<ZipEntry> {
    val folderNames = UniqueFileNames(untitled, "zip") // the extension of the download's name
    return folders.sortedBy { (folder, _) -> folder.id }.flatMap { (folder, notes) ->
        val folderName = folderNames.next(folder.name)
        zipEntriesOfFolder(folderName, notes, untitled)
            .ifEmpty { listOf(ZipEntry("$folderName/", ByteArray(0), folder.updatedInstant)) }
    }
}

// « Noteelus-2026-11-05 », the day of the export where the user is. Instant writes itself in UTC,
// so it is moved by the local offset first, as for the dates of the zip
fun exportFileBaseName(at: Instant = Clock.System.now()): String {
    return EXPORT_FILE_PREFIX + (at + localOffsetAt(at)).toString().substring(0, 10)
}
