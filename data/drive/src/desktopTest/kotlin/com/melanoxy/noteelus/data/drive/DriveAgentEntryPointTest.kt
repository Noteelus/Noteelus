package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.deterministicUuid
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.drive.DRIVE_AGENT_DOC_VERSION
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_GUIDE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INBOX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.testing.core.InMemoryFileStorageManager
import com.melanoxy.noteelus.core.notee.isNoteeUuid
import com.melanoxy.noteelus.core.notee.noteeExportedSchemaOf
import com.melanoxy.noteelus.core.notee.noteeParseProbe
import com.melanoxy.noteelus.testing.core.multiAccountFakeDriveEngine
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.unlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DriveAgentEntryPointTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()
    private val extraScopes = mutableListOf<CoroutineScope>()
    private val extraDbs = mutableListOf<com.melanoxy.noteelus.core.database.NoteeDatabase>()

    private fun device(): SyncDevice = SyncDevice(drive).also { devices += it }

    @AfterTest
    fun close() {
        devices.forEach { it.close() }
        extraScopes.forEach { it.cancel() }
        extraDbs.forEach { it.close() }
        noteeParseProbe = null
    }

    // ---- 1. Pure-Kotlin MD5 & deterministic UUID ----

    @Test
    fun pureKotlinMd5MatchesRfc1321AndJvmMessageDigest() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", md5Hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", md5Hex("abc"))
        assertEquals("f96b697d7cb7938d525a2f31aaf161d0", md5Hex("message digest"))
        assertEquals("c3fcd3d76192e4007dfb496cca67e13b", md5Hex("abcdefghijklmnopqrstuvwxyz"))

        val samples = listOf(
            "a".repeat(55),
            "a".repeat(56),
            "a".repeat(64),
            "a".repeat(128),
            "Été à Paris — 12,50 € 🚀\n---\n::var[Budget]{budget=80}",
        )
        for (sample in samples) {
            val jvmHex = MessageDigest.getInstance("MD5")
                .digest(sample.encodeToByteArray())
                .joinToString("") { "%02x".format(it) }
            assertEquals(jvmHex, md5Hex(sample), "mismatch for length ${sample.length}")
        }

        val u1 = deterministicUuid("noteelus-inbox:file-1:rev-1:0")
        val u2 = deterministicUuid("noteelus-inbox:file-1:rev-1:0")
        val u3 = deterministicUuid("noteelus-inbox:file-1:rev-1:1")
        assertTrue(isNoteeUuid(u1))
        assertEquals(u1, u2)
        assertNotEquals(u1, u3)
    }

    // ---- 2. Notee 1 exported schema extraction ----

    @Test
    fun exportedSchemaExtractsVarAndTableNamesWithoutValuesOrProbe() {
        val text = """
            # Budget

            ::var[Budget (€)]{budget=1250}
            ::var-hide{secret_total=${'$'}{budget - 100}}
            ::note[Other]{other=7c9e6679-7425-40de-944b-e07fc1f90ae7}

            Table: expenses
            | Item | Price (€) | Unit price |
            |------|----------:|-----------:|
            | Bike | 420.00    | 420.00     |

            :::details[More]

            ::var-ro-bool[Done]{is_done=true}

            | Unnamed | Col |
            |---------|-----|
            | a       | b   |

            :::
        """.trimIndent()

        var probeCalls = 0
        noteeParseProbe = { probeCalls++ }
        val schema = noteeExportedSchemaOf(text)
        noteeParseProbe = null

        assertEquals(0, probeCalls, "background schema extraction must not trigger UI parse probe")
        assertEquals(listOf("budget", "secret_total", "is_done"), schema.vars)
        assertEquals(1, schema.tables.size)
        assertEquals("expenses", schema.tables.single().name)
        assertEquals(listOf("item", "price", "unit_price"), schema.tables.single().columns)
    }

    // ---- 3. INBOX.md parser (canonical, batch, YAML fallback, raw fallback, receipts) ----

    @Test
    fun inboxParserHandlesCanonicalMultiNoteAndTolerantFallbacks() {
        // Untouched template -> empty
        assertEquals(emptyList(), parseInboxContent(buildInboxTemplate(emptyList())))

        // Appended multi-note canonical blocks containing --- dividers, fences and :::details
        val appended = buildInboxTemplate(listOf("- 2026-11-23T18:00:00Z | CREATED | Old | Inbox | uuid: u0")) + """
            === NEW NOTE ===
            title: "Architecture"
            space: Work
            container: Projects
            container_color: Blue
            folder: Specs
            === CONTENT ===
            # Architecture

            First part

            ---

            :::details[Details]
            ```kotlin
            val x = 1
            ```
            :::
            === END NOTE ===

            === NEW NOTE ===
            title: Quick Idea
            === CONTENT ===
            Just a raw line without closing marker
        """.trimIndent()

        val parsed = parseInboxContent(appended)
        assertEquals(2, parsed.size)
        assertEquals("Architecture", parsed[0].title)
        assertEquals("Work", parsed[0].space)
        assertEquals("Projects", parsed[0].container)
        assertEquals("Blue", parsed[0].containerColor)
        assertEquals("Specs", parsed[0].folder)
        assertTrue("---" in parsed[0].content)
        assertTrue(":::details[Details]" in parsed[0].content)
        assertEquals("Quick Idea", parsed[1].title)
        assertEquals("Just a raw line without closing marker", parsed[1].content)
        assertEquals(1, extractInboxReceiptLines(appended).size)

        // Tolerant YAML frontmatter fallback (full-file replacement, with --- divider later in body)
        val yaml = """
            ---
            title: Trip Notes
            folder: Travel
            ---
            # Tokyo

            Day 1

            ---

            Day 2
        """.trimIndent()
        val fromYaml = parseInboxContent(yaml)
        assertEquals(1, fromYaml.size)
        assertEquals("Trip Notes", fromYaml[0].title)
        assertEquals("Travel", fromYaml[0].folder)
        assertTrue("Day 1" in fromYaml[0].content && "---" in fromYaml[0].content && "Day 2" in fromYaml[0].content)

        // Tolerant raw Markdown fallback
        val raw = "# Grocery List\n\n- [ ] Milk\n- [ ] Bread"
        val fromRaw = parseInboxContent(raw)
        assertEquals(1, fromRaw.size)
        assertEquals("Grocery List", fromRaw[0].title)
        assertEquals(raw, fromRaw[0].content)
    }

    // ---- 4. Root files creation, idle zero-write & AGENTS.md upgrade preserving user instructions ----

    @Test
    fun syncCreatesThreeRootFilesIsIdleOnSecondSyncAndPreservesUserInstructionsOnUpgrade() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val work = a.folder("Work")
        a.note(
            work,
            "Budget",
            "::var[Limit]{limit=500}\n\nTable: items\n| Label | Cost |\n|---|---:|\n| Train | 80 |\n",
        )
        a.synced()

        val root = assertNotNull(drive.root())
        val guide = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_GUIDE))
        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))
        val index = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INDEX))

        assertEquals(DRIVE_AGENT_GUIDE_NAME, guide.name)
        assertEquals(DRIVE_AGENT_INBOX_NAME, inbox.name)
        assertEquals(DRIVE_AGENT_INDEX_NAME, index.name)
        assertEquals(listOf(root.id), guide.parents)
        assertEquals(listOf(root.id), inbox.parents)
        assertEquals(listOf(root.id), index.parents)

        // Verify AGENTS.md content has clean Notee 1 docs and zero unescaped template artifacts
        assertEquals("2", DRIVE_AGENT_DOC_VERSION_CURRENT)
        assertEquals(DRIVE_AGENT_DOC_VERSION_CURRENT, guide.appProperties[DRIVE_AGENT_DOC_VERSION])
        assertTrue("INBOX.md" in guide.content)
        assertTrue("INDEX.md" in guide.content)
        assertTrue("Attachments/" in guide.content)
        assertTrue("map-3d" in guide.content)
        assertTrue("::note[" in guide.content)
        assertTrue("\\\$US" in guide.content)
        assertTrue("base_hash" in guide.content)
        assertTrue("base_modified" in guide.content)
        assertTrue("Read-Before-Write" in guide.content)
        assertFalse("\${'$'}" in guide.content)

        // Verify INDEX.md includes note title, uuid, drive_id, md5, vars, and tables (without field values!)
        val budgetNote = a.note("Budget")
        val budgetDriveFile = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == budgetNote.uuid }
        assertTrue("Budget" in index.content)
        assertTrue("uuid: ${budgetNote.uuid}" in index.content)
        assertTrue("drive_id: ${budgetDriveFile.id}" in index.content)
        assertTrue("md5: ${md5Hex(budgetNote.content)}" in index.content)
        assertTrue("vars: limit" in index.content)
        assertTrue("tables: items(label, cost)" in index.content)
        assertFalse("500" in index.content, "field value must not leak into INDEX.md")

        // Second device syncs and then both sync idle -> ZERO write requests!
        b.synced()
        drive.requests.clear()
        a.synced()
        b.synced()
        assertTrue(drive.requests.all { it.startsWith("GET") }, "expected idle syncs to write nothing: ${drive.requests}")

        // Simulate user adding personal instructions inside AGENTS.md, then bumping docVersion
        val customNote = "## Personal Instructions\nAlways write in French and file recipes under Home/Recipes."
        val withCustom = guide.content.replace(
            Regex("$AGENT_USER_SECTION_START[\\s\\S]*?$AGENT_USER_SECTION_END"),
            "$AGENT_USER_SECTION_START\n$customNote\n$AGENT_USER_SECTION_END",
        )
        drive.editExternally(guide, withCustom)
        guide.appProperties[DRIVE_AGENT_DOC_VERSION] = "0"

        a.synced()
        assertEquals(DRIVE_AGENT_DOC_VERSION_CURRENT, guide.appProperties[DRIVE_AGENT_DOC_VERSION])
        assertTrue("Always write in French and file recipes under Home/Recipes." in guide.content)
        assertTrue("# Noteelus — AI Agent Guide" in guide.content)
    }

    // ---- 5. End-to-end AI note creation via INBOX.md (single, batch, routing, auto-creation, dedup) ----

    @Test
    fun aiCreatesNotesViaInboxWithRoutingAutoCreationDedupAndReceiptLog() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val existingFolder = a.folder("Ideas")
        a.note(existingFolder, "Plan", "existing plan")
        a.synced()
        b.synced()

        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))
        drive.editExternally(
            inbox,
            inbox.content + """
                === NEW NOTE ===
                title: Quick Capture
                === CONTENT ===
                # Quick Capture

                Captured by AI into default Inbox.
                === END NOTE ===

                === NEW NOTE ===
                title: Roadmap
                container: Projects
                container_color: Blue
                folder: Alpha
                === CONTENT ===
                ::var[Sprint]{sprint=12}

                - [ ] Ship AI Drive entry point
                === END NOTE ===

                === NEW NOTE ===
                title: Direct Container Note
                container: Projects
                === CONTENT ===
                Lives directly inside Projects container.
                === END NOTE ===

                === NEW NOTE ===
                title: Plan
                folder: Ideas
                === CONTENT ===
                Duplicate title must not overwrite existing Plan.
                === END NOTE ===
            """.trimIndent(),
        )

        a.synced()

        // Existing note untouched; 4 new notes created cleanly
        assertEquals("existing plan", a.note("Plan").content)
        val plan2 = a.note("Plan (2)")
        assertEquals("Duplicate title must not overwrite existing Plan.", plan2.content)
        assertEquals(existingFolder, plan2.folderId)

        val quick = a.note("Quick Capture")
        assertEquals(DRIVE_AGENT_DEFAULT_FOLDER, a.folders().single { it.id == quick.folderId }.name)

        val projects = a.containers().single { it.name == "Projects" }
        assertEquals(ContainerColor.Blue, projects.color)
        val alpha = a.folders().single { it.name == "Alpha" && it.containerId == projects.id }
        assertEquals(alpha.id, a.note("Roadmap").folderId)
        val direct = a.note("Direct Container Note")
        assertNull(direct.folderId)
        assertEquals(projects.id, direct.containerId)

        // INBOX.md was reset with CREATED receipts containing uuid and drive_id
        assertEquals(emptyList(), parseInboxContent(inbox.content))
        val receipts = extractInboxReceiptLines(inbox.content)
        assertEquals(4, receipts.size)
        assertTrue(receipts.all { "| CREATED |" in it && "| uuid: " in it && "| drive_id: " in it }, receipts.toString())

        // INDEX.md immediately includes all new notes and schemas
        val index = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INDEX))
        assertTrue("Quick Capture" in index.content)
        assertTrue("Roadmap" in index.content && "vars: sprint" in index.content)
        assertTrue("Direct Container Note" in index.content)
        assertTrue("Plan (2)" in index.content)

        // Device B pulls all 4 notes and makes zero writes afterwards
        b.synced()
        assertEquals(5, b.liveNotes().size)
        assertEquals("Duplicate title must not overwrite existing Plan.", b.note("Plan (2)").content)
        assertEquals(ContainerColor.Blue, b.containers().single { it.name == "Projects" }.color)

        drive.requests.clear()
        a.synced()
        b.synced()
        assertTrue(drive.requests.all { it.startsWith("GET") }, drive.requests.toString())
    }

    // ---- 6. Encrypted container strict isolation & refusal ----

    @Test
    fun encryptedContainersNeverLeakToIndexAndRefuseInboxWrites() = runBlocking<Unit> {
        val a = device()
        val coffre = a.container("Coffre", ContainerColor.Coral)
        val secretFolder = a.folder("SecretFolder", coffre)
        val secretNoteId = a.note(
            secretFolder,
            "SecretTitle",
            "::var[Pin]{secret_pin=9999}\n\nTable: secret_tbl\n| Key |\n|---|\n| alpha |\n",
        )
        val secretNoteUuid = a.note("SecretTitle").uuid
        a.encrypt(coffre)
        a.synced()

        // INDEX.md shows container name & encrypted marker, NEVER any folder/note/var/table/uuid inside
        val index = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INDEX))
        assertTrue("Container: Coffre [color: Coral] [encrypted — do not modify]" in index.content, index.content)
        assertEquals(emptyList(), drive.holding("SecretFolder"))
        assertEquals(emptyList(), drive.holding("SecretTitle"))
        assertEquals(emptyList(), drive.holding("secret_pin"))
        assertEquals(emptyList(), drive.holding("secret_tbl"))
        assertFalse(secretNoteUuid in index.content)

        // AI attempts to write into Coffre AND to update secretNoteUuid via INBOX.md
        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                title: Attempted Inside Vault
                container: Coffre
                folder: SecretFolder
                === CONTENT ===
                Should be rerouted to plain Inbox.
                === END NOTE ===

                === NEW NOTE ===
                title: Hacked
                uuid: $secretNoteUuid
                === CONTENT ===
                Must be rejected.
                === END NOTE ===
            """.trimIndent(),
        )

        a.synced()

        // First entry safely rerouted to plain Inbox with warning; second entry rejected with ERROR
        val rerouted = a.note("Attempted Inside Vault")
        assertNull(rerouted.containerId)
        assertEquals(DRIVE_AGENT_DEFAULT_FOLDER, a.folders().single { it.id == rerouted.folderId }.name)
        val receipts = extractInboxReceiptLines(inbox.content)
        assertTrue(receipts.any { "Attempted Inside Vault" in it && "| CREATED |" in it && "Encrypted container 'Coffre'" in it }, receipts.toString())
        assertTrue(receipts.any { secretNoteUuid in it && "| ERROR |" in it }, receipts.toString())

        // Encrypted container still untouched with its original note intact
        a.unlock(coffre)
        assertEquals("SecretTitle", a.texts(coffre).getValue(secretNoteUuid).first)
        assertEquals(1, a.texts(coffre).size)
        assertNotNull(secretNoteId)
    }

    // ---- 7. Updating existing note via INBOX.md (uuid:) — clean & conflict routing ----

    @Test
    fun inboxUuidUpdateAppliesCleanlyAndRoutesConcurrentEditsThroughDriveConflict() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val work = a.folder("Work")
        val idA = a.note(work, "Spec", "line 1\ninitial\nline 3")
        a.synced()
        b.synced()
        val noteUuid = a.note("Spec").uuid

        // Clean update while open in editor -> updates live editor as 1 undo step
        a.session.openNote(idA)
        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: $noteUuid
                === CONTENT ===
                line 1
                updated by AI
                line 3
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        assertEquals("line 1\nupdated by AI\nline 3", a.note("Spec").content)
        assertEquals("line 1\nupdated by AI\nline 3", a.session.editorStateFlow.value.textFieldValue.text)
        assertTrue(extractInboxReceiptLines(inbox.content).first().contains("| UPDATED |"))
        b.synced()
        assertEquals("line 1\nupdated by AI\nline 3", b.note("Spec").content)

        // Concurrent local edit + INBOX.md uuid: update -> DriveConflict!
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = "line 1\nlocal user edit\nline 3") }
        a.session.flush()
        Thread.sleep(5)
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: $noteUuid
                === CONTENT ===
                line 1
                ai competing edit
                line 3
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        assertEquals(1, a.conflicts().size)
        val conflict = a.conflicts().single()
        assertEquals("line 1\nlocal user edit\nline 3", conflict.thisDevice.text)
        assertEquals("line 1\nai competing edit\nline 3", conflict.drive.text)
        assertTrue(extractInboxReceiptLines(inbox.content).first().contains("| CONFLICT |"))

        // Resolving with MostRecent picks the newer AI version cleanly on both devices!
        a.sync.resolve(conflict, ConflictChoice.MostRecent)
        assertTrue(a.conflicts().isEmpty())
        assertEquals("line 1\nai competing edit\nline 3", a.note("Spec").content)
        b.synced()
        assertEquals("line 1\nai competing edit\nline 3", b.note("Spec").content)
    }

    // ---- 8. Direct external edit of existing .md note fixes editedAt for MostRecent ----

    @Test
    fun directExternalEditOnDriveUpdatesEditedAtForMostRecentConflictResolution() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val work = a.folder("Work")
        val idA = a.note(work, "Plan", "v1")
        a.synced()
        b.synced()
        val idB = b.note("Plan").id

        // Local edit on B at t2
        Thread.sleep(10)
        b.edit(idB, "edited locally on B")

        // External AI edits Plan.md directly on Drive at t3 > t2 WITHOUT modifying appProperties[NOTE_EDITED_AT]
        Thread.sleep(10)
        val remoteFile = drive.noteFiles().single { it.name == "Plan.md" }
        val oldAppEditedAt = remoteFile.appProperties[NOTE_EDITED_AT]
        drive.editExternally(remoteFile, "edited directly by AI on Drive")
        assertEquals(oldAppEditedAt, remoteFile.appProperties[NOTE_EDITED_AT], "external MCP cannot edit private appProperties")

        b.synced()
        val conflict = b.conflicts().single()
        assertTrue(
            checkNotNull(conflict.drive.changedAt) > checkNotNull(conflict.thisDevice.changedAt),
            "drive.changedAt (${conflict.drive.changedAt}) must reflect newer external modifiedTime over local (${conflict.thisDevice.changedAt})",
        )

        b.sync.resolve(conflict, ConflictChoice.MostRecent)
        assertEquals("edited directly by AI on Drive", b.note("Plan").content)
        a.synced()
        assertEquals("edited directly by AI on Drive", a.note("Plan").content)
        assertNotNull(idA)
    }

    // ---- 9. Concurrency & network-cut idempotency on INBOX.md ----

    @Test
    fun inboxNetworkCutAndConcurrentAiWriteNeverDuplicateOrLoseNotes() = runBlocking<Unit> {
        val a = device()
        a.synced()
        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))

        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                title: First Batch
                === CONTENT ===
                Body 1
                === END NOTE ===

                === NEW NOTE ===
                title: Second Batch
                === CONTENT ===
                Body 2
                === END NOTE ===
            """.trimIndent(),
        )

        // Cut the network right after the first note POST upload, BEFORE Second Batch or INBOX reset
        var notePosts = 0
        drive.beforeAnswer = { method, path ->
            if (method == "POST" && path.startsWith("/upload/drive/v3/files") && ++notePosts == 1) {
                drive.requestsBeforeCut = 1 // let First Batch succeed, then cut before Second Batch
            }
        }
        a.syncNow()
        drive.beforeAnswer = null
        drive.requestsBeforeCut = null
        drive.offline = false

        // Next sync must finish Second Batch and reset INBOX.md WITHOUT duplicating First Batch!
        a.synced()
        assertEquals(listOf("First Batch", "Second Batch"), a.liveNotes().map { it.title }.sorted())
        assertEquals(2, drive.noteFiles().size)
        assertEquals(emptyList(), parseInboxContent(inbox.content))

        // Concurrent AI write arriving mid-sync before INBOX reset must NOT be wiped!
        drive.editExternally(inbox, "# Third Note\nFrom write 1")
        var injected = false
        drive.beforeAnswer = { method, path ->
            if (!injected && method == "POST" && path.startsWith("/upload/drive/v3/files")) {
                injected = true
                // AI writes a brand-new note into INBOX.md right after Noteelus uploaded Third Note
                drive.editExternally(inbox, "# Fourth Note\nFrom concurrent write 2")
            }
        }
        a.synced()
        drive.beforeAnswer = null

        // Third Note was imported, AND INBOX.md still holds Fourth Note (not overwritten!)
        assertEquals(1, a.liveNotes().count { it.title == "Third Note" })
        assertTrue("Fourth Note" in inbox.content, "concurrent AI write must not be wiped")

        // Next sync imports Fourth Note and resets INBOX.md cleanly
        a.synced()
        assertEquals(listOf("First Batch", "Fourth Note", "Second Batch", "Third Note"), a.liveNotes().map { it.title }.sorted())
        assertEquals(emptyList(), parseInboxContent(inbox.content))
    }

    // ---- 10. Multi-account Spaces strict isolation ----

    @Test
    fun multiAccountSpacesEachGetIsolatedAgentFilesAndInboxRouting() = runBlocking<Unit> {
        val primaryDrive = FakeDrive("p").apply { accountEmail = "perso@gmail.com" }
        val secondaryDrive = FakeDrive("s").apply {
            accountEmail = "pro@atelier.fr"
            validTokens += "token-pro@atelier.fr"
        }

        val db = inMemoryNoteeDatabase().also { extraDbs += it }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { extraScopes += it }
        val auth = FakeDriveAuth(token = "token-1", startAccount = DriveAccount.SignedIn("perso@gmail.com"))
        auth.putSecondary("pro@atelier.fr", token = "token-pro@atelier.fr")
        val storage = InMemoryFileStorageManager()
        val repo = NoteRepositoryImp(
            db.folderDao(), db.noteDao(), db.explorerOrderDao(), db.trashDao(), db.containerDao(),
            scope, autosaveDebounceMillis = 60_000, spaceDao = db.spaceDao(),
        )
        val engine = multiAccountFakeDriveEngine(
            mapOf("token-1" to primaryDrive, "token-pro@atelier.fr" to secondaryDrive)
        )
        val client = DriveClient(driveHttpClient(engine), auth)
        val multiSync = MultiAccountDriveSync(
            auth = auth,
            drive = client,
            database = db,
            noteRepository = repo,
            scope = scope,
            storage = storage,
            filesAfterNotes = false,
            readsQuota = false,
        )

        val personalSpace = repo.ensureDefaultSpace("Personal")
        val workSpaceId = repo.createSpace("Work", AccentColor.Blue, "pro@atelier.fr")
        val pFolder = repo.createFolder(FolderEntity(name = "Home", spaceId = personalSpace.id))
        val wFolder = repo.createFolder(FolderEntity(name = "Clients", spaceId = workSpaceId))
        repo.createNote(com.melanoxy.noteelus.core.database.model.NotePlace.Folder(pFolder), "Personal Note", "private home", kotlin.uuid.Uuid.random().toString())
        repo.createNote(com.melanoxy.noteelus.core.database.model.NotePlace.Folder(wFolder), "Client Brief", "work brief", kotlin.uuid.Uuid.random().toString())

        multiSync.syncNow()

        // Both Drives automatically have their own AGENTS.md, INBOX.md, INDEX.md
        val pIndex = assertNotNull(primaryDrive.agentFile(DRIVE_KIND_AGENT_INDEX))
        val sIndex = assertNotNull(secondaryDrive.agentFile(DRIVE_KIND_AGENT_INDEX))
        assertNotNull(primaryDrive.agentFile(DRIVE_KIND_AGENT_GUIDE))
        assertNotNull(secondaryDrive.agentFile(DRIVE_KIND_AGENT_GUIDE))
        val pInbox = assertNotNull(primaryDrive.agentFile(DRIVE_KIND_AGENT_INBOX))
        val sInbox = assertNotNull(secondaryDrive.agentFile(DRIVE_KIND_AGENT_INBOX))

        // Zero cross-account leakage in INDEX.md
        assertTrue("Personal Note" in pIndex.content && "Space: Personal" in pIndex.content)
        assertFalse("Client Brief" in pIndex.content || "Space: Work" in pIndex.content || "pro@atelier.fr" in pIndex.content)
        assertTrue("Client Brief" in sIndex.content && "Space: Work" in sIndex.content)
        assertFalse("Personal Note" in sIndex.content || "Space: Personal" in sIndex.content)

        // Drop a note in secondary INBOX.md + try to update primary's note UUID from secondary INBOX.md
        val personalNoteUuid = db.driveDao().allNotesForAccount("").single { it.title == "Personal Note" }.uuid
        secondaryDrive.editExternally(
            sInbox,
            """
                === NEW NOTE ===
                title: Q4 Strategy
                space: Work
                folder: Clients
                === CONTENT ===
                Secondary account AI note.
                === END NOTE ===

                === NEW NOTE ===
                title: Cross Account Attempt
                uuid: $personalNoteUuid
                === CONTENT ===
                Must be blocked across accounts.
                === END NOTE ===
            """.trimIndent(),
        )
        primaryDrive.editExternally(pInbox, "# Grocery\nEggs")

        multiSync.syncNow()

        // Q4 Strategy landed strictly in Work/Clients on secondary; Grocery landed in Personal/Inbox on primary
        val primaryNotes = db.driveDao().allNotesForAccount("").map { it.title }.sorted()
        val secondaryNotes = db.driveDao().allNotesForAccount("pro@atelier.fr").map { it.title }.sorted()
        assertEquals(listOf("Grocery", "Personal Note"), primaryNotes)
        assertEquals(listOf("Client Brief", "Q4 Strategy"), secondaryNotes)
        // Cross-account UUID update was blocked and Personal Note stayed untouched
        assertEquals("private home", db.driveDao().allNotesForAccount("").single { it.title == "Personal Note" }.content)
        assertTrue(extractInboxReceiptLines(sInbox.content).any { personalNoteUuid in it && "| ERROR |" in it })
    }

    // ---- 11. Optimistic concurrency in INBOX.md (base_hash / base_modified) ----

    @Test
    fun inboxBaseHashAndBaseModifiedRouteStaleUpdatesToConflictWithoutOverwritingDrive() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val work = a.folder("Work")
        val idA = a.note(work, "Backlog", "v1 initial")
        a.synced()
        b.synced()

        val uuid = a.note("Backlog").uuid
        val v1Hash = md5Hex("v1 initial")
        val inbox = assertNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))

        // Matching base_hash applies cleanly and records an INBOX_UPDATE snapshot
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: $uuid
                base_hash: $v1Hash
                === CONTENT ===
                v2 from AI
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        assertEquals("v2 from AI", a.note("Backlog").content)
        assertTrue(extractInboxReceiptLines(inbox.content).first().contains("| UPDATED |"))
        val snapshots = a.versionHistory.snapshotsFor(uuid)
        assertEquals("v1 initial", snapshots.first().content)
        assertEquals(com.melanoxy.noteelus.core.platform.NoteSnapshotReason.INBOX_UPDATE, snapshots.first().reason)

        // User edits on device A and syncs cleanly -> v3
        Thread.sleep(5)
        a.edit(idA, "v3 edited by user")
        a.synced()
        val driveFile = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == uuid }
        assertEquals("v3 edited by user", driveFile.content)

        // AI submits stale base_hash (v1Hash) -> routes to CONFLICT without overwriting Drive!
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: $uuid
                base_hash: $v1Hash
                === CONTENT ===
                v2.1 stale AI copy
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        assertEquals("v3 edited by user", a.note("Backlog").content)
        assertEquals("v3 edited by user", driveFile.content, "Drive must NOT be polluted by stale base_hash update")
        assertTrue(extractInboxReceiptLines(inbox.content).first().contains("| CONFLICT |"))
        val conflict = a.conflicts().single()
        assertTrue(conflict.isExternalEdit)
        assertEquals("v3 edited by user", conflict.thisDevice.text)
        assertEquals("v2.1 stale AI copy", conflict.drive.text)

        // Resolve with Drive -> pushes AI's version to Drive cleanly and converges on B
        a.sync.resolve(conflict, ConflictChoice.Drive)
        assertTrue(a.conflicts().isEmpty())
        assertEquals("v2.1 stale AI copy", a.note("Backlog").content)
        assertEquals("v2.1 stale AI copy", driveFile.content)
        b.synced()
        assertEquals("v2.1 stale AI copy", b.note("Backlog").content)

        // Test stale base_modified timestamp too
        val oldTimestampIso = kotlin.time.Instant.fromEpochMilliseconds(a.note("Backlog").updatedInstant - 60_000L).toString()
        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: $uuid
                base_modified: $oldTimestampIso
                === CONTENT ===
                stale timestamp AI copy
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        val conflict2 = a.conflicts().single()
        assertTrue(conflict2.isExternalEdit)
        assertEquals("v2.1 stale AI copy", driveFile.content)

        // Resolve with ThisDevice -> keeps current note and keeps Drive intact
        a.sync.resolve(conflict2, ConflictChoice.ThisDevice)
        assertTrue(a.conflicts().isEmpty())
        assertEquals("v2.1 stale AI copy", a.note("Backlog").content)
        assertEquals("v2.1 stale AI copy", driveFile.content)

        assertEquals(1_700_000_000_000L, parseBaseModifiedMillis("1700000000"))
        assertEquals(1_700_000_000_123L, parseBaseModifiedMillis("1700000000123"))
        assertEquals(1_700_000_000_000L, parseBaseModifiedMillis("2023-11-14T22:13:20Z"))
        assertNull(parseBaseModifiedMillis("not-a-date"))
    }

    @Test
    fun agentInboxDeduplicatesReplayedCreateByContentHashAndNeverPushesOnExistingConflict() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val folder = a.folder("Agent")
        a.note(folder, "Seed", "seed")
        a.synced()
        val inbox = checkNotNull(drive.agentFile(DRIVE_KIND_AGENT_INBOX))

        val aiPayload = """
            === NEW NOTE ===
            folder: Agent
            title: IdempotentAI
            === CONTENT ===
            identical body from agent
            === END NOTE ===
        """.trimIndent()
        drive.editExternally(inbox, aiPayload)
        a.synced()
        val created = a.note("IdempotentAI")
        assertEquals("identical body from agent", created.content)

        // Replaying the exact same create payload without explicit uuid in a new inbox revision must NOT create a duplicate.
        drive.editExternally(inbox, aiPayload)
        a.synced()
        assertEquals(1, a.notes().count { it.title == "IdempotentAI" })

        // Now create an existing Drive conflict on that note, and send another inbox update while conflict exists:
        // Drive must NOT be overwritten by the agent update (C12).
        b.synced()
        val driveNote = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == created.uuid }
        a.edit(created.id, "local divergent edit")
        b.edit(b.note("IdempotentAI").id, "remote B edit")
        b.synced()
        a.synced()
        assertEquals(1, a.conflicts().size)
        val remoteBeforeInbox = driveNote.content

        drive.editExternally(
            inbox,
            """
                === NEW NOTE ===
                uuid: ${created.uuid}
                === CONTENT ===
                agent overwrites during conflict
                === END NOTE ===
            """.trimIndent(),
        )
        a.synced()
        assertEquals(remoteBeforeInbox, driveNote.content, "Existing conflict must prevent agent inbox from pushing over Drive")
    }
}
