package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.standaloneLibraryFiles
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.toDriveFile
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.dao.SealedDao
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.common.uuidsIn
import com.melanoxy.noteelus.core.notee.noteeBoardAttachmentsWithLegendsOf
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.common.FileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// The gallery of « Utiliser d'anciens fichiers » (docs/design/files-gallery.md): the files this
// device's notes already name, on the side of the border of the note it is opened for, to be put
// into that note with no copy, the new line naming the file that is there, as a file added again
// with the same bytes does (docs/design/note-files.md).
// - The picker (filesFor) lists only healthy local files referenced by live notes on the open
//   note's side of the border.
// - The library (library, « Fichiers ») lists plain files and open encrypted containers' files
//   together — including online-only Drive files, corrupted/missing files, 0-note remnants, and
//   Drive duplicate copies — while strictly hiding locked encrypted containers and border-kept files.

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
        FileType.PDF, FileType.COMIC, FileType.RAW -> GalleryKind.Other
    }
}

// A note that names a file, for the library: what « Fichiers » lists under a file chosen, and where
// a click on it goes
data class GalleryNote(val id: Long, val title: String)

// One file of the gallery
data class GalleryFile(
    // What a new line names: <uuid>.<ext> as a line names it already
    val storedName: String,
    // Where the pane finds it: the plain file, a sealed file's shown path, or empty when remote-only/missing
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
    // When it came to this device: its row's instant, else its file's time on the disk (or Drive)
    val addedAtMillis: Long,
    val isSealed: Boolean,
    // For the library alone: the live notes that name it, in the order they were read, and the
    // encrypted container a sealed file is of
    val notes: List<GalleryNote> = emptyList(),
    val containerUuid: String? = null,
    // Total embed occurrences across live notes (>= noteCount when referenced multiple times in one note)
    val referenceCount: Int = noteCount,
    // Distinct notes in Trash (Corbeille) that reference this file
    val trashNoteCount: Int = 0,
    // Whether this file is referenced in an unresolved Drive sync conflict
    val inConflict: Boolean = false,
    // Whether a local copy exists on this device right now
    val isLocal: Boolean = true,
    // Non-trashed copies on Google Drive for this file (sealed copies if sealed, plain copies if plain)
    val driveCopyCount: Int = 0,
    // Residual unencrypted Drive copies in Attachments/ beside a sealed file (not used by any plain note)
    val residualPlainDriveCopyCount: Int = 0,
    // Drive file IDs (newest first) for cleanup
    val driveFileIds: List<String> = emptyList(),
    // Residual unencrypted Drive file IDs beside a sealed file
    val residualPlainDriveFileIds: List<String> = emptyList(),
    // True when the local sealed file fails integrity/key check, is marked damaged, or local file is 0-byte broken
    val isCorrupted: Boolean = false,
    // True when referenced by >= 1 live note, but absent both locally and on Drive
    val isMissing: Boolean = false,
    // Drive account key owning the remote copies (empty string for primary Drive account)
    val driveAccountKey: String = "",
    // True when imported directly into Files without requiring attachment to a note
    val isStandalone: Boolean = false,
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

    val isOnlineOnly: Boolean get() = !isLocal && driveCopyCount > 0
    val isUnused: Boolean get() = noteCount == 0 && !isStandalone
    val isOrphan: Boolean get() = noteCount == 0 && trashNoteCount == 0 && !inConflict && !isStandalone
    val isBroken: Boolean get() = isCorrupted || isMissing
    val totalDriveCopies: Int get() = driveCopyCount + residualPlainDriveCopyCount
    val hasDriveDuplicates: Boolean get() = driveCopyCount > 1 || residualPlainDriveCopyCount > 0
    val hasAlertBadge: Boolean get() = isBroken || isUnused || hasDriveDuplicates
    val canDeleteRemnant: Boolean get() = isOrphan && (isLocal || driveFileIds.isNotEmpty() || residualPlainDriveFileIds.isNotEmpty())
    val canDeleteStandalone: Boolean get() = isStandalone && noteCount == 0 && trashNoteCount == 0 && !inConflict && (isLocal || driveFileIds.isNotEmpty() || residualPlainDriveFileIds.isNotEmpty())
    val canCleanDriveDuplicates: Boolean get() = hasDriveDuplicates
    val canInsertIntoNote: Boolean get() = isLocal && !isCorrupted && !isMissing && !extension.equals("noteeboard", ignoreCase = true)
}

// What the gallery lists for a note: the plain side, or one open encrypted container
sealed interface GallerySide {
    val files: List<GalleryFile>

    data class Plain(override val files: List<GalleryFile>) : GallerySide

    data class Sealed(val container: ContainerEntity, override val files: List<GalleryFile>) : GallerySide

    // The library (« Fichiers »): the plain side and every encrypted container open now, together,
    // each file with the notes that name it and full diagnostic metadata (references, corrupted,
    // remnants, Drive copies). What goes into the open note is still only what is on its side of the border (take)
    data class Library(override val files: List<GalleryFile>) : GallerySide
}

class NoteFilesGallery internal constructor(
    private val storage: FileStorageManager,
    private val dao: SealedDao,
    private val driveDao: DriveDao? = null,
    private val documentFiles: DocumentFileRepository? = null,
    private val vault: ContainerVault? = null,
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
        if (container == null) GallerySide.Plain(plainFiles(noteId, openText, withNotes = false, includeDiagnostics = false))
        else sealedFiles(container, noteId, openText, withNotes = false, includeDiagnostics = false)?.let { GallerySide.Sealed(container, it) }
    }

    // What « Fichiers » lists: every plain file (local, Drive, corrupted/missing, or 0-note remnant)
    // and, for each encrypted container open now, every sealed file (local, Drive, corrupted/missing,
    // or 0-note remnant); strictly nothing of a locked container, any border-kept plain file, nor
    // attachments referenced solely by trashed notes (unless they are standalone library files).
    suspend fun library(noteId: Long?, place: NotePlace?, openText: String): GallerySide.Library = withContext(Dispatchers.Default) {
        val own = containerOf(noteId, place)
        val text = openText.takeIf { noteId != null }
        val remoteSnapshot = loadRemoteSnapshot()
        val plain = plainFiles(
            noteId = noteId.takeIf { own == null },
            openText = text.takeIf { own == null },
            withNotes = true,
            includeDiagnostics = true,
            remoteSnapshot = remoteSnapshot,
        )
        val sealed = vault?.let { vault ->
            vault.encryptedContainers().filter { vault.isOpen(it.uuid) }.flatMap { container ->
                val isOwn = container.uuid == own?.uuid
                sealedFiles(
                    container = container,
                    noteId = noteId.takeIf { isOwn },
                    openText = text.takeIf { isOwn },
                    withNotes = true,
                    includeDiagnostics = true,
                    remoteSnapshot = remoteSnapshot,
                ).orEmpty()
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
                chosen.filter { it.storedName in kept && it.canInsertIntoNote }
            }
            is GallerySide.Sealed -> {
                val vault = vault ?: return null
                if (container?.uuid != side.container.uuid || !vault.isOpen(container.uuid)) return null
                val here = vault.sealedFilesHere(container.uuid)
                chosen.filter { uuidPartOf(it.storedName) in here && it.canInsertIntoNote }
            }
            // From the library: only what is on the note's side of the border, the plain files for
            // a plain note, its container's own for a note of an open encrypted container
            is GallerySide.Library -> if (container == null) {
                val plain = chosen.filter { !it.isSealed && it.canInsertIntoNote }
                val kept = takePlain(plain.map { it.storedName })
                plain.filter { it.storedName in kept }
            } else {
                val vault = vault ?: return null
                if (!vault.isOpen(container.uuid)) return null
                val here = vault.sealedFilesHere(container.uuid)
                chosen.filter { it.containerUuid == container.uuid && uuidPartOf(it.storedName) in here && it.canInsertIntoNote }
            }
        }
    }

    private data class RemoteEntry(
        val accountKey: String,
        val file: DriveFile,
        val storedName: String,
    )

    private data class RemoteSnapshot(
        val plain: List<RemoteEntry>,
        val sealed: List<RemoteEntry>,
        val sealedUuidsOnDrive: Set<String>,
        val containerFolderIds: Map<String, Set<String>>,
        val containerAccountKeys: Map<String, String>,
        val conflictUuids: Set<String>,
        val hasLockedWaiting: Boolean,
    )

    private suspend fun loadRemoteSnapshot(): RemoteSnapshot {
        val entities = driveDao?.allLiveRemoteFilesByKinds(listOf(DRIVE_KIND_ATTACHMENT, DRIVE_KIND_SEALED_FILE)).orEmpty()
        val plain = mutableListOf<RemoteEntry>()
        val sealed = mutableListOf<RemoteEntry>()
        val sealedUuids = mutableSetOf<String>()
        for (entity: DriveRemoteFileEntity in entities) {
            if (entity.trashed) continue
            val df = entity.toDriveFile()
            val stored = df.appProperties[DRIVE_STORED_NAME]?.takeIf { it.isNotBlank() } ?: df.name
            when (entity.kind) {
                DRIVE_KIND_ATTACHMENT -> if (isAStoredName(stored.lowercase())) {
                    plain += RemoteEntry(entity.accountKey, df, stored)
                }
                DRIVE_KIND_SEALED_FILE -> {
                    val uuid = uuidPartOf(stored) ?: stored.lowercase().takeIf { uuidPartOf("$it.bin") != null }
                    if (uuid != null) {
                        sealed += RemoteEntry(entity.accountKey, df, uuid)
                        sealedUuids += uuid
                    }
                }
            }
        }
        val syncRows = dao.allSealedSyncRowsOfKind(SEALED_CONTAINER)
        val folderIds = mutableMapOf<String, MutableSet<String>>()
        val accountKeys = mutableMapOf<String, String>()
        for (row in syncRows) {
            val fid = row.fileId ?: continue
            folderIds.getOrPut(row.uuid) { mutableSetOf() } += fid
            if (row.uuid !in accountKeys) accountKeys[row.uuid] = row.accountKey
        }
        val conflictUuids = mutableSetOf<String>()
        dao.conflictTexts().forEach { uuidsIn(it, conflictUuids) }
        val hasLockedWaiting = vault?.hasLockedWaitingContainers() == true
        return RemoteSnapshot(
            plain = plain,
            sealed = sealed,
            sealedUuidsOnDrive = sealedUuids,
            containerFolderIds = folderIds,
            containerAccountKeys = accountKeys,
            conflictUuids = conflictUuids,
            hasLockedWaiting = hasLockedWaiting,
        )
    }

    // ---- THE PLAIN SIDE ----

    private suspend fun plainFiles(
        noteId: Long?,
        openText: String?,
        withNotes: Boolean = false,
        includeDiagnostics: Boolean = false,
        remoteSnapshot: RemoteSnapshot? = null,
    ): List<GalleryFile> {
        val sizes = storage.storedFileSizes().filterKeys(::isAStoredName)
        if (!includeDiagnostics && sizes.isEmpty()) return emptyList()
        // A line may name a file in another case than the disk's (the Mac's and Windows' disks ignore it)
        val byLowerName = sizes.keys.associateBy { it.lowercase() }
        val live = dao.livePlainNotes()
        val others = live.filter { it.id != noteId }
        val texts = others.map { it.content } + listOfNotNull(openText)
        // Who each text is, for the library: the open note last, as its text is
        val named = if (!withNotes) emptyList() else others.map { GalleryNote(it.id, it.title) } +
            listOfNotNull(openText).map { live.firstOrNull { it.id == noteId }?.let { note -> GalleryNote(note.id, note.title) } }

        val remoteByLower = if (includeDiagnostics && remoteSnapshot != null) {
            remoteSnapshot.plain
                .groupBy { it.storedName.lowercase() }
                .mapValues { (_, list) -> list.sortedWith(REMOTE_NEWEST_FIRST) }
        } else {
            emptyMap()
        }

        val liveUses = usesIn(texts, includeBoardFiles = includeDiagnostics) { dest ->
            val lower = dest.lowercase()
            if (!includeDiagnostics) {
                byLowerName[lower]
            } else if (isAStoredName(lower)) {
                byLowerName[lower] ?: remoteByLower[lower]?.firstOrNull()?.storedName ?: lower
            } else {
                null
            }
        }

        val standaloneLower = storage.standaloneLibraryFiles().mapTo(mutableSetOf()) { it.lowercase() }
        if (!includeDiagnostics) {
            val standaloneOnly = standaloneLower.mapNotNull { lower ->
                byLowerName[lower]?.takeIf { it !in liveUses }
            }
            if (liveUses.isEmpty() && standaloneOnly.isEmpty()) return emptyList()
            val rows = documentFiles?.getAllDocumentFilesFlow()?.first().orEmpty()
                .associateBy { it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase() }
            val allPickerNames = liveUses.keys + standaloneOnly
            val times = if (allPickerNames.any { it.lowercase() !in rows }) storage.storedFileTimes() else emptyMap()
            val folder = storage.getStoragePath()
            val usedItems = liveUses.map { (stored, use) ->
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
                    referenceCount = use.occurrences,
                    isStandalone = stored.lowercase() in standaloneLower,
                )
            }
            val standaloneItems = standaloneOnly.map { stored ->
                val row = rows[stored.lowercase()]
                GalleryFile(
                    storedName = stored,
                    path = "$folder/$stored",
                    kind = galleryKindOf(stored),
                    name = row?.fileName?.takeIf { it.isNotBlank() },
                    description = row?.fileDescription?.takeIf { it.isNotBlank() },
                    legends = emptyList(),
                    size = sizes[stored],
                    noteCount = 0,
                    addedAtMillis = row?.uploadedInstant?.toEpochMilliseconds() ?: times[stored] ?: 0L,
                    isSealed = false,
                    notes = emptyList(),
                    referenceCount = 0,
                    isStandalone = true,
                )
            }
            return (usedItems + standaloneItems).sortedWith(NEWEST_FIRST)
        }

        // ---- LIBRARY DIAGNOSTIC MODE (plain side: used, online-only, corrupted, missing, remnants, Drive duplicates) ----
        val trashed = dao.trashedPlainNotes()
        val trashedTexts = trashed.map { it.content }
        val trashUses = usesIn(trashedTexts, includeBoardFiles = true) { dest ->
            val lower = dest.lowercase()
            if (isAStoredName(lower)) {
                byLowerName[lower] ?: remoteByLower[lower]?.firstOrNull()?.storedName ?: lower
            } else {
                null
            }
        }
        val liveByLower = liveUses.entries.associateBy({ it.key.lowercase() }, { it.value }).toMutableMap()
        val trashByLower = trashUses.entries.associateBy({ it.key.lowercase() }, { it.value }).toMutableMap()

        // Consistency fallback: any local or remote stored file mentioned anywhere in a live or trashed
        // note's text (even in custom blocks or raw references) is counted so it can never be falsely
        // flagged as a 0-note remnant while the delete guard protects it.
        val candidateLowers = (sizes.keys.map { it.lowercase() } + remoteByLower.keys).toSet()
        for (lower in candidateLowers) {
            if (lower in liveByLower) continue
            val fallbackLive = Use()
            texts.forEachIndexed { idx, txt ->
                if (txt.contains(lower, ignoreCase = true)) {
                    fallbackLive.notes += idx
                    fallbackLive.occurrences += 1
                }
            }
            if (fallbackLive.notes.isNotEmpty()) {
                liveByLower[lower] = fallbackLive
            } else if (lower !in trashByLower) {
                val fallbackTrash = Use()
                trashedTexts.forEachIndexed { idx, txt ->
                    if (txt.contains(lower, ignoreCase = true)) {
                        fallbackTrash.notes += idx
                        fallbackTrash.occurrences += 1
                    }
                }
                if (fallbackTrash.notes.isNotEmpty()) {
                    trashByLower[lower] = fallbackTrash
                }
            }
        }

        val referencedLowers = liveByLower.keys + trashByLower.keys
        val unreferencedLocal = sizes.keys.filter { it.lowercase() !in referencedLowers }
        val borderKeptLocal = vault?.plainFilesTheBorderKeeps(unreferencedLocal).orEmpty()
            .mapTo(mutableSetOf()) { it.lowercase() }
        val sealedDriveUuids = remoteSnapshot?.sealedUuidsOnDrive.orEmpty()
        val hasLockedWaiting = remoteSnapshot?.hasLockedWaiting == true
        val conflictUuids = remoteSnapshot?.conflictUuids.orEmpty()

        val unreferencedRemote = remoteByLower.keys.filter { it !in referencedLowers }
        val borderKeptRemote = if (unreferencedRemote.isEmpty()) {
            emptySet()
        } else {
            vault?.plainFilesTheBorderKeeps(unreferencedRemote.map { remoteByLower.getValue(it).first().storedName })
                .orEmpty()
                .mapTo(mutableSetOf()) { it.lowercase() }
        }

        val allLowers = linkedSetOf<String>()
        allLowers += liveByLower.keys
        for (name in sizes.keys) {
            val lower = name.lowercase()
            if (lower in referencedLowers) {
                if (lower in liveByLower || lower in standaloneLower) {
                    allLowers += lower
                }
            } else {
                val uuid = uuidPartOf(lower)
                if (lower !in borderKeptLocal && (uuid == null || uuid !in sealedDriveUuids)) {
                    allLowers += lower
                }
            }
        }
        for (lower in remoteByLower.keys) {
            if (lower in referencedLowers) {
                if (lower in liveByLower || lower in standaloneLower) {
                    allLowers += lower
                }
            } else {
                val uuid = uuidPartOf(lower)
                if (!hasLockedWaiting && lower !in borderKeptRemote && (uuid == null || uuid !in sealedDriveUuids)) {
                    allLowers += lower
                }
            }
        }
        if (allLowers.isEmpty()) return emptyList()

        val rows = documentFiles?.getAllDocumentFilesFlow()?.first().orEmpty()
            .associateBy { it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase() }
        val times = storage.storedFileTimes()
        val folder = storage.getStoragePath()

        return allLowers.map { lower ->
            val localName = byLowerName[lower]
            val remoteCopies = remoteByLower[lower].orEmpty()
            val stored = localName
                ?: remoteCopies.firstOrNull()?.storedName
                ?: liveUses.keys.firstOrNull { it.equals(lower, ignoreCase = true) }
                ?: lower
            val liveUse = liveByLower[lower]
            val trashUse = trashByLower[lower]
            val row = rows[lower]
            val isLocal = localName != null
            val localSize = localName?.let { sizes[it] }
            val remoteSize = remoteCopies.firstOrNull()?.file?.size
            val uuid = uuidPartOf(stored)
            val isCorrupted = isLocal && (localSize == null || localSize == 0L)
            val isMissing = !isLocal && remoteCopies.isEmpty() && liveUse != null
            val addedMillis = row?.uploadedInstant?.toEpochMilliseconds()
                ?: localName?.let { times[it] }
                ?: remoteCopies.firstOrNull()?.file?.modifiedTime?.toEpochMilliseconds()
                ?: 0L
            val allLegends = buildList {
                liveUse?.legends?.let(::addAll)
                trashUse?.legends?.forEach { if (it !in this) add(it) }
                if (isEmpty() && stored.endsWith(".noteeboard", ignoreCase = true)) {
                    liveUse?.notes?.mapNotNull { named.getOrNull(it)?.title?.takeIf { t -> t.isNotBlank() } }
                        ?.forEach { if (it !in this) add(it) }
                    if (isEmpty()) {
                        trashUse?.notes?.mapNotNull { trashed.getOrNull(it)?.title?.takeIf { t -> t.isNotBlank() } }
                            ?.forEach { if (it !in this) add(it) }
                    }
                }
            }
            GalleryFile(
                storedName = stored,
                path = if (isLocal) "$folder/$localName" else "",
                kind = galleryKindOf(stored),
                name = row?.fileName?.takeIf { it.isNotBlank() },
                description = row?.fileDescription?.takeIf { it.isNotBlank() },
                legends = allLegends,
                size = localSize ?: remoteSize ?: row?.fileSize?.takeIf { it > 0L },
                noteCount = liveUse?.notes?.size ?: 0,
                addedAtMillis = addedMillis,
                isSealed = false,
                notes = liveUse?.notes?.mapNotNull { named.getOrNull(it) }.orEmpty(),
                referenceCount = liveUse?.occurrences ?: 0,
                trashNoteCount = trashUse?.notes?.size ?: 0,
                inConflict = uuid != null && uuid in conflictUuids,
                isLocal = isLocal,
                driveCopyCount = remoteCopies.size,
                driveFileIds = remoteCopies.map { it.file.id },
                isCorrupted = isCorrupted,
                isMissing = isMissing,
                driveAccountKey = remoteCopies.firstOrNull()?.accountKey.orEmpty(),
                isStandalone = lower in standaloneLower,
            )
        }.sortedWith(NEWEST_FIRST)
    }

    // ---- AN ENCRYPTED CONTAINER ----

    // One sealed file per uuid: two lines may name it under two extensions (.jpg, .jpeg), the first
    // seen is the one the new line takes
    private suspend fun sealedFiles(
        container: ContainerEntity,
        noteId: Long?,
        openText: String?,
        withNotes: Boolean = false,
        includeDiagnostics: Boolean = false,
        remoteSnapshot: RemoteSnapshot? = null,
    ): List<GalleryFile>? {
        val vault = vault ?: return null
        val notes = vault.liveNotesOf(container) ?: return null
        val here = vault.sealedFilesHere(container.uuid)
        if (!includeDiagnostics && here.isEmpty()) return emptyList()
        val others = notes.filter { it.first != noteId }
        val texts = others.map { it.third } + listOfNotNull(openText)
        val named = if (!withNotes) emptyList() else others.map { GalleryNote(it.first, it.second) } +
            listOfNotNull(openText).map { notes.firstOrNull { it.first == noteId }?.let { note -> GalleryNote(note.first, note.second) } }

        val liveNames = mutableMapOf<String, String>()
        val liveUses = usesIn(texts, includeBoardFiles = includeDiagnostics) { dest ->
            val lower = dest.lowercase()
            if (!includeDiagnostics) {
                uuidPartOf(dest)?.takeIf { it in here && isAStoredName(lower) }?.also { uuid ->
                    liveNames.getOrPut(uuid) { uuid + dest.substring(uuid.length) }
                }
            } else {
                uuidPartOf(dest)?.takeIf { isAStoredName(lower) }?.also { uuid ->
                    liveNames.getOrPut(uuid) { uuid + dest.substring(uuid.length) }
                }
            }
        }.toMutableMap()

        if (!includeDiagnostics) {
            val files = liveUses.mapNotNull { (uuid, use) ->
                val stored = liveNames.getValue(uuid)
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
                    referenceCount = use.occurrences,
                )
            }.sortedWith(NEWEST_FIRST)
            return files.takeIf { vault.isOpen(container.uuid) }
        }

        // ---- LIBRARY DIAGNOSTIC MODE (open encrypted container) ----
        val trashedNotes = vault.trashedNotesOf(container) ?: return null
        val trashedTexts = trashedNotes.map { it.third }
        val trashNames = mutableMapOf<String, String>()
        val trashUses = usesIn(trashedTexts, includeBoardFiles = true) { dest ->
            val lower = dest.lowercase()
            uuidPartOf(dest)?.takeIf { isAStoredName(lower) }?.also { uuid ->
                trashNames.getOrPut(uuid) { uuid + dest.substring(uuid.length) }
            }
        }.toMutableMap()

        val containerFolderIds = remoteSnapshot?.containerFolderIds?.get(container.uuid).orEmpty()
        val remoteByUuid = if (remoteSnapshot != null && containerFolderIds.isNotEmpty()) {
            remoteSnapshot.sealed
                .filter { entry -> entry.file.parents.any { it in containerFolderIds } }
                .groupBy { it.storedName }
                .mapValues { (_, list) -> list.sortedWith(REMOTE_NEWEST_FIRST) }
        } else {
            emptyMap()
        }
        val plainRemoteByUuid = remoteSnapshot?.plain
            ?.mapNotNull { entry -> uuidPartOf(entry.storedName)?.let { it to entry } }
            ?.groupBy({ it.first }, { it.second })
            .orEmpty()
        val docRowsByUuid = documentFiles?.getAllDocumentFilesFlow()?.first().orEmpty()
            .mapNotNull { row ->
                val stored = row.filePath.substringAfterLast('/').substringAfterLast('\\')
                uuidPartOf(stored)?.let { it to stored }
            }.toMap()
        val damagedReported = vault.damagedFiles.value[container.uuid].orEmpty()
            .mapTo(mutableSetOf()) { uuidPartOf(it) ?: it }
        val conflictUuids = remoteSnapshot?.conflictUuids.orEmpty()
        val defaultAccountKey = remoteSnapshot?.containerAccountKeys?.get(container.uuid).orEmpty()

        val allUuids = linkedSetOf<String>()
        allUuids += liveUses.keys
        allUuids += here.keys
        allUuids += remoteByUuid.keys

        // Consistency fallback: any sealed file UUID mentioned in an open container's live/trashed
        // note text is counted so it can never appear as a false 0-note remnant.
        for (uuid in allUuids) {
            if (uuid in liveUses) continue
            val fallbackLive = Use()
            texts.forEachIndexed { idx, txt ->
                if (txt.contains(uuid, ignoreCase = true)) {
                    fallbackLive.notes += idx
                    fallbackLive.occurrences += 1
                }
            }
            if (fallbackLive.notes.isNotEmpty()) {
                liveUses[uuid] = fallbackLive
            } else if (uuid !in trashUses) {
                val fallbackTrash = Use()
                trashedTexts.forEachIndexed { idx, txt ->
                    if (txt.contains(uuid, ignoreCase = true)) {
                        fallbackTrash.notes += idx
                        fallbackTrash.occurrences += 1
                    }
                }
                if (fallbackTrash.notes.isNotEmpty()) {
                    trashUses[uuid] = fallbackTrash
                }
            }
        }

        // Attachments referenced only by trashed notes stay hidden with their trashed notes
        allUuids.removeAll { uuid -> uuid !in liveUses && uuid in trashUses }

        val files = allUuids.map { uuid ->
            val liveUse = liveUses[uuid]
            val trashUse = trashUses[uuid]
            val localEntry = here[uuid]
            val isLocal = localEntry != null
            val remoteCopies = remoteByUuid[uuid].orEmpty()
            val residualPlain = plainRemoteByUuid[uuid].orEmpty().filter { entry ->
                !dao.aPlainNoteNames(entry.storedName)
            }
            val stored = liveNames[uuid]
                ?: trashNames[uuid]
                ?: residualPlain.firstOrNull()?.storedName
                ?: docRowsByUuid[uuid]
                ?: "$uuid.nfile"
            val shownPath = if (isLocal) vault.shownPathOf(container.uuid, stored).orEmpty() else ""
            val isCorrupted = if (uuid in damagedReported) {
                true
            } else if (isLocal) {
                !vault.isSealedFileHealthy(container.uuid, uuid)
            } else {
                false
            }
            val isMissing = !isLocal && remoteCopies.isEmpty() && liveUse != null
            val plainSize = localEntry?.first?.let(::plainSizeOfSealed)
                ?: remoteCopies.firstOrNull()?.file?.size?.let(::plainSizeOfSealed)
                ?: residualPlain.firstOrNull()?.file?.size
            val addedMillis = localEntry?.second
                ?: remoteCopies.firstOrNull()?.file?.modifiedTime?.toEpochMilliseconds()
                ?: 0L
            val allLegends = buildList {
                liveUse?.legends?.let(::addAll)
                trashUse?.legends?.forEach { if (it !in this) add(it) }
                if (isEmpty() && stored.endsWith(".noteeboard", ignoreCase = true)) {
                    liveUse?.notes?.mapNotNull { named.getOrNull(it)?.title?.takeIf { t -> t.isNotBlank() } }
                        ?.forEach { if (it !in this) add(it) }
                    if (isEmpty()) {
                        trashUse?.notes?.mapNotNull { trashedNotes.getOrNull(it)?.second?.takeIf { t -> t.isNotBlank() } }
                            ?.forEach { if (it !in this) add(it) }
                    }
                }
            }
            GalleryFile(
                storedName = stored,
                path = shownPath,
                kind = galleryKindOf(stored),
                name = null,
                description = null,
                legends = allLegends,
                size = plainSize,
                noteCount = liveUse?.notes?.size ?: 0,
                addedAtMillis = addedMillis,
                isSealed = true,
                notes = liveUse?.notes?.mapNotNull { named.getOrNull(it) }.orEmpty(),
                containerUuid = container.uuid,
                referenceCount = liveUse?.occurrences ?: 0,
                trashNoteCount = trashUse?.notes?.size ?: 0,
                inConflict = uuid in conflictUuids,
                isLocal = isLocal,
                driveCopyCount = remoteCopies.size,
                residualPlainDriveCopyCount = residualPlain.size,
                driveFileIds = remoteCopies.map { it.file.id },
                residualPlainDriveFileIds = residualPlain.map { it.file.id },
                isCorrupted = isCorrupted,
                isMissing = isMissing,
                driveAccountKey = remoteCopies.firstOrNull()?.accountKey
                    ?: residualPlain.firstOrNull()?.accountKey
                    ?: defaultAccountKey,
            )
        }.sortedWith(NEWEST_FIRST)
        // A lock that came meanwhile: nothing of it is listed
        return files.takeIf { vault.isOpen(container.uuid) }
    }

    private companion object {
        val REMOTE_NEWEST_FIRST = compareByDescending<RemoteEntry> { it.file.createdTime }
            .thenByDescending { it.file.id }
    }
}

private val NEWEST_FIRST = compareByDescending<GalleryFile> { it.addedAtMillis }.thenBy { it.storedName }

// The notes that name each file, total embed occurrences, and the legends their lines give it.
// fileOf gives the file a line's target is, null for any other target. Only the lines the pane shows as files
private class Use {
    val notes = LinkedHashSet<Int>()
    var occurrences: Int = 0
    val legends = LinkedHashSet<String>()
}

private fun usesIn(
    texts: List<String>,
    includeBoardFiles: Boolean = false,
    fileOf: (String) -> String?,
): Map<String, Use> {
    val uses = LinkedHashMap<String, Use>()
    texts.forEachIndexed { index, text ->
        val hasEmbed = "![" in text
        val hasBoard = "```" in text && "board" in text.lowercase()
        if (!hasEmbed && !hasBoard) return@forEachIndexed
        if (hasEmbed) {
            for (line in text.lineSequence()) {
                if ("![" !in line) continue
                readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                    val file = fileOf(embed.dest) ?: return@forEach
                    val use = uses.getOrPut(file) { Use() }
                    use.notes += index
                    use.occurrences += 1
                    if (embed.alt.isNotBlank()) use.legends += embed.alt
                }
            }
            noteeMapEmbedsIn(text).forEach { embed ->
                val file = fileOf(embed.dest) ?: return@forEach
                val use = uses.getOrPut(file) { Use() }
                use.notes += index
                use.occurrences += 1
                if (embed.alt.isNotBlank()) use.legends += embed.alt
            }
            noteeTableEmbedsIn(text).forEach { embed ->
                val file = fileOf(embed.dest) ?: return@forEach
                val use = uses.getOrPut(file) { Use() }
                use.notes += index
                use.occurrences += 1
                if (embed.alt.isNotBlank()) use.legends += embed.alt
            }
        }
        if (hasBoard) {
            noteeBoardAttachmentsWithLegendsOf(text, includeBoardFiles = includeBoardFiles).forEach { (stored, legend) ->
                val file = fileOf(stored) ?: return@forEach
                val use = uses.getOrPut(file) { Use() }
                use.notes += index
                use.occurrences += 1
                if (legend.isNotBlank()) use.legends += legend
            }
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
