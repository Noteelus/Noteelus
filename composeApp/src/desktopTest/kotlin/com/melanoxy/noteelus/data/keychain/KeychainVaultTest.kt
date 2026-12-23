package com.melanoxy.noteelus.data.keychain

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.model.BorderCrossing
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.testing.data.FakeSystemUnlock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.testing.data.FakeClipboard
import com.melanoxy.noteelus.data.notes.vault.KeychainCreation
import com.melanoxy.noteelus.data.notes.vault.KeychainPreparation
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.SystemVaultAnswer
import com.melanoxy.noteelus.testing.data.VAULT_TEST_ITERATIONS
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRuleIn
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KeychainVaultTest {

    @Test
    fun migrationFromV13PreservesExistingRowsAndDefaultsIsKeychainToFalse() = runBlocking<Unit> {
        val dir = createTempDirectory("kc-mig-v13").toFile()
        val dbPath = File(dir, "notee.db").path
        try {
            val schema = RepoPaths.inModule("schemas/${NoteeDatabase::class.qualifiedName}/13.json").readText()
            val dbObj = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject
            BundledSQLiteDriver().open(dbPath).use { conn ->
                dbObj.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                    val tableName = entity.getValue("tableName").jsonPrimitive.content
                    val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                    (listOf(entity) + indices).forEach { item ->
                        val sql = item.getValue("createSql").jsonPrimitive.content
                        conn.execSQL(sql.replace("\${TABLE_NAME}", tableName))
                    }
                }
                dbObj.getValue("setupQueries").jsonArray.forEach {
                    conn.execSQL(it.jsonPrimitive.content)
                }
                conn.execSQL(
                    "INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, spaceId) " +
                        "VALUES (1, 'Notes Perso', 'Blue', 1000, 'c-v13-1', 1000, 0, 0, NULL)"
                )
                conn.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, containerId, waitsForSeal) " +
                        "VALUES (10, NULL, 'Ma note v13', 'Texte conservé', 1000, 1000, 'n-v13-10', 0, 0, 1, 0)"
                )
                conn.execSQL("PRAGMA user_version = 13")
            }

            val migrated = Room.databaseBuilder<NoteeDatabase>(name = dbPath).buildNoteeDatabase()
            try {
                val c = assertNotNull(migrated.sealedDao().container(1L))
                assertEquals("Notes Perso", c.name)
                assertFalse(c.isKeychain)
                assertFalse(c.isEncrypted)
                val note = assertNotNull(migrated.sealedDao().note(10L))
                assertEquals("Ma note v13", note.title)
                assertEquals("Texte conservé", note.content)
            } finally {
                migrated.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sqliteTriggerRefusesPlaintextKeychainContainerInsertOrUpdate() = runBlocking<Unit> {
        val folder = createTempDirectory("kc-trig").toFile()
        val db = Room.databaseBuilder<NoteeDatabase>(name = File(folder, "notee.db").path).buildNoteeDatabase()
        try {
            assertFails {
                db.useWriterConnection { conn ->
                    conn.usePrepared(
                        "INSERT INTO container (name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, isKeychain) " +
                            "VALUES ('Broken', 'Grey', 1, 'bad-uuid', 1, 0, 0, 1)"
                    ) { it.step() }
                }
            }
            db.useWriterConnection { conn ->
                conn.usePrepared(
                    "INSERT INTO container (name, color, updatedInstant, uuid, creationInstant, position, isEncrypted, isKeychain) " +
                        "VALUES ('Valid', 'Grey', 1, 'good-uuid', 1, 0, 1, 1)"
                ) { it.step() }
            }
            assertFails {
                db.useWriterConnection { conn ->
                    conn.usePrepared(
                        "UPDATE container SET isEncrypted = 0 WHERE uuid = 'good-uuid'"
                    ) { it.step() }
                }
            }
        } finally {
            db.close()
            folder.deleteRecursively()
        }
    }

    @Test
    fun prepareCancelLeavesZeroRowsWhileCommitSealsAndProtectsAgainstRemoveEncryption() = runBlocking<Unit> {
        val folder = createTempDirectory("kc-vault").toFile()
        val db = Room.databaseBuilder<NoteeDatabase>(name = File(folder, "notee.db").path).buildNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
        val vault = ContainerVault(
            cipher = ContainerCipher(checkNotNull(platformCipherSuite()), VAULT_TEST_ITERATIONS),
            database = db,
            scope = scope,
            files = SealedFiles(folder.path, okio.FileSystem.SYSTEM),
            settings = InMemoryDeviceSettings(),
            clipboard = FakeClipboard(),
            systemUnlock = system,
            biometricStore = InMemoryLockStore(),
        )
        val repo = NoteRepositoryImp(
            db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
            scope, autosaveDebounceMillis = 60_000, vault = vault,
        )
        val kcRepo = KeychainRepository(vault = vault, noteRepository = repo, nowMillis = { 5_000L })

        try {
            // Preparing and discarding must leave zero rows in SQLite
            val discarded = assertIs<KeychainPreparation.Prepared>(
                vault.prepareKeychainCreation("Annulé", ContainerColor.Blue, null, PASSWORD.toCharArray())
            )
            discarded.creation.discard()
            assertEquals(emptyList(), db.driveDao().allContainers())

            // Committing creates an always-encrypted, already-open Keychain container
            val prepared = assertIs<KeychainPreparation.Prepared>(
                vault.prepareKeychainCreation("Trousseau Principal", ContainerColor.Green, null, PASSWORD.toCharArray())
            )
            val created = assertIs<KeychainCreation.Created>(vault.commitKeychainCreation(prepared.creation))
            val recoveryKey = created.recoveryKey
            val createdContainer = assertNotNull(db.sealedDao().container(created.containerId))

            assertTrue(createdContainer.isKeychain)
            assertTrue(createdContainer.isEncrypted)
            assertTrue(vault.isOpen(createdContainer.uuid))

            // Cannot remove encryption from a Keychain container by any path
            assertEquals(VaultAnswer.NotThere, vault.removeEncryption(createdContainer.id, PASSWORD.toCharArray()))
            assertEquals(VaultAnswer.NotThere, vault.removeEncryptionWithRecoveryKey(createdContainer.id, recoveryKey))
            assertEquals(SystemVaultAnswer.Refused(VaultAnswer.NotThere), vault.removeEncryptionWithSystem(createdContainer.id, "confirm"))
            recoveryKey.wipe()
            val afterRefuse = assertNotNull(db.sealedDao().container(createdContainer.id))
            assertTrue(afterRefuse.isKeychain)
            assertTrue(afterRefuse.isEncrypted)

            // Entry CRUD + password history
            val secretPass1 = "K9!secret-alpha-1"
            val secretPass2 = "M4!secret-beta-2"
            val entryId = assertNotNull(
                kcRepo.saveEntry(
                    containerId = createdContainer.id,
                    entry = KeychainEntry(
                        kind = KeychainEntryKind.LOGIN,
                        title = "GitHub Perso",
                        username = "alice@acme.io",
                        password = secretPass1,
                        urls = listOf("https://github.com/login"),
                        totpSecret = "JBSWY3DPEHPK3PXP",
                    ),
                )
            )
            val updatedId = kcRepo.saveEntry(
                containerId = createdContainer.id,
                existingNoteId = entryId,
                entry = assertNotNull(kcRepo.loadEntry(entryId)).entry.copy(password = secretPass2),
            )
            assertEquals(entryId, updatedId)
            val reloaded = assertNotNull(kcRepo.loadEntry(entryId))
            assertEquals(secretPass2, reloaded.entry.password)
            assertEquals(listOf(secretPass1), reloaded.entry.passwordHistory.map { it.password })

            // Boundary protection: cannot copy/move notes between regular containers and keychains
            val regularId = repo.createContainer("Notes Normales", ContainerColor.Grey)
            val plainNoteId = repo.createNote(NotePlace.Container(regularId), "Note", "clair", kotlin.uuid.Uuid.random().toString(), false)
            val crossingIn = repo.crossingOf(RowsPaste(listOf(PastedRow.Note(plainNoteId)), true, NotePlace.Container(createdContainer.id), null))
            assertIs<BorderCrossing.Refused>(crossingIn)
            assertEquals(PasteOutcome.KeychainBoundary, crossingIn.outcome)

            val crossingOut = repo.crossingOf(RowsPaste(listOf(PastedRow.Note(entryId)), true, NotePlace.Container(regularId), null))
            assertIs<BorderCrossing.Refused>(crossingOut)
            assertEquals(PasteOutcome.KeychainBoundary, crossingOut.outcome)

            // Checkpoint SQLite and verify no plaintext secrets ever hit disk
            db.useWriterConnection { it.usePrepared("PRAGMA wal_checkpoint(PASSIVE)") { st -> st.step() } }
            val needles = listOf(secretPass1, secretPass2, "GitHub Perso")
            val filesWithSecret = folder.walkTopDown().filter { it.isFile }.filter { f ->
                val text = f.readBytes().decodeToString()
                needles.any { text.contains(it) }
            }.toList()
            assertEquals(emptyList(), filesWithSecret)
            assertEquals(emptyList(), rowsBreakingTheRuleIn(db))
        } finally {
            scope.cancel()
            db.close()
            folder.deleteRecursively()
        }
    }

    @Test
    fun keychainContainerAndEntriesSyncEncryptedOverDriveBetweenTwoDevices() = runBlocking<Unit> {
        val drive = FakeDrive()
        val devA = SyncDevice(drive)
        val devB = SyncDevice(drive)
        val secretPwd = "DriveKeychainSecret#99"
        try {
            val vaultA = checkNotNull(devA.vault)
            val prepared = assertIs<KeychainPreparation.Prepared>(
                vaultA.prepareKeychainCreation("Trousseau Pro", ContainerColor.Violet, null, PASSWORD.toCharArray())
            )
            val created = assertIs<KeychainCreation.Created>(vaultA.commitKeychainCreation(prepared.creation))
            created.recoveryKey.wipe()

            val kcRepoA = KeychainRepository(vaultA, devA.repository)
            kcRepoA.saveEntry(
                containerId = created.containerId,
                entry = KeychainEntry(
                    kind = KeychainEntryKind.LOGIN,
                    title = "AWS Console",
                    username = "admin@corp.example",
                    password = secretPwd,
                    urls = listOf("https://console.aws.amazon.com"),
                    totpSecret = "JBSWY3DPEHPK3PXP",
                ),
            )

            devA.synced()
            assertFalse(drive.holds(secretPwd), "Plaintext password must never reach Drive")
            assertFalse(drive.holds("AWS Console"), "Plaintext entry title must never reach Drive")

            devB.synced()
            val kcOnB = devB.containers().single { it.name == "Trousseau Pro" }
            assertTrue(kcOnB.isKeychain)
            assertTrue(kcOnB.isEncrypted)

            val vaultB = checkNotNull(devB.vault)
            assertFalse(vaultB.isOpen(kcOnB.uuid))
            assertEquals(VaultAnswer.Done, vaultB.unlock(kcOnB.id, PASSWORD.toCharArray()))

            val kcRepoB = KeychainRepository(vaultB, devB.repository)
            val syncedEntries = kcRepoB.entriesInContainer(kcOnB.id)
            assertEquals(1, syncedEntries.size)
            assertEquals("AWS Console", syncedEntries.single().entry.title)
            assertEquals(secretPwd, syncedEntries.single().entry.password)
            assertEquals("JBSWY3DPEHPK3PXP", syncedEntries.single().entry.totpSecret)
        } finally {
            devA.close()
            devB.close()
        }
    }
}
