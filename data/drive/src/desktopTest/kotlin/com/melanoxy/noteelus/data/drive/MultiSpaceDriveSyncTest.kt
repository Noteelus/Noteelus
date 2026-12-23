package com.melanoxy.noteelus.data.drive

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SPACE
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import com.melanoxy.noteelus.testing.core.multiAccountFakeDriveEngine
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

    @Test
    fun twoSpacesSyncIndependentlyToPrimaryAndSecondaryDriveAccountsWithZeroCrossLeakage() = runBlocking<Unit> {
        val dev = createDevice()
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "Inbox", spaceId = s1))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f1),
            "Courses", "Lait", "u-courses",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Blue, "pro@atelier.fr")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val c2 = dev.repository.createContainer("Clients", ContainerColor.Blue)
        val f2 = dev.repository.createFolder(FolderEntity(name = "Projets", containerId = c2))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f2),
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
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f2),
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
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f1),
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
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f1),
            "Perso", "home", "u-perso",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Gold, "pro@atelier.fr")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val c2 = dev.repository.createContainer("Clients", ContainerColor.Gold)
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Container(c2),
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

    @Test
    fun disconnectPrimaryAccountKeepLocalVsDeleteLocalWorkspace() = runBlocking<Unit> {
        val dev = createDevice()
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "Inbox", spaceId = s1))
        val attName = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.png"
        dev.storage.saveFileNamed(attName, byteArrayOf(1, 2, 3, 4))
        val primaryNoteId = dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f1),
            "Perso", "home\n\n![att]($attName)", "u-perso",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Gold, "pro@atelier.fr")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val c2InS2 = dev.repository.createContainer("ClientsPro", ContainerColor.Blue)
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Container(c2InS2),
            "Devis", "secret pro", "u-devis",
        )
        dev.repository.selectSpace(s1, reopenLastNote = false)

        dev.multiSync.syncNow()
        dev.multiSync.syncFilesNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)
        assertNotNull(primaryDrive.root())
        assertTrue(dev.storage.fileExists("${dev.storage.getStoragePath()}/$attName"))

        // Option 1 (default): sign out primary on this device only while keeping local workspace & Drive intact.
        dev.multiSync.disconnectPrimaryAccount(deleteLocalWorkspace = false, defaultSpaceName = "Personnel")

        assertEquals(DriveAccount.SignedOut, dev.auth.account.value)
        assertNotNull(dev.database.driveDao().note("u-perso"))
        assertEquals(listOf("Personnel", "Travail"), dev.database.spaceDao().liveSpaces().map { it.name })
        assertNotNull(primaryDrive.root())
        assertFalse(primaryDrive.isTrashed(primaryDrive.noteFiles().single()))
        assertEquals(DriveAccount.SignedIn("pro@atelier.fr"), dev.auth.authForSecondary("pro@atelier.fr")?.account?.value)

        // Reconnect primary, open the primary note in editor, then disconnect WITH deleteLocalWorkspace = true.
        dev.auth.signIn()
        dev.multiSync.syncNow()
        dev.repository.noteEditorSession.openNote(primaryNoteId)
        assertEquals(primaryNoteId, dev.repository.noteEditorSession.editorStateFlow.value.noteId)

        dev.multiSync.disconnectPrimaryAccount(deleteLocalWorkspace = true, defaultSpaceName = "Personnel")

        assertEquals(DriveAccount.SignedOut, dev.auth.account.value)
        assertNull(dev.database.driveDao().note("u-perso"))
        assertNull(dev.database.driveDao().noteSyncRow("u-perso", ""))
        assertFalse(dev.storage.fileExists("${dev.storage.getStoragePath()}/$attName"))
        assertEquals(listOf("Travail"), dev.database.spaceDao().liveSpaces().map { it.name })
        assertEquals(s2, dev.repository.activeSpaceIdFlow.value)
        assertNull(dev.repository.noteEditorSession.editorStateFlow.value.noteId)
        assertNotNull(dev.database.driveDao().note("u-devis"), "Secondary Space note must stay intact")
        assertNotNull(primaryDrive.root(), "Primary Noteelus root must stay intact on Drive")
        assertFalse(primaryDrive.isTrashed(primaryDrive.noteFiles().single()))

        // When no other Space remains, wiping primary workspace still leaves one fresh empty default Space
        // and signing back in recovers everything from Drive.
        dev.multiSync.disconnectSecondaryAccount("pro@atelier.fr", deleteOnDrive = false)
        dev.auth.signIn()
        dev.multiSync.syncNow()
        assertNotNull(dev.database.driveDao().note("u-perso"))

        dev.multiSync.disconnectPrimaryAccount(deleteLocalWorkspace = true, defaultSpaceName = "Personnel")
        assertEquals(DriveAccount.SignedOut, dev.auth.account.value)
        assertNull(dev.database.driveDao().note("u-perso"))
        val fallbackSpaces = dev.database.spaceDao().liveSpaces()
        assertEquals(listOf("Personnel"), fallbackSpaces.map { it.name })
        assertEquals(fallbackSpaces.single().id, dev.repository.activeSpaceIdFlow.value)

        // Signing back in restores from Drive.
        dev.auth.signIn()
        dev.multiSync.syncNow()
        assertNotNull(dev.database.driveDao().note("u-perso"))
    }

    @Test
    fun secondaryDefaultSpaceUuidCollisionUsesRemoteUuidWithoutClobberingPrimary() = runBlocking<Unit> {
        // Remote device uses secondaryDrive as its primary account, creating a Drive space with uuid == DEFAULT_SPACE_UUID.
        val remoteDevDb = inMemoryNoteeDatabase().also { dbs += it }
        val remoteScope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val remoteAuth = FakeDriveAuth(token = "token-pro@atelier.fr", startAccount = DriveAccount.SignedIn("pro@atelier.fr")).apply {
            signInEmail = "pro@atelier.fr"
        }
        val remoteRepo = NoteRepositoryImp(
            remoteDevDb.folderDao(), remoteDevDb.noteDao(), remoteDevDb.explorerOrderDao(),
            remoteDevDb.trashDao(), remoteDevDb.containerDao(),
            applicationScope = remoteScope, autosaveDebounceMillis = 60_000, spaceDao = remoteDevDb.spaceDao(),
        )
        val remoteMultiSync = MultiAccountDriveSync(
            auth = remoteAuth,
            drive = DriveClient(driveHttpClient(secondaryDrive.engine()), remoteAuth),
            database = remoteDevDb,
            noteRepository = remoteRepo,
            scope = remoteScope,
            filesAfterNotes = false,
            afterAnEdit = 5.seconds,
            every = 5.minutes,
            storage = InMemoryFileStorageManager(),
            settlesAtUnlock = false,
            readsQuota = false,
        )
        val remoteDefault = remoteRepo.ensureDefaultSpace("Perso Distant").id
        val remoteFolder = remoteRepo.createFolder(FolderEntity(name = "InboxDistant", spaceId = remoteDefault))
        remoteRepo.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(remoteFolder),
            "Remote Default Note", "from secondary remote", "u-remote-def",
        )
        remoteMultiSync.syncNow()
        assertIs<DriveSyncState.Synced>(remoteMultiSync.state.value)

        // Local device already has its own primary DEFAULT_SPACE_UUID space + pro@atelier.fr as secondary account.
        val dev = createDevice()
        val localPrimary = dev.repository.ensureDefaultSpace("Personnel").id
        val localFolder = dev.repository.createFolder(FolderEntity(name = "InboxLocal", spaceId = localPrimary))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(localFolder),
            "Local Primary Note", "from primary local", "u-local-pri",
        )

        dev.multiSync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)

        val spaces = dev.database.spaceDao().liveSpaces()
        assertEquals(2, spaces.size, "Both primary DEFAULT_SPACE_UUID and secondary remote DEFAULT_SPACE_UUID must coexist")
        val primarySpace = spaces.single { it.uuid == DEFAULT_SPACE_UUID }
        assertNull(primarySpace.remoteUuid)
        val secondarySpace = spaces.single { it.remoteUuid == DEFAULT_SPACE_UUID }
        assertEquals("pro@atelier.fr", secondarySpace.driveAccountEmail)
        assertNotNull(dev.database.driveDao().note("u-local-pri"))
        assertNotNull(dev.database.driveDao().note("u-remote-def"))
    }

    @Test
    fun setSpaceDriveAccountDetachesOldSyncRowsAndDisconnectMixedCaseCleansUp() = runBlocking<Unit> {
        val dev = createDevice(secondaryEmail = "Pro@Atelier.FR")
        val s1 = dev.repository.ensureDefaultSpace("Personnel").id
        val f1 = dev.repository.createFolder(FolderEntity(name = "PersoFolder", spaceId = s1))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f1),
            "PersoNote", "stay primary", "u-stay-pri",
        )

        val s2 = dev.repository.createSpace("Travail", AccentColor.Gold, "Pro@Atelier.FR")
        dev.repository.selectSpace(s2, reopenLastNote = false)
        val f2 = dev.repository.createFolder(FolderEntity(name = "ProFolder", spaceId = s2))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f2),
            "ProNote", "move to primary", "u-move-pro",
        )
        dev.repository.selectSpace(s1, reopenLastNote = false)

        dev.multiSync.syncNow()
        assertIs<DriveSyncState.Synced>(dev.multiSync.state.value)
        assertNotNull(dev.database.driveDao().noteSyncRow("u-move-pro", "pro@atelier.fr"))

        // C5: Switching account detaches old Drive sync rows for "u-move-pro" before syncing to primary (null = primary account).
        dev.repository.setSpaceDriveAccount(s2, null)
        assertNull(dev.database.driveDao().noteSyncRow("u-move-pro", "pro@atelier.fr"))

        dev.multiSync.syncNow()
        assertNotNull(dev.database.driveDao().noteSyncRow("u-move-pro", ""))
        assertTrue(primaryDrive.noteFiles().any { it.appProperties[DRIVE_UUID] == "u-move-pro" })

        // H1: Disconnecting with mixed-case email cleans secondary auth & data cleanly without touching primary.
        val s3 = dev.repository.createSpace("ClientX", AccentColor.Gold, "PRO@ATELIER.FR")
        dev.repository.selectSpace(s3, reopenLastNote = false)
        val f3 = dev.repository.createFolder(FolderEntity(name = "ClientFolder", spaceId = s3))
        dev.repository.createNote(
            com.melanoxy.noteelus.core.database.model.NotePlace.Folder(f3),
            "ClientNote", "secondary only", "u-client-only",
        )
        dev.multiSync.syncNow()
        assertNotNull(dev.database.driveDao().note("u-client-only"))

        dev.multiSync.disconnectSecondaryAccount("PRO@ATELIER.FR", deleteOnDrive = false)
        assertTrue(dev.auth.secondaryAccounts.value.isEmpty())
        assertNull(dev.database.driveDao().note("u-client-only"))
        assertNull(dev.database.driveDao().noteSyncRow("u-client-only", "pro@atelier.fr"))
        assertNotNull(dev.database.driveDao().note("u-stay-pri"))
        assertNotNull(dev.database.driveDao().note("u-move-pro"))
    }
}
