package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardHistoryStore
import com.melanoxy.noteelus.core.crypto.CipherAvailability
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.search.semantic.SimilarNoteItem
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchHit
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchService
import com.melanoxy.noteelus.data.search.semantic.SemanticSettingsSnapshot
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.readCrashLog
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.KeychainCreation
import com.melanoxy.noteelus.data.notes.vault.KeychainPreparation
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class McpServerEngineTest {

    private val cleanups = mutableListOf<() -> Unit>()

    @AfterTest
    fun tearDown() {
        cleanups.asReversed().forEach { runCatching(it) }
        cleanups.clear()
    }

    private data class Harness(
        val tempDir: File,
        val db: com.melanoxy.noteelus.core.database.NoteeDatabase,
        val scope: CoroutineScope,
        val deviceSettings: InMemoryDeviceSettings,
        val settingsStore: McpSettingsStore,
        val appLock: AppLock,
        val vault: ContainerVault,
        val versionHistory: NoteVersionHistoryStore,
        val repo: NoteRepositoryImp,
        val agendaRepo: AgendaRepository,
        val clipboardStore: ClipboardHistoryStore,
        val activities: MutableList<McpActivityEntry>,
        val openedNoteIds: MutableList<Long>,
        val storage: FileStorageManager,
        val attachmentPort: DesktopMcpAttachmentPort,
        val engine: McpServerEngine,
    )

    private fun createHarness(
        semanticSearch: SemanticSearchService? = null,
        comicLibraryPort: McpComicLibraryPort = UnavailableMcpComicLibraryPort,
    ): Harness {
        val tempDir = Files.createTempDirectory("noteelus-mcp-test").toFile()
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val deviceSettings = InMemoryDeviceSettings()
        val settingsStore = McpSettingsStore(deviceSettings).apply { setEnabled(true) }
        val appLock = AppLock(store = InMemoryLockStore(), driveAuth = null, scope = scope, iterations = 1_000)
        val storageDir = File(tempDir, "files").apply { mkdirs() }
        val baseStorage = FolderFileStorageManager(storageDir)
        val crashLogLock = Any()
        val storage = object : FileStorageManager by baseStorage {
            override fun appendToCrashLog(entry: String) {
                synchronized(crashLogLock) {
                    storageDir.mkdirs()
                    File(storageDir, CRASH_LOG_FILE_NAME).appendText(entry)
                }
            }
        }
        val versionHistory = NoteVersionHistoryStore(storage)
        val cipher = (ContainerCipher.onThisSystem() as? CipherAvailability.Available)?.cipher
        val vault = ContainerVault(
            cipher = cipher,
            database = db,
            scope = scope,
            files = SealedFiles(storageDir.absolutePath),
            settings = deviceSettings,
            versionHistory = versionHistory,
        )
        val repo = NoteRepositoryImp(
            folderDao = db.folderDao(),
            noteDao = db.noteDao(),
            explorerOrderDao = db.explorerOrderDao(),
            trashDao = db.trashDao(),
            containerDao = db.containerDao(),
            applicationScope = scope,
            appearanceState = AppearanceState(),
            fileStorageManager = storage,
            vault = vault,
            spaceDao = db.spaceDao(),
            noteVersionHistoryStore = versionHistory,
        )
        val noteFiles = NoteFiles(storage, db, vault = vault, session = { repo.noteEditorSession })
        val agendaRepo = AgendaRepository(
            agendaDao = db.agendaDao(),
            noteDao = db.noteDao(),
            folderDao = db.folderDao(),
            containerDao = db.containerDao(),
            vault = vault,
        )
        val clipboardStore = ClipboardHistoryStore(File(tempDir, "clipboard"))
        val activities = mutableListOf<McpActivityEntry>()
        val openedNoteIds = mutableListOf<Long>()
        val uiActions = object : McpUiActionsPort {
            override suspend fun openNote(noteId: Long, focusWindow: Boolean): Boolean {
                openedNoteIds += noteId
                repo.openNoteAcrossSpaces(noteId)
                return true
            }
            override fun onActivity(entry: McpActivityEntry) {
                activities += entry
            }
        }
        val attachmentPort = DesktopMcpAttachmentPort(
            storage = storage,
            noteFiles = noteFiles,
            vault = vault,
            sensitiveDirRoots = { listOf(File(tempDir, "forbidden-ssh")) },
        )
        val engine = McpServerEngine(
            noteRepository = repo,
            containerDao = db.containerDao(),
            documentFileDao = db.documentFileDao(),
            agendaRepository = agendaRepo,
            versionHistoryStore = versionHistory,
            settingsStore = settingsStore,
            appLock = appLock,
            attachmentPort = attachmentPort,
            clipboardPort = DesktopMcpClipboardPort { clipboardStore },
            uiActions = uiActions,
            appVersion = "1.0.182-test",
            semanticSearch = semanticSearch,
            comicLibraryPort = comicLibraryPort,
        )
        cleanups += {
            scope.cancel()
            db.close()
            tempDir.deleteRecursively()
        }
        return Harness(
            tempDir = tempDir,
            db = db,
            scope = scope,
            deviceSettings = deviceSettings,
            settingsStore = settingsStore,
            appLock = appLock,
            vault = vault,
            versionHistory = versionHistory,
            repo = repo,
            agendaRepo = agendaRepo,
            clipboardStore = clipboardStore,
            activities = activities,
            openedNoteIds = openedNoteIds,
            storage = storage,
            attachmentPort = attachmentPort,
            engine = engine,
        )
    }

    private suspend fun Harness.rpc(method: String, params: JsonObject = JsonObject(emptyMap()), id: Int = 1): JsonObject {
        val req = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val raw = engine.handleRawJson(mcpJson.encodeToString(JsonObject.serializer(), req))
        assertNotNull(raw)
        return mcpJson.parseToJsonElement(raw).jsonObject
    }

    private suspend fun Harness.callTool(name: String, args: JsonObject = JsonObject(emptyMap())): Pair<Boolean, JsonObject> {
        val resp = rpc(
            "tools/call",
            buildJsonObject {
                put("name", name)
                put("arguments", args)
            },
        )
        assertNull(resp["error"], "Unexpected JSON-RPC error for $name: ${resp["error"]}")
        val result = resp["result"]!!.jsonObject
        val isError = result["isError"]?.jsonPrimitive?.boolean ?: false
        val text = result["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        return isError to mcpJson.parseToJsonElement(text).jsonObject
    }

    @Test
    fun initializeListsResourcesAndRespectsDynamicToolFiltering() = runBlocking<Unit> {
        val h = createHarness()
        val init = h.rpc("initialize", buildJsonObject { put("protocolVersion", MCP_PROTOCOL_VERSION_LATEST) })
        val initRes = init["result"]!!.jsonObject
        assertEquals(MCP_PROTOCOL_VERSION_LATEST, initRes["protocolVersion"]!!.jsonPrimitive.content)
        assertTrue(initRes["instructions"]!!.jsonPrimitive.content.contains("Notee 1"))

        // Default: writeEnabled=true, clipboardEnabled=false
        val toolsDefault = h.rpc("tools/list")["result"]!!.jsonObject["tools"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        assertTrue("create_note" in toolsDefault)
        assertTrue("set_field" in toolsDefault)
        assertFalse("search_clipboard" in toolsDefault)

        // Enable clipboard -> clipboard tools appear
        h.settingsStore.setClipboardEnabled(true)
        val toolsWithClip = h.rpc("tools/list")["result"]!!.jsonObject["tools"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        assertTrue("search_clipboard" in toolsWithClip)

        // Read-only mode -> write tools disappear
        h.settingsStore.setWriteEnabled(false)
        val toolsReadOnly = h.rpc("tools/list")["result"]!!.jsonObject["tools"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        assertFalse("create_note" in toolsReadOnly)
        assertTrue("read_note" in toolsReadOnly)

        // Read Notee 1 guide resource
        val guideResp = h.rpc("resources/read", buildJsonObject { put("uri", "noteelus://guide/notee1") })
        val guideText = guideResp["result"]!!.jsonObject["contents"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        assertTrue("::var" in guideText && "Table:" in guideText)
    }

    @Test
    fun notesNoteeFieldsTablesOptimisticLockSnapshotsAndDiagnosticsWorkEndToEnd() = runBlocking<Unit> {
        val h = createHarness()
        h.repo.ensureDefaultSpace("Perso")

        val initialMarkdown = """
            # Budget vacances

            ::var[Budget (€)]{budget=200}
            ::var[Magasin]{store=Marché options=Marché,"Super U"}

            Table: depenses
            | Article | Qté | Prix | Total |
            |---|---:|---:|---:|
            | Pâtes | 2 | 1.50 | =qté * prix |
            | **Total** | | | =sum(depenses.total) |
        """.trimIndent()

        // Create note
        val (createErr, created) = h.callTool(
            "create_note",
            buildJsonObject {
                put("title", "Budget vacances")
                put("container", "Projets")
                put("container_color", "Blue")
                put("folder", "Été")
                put("content", initialMarkdown)
                put("open", true)
            },
        )
        assertFalse(createErr, "create_note failed: $created")
        val noteUuid = created["uuid"]!!.jsonPrimitive.content
        val noteId = created["note_id"]!!.jsonPrimitive.long
        val hash0 = created["content_hash"]!!.jsonPrimitive.content
        assertTrue(noteId in h.openedNoteIds)

        // Verify get_active_context reports the opened note
        val (ctxErr, ctx) = h.callTool("get_active_context")
        assertFalse(ctxErr)
        assertEquals(noteUuid, ctx["open_note"]!!.jsonObject["uuid"]!!.jsonPrimitive.content)

        // DeepSearch finds accent-insensitive match ("Pates" -> "Pâtes")
        val (searchErr, searchRes) = h.callTool("search_notes", buildJsonObject { put("query", "Pates") })
        assertFalse(searchErr)
        assertEquals(1, searchRes["total_notes"]!!.jsonPrimitive.int)

        // Read note & check evaluated Notee 1 fields + table totals
        val (readErr, readRes) = h.callTool("read_note", buildJsonObject { put("uuid", noteUuid) })
        assertFalse(readErr)
        val noteeObj = readRes["notee"]!!.jsonObject
        val fields = noteeObj["fields"]!!.jsonArray
        assertEquals(200, fields[0].jsonObject["evaluated"]!!.jsonPrimitive.int)

        // Atomic set_field preserves format & creates MCP_EDIT version snapshot
        val (sfErr, sfRes) = h.callTool(
            "set_field",
            buildJsonObject {
                put("uuid", noteUuid)
                put("field_name", "budget")
                put("value", "350")
                put("base_hash", hash0)
            },
        )
        assertFalse(sfErr, "set_field failed: $sfRes")
        val hash1 = sfRes["content_hash"]!!.jsonPrimitive.content
        assertTrue(hash1 != hash0)
        val snapshots = h.versionHistory.snapshotsFor(noteUuid)
        assertEquals(1, snapshots.size)
        assertEquals(NoteSnapshotReason.MCP_EDIT, snapshots.first().reason)

        // Stale base_hash on overwrite_note is rejected with HASH_MISMATCH
        val (staleErr, staleRes) = h.callTool(
            "overwrite_note",
            buildJsonObject {
                put("uuid", noteUuid)
                put("content", "# Écrasement aveugle")
                put("base_hash", hash0)
            },
        )
        assertTrue(staleErr)
        assertEquals("HASH_MISMATCH", staleRes["code"]!!.jsonPrimitive.content)

        // Atomic append_table_row inserts BEFORE footer row and updates sum!
        val (rowErr, rowRes) = h.callTool(
            "append_table_row",
            buildJsonObject {
                put("uuid", noteUuid)
                put("table_name", "depenses")
                put("values", buildJsonObject {
                    put("article", "Tomates")
                    put("qté", "3")
                    put("prix", "2.00")
                    put("total", "=qté * prix")
                })
            },
        )
        assertFalse(rowErr, "append_table_row failed: $rowRes")
        val tableRows = rowRes["notee"]!!.jsonObject["tables"]!!.jsonArray[0].jsonObject["rows"]!!.jsonArray
        assertEquals(3, tableRows.size) // Pâtes, Tomates, Total (footer)
        assertTrue(tableRows[2].jsonObject["is_footer"]!!.jsonPrimitive.boolean)
        // Pâtes = 2*1.5 = 3, Tomates = 3*2 = 6 -> Total = 9!
        assertEquals(9, tableRows[2].jsonObject["cells"]!!.jsonArray[3].jsonObject["evaluated"]!!.jsonPrimitive.int)

        // Atomic update_table_cell with a division-by-zero formula reports diagnostic immediately
        val (cellErr, cellRes) = h.callTool(
            "update_table_cell",
            buildJsonObject {
                put("uuid", noteUuid)
                put("table_name", "depenses")
                put("row_index", 1)
                put("column", "total")
                put("value", "=prix / 0")
            },
        )
        assertFalse(cellErr, "update_table_cell failed: $cellRes")
        val diags = cellRes["diagnostics"]!!.jsonArray
        assertTrue(diags.any { it.jsonObject["code"]!!.jsonPrimitive.content == "#DIV/0" })

        // Patch note & Trash note (recoverable)
        val (patchErr, _) = h.callTool(
            "patch_note",
            buildJsonObject {
                put("uuid", noteUuid)
                put("old_text", "# Budget vacances")
                put("new_text", "# Budget été 2026")
            },
        )
        assertFalse(patchErr)
        val (trashErr, trashRes) = h.callTool("trash_note", buildJsonObject { put("uuid", noteUuid) })
        assertFalse(trashErr)
        assertTrue(trashRes["trashed"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun securityEnforcesAppLockKeychainEncryptedContainersBorderAndSpaceAllowlist() = runBlocking<Unit> {
        val h = createHarness()
        val perso = h.repo.ensureDefaultSpace("Perso")
        val travailId = h.repo.createSpace("Travail")
        val persoFolder = h.repo.createFolder(FolderEntity(name = "Notes", spaceId = perso.id))
        val travailFolder = h.repo.createFolder(FolderEntity(name = "Projets", spaceId = travailId))
        val persoNoteUuid = "11111111-1111-4111-8111-111111111111"
        val travailNoteUuid = "22222222-2222-4222-8222-222222222222"
        h.repo.createNote(NotePlace.Folder(persoFolder), "Perso Secret", "Mon journal perso", persoNoteUuid)
        h.repo.createNote(NotePlace.Folder(travailFolder), "Spec Travail", "Architecture MCP", travailNoteUuid)

        // 1. Space allowlist isolates Perso when only Travail is allowed (and toggle UX behaves cleanly)
        val persoSpaceUuid = perso.uuid
        val travailSpaceUuid = h.db.spaceDao().spaceById(travailId)!!.uuid
        val allSpaceUuids = setOf(persoSpaceUuid, travailSpaceUuid)
        h.settingsStore.toggleAllowedSpace(travailSpaceUuid, allSpaceUuids)
        assertEquals(setOf(travailSpaceUuid), h.settingsStore.current.allowedSpaceUuids)
        val (readPersoErr, _) = h.callTool("read_note", buildJsonObject { put("uuid", persoNoteUuid) })
        assertTrue(readPersoErr, "Note in disallowed Space must not be readable")
        val (readTravailErr, travailRead) = h.callTool("read_note", buildJsonObject { put("uuid", travailNoteUuid) })
        assertFalse(readTravailErr)
        assertEquals("Spec Travail", travailRead["title"]!!.jsonPrimitive.content)
        // Toggling the remaining Space returns to "All Spaces" (emptySet)
        h.settingsStore.toggleAllowedSpace(persoSpaceUuid, allSpaceUuids)
        assertEquals(emptySet(), h.settingsStore.current.allowedSpaceUuids)
        // Toggling off the only allowed Space also returns to "All Spaces"
        h.settingsStore.toggleAllowedSpace(travailSpaceUuid, allSpaceUuids)
        h.settingsStore.toggleAllowedSpace(travailSpaceUuid, allSpaceUuids)
        assertEquals(emptySet(), h.settingsStore.current.allowedSpaceUuids)

        // 2. Keychain container is ALWAYS invisible & forbidden
        val kcPrepared = h.vault.prepareKeychainCreation("Trousseau", ContainerColor.Green, perso.id, "SuperPass123!".toCharArray())
        val kcReady = kcPrepared as KeychainPreparation.Prepared
        val kcCreated = h.vault.commitKeychainCreation(kcReady.creation) as KeychainCreation.Created
        kcCreated.recoveryKey.wipe()
        val kcNoteUuid = "33333333-3333-4333-8333-333333333333"
        h.repo.createNote(NotePlace.Container(kcCreated.containerId), "Bank Login", "secret-password", kcNoteUuid)

        val (treeErr, treeRes) = h.callTool("get_workspace_tree")
        assertFalse(treeErr)
        val treeText = treeRes.toString()
        assertFalse("Trousseau" in treeText, "Keychain container must never appear in workspace tree")
        assertFalse(kcNoteUuid in treeText)
        val (kcReadErr, _) = h.callTool("read_note", buildJsonObject { put("uuid", kcNoteUuid) })
        assertTrue(kcReadErr, "Keychain note must never be readable even while unlocked")
        val (kcCreateErr, kcCreateRes) = h.callTool(
            "create_note",
            buildJsonObject {
                put("title", "Should Fail")
                put("container", "Trousseau")
            },
        )
        assertTrue(kcCreateErr, "Creating a note targeting a Keychain container name must be refused")
        assertEquals("KEYCHAIN_FORBIDDEN", kcCreateRes["code"]!!.jsonPrimitive.content)
        val (kcFolderErr, kcFolderRes) = h.callTool(
            "create_folder",
            buildJsonObject {
                put("name", "Subfolder")
                put("container", "Trousseau")
            },
        )
        assertTrue(kcFolderErr, "Creating a folder inside a Keychain container name must be refused")
        assertEquals("KEYCHAIN_FORBIDDEN", kcFolderRes["code"]!!.jsonPrimitive.content)

        // 3. Normal encrypted container: accessible when unlocked, blocked when locked, never crosses border outward
        val encId = h.db.containerDao().insertLast(ContainerEntity(name = "Coffre", color = ContainerColor.Violet, spaceId = perso.id))
        val encFolderId = h.repo.createFolder(FolderEntity(name = "Docs", containerId = encId))
        val encNoteUuid = "44444444-4444-4444-8444-444444444444"
        h.repo.createNote(NotePlace.Folder(encFolderId), "Contrat", "Clause confidentielle", encNoteUuid)
        val sealRes = h.vault.encrypt(encId, "VaultPass99!".toCharArray())
        assertTrue(sealRes is Encryption.Encrypted)
        // Lock all encrypted containers
        h.vault.lockAllUntilLocked()
        val (lockedReadErr, _) = h.callTool("read_note", buildJsonObject { put("uuid", encNoteUuid) })
        assertTrue(lockedReadErr, "Locked encrypted note must be refused")

        // Unlock encrypted container -> readable & writable, but move_note OUT of encrypted container is refused!
        val unlockRes = h.vault.unlock(encId, "VaultPass99!".toCharArray())
        assertTrue(unlockRes is VaultAnswer.Done)
        val (unlockedReadErr, unlockedRead) = h.callTool("read_note", buildJsonObject { put("uuid", encNoteUuid) })
        assertFalse(unlockedReadErr)
        assertEquals("Clause confidentielle", unlockedRead["content"]!!.jsonPrimitive.content)

        // Attachment inside an unlocked encrypted container reports non-null sealed size_bytes
        val sealedSample = File(h.tempDir, "contrat-annexe.txt").apply { writeText("Contenu chiffré 12345") }
        val (encAttErr, encAttRes) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", encNoteUuid)
                put("local_path", sealedSample.absolutePath)
            },
        )
        assertFalse(encAttErr, "Attaching to unlocked encrypted note failed: $encAttRes")
        val (encListErr, encListRes) = h.callTool("list_attachments", buildJsonObject { put("uuid", encNoteUuid) })
        assertFalse(encListErr)
        val encSize = encListRes["attachments"]!!.jsonArray.first().jsonObject["size_bytes"]!!.jsonPrimitive.long
        assertTrue(encSize > 0L, "Encrypted attachment size_bytes must be resolved via file UUID")

        val (borderErr, borderRes) = h.callTool(
            "move_note",
            buildJsonObject {
                put("uuid", encNoteUuid)
                put("space", "Perso")
                put("folder", "Notes")
            },
        )
        assertTrue(borderErr, "Moving note out of encrypted container via MCP must be refused")
        assertEquals("ENCRYPTED_BORDER", borderRes["code"]!!.jsonPrimitive.content)

        // 4. AppLock blocks all MCP calls with MCP_ERROR_APP_LOCKED
        h.appLock.setPassword("MyAppLockPass!", lockNow = true)
        val lockedResp = h.rpc("tools/call", buildJsonObject { put("name", "get_workspace_tree") })
        assertEquals(MCP_ERROR_APP_LOCKED, lockedResp["error"]!!.jsonObject["code"]!!.jsonPrimitive.int)
        h.appLock.unlock("MyAppLockPass!")

        // 5. Disabled MCP blocks with MCP_ERROR_DISABLED
        h.settingsStore.setEnabled(false)
        val disabledResp = h.rpc("tools/call", buildJsonObject { put("name", "get_workspace_tree") })
        assertEquals(MCP_ERROR_DISABLED, disabledResp["error"]!!.jsonObject["code"]!!.jsonPrimitive.int)
    }

    @Test
    fun agendaAttachmentsAndOptInClipboardToolsWorkProperly() = runBlocking<Unit> {
        val h = createHarness()
        val perso = h.repo.ensureDefaultSpace("Perso")
        val folderId = h.repo.createFolder(FolderEntity(name = "Inbox", spaceId = perso.id))
        val noteUuid = "55555555-5555-4555-8555-555555555555"
        h.repo.createNote(NotePlace.Folder(folderId), "Semaine", "# Notes semaine", noteUuid)

        // Agenda: goal, day task, update task, magnet
        val todayIso = AgendaDate.today().toIso()
        val (goalErr, _) = h.callTool("set_weekly_goal", buildJsonObject { put("goal", "Finir le mode MCP") })
        assertFalse(goalErr)

        val (addTaskErr, addedTask) = h.callTool(
            "add_agenda_task",
            buildJsonObject {
                put("title", "Tester Streamable HTTP")
                put("date", todayIso)
                put("priority", true)
                put("linked_note_uuid", noteUuid)
            },
        )
        assertFalse(addTaskErr, "add_agenda_task failed: $addedTask")
        val taskUuid = addedTask["task_uuid"]!!.jsonPrimitive.content

        val (updErr, _) = h.callTool(
            "update_agenda_task",
            buildJsonObject {
                put("task_uuid", taskUuid)
                put("done", true)
            },
        )
        assertFalse(updErr)
        // Idempotent second call with done=true keeps done=true
        val (updErr2, _) = h.callTool(
            "update_agenda_task",
            buildJsonObject {
                put("task_uuid", taskUuid)
                put("done", true)
            },
        )
        assertFalse(updErr2)

        val (boardSubErr, boardSubRes) = h.callTool(
            "add_agenda_task",
            buildJsonObject {
                put("title", "Renouvellement carte")
                put("board_status", "TODO")
                put(
                    "subtasks",
                    kotlinx.serialization.json.buildJsonArray {
                        add(buildJsonObject {
                            put("title", "Pré-inscription")
                            put("done", true)
                        })
                        add(buildJsonObject {
                            put("title", "Photos d'identité")
                            put("due_date", todayIso)
                            put("linked_note_uuid", noteUuid)
                        })
                    },
                )
            },
        )
        assertFalse(boardSubErr, "add_agenda_task with subtasks failed: $boardSubRes")
        val boardSubUuid = boardSubRes["task_uuid"]!!.jsonPrimitive.content
        val (checkSubWeekErr, checkSubWeekRes) = h.callTool("get_agenda_week", buildJsonObject { put("date", todayIso) })
        assertFalse(checkSubWeekErr)
        val boardTodoItem = checkSubWeekRes["board"]!!.jsonObject["todo"]!!.jsonArray
            .first { it.jsonObject["uuid"]!!.jsonPrimitive.content == boardSubUuid }.jsonObject
        val roundTrippedSubtasks = boardTodoItem["subtasks"]!!.jsonArray
        assertEquals(2, roundTrippedSubtasks.size)
        assertTrue(roundTrippedSubtasks[0].jsonObject["done"]!!.jsonPrimitive.boolean)
        assertEquals(noteUuid, roundTrippedSubtasks[1].jsonObject["linked_note_uuid"]!!.jsonPrimitive.content)
        val (delBoardSubErr, _) = h.callTool("delete_agenda_task", buildJsonObject { put("task_uuid", boardSubUuid) })
        assertFalse(delBoardSubErr)

        // Place an agenda magnet without weekly_recurring -> defaults to false (matching schema)
        val (preWeekErr, preWeekRes) = h.callTool("get_agenda_week", buildJsonObject { put("date", todayIso) })
        assertFalse(preWeekErr)
        val firstTemplateUuid = preWeekRes["templates"]!!.jsonArray.first().jsonObject["uuid"]!!.jsonPrimitive.content
        val (magErr, magRes) = h.callTool(
            "place_agenda_magnet",
            buildJsonObject {
                put("template_uuid", firstTemplateUuid)
                put("date", todayIso)
                put("detail", "18h")
            },
        )
        assertFalse(magErr, "place_agenda_magnet failed: $magRes")
        assertFalse(magRes["recurring"]!!.jsonPrimitive.boolean)

        val (weekErr, weekRes) = h.callTool("get_agenda_week", buildJsonObject { put("date", todayIso) })
        assertFalse(weekErr)
        assertEquals("Finir le mode MCP", weekRes["weekly_goal"]!!.jsonPrimitive.content)
        val dayObj = weekRes["days"]!!.jsonArray.first { it.jsonObject["date"]!!.jsonPrimitive.content == todayIso }.jsonObject
        val dayTasks = dayObj["tasks"]!!.jsonArray
        assertEquals(1, dayTasks.size)
        assertTrue(dayTasks[0].jsonObject["done"]!!.jsonPrimitive.boolean)
        val dayMagnets = dayObj["magnets"]!!.jsonArray
        assertEquals(1, dayMagnets.size)
        assertFalse(dayMagnets[0].jsonObject["recurring"]!!.jsonPrimitive.boolean)

        // Attachments: attach valid local text file, read it back, reject sensitive path
        val validFile = File(h.tempDir, "notes-annexe.txt").apply { writeText("Contenu annexe important 42") }
        val (attErr, attRes) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", noteUuid)
                put("local_path", validFile.absolutePath)
                put("legend", "Annexe")
            },
        )
        assertFalse(attErr, "attach_file failed: $attRes")
        val storedName = attRes["stored_name"]!!.jsonPrimitive.content

        val (listErr, listRes) = h.callTool("list_attachments", buildJsonObject { put("uuid", noteUuid) })
        assertFalse(listErr)
        assertEquals(1, listRes["attachments"]!!.jsonArray.size)

        val (readAttErr, readAttRes) = h.callTool(
            "read_attachment",
            buildJsonObject {
                put("uuid", noteUuid)
                put("stored_name", storedName)
            },
        )
        assertFalse(readAttErr)
        assertTrue("Contenu annexe important 42" in readAttRes["text"]!!.jsonPrimitive.content)

        // Sensitive path denylist blocks forbidden directory & .env files
        val forbiddenDir = File(h.tempDir, "forbidden-ssh").apply { mkdirs() }
        val secretKey = File(forbiddenDir, "mykey").apply { writeText("PRIVATE KEY") }
        val (secErr, _) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", noteUuid)
                put("local_path", secretKey.absolutePath)
            },
        )
        assertTrue(secErr, "Protected directory must be blocked")

        val envFile = File(h.tempDir, ".env").apply { writeText("API_KEY=secret") }
        val (envErr, _) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", noteUuid)
                put("local_path", envFile.absolutePath)
            },
        )
        assertTrue(envErr, ".env credential file must be blocked")

        // Clipboard (Maccy): blocked when opt-in disabled, works when enabled
        h.clipboardStore.recordText("https://noteelus.github.io/mcp", sourceApp = "Safari")
        val (clipBlockedErr, clipBlockedRes) = h.callTool("search_clipboard")
        assertTrue(clipBlockedErr)
        assertEquals("CLIPBOARD_DISABLED", clipBlockedRes["code"]!!.jsonPrimitive.content)

        h.settingsStore.setClipboardEnabled(true)
        val (clipOkErr, clipOkRes) = h.callTool("search_clipboard", buildJsonObject { put("query", "noteelus") })
        assertFalse(clipOkErr)
        assertEquals(1, clipOkRes["count"]!!.jsonPrimitive.int)

        // Large file (> 50 MiB): attach_file streams from disk and read_attachment returns metadata without loading it in RAM
        val largeBin = File(h.tempDir, "large-clip.mp4")
        val largeSize = 52L * 1024 * 1024
        java.io.RandomAccessFile(largeBin, "rw").use { it.setLength(largeSize) }
        val (largeAttErr, largeAttRes) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", noteUuid)
                put("local_path", largeBin.absolutePath)
                put("legend", "Big Clip")
            },
        )
        assertFalse(largeAttErr, "attach_file >50 MiB failed: $largeAttRes")
        val largeStoredName = largeAttRes["stored_name"]!!.jsonPrimitive.content
        val (largeReadErr, largeReadRes) = h.callTool(
            "read_attachment",
            buildJsonObject {
                put("uuid", noteUuid)
                put("stored_name", largeStoredName)
            },
        )
        assertFalse(largeReadErr, "read_attachment on >50 MiB binary failed: $largeReadRes")
        assertEquals(largeSize, largeReadRes["size_bytes"]!!.jsonPrimitive.long)

        // Large plain text file (> MAX_TEXT_EXTRACT_CHARS): read_attachment returns truncated prefix + full size
        val longText = "ligne de journal importante\n".repeat(10_000)
        val longTextFile = File(h.tempDir, "long.log").apply { writeText(longText) }
        val (longAttErr, longAttRes) = h.callTool(
            "attach_file",
            buildJsonObject {
                put("uuid", noteUuid)
                put("local_path", longTextFile.absolutePath)
            },
        )
        assertFalse(longAttErr)
        val (longReadErr, longReadRes) = h.callTool(
            "read_attachment",
            buildJsonObject {
                put("uuid", noteUuid)
                put("stored_name", longAttRes["stored_name"]!!.jsonPrimitive.content)
            },
        )
        assertFalse(longReadErr)
        assertTrue(longReadRes["truncated"]!!.jsonPrimitive.boolean)
        assertEquals(longText.encodeToByteArray().size.toLong(), longReadRes["size_bytes"]!!.jsonPrimitive.long)
    }

    @Test
    fun searchNotesSupportsHybridLexicalAndSemanticModes() = runBlocking {
        var stubHits: (noteUuids: Map<Long, String>) -> List<SemanticSearchHit> = { emptyList() }
        val stubSemantic = object : SemanticSearchService {
            override val settingsFlow: StateFlow<SemanticSettingsSnapshot> =
                MutableStateFlow(SemanticSettingsSnapshot(isDesktopEngineSupported = true, enabled = true))

            override suspend fun searchNotesAndFiles(
                query: String,
                scope: DeepSearchScope,
                corpus: DeepSearchCorpus,
                noteUuidByNoteId: Map<Long, String>,
                limit: Int,
            ): List<SemanticSearchHit> = stubHits(noteUuidByNoteId)
        }

        val h = createHarness(semanticSearch = stubSemantic)
        h.repo.ensureDefaultSpace("Perso")
        h.settingsStore.setWriteEnabled(true)
        val (_, c1) = h.callTool("create_note", buildJsonObject {
            put("title", "Courses hebdomadaires")
            put("content", "Acheter des pâtes et de la sauce tomate.")
        })
        val uuid1 = c1["uuid"]!!.jsonPrimitive.content
        val (_, c2) = h.callTool("create_note", buildJsonObject {
            put("title", "Budget vacances")
            put("content", "Prévoir les billets de train pour l'Italie.")
        })
        val uuid2 = c2["uuid"]!!.jsonPrimitive.content

        stubHits = { _ ->
            listOf(
                SemanticSearchHit(
                    ownerKind = SEMANTIC_OWNER_NOTE,
                    ownerUuid = uuid2,
                    itemKey = "note:$uuid2:0",
                    modality = SemanticModality.TEXT,
                    score = 0.81f,
                    snippet = "Prévoir les billets de train pour l'Italie.",
                    lineNumber = 1,
                )
            )
        }

        val (hybErr, hybRes) = h.callTool("search_notes", buildJsonObject { put("query", "pâtes") })
        assertFalse(hybErr)
        assertEquals(2, hybRes["total_notes"]!!.jsonPrimitive.int)
        val hybOccs = hybRes["groups"]!!.jsonArray.single().jsonObject["occurrences"]!!.jsonArray
        assertEquals(uuid1, hybOccs[0].jsonObject["note_uuid"]!!.jsonPrimitive.content)
        assertEquals("lexical", hybOccs[0].jsonObject["match_type"]!!.jsonPrimitive.content)
        assertEquals(uuid2, hybOccs[1].jsonObject["note_uuid"]!!.jsonPrimitive.content)
        assertEquals("semantic", hybOccs[1].jsonObject["match_type"]!!.jsonPrimitive.content)

        val (lexErr, lexRes) = h.callTool("search_notes", buildJsonObject {
            put("query", "pâtes")
            put("mode", "lexical")
        })
        assertFalse(lexErr)
        assertEquals(1, lexRes["total_notes"]!!.jsonPrimitive.int)

        val (semErr, semRes) = h.callTool("search_notes", buildJsonObject {
            put("query", "pâtes")
            put("mode", "semantic")
        })
        assertFalse(semErr)
        assertEquals(1, semRes["total_notes"]!!.jsonPrimitive.int)
        val semOcc = semRes["groups"]!!.jsonArray.single().jsonObject["occurrences"]!!.jsonArray.single().jsonObject
        assertEquals(uuid2, semOcc["note_uuid"]!!.jsonPrimitive.content)
        assertEquals("semantic", semOcc["match_type"]!!.jsonPrimitive.content)
        assertEquals("text", semOcc["modality"]!!.jsonPrimitive.content)
    }

    @Test
    fun findSimilarNotesAndSearchAttachmentsRespectSpacesAndExposeModalityAndPdfPage() = runBlocking<Unit> {
        val pdfName = "12345678-1234-4123-8123-123456789abc.pdf"
        val imgName = "87654321-4321-4321-8321-cba987654321.png"
        var similarList: List<SimilarNoteItem> = emptyList()
        var fileHits: List<SemanticSearchHit> = emptyList()
        val stubSemantic = object : SemanticSearchService {
            override val settingsFlow = MutableStateFlow(SemanticSettingsSnapshot(isDesktopEngineSupported = true, enabled = true, installedVersion = "v1"))
            override suspend fun findSimilarNotes(openNoteUuid: String, limit: Int): List<SimilarNoteItem> = similarList.take(limit)
            override suspend fun searchNotesAndFiles(
                query: String,
                scope: DeepSearchScope,
                corpus: DeepSearchCorpus,
                noteUuidByNoteId: Map<Long, String>,
                limit: Int,
            ): List<SemanticSearchHit> = fileHits.take(limit)
        }

        val h = createHarness(semanticSearch = stubSemantic)
        val perso = h.repo.ensureDefaultSpace("Perso")
        h.settingsStore.setWriteEnabled(true)
        val (_, c1) = h.callTool("create_note", buildJsonObject {
            put("title", "Dégâts des eaux")
            put("content", "![Facture]($pdfName)\n![Photo]($imgName)")
        })
        val uuid1 = c1["uuid"]!!.jsonPrimitive.content
        val (_, c2) = h.callTool("create_note", buildJsonObject {
            put("title", "Assurance habitation")
            put("content", "Déclaration sinistre.")
        })
        val uuid2 = c2["uuid"]!!.jsonPrimitive.content
        val id2 = c2["note_id"]!!.jsonPrimitive.long

        similarList = listOf(
            SimilarNoteItem(id2, uuid2, "Assurance habitation", null, perso.id, "Perso", null, "Inbox", 0.78f),
            SimilarNoteItem(999L, "forbidden-uuid", "Secret autre espace", null, 9999L, "Autre", null, "Inbox", 0.90f),
        )
        val (simErr, simRes) = h.callTool("find_similar_notes", buildJsonObject {
            put("uuid", uuid1)
            put("limit", 5)
        })
        assertFalse(simErr)
        assertEquals(1, simRes["total"]!!.jsonPrimitive.int)
        assertEquals(uuid2, simRes["similar_notes"]!!.jsonArray.single().jsonObject["note_uuid"]!!.jsonPrimitive.content)

        fileHits = listOf(
            SemanticSearchHit(SEMANTIC_OWNER_FILE, pdfName, "file:$pdfName:1", SemanticModality.TEXT, 0.84f, "Remplacement joint 181 EUR", 2),
            SemanticSearchHit(SEMANTIC_OWNER_FILE, imgName, "file:$imgName:0", SemanticModality.IMAGE, 0.77f, "Photo facture papier", null),
        )
        val (attErr, attRes) = h.callTool("search_attachments", buildJsonObject {
            put("query", "facture plombier")
            put("modality", "text")
        })
        assertFalse(attErr)
        assertEquals(1, attRes["total"]!!.jsonPrimitive.int)
        val pdfEntry = attRes["attachments"]!!.jsonArray.single().jsonObject
        assertEquals(pdfName, pdfEntry["stored_name"]!!.jsonPrimitive.content)
        assertEquals("text", pdfEntry["modality"]!!.jsonPrimitive.content)
        assertEquals(2, pdfEntry["page"]!!.jsonPrimitive.int)

        val (imgErr, imgRes) = h.callTool("search_attachments", buildJsonObject {
            put("query", "facture papier")
            put("modality", "image")
        })
        assertFalse(imgErr)
        assertEquals(1, imgRes["total"]!!.jsonPrimitive.int)
        assertEquals(imgName, imgRes["attachments"]!!.jsonArray.single().jsonObject["stored_name"]!!.jsonPrimitive.content)
    }

    @Test
    fun readAttachmentSkipsOnlineOnlySealedFileWithoutLoggingOpenReaderMissing() = runBlocking<Unit> {
        val h = createHarness()
        AppDiagnostics.install(h.storage) { false }
        try {
            val perso = h.repo.ensureDefaultSpace("Perso")
            val encId = h.db.containerDao().insertLast(ContainerEntity(name = "Coffre", color = ContainerColor.Violet, spaceId = perso.id))
            val encFolderId = h.repo.createFolder(FolderEntity(name = "Privé", containerId = encId))
            val onlineOnlyUuid = "22222222-2222-4222-8222-222222222222"
            val storedName = "$onlineOnlyUuid.mp4"
            val encNoteUuid = "33333333-3333-4333-8333-333333333333"
            h.repo.createNote(NotePlace.Folder(encFolderId), "Vidéo", "![Clip]($storedName)", encNoteUuid)

            assertTrue(h.vault.encrypt(encId, "VaultPass99!".toCharArray()) is Encryption.Encrypted)
            assertEquals(VaultAnswer.Done, h.vault.unlock(encId, "VaultPass99!".toCharArray()))
            val containerUuid = checkNotNull(h.db.sealedDao().container(encId)).uuid
            checkNotNull(h.vault.sealedFiles).markOnlineOnly(containerUuid, listOf(onlineOnlyUuid))

            val directRes = h.attachmentPort.readAttachment(
                storedName = storedName,
                displayName = "Clip",
                legend = "Clip",
                encryptedContainerUuid = containerUuid,
            )
            assertTrue(directRes is McpAttachmentReadResult.Error)

            val (toolErr, _) = h.callTool(
                "read_attachment",
                buildJsonObject {
                    put("uuid", encNoteUuid)
                    put("stored_name", storedName)
                },
            )
            assertTrue(toolErr)

            val crashLog = h.storage.readCrashLog().orEmpty()
            assertFalse(
                "open_reader_missing" in crashLog,
                "Online-only sealed attachment must not trigger open_reader_missing, got:\n$crashLog",
            )
        } finally {
            AppDiagnostics.reset()
        }
    }

    @Test
    fun createAndMoveNoteWithFolderNameResolvesExistingContainerWithoutDuplicateRootFolder() = runBlocking<Unit> {
        val h = createHarness()
        val perso = h.repo.ensureDefaultSpace("Personnel")
        val containerId = h.db.containerDao().insertLast(
            ContainerEntity(name = "RememberMe", color = ContainerColor.Green, spaceId = perso.id)
        )

        val (createErr, createRes) = h.callTool(
            "create_note",
            buildJsonObject {
                put("title", "SideStore")
                put("content", "Guide")
                put("space", "Personnel")
                put("folder", "RememberMe")
            },
        )
        assertFalse(createErr)
        val createdId = createRes["note_id"]!!.jsonPrimitive.long
        val createdUuid = createRes["uuid"]!!.jsonPrimitive.content
        val createdNote = checkNotNull(h.db.noteDao().getNoteById(createdId).first())
        assertEquals(containerId, createdNote.containerId)
        assertEquals(null, createdNote.folderId)
        val rootFoldersAfterCreate = h.db.driveDao().allFolders()
            .filter { it.spaceId == perso.id && it.containerId == null && it.name.equals("RememberMe", ignoreCase = true) }
        assertTrue(rootFoldersAfterCreate.isEmpty(), "Expected no duplicate root folder 'RememberMe', found: $rootFoldersAfterCreate")

        val inboxId = h.repo.createFolder(FolderEntity(name = "Inbox", spaceId = perso.id))
        val (moveToInboxErr, _) = h.callTool(
            "move_note",
            buildJsonObject {
                put("uuid", createdUuid)
                put("space", "Personnel")
                put("folder", "Inbox")
            },
        )
        assertFalse(moveToInboxErr)
        assertEquals(inboxId, checkNotNull(h.db.noteDao().getNoteById(createdId).first()).folderId)

        val (moveBackErr, _) = h.callTool(
            "move_note",
            buildJsonObject {
                put("uuid", createdUuid)
                put("space", "Personnel")
                put("folder", "RememberMe")
            },
        )
        assertFalse(moveBackErr)
        val movedNote = checkNotNull(h.db.noteDao().getNoteById(createdId).first())
        assertEquals(containerId, movedNote.containerId)
        assertEquals(null, movedNote.folderId)
        val rootFoldersAfterMove = h.db.driveDao().allFolders()
            .filter { it.spaceId == perso.id && it.containerId == null && it.name.equals("RememberMe", ignoreCase = true) }
        assertTrue(rootFoldersAfterMove.isEmpty(), "Expected no duplicate root folder after move_note, found: $rootFoldersAfterMove")
    }

    @Test
    fun comicLibraryToolsRespectAvailabilityAndReadOnlyMode() = runBlocking<Unit> {
        val disabled = createHarness(comicLibraryPort = UnavailableMcpComicLibraryPort)
        val disabledTools = McpToolCatalog.toolsFor(writeEnabled = true, clipboardEnabled = false, comicLibraryEnabled = false).map { it.name }.toSet()
        assertFalse("get_comic_library_status" in disabledTools)
        assertFalse("sync_comic_library" in disabledTools)
        val (disabledErr, disabledBody) = disabled.callTool("get_comic_library_status")
        assertTrue(disabledErr)
        assertEquals("COMIC_LIBRARY_UNAVAILABLE", disabledBody["code"]?.jsonPrimitive?.content)

        val calls = mutableListOf<String>()
        val fakeComicPort = object : McpComicLibraryPort {
            override val isAvailable: Boolean = true
            override suspend fun getLibraryStatus(): McpToolCallResult {
                calls += "status"
                return McpToolCallResult.json(buildJsonObject { put("ok", true) })
            }
            override suspend fun listCollections(folderPath: String?, includeItems: Boolean, limit: Int): McpToolCallResult {
                calls += "collections:${folderPath.orEmpty()}"
                return McpToolCallResult.json(buildJsonObject { put("folder_path", folderPath.orEmpty()) })
            }
            override suspend fun searchComics(query: String, mode: String, filter: String, limit: Int): McpToolCallResult {
                calls += "search:$query:$mode:$filter"
                return McpToolCallResult.json(buildJsonObject { put("query", query) })
            }
            override suspend fun listReadingOrders(orderId: String?, includeEntries: Boolean): McpToolCallResult {
                calls += "orders:${orderId.orEmpty()}:$includeEntries"
                return McpToolCallResult.json(buildJsonObject { put("total_orders", 1) })
            }
            override suspend fun syncLibrary(
                rescanSources: Boolean,
                sourceId: String?,
                syncDrive: Boolean,
                enrichMetadata: Boolean,
                resetCheckedMetadata: Boolean,
                indexSemantic: Boolean,
                includeInteriorPages: Boolean?,
                wait: Boolean,
            ): McpToolCallResult {
                calls += "sync:rescan=$rescanSources,meta=$enrichMetadata,sem=$indexSemantic,drive=$syncDrive,wait=$wait"
                return McpToolCallResult.json(buildJsonObject { put("status", "completed") })
            }
            override suspend fun upsertReadingOrder(args: JsonObject): McpToolCallResult {
                calls += "upsert:${args.str("id")}"
                return McpToolCallResult.json(buildJsonObject { put("saved", true) })
            }
            override suspend fun deleteReadingOrder(orderId: String): McpToolCallResult {
                calls += "delete:$orderId"
                return McpToolCallResult.json(buildJsonObject { put("deleted", true) })
            }
            override suspend fun updateComicMetadata(args: JsonObject): McpToolCallResult {
                calls += "meta:${args.str("comic_key")}"
                return McpToolCallResult.json(buildJsonObject { put("updated", true) })
            }
        }
        val h = createHarness(comicLibraryPort = fakeComicPort)
        h.settingsStore.setWriteEnabled(false)
        val roTools = McpToolCatalog.toolsFor(writeEnabled = false, clipboardEnabled = false, comicLibraryEnabled = true).map { it.name }.toSet()
        assertTrue("get_comic_library_status" in roTools)
        assertFalse("sync_comic_library" in roTools)
        val (statusErr, _) = h.callTool("get_comic_library_status")
        assertFalse(statusErr)
        val (roErr, roBody) = h.callTool("sync_comic_library")
        assertTrue(roErr)
        assertEquals("READ_ONLY", roBody["code"]?.jsonPrimitive?.content)

        h.settingsStore.setWriteEnabled(true)
        val rwTools = McpToolCatalog.toolsFor(writeEnabled = true, clipboardEnabled = false, comicLibraryEnabled = true).map { it.name }.toSet()
        assertTrue("sync_comic_library" in rwTools)
        val (syncErr, _) = h.callTool(
            "sync_comic_library",
            buildJsonObject {
                put("rescan_sources", true)
                put("enrich_metadata", true)
                put("index_semantic", true)
                put("sync_drive", false)
                put("wait", true)
            },
        )
        assertFalse(syncErr)
        assertTrue("sync:rescan=true,meta=true,sem=true,drive=false,wait=true" in calls)
    }
}
