package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.model.BorderCrossing
import com.melanoxy.noteelus.core.database.model.BorderExit
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.data.notes.services.apiAnswersFileName
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.passesOut
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The border of the encrypted containers (docs/design/encrypted-containers.md, §5, lot K4) over a
// real data folder: a note or a folder moved in and out keeps its uuid, a copy gets new ones, several
// rows go all or nothing, and nothing of what crossed in is left readable anywhere. After every test
// no row of an encrypted container holds anything in clear (§3)
class BorderTest {

    private val app = VaultFixture()
    private val marker = "ZQX-frontiere-4410"

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    // A file of the data folder, as the editor stores one, its original name and legend beside it
    private suspend fun attachment(fixture: VaultFixture, originalName: String, bytes: ByteArray): String {
        val storedName = storageFileName(originalName)
        File(fixture.folder, storedName).writeBytes(bytes)
        fixture.database.documentFileDao().upsert(
            DocumentFileEntity(filePath = File(fixture.folder, storedName).path, fileName = originalName, fileExtension = "txt", fileSize = bytes.size.toLong(), fileDescription = "légende $marker")
        )
        return storedName
    }

    private suspend fun openContainer(fixture: VaultFixture = app, name: String = "Coffre"): Long {
        val id = fixture.container(name)
        fixture.encrypt(id)
        return id
    }

    private suspend fun uuidOf(noteId: Long) = checkNotNull(app.row(noteId)).uuid

    // A file's bytes as the pane gets them: opened in memory from its sealed copy, or the plain file
    private suspend fun bytesOf(fixture: VaultFixture, storedName: String, containerUuid: String?): ByteArray? =
        if (containerUuid == null) File(fixture.folder, storedName).takeIf { it.exists() }?.readBytes()
        else fixture.vault.openPicture(fixture.files.shownPath(containerUuid, storedName))

    private fun sealedFile(fixture: VaultFixture, containerUuid: String, storedName: String) =
        File(fixture.folder, "sealed/$containerUuid/${storedName.substringBefore('.')}.nfile")

    // ---- ONE NOTE IN AND OUT ----

    // In: sealed under the container's key with its uuid, its files sealed beside it and their plain
    // copies gone, what Drive and the editor kept of it in clear gone; a link reads it by its uuid.
    // Out: the mirror, the question asked by the explorer before
    @Test
    fun aNoteMovedInThenOutKeepsItsUuidItsLinkItsTextAndItsFilesAndLeavesNothingInClear() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        val coffre = checkNotNull(app.database.sealedDao().container(containerId))
        val photo = "photo $marker ".repeat(5_000).encodeToByteArray()
        val stored = attachment(app, "photo.png", photo)
        val text = "Le texte $marker\n![photo]($stored)\n"
        val noteId = app.note(NotePlace.Container(plain), "Titre $marker", text, isFavorite = true)
        val uuid = uuidOf(noteId)
        app.database.driveDao().upsertNoteSyncRow(NoteSyncEntity(uuid, "drive-1", "r1", "Titre $marker", text, "c", false))
        File(app.folder, apiAnswersFileName(noteId)).writeText("{\"x\":{\"at\":1,\"json\":\"$marker\"}}")
        val linking = app.note(NotePlace.Container(plain), "Lien", "::note $uuid")
        app.checkpoint()
        assertTrue(app.filesHolding(marker).isNotEmpty(), "the test would find the marker")

        assertEquals(
            BorderCrossing.Crosses(leaving = 0, notes = 1, from = null),
            app.repository.crossingOf(RowsPaste(listOf(PastedRow.Note(noteId)), true, NotePlace.Container(containerId), null)),
        )
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(containerId), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))

        val row = checkNotNull(app.row(noteId))
        assertEquals(uuid, row.uuid)
        assertEquals(containerId, row.containerId)
        assertNotNull(row.sealedHead)
        assertTrue(row.isFavorite)
        assertEquals(text, app.repository.getNoteById(noteId).first()?.content)
        assertEquals("Titre $marker", app.repository.getNoteById(noteId).first()?.title)
        assertEquals(listOf(noteId), app.repository.getNotesByUuidsFlow(listOf(uuid)).first().map { it.id }, "the link reads it by its uuid")
        assertTrue(sealedFile(app, coffre.uuid, stored).exists())
        assertFalse(File(app.folder, stored).exists(), "its plain copy goes")
        assertContentEquals(photo, bytesOf(app, stored, coffre.uuid))
        assertNull(app.database.driveDao().noteSyncRow(uuid))
        assertEquals(listOf(true), app.database.sealedDao().sealedSyncRows(coffre.uuid).filter { it.uuid == uuid }.map { it.isOldPlainFile })
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))
        app.vault.lock(containerId)
        assertEquals(emptyList(), app.filesHolding(marker))
        assertEquals(emptyList(), app.repository.getNotesByUuidsFlow(listOf(uuid)).first())
        assertNotNull(app.row(linking))

        // Out: asked by the explorer, « Sortir de « Coffre » ? 1 note ne sera plus chiffrée. »
        app.unlock(containerId)
        assertEquals(
            BorderCrossing.Crosses(leaving = 1, notes = 1, from = coffre, exits = listOf(BorderExit(coffre, 1, null))),
            app.repository.crossingOf(RowsPaste(listOf(PastedRow.Note(noteId)), true, NotePlace.Container(plain), null)),
        )
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(plain), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
        val out = checkNotNull(app.row(noteId))
        assertEquals(uuid, out.uuid)
        assertNull(out.sealedHead)
        assertEquals(text, out.content)
        assertEquals("Titre $marker", out.title)
        assertContentEquals(photo, File(app.folder, stored).readBytes())
        assertFalse(sealedFile(app, coffre.uuid, stored).exists(), "the sealed copy goes once the plain one is there")
        assertEquals(emptyList(), app.database.sealedDao().sealedSyncRows(coffre.uuid).filter { it.uuid == uuid })
    }

    // A note moved in while it is the open note stays open with every key, which are sealed from then
    @Test
    fun theOpenNoteMovedInStaysOpenAndWhatIsTypedNextIsSealed() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        val noteId = app.note(NotePlace.Container(plain), "Ouverte", "début")
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + " $marker") }
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(containerId), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
        assertEquals(noteId, app.session.editorStateFlow.value.noteId)
        assertEquals(containerId, app.session.editorStateFlow.value.containerId)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + " encore") }
        app.session.flush()
        assertEquals("début $marker encore", app.repository.getNoteById(noteId).first()?.content)
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))
    }

    // ---- COPIES ----

    @Test
    fun aCopyInOrOutGetsANewUuidAndTheOriginalAndItsFilesStayAsTheyWere() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        val coffre = checkNotNull(app.database.sealedDao().container(containerId))
        val bytes = "image claire".encodeToByteArray()
        val stored = attachment(app, "image.png", bytes)
        val original = app.note(NotePlace.Container(plain), "Claire", "texte\n![i]($stored)\n")

        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(original, NotePlace.Container(containerId), isCut = false, copySuffix = "(copie)", exits = app.vault.passesOut()))
        val copyIn = app.repository.getNotesDirectlyInContainerFlow(containerId).first().single()
        assertNotEquals(uuidOf(original), copyIn.uuid)
        assertEquals("Claire (copie)", copyIn.title)
        assertNotNull(checkNotNull(app.row(copyIn.id)).sealedHead)
        assertEquals("texte\n![i]($stored)\n", checkNotNull(app.row(original)).content, "the original stays plain")
        assertContentEquals(bytes, File(app.folder, stored).readBytes(), "its plain file stays: the original names it")
        assertContentEquals(bytes, bytesOf(app, stored, coffre.uuid))

        // Out again: a plain copy of the sealed one, its file opened if it was not there
        File(app.folder, stored).delete()
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(copyIn.id, NotePlace.Container(plain), isCut = false, copySuffix = "(copie)", exits = app.vault.passesOut()))
        val copyOut = app.repository.getNotesDirectlyInContainerFlow(plain).first().single { it.title == "Claire (copie) (copie)" }
        assertNotEquals(copyIn.uuid, copyOut.uuid)
        assertNull(checkNotNull(app.row(copyOut.id)).sealedHead)
        assertContentEquals(bytes, File(app.folder, stored).readBytes())
        assertTrue(sealedFile(app, coffre.uuid, stored).exists(), "the sealed original keeps its file")
        assertNotNull(checkNotNull(app.row(copyIn.id)).sealedHead)
    }

    // ---- FOLDERS, AND TWO ENCRYPTED CONTAINERS ----

    // A folder moved in carries every note of it, those of the Corbeille too; moved on into a second
    // encrypted container it is sealed again under that one's key, its files too
    @Test
    fun aFolderMovedInThenToASecondEncryptedContainerCarriesItsNotesTheCorbeillesTooAndItsFiles() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val first = openContainer(name = "Coffre")
        val second = openContainer(name = "Second")
        val firstUuid = checkNotNull(app.database.sealedDao().container(first)).uuid
        val secondUuid = checkNotNull(app.database.sealedDao().container(second)).uuid
        val folderId = app.folder("Dossier $marker", plain)
        val bytes = "pièce $marker".encodeToByteArray()
        val stored = attachment(app, "piece.txt", bytes)
        val live = app.note(NotePlace.Folder(folderId), "Vivante $marker", "texte $marker\n![p]($stored)\n")
        val trashed = app.note(NotePlace.Folder(folderId), "Jetée $marker", "jeté $marker")
        app.repository.deleteNote(trashed)
        val folderUuid = checkNotNull(app.database.sealedDao().folder(folderId)).uuid

        assertEquals(
            BorderCrossing.Crosses(0, 2, null),
            app.repository.crossingOf(RowsPaste(listOf(PastedRow.Folder(folderId)), true, null, first)),
        )
        assertEquals(PasteOutcome.Pasted, app.repository.pasteFolder(folderId, isCut = true, copySuffix = "(copie)", containerId = first, exits = app.vault.passesOut()))
        assertEquals(folderUuid, checkNotNull(app.database.sealedDao().folder(folderId)).uuid)
        assertNotNull(checkNotNull(app.row(trashed)).sealedHead, "a note of the Corbeille follows its folder sealed")
        assertEquals(listOf("Dossier $marker"), app.liveTree().containers.single { it.container.id == first }.folders.map { it.folder.name })
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))

        assertEquals(PasteOutcome.Pasted, app.repository.pasteFolder(folderId, isCut = true, copySuffix = "(copie)", containerId = second, exits = app.vault.passesOut()))
        assertFalse(sealedFile(app, firstUuid, stored).exists())
        assertContentEquals(bytes, bytesOf(app, stored, secondUuid))
        assertEquals("texte $marker\n![p]($stored)\n", app.repository.getNoteById(live).first()?.content)
        app.vault.lock(first)
        assertEquals("jeté $marker", app.vault.openedRowsOf(second)?.second?.single { it.id == trashed }?.content, "sealed under the second key")
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))
    }

    // ---- SEVERAL ROWS, ALL OR NOTHING ----

    // Rows of three kinds, some crossing, one that fails in the middle: nothing moved, nothing half
    // sealed, no file left where it was going; then the same rows go together
    @Test
    fun severalRowsGoAllOrNothingAFailureInTheMiddleLeavesEverythingWhereItWas() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        val coffre = checkNotNull(app.database.sealedDao().container(containerId))
        val folderId = app.folder("Dossier", plain)
        val stored = attachment(app, "a.txt", "fichier $marker".encodeToByteArray())
        val one = app.note(NotePlace.Container(plain), "Une", "texte un $marker\n![a]($stored)\n")
        val two = app.note(NotePlace.Folder(folderId), "Deux", "texte deux $marker")
        val inside = app.note(NotePlace.Container(containerId), "Dedans", "déjà dedans")
        val paste = RowsPaste(listOf(PastedRow.Note(one), PastedRow.Note(inside), PastedRow.Folder(folderId)), true, NotePlace.Container(containerId), containerId)

        var rows = 0
        checkNotNull(app.repository.border).step = { if (it == "row" && ++rows == 2) throw IllegalStateException("a failure in the middle") }
        runCatching { app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()) }.also { assertTrue(it.isFailure) }
        checkNotNull(app.repository.border).step = {}
        assertEquals(plain, checkNotNull(app.row(one)).containerId)
        assertEquals("texte un $marker\n![a]($stored)\n", checkNotNull(app.row(one)).content)
        assertEquals(plain, checkNotNull(app.database.sealedDao().folder(folderId)).containerId)
        assertNull(checkNotNull(app.row(two)).sealedHead)
        assertTrue(File(app.folder, stored).exists())
        assertFalse(sealedFile(app, coffre.uuid, stored).exists(), "the file made for the move is taken back")

        // A row gone in the middle: none of the others moves either
        app.repository.deleteNote(two)
        val gone = RowsPaste(listOf(PastedRow.Note(one), PastedRow.Note(two)), true, NotePlace.Container(containerId), null)
        assertEquals(PasteOutcome.SourceGone, app.repository.pasteAcross(gone, "(copie)", exits = app.vault.passesOut()))
        assertEquals(plain, checkNotNull(app.row(one)).containerId)

        assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()))
        assertEquals(containerId, checkNotNull(app.row(one)).containerId)
        assertEquals(containerId, checkNotNull(app.database.sealedDao().folder(folderId)).containerId)
        assertEquals("Dedans", app.repository.getNoteById(inside).first()?.title)
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))
    }

    // ---- A DRAG BETWEEN TWO ROWS ----

    // Dropped between two rows of an encrypted container, a note lands beside the row the line showed
    @Test
    fun aNoteDroppedBetweenTwoRowsOfAnEncryptedContainerLandsBesideItsNeighbour() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        app.note(NotePlace.Container(containerId), "Première", "un")
        val second = app.note(NotePlace.Container(containerId), "Seconde", "deux")
        val moved = app.note(NotePlace.Container(plain), "Venue", "trois")
        val drop = RowsPaste(
            listOf(PastedRow.Note(moved)), true, NotePlace.Container(containerId), null,
            com.melanoxy.noteelus.core.database.model.ExplorerNeighbour(second, isAfter = false),
        )
        assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(drop, "(copie)", exits = app.vault.passesOut()))
        val branch = app.liveTree().containers.single { it.container.id == containerId }
        assertEquals(listOf("Première", "Venue", "Seconde"), branch.notes.map { it.title })
        assertNotNull(checkNotNull(app.row(moved)).sealedHead)
    }

    // ---- SUPPRIMER WHILE LOCKED ----

    // Supprimer of a locked container (§5): no password, no count; what it holds goes to the
    // Corbeille sealed as it was, its line stays there, « Vider la corbeille » leaves it, and its
    // password brings its notes back, the container with them, still encrypted
    @Test
    fun supprimerOfALockedContainerSendsWhatItHoldsToTheCorbeilleSealedAndItsPasswordBringsItBack() = runBlocking<Unit> {
        val containerId = openContainer()
        val folderId = app.folder("Dossier", containerId)
        val noteId = app.note(NotePlace.Folder(folderId), "Titre $marker", "texte $marker")
        app.vault.lock(containerId)

        app.repository.deleteContainer(containerId)
        assertNotNull(checkNotNull(app.database.sealedDao().container(containerId)).deletedAt)
        assertNotNull(checkNotNull(app.row(noteId)).deletedAt)
        assertNotNull(checkNotNull(app.row(noteId)).sealedHead)
        assertEquals(listOf(containerId), app.repository.getLockedContainersFlow().first().map { it.id })
        assertEquals(emptyList(), app.repository.getTrashFlow().first())
        app.repository.emptyTrash()
        assertNotNull(app.row(noteId), "« Vider la corbeille » leaves a locked container's notes")
        app.checkpoint()
        assertEquals(emptyList(), app.filesHolding(marker))

        app.unlock(containerId)
        assertEquals(listOf("Titre $marker"), app.repository.getTrashFlow().first().map { it.title })
        assertTrue(app.repository.restoreNote(noteId))
        assertNull(checkNotNull(app.row(noteId)).deletedAt)
        assertEquals("texte $marker", app.repository.getNoteById(noteId).first()?.content)
        val container = checkNotNull(app.database.sealedDao().container(containerId))
        assertNull(container.deletedAt, "a restored note brings back its container")
        assertTrue(container.isEncrypted)
    }

    // ---- WHAT IS REFUSED ----

    // A locked target asks for its password first (the explorer does): the border itself moves
    // nothing into it. A Drive conflict of a note going in is settled first: its rows hold both texts
    @Test
    fun aLockedTargetAndADriveConflictMoveNothing() = runBlocking<Unit> {
        val plain = app.container("Travail")
        val containerId = openContainer()
        val coffre = checkNotNull(app.database.sealedDao().container(containerId))
        val noteId = app.note(NotePlace.Container(plain), "Claire", "texte")
        app.vault.lock(containerId)
        val paste = RowsPaste(listOf(PastedRow.Note(noteId)), true, NotePlace.Container(containerId), null)
        assertEquals(BorderCrossing.Locked(coffre), app.repository.crossingOf(paste))
        assertEquals(PasteOutcome.Locked, app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()))
        assertEquals(plain, checkNotNull(app.row(noteId)).containerId)

        app.unlock(containerId)
        app.database.driveDao().upsertConflict(DriveConflictEntity(uuidOf(noteId), "Claire", "ici", false, 0, "drive-1", "r2", "Claire", "là", "c", false, 0))
        assertEquals(PasteOutcome.ConflictsFirst, app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()))
        assertEquals(plain, checkNotNull(app.row(noteId)).containerId)
    }

    @Test
    fun movingOutWithOnlineOnlyAttachmentRefusesWithoutLeavingNoteUnsealed() = runBlocking<Unit> {
        val plain = app.container("Claire")
        val plainFolder = app.folder("Reçus", plain)
        val encrypted = app.container("Coffre")
        val stored = "${java.util.UUID.randomUUID()}.png"
        File(app.folder, stored).writeBytes("secret-bytes".encodeToByteArray())
        val noteId = app.note(NotePlace.Container(encrypted), "Photo", "![img]($stored)")
        app.encrypt(encrypted)
        val encUuid = checkNotNull(app.database.sealedDao().container(encrypted)).uuid
        app.vault.filesDone(encUuid)

        // Evict locally as online-only
        val fileUuid = checkNotNull(uuidPartOf(stored))
        app.files.delete(checkNotNull(app.files.sealedFile(encUuid, stored)))
        app.files.markOnlineOnly(encUuid, listOf(fileUuid))

        val paste = RowsPaste(listOf(PastedRow.Note(noteId)), isCut = true, notePlace = NotePlace.Folder(plainFolder), folderLevel = null)
        assertEquals(PasteOutcome.FilesNotLocal, app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()))
        assertEquals(encrypted, checkNotNull(app.row(noteId)).containerId, "note must remain inside encrypted container")
        assertNotNull(app.row(noteId)?.sealedHead)
    }
}
