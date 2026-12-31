package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.ExplorerNeighbour
import com.melanoxy.noteelus.core.database.model.MoveDirection
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.drive.DRIVE_EXPLORER_ORDER_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_EXPLORER_ORDER
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.testing.core.multiAccountFakeDriveEngine
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.unlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ExplorerOrderSyncTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val extraScopes = mutableListOf<CoroutineScope>()
    private val extraDbs = mutableListOf<NoteeDatabase>()

    @AfterTest
    fun close() {
        a.close()
        b.close()
        extraScopes.forEach { it.cancel() }
        extraDbs.forEach { it.close() }
    }

    private fun orderFiles(targetDrive: FakeDrive = drive) =
        targetDrive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_EXPLORER_ORDER && !targetDrive.isTrashed(it) }

    private suspend fun SyncDevice.writeRequestsOfSync(targetDrive: FakeDrive = drive): List<String> {
        targetDrive.requests.clear()
        synced()
        val indexId = targetDrive.agentFile(DRIVE_KIND_AGENT_INDEX)?.id
        return targetDrive.requests.filter { !it.startsWith("GET") && (indexId == null || !it.endsWith("/$indexId")) }
    }

    private suspend fun SyncDevice.containerNames(): List<String> =
        repository.getNotesTreeFlow().first().containers.map { it.container.name }

    private suspend fun SyncDevice.rootFolderNames(): List<String> =
        repository.getNotesTreeFlow().first().folders.map { it.folder.name }

    private suspend fun SyncDevice.folderNamesIn(containerName: String): List<String> =
        repository.getNotesTreeFlow().first().containers.single { it.container.name == containerName }.folders.map { it.folder.name }

    private suspend fun SyncDevice.directNoteTitlesIn(containerName: String): List<String> =
        repository.getNotesTreeFlow().first().containers.single { it.container.name == containerName }.notes.map { it.title }

    private suspend fun SyncDevice.noteTitlesInFolder(folderName: String): List<String> {
        val tree = repository.getNotesTreeFlow().first()
        val allFolders = tree.folders + tree.containers.flatMap { it.folders }
        return allFolders.single { it.folder.name == folderName }.notes.map { it.title }
    }

    @Test
    fun mergeOrderListHandlesAllThreeWayBranches() {
        // Branch 1: remote reordered, local untouched -> remote order
        assertEquals(
            listOf("b", "c", "a"),
            mergeOrderList(
                local = listOf("a", "b", "c"),
                base = listOf("a", "b", "c"),
                remote = listOf("b", "c", "a"),
            ),
        )
        // Branch 2: local reordered, remote untouched -> local order
        assertEquals(
            listOf("c", "a", "b"),
            mergeOrderList(
                local = listOf("c", "a", "b"),
                base = listOf("a", "b", "c"),
                remote = listOf("a", "b", "c"),
            ),
        )
        // Branch 3: remote reordered base + local appended new item -> remote base order + new item at end
        assertEquals(
            listOf("c", "a", "b", "d"),
            mergeOrderList(
                local = listOf("a", "b", "c", "d"),
                base = listOf("a", "b", "c"),
                remote = listOf("c", "a", "b"),
            ),
        )
        // Branch 3: remote reordered base + local inserted new item right before anchor "b"
        assertEquals(
            listOf("c", "a", "x", "b"),
            mergeOrderList(
                local = listOf("a", "x", "b", "c"),
                base = listOf("a", "b", "c"),
                remote = listOf("c", "a", "b"),
            ),
        )
        // Null base (first sync): remote order first, local-only items appended
        assertEquals(
            listOf("b", "a", "d"),
            mergeOrderList(
                local = listOf("a", "b", "d"),
                base = null,
                remote = listOf("b", "a"),
            ),
        )
        // Branch 4: both reordered base -> local wins
        assertEquals(
            listOf("b", "a", "c"),
            mergeOrderList(
                local = listOf("b", "a", "c"),
                base = listOf("a", "b", "c"),
                remote = listOf("c", "b", "a"),
            ),
        )
    }

    @Test
    fun containersFoldersAndNotesOrderSyncAcrossTwoDevicesAndMoveBesideSibling() = runBlocking<Unit> {
        val c1 = a.container("Alpha", ContainerColor.Blue)
        val c2 = a.container("Beta", ContainerColor.Green)
        val c3 = a.container("Gamma", ContainerColor.Grey)

        val rf1 = a.folder("Root1")
        val rf2 = a.folder("Root2")

        val cf1 = a.folder("Sub1", c1)
        val cf2 = a.folder("Sub2", c1)

        a.note(rf1, "N1", "one")
        a.note(rf1, "N2", "two")
        val n3 = a.note(rf1, "N3", "three")

        a.noteIn(c1, "D1", "direct1")
        val d2 = a.noteIn(c1, "D2", "direct2")

        val targetFolder = a.folder("Target", c2)
        val t1 = a.note(targetFolder, "T1", "t1")
        a.note(targetFolder, "T2", "t2")

        a.synced()
        b.synced()

        assertEquals(listOf("Alpha", "Beta", "Gamma"), b.containerNames())
        assertEquals(listOf("Root1", "Root2"), b.rootFolderNames())
        assertEquals(listOf("Sub1", "Sub2"), b.folderNamesIn("Alpha"))
        assertEquals(listOf("N1", "N2", "N3"), b.noteTitlesInFolder("Root1"))
        assertEquals(listOf("D1", "D2"), b.directNoteTitlesIn("Alpha"))

        // Reorder every level on A
        a.repository.moveContainer(c3, MoveDirection.Up)
        a.repository.moveContainer(c3, MoveDirection.Up) // Gamma, Alpha, Beta
        a.repository.moveFolder(rf2, MoveDirection.Up) // Root2, Root1
        a.repository.moveFolder(cf2, MoveDirection.Up) // Sub2, Sub1
        a.repository.moveNote(n3, MoveDirection.Up) // N1, N3, N2
        a.repository.moveNote(d2, MoveDirection.Up) // D2, D1

        // Sync changes to B
        a.synced()
        val orderFile = orderFiles().single()
        assertEquals(DRIVE_EXPLORER_ORDER_FILE_NAME, orderFile.name)
        b.synced()

        assertEquals(listOf("Gamma", "Alpha", "Beta"), b.containerNames())
        assertEquals(listOf("Root2", "Root1"), b.rootFolderNames())
        assertEquals(listOf("Sub2", "Sub1"), b.folderNamesIn("Alpha"))
        assertEquals(listOf("N1", "N3", "N2"), b.noteTitlesInFolder("Root1"))
        assertEquals(listOf("D2", "D1"), b.directNoteTitlesIn("Alpha"))

        // Zero writes on idle syncs on both sides
        assertTrue(a.writeRequestsOfSync().isEmpty())
        assertTrue(b.writeRequestsOfSync().isEmpty())

        // Move a note beside a specific sibling in another folder on B
        val bN3 = b.note("N3").id
        val bTarget = b.folders().single { it.name == "Target" }.id
        val bT1 = b.note("T1").id
        b.repository.pasteNote(
            noteId = bN3,
            target = NotePlace.Folder(bTarget),
            isCut = true,
            copySuffix = "(copie)",
            beside = ExplorerNeighbour(id = bT1, isAfter = true),
        )
        b.synced()
        a.synced()

        assertEquals(listOf("T1", "N3", "T2"), a.noteTitlesInFolder("Target"))
        assertEquals(listOf("N1", "N2"), a.noteTitlesInFolder("Root1"))
    }

    @Test
    fun spacesOrderSyncsAcrossDevicesAndIsolatesMultiAccountSlots() = runBlocking<Unit> {
        val primaryDrive = FakeDrive("p").apply { accountEmail = "perso@gmail.com" }
        val secondaryDrive = FakeDrive("s").apply {
            accountEmail = "pro@atelier.fr"
            validTokens += "token-pro@atelier.fr"
        }

        fun makeMultiDevice(): Triple<NoteeDatabase, NoteRepositoryImp, MultiAccountDriveSync> {
            val db = inMemoryNoteeDatabase().also { extraDbs += it }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { extraScopes += it }
            val auth = FakeDriveAuth(
                token = "token-1",
                startAccount = DriveAccount.SignedIn("perso@gmail.com"),
            ).apply {
                signInEmail = "perso@gmail.com"
                putSecondary("pro@atelier.fr", token = "token-pro@atelier.fr")
            }
            val client = DriveClient(
                driveHttpClient(
                    multiAccountFakeDriveEngine(
                        mapOf(
                            "token-1" to primaryDrive,
                            "token-2" to primaryDrive,
                            "token-pro@atelier.fr" to secondaryDrive,
                        )
                    )
                ),
                auth,
            )
            val repo = NoteRepositoryImp(
                db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
                applicationScope = scope, autosaveDebounceMillis = 60_000, spaceDao = db.spaceDao(),
            )
            val multiSync = MultiAccountDriveSync(
                auth = auth,
                drive = client,
                database = db,
                noteRepository = repo,
                scope = scope,
                filesAfterNotes = false,
                afterAnEdit = 5.seconds,
                every = 5.minutes,
                storage = InMemoryFileStorageManager(),
                settlesAtUnlock = false,
                readsQuota = false,
            )
            return Triple(db, repo, multiSync)
        }

        val (db1, repo1, sync1) = makeMultiDevice()
        val p1 = repo1.createSpace("Perso1", AccentColor.Coral, null)
        val p2 = repo1.createSpace("Perso2", AccentColor.Blue, null)
        val sec1 = repo1.createSpace("Pro1", AccentColor.Green, "pro@atelier.fr")
        val sec2 = repo1.createSpace("Pro2", AccentColor.Coral, "pro@atelier.fr")
        // Interleave positions on device 1: Perso1(0), Pro1(1), Perso2(2), Pro2(3)
        repo1.reorderSpaces(listOf(p1, sec1, p2, sec2))
        sync1.syncNow()

        val (db2, repo2, sync2) = makeMultiDevice()
        sync2.syncNow()
        assertEquals(listOf("Perso1", "Perso2"), db2.spaceDao().liveSpaces().filter { it.driveAccountEmail == null }.map { it.name })
        assertEquals(listOf("Pro1", "Pro2"), db2.spaceDao().liveSpaces().filter { it.driveAccountEmail == "pro@atelier.fr" }.map { it.name })

        // On device 2, explicitly set interleaved slots: Perso1(0), Pro1(1), Perso2(2), Pro2(3)
        val d2Spaces = db2.spaceDao().liveSpaces().associateBy { it.name }
        repo2.reorderSpaces(listOf(d2Spaces.getValue("Perso1").id, d2Spaces.getValue("Pro1").id, d2Spaces.getValue("Perso2").id, d2Spaces.getValue("Pro2").id))
        sync2.syncNow()

        // On device 1, swap ONLY the primary account's Spaces (Perso2 before Perso1)
        repo1.reorderSpaces(listOf(p2, sec1, p1, sec2))
        sync1.syncNow()

        // Sync device 2: primary Spaces swap within their own slots (0 and 2), secondary slots (1 and 3) untouched!
        sync2.syncNow()
        val after = db2.spaceDao().liveSpaces()
        assertEquals(listOf("Perso2", "Pro1", "Perso1", "Pro2"), after.map { it.name })

        // Verify no secondary Space UUID leaked into primary Drive's explorer-order.json
        val primaryOrderJson = orderFiles(primaryDrive).single().content
        val secondarySpaceUuids = listOf(
            db1.spaceDao().spaceById(sec1)!!.uuid,
            db1.spaceDao().spaceById(sec2)!!.uuid,
        )
        secondarySpaceUuids.forEach { uuid ->
            assertFalse(uuid in primaryOrderJson, "secondary space uuid leaked into primary manifest")
        }
    }

    @Test
    fun encryptedContainerFoldersAndNotesOrderSyncsWhileLockedAndPreservesSealedInvariants() = runBlocking<Unit> {
        val plain = a.container("Plain", ContainerColor.Grey)
        val vaultId = a.container("Vault", ContainerColor.Blue)
        val f1 = a.folder("Secret1", vaultId)
        val f2 = a.folder("Secret2", vaultId)
        a.note(f1, "S1", "one")
        val s2 = a.note(f1, "S2", "two")
        a.noteIn(vaultId, "D1", "direct1")
        val d2 = a.noteIn(vaultId, "D2", "direct2")

        a.synced()
        b.synced()

        a.encrypt(vaultId)
        a.synced()
        b.synced()

        // On A (unlocked), reorder: Vault before Plain, Secret2 before Secret1, S2 before S1, D2 before D1
        a.unlock(vaultId)
        a.repository.moveContainer(vaultId, MoveDirection.Up)
        a.repository.moveFolder(f2, MoveDirection.Up)
        a.repository.moveNote(s2, MoveDirection.Up)
        a.repository.moveNote(d2, MoveDirection.Up)
        a.synced()

        // Ensure explorer-order.json contains ONLY UUIDs and zero plaintext names/titles
        val manifest = orderFiles().single().content
        listOf("Plain", "Vault", "Secret1", "Secret2", "S1", "S2", "D1", "D2").forEach { secret ->
            assertFalse(secret in manifest, "plaintext '$secret' must not appear in explorer-order.json")
        }

        // Sync B while Vault is STILL LOCKED
        val bVaultId = b.containerNamed("Vault").id
        b.synced()
        assertEquals(listOf("Vault", "Plain"), b.containerNames())

        // Unlock Vault on B and verify sealed folder & note order
        b.unlock(bVaultId)
        assertEquals(listOf("Secret2", "Secret1"), b.folderNamesIn("Vault"))
        assertEquals(listOf("S2", "S1"), b.noteTitlesInFolder("Secret1"))
        assertEquals(listOf("D2", "D1"), b.directNoteTitlesIn("Vault"))
    }

    @Test
    fun changesFlowAndHasChangesToPushDetectPositionSwapAndFreezeWritesOneManifest() = runBlocking<Unit> {
        val f = a.folder("Docs")
        val n1 = a.note(f, "Bravo", "1")
        val n2 = a.note(f, "Alpha", "2")
        a.synced()

        // Verify DriveDao.changes() changes when two items swap positions
        val stampBefore = a.dao.changes().first()
        val engine = DriveSyncEngine(
            drive = DriveClient(driveHttpClient(drive.engine()), FakeDriveAuth()),
            dao = a.dao,
            session = a.session,
        )
        assertFalse(engine.hasChangesToPush())

        a.repository.moveNote(n2, MoveDirection.Up)
        val stampAfter = a.dao.changes().first()
        assertNotEquals(stampBefore, stampAfter, "DriveDao.changes() must detect position swap")
        assertTrue(engine.hasChangesToPush(), "hasChangesToPush() must detect order change")

        // Freeze order across multiple items and verify only 1 explorer-order.json write happens
        a.synced() // sync [Alpha, Bravo] so switching to Name and moving produces a new order
        a.database.explorerOrderDao().writeSortMode(SortMode.Name)
        a.repository.moveNote(n1, MoveDirection.Up) // triggers freezeTheOrderShown -> [Bravo, Alpha]
        val writes = a.writeRequestsOfSync()
        val orderFileId = assertNotNull(orderFiles().singleOrNull()?.id)
        assertEquals(listOf("PATCH /upload/drive/v3/files/$orderFileId"), writes)
    }

    @Test
    fun keptOutOfDriveContainerIsExcludedFromExplorerOrderManifest() = runBlocking<Unit> {
        val box = a.container("Vault")
        a.noteIn(box, "N1", "one")
        val other = a.container("Other")
        a.noteIn(other, "O1", "two")
        a.synced()
        b.synced()

        // Both devices encrypt the same container offline -> B becomes keptOutOfDrive
        a.encrypt(box)
        b.encrypt(b.containerNamed("Vault").id)
        a.synced()
        b.synced()

        val vaultUuid = b.containerNamed("Vault").uuid
        val keptOut = b.sync.keptOutOfDrive.value
        assertEquals(listOf("Vault"), keptOut)

        val orderPass = DriveOrderPass(
            drive = DriveClient(driveHttpClient(drive.engine()), FakeDriveAuth()),
            dao = b.dao,
            rawDao = b.dao,
            accountKey = "",
            cacheMutex = kotlinx.coroutines.sync.Mutex(),
        )
        val remote = orderFiles().single().let { f ->
            DriveFile(
                id = f.id,
                name = f.name,
                parents = f.parents.toList(),
                trashed = drive.isTrashed(f),
                revision = f.revision.toString(),
                modifiedTime = f.modifiedTime,
                createdTime = f.createdTime,
                appProperties = f.appProperties.toMap(),
                version = f.version.toString(),
            )
        }
        b.repository.moveContainer(b.containerNamed("Other").id, MoveDirection.Up)
        orderPass.sync(drive.root()!!.id, listOf(remote), DriveSpaceContext.Legacy, keptOutContainers = setOf(vaultUuid))
        val updatedJson = orderFiles().single().content
        assertFalse(vaultUuid in updatedJson, "keptOutOfDrive container uuid must be excluded from explorer-order.json")
        assertFalse(orderPass.hasChangesToPush(keptOutContainers = setOf(vaultUuid)))
    }

    @Test
    fun deduplicatesDuplicateExplorerOrderFilesKeepingNewestOrder() = runBlocking<Unit> {
        val c1 = a.container("Alpha", ContainerColor.Blue)
        val c2 = a.container("Beta", ContainerColor.Green)
        val c3 = a.container("Gamma", ContainerColor.Grey)
        a.synced()
        b.synced()

        // Canonical oldest file holds [Alpha, Beta, Gamma]
        val canonical = orderFiles().single()
        val u1 = a.containerNamed("Alpha").uuid
        val u2 = a.containerNamed("Beta").uuid
        val u3 = a.containerNamed("Gamma").uuid

        // Inject a newer duplicate explorer-order.json holding [Gamma, Alpha, Beta]
        val client = DriveClient(driveHttpClient(drive.engine()), FakeDriveAuth())
        val newerJson = """{"version":1,"spaces":[],"containers":{"root":["$u3","$u1","$u2"]},"rootFolders":{},"containerFolders":{},"folderNotes":{},"containerNotes":{}}"""
        val dup = client.createFile(
            name = DRIVE_EXPLORER_ORDER_FILE_NAME,
            parentId = drive.root()!!.id,
            appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_EXPLORER_ORDER),
            content = newerJson,
            mimeType = "application/json",
        )
        drive.files[dup.id]!!.modifiedTime = canonical.modifiedTime + 5.minutes
        assertEquals(2, orderFiles().size)

        // Device B syncs: must adopt the newer duplicate's order into the canonical file and trash the duplicate
        b.synced()
        assertEquals(listOf("Gamma", "Alpha", "Beta"), b.containerNames())
        assertEquals(1, orderFiles().size)
        assertEquals(canonical.id, orderFiles().single().id)
        assertTrue(drive.isTrashed(drive.files[dup.id]!!), "Duplicate explorer-order.json must be trashed")
        assertEquals(canonical.id, b.dao.explorerOrderSync()?.fileId)
        assertTrue(orderFiles().single().content.contains("""["$u3","$u1","$u2"]"""))
    }
}
