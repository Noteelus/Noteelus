package com.melanoxy.noteelus.data.vault

import androidx.compose.ui.text.TextRange
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.holdsItsText
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.favouritesOnly
import com.melanoxy.noteelus.data.local.domain.model.matching
import com.melanoxy.noteelus.data.repository.noteRepository.EditKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The vault over a real database: what a lock does to the open note, what shows of a locked
// container, what a damaged row does, and the passwords. After every test no row of an encrypted
// container holds anything in clear (docs/design/encrypted-containers.md, §3)
class ContainerVaultTest {

    private val app = VaultFixture()

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    private suspend fun encryptedContainerWithANote(text: String = "le texte d'avant"): Triple<Long, Long, Long> {
        val containerId = app.container()
        val folderId = app.folder("Dossier", containerId)
        val noteId = app.note(NotePlace.Folder(folderId), "Titre", text)
        app.encrypt(containerId)
        return Triple(containerId, folderId, noteId)
    }

    // ---- THE DATABASE'S OWN GUARD ----

    // A path that forgot the cipher fails on its write instead of leaving text on the disk: a plain
    // row into an encrypted container, a title beside a seal, a sealed row moved to a plain place
    @Test
    fun theDatabaseRefusesEveryRowOfAnEncryptedContainerWrittenInClear() = runBlocking<Unit> {
        val (containerId, folderId, noteId) = encryptedContainerWithANote()
        val plainFolder = app.folder("Clair", null)
        val plainNote = app.note(NotePlace.Folder(plainFolder), "Claire", "en clair")
        val refused = listOf(
            // One write for each thing the rule names, so that none can be dropped from it unseen
            "UPDATE note SET content = 'en clair' WHERE id = $noteId",
            "UPDATE note SET creationInstant = 5 WHERE id = $noteId",
            "UPDATE note SET sealedBody = NULL WHERE id = $noteId",
            "UPDATE note SET sealedHead = NULL, sealedBody = NULL WHERE id = $noteId",
            "UPDATE note SET folderId = $folderId WHERE id = $plainNote",
            "INSERT INTO note (folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, waitsForSeal, sealedHead, sealedBody) VALUES ($plainFolder, '', '', 0, 0, 'u3', 0, 0, 0, x'01', x'01')",
            "UPDATE folder SET creationInstant = 5 WHERE id = $folderId",
            "UPDATE folder SET updatedInstant = 5 WHERE id = $folderId",
            "UPDATE folder SET sealedHead = NULL WHERE id = $folderId",
            "UPDATE folder SET containerId = $containerId WHERE id = $plainFolder",
            "INSERT INTO note (folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, waitsForSeal) VALUES ($folderId, 'en clair', '', 0, 0, 'u1', 0, 0, 0)",
            "INSERT INTO note (containerId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, waitsForSeal) VALUES ($containerId, '', 'en clair', 0, 0, 'u2', 0, 0, 0)",
            "UPDATE note SET title = 'en clair' WHERE id = $noteId",
            "UPDATE note SET updatedInstant = 5 WHERE id = $noteId",
            "UPDATE note SET folderId = $plainFolder WHERE id = $noteId",
            "INSERT INTO folder (name, updatedInstant, uuid, creationInstant, position, containerId) VALUES ('en clair', 0, 'f1', 0, 0, $containerId)",
            "UPDATE folder SET name = 'en clair' WHERE id = $folderId",
            "UPDATE folder SET containerId = NULL WHERE id = $folderId",
        )
        for (sql in refused) {
            val failure = runCatching { app.database.useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } } }.exceptionOrNull()
            assertTrue(failure?.message.orEmpty().contains("encrypted container"), "not refused: $sql")
        }
        // What Google Drive keeps aside in clear until the first unlock (lot K5) is the one plain row
        // taken there, a note or a folder
        val keptAside = listOf(
            "INSERT INTO folder (name, updatedInstant, uuid, creationInstant, position, containerId, waitsForSeal) VALUES ('à part', 5, 'f2', 5, 0, $containerId, 1)",
            "INSERT INTO note (containerId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, waitsForSeal) VALUES ($containerId, 'à part', 'à part', 5, 5, 'u4', 0, 0, 1)",
        )
        for (sql in keptAside) app.database.useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }
        app.database.useWriterConnection { connection -> connection.usePrepared("DELETE FROM note WHERE uuid = 'u4'") { it.step() } }
        app.database.useWriterConnection { connection -> connection.usePrepared("DELETE FROM folder WHERE uuid = 'f2'") { it.step() } }
        // The plain writes of the DAOs leave a sealed row alone, its dates at 0
        app.repository.deleteNote(noteId)
        assertEquals(0L, app.row(noteId)?.updatedInstant?.toEpochMilliseconds())
        assertTrue(app.repository.restoreNote(noteId))
        app.noteDao.updateContentNote(noteId, "en clair", 5)
        app.noteDao.rename(noteId, "en clair", 5)
        app.database.folderDao().rename(folderId, "en clair", 5)
        assertEquals("", app.row(noteId)?.content)
        assertEquals("Titre", app.repository.getNoteById(noteId).first()?.title)
    }

    // ---- NOTHING TYPED IS LOST ----

    @Test
    fun aSealedNoteOpenedAndOneKeyTypedHoldsTheOldTextAndThatKey() = runBlocking<Unit> {
        val (_, _, noteId) = encryptedContainerWithANote()
        app.session.openNote(noteId)
        assertEquals("le texte d'avant", app.editorText())
        val bufferId = app.session.editorStateFlow.value.bufferId
        app.session.edit(bufferId, EditKind.EditorKeys) { it.copy(text = it.text + "!", selection = TextRange(it.text.length + 1)) }
        app.session.flush()

        assertEquals("le texte d'avant!", app.repository.getNoteById(noteId).first()?.content)
        assertEquals("", app.row(noteId)?.content)
    }

    @Test
    fun aBurstOfKeysAndACellBeingTypedThenTheLockThenTheUnlockAndTheTextIsThere() = runBlocking<Unit> {
        val (containerId, _, noteId) = encryptedContainerWithANote("| A |\n|---|\n| 1 |")
        app.session.openNote(noteId)
        val bufferId = app.session.editorStateFlow.value.bufferId
        // Keys of the editor, close together, then keys of a cell of the pane, one burst: none saved yet
        repeat(20) { app.session.edit(bufferId, EditKind.EditorKeys) { it.copy(text = "x" + it.text) } }
        val burst = Any()
        repeat(5) { app.session.edit(bufferId, EditKind.FieldKeys, burst) { it.copy(text = it.text.replace("| 1", "| 1" + "2")) } }
        val typed = app.editorText()

        app.vault.lock(containerId)
        assertEquals(null, app.session.editorStateFlow.value.noteId, "the note of a locked container is no longer open")
        assertEquals("", app.editorText())
        assertNull(app.repository.getNoteById(noteId).first())

        app.unlock(containerId)
        // The note the lock left opens again, nothing having been opened since
        assertEquals(noteId, app.session.editorStateFlow.value.noteId)
        assertEquals(typed, app.editorText())
        assertEquals(typed, app.repository.getNoteById(noteId).first()?.content)
        // Its undo history went with the lock
        assertFalse(app.session.editorStateFlow.value.undoHistory.canUndo)
    }

    @Test
    fun aDraftTypedInAPlaceOfTheContainerIsSealedThereAtTheLockAndNeverLandsInItLocked() = runBlocking<Unit> {
        val (containerId, _, _) = encryptedContainerWithANote()
        val emptyFolder = app.folder("Vide", containerId)
        app.session.selectFolder(emptyFolder)
        assertEquals(NotePlace.Folder(emptyFolder), app.session.editorStateFlow.value.place)
        assertNull(app.session.editorStateFlow.value.noteId)
        val bufferId = app.session.editorStateFlow.value.bufferId
        app.session.edit(bufferId) { it.copy(text = "un brouillon") }
        app.vault.lock(containerId)
        assertNull(app.session.editorStateFlow.value.place)

        // Sealed in its place while the key was there, and opened again at the unlock
        app.unlock(containerId)
        val notes = app.repository.getNotesAssociatedWithAFolderFlow(emptyFolder).first()
        assertEquals(listOf("Note 1"), notes.map { it.title })
        assertEquals("un brouillon", app.editorText())
        app.vault.lock(containerId)

        // A draft typed now goes to a plain folder made for it, never into the locked container
        val after = app.session.editorStateFlow.value.bufferId
        app.session.edit(after) { it.copy(text = "après la serrure") }
        app.session.flush()
        val draftNote = app.session.editorStateFlow.value.noteId
        assertNotNull(draftNote)
        assertNull(app.vault.containerOfNote(draftNote))
        assertEquals("après la serrure", app.row(draftNote)?.content)
    }

    @Test
    fun aDraftNeverGoesToAFolderOfAnEncryptedContainerEvenOpen() = runBlocking<Unit> {
        val containerId = app.container()
        app.folder("Dossier chiffré", containerId)
        app.encrypt(containerId)
        val bufferId = app.session.editorStateFlow.value.bufferId
        app.session.edit(bufferId) { it.copy(text = "brouillon") }
        app.session.flush()
        val noteId = checkNotNull(app.session.editorStateFlow.value.noteId)
        assertNull(app.vault.containerOfNote(noteId))
        assertEquals("Notes", app.repository.getFolderById(checkNotNull(app.row(noteId)?.folderId)).first()?.name)
    }

    // ---- NOTHING OF A LOCKED CONTAINER ANSWERS ----

    @Test
    fun nothingOfALockedContainerOpensOrShows() = runBlocking<Unit> {
        val containerId = app.container("Coffre")
        val folderId = app.folder("Dossier secret", containerId)
        val noteId = app.note(NotePlace.Folder(folderId), "Titre secret", "texte secret", isFavorite = true)
        val directId = app.note(NotePlace.Container(containerId), "Directe", "texte direct")
        val linked = checkNotNull(app.row(noteId)).uuid
        app.encrypt(containerId)
        app.vault.lock(containerId)

        app.session.openNote(noteId)
        assertNull(app.session.editorStateFlow.value.noteId)
        app.session.selectFolder(folderId)
        assertNull(app.session.editorStateFlow.value.place, "a locked container is never the open place")
        app.session.selectContainer(containerId)
        assertNull(app.session.editorStateFlow.value.place)
        assertFalse(app.repository.importNotes(NotePlace.Folder(folderId), listOf("Importée" to "texte")))
        app.session.reopenAtLaunch(directId)
        assertNull(app.session.editorStateFlow.value.noteId, "the last note at launch is not opened")

        val tree = app.liveTree()
        val branch = tree.containers.single { it.container.id == containerId }
        assertEquals(emptyList(), branch.folders)
        assertEquals(emptyList(), branch.notes)
        assertEquals(emptyList(), tree.matching("secret") { name, query -> query in name }.containers)
        assertEquals(1, tree.matching("Coffre") { name, query -> query in name }.containers.size, "only its name can match")
        assertEquals(emptyList(), tree.favouritesOnly().containers)
        assertEquals(emptyList(), app.repository.getFavoriteNotesFlow().first())
        assertEquals(emptyList(), app.repository.getNotesByUuidsFlow(listOf(linked)).first())
        assertEquals(setOf(linked), app.repository.getLockedUuidsFlow(listOf(linked)).first())
        assertNull(app.repository.getNoteById(noteId).first())
        assertNull(app.repository.getFolderById(folderId).first())
        assertEquals(emptyList(), app.repository.getNotesAssociatedWithAFolderFlow(folderId).first())
        assertEquals(emptyList(), app.repository.getNotesDirectlyInContainerFlow(containerId).first())
        assertEquals(listOf(containerId), app.repository.getLockedContainersFlow().first().map { it.id })

        // Unlocked, it all shows with its names opened
        app.unlock(containerId)
        val open = app.liveTree().containers.single { it.container.id == containerId }
        assertEquals(listOf("Dossier secret"), open.folders.map { it.folder.name })
        assertEquals(listOf("Titre secret"), open.folders.single().notes.map { it.title })
        assertEquals(listOf("Directe"), open.notes.map { it.title })
        assertEquals(listOf("Titre secret"), app.repository.getFavoriteNotesFlow().first().map { it.title })
        assertEquals("texte secret", app.repository.getNotesByUuidsFlow(listOf(linked)).first().single().content)
        assertEquals(emptySet(), app.repository.getLockedUuidsFlow(listOf(linked)).first())
        assertEquals(emptyList(), app.repository.getLockedContainersFlow().first())
    }

    @Test
    fun theCorbeilleShowsAnOpenContainersNotesAndLeavesALockedOnesWhenItIsEmptied() = runBlocking<Unit> {
        val containerId = app.container()
        val folderId = app.folder("Dossier", containerId)
        val noteId = app.note(NotePlace.Folder(folderId), "Jetée", "texte")
        val plainFolder = app.folder("Clair", null)
        val plainNote = app.note(NotePlace.Folder(plainFolder), "Claire jetée", "texte")
        app.encrypt(containerId)
        app.repository.deleteNote(noteId)
        app.repository.deleteNote(plainNote)

        assertEquals(setOf("Jetée", "Claire jetée"), app.repository.getTrashFlow().first().map { it.title }.toSet())
        assertEquals("Dossier", app.repository.getTrashFlow().first().single { it.noteId == noteId }.folderName)

        app.vault.lock(containerId)
        assertEquals(listOf("Claire jetée"), app.repository.getTrashFlow().first().map { it.title })
        app.repository.emptyTrash()
        assertNotNull(app.row(noteId), "« Vider la corbeille » leaves a locked container's notes")
        assertNull(app.row(plainNote))

        app.unlock(containerId)
        assertTrue(app.repository.restoreNote(noteId))
        assertEquals("Jetée", app.repository.getNoteById(noteId).first()?.title)
    }

    // ---- A DAMAGED ROW ----

    @Test
    fun aDamagedRowShowsAsDamagedWhileTheOthersOpen() = runBlocking<Unit> {
        val containerId = app.container()
        val folderId = app.folder("Dossier", containerId)
        val good = app.note(NotePlace.Folder(folderId), "Bonne", "texte bon")
        val bad = app.note(NotePlace.Folder(folderId), "Abîmée", "texte abîmé")
        app.encrypt(containerId)
        val badUuid = checkNotNull(app.row(bad)).uuid
        // One byte of its head changed on the disk
        app.database.useWriterConnection { connection ->
            connection.usePrepared("UPDATE note SET sealedHead = substr(sealedHead, 1, 20) || X'00' || substr(sealedHead, 22) WHERE id = $bad") { it.step() }
        }

        val notes = app.liveTree().containers.single().folders.single().notes
        assertEquals(listOf("Bonne", ""), notes.map { it.title })
        assertTrue(badUuid in app.vault.damaged.value)
        app.session.openNote(bad)
        assertNull(app.session.editorStateFlow.value.noteId, "a damaged note never becomes the editor's text")
        app.session.openNote(good)
        assertEquals("texte bon", app.editorText())
    }

    // ---- PASSWORDS ----

    @Test
    fun aWrongPasswordWaitsThenTheRightOneOpensAndAChangedOneReplacesIt() = runBlocking<Unit> {
        val (containerId, _, noteId) = encryptedContainerWithANote()
        app.vault.lock(containerId)
        app.nowMillis = 1_000_000
        assertIs<VaultAnswer.Wrong>(app.vault.unlock(containerId, "faux".toCharArray()))
        assertIs<VaultAnswer.Waiting>(app.vault.unlock(containerId, PASSWORD.toCharArray()))
        app.nowMillis = 1_002_000
        app.unlock(containerId)

        assertEquals(VaultAnswer.Done, app.vault.changePassword(containerId, PASSWORD.toCharArray(), "nouveau mot".toCharArray()))
        assertTrue(app.vault.isOpen(checkNotNull(app.database.sealedDao().container(containerId)).uuid), "a change of password leaves it open")
        app.vault.lock(containerId)
        app.nowMillis = 2_000_000
        assertIs<VaultAnswer.Wrong>(app.vault.unlock(containerId, PASSWORD.toCharArray()))
        app.nowMillis = 3_000_000
        assertEquals(VaultAnswer.Done, app.vault.unlock(containerId, "nouveau mot".toCharArray()))
        assertEquals("le texte d'avant", app.repository.getNoteById(noteId).first()?.content)
    }

    @Test
    fun theRecoveryKeyOpensItAndANewPasswordReplacesTheForgottenOne() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        val recovery = app.encrypt(containerId).recoveryKey
        val typed = recovery.formatted()
        app.vault.lock(containerId)

        val read = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(typed))
        assertEquals(VaultAnswer.Done, app.vault.unlockWithRecoveryKey(containerId, read.key, "choisi après".toCharArray()))
        assertEquals("texte", app.repository.getNoteById(noteId).first()?.content)
        app.vault.lock(containerId)
        assertEquals(VaultAnswer.Done, app.vault.unlock(containerId, "choisi après".toCharArray()))
    }

    // ---- WRITES INSIDE AN OPEN CONTAINER ----

    @Test
    fun renamesNewNotesCopiesAndMovesInsideStaySealedAndTheBorderIsRefused() = runBlocking<Unit> {
        val (containerId, folderId, noteId) = encryptedContainerWithANote()
        val otherFolder = app.folder("Autre", containerId)
        val plainFolder = app.folder("Clair", null)
        val plainNote = app.note(NotePlace.Folder(plainFolder), "Claire", "texte clair")

        app.repository.renameNote(noteId, "Renommée")
        app.repository.renameFolder(folderId, "Dossier renommé")
        val created = app.repository.createNewNote(NotePlace.Folder(folderId))
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Folder(otherFolder), isCut = false, copySuffix = "(copie)"))
        assertEquals(PasteOutcome.Pasted, app.repository.pasteFolder(folderId, isCut = false, copySuffix = "(copie)", containerId = containerId))
        val duplicate = checkNotNull(app.repository.duplicateNote(noteId, "(copie)"))
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(created, NotePlace.Folder(otherFolder), isCut = true, copySuffix = "(copie)"))

        // An encrypted container itself is not copied (§5). Lot K4 opened the border to notes and
        // folders, and BorderTest proves it: the crossings K2 refused here are made there
        assertEquals(PasteOutcome.Encrypted, app.repository.pasteContainer(containerId, isCut = false, copySuffix = "(copie)"))

        val branch = app.liveTree().containers.single { it.container.id == containerId }
        assertEquals(setOf("Dossier renommé", "Autre", "Dossier renommé (copie)"), branch.folders.map { it.folder.name }.toSet())
        assertEquals(setOf("Renommée", "Renommée (copie)"), branch.folders.single { it.folder.id == folderId }.notes.map { it.title }.toSet())
        assertEquals("le texte d'avant", app.repository.getNoteById(duplicate).first()?.content)
        assertEquals(
            setOf("Renommée (copie)", "Note 2"),
            branch.folders.single { it.folder.id == otherFolder }.notes.map { it.title }.toSet(),
        )
        assertEquals("texte clair", app.row(plainNote)?.content)
    }

    // A folder of an open container opens on its first note, and Supprimer on the next one: each
    // with its whole text, never the list's copy with its head alone, whose empty text the first
    // key typed would seal over the real one
    @Test
    fun aFolderOfAnOpenContainerOpensOnItsNotesWithTheirWholeTexts() = runBlocking<Unit> {
        val (_, folderId, noteId) = encryptedContainerWithANote()
        val text = checkNotNull(app.repository.getNoteById(noteId).first()).content
        assertTrue(text.isNotEmpty())
        val second = app.note(NotePlace.Folder(folderId), "Seconde", "le texte de la seconde")
        val listed = app.repository.getNotesAssociatedWithAFolderFlow(folderId).first()
        assertEquals(listOf("", ""), listed.map { it.content })
        assertTrue(listed.none { it.holdsItsText }, "a list's copy could become the editor's text")

        app.session.selectFolder(folderId)
        assertEquals(noteId, app.session.editorStateFlow.value.noteId)
        assertEquals(text, app.editorText())
        app.session.edit(app.session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " x") }
        app.session.flush()
        assertEquals("$text x", app.repository.getNoteById(noteId).first()?.content)

        app.repository.deleteNote(noteId)
        assertEquals(second, app.session.editorStateFlow.value.noteId)
        assertEquals("le texte de la seconde", app.editorText())
    }

    // « Tout exporter » and the daily backup: the plain containers are written as before, an encrypted
    // one goes in sealed, open or locked, under its own folder (lot K4; until then it was left out).
    // SealedExportTest proves what the sealed folder holds and that it reads back
    @Test
    fun toutExporterWritesThePlainAsBeforeAndAnEncryptedContainerSealedOpenOrLocked() = runBlocking<Unit> {
        val (containerId, _, _) = encryptedContainerWithANote()
        val plain = app.container("Travail")
        app.note(NotePlace.Container(plain), "Claire", "un texte clair")

        for (isLocked in listOf(false, true)) {
            if (isLocked) app.vault.lock(containerId)
            val entries = app.repository.exportAllEntries("Sans titre")
            val (plainEntries, sealed) = entries.partition { it.path.startsWith("Travail/") }
            assertEquals(listOf("un texte clair"), plainEntries.map { it.bytes.decodeToString() }, "locked: $isLocked")
            assertTrue(sealed.isNotEmpty() && sealed.all { it.path.startsWith("Coffre (") }, sealed.map { it.path }.toString())
            assertTrue(sealed.none { "le texte d'avant" in it.bytes.decodeToString() || "Titre" in it.bytes.decodeToString() }, "locked: $isLocked")
        }
    }

    // A key typed while the lock was saving the note is in the state the lock swaps out: it is
    // sealed too, and before the key goes. The lock asks whose place the open note is in between its
    // first save and the swap, which is where this test types
    @Test
    fun aKeyTypedWhileTheLockSavesIsSealedBeforeTheKeyGoes() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        app.encrypt(containerId)
        app.session.openNote(noteId)
        var sealedAtTheWipe: String? = null

        app.session.leaveContainer(
            isInIt = {
                app.session.edit(app.session.editorStateFlow.value.bufferId, EditKind.EditorKeys) { it.copy(text = it.text + " tardive") }
                true
            },
            isItsNote = { it == noteId },
            wipe = { sealedAtTheWipe = app.repository.getNoteById(noteId).first()?.content },
        )
        assertEquals("texte tardive", sealedAtTheWipe)
        assertNull(app.session.editorStateFlow.value.noteId)
    }

    // A locked container's row shows in the explorer, with its menu: « Nouveau dossier » and
    // « Nouvelle note » on it, a rename confirmed as the lock came, write nothing and throw nothing
    @Test
    fun aNewFolderANewNoteARenameAndADuplicateAreRefusedWithNothingWrittenWhileLocked() = runBlocking<Unit> {
        val containerId = app.container()
        val folderId = app.folder("Dossier", containerId)
        val noteId = app.note(NotePlace.Folder(folderId), "Titre", "texte")
        app.encrypt(containerId)
        app.vault.lock(containerId)
        val sealed = app.database.sealedDao()
        val before = sealed.foldersOfContainer(containerId).map { it.sealedHead?.toList() } to sealed.notesOfContainer(containerId).map { it.sealedHead?.toList() }

        assertEquals(-1L, app.repository.createFolder(FolderEntity(name = "Nouveau", containerId = containerId)))
        assertEquals(-1L, app.repository.createNewNote(NotePlace.Container(containerId)))
        app.repository.renameNote(noteId, "Autre")
        app.repository.renameFolder(folderId, "Autre")
        assertNull(app.repository.duplicateNote(noteId, "(copie)"))

        assertEquals(before, sealed.foldersOfContainer(containerId).map { it.sealedHead?.toList() } to sealed.notesOfContainer(containerId).map { it.sealedHead?.toList() })
        app.unlock(containerId)
        assertEquals("Titre", app.repository.getNoteById(noteId).first()?.title)
        assertEquals("Dossier", app.repository.getFolderById(folderId).first()?.name)
    }

    @Test
    fun sealedMediaStreamsByChunksWithoutWritingToOpenFolderAndStopsOnLock() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid

        val videoBytes = Random(77).nextBytes(150_000)
        val audioBytes = Random(88).nextBytes(80_000)
        val videoName = checkNotNull(app.vault.sealNewFile(noteId, "clip.mp4", videoBytes))
        val audioName = checkNotNull(app.vault.sealNewFile(noteId, "voix.m4a", audioBytes))

        val streamingFiles = SealedNoteFiles(app.vault, uuid, opensMediaIntoFiles = false, streamsMedia = true)
        val videoFile = assertIs<PaneFile.At>(streamingFiles.fileOf(videoName))
        val audioFile = assertIs<PaneFile.At>(streamingFiles.fileOf(audioName))
        assertTrue(app.vault.isSealedPath(videoFile.path))
        assertTrue(app.vault.isSealedPath(audioFile.path))
        assertTrue(app.files.openContainers().isEmpty(), "streaming must not write plaintext copies into open/")

        val videoReader = assertNotNull(app.vault.openSealedFileReader(videoFile.path))
        try {
            assertEquals(videoBytes.size.toLong(), videoReader.size)
            val tail = ByteArray(1_024)
            assertEquals(1_024, videoReader.readAt(videoBytes.size - 1_024L, tail, 0, 1_024))
            assertContentEquals(videoBytes.copyOfRange(videoBytes.size - 1_024, videoBytes.size), tail)
            val whole = ByteArray(videoBytes.size)
            var offset = 0
            while (offset < whole.size) {
                val n = videoReader.readAt(offset.toLong(), whole, offset, minOf(10_000, whole.size - offset))
                assertTrue(n > 0)
                offset += n
            }
            assertContentEquals(videoBytes, whole)
        } finally {
            videoReader.close()
        }

        val audioReader = assertNotNull(app.vault.openSealedFileReader(audioFile.path))
        try {
            assertEquals(audioBytes.size.toLong(), audioReader.size)
            val start = ByteArray(4_096)
            assertEquals(4_096, audioReader.readAt(0L, start, 0, start.size))
            assertContentEquals(audioBytes.copyOf(4_096), start)
            assertTrue(app.files.openContainers().isEmpty())

            // Locking the container immediately stops reads on the already-open reader and prevents new ones
            app.vault.lock(containerId)
            assertFailsWith<IllegalStateException> { audioReader.readAt(0L, start, 0, 16) }
            assertNull(app.vault.openSealedFileReader(videoFile.path))
        } finally {
            audioReader.close()
        }
    }

    @Test
    fun sealedVideoPlayerStreamsWithoutOpeningPlainCopyAndStreamsLargeAttach() = runBlocking<Unit> {
        val containerId = app.container()
        val noteId = app.note(NotePlace.Container(containerId), "Titre", "texte")
        app.encrypt(containerId)
        val uuid = checkNotNull(app.database.sealedDao().container(containerId)).uuid

        val rawBytes = Random(99).nextBytes(180_000)
        var sourceClosed = false
        var pos = 0
        val added = assertNotNull(
            app.vault.sealNewFileFromStream(
                noteId = noteId,
                originalName = "movie.mp4",
                openSource = {
                    object : com.melanoxy.noteelus.data.cipher.ByteSource, AutoCloseable {
                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                            if (pos >= rawBytes.size) return -1
                            val take = minOf(length, rawBytes.size - pos)
                            rawBytes.copyInto(buffer, offset, pos, pos + take)
                            pos += take
                            return take
                        }
                        override fun close() { sourceClosed = true }
                    }
                },
            )
        )
        assertTrue(sourceClosed, "sealNewFileFromStream must close its ByteSource")

        val shownPath = assertNotNull(app.vault.shownPathOf(uuid, added.storedName))
        val capturedLoadBytes = mutableListOf<ByteArray>()
        var capturedSourcePath: String? = null
        var posterStreamCalled = false
        val streamingFake = object : com.melanoxy.noteelus.data.services.VideoPlayer {
            override fun playsItself(name: String) = name.endsWith(".mp4")
            override val supportsStreaming: Boolean = true
            override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long) = error("must stream poster")
            override suspend fun load(path: String) = error("must stream video")
            override suspend fun posterOfStream(
                name: String,
                source: com.melanoxy.noteelus.data.cipher.RandomAccessByteSource,
                maxWidth: Int,
                atMillis: Long,
            ): com.melanoxy.noteelus.data.services.VideoPoster? {
                posterStreamCalled = true
                source.close()
                return com.melanoxy.noteelus.data.services.VideoPoster(null, 640, 360, 1_000L)
            }
            override suspend fun loadStream(
                name: String,
                source: com.melanoxy.noteelus.data.cipher.RandomAccessByteSource,
                sourcePath: String?,
            ): com.melanoxy.noteelus.data.services.Video {
                capturedSourcePath = sourcePath
                val out = ByteArray(source.size.toInt())
                var offset = 0
                while (offset < out.size) {
                    val n = source.readAt(offset.toLong(), out, offset, out.size - offset)
                    assertTrue(n > 0)
                    offset += n
                }
                capturedLoadBytes += out
                source.close()
                return com.melanoxy.noteelus.data.services.FakeVideoPlayer.FakeVideo(sourcePath ?: name)
            }
        }
        val sealedPlayer = SealedVideoPlayer(streamingFake) { app.vault }
        val poster = assertNotNull(sealedPlayer.posterOf(shownPath, 640))
        assertEquals(640 to 360, poster.width to poster.height)
        assertTrue(posterStreamCalled)
        sealedPlayer.load(shownPath)
        assertContentEquals(rawBytes, capturedLoadBytes.single())
        assertEquals(app.vault.sealedFilePathOf(shownPath), capturedSourcePath)
        assertTrue(app.files.openContainers().isEmpty(), "streaming SealedVideoPlayer must write nothing to open/")
    }

    @Test
    fun scanAndRecoverDamagedFilesUsesArchivedKeyExternalKeyAndOpenContainer() = runBlocking<Unit> {
        val boxId = app.container("Coffre")
        app.encrypt(boxId)
        val boxUuid = checkNotNull(app.database.sealedDao().container(boxId)).uuid

        val otherId = app.container("AutreCoffre")
        val otherNoteId = app.note(NotePlace.Container(otherId), "Autre", "Texte")
        assertIs<Encryption.Encrypted>(app.vault.encrypt(otherId, "pass-other".toCharArray()))
        val otherUuid = checkNotNull(app.database.sealedDao().container(otherId)).uuid
        val otherPayload = ByteArray(100_000) { ((it * 31 + 1) and 0xFF).toByte() }
        val otherStored = checkNotNull(app.vault.sealNewFile(otherNoteId, "fromOther.mp4", otherPayload))
        val otherFileUuid = otherStored.substringBefore('.')
        val sealedFromOther = okio.FileSystem.SYSTEM.read(app.files.sealedFileOf(otherUuid, otherFileUuid)) { readByteArray() }
        app.files.writeWhole(app.files.sealedFileOf(boxUuid, otherFileUuid)) { sink -> sink.write(sealedFromOther, 0, sealedFromOther.size) }

        val oldPassPayload = ByteArray(150_000) { ((it * 19 + 7) and 0xFF).toByte() }
        val oldPosterPayload = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        val recPayload = ByteArray(130_000) { ((it * 23 + 3) and 0xFF).toByte() }
        lateinit var oldStored: String
        lateinit var recStored: String
        lateinit var recKeyJson: String
        lateinit var recRecovery: RecoveryKey

        VaultFixture().use { archiveDonor ->
            val dId = archiveDonor.container("DonorA")
            val dNote = archiveDonor.note(NotePlace.Container(dId), "N", "T")
            assertIs<Encryption.Encrypted>(archiveDonor.vault.encrypt(dId, "old-pass-1".toCharArray()))
            val dUuid = checkNotNull(archiveDonor.database.sealedDao().container(dId)).uuid
            val oldKeyJson = checkNotNull(archiveDonor.database.sealedDao().key(dUuid)).keyFile
            oldStored = checkNotNull(archiveDonor.vault.sealNewFile(dNote, "archived.mp4", oldPassPayload))
            assertNotNull(archiveDonor.vault.saveSealedPoster(dUuid, oldStored, oldPosterPayload))
            val oldUuid = oldStored.substringBefore('.')
            app.files.saveArchivedKeyFile(boxUuid, oldKeyJson, "old-key-hash")
            val oldSealedBytes = okio.FileSystem.SYSTEM.read(archiveDonor.files.sealedFileOf(dUuid, oldUuid)) { readByteArray() }
            app.files.writeWhole(app.files.sealedFileOf(boxUuid, oldUuid)) { sink -> sink.write(oldSealedBytes, 0, oldSealedBytes.size) }
            val oldPosterBytes = okio.FileSystem.SYSTEM.read(archiveDonor.files.sealedPosterOf(dUuid, oldUuid)) { readByteArray() }
            app.files.writeWhole(app.files.sealedPosterOf(boxUuid, oldUuid)) { sink -> sink.write(oldPosterBytes, 0, oldPosterBytes.size) }
        }

        VaultFixture().use { recoveryDonor ->
            val rId = recoveryDonor.container("DonorB")
            val rNote = recoveryDonor.note(NotePlace.Container(rId), "N", "T")
            val enc = assertIs<Encryption.Encrypted>(recoveryDonor.vault.encrypt(rId, "old-pass-2".toCharArray()))
            recRecovery = enc.recoveryKey
            val rUuid = checkNotNull(recoveryDonor.database.sealedDao().container(rId)).uuid
            recKeyJson = checkNotNull(recoveryDonor.database.sealedDao().key(rUuid)).keyFile
            recStored = checkNotNull(recoveryDonor.vault.sealNewFile(rNote, "recovered.mp4", recPayload))
            val recUuid = recStored.substringBefore('.')
            val recSealedBytes = okio.FileSystem.SYSTEM.read(recoveryDonor.files.sealedFileOf(rUuid, recUuid)) { readByteArray() }
            app.files.writeWhole(app.files.sealedFileOf(boxUuid, recUuid)) { sink -> sink.write(recSealedBytes, 0, recSealedBytes.size) }
        }

        val damaged = app.vault.scanDamagedFiles(boxUuid)
        val expectedUuids = setOf(oldStored.substringBefore('.'), recStored.substringBefore('.'), otherFileUuid)
        assertEquals(expectedUuids, damaged.map { it.substringBefore('.') }.toSet())
        assertEquals(damaged, app.vault.damagedFiles.value[boxUuid])

        val result = app.vault.recoverDamagedFiles(
            containerId = boxId,
            passwords = listOf("old-pass-1".toCharArray()),
            recoveryKeys = listOf(recRecovery),
            extraKeyFiles = listOf(recKeyJson),
            tryOtherOpenContainers = true,
        )
        assertEquals(3, result.recovered)
        assertEquals(0, result.remainingDamaged)
        assertFalse(result.wrongCredentials)
        assertFalse(result.noCandidateKeys)
        assertTrue(app.vault.damagedFiles.value[boxUuid].isNullOrEmpty())

        assertContentEquals(oldPassPayload, app.vault.openPicture(app.files.shownPath(boxUuid, oldStored)))
        assertContentEquals(oldPosterPayload, app.vault.openPicture(app.files.shownPosterPath(boxUuid, oldStored)))
        assertContentEquals(recPayload, app.vault.openPicture(app.files.shownPath(boxUuid, recStored)))
        assertContentEquals(otherPayload, app.vault.openPicture(app.files.shownPath(boxUuid, otherStored)))
        assertTrue(expectedUuids.all { it in app.files.resealedUuidsOf(boxUuid) })

        // Borrowing another open container's live key must never wipe it
        assertTrue(app.vault.isOpen(otherUuid))
        assertContentEquals(otherPayload, app.vault.openPicture(app.files.shownPath(otherUuid, otherStored)))
    }
}
