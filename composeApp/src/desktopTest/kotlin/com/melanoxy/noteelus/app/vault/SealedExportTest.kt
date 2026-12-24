package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.core.crypto.KeyFileOpening
import com.melanoxy.noteelus.core.crypto.PieceKind
import com.melanoxy.noteelus.core.crypto.PieceOpening
import com.melanoxy.noteelus.core.crypto.ByteSource
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.data.notes.vault.FolderHead
import com.melanoxy.noteelus.data.notes.vault.NoteHead
import com.melanoxy.noteelus.data.notes.vault.bytes
import com.melanoxy.noteelus.data.notes.vault.folderHeadOf
import com.melanoxy.noteelus.data.notes.vault.noteHeadOf
import com.melanoxy.noteelus.data.notes.vault.sealedPiecesOf
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.indexOf
import com.melanoxy.noteelus.ui.screens.editor.InMemoryBackupFolder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// « Tout exporter » and the daily backup with an encrypted container (docs/design/encrypted-
// containers.md, §5, lot K4): it goes in as it is stored, sealed, whether it is open or locked, and
// nothing of what it holds is readable in the zip. What is written reads back with the password
// alone, from the zip's entries and nothing else, as lot K6 will read it
class SealedExportTest {

    private val app = VaultFixture()
    private val marker = "ZQX-sauvegarde-3391"

    @AfterTest
    fun theRuleHoldsAndTheFolderGoes() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        } finally {
            app.close()
        }
    }

    // Every entry whose path or bytes hold the marker, the zip made of them too
    private fun holding(entries: List<ZipEntry>): List<String> {
        val needles = listOf(marker.encodeToByteArray(), marker.toByteArray(Charsets.UTF_16LE))
        val inEntries = entries.filter { entry -> marker in entry.path || needles.any { indexOf(entry.bytes, it) >= 0 } }.map { it.path }
        val zip = zipOf(entries)
        return inEntries + if (needles.any { indexOf(zip, it) >= 0 }) listOf("the zip") else emptyList()
    }

    @Test
    fun toutExporterAndTheBackupHoldTheEncryptedContainerSealedOpenOrLockedAndItReadsBackWithThePassword() = runBlocking<Unit> {
        val plain = app.container("Travail")
        app.note(NotePlace.Container(plain), "Claire", "un texte clair")
        val containerId = app.container("Coffre")
        val folderId = app.folder("Dossier $marker", containerId)
        val bytes = "image $marker ".repeat(8_000).encodeToByteArray()
        val stored = storageFileName("photo.png")
        File(app.folder, stored).writeBytes(bytes)
        val inFolder = app.note(NotePlace.Folder(folderId), "Titre $marker", "Le texte $marker\n![p]($stored)\n")
        val direct = app.note(NotePlace.Container(containerId), "Directe $marker", "texte direct $marker")
        val trashed = app.note(NotePlace.Container(containerId), "Jetée $marker", "jeté $marker")
        app.repository.deleteNote(trashed)
        app.encrypt(containerId)
        val coffre = checkNotNull(app.database.sealedDao().container(containerId))
        app.vault.filesDone(coffre.uuid)

        for (isLocked in listOf(false, true)) {
            if (isLocked) app.vault.lock(containerId)
            val entries = app.repository.exportAllEntries("Sans titre")
            assertEquals(emptyList(), holding(entries), "locked: $isLocked")
            assertEquals(listOf("un texte clair"), entries.filter { it.path.startsWith("Travail/") }.map { it.bytes.decodeToString() })
            val dir = entries.first { it.path.endsWith(".nkey") }.path.substringBefore('/')
            assertTrue(dir == "Coffre (chiffré)" || dir == "Coffre (encrypted)", dir)
            val names = entries.filter { it.path.startsWith("$dir/") }.map { it.path.substringAfter('/') }.toSet()
            val folderUuid = checkNotNull(app.database.sealedDao().folder(folderId)).uuid
            val noteUuids = listOf(inFolder, direct).map { checkNotNull(app.row(it)).uuid }
            assertEquals(
                setOf("${coffre.uuid}.nkey", "$folderUuid.nfolder", "${stored.substringBefore('.')}.nfile", "index.json") + noteUuids.map { "$it.nnote" },
                names.filter { !it.endsWith(".txt") }.toSet(),
                "the Corbeille is left out, as in the plain export",
            )
            assertEquals(1, names.count { it.endsWith(".txt") }, "its LISEZ-MOI")
            readsBack(entries.filter { it.path.startsWith("$dir/") }, coffre.uuid, bytes)
        }

        // The daily backup is the same zip
        val preferences = UserPreferencesRepositoryImp(app.database.userPreferencesDao())
        preferences.setAutoBackup(true, "/sauvegardes")
        val folder = InMemoryBackupFolder()
        assertTrue(AutoBackup(preferences, app.repository, folder) { "Sans titre" }.runIfDue())
        val zip = folder.files.values.single()
        assertTrue(indexOf(zip, ".nnote".encodeToByteArray()) >= 0)
        assertTrue(indexOf(zip, marker.encodeToByteArray()) < 0)
    }

    // What K6 will do, from the entries alone: the key file opened with the password, every head,
    // every text and every file opened under it
    private fun readsBack(entries: List<ZipEntry>, containerUuid: String, fileBytes: ByteArray) {
        val byName = entries.associateBy { it.path.substringAfter('/') }
        val key = (app.cipher.openKeyFile(byName.getValue("$containerUuid.nkey").bytes.decodeToString(), containerUuid, PASSWORD.toCharArray()) as KeyFileOpening.Opened).key
        val index = Json.parseToJsonElement(byName.getValue("index.json").bytes.decodeToString()).jsonObject
        assertEquals(containerUuid, index.getValue("uuid").jsonPrimitive.content)
        val titles = mutableListOf<String>()
        for ((name, entry) in byName) {
            val uuid = name.substringBefore('.')
            when {
                name.endsWith(".nnote") -> {
                    val (head, body) = checkNotNull(sealedPiecesOf(entry.bytes))
                    val title = checkNotNull(noteHeadOf((app.cipher.open(key, PieceKind.NoteHead, uuid, head) as PieceOpening.Opened).bytes)).title
                    val text = (app.cipher.open(key, PieceKind.NoteBody, uuid, checkNotNull(body)) as PieceOpening.Opened).bytes.decodeToString()
                    assertTrue(marker in text)
                    titles += title
                }
                name.endsWith(".nfolder") -> {
                    val (head, _) = checkNotNull(sealedPiecesOf(entry.bytes))
                    assertEquals("Dossier $marker", checkNotNull(folderHeadOf((app.cipher.open(key, PieceKind.FolderHead, uuid, head) as PieceOpening.Opened).bytes)).name)
                }
                name.endsWith(".nfile") -> {
                    var at = 0
                    val source = ByteSource { buffer, offset, length ->
                        if (at >= entry.bytes.size) -1 else minOf(length, entry.bytes.size - at).also { entry.bytes.copyInto(buffer, offset, at, at + it); at += it }
                    }
                    assertContentEquals(fileBytes, (app.cipher.openFileInMemory(key, uuid, source) as PieceOpening.Opened).bytes)
                }
            }
        }
        assertEquals(setOf("Titre $marker", "Directe $marker"), titles.toSet())
        assertEquals(2, index.getValue("notes").jsonArray.size)
        key.wipe()
    }
}
