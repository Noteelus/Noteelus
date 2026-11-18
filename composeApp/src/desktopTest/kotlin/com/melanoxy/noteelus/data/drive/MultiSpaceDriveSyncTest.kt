package com.melanoxy.noteelus.data.drive

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.di.buildNoteeDatabase
import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class MultiSpaceDriveSyncTest {

    private val primaryDrive = FakeDrive("p").apply {
        accountEmail = "perso@gmail.com"
    }
    private val secondaryDrive = FakeDrive("s").apply {
        accountEmail = "pro@atelier.fr"
        validTokens += "token-pro@atelier.fr"
    }

    private val scopes = mutableListOf<CoroutineScope>()
    private val dbs = mutableListOf<NoteeDatabase>()
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dbs.forEach { it.close() }
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun multiClient(auth: FakeDriveAuth): DriveClient {
        val engine = multiAccountFakeDriveEngine(
            mapOf(
                "token-1" to primaryDrive,
                "token-2" to primaryDrive,
                "token-pro@atelier.fr" to secondaryDrive,
            )
        )
        return DriveClient(driveHttpClient(engine), auth)
    }

    private class MultiDevice(
        val database: NoteeDatabase,
        val auth: FakeDriveAuth,
        val storage: InMemoryFileStorageManager,
        val scope: CoroutineScope,
        val repository: NoteRepositoryImp,
        val multiSync: MultiAccountDriveSync,
    )

    private fun createDevice(
        primarySignedIn: Boolean = true,
        primaryEmail: String = "perso@gmail.com",
        secondaryEmail: String? = "pro@atelier.fr",
    ): MultiDevice {
        val db = inMemoryNoteeDatabase().also { dbs += it }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val auth = FakeDriveAuth(
            token = "token-1",
            startAccount = if (primarySignedIn) DriveAccount.SignedIn(primaryEmail) else DriveAccount.SignedOut,
        ).apply {
            signInEmail = primaryEmail
            if (secondaryEmail != null) {
                putSecondary(secondaryEmail, token = "token-${secondaryEmail.lowercase()}")
            }
        }
        val storage = InMemoryFileStorageManager()
        val repository = NoteRepositoryImp(
            db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
            applicationScope = scope, autosaveDebounceMillis = 60_000, spaceDao = db.spaceDao(),
        )
        val multiSync = MultiAccountDriveSync(
            auth = auth,
            drive = multiClient(auth),
            database = db,
            noteRepository = repository,
            scope = scope,
            filesAfterNotes = false,
            afterAnEdit = 5.seconds,
            every = 5.minutes,
            storage = storage,
            settlesAtUnlock = false,
            readsQuota = false,
        )
        return MultiDevice(db, auth, storage, scope, repository, multiSync)
    }

    private fun writeV10DatabaseFromSchema(databasePath: String) {
        val schema = File("schemas/${NoteeDatabase::class.qualifiedName}/10.json").readText()
        val database = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject
        BundledSQLiteDriver().open(databasePath).use { connection ->
            database.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val tableName = entity.getValue("tableName").jsonPrimitive.content
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    val createSql = it.getValue("createSql").jsonPrimitive.content
                    connection.execSQL(createSql.replace("\${TABLE_NAME}", tableName))
                }
            }
            database.getValue("setupQueries").jsonArray.forEach {
                connection.execSQL(it.jsonPrimitive.content)
            }
            connection.execSQL("PRAGMA user_version = 10")
        }
    }

    @Test
    fun v10DriveRootMigratesTopLevelContainersAndFoldersIntoDefaultSpaceWithoutReuploadingNotes() = runBlocking<Unit> {
        // Phase A: populate primaryDrive in legacy v10 flat layout using an isolated client with 0 Spaces.
        val legacyDb = inMemoryNoteeDatabase()
        val legacyScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val auth = FakeDriveAuth()
        val legacyRepo = NoteRepositoryImp(
            legacyDb.folderDao(), legacyDb.noteDao(), legacyDb.explorerOrderDao(), legacyDb.trashDao(), legacyDb.containerDao(),
            legacyScope, autosaveDebounceMillis = 60_000, spaceDao = null,
        )
        val legacySync = DriveSyncService(
            auth, DriveClient(driveHttpClient(primaryDrive.engine()), auth),
            legacyDb.driveDao(), legacyRepo.noteEditorSession, legacyScope,
            filesAfterNotes = false, settlesAtUnlock = false, readsQuota = false,
        )
        val cId = legacyRepo.createContainer("Travail", ContainerColor.Blue)
        val cfId = legacyRepo.createFolder(FolderEntity(name = "Specs", containerId = cId))
        legacyRepo.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(cfId),
            "Spec 1", "Contenu spec", "u-spec-1",
        )
        val rfId = legacyRepo.createFolder(FolderEntity(name = "Boîte"))
        legacyRepo.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(rfId),
            "Idée 1", "Contenu idée", "u-idee-1",
        )
        legacySync.syncNow()
        assertIs<DriveSyncState.Synced>(legacySync.state.value)

        val lContainers = legacyDb.driveDao().allContainers()
        val lFolders = legacyDb.driveDao().allFolders().sortedBy { it.id }
        val lNotes = legacyDb.containerDao().liveNotesFlow().first().sortedBy { it.id }
        val lRootId = assertNotNull(legacyDb.driveDao().rootFolderId())
        val lCSync = legacyDb.driveDao().containerSyncRows()
        val lFSync = legacyDb.driveDao().folderSyncRows()
        val lNSync = legacyDb.driveDao().noteSyncRows()
        legacyScope.cancel()
        legacyDb.close()

        // Persist the synced state into a real schema-v10 SQLite file on disk.
        val dir = createTempDirectory("v10-upgrade").toFile().also { tempDirs += it }
        val dbPath = File(dir, NOTEE_DATABASE_NAME).path
        writeV10DatabaseFromSchema(dbPath)
        BundledSQLiteDriver().open(dbPath).use { conn ->
            conn.execSQL(
                "INSERT INTO userPreferences (id, noteeIsAlwaysOnTop, isEditorStartInMinimalistMode, isEditorShowLineNumber, " +
                    "grantRecordingPermissionTimeAsked, appVersionCode, textScale, language) VALUES (1, 0, 1, 1, 0, 0, 1.0, 'French')"
            )
            lContainers.forEach { c ->
                conn.execSQL(
                    "INSERT INTO container (id, name, color, updatedInstant, uuid, creationInstant, position, isEncrypted) " +
                        "VALUES (${c.id}, '${c.name}', '${c.color.name}', ${c.updatedInstant.toEpochMilliseconds()}, '${c.uuid}', ${c.creationInstant.toEpochMilliseconds()}, ${c.position}, 0)"
                )
            }
            lFolders.forEach { f ->
                conn.execSQL(
                    "INSERT INTO folder (id, name, updatedInstant, uuid, creationInstant, position, containerId) " +
                        "VALUES (${f.id}, '${f.name}', ${f.updatedInstant.toEpochMilliseconds()}, '${f.uuid}', ${f.creationInstant.toEpochMilliseconds()}, ${f.position}, ${f.containerId ?: "NULL"})"
                )
            }
            lNotes.forEach { n ->
                conn.execSQL(
                    "INSERT INTO note (id, folderId, title, content, creationInstant, updatedInstant, uuid, position, isFavorite, containerId) " +
                        "VALUES (${n.id}, ${n.folderId ?: "NULL"}, '${n.title}', '${n.content}', ${n.creationInstant.toEpochMilliseconds()}, ${n.updatedInstant.toEpochMilliseconds()}, '${n.uuid}', ${n.position}, 0, ${n.containerId ?: "NULL"})"
                )
            }
            conn.execSQL("INSERT INTO driveState (id, rootFolderId) VALUES (1, '$lRootId')")
            lCSync.forEach { cs ->
                conn.execSQL(
                    "INSERT INTO containerSync (uuid, fileId, name, color, deleted) VALUES ('${cs.uuid}', '${cs.fileId}', '${cs.name}', '${cs.color}', ${if (cs.deleted) 1 else 0})"
                )
            }
            lFSync.forEach { fs ->
                val cUuid = fs.containerUuid?.let { "'$it'" } ?: "NULL"
                conn.execSQL(
                    "INSERT INTO folderSync (uuid, fileId, name, deleted, containerUuid) VALUES ('${fs.uuid}', '${fs.fileId}', '${fs.name}', ${if (fs.deleted) 1 else 0}, $cUuid)"
                )
            }
            lNSync.forEach { ns ->
                conn.execSQL(
                    "INSERT INTO noteSync (uuid, fileId, revision, title, content, folderUuid, deleted, version) " +
                        "VALUES ('${ns.uuid}', '${ns.fileId}', '${ns.revision}', '${ns.title}', '${ns.content}', '${ns.folderUuid}', ${if (ns.deleted) 1 else 0}, '${ns.version}')"
                )
            }
        }

        val rootBefore = assertNotNull(primaryDrive.root())
        val containerBefore = primaryDrive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER }
        val rootFolderBefore = primaryDrive.files.values.single {
            it.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER && it.name == "Boîte"
        }
        val notesBefore = primaryDrive.noteFiles().associate { it.appProperties[DRIVE_UUID] to (it.id to it.revision) }
        assertEquals(listOf(rootBefore.id), containerBefore.parents)
        assertEquals(listOf(rootBefore.id), rootFolderBefore.parents)
        assertEquals(2, notesBefore.size)

        // Phase B: upgrade DB with v11 buildNoteeDatabase (MIGRATION_10_11) and run v11 sync.
        val v11Db = Room.databaseBuilder<NoteeDatabase>(name = dbPath).buildNoteeDatabase().also { dbs += it }
        val v11Scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val v11Repo = NoteRepositoryImp(
            v11Db.folderDao(), v11Db.noteDao(), v11Db.explorerOrderDao(), v11Db.trashDao(), v11Db.containerDao(),
            v11Scope, autosaveDebounceMillis = 60_000, spaceDao = v11Db.spaceDao(),
        )
        val v11Sync = DriveSyncService(
            auth, DriveClient(driveHttpClient(primaryDrive.engine()), auth),
            v11Db.driveDao(), v11Repo.noteEditorSession, v11Scope,
            filesAfterNotes = false, settlesAtUnlock = false, readsQuota = false,
        )
        val spacesAfterUpgrade = v11Db.spaceDao().liveSpaces()
        assertEquals(listOf(DEFAULT_SPACE_UUID), spacesAfterUpgrade.map { it.uuid })

        primaryDrive.requests.clear()
        v11Sync.syncNow()
        assertIs<DriveSyncState.Synced>(v11Sync.state.value)

        val spaceFolder = primaryDrive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SPACE && !primaryDrive.isTrashed(it) }
        assertEquals(DEFAULT_SPACE_UUID, spaceFolder.appProperties[DRIVE_UUID])
        assertEquals(listOf(rootBefore.id), spaceFolder.parents)

        // Existing container and root folder kept their Drive IDs and were reparented under the Space folder.
        val containerAfter = primaryDrive.files.getValue(containerBefore.id)
        val rootFolderAfter = primaryDrive.files.getValue(rootFolderBefore.id)
        assertEquals(listOf(spaceFolder.id), containerAfter.parents)
        assertEquals(listOf(spaceFolder.id), rootFolderAfter.parents)

        // Notes were neither re-uploaded nor duplicated.
        val notesAfter = primaryDrive.noteFiles().associate { it.appProperties[DRIVE_UUID] to (it.id to it.revision) }
        assertEquals(notesBefore, notesAfter)
        assertTrue(primaryDrive.requests.none { it.startsWith("POST /upload/") }, "No re-uploads expected: ${primaryDrive.requests}")
        assertEquals("Contenu spec", v11Db.driveDao().note("u-spec-1")?.content)
    }

    @Test
    fun twoSpacesSyncIndependentlyToPrimaryAndSecondaryDriveAccountsWithZeroCrossLeakage() = runBlocking<Unit> {
        val dev = createDevice()
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "Inbox", spaceId = s1))
        dev.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(f1),
            "Courses", "Lait", "u-courses",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Blue, "pro@atelier.fr")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val c2 = dev.repository.createContainer("Clients", ContainerColor.Blue)
        val f2 = dev.repository.createFolder(FolderEntity(name = "Projets", containerId = c2))
        dev.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(f2),
            "Devis ACME", "Chiffrage 42", "u-devis",
        )

        dev.multiSync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)

        // Primary Drive has ONLY Personnel -> Inbox -> Courses
        val pSpaces = primaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SPACE }
        assertEquals(listOf("Personnel"), pSpaces.map { it.name })
        assertEquals(listOf("Inbox"), primaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER }.map { it.name })
        assertEquals(listOf("Courses.md"), primaryDrive.noteFiles().map { it.name })
        assertEquals(emptyList(), primaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER })

        // Secondary Drive has ONLY Travail -> Clients -> Projets -> Devis ACME
        val sSpaces = secondaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SPACE }
        assertEquals(listOf("Travail"), sSpaces.map { it.name })
        assertEquals(listOf("Clients"), secondaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER }.map { it.name })
        assertEquals(listOf("Projets"), secondaryDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER }.map { it.name })
        assertEquals(listOf("Devis ACME.md"), secondaryDrive.noteFiles().map { it.name })
    }

    @Test
    fun secondDeviceSigningIntoSecondaryAccountDiscoversAndMountsRemoteSpaces() = runBlocking<Unit> {
        // Device 1 populates Travail on secondaryDrive.
        val dev1 = createDevice(primarySignedIn = false, secondaryEmail = "pro@atelier.fr")
        val s2 = dev1.repository.createSpace("Travail", AccentColor.Green, "pro@atelier.fr")
        dev1.repository.selectSpace(s2, reopenLastNote = false)
        val c2 = dev1.repository.createContainer("Clients", ContainerColor.Green)
        val f2 = dev1.repository.createFolder(FolderEntity(name = "Contrats", containerId = c2))
        dev1.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(f2),
            "Contrat A", "Clauses", "u-contrat-a",
        )
        dev1.multiSync.syncNow()
        assertIs<DriveSyncState.Synced>(dev1.multiSync.state.value)

        // Device 2 starts fresh (different empty primary DB, only signs into secondary pro@atelier.fr).
        val dev2 = createDevice(primarySignedIn = false, secondaryEmail = "pro@atelier.fr")
        dev2.multiSync.syncNow()
        assertIs<DriveSyncState.Synced>(dev2.multiSync.state.value)

        val discovered = dev2.database.spaceDao().liveSpaces()
        assertEquals(listOf("Travail"), discovered.map { it.name })
        assertEquals(listOf("pro@atelier.fr"), discovered.map { it.driveAccountEmail })
        assertEquals(listOf(AccentColor.Green), discovered.map { it.accentColor })

        val tree = dev2.repository.getSpacesTreeFlow().first()
        val travailBranch = tree.spaces.single { it.space.name == "Travail" }
        assertEquals(listOf("Clients"), travailBranch.tree.containers.map { it.container.name })
        assertEquals(listOf("Contrat A"), travailBranch.tree.containers.single().folders.single().notes.map { it.title })
    }

    @Test
    fun movingNoteWithAttachmentAcrossDriveAccountsUploadsToTargetDeletesFromSourceAndKeepsLocalFile() = runBlocking<Unit> {
        val dev = createDevice()
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "Inbox", spaceId = s1))
        val attachmentName = "11112222-3333-4444-5555-666677778888.png"
        val attachmentBytes = ByteArray(1024) { (it % 251).toByte() }
        dev.storage.saveFileNamed(attachmentName, attachmentBytes)
        val noteId = dev.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(f1),
            "Photo note", "Texte\n\n![photo]($attachmentName)", "u-photo-note",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Violet, "pro@atelier.fr")
        dev.multiSync.syncNow()
        dev.multiSync.syncFilesNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)
        assertEquals(1, primaryDrive.attachmentFiles().size)
        assertEquals(1, primaryDrive.noteFiles().size)
        assertTrue(secondaryDrive.attachmentFiles().isEmpty())

        // Move the note across accounts: Personnel (primaryDrive) -> Travail (secondaryDrive).
        dev.repository.moveNoteToSpace(noteId, s2, "copie")
        dev.multiSync.syncNow()
        dev.multiSync.syncFilesNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)

        // Note moved out of primaryDrive and arrived on secondaryDrive.
        assertTrue(primaryDrive.noteFiles().isEmpty(), "Source note should be deleted on primaryDrive")
        assertEquals(listOf("Photo note.md"), secondaryDrive.noteFiles().map { it.name })

        // Attachment uploaded to secondaryDrive and local copy kept intact on disk.
        val secAtt = secondaryDrive.attachmentFiles().single()
        assertEquals(attachmentName, secAtt.appProperties[DRIVE_STORED_NAME])
        assertContentEquals(attachmentBytes, secAtt.bytes)
        assertTrue(dev.storage.fileExists("${dev.storage.getStoragePath()}/$attachmentName"))

        // Verify sync rows stay isolated by accountKey with no collision.
        assertNull(dev.database.driveDao().noteSyncRow("u-photo-note", ""))
        assertNotNull(dev.database.driveDao().noteSyncRow("u-photo-note", "pro@atelier.fr"))
    }

    @Test
    fun disconnectSecondaryAccountKeepOnDriveVsDeleteOnDrive() = runBlocking<Unit> {
        val dev = createDevice()
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "Inbox", spaceId = s1))
        dev.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Folder(f1),
            "Perso", "home", "u-perso",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Gold, "pro@atelier.fr")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val c2 = dev.repository.createContainer("Clients", ContainerColor.Gold)
        dev.repository.createNote(
            com.melanoxy.noteelus.data.local.domain.model.NotePlace.Container(c2),
            "Devis", "secret pro", "u-devis",
        )

        dev.multiSync.syncNow()
        assertEquals(2, dev.database.spaceDao().liveSpaces().size)
        assertNotNull(secondaryDrive.root())

        // Option 1 (default): clean local removal while keeping everything intact on secondary Drive.
        dev.multiSync.disconnectSecondaryAccount("pro@atelier.fr", deleteOnDrive = false)

        assertEquals(listOf("Personnel"), dev.database.spaceDao().liveSpaces().map { it.name })
        assertEquals(s1, dev.repository.activeSpaceIdFlow.value)
        assertTrue(dev.auth.secondaryAccounts.value.isEmpty())
        assertNull(dev.database.driveDao().note("u-devis"))
        assertNotNull(secondaryDrive.root(), "Remote Noteelus root must stay intact on Drive")
        assertFalse(secondaryDrive.isTrashed(secondaryDrive.noteFiles().single()))

        // Reconnect and recover from secondary Drive, then disconnect WITH deleteOnDrive = true.
        dev.auth.putSecondary("pro@atelier.fr", token = "token-pro@atelier.fr")
        dev.multiSync.syncNow()
        assertEquals(listOf("Personnel", "Travail"), dev.database.spaceDao().liveSpaces().map { it.name })
        assertNotNull(dev.database.driveDao().note("u-devis"))

        dev.multiSync.disconnectSecondaryAccount("pro@atelier.fr", deleteOnDrive = true)

        assertEquals(listOf("Personnel"), dev.database.spaceDao().liveSpaces().map { it.name })
        assertTrue(dev.auth.secondaryAccounts.value.isEmpty())
        assertNull(dev.database.driveDao().note("u-devis"))
        assertNull(secondaryDrive.root(), "Remote Noteelus root must be trashed when deleteOnDrive = true")
    }
}
