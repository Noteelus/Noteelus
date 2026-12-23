package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.crypto.sealedFolderFile
import com.melanoxy.noteelus.core.crypto.sealedFolderOf
import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.crypto.sealedNoteOf
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.platform.ZipEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

// « Tout exporter » and the daily backup of an encrypted container (docs/design/encrypted-
// containers.md, §5, lot K4): the container as it is stored, sealed, open or locked, so that no open
// moment ever writes its text into the backup folder. Lot K6 imports it back. In the zip:
//
//   <name> (chiffré)/
//     <container uuid>.nkey     the key file, as stored (it only wraps the key)
//     <folder uuid>.nfolder     {"v":1,"head":"<Base64>"}
//     <note uuid>.nnote         {"v":1,"head":"<Base64>","body":"<Base64>"}
//     <file uuid>.nfile         the sealed file's bytes, as stored under sealed/
//     index.json                what Drive keeps in appProperties (§6): kinds and uuids, each note's
//                               folder; the name and the colour, readable on Drive too. No position,
//                               no favourite, no date: they stay on this device (§3, §4)
//     LISEZ-MOI.txt             what this folder is
//
// The .nnote and .nfolder bytes are the ones Drive's sealed files hold (data/drive/SealedItems.kt,
// lot K5: sealedNoteFile, sealedFolderFile), written and read by the same functions, so that lot K6
// reads one format

// A .nnote or a .nfolder read back: its head, and its body for a note. null when it does not read
// (for lot K6, and the tests that prove the format reads back)
fun sealedPiecesOf(bytes: ByteArray): Pair<ByteArray, ByteArray?>? {
    val text = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return null
    return sealedNoteOf(text)?.let { it.head to it.body } ?: sealedFolderOf(text)?.let { it to null }
}

@Serializable
internal class SealedIndex(
    val v: Int = 1,
    val kind: String = "sealed-container",
    val uuid: String,
    val name: String,
    val color: String,
    val folders: List<String>,
    val notes: List<SealedIndexNote>,
    val files: List<String>,
    val keychain: Boolean = false,
)

@Serializable
internal class SealedIndexNote(val uuid: String, val folder: String? = null)

private val indexJson = Json { encodeDefaults = true }

// Every encrypted container not in the Corbeille, as stored: its rows not in the Corbeille (as the
// plain export leaves the Corbeille out), every file sealed whole in its folder. A row Drive set aside
// in clear until the first unlock (waitsForSeal, lot K5) is never written. folderName gives the
// zip's folder of a container, readme the text of its LISEZ-MOI
internal suspend fun ContainerVault.sealedExportEntries(
    folderName: (String) -> String,
    readmeName: String,
    readme: (String) -> String,
    at: Instant,
    folderPath: (ContainerEntity) -> String = { c -> folderName(c.name) },
): List<ZipEntry> {
    val entries = mutableListOf<ZipEntry>()
    for (container in dao.encryptedContainers().filter { it.deletedAt == null }.sortedBy { it.id }) {
        val keyFile = dao.keyFile(container.uuid) ?: continue
        val dir = folderPath(container)
        val folders = dao.foldersOfContainer(container.id).filter { it.deletedAt == null && it.sealedHead != null }
        val liveFolders = folders.map { it.id }.toSet()
        val uuidOfFolder = folders.associate { it.id to it.uuid }
        val notes = dao.notesOfContainer(container.id).filter { note ->
            note.deletedAt == null && note.sealedHead != null && note.sealedBody != null && !note.waitsForSeal &&
                (note.folderId == null || note.folderId in liveFolders)
        }
        val fileUuids = files?.sealedUuidsOf(container.uuid).orEmpty().sorted()
        val posterUuids = files?.sealedPosterUuids(container.uuid).orEmpty().sorted()
        entries += ZipEntry("$dir/${container.uuid}.nkey", keyFile.encodeToByteArray(), at)
        folders.forEach { entries += ZipEntry("$dir/${it.uuid}.nfolder", sealedFolderFile(checkNotNull(it.sealedHead)).encodeToByteArray(), at) }
        notes.forEach { entries += ZipEntry("$dir/${it.uuid}.nnote", sealedNoteFile(checkNotNull(it.sealedHead), checkNotNull(it.sealedBody)).encodeToByteArray(), at) }
        val files = files
        if (files != null) {
            for (uuid in fileUuids) {
                val bytes = runCatching { files.readBytes(files.sealedFolder(container.uuid) / "$uuid.nfile") }.getOrNull() ?: continue
                entries += ZipEntry("$dir/$uuid.nfile", bytes, at)
            }
            for (posterUuid in posterUuids) {
                val bytes = runCatching { files.readBytes(files.sealedPosterOf(container.uuid, posterUuid)) }.getOrNull() ?: continue
                entries += ZipEntry("$dir/$posterUuid.nposter", bytes, at)
            }
        }
        val index = SealedIndex(
            uuid = container.uuid,
            name = container.name,
            color = container.color.name,
            folders = folders.map { it.uuid },
            notes = notes.map { SealedIndexNote(it.uuid, it.folderId?.let(uuidOfFolder::get)) },
            files = fileUuids,
            keychain = container.isKeychain,
        )
        entries += ZipEntry("$dir/index.json", indexJson.encodeToString(SealedIndex.serializer(), index).encodeToByteArray(), at)
        entries += ZipEntry("$dir/$readmeName", readme(container.name).encodeToByteArray(), at)
    }
    return entries
}
