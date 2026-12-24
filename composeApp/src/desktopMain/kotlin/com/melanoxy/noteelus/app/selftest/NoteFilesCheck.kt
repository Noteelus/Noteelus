package com.melanoxy.noteelus.app.selftest

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import java.io.File
import java.util.UUID

// The files of the notes as the shrunk build keeps them (docs/design/note-files.md): the same bytes
// added twice are one file, and the launch's clean-up takes the file no note names and nothing else.
// It then holds every file the earlier checks left with no note, which no later check reads
internal suspend fun SelfTestApp.noteFiles(): String {
    val files = koin.get<NoteFiles>()
    val containerId = noteRepository.createContainer("Fichiers du self-test")
    val bytes = ByteArray(70_000) { (it * 13).toByte() }
    val first = files.batch(null, null, "").store("photo.png", "png", bytes).storedName
    val noteId = noteRepository.createNote(NotePlace.Container(containerId), "Fichiers", "![photo]($first)\n", UUID.randomUUID().toString())
    val again = files.batch(noteId, null, "![photo]($first)\n").store("encore.png", "png", bytes).storedName
    check(again == first) { "the same bytes added twice made a second file" }
    val other = files.batch(noteId, null, "").store("photo.png", "png", bytes.copyOf().also { it[it.lastIndex]++ }).storedName
    check(other != first) { "two files that differ in their last byte were taken for one" }

    // A new run's clean-up: what this one stored is the next launch's to judge
    val stray = "${UUID.randomUUID()}.png"
    File(dataFolder, stray).writeBytes(bytes)
    val notANotesFile = File(dataFolder, "sauvegarde.bak").apply { writeText("x") }
    val gone = files.cleanUpAtLaunch()
    check(stray in gone && !File(dataFolder, stray).exists()) { "the file no note names is still there" }
    check(File(dataFolder, first).exists()) { "the file a note names is gone" }
    check(File(dataFolder, other).exists()) { "a file stored in this run is gone" }
    check(notANotesFile.exists() && File(dataFolder, "database").isDirectory) { "something that is not a note's file is gone" }
    notANotesFile.delete()
    return "${gone.size} gone, 2 kept"
}
