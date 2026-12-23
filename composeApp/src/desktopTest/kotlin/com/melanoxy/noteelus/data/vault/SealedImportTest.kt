package com.melanoxy.noteelus.data.vault

import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.core.crypto.RecoveryKey
import com.melanoxy.noteelus.core.crypto.RecoveryKeyReading
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.notes.vault.SealedImportRefusal
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.data.notes.vault.bytes
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.data.notes.vault.importSealedContainer
import com.melanoxy.noteelus.testing.data.Exported
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.dataFiles
import com.melanoxy.noteelus.testing.data.editedZip
import com.melanoxy.noteelus.testing.data.exportedFrom
import com.melanoxy.noteelus.testing.data.indexOf
import com.melanoxy.noteelus.testing.data.keyFileOfVersion
import com.melanoxy.noteelus.testing.data.snapshot
import com.melanoxy.noteelus.testing.data.zipOfContainer
import com.melanoxy.noteelus.ui.screens.editor.InMemoryBackupFolder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Sink
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

// Importer of an encrypted container's folder (docs/design/encrypted-containers.md, lot K6): the
// container comes back from « Tout exporter » or a backup, locked, and opens with the password it
// had and with its recovery key; what is refused leaves the database and the data folder exactly as
// they were. The zips are made by the real export of a first device and read by a second one
class SealedImportTest {

    private val source = VaultFixture()
    private val target = VaultFixture()
    private val extra = mutableListOf<VaultFixture>()
    private val marker = "ZQX-retour-5521"

    @AfterTest
    fun theRuleHoldsEverywhereAndTheFoldersGo() = runBlocking<Unit> {
        try {
            for (device in listOf(source, target) + extra) assertEquals(emptyList(), device.rowsBreakingTheRule())
        } finally {
            (listOf(source, target) + extra).forEach { it.close() }
        }
    }

    private suspend fun exported(name: String = "Coffre", device: VaultFixture = source): Exported = exportedFrom(device, marker, name)

    private suspend fun VaultFixture.importZip(zip: ByteArray): List<SealedImportOutcome> =
        repository.importSealedFolders(ZipArchive.of(zip).contents().folders)

    private suspend fun VaultFixture.containerByUuid(uuid: String): ContainerEntity = checkNotNull(database.sealedDao().containerByUuid(uuid))

    // Folders by uuid and notes by uuid, opened, the Corbeille left out
    private suspend fun VaultFixture.opened(containerId: Long): Pair<Map<String, List<Any?>>, Map<String, List<Any?>>> {
        val (folders, notes) = checkNotNull(vault.openedRowsOf(containerId))
        return folders.filter { it.deletedAt == null }.associate { it.uuid to listOf(it.name, it.creationInstant, it.updatedInstant) } to
            notes.filter { it.deletedAt == null }.associate { it.uuid to listOf(it.title, it.content, it.creationInstant, it.updatedInstant) }
    }

    // The second device has lived: a plain container, and an encrypted one with a file sealed in it,
    // so that « as it was » covers rows and files
    private suspend fun theTargetHasLived() {
        val plain = target.container("Déjà là")
        target.note(NotePlace.Container(plain), "Une note", "du texte")
        val mine = target.container("Mien")
        val stored = storageFileName("moi.png")
        File(target.folder, stored).writeBytes("à moi".repeat(1_000).encodeToByteArray())
        target.note(NotePlace.Container(mine), "Ma note", "![m]($stored)")
        target.encrypt(mine)
        target.vault.filesDone(checkNotNull(target.database.sealedDao().container(mine)).uuid)
    }

    private suspend fun assertNoContainer(zip: ByteArray) {
        val before = target.snapshot()
        assertEquals(emptyList(), ZipArchive.of(zip).contents().folders.map { it.displayName })
        assertEquals(emptyList(), target.importZip(zip))
        assertEquals(before, target.snapshot())
    }

    private suspend fun assertRefused(zip: ByteArray, reason: SealedImportRefusal, name: String = "Coffre", device: VaultFixture = target) {
        val before = device.snapshot()
        val outcomes = device.importZip(zip)
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Refused(name, reason)), outcomes)
        assertEquals(before, device.snapshot(), "a refused container leaves the database and the data folder as they were")
        assertEquals(emptyList(), device.rowsBreakingTheRule())
    }

    // ---- THE WAY BACK ----

    @Test
    fun anExportThenAnEmptyDatabaseThenAnImportBringsItBackLockedAndOpensWithThePasswordAndTheRecoveryKey() = runBlocking<Unit> {
        val made = exported()
        val original = source.opened(made.containerId)
        assertEquals(3, original.second.size)

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), target.importZip(made.zip))

        // Locked, with its key file, as a container encrypted here and locked would be
        val container = target.containerByUuid(made.containerUuid)
        assertTrue(container.isEncrypted)
        assertEquals("Coffre", container.name)
        assertFalse(target.vault.isOpen(made.containerUuid))
        assertEquals(source.database.sealedDao().keyFile(made.containerUuid), target.database.sealedDao().keyFile(made.containerUuid))
        val branch = target.liveTree().containers.single { it.container.id == container.id }
        assertEquals(0, branch.folders.size + branch.notes.size, "a locked container shows its name and nothing under it")
        // Nothing of what Drive keeps of a container it knew: it is a new one to Drive
        assertEquals(emptyList(), target.database.sealedDao().sealedSyncRows(made.containerUuid))
        assertTrue(target.files.filesAreLeft(made.containerUuid), "it waits for its files like any container that gets sealed notes")

        // The password opens it: every title, text and date as they were, the Corbeille's note not
        target.unlock(container.id)
        assertEquals(original, target.opened(container.id))
        assertEquals(setOf(false), target.database.sealedDao().notesOfContainer(container.id).map { it.isFavorite }.toSet(), "the favourites stay on the first device")
        // Each file, byte for byte
        for ((stored, bytes) in made.files) {
            assertContentEquals(bytes, target.vault.openPicture(target.files.shownPath(made.containerUuid, stored)), stored)
        }

        // And the recovery key, locked again
        assertTrue(target.vault.lock(container.id))
        val read = assertIs<RecoveryKeyReading.Read>(RecoveryKey.read(made.recoveryKey.toCharArray()))
        assertEquals(VaultAnswer.Done, target.vault.unlockWithRecoveryKey(container.id, read.key, "un autre mot de passe".toCharArray()))
        assertEquals(original, target.opened(container.id))
        target.vault.filesDone(made.containerUuid)
        assertFalse(target.files.filesAreLeft(made.containerUuid), "the first unlock's files' job ends the wait")

        // Nothing readable anywhere on the second device
        target.checkpoint()
        assertEquals(emptyList(), target.filesHolding(marker))
        assertEquals(emptyList(), target.filesHolding("Claire"))
    }

    @Test
    fun theBackupsZipComesBackTheSameWayAndThePlainNotesOfTheZipAreTheirOwn() = runBlocking<Unit> {
        val made = exported()
        val preferences = UserPreferencesRepositoryImp(source.database.userPreferencesDao())
        preferences.setAutoBackup(true, "/sauvegardes")
        val folder = InMemoryBackupFolder()
        assertTrue(AutoBackup(preferences, source.repository, folder) { "Sans titre" }.runIfDue())
        val zip = folder.files.values.single()

        val contents = ZipArchive.of(zip).contents()
        assertEquals(listOf("Claire.md"), contents.notes.map { it.path.substringAfterLast('/') }, "the plain note is the zip's; the container's LISEZ-MOI is not a note")
        assertEquals(listOf(SealedImportOutcome.Imported("Coffre")), target.repository.importSealedFolders(contents.folders))
        val id = target.containerByUuid(made.containerUuid).id
        target.unlock(id)
        assertEquals(source.opened(made.containerId), target.opened(id))
    }

    @Test
    fun theFolderIsToldByWhatItHoldsNeverByItsName() = runBlocking<Unit> {
        val made = exported()
        // Another name than the app's, a root folder around it, the resource forks of a Mac beside it, and a
        // plain folder of the zip with a name of the same kind
        val inner = ZipArchive.of(made.zip).entries.filter { !it.isDirectory }.associate { it.path to it.bytes() }
        val entries = inner.map { (path, bytes) -> "Sauvegarde/" + path.replace("Coffre (chiffré)", "Mon coffre").replace("Coffre (encrypted)", "Mon coffre") to bytes } +
            listOf("__MACOSX/Sauvegarde/Mon coffre/._index.json" to ByteArray(10), "Sauvegarde/.DS_Store" to ByteArray(5), "Sauvegarde/Notes (chiffré)/Idée.md" to "une idée".encodeToByteArray())
        val zip = zipOf(entries.map { (path, bytes) -> ZipEntry(path, bytes, Instant.fromEpochSeconds(1_700_000_000)) })
        val contents = ZipArchive.of(zip).contents()
        assertEquals(listOf("Mon coffre"), contents.folders.map { it.displayName })
        assertEquals(listOf("Claire.md", "Idée.md"), contents.notes.map { it.path.substringAfterLast('/') }.sorted())
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), target.repository.importSealedFolders(contents.folders))
    }

    @Test
    fun theContainerComesLastWithItsColourAndItsNotesInTheOrderOfTheIndex() = runBlocking<Unit> {
        val before = target.container("Déjà là")
        val made = exported()
        source.repository.setContainerColor(made.containerId, ContainerColor.Coral)
        target.importZip(zipOf(source.repository.exportAllEntries("Sans titre")))
        val imported = target.containerByUuid(made.containerUuid)
        assertEquals(ContainerColor.Coral, imported.color)
        assertEquals(checkNotNull(target.database.sealedDao().container(before)).position + 1, imported.position)
        val positions = target.database.sealedDao().notesOfContainer(imported.id).groupBy { it.folderId }.values.map { notes -> notes.map { it.position } }
        assertEquals(setOf(listOf(0, 1), listOf(0)), positions.toSet(), "the notes of a folder are 0, 1: the order of the index, which is the order of creation")
    }

    // ---- ALREADY HERE ----

    @Test
    fun aContainerWhoseUuidIsHereIsNotImportedOpenLockedOrInTheCorbeilleAndSaysSo() = runBlocking<Unit> {
        val made = exported()
        assertEquals(listOf(SealedImportOutcome.Imported("Coffre")), target.importZip(made.zip))
        val id = target.containerByUuid(made.containerUuid).id

        suspend fun importedAgain(state: String) {
            // An unlock's files' job removes the mark on its own time: waited for, so that the snapshots compare
            target.vault.filesDone(made.containerUuid)
            val before = target.snapshot()
            assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.AlreadyHere("Coffre")), target.importZip(made.zip))
            assertEquals(before, target.snapshot(), state)
        }
        importedAgain("locked")
        target.unlock(id)
        importedAgain("open")
        assertTrue(target.vault.lock(id))
        target.repository.deleteContainer(id)
        assertNotNull(target.containerByUuid(made.containerUuid).deletedAt)
        importedAgain("in the Corbeille")
        // Deleted for good it is not here: it comes back
        target.database.useWriterConnection { it.usePrepared("DELETE FROM container WHERE id = $id") { statement -> statement.step() } }
        assertEquals(listOf(SealedImportOutcome.Imported("Coffre")), target.importZip(made.zip))
    }

    @Test
    fun aZipWithTwoContainersTakesTheNewOneAndSaysTheOtherIsHere() = runBlocking<Unit> {
        val first = exported("Premier")
        val second = exported("Second", VaultFixture().also { extra += it })
        // One zip of both: the second one's folder, written by another device, joins the first's
        val both = zipOf(
            ZipArchive.of(first.zip).entries.filter { !it.isDirectory }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) } +
                ZipArchive.of(second.zip).entries.filter { !it.isDirectory && "Travail" !in it.path }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) },
        )
        assertEquals(2, ZipArchive.of(both).contents().folders.size)
        assertEquals(listOf(SealedImportOutcome.Imported("Premier")), target.importZip(zipOfContainer(both, first.containerUuid)))
        assertEquals(listOf(SealedImportOutcome.AlreadyHere("Premier"), SealedImportOutcome.Imported("Second")), target.importZip(both))
        assertEquals(listOf("Premier", "Second"), target.liveTree().containers.map { it.container.name }.filter { it in listOf("Premier", "Second") }.sorted())
    }

    // ---- WHAT IS REFUSED ----

    @Test
    fun aFolderWithNoKeyFileOrWithAnotherContainersKeyFileIsRefused() = runBlocking<Unit> {
        val made = exported()
        val other = exported("Autre", VaultFixture().also { extra += it })
        theTargetHasLived()
        val otherKey = checkNotNull(extra.single().database.sealedDao().keyFile(other.containerUuid))
        assertRefused(editedZip(made.zip) { files.remove(keyName) }, SealedImportRefusal.NoKeyFile)
        // Another container's key file named for it: it is not this one's
        assertRefused(editedZip(made.zip) { files.remove(keyName); files["${other.containerUuid}.nkey"] = otherKey.encodeToByteArray() }, SealedImportRefusal.NoKeyFile)
        // Another container's key file under this one's name: it says another container
        assertRefused(editedZip(made.zip) { files[keyName] = otherKey.encodeToByteArray() }, SealedImportRefusal.KeyFileDamaged)
        // A second key file beside the right one
        assertRefused(editedZip(made.zip) { files["${Uuid.random()}.nkey"] = otherKey.encodeToByteArray() }, SealedImportRefusal.Incomplete)
    }

    @Test
    fun aKeyFileWhoseSumIsWrongOrThatIsNotOneIsDamagedAndANewerOneSaysSo() = runBlocking<Unit> {
        val made = exported()
        theTargetHasLived()
        val key = checkNotNull(source.database.sealedDao().keyFile(made.containerUuid))
        assertRefused(editedZip(made.zip) { files[keyName] = key.replaceFirst("\"changed\":", "\"changed\":9").encodeToByteArray() }, SealedImportRefusal.KeyFileDamaged)
        assertRefused(editedZip(made.zip) { files[keyName] = "pas un fichier de clé".encodeToByteArray() }, SealedImportRefusal.KeyFileDamaged)
        assertRefused(editedZip(made.zip) { files[keyName] = ByteArray(0) }, SealedImportRefusal.KeyFileDamaged)
        assertRefused(editedZip(made.zip) { files[keyName] = byteArrayOf(0xC3.toByte(), 0x28) }, SealedImportRefusal.KeyFileDamaged)
        // Newer formats: of the key file, of the index, of a note and of a folder
        assertRefused(editedZip(made.zip) { files[keyName] = keyFileOfVersion(key, 2).encodeToByteArray() }, SealedImportRefusal.NewerFormat)
        assertRefused(editedZip(made.zip) { editIndex { it["v"] = JsonPrimitive(2) } }, SealedImportRefusal.NewerFormat)
        assertRefused(editedZip(made.zip) { files[names(".nnote").first()] = """{"v":2,"head":"AAAA","body":"AAAA"}""".encodeToByteArray() }, SealedImportRefusal.NewerFormat)
        assertRefused(editedZip(made.zip) { files[names(".nfolder").first()] = """{"v":2,"head":"AAAA"}""".encodeToByteArray() }, SealedImportRefusal.NewerFormat)
    }

    @Test
    fun aPieceMissingFromTheIndexOrFromTheFolderOrWithNoUuidForANameIsIncomplete() = runBlocking<Unit> {
        val made = exported()
        theTargetHasLived()
        // On disk, not in the index
        assertRefused(editedZip(made.zip) { editIndex { map -> map["notes"] = JsonArray(map.getValue("notes").jsonArray.drop(1)) } }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { editIndex { map -> map["folders"] = JsonArray(emptyList()) } }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { editIndex { map -> map["files"] = JsonArray(map.getValue("files").jsonArray.drop(1)) } }, SealedImportRefusal.Incomplete)
        // In the index, not on disk
        assertRefused(editedZip(made.zip) { files.remove(names(".nnote").first()) }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files.remove(names(".nfolder").first()) }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files.remove(names(".nfile").last()) }, SealedImportRefusal.Incomplete)
        // Changed by the check of K6: a folder is a container's by its index alone (a plain folder may
        // hold a file named « x.nnote »), so one with no index that reads is not taken for one: nothing
        // of it comes in, nothing is written, and the zip is named among the files not imported
        assertNoContainer(editedZip(made.zip) { files.remove("index.json") })
        // A name that is no uuid, or not the canonical lower-case one
        assertRefused(editedZip(made.zip) { files["notes.nnote"] = files.getValue(names(".nnote").first()) }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files[".nfile"] = files.getValue(names(".nfile").first()) }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) {
            val name = names(".nnote").first()
            val upper = name.removeSuffix(".nnote").uppercase()
            files[upper + ".nnote"] = files.remove(name)!!
            editIndex { map -> map["notes"] = JsonArray(map.getValue("notes").jsonArray.map { note ->
                if (note.jsonObject.getValue("uuid").toString().trim('"') == name.removeSuffix(".nnote")) JsonObject(note.jsonObject + ("uuid" to JsonPrimitive(upper))) else note
            }) }
        }, SealedImportRefusal.Incomplete)
        // A uuid twice in the index; a note in a folder the index does not hold; the container's uuid
        // not the key file's
        assertRefused(editedZip(made.zip) { editIndex { map -> map["notes"] = JsonArray(map.getValue("notes").jsonArray.let { it + it.first() }) } }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) {
            editIndex { map ->
                val notes = map.getValue("notes").jsonArray
                map["notes"] = JsonArray(listOf(JsonObject(mapOf("uuid" to notes.first().jsonObject.getValue("uuid"), "folder" to JsonPrimitive("${Uuid.random()}")))) + notes.drop(1))
            }
        }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { editIndex { it["uuid"] = JsonPrimitive("${Uuid.random()}") } }, SealedImportRefusal.NoKeyFile)
        assertNoContainer(editedZip(made.zip) { files["index.json"] = "{ pas du json".encodeToByteArray() })
    }

    @Test
    fun aPieceThatIsNotAPieceOrIsCutIsRefusedAndWhatWasCopiedBeforeItIsTakenBack() = runBlocking<Unit> {
        val made = exported()
        theTargetHasLived()
        assertRefused(editedZip(made.zip) { files[names(".nnote").first()] = "pas du json".encodeToByteArray() }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files[names(".nnote").first()] = """{"v":1,"head":"","body":""}""".encodeToByteArray() }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files[names(".nfolder").first()] = byteArrayOf(0xC3.toByte(), 0x28) }, SealedImportRefusal.Incomplete)
        // A file too short to hold a header, then one that holds one that is not a sealed file's: found
        // when it is copied, after the first has been
        assertRefused(editedZip(made.zip) { files[names(".nfile").last()] = ByteArray(10) }, SealedImportRefusal.Incomplete)
        assertRefused(editedZip(made.zip) { files[names(".nfile").last()] = ByteArray(200) }, SealedImportRefusal.Incomplete)
        // A byte of the last file changed in the zip itself: its CRC-32 does not hold, found as it is copied
        val last = editedZip(made.zip) { }.let { zip ->
            val entry = ZipArchive.of(zip).entries.filter { it.path.endsWith(".nfile") }.maxBy { it.path }
            val at = indexOf(zip, entry.bytes().copyOf(64))
            assertTrue(at >= 0)
            zip.also { it[at + 30] = (it[at + 30].toInt() xor 1).toByte() }
        }
        assertRefused(last, SealedImportRefusal.Incomplete)
    }

    @Test
    fun aNoteOrAFolderThatIsARowHereInAnotherContainerIsAClashAndNothingIsImported() = runBlocking<Unit> {
        val made = exported()
        theTargetHasLived()
        val noteUuid = ZipArchive.of(made.zip).contents().folders.single().pieces.keys.first { it.endsWith(".nnote") }.removeSuffix(".nnote")
        val folderUuid = ZipArchive.of(made.zip).contents().folders.single().pieces.keys.first { it.endsWith(".nfolder") }.removeSuffix(".nfolder")
        val place = NotePlace.Container(target.container("Autre place"))
        target.repository.createNote(place, "Déjà là", "texte", noteUuid)
        assertRefused(made.zip, SealedImportRefusal.Clash)
        target.database.useWriterConnection { it.usePrepared("DELETE FROM note WHERE uuid = '$noteUuid'") { statement -> statement.step() } }
        target.repository.createFolder(com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(name = "Même", uuid = folderUuid))
        assertRefused(made.zip, SealedImportRefusal.Clash)
    }

    @Test
    fun aTransactionThatFailsInTheMiddleLeavesNothingAndTakesTheFilesBack() = runBlocking<Unit> {
        val made = exported()
        theTargetHasLived()
        // The last row the import writes is refused by the database: the container, its key file, its
        // folder and its first notes are rolled back, the files copied before are deleted
        val index = Json.parseToJsonElement(ZipArchive.of(made.zip).contents().folders.single().pieces.getValue("index.json").bytes().decodeToString()).jsonObject
        val lastInIndex = index.getValue("notes").jsonArray.last().jsonObject.getValue("uuid").jsonPrimitive.content
        target.database.useWriterConnection {
            it.usePrepared("CREATE TRIGGER failingNote BEFORE INSERT ON note WHEN NEW.uuid = '$lastInIndex' BEGIN SELECT RAISE(ABORT, 'boom'); END") { statement -> statement.step() }
        }
        val before = target.snapshot()
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Refused("Coffre", SealedImportRefusal.Failed)), target.importZip(made.zip))
        assertEquals(before, target.snapshot())
        assertFalse(File(target.folder, "sealed/${made.containerUuid}").exists(), "its folder under sealed/ is not left")
        // The trigger gone, the same zip comes in
        target.database.useWriterConnection { it.usePrepared("DROP TRIGGER failingNote") { statement -> statement.step() } }
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), target.importZip(made.zip))
    }

    // The check of K6: a leftover of a cut run where the import writes (a file of that container's
    // uuid, no row) is put back as it was when the transaction is refused, not left written over
    @Test
    fun aRefusalAtTheTransactionPutsBackAFileThatWasThereBefore() = runBlocking<Unit> {
        val made = exported()
        val index = Json.parseToJsonElement(ZipArchive.of(made.zip).contents().folders.single().pieces.getValue("index.json").bytes().decodeToString()).jsonObject
        val fileUuid = index.getValue("files").jsonArray.first().jsonPrimitive.content
        val lastInIndex = index.getValue("notes").jsonArray.last().jsonObject.getValue("uuid").jsonPrimitive.content
        val leftover = File(target.folder, "sealed/${made.containerUuid}/$fileUuid.nfile").apply { parentFile.mkdirs(); writeText("a leftover") }
        target.database.useWriterConnection {
            it.usePrepared("CREATE TRIGGER failingNote BEFORE INSERT ON note WHEN NEW.uuid = '$lastInIndex' BEGIN SELECT RAISE(ABORT, 'boom'); END") { statement -> statement.step() }
        }
        val before = target.snapshot()
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Refused("Coffre", SealedImportRefusal.Failed)), target.importZip(made.zip))
        assertEquals(before, target.snapshot())
        assertEquals("a leftover", leftover.readText())
        target.database.useWriterConnection { it.usePrepared("DROP TRIGGER failingNote") { statement -> statement.step() } }
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), target.importZip(made.zip))
        assertTrue(leftover.readBytes().copyOf(4).decodeToString() == "NEF1", "the zip's file in its place")
        assertEquals(listOf("$fileUuid.nfile"), File(target.folder, "sealed/${made.containerUuid}").list()!!.filter { it.startsWith(fileUuid) }, "nothing put aside is left")
        // A kill after the transaction and before the aside was deleted: the next launch deletes it
        val aside = File(target.folder, "sealed/${made.containerUuid}/$fileUuid.nfile.aside").apply { writeText("a leftover") }
        target.vault.cleanUpFiles()
        assertFalse(aside.exists())
        assertTrue(leftover.exists())
    }

    // The check of K6: how long Importer takes for a big zip of the app's own export, stored as
    // Noteelus writes it and deflated as Finder compresses it. Run only when asked
    // (-PzipTiming=200, in megabytes): it writes that much twice
    @Test
    fun theTimeOfABigImport() = runBlocking<Unit> {
        val megabytes = System.getProperty("noteelus.zipTiming")?.toIntOrNull() ?: return@runBlocking
        val made = exported()
        val all = ZipArchive.of(made.zip).entries.filter { !it.isDirectory }
        val indexPath = all.first { it.path.endsWith("/index.json") }.path
        val dir = indexPath.substringBeforeLast('/')
        val uuids = List(megabytes / 10) { Uuid.random().toString() }
        val index = Json.parseToJsonElement(all.first { it.path == indexPath }.bytes().decodeToString()).jsonObject
        val bigIndex = JsonObject(index + ("files" to JsonArray(index.getValue("files").jsonArray + uuids.map { JsonPrimitive(it) })))
        for (deflate in listOf(false, true)) {
            val device = VaultFixture().also { extra += it }
            val file = File.createTempFile("big", ".zip").apply { deleteOnExit() }
            java.util.zip.ZipOutputStream(file.outputStream().buffered()).use { zip ->
                fun add(path: String, bytes: ByteArray) {
                    val entry = java.util.zip.ZipEntry(path)
                    if (deflate) entry.method = java.util.zip.ZipEntry.DEFLATED
                    else {
                        entry.method = java.util.zip.ZipEntry.STORED
                        entry.size = bytes.size.toLong(); entry.compressedSize = bytes.size.toLong()
                        entry.crc = java.util.zip.CRC32().also { it.update(bytes) }.value
                    }
                    zip.putNextEntry(entry); zip.write(bytes); zip.closeEntry()
                }
                for (entry in all) add(entry.path, if (entry.path == indexPath) Json.encodeToString(JsonObject.serializer(), bigIndex).encodeToByteArray() else entry.bytes())
                val piece = ByteArray(10 shl 20)
                uuids.forEachIndexed { i, uuid ->
                    java.util.Random(i.toLong()).nextBytes(piece)
                    "NEF1".encodeToByteArray().copyInto(piece)
                    add("$dir/$uuid.nfile", piece)
                }
            }
            val start = System.nanoTime()
            val bytes = file.readBytes()
            val read = System.nanoTime()
            val folders = ZipArchive.of(bytes).contents().folders
            val listed = System.nanoTime()
            assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), device.repository.importSealedFolders(folders))
            val imported = System.nanoTime()
            println("ZIP TIMING ${if (deflate) "deflated" else "stored"} ${file.length() shr 20} MB: read ${(read - start) / 1_000_000} ms, listed ${(listed - read) / 1_000_000} ms, imported ${(imported - listed) / 1_000_000} ms")
            file.delete()
        }
    }

    // A disk that is full when the second file is written
    private class FullAtTheSecondFile(delegate: FileSystem) : ForwardingFileSystem(delegate) {
        var sealedFilesStarted = 0
        override fun sink(file: Path, mustCreate: Boolean): Sink {
            if (file.name.endsWith(".nfile.part") && ++sealedFilesStarted == 2) throw IOException("No space left on device")
            return super.sink(file, mustCreate)
        }
    }

    @Test
    fun aDiskThatFillsWhileTheFilesAreCopiedSaysSoAndTakesBackWhatWasWritten() = runBlocking<Unit> {
        val made = exported()
        val full = FullAtTheSecondFile(FileSystem.SYSTEM)
        val tight = VaultFixture(fileSystem = full).also { extra += it }
        val before = tight.snapshot()
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Refused("Coffre", SealedImportRefusal.NoRoom)), tight.importZip(made.zip))
        assertEquals(2, full.sealedFilesStarted)
        assertEquals(before, tight.snapshot())
        assertEquals(emptyList(), tight.dataFiles(), "no start of a file, no mark, no folder is left")
    }

    @Test
    fun aKillAfterTheFilesAreCopiedAndBeforeTheRowsLeavesAFolderTheNextLaunchDeletes() = runBlocking<Unit> {
        val made = exported()
        // What the import has written when the app is killed before its transaction: the mark and the files
        val dir = File(target.folder, "sealed/${made.containerUuid}").apply { mkdirs() }
        File(dir, "files.left").writeBytes(ByteArray(0))
        File(dir, "${Uuid.random()}.nfile").writeBytes(ByteArray(100))
        assertTrue(target.dataFiles().isNotEmpty())
        target.vault.cleanUpFiles()
        assertEquals(emptyList(), target.dataFiles())
    }

    @Test
    fun withNoCipherOnThisSystemNothingIsImportedAndItSaysSo() = runBlocking<Unit> {
        val made = exported()
        val noCipher = ContainerVault(null, target.database, target.scope, target.files)
        val before = target.snapshot()
        val outcomes = ZipArchive.of(made.zip).contents().folders.map { noCipher.importSealedContainer(it) }
        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Refused("Coffre", SealedImportRefusal.Unavailable)), outcomes)
        assertEquals(before, target.snapshot())
    }

    // ---- A ZIP IS UNTRUSTED ----

    @Test
    fun aPieceOfAnotherContainerRenamedIntoThisOneImportsAsBytesAndIsDamagedAtTheUnlockNeverText() = runBlocking<Unit> {
        val made = exported()
        val otherDevice = VaultFixture().also { extra += it }
        val other = exported("Autre", otherDevice)
        val otherNotes = ZipArchive.of(other.zip).contents().folders.single().pieces.filterKeys { it.endsWith(".nnote") }
        val stolen = otherNotes.values.first().bytes()
        val stolenFolder = ZipArchive.of(other.zip).contents().folders.single().pieces.filterKeys { it.endsWith(".nfolder") }.values.single().bytes()
        val inThisOne = ZipArchive.of(made.zip).contents().folders.single().pieces.keys
        val victim = inThisOne.first { it.endsWith(".nnote") }.removeSuffix(".nnote")
        val victimFolder = inThisOne.first { it.endsWith(".nfolder") }.removeSuffix(".nfolder")
        // The other container's note and folder written over this container's: same bytes, other places
        val zip = editedZip(made.zip) {
            files["$victim.nnote"] = stolen
            files["$victimFolder.nfolder"] = stolenFolder
        }

        assertEquals(listOf<SealedImportOutcome>(SealedImportOutcome.Imported("Coffre")), target.importZip(zip))
        val id = target.containerByUuid(made.containerUuid).id
        target.unlock(id)
        val (folders, notes) = target.opened(id)
        // The stolen note is not read: opening needs the container, kind and uuid it was sealed for
        assertTrue(victim !in notes.keys, "the stolen note does not open")
        assertTrue(victimFolder !in folders.keys, "the stolen folder does not open")
        target.liveTree()
        assertTrue(victim in target.vault.damaged.value, "it is told damaged")
        assertEquals(2, notes.size, "the other notes open")
        // And it never becomes the editor's text
        val noteId = checkNotNull(target.database.sealedDao().noteByUuid(victim)).id
        target.session.openNote(noteId)
        assertEquals(null, target.session.editorStateFlow.value.noteId)
    }
}
