package com.melanoxy.noteelus.app.selftest

import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID
import kotlin.time.measureTime

// An encrypted container as the shrunk build stores it (docs/design/encrypted-containers.md, §3):
// a container with a folder, a note and a file, all holding a marker, encrypted with the app's own
// cipher and vault. Then nothing of the marker is left anywhere in the data folder, the database,
// its journal and the file included; locked, nothing opens; unlocked, the text comes back
internal suspend fun SelfTestApp.encryptedContainer(): String {
    val vault = koin.get<ContainerVault>()
    check(vault.isAvailable) { "no container cipher on this system" }
    val marker = "self-test-${UUID.randomUUID()}"
    val containerId = noteRepository.createContainer("Coffre du self-test")
    val folderId = noteRepository.createFolder(FolderEntity(name = "Dossier $marker", containerId = containerId))
    val stored = "${UUID.randomUUID()}.txt"
    File(dataFolder, stored).writeText("le fichier $marker\n".repeat(5_000))
    val text = "Le texte $marker\n![pièce]($stored)\n"
    val noteId = noteRepository.createNote(NotePlace.Folder(folderId), "Titre $marker", text, UUID.randomUUID().toString())
    check(dataFolderHolds(marker)) { "the marker is not in the data folder before the encryption" }

    val password = "mot de passe du self-test".toCharArray()
    val encryption: Encryption
    val encryptMillis = measureTime { encryption = vault.encrypt(containerId, password) }.inWholeMilliseconds
    check(encryption is Encryption.Encrypted) { "the container was not encrypted: $encryption" }
    encryption.recoveryKey.wipe()
    val uuid = checkNotNull(noteRepository.getContainerById(containerId).first()).uuid
    vault.filesDone(uuid)
    check(!dataFolderHolds(marker)) { "the marker is still in the data folder after the encryption" }
    check(noteRepository.getNoteById(noteId).first()?.content == text) { "the sealed note does not open while its container is open" }

    vault.lock(containerId)
    check(noteRepository.getNoteById(noteId).first() == null) { "a note of a locked container opens" }
    val answer: VaultAnswer
    val unlockMillis = measureTime { answer = vault.unlock(containerId, password) }.inWholeMilliseconds
    check(answer == VaultAnswer.Done) { "the container does not unlock: $answer" }
    check(noteRepository.getNoteById(noteId).first()?.content == text) { "the text does not come back at the unlock" }
    vault.lock(containerId)
    password.fill('\u0000')
    return "a container with a folder, a note and a file encrypted in $encryptMillis ms, no marker left in the data folder; unlocked in $unlockMillis ms"
}

// Whether any file of the data folder holds the marker in UTF-8
private fun SelfTestApp.dataFolderHolds(marker: String): Boolean {
    val needle = marker.encodeToByteArray()
    return dataFolder.walkTopDown().filter { it.isFile }.any { file ->
        val bytes = file.readBytes()
        (0..bytes.size - needle.size).any { i -> needle.indices.all { bytes[i + it] == needle[it] } }
    }
}
