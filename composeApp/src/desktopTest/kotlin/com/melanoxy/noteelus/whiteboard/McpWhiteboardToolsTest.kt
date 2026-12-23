package com.melanoxy.noteelus.whiteboard

import com.melanoxy.noteelus.core.crypto.CipherAvailability
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.mcp.DesktopMcpAttachmentPort
import com.melanoxy.noteelus.data.mcp.DesktopMcpClipboardPort
import com.melanoxy.noteelus.data.mcp.McpActivityEntry
import com.melanoxy.noteelus.data.mcp.McpServerEngine
import com.melanoxy.noteelus.data.mcp.McpSettingsStore
import com.melanoxy.noteelus.data.mcp.McpUiActionsPort
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardJsonCodec
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class McpWhiteboardToolsTest {

    private val cleanups = mutableListOf<() -> Unit>()

    @AfterTest
    fun tearDown() {
        cleanups.asReversed().forEach { runCatching(it) }
        cleanups.clear()
    }

    private fun rpc(engine: McpServerEngine, method: String, params: JsonObject = JsonObject(emptyMap())): JsonObject = runBlocking {
        val raw = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", method)
            put("params", params)
        }
        val respStr = engine.handleRawJson(raw.toString())!!
        kotlinx.serialization.json.Json.parseToJsonElement(respStr).jsonObject
    }

    private fun callTool(engine: McpServerEngine, name: String, args: JsonObject): JsonObject {
        val res = rpc(
            engine,
            "tools/call",
            buildJsonObject {
                put("name", name)
                put("arguments", args)
            },
        )
        return res["result"]!!.jsonObject
    }

    @Test
    fun createReadUpdateWhiteboardToolsWorkWithOptimisticLockingAndSecurityGuards() = runBlocking {
        val tempDir = Files.createTempDirectory("noteelus-mcp-wb-test").toFile()
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val deviceSettings = InMemoryDeviceSettings()
        val settingsStore = McpSettingsStore(deviceSettings).apply {
            setEnabled(true)
            setWriteEnabled(true)
        }
        val appLock = AppLock(store = InMemoryLockStore(), driveAuth = null, scope = scope, iterations = 1_000)
        val storageDir = File(tempDir, "files").apply { mkdirs() }
        val storage: FileStorageManager = FolderFileStorageManager(storageDir)
        val versionHistory = NoteVersionHistoryStore(storage)
        val cipher = (ContainerCipher.onThisSystem() as? CipherAvailability.Available)?.cipher
        val vault = ContainerVault(cipher, db, scope, SealedFiles(storageDir.absolutePath), deviceSettings, versionHistory = versionHistory)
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
        val whiteboardStorage = WhiteboardStorageService(storage, noteFiles, vault, versionHistory)
        cleanups += {
            scope.cancel()
            db.close()
            tempDir.deleteRecursively()
        }

        val engine = McpServerEngine(
            noteRepository = repo,
            containerDao = db.containerDao(),
            documentFileDao = db.documentFileDao(),
            agendaRepository = null,
            versionHistoryStore = versionHistory,
            settingsStore = settingsStore,
            appLock = appLock,
            attachmentPort = DesktopMcpAttachmentPort(storage, noteFiles, vault),
            clipboardPort = DesktopMcpClipboardPort { null },
            uiActions = object : McpUiActionsPort {
                override suspend fun openNote(noteId: Long, focusWindow: Boolean) = true
                override fun onActivity(entry: McpActivityEntry) = Unit
            },
            whiteboardStorage = whiteboardStorage,
        )

        repo.ensureDefaultSpace("Personal")

        // 1. Create standalone whiteboard with initial element
        val initDoc = WhiteboardDocument(
            elements = listOf(
                BoardElement.Shape(id = "el_api", x = 50f, y = 40f, width = 160f, height = 70f, text = "API Gateway"),
            ),
        )
        val initDocJson = WhiteboardJsonCodec.encodeToJsonElement(initDoc)
        val createResult = callTool(
            engine,
            "create_whiteboard",
            buildJsonObject {
                put("title", "Architecture Canvas")
                put("document", initDocJson)
            },
        )
        assertFalse(createResult["isError"]?.jsonPrimitive?.content == "true", "Unexpected error: $createResult")
        val createPayload = kotlinx.serialization.json.Json.parseToJsonElement(
            createResult["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        ).jsonObject
        val boardUuid = createPayload["uuid"]!!.jsonPrimitive.content
        val boardId = createPayload["note_id"]!!.jsonPrimitive.content.toLong()
        val initialHash = createPayload["content_hash"]!!.jsonPrimitive.content
        assertEquals(1, createPayload["element_count"]!!.jsonPrimitive.int)

        val createdNote = assertNotNull(repo.getNoteById(boardId).first())
        assertTrue(isStandaloneWhiteboardNote(createdNote.content))
        assertEquals(NoteIcon.Whiteboard.wireValue, createdNote.icon)

        // 2. Read whiteboard via MCP
        val readResult = callTool(engine, "read_whiteboard", buildJsonObject { put("uuid", boardUuid) })
        val readPayload = kotlinx.serialization.json.Json.parseToJsonElement(
            readResult["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        ).jsonObject
        assertEquals(1, readPayload["element_count"]!!.jsonPrimitive.int)
        assertEquals("true", readPayload["is_standalone"]!!.jsonPrimitive.content)

        // 3. Incremental update: add sticky + change backdrop to GRID
        val stickyJson = WhiteboardJsonCodec.encodeToJsonElement(
            WhiteboardDocument(
                elements = listOf(BoardElement.StickyNote(id = "el_sticky", x = 280f, y = 40f, text = "Review rate limit")),
            )
        ).jsonObject["elements"]!!.jsonArray
        val updateResult = callTool(
            engine,
            "update_whiteboard",
            buildJsonObject {
                put("uuid", boardUuid)
                put("base_hash", initialHash)
                put("add_elements", stickyJson)
                put("backdrop", "grid")
            },
        )
        assertFalse(updateResult["isError"]?.jsonPrimitive?.content == "true", "Unexpected update error: $updateResult")
        val updatePayload = kotlinx.serialization.json.Json.parseToJsonElement(
            updateResult["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        ).jsonObject
        assertEquals(2, updatePayload["element_count"]!!.jsonPrimitive.int)

        // Re-read & verify element count + GRID backdrop + version snapshot saved
        val readAfter = callTool(engine, "read_whiteboard", buildJsonObject { put("uuid", boardUuid) })
        val readAfterDoc = kotlinx.serialization.json.Json.parseToJsonElement(
            readAfter["content"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        ).jsonObject["document"]!!.jsonObject
        assertEquals(BoardBackdrop.GRID.name, readAfterDoc["backdrop"]!!.jsonPrimitive.content)
        assertEquals(1, versionHistory.snapshotsFor(boardUuid).size)

        // 4. Stale base_hash must be rejected with HASH_MISMATCH
        val conflictResult = callTool(
            engine,
            "update_whiteboard",
            buildJsonObject {
                put("uuid", boardUuid)
                put("base_hash", initialHash)
                put("remove_element_ids", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("el_api")) })
            },
        )
        assertEquals("true", conflictResult["isError"]!!.jsonPrimitive.content)

        // 5. Keychain target is forbidden
        val spaceId = db.spaceDao().liveSpaces().first().id
        db.containerDao().insertLast(ContainerEntity(name = "Trousseau", spaceId = spaceId, isEncrypted = true, isKeychain = true))
        val kcResult = callTool(
            engine,
            "create_whiteboard",
            buildJsonObject {
                put("title", "Blocked")
                put("container", "Trousseau")
            },
        )
        assertEquals("true", kcResult["isError"]!!.jsonPrimitive.content)

        // 6. Read-only mode blocks writes
        settingsStore.setWriteEnabled(false)
        val roResult = callTool(engine, "create_whiteboard", buildJsonObject { put("title", "Blocked RO") })
        assertEquals("true", roResult["isError"]!!.jsonPrimitive.content)
    }
}
