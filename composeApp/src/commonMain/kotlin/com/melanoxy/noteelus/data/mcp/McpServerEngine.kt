package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.data.drive.md5Hex
import com.melanoxy.noteelus.data.drive.mimeTypeOf
import com.melanoxy.noteelus.data.local.dao.ContainerDao
import com.melanoxy.noteelus.data.local.dao.DocumentFileDao
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.holdsItsText
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import com.melanoxy.noteelus.data.services.NoteSnapshotReason
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.notee.NoteeLinked
import com.melanoxy.noteelus.notee.NoteeNoteLink
import com.melanoxy.noteelus.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.notee.noteeExportedSchemaOf
import com.melanoxy.noteelus.notee.noteeLinkedValuesOf
import com.melanoxy.noteelus.notee.parseNoteeBlocksUnprobed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.uuid.Uuid

class McpServerEngine(
    private val noteRepository: NoteRepository,
    private val containerDao: ContainerDao,
    private val documentFileDao: DocumentFileDao?,
    private val agendaRepository: AgendaRepository?,
    private val versionHistoryStore: NoteVersionHistoryStore,
    private val settingsStore: McpSettingsStore,
    private val appLock: AppLock? = null,
    private val attachmentPort: McpAttachmentPort = UnavailableMcpAttachmentPort,
    private val clipboardPort: McpClipboardPort = UnavailableMcpClipboardPort,
    private val uiActions: McpUiActionsPort = NoOpMcpUiActionsPort,
    private val appVersion: String = "1.0.0",
    private val clock: Clock = Clock.System,
    private val onLocalMutation: () -> Unit = {},
) {

    /**
     * Handles a raw JSON-RPC 2.0 body (single object or batch array).
     * Returns serialized JSON response, or `null` when only notifications were received.
     */
    suspend fun handleRawJson(rawBody: String): String? {
        val parsed = try {
            mcpJson.parseToJsonElement(rawBody)
        } catch (e: Exception) {
            val err = jsonRpcFailure(null, JSON_RPC_PARSE_ERROR, "Parse error: ${e.message ?: "invalid JSON"}")
            return mcpJson.encodeToString(JsonRpcResponse.serializer(), err)
        }
        return when (parsed) {
            is JsonObject -> {
                val resp = handleMessageObject(parsed) ?: return null
                mcpJson.encodeToString(JsonRpcResponse.serializer(), resp)
            }
            is JsonArray -> {
                if (parsed.isEmpty()) {
                    val err = jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Empty JSON-RPC batch")
                    return mcpJson.encodeToString(JsonRpcResponse.serializer(), err)
                }
                val responses = parsed.mapNotNull { item ->
                    val obj = item as? JsonObject
                        ?: return@mapNotNull jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Batch item must be a JSON object")
                    handleMessageObject(obj)
                }
                if (responses.isEmpty()) null
                else mcpJson.encodeToString(JsonArray.serializer(), buildJsonArray {
                    responses.forEach { add(mcpJson.encodeToJsonElement(it)) }
                })
            }
            else -> {
                val err = jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Request must be a JSON object or array")
                mcpJson.encodeToString(JsonRpcResponse.serializer(), err)
            }
        }
    }

    suspend fun handleMessageObject(req: JsonObject): JsonRpcResponse? {
        val id = req["id"]
        val isNotification = id == null
        val jsonrpc = req["jsonrpc"]?.jsonPrimitive?.contentOrNull
        val method = req["method"]?.jsonPrimitive?.contentOrNull
        if (jsonrpc != JSON_RPC_VERSION || method.isNullOrBlank()) {
            return if (isNotification) null
            else jsonRpcFailure(id, JSON_RPC_INVALID_REQUEST, "Invalid JSON-RPC 2.0 request")
        }
        val params = req["params"] as? JsonObject ?: JsonObject(emptyMap())

        return try {
            when (method) {
                "initialize" -> jsonRpcSuccess(id, handleInitialize(params))
                "notifications/initialized", "notifications/cancelled" -> null
                "ping" -> if (isNotification) null else jsonRpcSuccess(id, JsonObject(emptyMap()))
                "tools/list" -> {
                    val cfg = settingsStore.current
                    val tools = McpToolCatalog.toolsFor(
                        writeEnabled = cfg.writeEnabled,
                        clipboardEnabled = cfg.clipboardEnabled && clipboardPort.isAvailable,
                    )
                    jsonRpcSuccess(id, buildJsonObject {
                        put("tools", mcpJson.encodeToJsonElement(tools))
                    })
                }
                "tools/call" -> {
                    val gateError = checkExecutionGate(id, isWrite = false)
                    if (gateError != null) return gateError
                    val toolName = params.str("name")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'name' in tools/call")
                    val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                    val result = executeToolCall(toolName, args)
                    jsonRpcSuccess(id, mcpJson.encodeToJsonElement(result))
                }
                "resources/list" -> jsonRpcSuccess(id, buildJsonObject {
                    put("resources", mcpJson.encodeToJsonElement(McpToolCatalog.RESOURCES))
                })
                "resources/read" -> {
                    val gateError = checkExecutionGate(id, isWrite = false)
                    if (gateError != null) return gateError
                    val uri = params.str("uri")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'uri' in resources/read")
                    val contents = readResource(uri)
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Unknown resource URI: $uri")
                    jsonRpcSuccess(id, buildJsonObject {
                        put("contents", buildJsonArray { add(mcpJson.encodeToJsonElement(contents)) })
                    })
                }
                "prompts/list" -> jsonRpcSuccess(id, buildJsonObject {
                    put("prompts", mcpJson.encodeToJsonElement(McpToolCatalog.PROMPTS))
                })
                "prompts/get" -> {
                    val gateError = checkExecutionGate(id, isWrite = false)
                    if (gateError != null) return gateError
                    val name = params.str("name")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'name' in prompts/get")
                    val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                    val promptResult = getPrompt(name, args)
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Unknown prompt: $name")
                    jsonRpcSuccess(id, mcpJson.encodeToJsonElement(promptResult))
                }
                else -> {
                    if (isNotification) null
                    else jsonRpcFailure(id, JSON_RPC_METHOD_NOT_FOUND, "Method not found: $method")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ContainerLockedException) {
            jsonRpcSuccess(id, mcpJson.encodeToJsonElement(
                McpToolCallResult.error("Target encrypted container is locked. Unlock it in Noteelus first.", code = "CONTAINER_LOCKED")
            ))
        } catch (e: Exception) {
            jsonRpcFailure(id, JSON_RPC_INTERNAL_ERROR, e.message ?: "Internal MCP error")
        }
    }

    private fun handleInitialize(params: JsonObject): JsonObject {
        val requested = params.str("protocolVersion")
        val negotiated = if (requested != null && requested in MCP_SUPPORTED_PROTOCOL_VERSIONS) {
            requested
        } else {
            MCP_PROTOCOL_VERSION_LATEST
        }
        return buildJsonObject {
            put("protocolVersion", negotiated)
            put("capabilities", buildJsonObject {
                put("tools", buildJsonObject { put("listChanged", true) })
                put("resources", buildJsonObject { put("subscribe", false); put("listChanged", false) })
                put("prompts", buildJsonObject { put("listChanged", false) })
            })
            put("serverInfo", buildJsonObject {
                put("name", "noteelus")
                put("version", appVersion)
            })
            put("instructions", MCP_SERVER_INSTRUCTIONS)
        }
    }

    private fun checkExecutionGate(id: JsonElement?, isWrite: Boolean): JsonRpcResponse? {
        val cfg = settingsStore.current
        if (!cfg.enabled) {
            return jsonRpcFailure(id, MCP_ERROR_DISABLED, "Noteelus MCP server is disabled in Settings > MCP.")
        }
        if (appLock?.state?.value?.isLocked == true) {
            return jsonRpcFailure(id, MCP_ERROR_APP_LOCKED, "Noteelus is locked. Unlock Noteelus to allow MCP access.")
        }
        if (isWrite && !cfg.writeEnabled) {
            return jsonRpcFailure(id, MCP_ERROR_READ_ONLY, "Noteelus MCP is currently in Read-Only mode.")
        }
        return null
    }

    // ---- TOOL EXECUTION + ACTIVITY LOGGING ----

    private suspend fun executeToolCall(toolName: String, args: JsonObject): McpToolCallResult {
        val cfg = settingsStore.current
        val isWrite = McpToolCatalog.isWriteTool(toolName)
        if (isWrite && !cfg.writeEnabled) {
            val res = McpToolCallResult.error("Noteelus MCP is currently in Read-Only mode. Enable Read & Write in Settings > MCP.", code = "READ_ONLY")
            recordActivity(toolName, "Refused (read-only)", isWrite = true, success = false, error = "Read-only mode")
            return res
        }
        if (McpToolCatalog.isClipboardTool(toolName)) {
            if (!cfg.clipboardEnabled || !clipboardPort.isAvailable) {
                val res = McpToolCallResult.error("Maccy clipboard history access is disabled in Noteelus Settings > MCP.", code = "CLIPBOARD_DISABLED")
                recordActivity(toolName, "Refused (clipboard disabled)", isWrite = false, success = false, error = "Clipboard disabled")
                return res
            }
        }

        var activityNoteId: Long? = null
        var activityNoteTitle: String? = null
        var activitySummary: String = toolName

        val result = try {
            when (toolName) {
                "get_workspace_tree" -> toolGetWorkspaceTree(args).also { activitySummary = "Listed workspace tree" }
                "get_active_context" -> toolGetActiveContext(args).also { activitySummary = "Read active context" }
                "search_notes" -> toolSearchNotes(args).also { activitySummary = "Search « ${args.str("query").orEmpty()} »" }
                "read_note" -> toolReadNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Read « $title »"
                }
                "evaluate_note" -> toolEvaluateNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title
                    activitySummary = if (title != null) "Evaluated « $title »" else "Evaluated markdown snippet"
                }
                "create_note" -> toolCreateNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Created « $title »"
                }
                "patch_note" -> toolPatchNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Patched « $title »"
                }
                "append_note" -> toolAppendNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Updated « $title »"
                }
                "overwrite_note" -> toolOverwriteNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Overwrote « $title »"
                }
                "set_field" -> toolSetField(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Set ::var in « $title »"
                }
                "append_table_row" -> toolAppendTableRow(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Added table row in « $title »"
                }
                "update_table_cell" -> toolUpdateTableCell(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Updated table cell in « $title »"
                }
                "rename_note" -> toolRenameNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Renamed « $title »"
                }
                "move_note" -> toolMoveNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Moved « $title »"
                }
                "trash_note" -> toolTrashNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Moved « $title » to Trash"
                }
                "create_folder" -> toolCreateFolder(args).also { activitySummary = "Created folder « ${args.str("name").orEmpty()} »" }
                "create_container" -> toolCreateContainer(args).also { activitySummary = "Created container « ${args.str("name").orEmpty()} »" }
                "open_note" -> toolOpenNote(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Opened « $title »"
                }
                "get_agenda_week" -> toolGetAgendaWeek(args).also { activitySummary = "Read weekly agenda" }
                "add_agenda_task" -> toolAddAgendaTask(args).also { activitySummary = "Added agenda task « ${args.str("title").orEmpty()} »" }
                "update_agenda_task" -> toolUpdateAgendaTask(args).also { activitySummary = "Updated agenda task" }
                "delete_agenda_task" -> toolDeleteAgendaTask(args).also { activitySummary = "Deleted agenda task" }
                "set_weekly_goal" -> toolSetWeeklyGoal(args).also { activitySummary = "Updated weekly goal" }
                "place_agenda_magnet" -> toolPlaceAgendaMagnet(args).also { activitySummary = "Placed agenda magnet" }
                "toggle_agenda_magnet" -> toolToggleAgendaMagnet(args).also { activitySummary = "Updated agenda magnet" }
                "list_attachments" -> toolListAttachments(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Listed attachments of « $title »"
                }
                "read_attachment" -> toolReadAttachment(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Read attachment from « $title »"
                }
                "attach_file" -> toolAttachFile(args) { id, title ->
                    activityNoteId = id; activityNoteTitle = title; activitySummary = "Attached file to « $title »"
                }
                "search_clipboard" -> toolSearchClipboard(args).also { activitySummary = "Searched clipboard history" }
                "read_clipboard_image" -> toolReadClipboardImage(args).also { activitySummary = "Read clipboard image" }
                else -> McpToolCallResult.error("Unknown tool: $toolName", code = "UNKNOWN_TOOL")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ContainerLockedException) {
            McpToolCallResult.error("Target encrypted container is locked. Unlock it in Noteelus first.", code = "CONTAINER_LOCKED")
        } catch (e: Exception) {
            McpToolCallResult.error(e.message ?: "Tool execution failed", code = "EXECUTION_ERROR")
        }

        if (isWrite && !result.isError) {
            runCatching { onLocalMutation() }
        }
        recordActivity(
            toolName = toolName,
            summary = activitySummary,
            isWrite = isWrite,
            success = !result.isError,
            noteId = activityNoteId,
            noteTitle = activityNoteTitle,
            error = if (result.isError) result.content.firstOrNull()?.text?.take(200) else null,
        )
        return result
    }

    private fun recordActivity(
        toolName: String,
        summary: String,
        isWrite: Boolean,
        success: Boolean,
        noteId: Long? = null,
        noteTitle: String? = null,
        error: String? = null,
    ) {
        uiActions.onActivity(
            McpActivityEntry(
                id = Uuid.random().toString(),
                timestampMs = clock.now().toEpochMilliseconds(),
                toolName = toolName,
                summary = summary,
                isWrite = isWrite,
                success = success,
                noteId = noteId,
                noteTitle = noteTitle,
                errorMessage = error,
            )
        )
    }

    // ---- ACCESSIBLE TREE & NOTE RESOLUTION ----

    private data class ResolvedNote(
        val space: SpaceEntity,
        val container: ContainerEntity?,
        val folder: FolderEntity?,
        val note: NoteEntity,
        val content: String,
        val pathLabel: String,
    ) {
        val isEncrypted: Boolean get() = container?.isEncrypted == true
        val encryptedContainerUuid: String? get() = container?.takeIf { it.isEncrypted }?.uuid
        val place: NotePlace
            get() = when {
                folder != null -> NotePlace.Folder(folder.id)
                container != null -> NotePlace.Container(container.id)
                else -> error("Note ${note.id} has neither folder nor container")
            }
    }

    private suspend fun allowedSpacesTree(): SpacesTree {
        val cfg = settingsStore.current
        val full = noteRepository.getSpacesTreeFlow().first()
        val allowedBranches = full.spaces.filter { cfg.isSpaceAllowed(it.space.uuid) }.map { branch ->
            val sanitizedContainers = branch.tree.containers.filterNot { it.container.isKeychain }
            branch.copy(tree = branch.tree.copy(containers = sanitizedContainers))
        }
        val activeId = full.activeSpaceId?.takeIf { id -> allowedBranches.any { it.space.id == id } }
            ?: allowedBranches.firstOrNull()?.space?.id
        return SpacesTree(spaces = allowedBranches, activeSpaceId = activeId)
    }

    private suspend fun loadContentFor(note: NoteEntity): String {
        val openState = noteRepository.noteEditorSession.editorStateFlow.value
        if (openState.noteId == note.id) return openState.textFieldValue.text
        if (note.holdsItsText) return note.content
        return noteRepository.withTheirTexts(listOf(note)).firstOrNull()?.content.orEmpty()
    }

    private suspend fun resolveAccessibleNote(
        uuid: String?,
        noteId: Long?,
        tree: SpacesTree? = null,
    ): ResolvedNote? {
        if (uuid.isNullOrBlank() && noteId == null) return null
        val spacesTree = tree ?: allowedSpacesTree()
        for (branch in spacesTree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain || cb.isLocked) continue
                for (fb in cb.folders) {
                    val found = fb.notes.firstOrNull { matchesNoteRef(it, uuid, noteId) }
                    if (found != null) {
                        val content = loadContentFor(found)
                        return ResolvedNote(
                            space = branch.space,
                            container = cb.container,
                            folder = fb.folder,
                            note = found,
                            content = content,
                            pathLabel = "${branch.space.name} / ${cb.container.name} / ${fb.folder.name}",
                        )
                    }
                }
                val direct = cb.notes.firstOrNull { matchesNoteRef(it, uuid, noteId) }
                if (direct != null) {
                    val content = loadContentFor(direct)
                    return ResolvedNote(
                        space = branch.space,
                        container = cb.container,
                        folder = null,
                        note = direct,
                        content = content,
                        pathLabel = "${branch.space.name} / ${cb.container.name}",
                    )
                }
            }
            for (fb in branch.tree.folders) {
                val found = fb.notes.firstOrNull { matchesNoteRef(it, uuid, noteId) }
                if (found != null) {
                    val content = loadContentFor(found)
                    return ResolvedNote(
                        space = branch.space,
                        container = null,
                        folder = fb.folder,
                        note = found,
                        content = content,
                        pathLabel = "${branch.space.name} / ${fb.folder.name}",
                    )
                }
            }
        }
        return null
    }

    private fun matchesNoteRef(note: NoteEntity, uuid: String?, noteId: Long?): Boolean {
        if (!uuid.isNullOrBlank() && note.uuid.equals(uuid.trim(), ignoreCase = true)) return true
        if (noteId != null && note.id == noteId) return true
        return false
    }

    private fun findSpaceBranch(tree: SpacesTree, spaceRef: String?): SpaceBranch? {
        if (spaceRef.isNullOrBlank()) return tree.activeBranch()
        val needle = spaceRef.trim()
        return tree.spaces.firstOrNull { it.space.uuid.equals(needle, ignoreCase = true) }
            ?: tree.spaces.firstOrNull { it.space.name.equals(needle, ignoreCase = true) }
    }

    private suspend fun buildLinkedNotesResolver(
        currentNoteUuid: String?,
        tree: SpacesTree,
    ): (NoteeNoteLink) -> NoteeLinked {
        // Pre-resolve every accessible note UUID in allowed Spaces (keychain & locked excluded)
        val accessibleByUuid = HashMap<String, Pair<NoteEntity, String>>()
        val lockedUuids = HashSet<String>()
        for (branch in tree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain) continue
                if (cb.isLocked) {
                    // Collect locked note UUIDs is intentionally avoided to prevent leaking locked container structure
                    continue
                }
                for (fb in cb.folders) {
                    for (n in fb.notes) accessibleByUuid[n.uuid.lowercase()] = n to loadContentFor(n)
                }
                for (n in cb.notes) accessibleByUuid[n.uuid.lowercase()] = n to loadContentFor(n)
            }
            for (fb in branch.tree.folders) {
                for (n in fb.notes) accessibleByUuid[n.uuid.lowercase()] = n to loadContentFor(n)
            }
        }
        // Check locked UUIDs only if explicitly referenced by a ::note directive
        return { link ->
            val targetUuid = link.uuid.lowercase()
            if (currentNoteUuid != null && targetUuid == currentNoteUuid.lowercase()) {
                NoteeLinked.Itself
            } else {
                val entry = accessibleByUuid[targetUuid]
                if (entry != null) {
                    val (targetNote, targetText) = entry
                    val values = noteeLinkedValuesOf(parseNoteeBlocksUnprobed(targetText), link.name)
                    NoteeLinked.Found(targetNote.id, targetNote.title, targetNote.deletedAt != null, values)
                } else if (targetUuid in lockedUuids) {
                    NoteeLinked.Locked
                } else {
                    NoteeLinked.Absent
                }
            }
        }
    }

    private suspend fun fileNamesByStoredName(): Map<String, String> {
        val docs = documentFileDao?.getAllDocumentFilesFlow()?.first().orEmpty()
        val map = HashMap<String, String>(docs.size)
        for (doc in docs) {
            val stored = doc.filePath.substringAfterLast('/').substringAfterLast('\\')
            if (stored.isNotEmpty() && doc.fileName.isNotBlank() && stored !in map) {
                map[stored] = doc.fileName
            }
        }
        return map
    }

    // ---- DISCOVERY & READ TOOLS ----

    private suspend fun toolGetWorkspaceTree(args: JsonObject): McpToolCallResult {
        val tree = allowedSpacesTree()
        val spaceFilter = args.str("space")
        val includeNotes = args.bool("include_notes") ?: true
        val branches = if (!spaceFilter.isNullOrBlank()) {
            val found = findSpaceBranch(tree, spaceFilter)
                ?: return McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            listOf(found)
        } else {
            tree.spaces
        }
        val openNoteId = noteRepository.noteEditorSession.openNoteId

        suspend fun noteSummaryJson(note: NoteEntity): JsonObject {
            val text = if (note.holdsItsText || openNoteId == note.id) loadContentFor(note) else null
            val schema = text?.let(::noteeExportedSchemaOf)
            return buildJsonObject {
                put("note_id", note.id)
                put("uuid", note.uuid)
                put("title", note.title.ifBlank { "Untitled" })
                put("favorite", note.isFavorite)
                if (!note.icon.isNullOrBlank()) put("icon", note.icon)
                put("updated_at_ms", note.updatedInstant.toEpochMilliseconds())
                if (note.id == openNoteId) put("is_open", true)
                if (schema != null) {
                    if (schema.vars.isNotEmpty()) {
                        put("vars", buildJsonArray { schema.vars.forEach { add(JsonPrimitive(it)) } })
                    }
                    if (schema.tables.isNotEmpty()) {
                        put("tables", buildJsonArray { schema.tables.forEach { add(JsonPrimitive(it.name)) } })
                    }
                }
            }
        }

        val payload = buildJsonObject {
            put("active_space_id", tree.activeSpaceId)
            put("spaces", buildJsonArray {
                for (branch in branches) {
                    add(buildJsonObject {
                        put("space_id", branch.space.id)
                        put("uuid", branch.space.uuid)
                        put("name", branch.space.name)
                        put("is_active", branch.space.id == tree.activeSpaceId)
                        put("containers", buildJsonArray {
                            for (cb in branch.tree.containers) {
                                if (cb.container.isKeychain) continue
                                add(buildJsonObject {
                                    put("container_id", cb.container.id)
                                    put("uuid", cb.container.uuid)
                                    put("name", cb.container.name)
                                    put("color", cb.container.color.name)
                                    put("is_encrypted", cb.container.isEncrypted)
                                    put("is_locked", cb.isLocked)
                                    if (!cb.isLocked) {
                                        put("folders", buildJsonArray {
                                            for (fb in cb.folders) {
                                                add(buildJsonObject {
                                                    put("folder_id", fb.folder.id)
                                                    put("uuid", fb.folder.uuid)
                                                    put("name", fb.folder.name)
                                                    put("note_count", fb.notes.size)
                                                    if (includeNotes) {
                                                        put("notes", buildJsonArray {
                                                            for (n in fb.notes) add(noteSummaryJson(n))
                                                        })
                                                    }
                                                })
                                            }
                                        })
                                        if (includeNotes) {
                                            put("notes", buildJsonArray {
                                                for (n in cb.notes) add(noteSummaryJson(n))
                                            })
                                        } else {
                                            put("direct_note_count", cb.notes.size)
                                        }
                                    }
                                })
                            }
                        })
                        put("folders", buildJsonArray {
                            for (fb in branch.tree.folders) {
                                add(buildJsonObject {
                                    put("folder_id", fb.folder.id)
                                    put("uuid", fb.folder.uuid)
                                    put("name", fb.folder.name)
                                    put("note_count", fb.notes.size)
                                    if (includeNotes) {
                                        put("notes", buildJsonArray {
                                            for (n in fb.notes) add(noteSummaryJson(n))
                                        })
                                    }
                                })
                            }
                        })
                    })
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolGetActiveContext(args: JsonObject): McpToolCallResult {
        val includeContent = args.bool("include_content") ?: true
        val tree = allowedSpacesTree()
        val activeBranch = tree.activeBranch()
        val openNoteId = noteRepository.noteEditorSession.openNoteId
        val resolvedOpen = if (openNoteId != null) resolveAccessibleNote(null, openNoteId, tree) else null
        val today = AgendaDate.today(clock)

        val payload = buildJsonObject {
            put("today", today.toIso())
            put("current_week_iso", today.isoWeekKey())
            if (activeBranch != null) {
                put("active_space", buildJsonObject {
                    put("space_id", activeBranch.space.id)
                    put("uuid", activeBranch.space.uuid)
                    put("name", activeBranch.space.name)
                })
            } else {
                put("active_space", JsonNull)
            }
            if (resolvedOpen != null) {
                val hash = md5Hex(resolvedOpen.content)
                put("open_note", buildJsonObject {
                    put("note_id", resolvedOpen.note.id)
                    put("uuid", resolvedOpen.note.uuid)
                    put("title", resolvedOpen.note.title.ifBlank { "Untitled" })
                    put("path", resolvedOpen.pathLabel)
                    put("space", resolvedOpen.space.name)
                    put("is_encrypted", resolvedOpen.isEncrypted)
                    put("content_hash", hash)
                    put("length", resolvedOpen.content.length)
                    if (includeContent) put("content", resolvedOpen.content)
                })
            } else {
                put("open_note", JsonNull)
            }
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolSearchNotes(args: JsonObject): McpToolCallResult {
        val query = args.str("query")?.trim().orEmpty()
        if (query.isEmpty()) return McpToolCallResult.error("query must not be empty.", code = "INVALID_PARAMS")
        val spaceFilter = args.str("space")
        val maxResults = (args.int("max_results") ?: 30).coerceIn(1, 100)
        val tree = allowedSpacesTree()
        val filteredTree = if (!spaceFilter.isNullOrBlank()) {
            val branch = findSpaceBranch(tree, spaceFilter)
                ?: return McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            SpacesTree(spaces = listOf(branch), activeSpaceId = branch.space.id)
        } else {
            tree
        }

        // Decrypt unlocked non-keychain encrypted note bodies into memory for DeepSearchEngine
        val unlockedBodies = HashMap<Long, String>()
        val uuidByNoteId = HashMap<Long, String>()
        for (branch in filteredTree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain || cb.isLocked) continue
                val notesInCb = cb.notes + cb.folders.flatMap { it.notes }
                notesInCb.forEach { uuidByNoteId[it.id] = it.uuid }
                if (cb.container.isEncrypted && notesInCb.isNotEmpty()) {
                    val opened = noteRepository.withTheirTexts(notesInCb)
                    opened.forEach { unlockedBodies[it.id] = it.content }
                }
            }
            for (fb in branch.tree.folders) {
                fb.notes.forEach { uuidByNoteId[it.id] = it.uuid }
            }
        }
        val editorState = noteRepository.noteEditorSession.editorStateFlow.value
        val corpus = buildDeepSearchCorpus(
            spacesTree = filteredTree,
            fileNamesByStoredName = fileNamesByStoredName(),
            unlockedEncryptedBodies = unlockedBodies,
            activeEditorNoteId = editorState.noteId,
            activeEditorText = editorState.noteId?.let { editorState.textFieldValue.text },
        )
        val results = DeepSearchEngine.search(
            corpus = corpus,
            rawQuery = query,
            scope = DeepSearchScope.ALL_SPACES,
            maxPerNote = 5,
            maxTotal = maxResults,
        )
        val payload = buildJsonObject {
            put("query", results.query)
            put("total_notes", results.totalNotes)
            put("total_files", results.totalFiles)
            put("total_occurrences", results.totalOccurrences)
            put("locked_container_count", results.lockedContainerCount)
            put("groups", buildJsonArray {
                for (group in results.groups) {
                    add(buildJsonObject {
                        put("space", group.spaceName)
                        put("occurrences", buildJsonArray {
                            for (occ in group.occurrences) {
                                add(buildJsonObject {
                                    put("kind", occ.kind.name.lowercase())
                                    put("note_id", occ.noteId)
                                    uuidByNoteId[occ.noteId]?.let { put("note_uuid", it) }
                                    put("note_title", occ.noteTitle)
                                    put("path", occ.pathLabel)
                                    put("is_encrypted", occ.isUnlockedEncrypted)
                                    occ.lineNumber?.let { put("line", it) }
                                    put("snippet", occ.snippet)
                                    occ.fileDisplayName?.let { put("file_name", it) }
                                    occ.fileStoredName?.let { put("stored_name", it) }
                                })
                            }
                        })
                    })
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolReadNote(
        args: JsonObject,
        onResolved: (Long, String) -> Unit,
    ): McpToolCallResult {
        val tree = allowedSpacesTree()
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"), tree)
            ?: return McpToolCallResult.error("Note not found, locked, in Keychain, or outside allowed Spaces.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val includeNotee = args.bool("include_notee") ?: true
        val hash = md5Hex(resolved.content)
        val namesMap = fileNamesByStoredName()
        val attachments = extractAttachments(resolved.content, namesMap)
        val inspection = if (includeNotee) {
            NoteeMcpInspector.inspect(resolved.content, buildLinkedNotesResolver(resolved.note.uuid, tree))
        } else null

        val payload = buildJsonObject {
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
            put("space", resolved.space.name)
            put("space_uuid", resolved.space.uuid)
            put("path", resolved.pathLabel)
            put("favorite", resolved.note.isFavorite)
            if (!resolved.note.icon.isNullOrBlank()) put("icon", resolved.note.icon)
            put("is_encrypted", resolved.isEncrypted)
            put("updated_at_ms", resolved.note.updatedInstant.toEpochMilliseconds())
            put("content_hash", hash)
            put("content", resolved.content)
            put("attachments", buildJsonArray {
                for (att in attachments) {
                    add(buildJsonObject {
                        put("stored_name", att.storedName)
                        put("display_name", att.displayName)
                        att.legend?.let { put("legend", it) }
                        put("mime_type", att.mimeType)
                    })
                }
            })
            if (inspection != null) {
                put("notee", inspection.toJson())
            }
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolEvaluateNote(
        args: JsonObject,
        onResolved: (Long?, String?) -> Unit,
    ): McpToolCallResult {
        val rawMarkdown = args.str("markdown")
        val tree = allowedSpacesTree()
        if (rawMarkdown != null) {
            onResolved(null, null)
            val inspection = NoteeMcpInspector.inspect(rawMarkdown, buildLinkedNotesResolver(null, tree))
            return McpToolCallResult.json(inspection.toJson())
        }
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"), tree)
            ?: return McpToolCallResult.error("Provide either 'uuid'/'note_id' of an accessible note or 'markdown'.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val inspection = NoteeMcpInspector.inspect(resolved.content, buildLinkedNotesResolver(resolved.note.uuid, tree))
        val payload = buildJsonObject {
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
            put("content_hash", md5Hex(resolved.content))
            put("notee", inspection.toJson())
        }
        return McpToolCallResult.json(payload)
    }

    // ---- ATOMIC NOTE & STRUCTURE WRITE TOOLS ----

    private suspend fun resolveOrCreateDestination(
        spaceRef: String?,
        containerRef: String?,
        containerColorRaw: String?,
        folderRef: String?,
        createMissing: Boolean,
        fallbackInbox: Boolean,
    ): Pair<SpaceBranch, NotePlace>? {
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, spaceRef) ?: return null
        val targetContainer = if (!containerRef.isNullOrBlank()) {
            val existing = branch.tree.containers.firstOrNull {
                !it.container.isKeychain && (
                    it.container.uuid.equals(containerRef.trim(), ignoreCase = true) ||
                        it.container.name.equals(containerRef.trim(), ignoreCase = true)
                    )
            }
            if (existing != null) {
                if (existing.isLocked) throw ContainerLockedException()
                existing.container
            } else if (createMissing) {
                val color = parseContainerColor(containerColorRaw)
                val newId = containerDao.insertLast(
                    ContainerEntity(name = containerRef.trim(), color = color, spaceId = branch.space.id)
                )
                ContainerEntity(id = newId, name = containerRef.trim(), color = color, spaceId = branch.space.id)
            } else {
                return null
            }
        } else null

        if (!folderRef.isNullOrBlank()) {
            val wanted = folderRef.trim()
            val foldersPool = if (targetContainer != null) {
                branch.tree.containers.firstOrNull { it.container.id == targetContainer.id }?.folders.orEmpty()
            } else {
                branch.tree.folders
            }
            val existingFolder = foldersPool.firstOrNull {
                it.folder.uuid.equals(wanted, ignoreCase = true) || it.folder.name.equals(wanted, ignoreCase = true)
            }
            val folderId = existingFolder?.folder?.id ?: if (createMissing) {
                noteRepository.createFolder(
                    FolderEntity(
                        name = wanted,
                        containerId = targetContainer?.id,
                        spaceId = if (targetContainer == null) branch.space.id else null,
                    )
                )
            } else {
                return null
            }
            if (folderId <= 0L) throw ContainerLockedException()
            return branch to NotePlace.Folder(folderId)
        }

        if (targetContainer != null) {
            return branch to NotePlace.Container(targetContainer.id)
        }

        if (!fallbackInbox) return null
        val existingInbox = branch.tree.folders.firstOrNull { it.folder.name.equals("Inbox", ignoreCase = true) }
        val inboxId = existingInbox?.folder?.id ?: noteRepository.createFolder(
            FolderEntity(name = "Inbox", containerId = null, spaceId = branch.space.id)
        )
        return branch to NotePlace.Folder(inboxId)
    }

    private suspend fun toolCreateNote(
        args: JsonObject,
        onCreated: (Long, String) -> Unit,
    ): McpToolCallResult {
        val title = args.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return McpToolCallResult.error("title must not be empty.", code = "INVALID_PARAMS")
        val content = args.str("content").orEmpty()
        val dest = resolveOrCreateDestination(
            spaceRef = args.str("space"),
            containerRef = args.str("container"),
            containerColorRaw = args.str("container_color"),
            folderRef = args.str("folder"),
            createMissing = true,
            fallbackInbox = true,
        ) ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val (branch, place) = dest
        if (noteRepository.isKeychainPlace(place)) {
            return McpToolCallResult.error("Creating notes inside a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
        }
        val uuid = Uuid.random().toString()
        val favorite = args.bool("favorite") ?: false
        val noteId = noteRepository.createNote(
            place = place,
            title = title,
            content = content,
            uuid = uuid,
            isFavorite = favorite,
            updatedInstant = clock.now(),
        )
        val icon = args.str("icon")?.trim()?.takeIf { it.isNotEmpty() }
        if (icon != null) noteRepository.setNoteIcon(noteId, icon, null)
        if (args.bool("open") == true) {
            uiActions.openNote(noteId, focusWindow = true)
        }
        onCreated(noteId, title)
        val tree = allowedSpacesTree()
        val inspection = NoteeMcpInspector.inspect(content, buildLinkedNotesResolver(uuid, tree))
        return McpToolCallResult.json(buildJsonObject {
            put("note_id", noteId)
            put("uuid", uuid)
            put("title", title)
            put("space", branch.space.name)
            put("content_hash", md5Hex(content))
            put("diagnostics", inspection.diagnosticsToJson())
        })
    }

    private suspend fun mutateNoteContent(
        args: JsonObject,
        requireBaseHash: Boolean,
        onResolved: (Long, String) -> Unit,
        transform: (currentContent: String) -> Pair<String?, String?>, // (newContent, errorMessage)
    ): McpToolCallResult {
        val tree = allowedSpacesTree()
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"), tree)
            ?: return McpToolCallResult.error("Note not found, locked, in Keychain, or outside allowed Spaces.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)

        val expectedHash = args.str("base_hash")?.trim()?.takeIf { it.isNotEmpty() }
        if (requireBaseHash && expectedHash == null) {
            return McpToolCallResult.error("base_hash is required (read the note first with read_note).", code = "BASE_HASH_REQUIRED")
        }

        var conflictHash: String? = null
        var transformError: String? = null
        var preEditContent: String? = null
        var postEditContent: String? = null

        val applied = noteRepository.transformNoteContent(resolved.note.id) { current ->
            val currentHash = md5Hex(current)
            if (expectedHash != null && !expectedHash.equals(currentHash, ignoreCase = true)) {
                conflictHash = currentHash
                return@transformNoteContent null
            }
            val (next, err) = transform(current)
            if (err != null || next == null) {
                transformError = err ?: "Unable to compute updated note content."
                return@transformNoteContent null
            }
            preEditContent = current
            postEditContent = next
            next
        }

        if (conflictHash != null) {
            return McpToolCallResult.error(
                message = "Conflict: note changed since you last read it. Call read_note again before retrying.",
                code = "HASH_MISMATCH",
                details = buildJsonObject {
                    put("expected_hash", expectedHash)
                    put("current_hash", conflictHash)
                },
            )
        }
        if (transformError != null) {
            return McpToolCallResult.error(transformError!!, code = "EDIT_FAILED")
        }
        if (!applied) {
            return McpToolCallResult.error("Failed to apply edit to note.", code = "EDIT_FAILED")
        }

        val before = preEditContent
        val after = postEditContent ?: resolved.content
        if (before != null && before != after) {
            val nowMs = clock.now().toEpochMilliseconds()
            versionHistoryStore.recordSnapshot(
                noteUuid = resolved.note.uuid,
                title = resolved.note.title,
                content = before,
                noteUpdatedMillis = resolved.note.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = nowMs,
                reason = NoteSnapshotReason.MCP_EDIT,
            )
        }
        val inspection = NoteeMcpInspector.inspect(after, buildLinkedNotesResolver(resolved.note.uuid, tree))
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
            put("content_hash", md5Hex(after))
            put("snapshot_saved", before != null && before != after)
            put("diagnostics", inspection.diagnosticsToJson())
            if (inspection.fields.isNotEmpty() || inspection.tables.isNotEmpty()) {
                put("notee", inspection.toJson())
            }
        })
    }

    private suspend fun toolPatchNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val oldText = args.str("old_text") ?: return McpToolCallResult.error("Missing 'old_text'.", code = "INVALID_PARAMS")
        val newText = args.str("new_text") ?: return McpToolCallResult.error("Missing 'new_text'.", code = "INVALID_PARAMS")
        if (oldText.isEmpty()) return McpToolCallResult.error("old_text must not be empty.", code = "INVALID_PARAMS")
        val replaceAll = args.bool("replace_all") ?: false
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            val firstIdx = current.indexOf(oldText)
            if (firstIdx < 0) {
                null to "old_text not found in note."
            } else if (!replaceAll && current.indexOf(oldText, startIndex = firstIdx + oldText.length) >= 0) {
                null to "old_text matched multiple places. Provide more surrounding context or pass replace_all=true."
            } else {
                val updated = if (replaceAll) current.replace(oldText, newText)
                else current.replaceRange(firstIdx, firstIdx + oldText.length, newText)
                updated to null
            }
        }
    }

    private suspend fun toolAppendNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val markdown = args.str("markdown")?.trim('\n', '\r').orEmpty()
        if (markdown.isEmpty()) return McpToolCallResult.error("markdown must not be empty.", code = "INVALID_PARAMS")
        val prepend = args.bool("prepend") ?: false
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            val updated = when {
                current.isBlank() -> markdown
                prepend -> {
                    val sep = if (markdown.endsWith("\n")) "\n" else "\n\n"
                    markdown + sep + current.trimStart('\n', '\r')
                }
                else -> {
                    val sep = if (current.endsWith("\n\n")) "" else if (current.endsWith("\n")) "\n" else "\n\n"
                    current + sep + markdown
                }
            }
            updated to null
        }
    }

    private suspend fun toolOverwriteNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val newContent = args.str("content") ?: return McpToolCallResult.error("Missing 'content'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = true, onResolved = onResolved) { _ ->
            newContent to null
        }
    }

    private suspend fun toolSetField(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val fieldName = args.str("field_name") ?: return McpToolCallResult.error("Missing 'field_name'.", code = "INVALID_PARAMS")
        val value = args.str("value") ?: return McpToolCallResult.error("Missing 'value'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            when (val outcome = NoteeMcpInspector.setFieldValue(current, fieldName, value)) {
                is NoteeEditOutcome.Updated -> outcome.newContent to null
                is NoteeEditOutcome.Failed -> null to outcome.message
            }
        }
    }

    private suspend fun toolAppendTableRow(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val tableName = args.str("table_name")
        val tableIndex = args.int("table_index")
        val valuesMap = (args["values"] as? JsonObject)?.entries?.associate { (k, v) ->
            k to (v.jsonPrimitive.contentOrNull ?: "")
        }
        val cellsList = (args["cells"] as? JsonArray)?.map { it.jsonPrimitive.contentOrNull ?: "" }
        if (valuesMap == null && cellsList == null) {
            return McpToolCallResult.error("Provide either 'values' (column map) or 'cells' (ordered list).", code = "INVALID_PARAMS")
        }
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            when (val outcome = NoteeMcpInspector.appendTableRow(current, tableName, tableIndex, valuesMap, cellsList)) {
                is NoteeEditOutcome.Updated -> outcome.newContent to null
                is NoteeEditOutcome.Failed -> null to outcome.message
            }
        }
    }

    private suspend fun toolUpdateTableCell(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val tableName = args.str("table_name")
        val tableIndex = args.int("table_index")
        val rowIndex = args.int("row_index") ?: return McpToolCallResult.error("Missing 'row_index'.", code = "INVALID_PARAMS")
        val column = args.str("column") ?: return McpToolCallResult.error("Missing 'column'.", code = "INVALID_PARAMS")
        val value = args.str("value") ?: return McpToolCallResult.error("Missing 'value'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            when (val outcome = NoteeMcpInspector.updateTableCell(current, tableName, tableIndex, rowIndex, column, value)) {
                is NoteeEditOutcome.Updated -> outcome.newContent to null
                is NoteeEditOutcome.Failed -> null to outcome.message
            }
        }
    }

    private suspend fun toolRenameNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val newTitle = args.str("title")?.trim()?.takeIf { it.isNotEmpty() }
        val newFavorite = args.bool("favorite")
        val hasIcon = "icon" in args
        val newIcon = args.str("icon")?.trim()?.takeIf { it.isNotEmpty() }

        if (newTitle != null) noteRepository.renameNote(resolved.note.id, newTitle)
        if (newFavorite != null) noteRepository.setFavorite(resolved.note.id, newFavorite)
        if (hasIcon) noteRepository.setNoteIcon(resolved.note.id, newIcon, resolved.note.iconColor)
        val effectiveTitle = newTitle ?: resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, effectiveTitle)
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", effectiveTitle)
            put("favorite", newFavorite ?: resolved.note.isFavorite)
        })
    }

    private suspend fun toolMoveNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val tree = allowedSpacesTree()
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"), tree)
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)

        val spaceRef = args.str("space") ?: resolved.space.uuid
        val dest = resolveOrCreateDestination(
            spaceRef = spaceRef,
            containerRef = args.str("container"),
            containerColorRaw = null,
            folderRef = args.str("folder"),
            createMissing = false,
            fallbackInbox = false,
        ) ?: return McpToolCallResult.error("Target Space / Container / Folder not found or not allowed.", code = "TARGET_NOT_FOUND")
        val (targetBranch, targetPlace) = dest

        if (noteRepository.isKeychainPlace(targetPlace)) {
            return McpToolCallResult.error("Moving notes into a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
        }
        // Strict encrypted-border guard: never move a note OUT of an encrypted container via MCP
        if (resolved.isEncrypted) {
            val targetContainerId = when (targetPlace) {
                is NotePlace.Container -> targetPlace.containerId
                is NotePlace.Folder -> targetBranch.tree.containers.firstOrNull { cb ->
                    cb.folders.any { it.folder.id == targetPlace.folderId }
                }?.container?.id
            }
            if (targetContainerId != resolved.container?.id) {
                return McpToolCallResult.error(
                    "Refused: moving a note out of an encrypted container requires password confirmation in the Noteelus UI.",
                    code = "ENCRYPTED_BORDER",
                )
            }
        }
        val outcome = if (targetBranch.space.id != resolved.space.id) {
            val movedToSpace = noteRepository.moveNoteToSpace(resolved.note.id, targetBranch.space.id)
            if (movedToSpace != PasteOutcome.Pasted && movedToSpace != PasteOutcome.AlreadyThere) movedToSpace
            else noteRepository.pasteNote(resolved.note.id, targetPlace, isCut = true, copySuffix = "(copy)")
        } else {
            noteRepository.pasteNote(resolved.note.id, targetPlace, isCut = true, copySuffix = "(copy)")
        }
        if (outcome != PasteOutcome.Pasted && outcome != PasteOutcome.AlreadyThere) {
            return McpToolCallResult.error("Move refused or failed ($outcome).", code = "MOVE_FAILED")
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("space", targetBranch.space.name)
        })
    }

    private suspend fun toolTrashNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        noteRepository.deleteNote(resolved.note.id)
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
            put("trashed", true)
        })
    }

    private suspend fun toolCreateFolder(args: JsonObject): McpToolCallResult {
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return McpToolCallResult.error("name must not be empty.", code = "INVALID_PARAMS")
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val containerRef = args.str("container")
        val parentContainer = if (!containerRef.isNullOrBlank()) {
            val cb = branch.tree.containers.firstOrNull {
                !it.container.isKeychain && (
                    it.container.uuid.equals(containerRef.trim(), ignoreCase = true) ||
                        it.container.name.equals(containerRef.trim(), ignoreCase = true)
                    )
            } ?: return McpToolCallResult.error("Container '$containerRef' not found.", code = "CONTAINER_NOT_FOUND")
            if (cb.isLocked) throw ContainerLockedException()
            cb.container
        } else null

        val uuid = Uuid.random().toString()
        val id = noteRepository.createFolder(
            FolderEntity(
                name = name,
                uuid = uuid,
                containerId = parentContainer?.id,
                spaceId = if (parentContainer == null) branch.space.id else null,
            )
        )
        if (id <= 0L) return McpToolCallResult.error("Failed to create folder (container may be locked).", code = "CREATE_FAILED")
        return McpToolCallResult.json(buildJsonObject {
            put("folder_id", id)
            put("uuid", uuid)
            put("name", name)
            put("space", branch.space.name)
            parentContainer?.let { put("container", it.name) }
        })
    }

    private suspend fun toolCreateContainer(args: JsonObject): McpToolCallResult {
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return McpToolCallResult.error("name must not be empty.", code = "INVALID_PARAMS")
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val color = parseContainerColor(args.str("color"))
        val uuid = Uuid.random().toString()
        val id = containerDao.insertLast(
            ContainerEntity(name = name, color = color, uuid = uuid, spaceId = branch.space.id)
        )
        return McpToolCallResult.json(buildJsonObject {
            put("container_id", id)
            put("uuid", uuid)
            put("name", name)
            put("color", color.name)
            put("space", branch.space.name)
        })
    }

    // ---- UI NAVIGATION ----

    private suspend fun toolOpenNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val focus = args.bool("focus_window") ?: true
        val opened = uiActions.openNote(resolved.note.id, focusWindow = focus)
        return McpToolCallResult.json(buildJsonObject {
            put("ok", opened)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
        })
    }

    // ---- WEEKLY AGENDA TOOLS ----

    private suspend fun toolGetAgendaWeek(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val tree = allowedSpacesTree()
        val spaceFilter = args.str("space")
        val targetBranches = if (!spaceFilter.isNullOrBlank()) {
            val found = findSpaceBranch(tree, spaceFilter)
                ?: return McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            listOf(found)
        } else {
            tree.spaces
        }
        val spaceIds = targetBranches.map { it.space.id }
        if (spaceIds.isEmpty()) return McpToolCallResult.error("No allowed Spaces available.", code = "NO_SPACES")
        val primarySpaceId = tree.activeBranch()?.space?.id?.takeIf { it in spaceIds } ?: spaceIds.first()
        val today = AgendaDate.today(clock)
        val targetDate = args.str("date")?.let {
            AgendaDate.parse(it) ?: return McpToolCallResult.error("Invalid ISO date '$it' (expected YYYY-MM-DD).", code = "INVALID_PARAMS")
        } ?: today
        val weekStart = targetDate.weekStartMonday()
        repo.ensureDefaultTemplates(primarySpaceId)
        for (sid in spaceIds) repo.ensureRecurringMagnetsForWeek(sid, weekStart)
        val snapshot = repo.observeWeekSnapshot(spaceIds, primarySpaceId, weekStart, today).first()

        fun taskJson(tv: com.melanoxy.noteelus.data.agenda.AgendaTaskView): JsonObject = buildJsonObject {
            put("uuid", tv.task.uuid)
            put("title", tv.task.title)
            put("done", tv.task.done)
            put("priority", tv.task.priority)
            tv.task.dateIso?.let { put("date", it) }
            tv.task.weekIso?.let { put("week_iso", it) }
            tv.task.boardStatus?.let { put("board_status", it) }
            tv.task.dueDateIso?.let { put("due_date", it) }
            tv.task.linkedNoteUuid?.let { put("linked_note_uuid", it) }
            tv.linkedNoteTitle?.let { put("linked_note_title", it) }
        }

        val payload = buildJsonObject {
            put("week_iso", snapshot.weekIso)
            put("week_start", snapshot.weekStart.toIso())
            put("today", today.toIso())
            put("weekly_goal", snapshot.weeklyGoal)
            put("templates", buildJsonArray {
                snapshot.templates.forEach { t ->
                    add(buildJsonObject {
                        put("uuid", t.uuid)
                        put("label", t.label)
                        put("icon", t.iconKey)
                        put("color", t.color)
                    })
                }
            })
            put("days", buildJsonArray {
                for (day in weekStart.weekDays()) {
                    val iso = day.toIso()
                    add(buildJsonObject {
                        put("date", iso)
                        put("magnets", buildJsonArray {
                            snapshot.magnetInstancesByDay[iso].orEmpty().forEach { mv ->
                                add(buildJsonObject {
                                    put("instance_uuid", mv.instance.uuid)
                                    put("template_uuid", mv.instance.templateUuid)
                                    put("label", mv.template?.label ?: mv.instance.templateUuid)
                                    put("detail", mv.instance.detail)
                                    put("done", mv.instance.done)
                                    put("recurring", mv.instance.recurrenceMask != 0)
                                })
                            }
                        })
                        put("tasks", buildJsonArray {
                            snapshot.dayTasksByDay[iso].orEmpty().forEach { add(taskJson(it)) }
                        })
                        put("events", buildJsonArray {
                            snapshot.eventsByDay[iso].orEmpty().forEach { ev ->
                                add(buildJsonObject {
                                    put("event_id", ev.event.eventId)
                                    put("title", ev.event.title)
                                    put("all_day", ev.event.allDay)
                                    put("time_range", AgendaDate.formatTimeRange(ev.event.startEpochMs, ev.event.endEpochMs, ev.event.allDay))
                                    ev.event.location?.let { put("location", it) }
                                    ev.linkedNoteTitle?.let { put("linked_note_title", it) }
                                    ev.linkedNoteUuid?.let { put("linked_note_uuid", it) }
                                })
                            }
                        })
                        put("notes", buildJsonArray {
                            snapshot.dayNotesByDay[iso].orEmpty().filterNot { it.isLockedOrMissing }.forEach { pn ->
                                add(buildJsonObject {
                                    put("note_uuid", pn.pinned.noteUuid)
                                    put("title", pn.title)
                                })
                            }
                        })
                    })
                }
            })
            put("weekly_tasks", buildJsonArray { snapshot.weeklyTasks.forEach { add(taskJson(it)) } })
            put("rollover_open_tasks", buildJsonArray { snapshot.rolloverOpenTasks.forEach { add(taskJson(it)) } })
            put("board", buildJsonObject {
                put("todo", buildJsonArray { snapshot.boardTodoTasks.forEach { add(taskJson(it)) } })
                put("waiting", buildJsonArray { snapshot.boardWaitingTasks.forEach { add(taskJson(it)) } })
                put("done", buildJsonArray { snapshot.boardDoneTasks.forEach { add(taskJson(it)) } })
                put("expired", buildJsonArray { snapshot.boardExpiredTasks.forEach { add(taskJson(it)) } })
            })
            put("pinned_notes", buildJsonArray {
                snapshot.pinnedNotes.filterNot { it.isLockedOrMissing }.forEach { pn ->
                    add(buildJsonObject {
                        put("note_uuid", pn.pinned.noteUuid)
                        put("title", pn.title)
                    })
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolAddAgendaTask(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val title = args.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return McpToolCallResult.error("title must not be empty.", code = "INVALID_PARAMS")
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val dateIso = args.str("date")?.trim()?.takeIf { it.isNotEmpty() }
        val weekIso = args.str("week_iso")?.trim()?.takeIf { it.isNotEmpty() }
        val boardStatusRaw = args.str("board_status")?.trim()?.uppercase()
        val dueDateIso = args.str("due_date")?.trim()?.takeIf { it.isNotEmpty() }
        val priority = args.bool("priority") ?: false
        val linkedNoteUuid = args.str("linked_note_uuid")?.trim()?.takeIf { it.isNotEmpty() }
        if (linkedNoteUuid != null && resolveAccessibleNote(linkedNoteUuid, null, tree) == null) {
            return McpToolCallResult.error("linked_note_uuid '$linkedNoteUuid' not found or not accessible.", code = "NOTE_NOT_FOUND")
        }
        if (dateIso != null && AgendaDate.parse(dateIso) == null) {
            return McpToolCallResult.error("Invalid ISO date '$dateIso'.", code = "INVALID_PARAMS")
        }
        if (dueDateIso != null && AgendaDate.parse(dueDateIso) == null) {
            return McpToolCallResult.error("Invalid ISO due_date '$dueDateIso'.", code = "INVALID_PARAMS")
        }

        val taskUuid = when {
            dateIso != null -> repo.addDayTask(branch.space.id, dateIso, title, priority, linkedNoteUuid)
            boardStatusRaw != null || dueDateIso != null -> {
                val status = AgendaBoardStatus.fromWire(boardStatusRaw) ?: AgendaBoardStatus.TODO
                repo.addBoardTask(branch.space.id, title, status, priority, dueDateIso, linkedNoteUuid)
            }
            else -> {
                val targetWeek = weekIso ?: AgendaDate.today(clock).isoWeekKey()
                repo.addWeeklyTask(branch.space.id, targetWeek, title, linkedNoteUuid)
            }
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("task_uuid", taskUuid)
            put("title", title)
            put("space", branch.space.name)
        })
    }

    private suspend fun toolUpdateAgendaTask(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val taskUuid = args.str("task_uuid")?.trim().orEmpty()
        if (taskUuid.isEmpty()) return McpToolCallResult.error("Missing 'task_uuid'.", code = "INVALID_PARAMS")

        // Verify the task exists and belongs to an allowed Space
        val tree = allowedSpacesTree()
        val allowedSpaceIds = tree.spaces.map { it.space.id }.toSet()
        val taskSpace = repo.taskSpaceId(taskUuid)
            ?: return McpToolCallResult.error("Agenda task '$taskUuid' not found.", code = "TASK_NOT_FOUND")
        if (taskSpace !in allowedSpaceIds) {
            return McpToolCallResult.error("Agenda task belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }

        args.str("title")?.trim()?.takeIf { it.isNotEmpty() }?.let { repo.updateTaskTitle(taskUuid, it) }
        args.str("board_status")?.trim()?.uppercase()?.let { raw ->
            val status = AgendaBoardStatus.fromWire(raw)
                ?: return McpToolCallResult.error("Invalid board_status '$raw'.", code = "INVALID_PARAMS")
            repo.setBoardTaskStatus(taskUuid, status)
        }
        val desiredDone = args.bool("done")
        if (desiredDone != null) {
            repo.setTaskDone(taskUuid, desiredDone)
        }
        val desiredPriority = args.bool("priority")
        if (desiredPriority != null) {
            repo.setTaskPriority(taskUuid, desiredPriority)
        }
        if ("due_date" in args) {
            val raw = args.str("due_date")?.trim().orEmpty()
            if (raw.isEmpty()) {
                repo.setTaskDueDate(taskUuid, null)
            } else {
                if (AgendaDate.parse(raw) == null) return McpToolCallResult.error("Invalid ISO due_date '$raw'.", code = "INVALID_PARAMS")
                repo.setTaskDueDate(taskUuid, raw)
            }
        }
        if ("linked_note_uuid" in args) {
            val raw = args.str("linked_note_uuid")?.trim().orEmpty()
            if (raw.isEmpty()) {
                repo.linkNoteToTask(taskUuid, null)
            } else {
                if (resolveAccessibleNote(raw, null, tree) == null) {
                    return McpToolCallResult.error("linked_note_uuid '$raw' not found or not accessible.", code = "NOTE_NOT_FOUND")
                }
                repo.linkNoteToTask(taskUuid, raw)
            }
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("task_uuid", taskUuid)
        })
    }

    private suspend fun toolDeleteAgendaTask(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val taskUuid = args.str("task_uuid")?.trim().orEmpty()
        if (taskUuid.isEmpty()) return McpToolCallResult.error("Missing 'task_uuid'.", code = "INVALID_PARAMS")
        val allowedSpaceIds = allowedSpacesTree().spaces.map { it.space.id }.toSet()
        val taskSpace = repo.taskSpaceId(taskUuid)
            ?: return McpToolCallResult.error("Agenda task '$taskUuid' not found.", code = "TASK_NOT_FOUND")
        if (taskSpace !in allowedSpaceIds) {
            return McpToolCallResult.error("Agenda task belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }
        repo.deleteTask(taskUuid)
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("task_uuid", taskUuid)
        })
    }

    private suspend fun toolSetWeeklyGoal(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val goal = args.str("goal") ?: return McpToolCallResult.error("Missing 'goal'.", code = "INVALID_PARAMS")
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val weekIso = args.str("week_iso")?.trim()?.takeIf { it.isNotEmpty() }
            ?: args.str("date")?.let {
                AgendaDate.parse(it)?.isoWeekKey()
                    ?: return McpToolCallResult.error("Invalid ISO date '$it'.", code = "INVALID_PARAMS")
            }
            ?: AgendaDate.today(clock).isoWeekKey()
        repo.updateWeeklyGoal(branch.space.id, weekIso, goal)
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("space", branch.space.name)
            put("week_iso", weekIso)
            put("goal", goal)
        })
    }

    private suspend fun toolPlaceAgendaMagnet(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val dateIso = args.str("date")?.trim().orEmpty()
        val parsedDate = AgendaDate.parse(dateIso)
            ?: return McpToolCallResult.error("Invalid ISO date '$dateIso'.", code = "INVALID_PARAMS")
        val tree = allowedSpacesTree()
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        repo.ensureDefaultTemplates(branch.space.id)
        val snap = repo.observeWeekSnapshot(listOf(branch.space.id), branch.space.id, parsedDate.weekStartMonday(), parsedDate).first()
        val templateUuidArg = args.str("template_uuid")?.trim()
        val templateLabelArg = args.str("template_label")?.trim()
        val template = when {
            !templateUuidArg.isNullOrEmpty() -> snap.templates.firstOrNull { it.uuid == templateUuidArg }
            !templateLabelArg.isNullOrEmpty() -> snap.templates.firstOrNull { it.label.equals(templateLabelArg, ignoreCase = true) }
            else -> return McpToolCallResult.error("Provide 'template_uuid' or 'template_label'.", code = "INVALID_PARAMS")
        } ?: return McpToolCallResult.error(
            "Magnet template not found. Available templates: ${snap.templates.joinToString(", ") { it.label }}",
            code = "TEMPLATE_NOT_FOUND",
        )
        val detail = args.str("detail").orEmpty()
        val instanceUuid = repo.placeMagnet(branch.space.id, template.uuid, dateIso, detail)
        if (args.bool("weekly_recurring") == false) {
            repo.setMagnetWeeklyRecurrence(instanceUuid, recurring = false)
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("instance_uuid", instanceUuid)
            put("template", template.label)
            put("date", dateIso)
        })
    }

    private suspend fun toolToggleAgendaMagnet(args: JsonObject): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        val instanceUuid = args.str("instance_uuid")?.trim().orEmpty()
        if (instanceUuid.isEmpty()) return McpToolCallResult.error("Missing 'instance_uuid'.", code = "INVALID_PARAMS")
        val allowedSpaceIds = allowedSpacesTree().spaces.map { it.space.id }.toSet()
        val instSpace = repo.magnetInstanceSpaceId(instanceUuid)
            ?: return McpToolCallResult.error("Magnet instance '$instanceUuid' not found.", code = "MAGNET_NOT_FOUND")
        if (instSpace !in allowedSpaceIds) {
            return McpToolCallResult.error("Magnet belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }
        if (args.bool("delete") == true) {
            repo.deleteMagnetInstance(instanceUuid)
            return McpToolCallResult.json(buildJsonObject {
                put("ok", true)
                put("instance_uuid", instanceUuid)
                put("deleted", true)
            })
        }
        val detail = args.str("detail")
        if (detail != null) repo.updateMagnetDetail(instanceUuid, detail)
        val doneArg = args.bool("done")
        if (doneArg != null) {
            repo.setMagnetDone(instanceUuid, doneArg)
        } else if (detail == null) {
            repo.toggleMagnetDone(instanceUuid)
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("instance_uuid", instanceUuid)
        })
    }

    // ---- ATTACHMENTS ----

    private data class ExtractedAttachment(
        val storedName: String,
        val displayName: String,
        val legend: String?,
        val mimeType: String,
    )

    private fun extractAttachments(content: String, fileNames: Map<String, String>): List<ExtractedAttachment> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<ExtractedAttachment>()
        for (line in content.lineSequence()) {
            if ("![" !in line) continue
            val spans = noteeEmbedSpansOf(line) ?: continue
            for (span in spans) {
                val dest = span.embed.dest
                if (!STORED_NAME.matches(dest) || !seen.add(dest)) continue
                val legend = span.embed.alt.takeIf { it.isNotBlank() }
                val displayName = fileNames[dest] ?: legend ?: dest
                result += ExtractedAttachment(
                    storedName = dest,
                    displayName = displayName,
                    legend = legend,
                    mimeType = mimeTypeOf(dest),
                )
            }
        }
        return result
    }

    private suspend fun toolListAttachments(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val list = extractAttachments(resolved.content, fileNamesByStoredName())
        val payload = buildJsonObject {
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", title)
            put("attachments", buildJsonArray {
                for (att in list) {
                    val size = attachmentPort.sizeOfAttachment(att.storedName, resolved.encryptedContainerUuid)
                    add(buildJsonObject {
                        put("stored_name", att.storedName)
                        put("display_name", att.displayName)
                        att.legend?.let { put("legend", it) }
                        put("mime_type", att.mimeType)
                        if (size != null) put("size_bytes", size)
                        put("is_encrypted", resolved.isEncrypted)
                    })
                }
            })
        }
        return McpToolCallResult.json(payload)
    }

    private suspend fun toolReadAttachment(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val storedName = args.str("stored_name")?.trim().orEmpty()
        if (storedName.isEmpty() || !STORED_NAME.matches(storedName)) {
            return McpToolCallResult.error("Invalid stored_name.", code = "INVALID_PARAMS")
        }
        val list = extractAttachments(resolved.content, fileNamesByStoredName())
        val att = list.firstOrNull { it.storedName.equals(storedName, ignoreCase = true) }
            ?: return McpToolCallResult.error("Attachment '$storedName' is not referenced by this note.", code = "ATTACHMENT_NOT_FOUND")

        return when (val read = attachmentPort.readAttachment(att.storedName, att.displayName, att.legend, resolved.encryptedContainerUuid)) {
            is McpAttachmentReadResult.TextContent -> McpToolCallResult.json(buildJsonObject {
                put("stored_name", read.meta.storedName)
                put("display_name", read.meta.displayName)
                put("mime_type", read.meta.mimeType)
                read.meta.sizeBytes?.let { put("size_bytes", it) }
                put("truncated", read.truncated)
                put("text", read.extractedText)
            })
            is McpAttachmentReadResult.ImageContent -> McpToolCallResult(
                content = listOf(
                    McpContentBlock.text(mcpJson.encodeToString(JsonObject.serializer(), buildJsonObject {
                        put("stored_name", read.meta.storedName)
                        put("display_name", read.meta.displayName)
                        put("mime_type", read.mimeType)
                        read.width?.let { put("width", it) }
                        read.height?.let { put("height", it) }
                    })),
                    McpContentBlock.image(read.base64Data, read.mimeType),
                ),
                isError = false,
            )
            is McpAttachmentReadResult.BinaryMetaOnly -> McpToolCallResult.json(buildJsonObject {
                put("stored_name", read.meta.storedName)
                put("display_name", read.meta.displayName)
                put("mime_type", read.meta.mimeType)
                read.meta.sizeBytes?.let { put("size_bytes", it) }
                put("note", read.note)
            })
            is McpAttachmentReadResult.Error -> McpToolCallResult.error(read.message, code = "ATTACHMENT_READ_ERROR")
        }
    }

    private suspend fun toolAttachFile(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"))
            ?: return McpToolCallResult.error("Note not found or not accessible.", code = "NOTE_NOT_FOUND")
        val title = resolved.note.title.ifBlank { "Untitled" }
        onResolved(resolved.note.id, title)
        val localPath = args.str("local_path")?.trim().orEmpty()
        if (localPath.isEmpty()) return McpToolCallResult.error("Missing 'local_path'.", code = "INVALID_PARAMS")
        val legend = args.str("legend").orEmpty()
        val appendToNote = args.bool("append_to_note") ?: true

        val attached = when (
            val outcome = attachmentPort.attachLocalFile(
                noteId = resolved.note.id,
                place = resolved.place,
                openText = resolved.content,
                localPath = localPath,
                legend = legend,
            )
        ) {
            is McpAttachFileResult.Attached -> outcome
            is McpAttachFileResult.Error -> return McpToolCallResult.error(outcome.message, code = "ATTACH_ERROR")
        }

        if (appendToNote) {
            val nowMs = clock.now().toEpochMilliseconds()
            versionHistoryStore.recordSnapshot(
                noteUuid = resolved.note.uuid,
                title = resolved.note.title,
                content = resolved.content,
                noteUpdatedMillis = resolved.note.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = nowMs,
                reason = NoteSnapshotReason.MCP_EDIT,
            )
            noteRepository.appendOrPrependNoteContent(resolved.note.id, attached.markdownEmbed, prepend = false)
        }
        return McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("stored_name", attached.storedName)
            put("original_name", attached.originalName)
            put("markdown", attached.markdownEmbed)
            put("appended", appendToNote)
        })
    }

    // ---- CLIPBOARD HISTORY (MACCY) ----

    private suspend fun toolSearchClipboard(args: JsonObject): McpToolCallResult {
        val query = args.str("query")
        val kind = args.str("kind")?.lowercase()
        val pinnedOnly = args.bool("pinned_only") ?: false
        val limit = (args.int("limit") ?: 20).coerceIn(1, 100)
        val items = clipboardPort.search(query, kind, pinnedOnly, limit)
        return McpToolCallResult.json(buildJsonObject {
            put("count", items.size)
            put("entries", buildJsonArray {
                for (item in items) {
                    add(buildJsonObject {
                        put("id", item.id)
                        put("kind", item.kind)
                        item.text?.let { put("text", it) }
                        if (item.filePaths.isNotEmpty()) {
                            put("file_paths", buildJsonArray { item.filePaths.forEach { add(JsonPrimitive(it)) } })
                        }
                        item.imageWidth?.let { put("image_width", it) }
                        item.imageHeight?.let { put("image_height", it) }
                        item.sourceApp?.let { put("source_app", it) }
                        put("created_at_ms", item.createdAtMs)
                        put("is_pinned", item.isPinned)
                    })
                }
            })
        })
    }

    private suspend fun toolReadClipboardImage(args: JsonObject): McpToolCallResult {
        val entryId = args.str("entry_id")?.trim().orEmpty()
        if (entryId.isEmpty()) return McpToolCallResult.error("Missing 'entry_id'.", code = "INVALID_PARAMS")
        return when (val res = clipboardPort.readImage(entryId)) {
            is McpClipboardImageResult.Image -> McpToolCallResult(
                content = listOf(
                    McpContentBlock.text(mcpJson.encodeToString(JsonObject.serializer(), buildJsonObject {
                        put("entry_id", entryId)
                        put("mime_type", res.mimeType)
                        res.width?.let { put("width", it) }
                        res.height?.let { put("height", it) }
                    })),
                    McpContentBlock.image(res.base64Data, res.mimeType),
                ),
            )
            is McpClipboardImageResult.Error -> McpToolCallResult.error(res.message, code = "CLIPBOARD_IMAGE_ERROR")
        }
    }

    // ---- RESOURCES & PROMPTS ----

    private suspend fun readResource(uri: String): McpResourceContents? = when (uri) {
        "noteelus://guide/notee1" -> McpResourceContents(
            uri = uri,
            mimeType = "text/markdown",
            text = "# Noteelus Notee 1 Reference\n\n$NOTEE_1_SYNTAX_REFERENCE",
        )
        "noteelus://workspace/index" -> {
            val res = toolGetWorkspaceTree(JsonObject(emptyMap()))
            McpResourceContents(
                uri = uri,
                mimeType = "application/json",
                text = res.content.firstOrNull()?.text.orEmpty(),
            )
        }
        "noteelus://active-note" -> {
            val openNoteId = noteRepository.noteEditorSession.openNoteId
            val resolved = if (openNoteId != null) resolveAccessibleNote(null, openNoteId) else null
            val text = if (resolved != null) {
                "<!-- uuid: ${resolved.note.uuid} | hash: ${md5Hex(resolved.content)} | path: ${resolved.pathLabel} -->\n# ${resolved.note.title}\n\n${resolved.content}"
            } else {
                "<!-- No accessible note is currently open in Noteelus. -->"
            }
            McpResourceContents(uri = uri, mimeType = "text/markdown", text = text)
        }
        "noteelus://agenda/this-week" -> {
            val res = toolGetAgendaWeek(JsonObject(emptyMap()))
            McpResourceContents(
                uri = uri,
                mimeType = "application/json",
                text = res.content.firstOrNull()?.text.orEmpty(),
            )
        }
        else -> null
    }

    private fun getPrompt(name: String, args: JsonObject): McpPromptResult? = when (name) {
        "summarize_active_note" -> {
            val style = args.str("style")?.takeIf { it.isNotBlank() } ?: "concise bullet points"
            McpPromptResult(
                description = "Summarize the active Noteelus note",
                messages = listOf(
                    McpPromptMessage(
                        role = "user",
                        content = McpContentBlock.text(
                            "Call `get_active_context` and `read_note` on the currently open note in Noteelus, then summarize it ($style), highlighting open tasks (`- [ ]`) and any evaluated Notee 1 `::var` fields or `Table:` totals. Reply in the note's language."
                        ),
                    )
                ),
            )
        }
        "weekly_review" -> {
            val dateHint = args.str("date")?.takeIf { it.isNotBlank() }?.let { " for date $it" }.orEmpty()
            McpPromptResult(
                description = "Weekly agenda review",
                messages = listOf(
                    McpPromptMessage(
                        role = "user",
                        content = McpContentBlock.text(
                            "Call `get_agenda_week`$dateHint and review my weekly goal, rollover tasks, day/weekly tasks, Kanban board, magnets, and cached calendar events. Propose a clear, prioritized plan for the rest of the week and ask before modifying anything."
                        ),
                    )
                ),
            )
        }
        "create_structured_note" -> {
            val topic = args.str("topic")?.takeIf { it.isNotBlank() } ?: "the requested topic"
            val dest = args.str("destination")?.takeIf { it.isNotBlank() }?.let { " in $it" }.orEmpty()
            McpPromptResult(
                description = "Author a structured Notee 1 note",
                messages = listOf(
                    McpPromptMessage(
                        role = "user",
                        content = McpContentBlock.text(
                            "First read resource `noteelus://guide/notee1`, then create a clean, well-structured Notee 1 note about $topic$dest using `create_note` (leveraging `::var` fields, named `Table:` formulas, callouts, or `:::details` where helpful). Verify `diagnostics` is empty."
                        ),
                    )
                ),
            )
        }
        else -> null
    }

    // ---- HELPERS ----

    private fun parseContainerColor(raw: String?): ContainerColor {
        if (raw.isNullOrBlank()) return ContainerColor.Grey
        return ContainerColor.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: ContainerColor.Grey
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull

    private fun JsonObject.int(key: String): Int? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull
}
