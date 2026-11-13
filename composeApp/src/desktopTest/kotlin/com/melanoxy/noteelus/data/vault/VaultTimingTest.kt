package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

// What the owner waits for with the app's own cipher (600 000 iterations) on this machine, on a
// container of 200 notes of a page each in 10 folders: its encryption, an unlock, a sealed note
// opened, the tree read with its heads opened. Printed for the report; the bounds only catch a
// path gone very wrong
class VaultTimingTest {

    @Test
    fun aContainerOf200Notes() = runBlocking<Unit> {
        val folder = kotlin.io.path.createTempDirectory("vault-timing").toFile()
        val app = VaultFixture(folder)
        try {
            val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite())), app.database, app.scope, app.files)
            val containerId = app.container()
            val page = "Une ligne de texte ordinaire, avec des mots et des chiffres 123. ".repeat(40)
            var first = 0L
            repeat(10) { f ->
                val folderId = app.folder("Dossier $f", containerId)
                repeat(20) { n ->
                    val id = app.note(NotePlace.Folder(folderId), "Note $f-$n", page)
                    if (first == 0L) first = id
                }
            }
            val password = "un mot de passe ordinaire".toCharArray()
            val encrypt = measureTime { assertIs<Encryption.Encrypted>(vault.encrypt(containerId, password)) }.inWholeMilliseconds
            vault.lock(containerId)
            val unlock = measureTime { assertEquals(VaultAnswer.Done, vault.unlock(containerId, password)) }.inWholeMilliseconds
            val repository = com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp(
                app.database.folderDao(), app.database.noteDao(), app.database.explorerOrderDao(), app.database.trashDao(), app.database.containerDao(),
                app.scope, autosaveDebounceMillis = 60_000, vault = vault,
            )
            val tree = measureTime { assertEquals(200, repository.getNotesTreeFlow().first().allNotes.size) }.inWholeMilliseconds
            val treeAgain = measureTime { repository.getNotesTreeFlow().first() }.inWholeMilliseconds
            val open = measureTime { repository.noteEditorSession.openNote(first) }.inWholeMilliseconds
            assertEquals(page, repository.noteEditorSession.editorStateFlow.value.textFieldValue.text)
            val size = File(folder, "database/notee.db").length() / 1024
            println(
                "200 notes of ${page.length} characters in 10 folders, ${System.getProperty("os.arch")} Java ${System.getProperty("java.version")}: " +
                    "encrypted in $encrypt ms (key derivation, one transaction, checkpoint and VACUUM), unlocked in $unlock ms, " +
                    "the tree with 210 heads opened in $tree ms then $treeAgain ms from the cache, a sealed note opened in $open ms; the database $size KiB",
            )
            assertTrue(encrypt < 30_000 && unlock < 10_000 && open < 5_000)
        } finally {
            app.close()
        }
    }
}
