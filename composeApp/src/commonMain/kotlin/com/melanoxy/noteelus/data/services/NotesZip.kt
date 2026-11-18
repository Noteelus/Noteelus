package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerBranch
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

private const val EXPORT_FILE_PREFIX = "Noteelus-"
const val SPACES_MANIFEST_FILE = ".noteelus-spaces.json"

@Serializable
data class SpaceContainerZipMeta(
    val folder: String,
    val name: String,
    val color: String,
)

@Serializable
data class SpaceZipEntryMeta(
    val folder: String,
    val uuid: String,
    val name: String,
    val accentColor: String? = null,
    val position: Int = 0,
    val containers: List<SpaceContainerZipMeta> = emptyList(),
)

@Serializable
data class SpacesZipManifest(
    val kind: String = "noteelus-spaces",
    val spaces: List<SpaceZipEntryMeta> = emptyList(),
)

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

// Tout exporter: each container and each folder of the root with what it holds, under the name
// its own download gives it. Finder and Windows would write two folders of one name, or of one
// name but for the case, into one: the second gets « (2) », in the order of creation, the
// containers before the folders. A folder or a container with nothing in it is an empty folder
fun zipEntriesOfTree(tree: NotesTree, untitled: String, prefix: String = ""): List<ZipEntry> {
    val names = UniqueFileNames(untitled, "zip") // the extension of the download's name
    return tree.containers.sortedBy { it.container.id }.flatMap { zipEntriesOfContainer(prefix + names.next(it.container.name), it, untitled) } +
        zipEntriesOfFolders(tree.folders, prefix, names, untitled)
}

// Télécharger of a container, and its part of Tout exporter: « <name>/ » holding a folder per
// folder of it and its own notes beside them
fun zipEntriesOfContainer(name: String, branch: ContainerBranch, untitled: String): List<ZipEntry> {
    val entries = zipEntriesOfFolders(branch.folders, "$name/", UniqueFileNames(untitled, "zip"), untitled) +
        zipEntriesOfFolder(name, branch.notes, untitled)
    return entries.ifEmpty { listOf(ZipEntry("$name/", ByteArray(0), branch.container.updatedInstant)) }
}

private fun zipEntriesOfFolders(folders: List<FolderBranch>, prefix: String, names: UniqueFileNames, untitled: String): List<ZipEntry> {
    return folders.sortedBy { it.folder.id }.flatMap { (folder, notes) ->
        val folderName = prefix + names.next(folder.name)
        zipEntriesOfFolder(folderName, notes, untitled)
            .ifEmpty { listOf(ZipEntry("$folderName/", ByteArray(0), folder.updatedInstant)) }
    }
}

// « Noteelus-2026-11-05 », the day of the export where the user is. Instant writes itself in UTC,
// so it is moved by the local offset first, as for the dates of the zip
fun exportFileBaseName(at: Instant = Clock.System.now()): String {
    return EXPORT_FILE_PREFIX + (at + localOffsetAt(at)).toString().substring(0, 10)
}
