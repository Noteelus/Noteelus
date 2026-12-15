package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.local.dao.SealedDao
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.isAStoredName
import com.melanoxy.noteelus.data.vault.uuidPartOf
import com.melanoxy.noteelus.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import com.melanoxy.noteelus.ui.screens.composition.FileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// The gallery of « Utiliser d'anciens fichiers » (docs/design/files-gallery.md): the files this
// device's notes already name, on the side of the border of the note it is opened for, to be put
// into that note with no copy, the new line naming the file that is there, as a file added again
// with the same bytes does (docs/design/note-files.md).
// - A plain note is offered the plain files that live notes of the plain side name (a note of a
//   plain container or of none; the Corbeille's alone do not count), and that are on this device.
// - A note of an encrypted container is offered that container's own sealed files that its live
//   notes name, and only while it is open: its texts are opened in memory for the listing and
//   forgotten with it. Never a file of the other side, never anything of a locked container.
// Nothing is read until the gallery opens, and nothing is written to list: one listing of the
// folder, one query of the notes, the documentFile rows (the name a file was added with, only on
// the device that added it), the lines' legends

// How the gallery shows a file: a picture, a gif (still) and a video as a thumbnail, a sound and any
// other file as a card. As the pane reads the extension (FileType), a gif apart
enum class GalleryKind { Picture, Gif, Video, Sound, Other }

fun galleryKindOf(storedName: String): GalleryKind {
    val extension = storedName.substringAfterLast('.', "")
    if (extension.equals("gif", ignoreCase = true)) return GalleryKind.Gif
    return when (FileType.fromExtension(extension)) {
        FileType.PICTURE -> GalleryKind.Picture
        FileType.VIDEO -> GalleryKind.Video
        FileType.AUDIO -> GalleryKind.Sound
        FileType.PDF, FileType.RAW -> GalleryKind.Other
    }
}

// A note that names a file, for the library: what « Fichiers » lists under a file chosen, and where
// a click on it goes
data class GalleryNote(val id: Long, val title: String)

// One file of the gallery
data class GalleryFile(
    // What a new line names: <uuid>.<ext> as a line names it already
    val storedName: String,
    // Where the pane finds it: the plain file, or a sealed file's shown path, which only Coil's sealed
    // fetcher opens, in memory
    val path: String,
    val kind: GalleryKind,
    // The name it was added with, from this device's row; null where it has none (a file that came
    // from Drive, any sealed file): the gallery names it by its kind, as the editor's fold does
    val name: String?,
    // The row's description, typed in « Joindre des fichiers » when it was added
    val description: String?,
    // The legends of the lines that name it, each once
    val legends: List<String>,
    // Its size in clear, in bytes
    val size: Long?,
    // How many live notes name it, the open one included
    val noteCount: Int,
    // When it came to this device: its row's instant, else its file's time on the disk
    val addedAtMillis: Long,
    val isSealed: Boolean,
    // For the library alone: the live notes that name it, in the order they were read, and the
    // encrypted container a sealed file is of
    val notes: List<GalleryNote> = emptyList(),
    val containerUuid: String? = null,
) {
    val extension: String get() = storedName.substringAfterLast('.', "")

    // The legend of a line written for it when the description field is empty: the name it was
    // added with, as the picker writes it, else the legend a line gives it already
    val label: String get() = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: legends.firstOrNull { it.isNotBlank() } ?: ""

    // Whether words were written for it: a legend that says more than its name, or a description.
    // The library's tag « Sans légende » is for the files that have none
    val hasWords: Boolean
        get() {
            val stem = name?.substringBeforeLast('.')
            return !description.isNullOrBlank() ||
                legends.any { it.isNotBlank() && !it.equals(stem, ignoreCase = true) && !it.equals(name, ignoreCase = true) }
        }

    // What the gallery calls it, when words were written for it: the legend a line of a note gives
    // it (one that says more than its name: the picker writes the name itself as the legend), else
    // the description typed when it was added, else that plain legend. null when it has only a name,
    // or its kind
    val caption: String?
        get() {
            val stem = name?.substringBeforeLast('.')
            val written = legends.filter { it.isNotBlank() }
            return written.firstOrNull { !it.equals(stem, ignoreCase = true) && !it.equals(name, ignoreCase = true) }
                ?: description?.takeIf { it.isNotBlank() }
                ?: written.firstOrNull()
        }
}

// What the gallery lists for a note: the plain side, or one open encrypted container
sealed interface GallerySide {
    val files: List<GalleryFile>

    data class Plain(override val files: List<GalleryFile>) : GallerySide

    data class Sealed(val container: ContainerEntity, override val files: List<GalleryFile>) : GallerySide

    // The library (« Fichiers »): the plain side and every encrypted container open now, together,
    // each file with the notes that name it. What goes into the open note is still only what is on
    // its side of the border (take)
    data class Library(override val files: List<GalleryFile>) : GallerySide
}

class NoteFilesGallery internal constructor(
    private val storage: FileStorageManager,
    private val dao: SealedDao,
    private val documentFiles: DocumentFileRepository?,
    private val vault: ContainerVault?,
    // The plain files a new line is about to name, those still here kept from the launch's clean-up
    private val takePlain: suspend (Collection<String>) -> Set<String>,
) {

    // The encrypted container of the note the gallery is for (a draft by its place), null for a
    // plain note
    suspend fun containerOf(noteId: Long?, place: NotePlace?): ContainerEntity? {
        val vault = vault ?: return null
        return if (noteId != null) vault.containerOfNote(noteId) else place?.let { vault.containerOf(it) }
    }

    // What the gallery offers that note, the most recently added first. openText is its text as the
    // editor holds it, whose last lines may not be saved yet. null while its container is locked:
    // nothing of it is listed, not even a count
    suspend fun filesFor(noteId: Long?, place: NotePlace?, openText: String): GallerySide? = withContext(Dispatchers.Default) {
        val container = containerOf(noteId, place)
        if (container == null) GallerySide.Plain(plainFiles(noteId, openText))
        else sealedFiles(container, noteId, openText)?.let { GallerySide.Sealed(container, it) }
    }

    // What « Fichiers » lists: every plain file a live plain note names and, for each encrypted
    // container open now, its sealed files its live notes name; nothing of a locked one. Each with
    // its notes. The note open in the editor counts with its text as the editor holds it; a draft
    // does not count. Never a file no note names: on the plain side such a file cannot be told from
    // one that waits to be sealed into a locked container, and the launch's clean-up takes it anyway
    suspend fun library(noteId: Long?, place: NotePlace?, openText: String): GallerySide.Library = withContext(Dispatchers.Default) {
        val own = containerOf(noteId, place)
        val text = openText.takeIf { noteId != null }
        val plain = plainFiles(noteId.takeIf { own == null }, text.takeIf { own == null }, withNotes = true)
        val sealed = vault?.let { vault ->
            vault.encryptedContainers().filter { vault.isOpen(it.uuid) }.flatMap { container ->
                val isOwn = container.uuid == own?.uuid
                sealedFiles(container, noteId.takeIf { isOwn }, text.takeIf { isOwn }, withNotes = true).orEmpty()
            }
        }.orEmpty()
        GallerySide.Library((plain + sealed).sortedWith(NEWEST_FIRST))
    }

    // At « Ajouter »: the files chosen that may be written now. The note must still be on the side
    // they were listed for (a note moved across the border meanwhile, or a container that locked,
    // gets nothing: null), and each file still here; a plain one is kept from the launch's clean-up
    // of this run from here on
    suspend fun take(side: GallerySide, noteId: Long?, place: NotePlace?, chosen: List<GalleryFile>): List<GalleryFile>? {
        val container = containerOf(noteId, place)
        return when (side) {
            is GallerySide.Plain -> {
                if (container != null) return null
                val kept = takePlain(chosen.map { it.storedName })
                chosen.filter { it.storedName in kept }
            }
            is GallerySide.Sealed -> {
                val vault = vault ?: return null
                if (container?.uuid != side.container.uuid || !vault.isOpen(container.uuid)) return null
                val here = vault.sealedFilesHere(container.uuid)
                chosen.filter { uuidPartOf(it.storedName) in here }
            }
            // From the library: only what is on the note's side of the border, the plain files for
            // a plain note, its container's own for a note of an open encrypted container
            is GallerySide.Library -> if (container == null) {
                val plain = chosen.filter { !it.isSealed }
                val kept = takePlain(plain.map { it.storedName })
                plain.filter { it.storedName in kept }
            } else {
                val vault = vault ?: return null
                if (!vault.isOpen(container.uuid)) return null
                val here = vault.sealedFilesHere(container.uuid)
                chosen.filter { it.containerUuid == container.uuid && uuidPartOf(it.storedName) in here }
            }
        }
    }

    // ---- THE PLAIN SIDE ----

    private suspend fun plainFiles(noteId: Long?, openText: String?, withNotes: Boolean = false): List<GalleryFile> {
        val sizes = storage.storedFileSizes().filterKeys(::isAStoredName)
        if (sizes.isEmpty()) return emptyList()
        // A line may name a file in another case than the disk's (the Mac's and Windows' disks ignore it)
        val byLowerName = sizes.keys.associateBy { it.lowercase() }
        val live = dao.livePlainNotes()
        val others = live.filter { it.id != noteId }
        val texts = others.map { it.content } + listOfNotNull(openText)
        // Who each text is, for the library: the open note last, as its text is
        val named = if (!withNotes) emptyList() else others.map { GalleryNote(it.id, it.title) } +
            listOfNotNull(openText).map { live.firstOrNull { it.id == noteId }?.let { note -> GalleryNote(note.id, note.title) } }
        val uses = usesIn(texts) { dest -> byLowerName[dest.lowercase()] }
        if (uses.isEmpty()) return emptyList()
        val rows = documentFiles?.getAllDocumentFilesFlow()?.first().orEmpty()
            .associateBy { it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase() }
        val times = if (uses.keys.any { it.lowercase() !in rows }) storage.storedFileTimes() else emptyMap()
        val folder = storage.getStoragePath()
        return uses.map { (stored, use) ->
            val row = rows[stored.lowercase()]
            GalleryFile(
                storedName = stored,
                path = "$folder/$stored",
                kind = galleryKindOf(stored),
                name = row?.fileName?.takeIf { it.isNotBlank() },
                description = row?.fileDescription?.takeIf { it.isNotBlank() },
                legends = use.legends.toList(),
                size = sizes[stored],
                noteCount = use.notes.size,
                addedAtMillis = row?.uploadedInstant?.toEpochMilliseconds() ?: times[stored] ?: 0L,
                isSealed = false,
                notes = use.notes.mapNotNull { named.getOrNull(it) },
            )
        }.sortedWith(NEWEST_FIRST)
    }

    // ---- AN ENCRYPTED CONTAINER ----

    // One sealed file per uuid: two lines may name it under two extensions (.jpg, .jpeg), the first
    // seen is the one the new line takes
    private suspend fun sealedFiles(container: ContainerEntity, noteId: Long?, openText: String?, withNotes: Boolean = false): List<GalleryFile>? {
        val vault = vault ?: return null
        val notes = vault.liveNotesOf(container) ?: return null
        val here = vault.sealedFilesHere(container.uuid)
        if (here.isEmpty()) return emptyList()
        val others = notes.filter { it.first != noteId }
        val texts = others.map { it.third } + listOfNotNull(openText)
        val named = if (!withNotes) emptyList() else others.map { GalleryNote(it.first, it.second) } +
            listOfNotNull(openText).map { notes.firstOrNull { it.first == noteId }?.let { note -> GalleryNote(note.first, note.second) } }
        val names = mutableMapOf<String, String>()
        val uses = usesIn(texts) { dest ->
            uuidPartOf(dest)?.takeIf { it in here && isAStoredName(dest.lowercase()) }?.also { uuid ->
                names.getOrPut(uuid) { uuid + dest.substring(uuid.length) }
            }
        }
        val files = uses.mapNotNull { (uuid, use) ->
            val stored = names.getValue(uuid)
            val path = vault.shownPathOf(container.uuid, stored) ?: return@mapNotNull null
            val (sealedSize, time) = here.getValue(uuid)
            GalleryFile(
                storedName = stored,
                path = path,
                kind = galleryKindOf(stored),
                name = null,
                description = null,
                legends = use.legends.toList(),
                size = plainSizeOfSealed(sealedSize),
                noteCount = use.notes.size,
                addedAtMillis = time,
                isSealed = true,
                notes = use.notes.mapNotNull { named.getOrNull(it) },
                containerUuid = container.uuid,
            )
        }.sortedWith(NEWEST_FIRST)
        // A lock that came meanwhile: nothing of it is listed
        return files.takeIf { vault.isOpen(container.uuid) }
    }
}

private val NEWEST_FIRST = compareByDescending<GalleryFile> { it.addedAtMillis }.thenBy { it.storedName }

// The notes that name each file and the legends their lines give it. fileOf gives the file a line's
// target is, null for any other target. Only the lines the pane shows as files: made of embeds alone
private class Use {
    val notes = LinkedHashSet<Int>()
    val legends = LinkedHashSet<String>()
}

private fun usesIn(texts: List<String>, fileOf: (String) -> String?): Map<String, Use> {
    val uses = LinkedHashMap<String, Use>()
    texts.forEachIndexed { index, text ->
        if ("![" !in text) return@forEachIndexed
        for (line in text.lineSequence()) {
            if ("![" !in line) continue
            readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                val file = fileOf(embed.dest) ?: return@forEach
                val use = uses.getOrPut(file) { Use() }
                use.notes += index
                if (embed.alt.isNotBlank()) use.legends += embed.alt
            }
        }
        noteeMapEmbedsIn(text).forEach { embed ->
            val file = fileOf(embed.dest) ?: return@forEach
            val use = uses.getOrPut(file) { Use() }
            use.notes += index
            if (embed.alt.isNotBlank()) use.legends += embed.alt
        }
    }
    return uses
}

// The size in clear of a sealed file of that size on the disk: sealedSizeOf turned around (a 28-byte
// header, then 16 bytes per 64 KiB chunk, an empty file one empty chunk)
internal fun plainSizeOfSealed(sealed: Long): Long? {
    if (sealed < 44) return null
    val chunks = maxOf(1L, (sealed - 28 + 65_551L) / 65_552L)
    return (sealed - 28 - 16 * chunks).takeIf { it >= 0 }
}
