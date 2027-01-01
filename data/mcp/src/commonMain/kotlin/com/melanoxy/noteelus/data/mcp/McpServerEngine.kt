package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.data.agenda.AgendaDate
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.data.agenda.AgendaTaskView
import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.common.mimeTypeOf
import com.melanoxy.noteelus.core.database.dao.ContainerDao
import com.melanoxy.noteelus.core.database.dao.DocumentFileDao
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.core.database.entities.agenda.AgendaSubtask
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_FILE
import com.melanoxy.noteelus.core.database.entities.semantic.SEMANTIC_OWNER_SEALED_FILE
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.FolderBranch
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.SpaceBranch
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.ContainerLockedException
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import com.melanoxy.noteelus.data.search.semantic.DeepSearchHybridMerger
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchService
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.notee.NOTEE_1_SYNTAX_REFERENCE
import com.melanoxy.noteelus.core.notee.whiteboard.BoardBackdrop
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardJsonCodec
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardOperations
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeLinked
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.formatNoteeBoardFence
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.noteeBoardRewriteBlock
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteeExportedSchemaOf
import com.melanoxy.noteelus.core.notee.noteeLinkedValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import com.melanoxy.noteelus.core.notee.parseNoteeBoardFence
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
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
    private val semanticSearch: SemanticSearchService? = null,
    private val whiteboardStorage: WhiteboardStorageService? = null,
    private val comicLibraryPort: McpComicLibraryPort = UnavailableMcpComicLibraryPort,
) {

    suspend fun handleRawJson(rawBody: String): String? = dispatchRawJson(rawBody).responseJson

    /**
     * Handles a raw JSON-RPC 2.0 body (single object or batch array), also reporting whether
     * an `initialize` request was processed so the HTTP layer can issue a session ID cleanly.
     */
    suspend fun dispatchRawJson(rawBody: String): McpRawDispatchResult {
        val parsed = try {
            mcpJson.parseToJsonElement(rawBody)
        } catch (e: Exception) {
            val err = jsonRpcFailure(null, JSON_RPC_PARSE_ERROR, "Parse error: ${e.message ?: "invalid JSON"}")
            return McpRawDispatchResult(mcpJson.encodeToString(JsonRpcResponse.serializer(), err))
        }
        return when (parsed) {
            is JsonObject -> {
                val isInit = parsed.str("method") == "initialize"
                val resp = handleMessageObject(parsed) ?: return McpRawDispatchResult(null, isInit)
                McpRawDispatchResult(mcpJson.encodeToString(JsonRpcResponse.serializer(), resp), isInit)
            }
            is JsonArray -> {
                if (parsed.isEmpty()) {
                    val err = jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Empty JSON-RPC batch")
                    return McpRawDispatchResult(mcpJson.encodeToString(JsonRpcResponse.serializer(), err))
                }
                var sawInit = false
                val responses = parsed.mapNotNull { item ->
                    val obj = item as? JsonObject
                        ?: return@mapNotNull jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Batch item must be a JSON object")
                    if (obj.str("method") == "initialize") sawInit = true
                    handleMessageObject(obj)
                }
                val json = if (responses.isEmpty()) null
                else mcpJson.encodeToString(JsonArray.serializer(), buildJsonArray {
                    responses.forEach { add(mcpJson.encodeToJsonElement(it)) }
                })
                McpRawDispatchResult(json, sawInit)
            }
            else -> {
                val err = jsonRpcFailure(null, JSON_RPC_INVALID_REQUEST, "Request must be a JSON object or array")
                McpRawDispatchResult(mcpJson.encodeToString(JsonRpcResponse.serializer(), err))
            }
        }
    }

    suspend fun handleMessageObject(req: JsonObject): JsonRpcResponse? {
        val id = req["id"]
        val isNotification = id == null
        val jsonrpc = req.str("jsonrpc")
        val method = req.str("method")
        if (jsonrpc != JSON_RPC_VERSION || method.isNullOrBlank()) {
            return if (isNotification) null
            else jsonRpcFailure(id, JSON_RPC_INVALID_REQUEST, "Invalid JSON-RPC 2.0 request")
        }
        val params = req["params"] as? JsonObject ?: JsonObject(emptyMap())
        val cfg = settingsStore.current

        when (
            val staticOutcome = handleStaticMcpMethod(
                method = method,
                id = id,
                params = params,
                appVersion = appVersion,
                writeEnabled = cfg.writeEnabled,
                clipboardEnabled = cfg.clipboardEnabled && clipboardPort.isAvailable,
                comicLibraryEnabled = comicLibraryPort.isAvailable,
            )
        ) {
            StaticMcpOutcome.NotificationIgnored -> return null
            is StaticMcpOutcome.Replied -> return staticOutcome.response
            StaticMcpOutcome.NotStatic -> Unit
        }

        return try {
            when (method) {
                "tools/call" -> {
                    checkExecutionGate(id)?.let { return it }
                    val toolName = params.str("name")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'name' in tools/call")
                    val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                    jsonRpcSuccess(id, mcpJson.encodeToJsonElement(executeToolCall(toolName, args)))
                }
                "resources/read" -> {
                    checkExecutionGate(id)?.let { return it }
                    val uri = params.str("uri")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'uri' in resources/read")
                    val contents = readResource(uri)
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Unknown resource URI: $uri")
                    jsonRpcSuccess(id, buildJsonObject {
                        put("contents", buildJsonArray { add(mcpJson.encodeToJsonElement(contents)) })
                    })
                }
                "prompts/get" -> {
                    checkExecutionGate(id)?.let { return it }
                    val name = params.str("name")
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Missing 'name' in prompts/get")
                    val args = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
                    val promptResult = getPrompt(name, args)
                        ?: return jsonRpcFailure(id, JSON_RPC_INVALID_PARAMS, "Unknown prompt: $name")
                    jsonRpcSuccess(id, mcpJson.encodeToJsonElement(promptResult))
                }
                else -> if (isNotification) null
                else jsonRpcFailure(id, JSON_RPC_METHOD_NOT_FOUND, "Method not found: $method")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ContainerLockedException) {
            jsonRpcSuccess(id, mcpJson.encodeToJsonElement(containerLockedError()))
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "mcp",
                event = "request_internal_error",
                throwable = e,
                reportToTelemetry = true,
            )
            jsonRpcFailure(id, JSON_RPC_INTERNAL_ERROR, e.message ?: "Internal MCP error")
        }
    }

    private fun checkExecutionGate(id: JsonElement?): JsonRpcResponse? {
        if (!settingsStore.current.enabled) {
            return jsonRpcFailure(id, MCP_ERROR_DISABLED, "Noteelus MCP server is disabled in Settings > MCP.")
        }
        if (appLock?.state?.value?.isLocked == true) {
            return jsonRpcFailure(id, MCP_ERROR_APP_LOCKED, "Noteelus is locked. Unlock Noteelus to allow MCP access.")
        }
        return null
    }

    // ---- TOOL EXECUTION + ACTIVITY LOGGING ----

    private suspend fun executeToolCall(toolName: String, args: JsonObject): McpToolCallResult {
        val cfg = settingsStore.current
        val isWrite = McpToolCatalog.isWriteTool(toolName)
        if (isWrite && !cfg.writeEnabled) {
            recordActivity(toolName, "Refused (read-only)", isWrite = true, success = false, error = "Read-only mode")
            return McpToolCallResult.error(
                "Noteelus MCP is currently in Read-Only mode. Enable Read & Write in Settings > MCP.",
                code = "READ_ONLY",
            )
        }
        if (McpToolCatalog.isClipboardTool(toolName) && (!cfg.clipboardEnabled || !clipboardPort.isAvailable)) {
            recordActivity(toolName, "Refused (clipboard disabled)", isWrite = false, success = false, error = "Clipboard disabled")
            return McpToolCallResult.error(
                "Maccy clipboard history access is disabled in Noteelus Settings > MCP.",
                code = "CLIPBOARD_DISABLED",
            )
        }
        if (McpToolCatalog.isComicTool(toolName) && !comicLibraryPort.isAvailable) {
            recordActivity(toolName, "Refused (comic library unavailable)", isWrite = isWrite, success = false, error = "Comic library unavailable")
            return McpToolCallResult.error(
                "Comic library is not available on this platform.",
                code = "COMIC_LIBRARY_UNAVAILABLE",
            )
        }

        var activityNoteId: Long? = null
        var activityNoteTitle: String? = null
        var activitySummary = toolName
        fun trackNote(verb: String): (Long, String) -> Unit = { id, title ->
            activityNoteId = id
            activityNoteTitle = title
            activitySummary = "$verb « $title »"
        }

        val result = try {
            when (toolName) {
                "get_workspace_tree" -> toolGetWorkspaceTree(args).also { activitySummary = "Listed workspace tree" }
                "get_active_context" -> toolGetActiveContext(args).also { activitySummary = "Read active context" }
                "search_notes" -> toolSearchNotes(args).also { activitySummary = "Search « ${args.str("query").orEmpty()} »" }
                "find_similar_notes" -> toolFindSimilarNotes(args, trackNote("Similar notes for"))
                "search_attachments" -> toolSearchAttachments(args).also { activitySummary = "Search attachments « ${args.str("query").orEmpty()} »" }
                "read_note" -> toolReadNote(args, trackNote("Read"))
                "evaluate_note" -> toolEvaluateNote(args) { id, title ->
                    activityNoteId = id
                    activityNoteTitle = title
                    activitySummary = if (title != null) "Evaluated « $title »" else "Evaluated markdown snippet"
                }
                "create_note" -> toolCreateNote(args, trackNote("Created"))
                "patch_note" -> toolPatchNote(args, trackNote("Patched"))
                "append_note" -> toolAppendNote(args, trackNote("Updated"))
                "overwrite_note" -> toolOverwriteNote(args, trackNote("Overwrote"))
                "set_field" -> toolSetField(args, trackNote("Set ::var in"))
                "append_table_row" -> toolAppendTableRow(args, trackNote("Added table row in"))
                "update_table_cell" -> toolUpdateTableCell(args, trackNote("Updated table cell in"))
                "rename_note" -> toolRenameNote(args, trackNote("Renamed"))
                "move_note" -> toolMoveNote(args, trackNote("Moved"))
                "trash_note" -> toolTrashNote(args, trackNote("Trashed"))
                "create_folder" -> toolCreateFolder(args).also { activitySummary = "Created folder « ${args.str("name").orEmpty()} »" }
                "create_container" -> toolCreateContainer(args).also { activitySummary = "Created container « ${args.str("name").orEmpty()} »" }
                "open_note" -> toolOpenNote(args, trackNote("Opened"))
                "get_agenda_week" -> toolGetAgendaWeek(args).also { activitySummary = "Read weekly agenda" }
                "add_agenda_task" -> toolAddAgendaTask(args).also { activitySummary = "Added agenda task « ${args.str("title").orEmpty()} »" }
                "update_agenda_task" -> toolUpdateAgendaTask(args).also { activitySummary = "Updated agenda task" }
                "delete_agenda_task" -> toolDeleteAgendaTask(args).also { activitySummary = "Deleted agenda task" }
                "set_weekly_goal" -> toolSetWeeklyGoal(args).also { activitySummary = "Updated weekly goal" }
                "place_agenda_magnet" -> toolPlaceAgendaMagnet(args).also { activitySummary = "Placed agenda magnet" }
                "toggle_agenda_magnet" -> toolToggleAgendaMagnet(args).also { activitySummary = "Updated agenda magnet" }
                "list_attachments" -> toolListAttachments(args, trackNote("Listed attachments of"))
                "read_attachment" -> toolReadAttachment(args, trackNote("Read attachment from"))
                "attach_file" -> toolAttachFile(args, trackNote("Attached file to"))
                "search_clipboard" -> toolSearchClipboard(args).also { activitySummary = "Searched clipboard history" }
                "read_clipboard_image" -> toolReadClipboardImage(args).also { activitySummary = "Read clipboard image" }
                "read_whiteboard" -> toolReadWhiteboard(args, trackNote("Read whiteboard"))
                "create_whiteboard" -> toolCreateWhiteboard(args, trackNote("Created whiteboard"))
                "update_whiteboard" -> toolUpdateWhiteboard(args, trackNote("Updated whiteboard"))
                "get_comic_library_status" -> comicLibraryPort.getLibraryStatus()
                    .also { activitySummary = "Checked comic library status" }
                "list_comic_collections" -> comicLibraryPort.listCollections(
                    folderPath = args.str("folder_path"),
                    includeItems = args.bool("include_items") ?: false,
                    limit = (args.int("limit") ?: 100).coerceIn(1, 500),
                ).also {
                    val path = args.str("folder_path").orEmpty().ifBlank { "/" }
                    activitySummary = "Listed comic collections « $path »"
                }
                "search_comics" -> {
                    val q = args.str("query")?.trim().orEmpty()
                    if (q.isEmpty()) {
                        McpToolCallResult.error("Missing required 'query' parameter.", code = "INVALID_PARAMS")
                    } else {
                        comicLibraryPort.searchComics(
                            query = q,
                            mode = args.str("mode")?.lowercase() ?: "hybrid",
                            filter = args.str("filter")?.lowercase() ?: "all",
                            limit = (args.int("limit") ?: 30).coerceIn(1, 100),
                        )
                    }.also { activitySummary = "Searched comics « $q »" }
                }
                "list_comic_reading_orders" -> comicLibraryPort.listReadingOrders(
                    orderId = args.str("order_id"),
                    includeEntries = args.bool("include_entries") ?: (args.str("order_id") != null),
                ).also {
                    val id = args.str("order_id")
                    activitySummary = if (id != null) "Read comic reading order « $id »" else "Listed comic reading orders"
                }
                "sync_comic_library" -> comicLibraryPort.syncLibrary(
                    rescanSources = args.bool("rescan_sources") ?: true,
                    sourceId = args.str("source_id")?.takeIf { it.isNotBlank() },
                    syncDrive = args.bool("sync_drive") ?: true,
                    enrichMetadata = args.bool("enrich_metadata") ?: false,
                    resetCheckedMetadata = args.bool("reset_checked_metadata") ?: false,
                    indexSemantic = args.bool("index_semantic") ?: false,
                    includeInteriorPages = args.bool("include_interior_pages"),
                    wait = args.bool("wait") ?: false,
                ).also { activitySummary = "Synced comic library" }
                "upsert_comic_reading_order" -> comicLibraryPort.upsertReadingOrder(args)
                    .also { activitySummary = "Saved comic reading order « ${args.str("id").orEmpty()} »" }
                "delete_comic_reading_order" -> {
                    val orderId = args.str("order_id")?.trim().orEmpty()
                    if (orderId.isEmpty()) {
                        McpToolCallResult.error("Missing required 'order_id' parameter.", code = "INVALID_PARAMS")
                    } else {
                        comicLibraryPort.deleteReadingOrder(orderId)
                    }.also { activitySummary = "Deleted comic reading order « $orderId »" }
                }
                "update_comic_metadata" -> comicLibraryPort.updateComicMetadata(args)
                    .also { activitySummary = "Updated comic metadata « ${args.str("comic_key").orEmpty()} »" }
                else -> McpToolCallResult.error("Unknown tool: $toolName", code = "UNKNOWN_TOOL")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ContainerLockedException) {
            containerLockedError()
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "mcp",
                event = "tool_execution_error",
                throwable = e,
                reportToTelemetry = true,
            )
            McpToolCallResult.error(e.message ?: "Tool execution failed", code = "EXECUTION_ERROR")
        }

        if (isWrite && !result.isError) runCatching { onLocalMutation() }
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

    private data class AccessibleTreeSnapshot(
        val tree: SpacesTree,
        val keychainNamesBySpaceId: Map<Long, Set<String>>,
        val keychainUuidsBySpaceId: Map<Long, Set<String>>,
    ) {
        fun isKeychainRef(spaceId: Long, ref: String): Boolean {
            val needle = ref.trim().lowercase()
            return needle in keychainNamesBySpaceId[spaceId].orEmpty() ||
                needle in keychainUuidsBySpaceId[spaceId].orEmpty()
        }
    }

    private data class ResolvedNote(
        val space: SpaceEntity,
        val container: ContainerEntity?,
        val folder: FolderEntity?,
        val note: NoteEntity,
        val content: String,
        val pathLabel: String,
    ) {
        val displayTitle: String get() = note.title.ifBlank { "Untitled" }
        val isEncrypted: Boolean get() = container?.isEncrypted == true
        val encryptedContainerUuid: String? get() = container?.takeIf { it.isEncrypted }?.uuid
        val place: NotePlace
            get() = folder?.let { NotePlace.Folder(it.id) }
                ?: container?.let { NotePlace.Container(it.id) }
                ?: error("Note ${note.id} has neither folder nor container")
    }

    private suspend fun loadAccessibleSnapshot(): AccessibleTreeSnapshot {
        val cfg = settingsStore.current
        val full = noteRepository.getSpacesTreeFlow().first()
        val kcNames = HashMap<Long, Set<String>>()
        val kcUuids = HashMap<Long, Set<String>>()
        val allowedBranches = full.spaces.filter { cfg.isSpaceAllowed(it.space.uuid) }.map { branch ->
            val keychains = branch.tree.containers.filter { it.container.isKeychain }
            if (keychains.isNotEmpty()) {
                kcNames[branch.space.id] = keychains.mapTo(HashSet()) { it.container.name.lowercase() }
                kcUuids[branch.space.id] = keychains.mapTo(HashSet()) { it.container.uuid.lowercase() }
            }
            branch.copy(tree = branch.tree.copy(containers = branch.tree.containers.filterNot { it.container.isKeychain }))
        }
        val activeId = full.activeSpaceId?.takeIf { id -> allowedBranches.any { it.space.id == id } }
            ?: allowedBranches.firstOrNull()?.space?.id
        return AccessibleTreeSnapshot(
            tree = SpacesTree(spaces = allowedBranches, activeSpaceId = activeId),
            keychainNamesBySpaceId = kcNames,
            keychainUuidsBySpaceId = kcUuids,
        )
    }

    private suspend fun allowedSpacesTree(): SpacesTree = loadAccessibleSnapshot().tree

    private inline fun SpacesTree.forEachAccessibleNote(
        action: (SpaceEntity, ContainerEntity?, FolderEntity?, NoteEntity) -> Unit,
    ) {
        for (branch in spaces) {
            for (cb in branch.tree.containers) {
                if (cb.container.isKeychain || cb.isLocked) continue
                for (fb in cb.folders) {
                    for (n in fb.notes) action(branch.space, cb.container, fb.folder, n)
                }
                for (n in cb.notes) action(branch.space, cb.container, null, n)
            }
            for (fb in branch.tree.folders) {
                for (n in fb.notes) action(branch.space, null, fb.folder, n)
            }
        }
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
        val trimmedUuid = uuid?.trim()
        spacesTree.forEachAccessibleNote { space, container, folder, note ->
            val matched = (!trimmedUuid.isNullOrEmpty() && note.uuid.equals(trimmedUuid, ignoreCase = true)) ||
                (noteId != null && note.id == noteId)
            if (matched) {
                val path = listOfNotNull(space.name, container?.name, folder?.name).joinToString(" / ")
                return ResolvedNote(space, container, folder, note, loadContentFor(note), path)
            }
        }
        return null
    }

    private suspend inline fun withAccessibleNote(
        args: JsonObject,
        onResolved: (Long, String) -> Unit,
        tree: SpacesTree? = null,
        block: (ResolvedNote, SpacesTree) -> McpToolCallResult,
    ): McpToolCallResult {
        val effectiveTree = tree ?: allowedSpacesTree()
        val resolved = resolveAccessibleNote(args.str("uuid"), args.long("note_id"), effectiveTree)
            ?: return McpToolCallResult.error(
                "Note not found, locked, in Keychain, or outside allowed Spaces.",
                code = "NOTE_NOT_FOUND",
            )
        onResolved(resolved.note.id, resolved.displayTitle)
        return block(resolved, effectiveTree)
    }

    private fun findSpaceBranch(tree: SpacesTree, spaceRef: String?): SpaceBranch? {
        if (spaceRef.isNullOrBlank()) return tree.activeBranch()
        val needle = spaceRef.trim()
        return tree.spaces.firstOrNull { it.space.uuid.equals(needle, ignoreCase = true) }
            ?: tree.spaces.firstOrNull { it.space.name.equals(needle, ignoreCase = true) }
    }

    /**
     * Lazy 1-hop `::note` link resolver: only reads/decrypts target notes explicitly referenced
     * by `::note` directives inside [sourceContent] instead of scanning the entire workspace.
     */
    private suspend fun buildLinkedNotesResolver(
        sourceContent: String,
        currentNoteUuid: String?,
        tree: SpacesTree,
    ): (NoteeNoteLink) -> NoteeLinked {
        if ("::note" !in sourceContent) return { NoteeLinked.Absent }
        val referencedUuids = HashSet<String>()
        fun collectLinks(blocks: List<NoteeBlock>) {
            for (b in blocks) {
                when (b) {
                    is NoteeBlock.Container -> collectLinks(b.blocks)
                    is NoteeBlock.Directive -> if (isNoteeNoteLink(b)) {
                        (readNoteeNoteLink(b) as? NoteeNoteLink)?.let { referencedUuids += it.uuid.lowercase() }
                    }
                    else -> Unit
                }
            }
        }
        collectLinks(parseNoteeBlocksUnprobed(sourceContent))
        if (referencedUuids.isEmpty()) return { NoteeLinked.Absent }

        val targetsByUuid = HashMap<String, Pair<NoteEntity, String>>(referencedUuids.size)
        tree.forEachAccessibleNote { _, _, _, note ->
            val key = note.uuid.lowercase()
            if (key in referencedUuids && key !in targetsByUuid) {
                targetsByUuid[key] = note to loadContentFor(note)
            }
        }
        return { link ->
            val targetUuid = link.uuid.lowercase()
            when {
                currentNoteUuid != null && targetUuid == currentNoteUuid.lowercase() -> NoteeLinked.Itself
                targetUuid in targetsByUuid -> {
                    val (targetNote, targetText) = targetsByUuid.getValue(targetUuid)
                    val values = noteeLinkedValuesOf(parseNoteeBlocksUnprobed(targetText), link.name)
                    NoteeLinked.Found(targetNote.id, targetNote.title, targetNote.deletedAt != null, values)
                }
                else -> NoteeLinked.Absent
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
                    if (schema.vars.isNotEmpty()) put("vars", buildJsonArray { schema.vars.forEach { add(JsonPrimitive(it)) } })
                    if (schema.tables.isNotEmpty()) put("tables", buildJsonArray { schema.tables.forEach { add(JsonPrimitive(it.name)) } })
                }
            }
        }

        suspend fun folderJson(fb: FolderBranch): JsonObject = buildJsonObject {
            put("folder_id", fb.folder.id)
            put("uuid", fb.folder.uuid)
            put("name", fb.folder.name)
            put("note_count", fb.notes.size)
            if (includeNotes) put("notes", buildJsonArray { fb.notes.forEach { add(noteSummaryJson(it)) } })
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
                                add(buildJsonObject {
                                    put("container_id", cb.container.id)
                                    put("uuid", cb.container.uuid)
                                    put("name", cb.container.name)
                                    put("color", cb.container.color.name)
                                    put("is_encrypted", cb.container.isEncrypted)
                                    put("is_locked", cb.isLocked)
                                    if (!cb.isLocked) {
                                        put("folders", buildJsonArray { cb.folders.forEach { add(folderJson(it)) } })
                                        if (includeNotes) put("notes", buildJsonArray { cb.notes.forEach { add(noteSummaryJson(it)) } })
                                        else put("direct_note_count", cb.notes.size)
                                    }
                                })
                            }
                        })
                        put("folders", buildJsonArray { branch.tree.folders.forEach { add(folderJson(it)) } })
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
        val resolvedOpen = openNoteId?.let { resolveAccessibleNote(null, it, tree) }
        val today = AgendaDate.today(clock)

        return McpToolCallResult.json(buildJsonObject {
            put("today", today.toIso())
            put("current_week_iso", today.isoWeekKey())
            put("active_space", activeBranch?.let {
                buildJsonObject {
                    put("space_id", it.space.id)
                    put("uuid", it.space.uuid)
                    put("name", it.space.name)
                }
            } ?: JsonNull)
            put("open_note", resolvedOpen?.let {
                buildJsonObject {
                    put("note_id", it.note.id)
                    put("uuid", it.note.uuid)
                    put("title", it.displayTitle)
                    put("path", it.pathLabel)
                    put("space", it.space.name)
                    put("is_encrypted", it.isEncrypted)
                    put("content_hash", md5Hex(it.content))
                    put("length", it.content.length)
                    if (includeContent) put("content", it.content)
                }
            } ?: JsonNull)
        })
    }

    private suspend fun toolSearchNotes(args: JsonObject): McpToolCallResult {
        val query = args.str("query")?.trim().orEmpty()
        if (query.isEmpty()) return McpToolCallResult.error("query must not be empty.", code = "INVALID_PARAMS")
        val spaceFilter = args.str("space")
        val maxResults = (args.int("max_results") ?: 30).coerceIn(1, 100)
        val mode = (args.str("mode") ?: "hybrid").lowercase()
        if (mode !in setOf("hybrid", "lexical", "semantic")) {
            return McpToolCallResult.error("mode must be 'hybrid', 'lexical', or 'semantic'.", code = "INVALID_PARAMS")
        }
        val tree = allowedSpacesTree()
        val filteredTree = if (!spaceFilter.isNullOrBlank()) {
            val branch = findSpaceBranch(tree, spaceFilter)
                ?: return McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            SpacesTree(spaces = listOf(branch), activeSpaceId = branch.space.id)
        } else tree

        val unlockedBodies = HashMap<Long, String>()
        val uuidByNoteId = HashMap<Long, String>()
        for (branch in filteredTree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.isLocked) continue
                val notesInCb = cb.notes + cb.folders.flatMap { it.notes }
                notesInCb.forEach { uuidByNoteId[it.id] = it.uuid }
                if (cb.container.isEncrypted && notesInCb.isNotEmpty()) {
                    noteRepository.withTheirTexts(notesInCb).forEach { unlockedBodies[it.id] = it.content }
                }
            }
            branch.tree.folders.forEach { fb -> fb.notes.forEach { uuidByNoteId[it.id] = it.uuid } }
        }
        val editorState = noteRepository.noteEditorSession.editorStateFlow.value
        val corpus = buildDeepSearchCorpus(
            spacesTree = filteredTree,
            fileNamesByStoredName = fileNamesByStoredName(),
            unlockedEncryptedBodies = unlockedBodies,
            activeEditorNoteId = editorState.noteId,
            activeEditorText = editorState.noteId?.let { editorState.textFieldValue.text },
        )
        val lexical = if (mode == "semantic") {
            DeepSearchResults(query = query, lockedContainerCount = corpus.lockedContainerCountAll)
        } else {
            DeepSearchEngine.search(corpus, query, DeepSearchScope.ALL_SPACES, maxPerNote = 5, maxTotal = maxResults)
        }
        val results = if (mode != "lexical" && semanticSearch != null) {
            val hits = semanticSearch.searchNotesAndFiles(
                query = query,
                scope = DeepSearchScope.ALL_SPACES,
                corpus = corpus,
                noteUuidByNoteId = uuidByNoteId,
                limit = maxResults,
            )
            DeepSearchHybridMerger.merge(
                lexical = lexical,
                semanticHits = hits,
                corpus = corpus,
                noteUuidByNoteId = uuidByNoteId,
                scope = DeepSearchScope.ALL_SPACES,
                maxTotal = maxResults,
            )
        } else {
            lexical
        }
        return McpToolCallResult.json(buildJsonObject {
            put("query", results.query)
            put("mode", mode)
            put("total_notes", results.totalNotes)
            put("total_files", results.totalFiles)
            put("total_occurrences", results.totalOccurrences)
            put("locked_container_count", results.lockedContainerCount)
            put("groups", buildJsonArray {
                results.groups.forEach { group ->
                    add(buildJsonObject {
                        put("space", group.spaceName)
                        put("occurrences", buildJsonArray {
                            group.occurrences.forEach { occ ->
                                add(buildJsonObject {
                                    put("kind", occ.kind.name.lowercase())
                                    put(
                                        "match_type",
                                        when {
                                            occ.isSemanticOnly -> "semantic"
                                            occ.semanticScore != null -> "hybrid"
                                            else -> "lexical"
                                        }
                                    )
                                    occ.semanticScore?.let { s ->
                                        put("semantic_score", kotlin.math.round(s * 1000.0) / 1000.0)
                                    }
                                    occ.semanticModality?.let { mod ->
                                        put("modality", mod.wire.lowercase())
                                    }
                                    put("note_id", occ.noteId)
                                    uuidByNoteId[occ.noteId]?.let { put("note_uuid", it) }
                                    put("note_title", occ.noteTitle)
                                    put("path", occ.pathLabel)
                                    put("is_encrypted", occ.isUnlockedEncrypted)
                                    occ.lineNumber?.let { put("line", it) }
                                    occ.filePageNumber?.let { put("page", it) }
                                    put("snippet", occ.snippet)
                                    occ.fileDisplayName?.let { put("file_name", it) }
                                    occ.fileStoredName?.let { put("stored_name", it) }
                                })
                            }
                        })
                    })
                }
            })
        })
    }

    private suspend fun toolFindSimilarNotes(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, tree ->
            val limit = (args.int("limit") ?: 5).coerceIn(1, 20)
            val svc = semanticSearch
                ?: return@withAccessibleNote McpToolCallResult.error(
                    "Semantic search is not available in this session.",
                    code = "SEMANTIC_UNAVAILABLE",
                )
            val allowedSpaceIds = tree.spaces.mapTo(HashSet()) { it.space.id }
            val items = svc.findSimilarNotes(resolved.note.uuid, limit = (limit * 3).coerceAtMost(60))
                .filter { item -> item.spaceId == null || item.spaceId in allowedSpaceIds }
                .take(limit)
            McpToolCallResult.json(buildJsonObject {
                put("source_note_id", resolved.note.id)
                put("source_note_uuid", resolved.note.uuid)
                put("source_note_title", resolved.note.title)
                put("total", items.size)
                put("similar_notes", buildJsonArray {
                    items.forEach { item ->
                        add(buildJsonObject {
                            put("note_id", item.noteId)
                            put("note_uuid", item.noteUuid)
                            put("title", item.title)
                            put("space", item.spaceName)
                            put("path", item.pathLabel)
                            put("similarity", kotlin.math.round(item.similarity * 1000.0) / 1000.0)
                        })
                    }
                })
            })
        }

    private suspend fun toolSearchAttachments(args: JsonObject): McpToolCallResult {
        val query = args.str("query")?.trim().orEmpty()
        if (query.isEmpty()) return McpToolCallResult.error("query must not be empty.", code = "INVALID_PARAMS")
        val spaceFilter = args.str("space")
        val modalityArg = (args.str("modality") ?: "all").lowercase()
        val wantedModality: SemanticModality? = when (modalityArg) {
            "all" -> null
            "text" -> SemanticModality.TEXT
            "image" -> SemanticModality.IMAGE
            "video" -> SemanticModality.VIDEO
            "audio" -> SemanticModality.AUDIO
            else -> return McpToolCallResult.error(
                "modality must be 'all', 'text', 'image', 'video', or 'audio'.",
                code = "INVALID_PARAMS",
            )
        }
        val limit = (args.int("limit") ?: 20).coerceIn(1, 60)
        val svc = semanticSearch
            ?: return McpToolCallResult.error("Semantic search is not available in this session.", code = "SEMANTIC_UNAVAILABLE")

        val tree = allowedSpacesTree()
        val filteredTree = if (!spaceFilter.isNullOrBlank()) {
            val branch = findSpaceBranch(tree, spaceFilter)
                ?: return McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            SpacesTree(spaces = listOf(branch), activeSpaceId = branch.space.id)
        } else tree

        val unlockedBodies = HashMap<Long, String>()
        val uuidByNoteId = HashMap<Long, String>()
        for (branch in filteredTree.spaces) {
            for (cb in branch.tree.containers) {
                if (cb.isLocked) continue
                val notesInCb = cb.notes + cb.folders.flatMap { it.notes }
                notesInCb.forEach { uuidByNoteId[it.id] = it.uuid }
                if (cb.container.isEncrypted && notesInCb.isNotEmpty()) {
                    noteRepository.withTheirTexts(notesInCb).forEach { unlockedBodies[it.id] = it.content }
                }
            }
            branch.tree.folders.forEach { fb -> fb.notes.forEach { uuidByNoteId[it.id] = it.uuid } }
        }
        val editorState = noteRepository.noteEditorSession.editorStateFlow.value
        val corpus = buildDeepSearchCorpus(
            spacesTree = filteredTree,
            fileNamesByStoredName = fileNamesByStoredName(),
            unlockedEncryptedBodies = unlockedBodies,
            activeEditorNoteId = editorState.noteId,
            activeEditorText = editorState.noteId?.let { editorState.textFieldValue.text },
        )

        val hostsByStored = HashMap<String, MutableList<Pair<com.melanoxy.noteelus.data.search.DeepSearchDocument, com.melanoxy.noteelus.data.search.DeepSearchAttachment>>>()
        for (doc in corpus.documents) {
            for (att in doc.attachments) {
                hostsByStored.getOrPut(att.storedName) { mutableListOf() }.add(doc to att)
            }
        }

        val hits = svc.searchNotesAndFiles(
            query = query,
            scope = DeepSearchScope.ALL_SPACES,
            corpus = corpus,
            noteUuidByNoteId = uuidByNoteId,
            limit = (limit * 3).coerceAtMost(120),
        ).filter { hit ->
            val isFile = hit.ownerKind == SEMANTIC_OWNER_FILE || hit.ownerKind == SEMANTIC_OWNER_SEALED_FILE
            isFile && (wantedModality == null || hit.modality == wantedModality)
        }.take(limit)

        return McpToolCallResult.json(buildJsonObject {
            put("query", query)
            put("modality", modalityArg)
            put("total", hits.size)
            put("attachments", buildJsonArray {
                hits.forEach { hit ->
                    val hosts = hostsByStored[hit.ownerUuid].orEmpty()
                    val firstHost = hosts.firstOrNull()
                    val isPdf = hit.ownerUuid.endsWith(".pdf", ignoreCase = true)
                    add(buildJsonObject {
                        put("stored_name", hit.ownerUuid)
                        firstHost?.second?.displayName?.let { put("file_name", it) }
                        put("modality", hit.modality.wire.lowercase())
                        put("semantic_score", kotlin.math.round(hit.score * 1000.0) / 1000.0)
                        hit.snippet?.let { put("snippet", it) }
                        val hitLine = hit.lineNumber
                        if (isPdf && hitLine != null && hitLine >= 1) {
                            put("page", hitLine)
                        }
                        firstHost?.first?.let { doc ->
                            put("note_id", doc.noteId)
                            uuidByNoteId[doc.noteId]?.let { put("note_uuid", it) }
                            put("note_title", doc.title)
                            put("space", doc.spaceName)
                            put("path", doc.pathLabel)
                            put("is_encrypted", doc.isUnlockedEncrypted)
                        }
                    })
                }
            })
        })
    }

    private suspend fun toolReadNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, tree ->
            val includeNotee = args.bool("include_notee") ?: true
            val attachments = extractAttachments(resolved.content, fileNamesByStoredName())
            val inspection = if (includeNotee) {
                NoteeMcpInspector.inspect(resolved.content, buildLinkedNotesResolver(resolved.content, resolved.note.uuid, tree))
            } else null
            McpToolCallResult.json(buildJsonObject {
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", resolved.displayTitle)
                put("space", resolved.space.name)
                put("space_uuid", resolved.space.uuid)
                put("path", resolved.pathLabel)
                put("favorite", resolved.note.isFavorite)
                if (!resolved.note.icon.isNullOrBlank()) put("icon", resolved.note.icon)
                put("is_encrypted", resolved.isEncrypted)
                put("updated_at_ms", resolved.note.updatedInstant.toEpochMilliseconds())
                put("content_hash", md5Hex(resolved.content))
                put("content", resolved.content)
                put("attachments", buildJsonArray {
                    attachments.forEach { att ->
                        add(buildJsonObject {
                            put("stored_name", att.storedName)
                            put("display_name", att.displayName)
                            att.legend?.let { put("legend", it) }
                            put("mime_type", att.mimeType)
                        })
                    }
                })
                if (inspection != null) put("notee", inspection.toJson())
            })
        }

    private suspend fun toolEvaluateNote(args: JsonObject, onResolved: (Long?, String?) -> Unit): McpToolCallResult {
        val rawMarkdown = args.str("markdown")
        val tree = allowedSpacesTree()
        if (rawMarkdown != null) {
            onResolved(null, null)
            return McpToolCallResult.json(
                NoteeMcpInspector.inspect(rawMarkdown, buildLinkedNotesResolver(rawMarkdown, null, tree)).toJson()
            )
        }
        return withAccessibleNote(args, { id, title -> onResolved(id, title) }, tree) { resolved, t ->
            val inspection = NoteeMcpInspector.inspect(resolved.content, buildLinkedNotesResolver(resolved.content, resolved.note.uuid, t))
            McpToolCallResult.json(buildJsonObject {
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", resolved.displayTitle)
                put("content_hash", md5Hex(resolved.content))
                put("notee", inspection.toJson())
            })
        }
    }

    // ---- ATOMIC NOTE & STRUCTURE WRITE TOOLS ----

    private sealed interface DestinationResult {
        data class Found(val branch: SpaceBranch, val place: NotePlace) : DestinationResult
        data class Error(val result: McpToolCallResult) : DestinationResult
    }

    private suspend fun resolveOrCreateDestination(
        spaceRef: String?,
        containerRef: String?,
        containerColorRaw: String?,
        folderRef: String?,
        createMissing: Boolean,
        fallbackInbox: Boolean,
    ): DestinationResult {
        val snap = loadAccessibleSnapshot()
        val branch = findSpaceBranch(snap.tree, spaceRef)
            ?: return DestinationResult.Error(McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND"))

        val targetContainer = if (!containerRef.isNullOrBlank()) {
            val wanted = containerRef.trim()
            if (snap.isKeychainRef(branch.space.id, wanted)) {
                return DestinationResult.Error(
                    McpToolCallResult.error("Targeting a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
                )
            }
            val existing = branch.tree.containers.firstOrNull {
                it.container.uuid.equals(wanted, ignoreCase = true) || it.container.name.equals(wanted, ignoreCase = true)
            }
            when {
                existing != null -> {
                    if (existing.isLocked) throw ContainerLockedException()
                    existing.container
                }
                createMissing -> {
                    val color = parseContainerColor(containerColorRaw)
                    val newId = containerDao.insertLast(ContainerEntity(name = wanted, color = color, spaceId = branch.space.id))
                    ContainerEntity(id = newId, name = wanted, color = color, spaceId = branch.space.id)
                }
                else -> return DestinationResult.Error(
                    McpToolCallResult.error("Target container '$wanted' not found.", code = "TARGET_NOT_FOUND")
                )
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
            if (existingFolder == null && targetContainer == null) {
                if (snap.isKeychainRef(branch.space.id, wanted)) {
                    return DestinationResult.Error(
                        McpToolCallResult.error("Targeting a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
                    )
                }
                val existingContainer = branch.tree.containers.firstOrNull {
                    it.container.uuid.equals(wanted, ignoreCase = true) || it.container.name.equals(wanted, ignoreCase = true)
                }
                if (existingContainer != null) {
                    if (existingContainer.isLocked) throw ContainerLockedException()
                    return DestinationResult.Found(branch, NotePlace.Container(existingContainer.container.id))
                }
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
                return DestinationResult.Error(
                    McpToolCallResult.error("Target folder '$wanted' not found.", code = "TARGET_NOT_FOUND")
                )
            }
            if (folderId <= 0L) throw ContainerLockedException()
            return DestinationResult.Found(branch, NotePlace.Folder(folderId))
        }

        if (targetContainer != null) return DestinationResult.Found(branch, NotePlace.Container(targetContainer.id))
        if (!fallbackInbox) {
            return DestinationResult.Error(
                McpToolCallResult.error("Specify target 'container' and/or 'folder'.", code = "TARGET_NOT_FOUND")
            )
        }
        val existingInbox = branch.tree.folders.firstOrNull { it.folder.name.equals("Inbox", ignoreCase = true) }
        val inboxId = existingInbox?.folder?.id ?: noteRepository.createFolder(
            FolderEntity(name = "Inbox", containerId = null, spaceId = branch.space.id)
        )
        return DestinationResult.Found(branch, NotePlace.Folder(inboxId))
    }

    private suspend fun toolCreateNote(args: JsonObject, onCreated: (Long, String) -> Unit): McpToolCallResult {
        val title = args.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return McpToolCallResult.error("title must not be empty.", code = "INVALID_PARAMS")
        val content = args.str("content").orEmpty()
        val dest = when (
            val res = resolveOrCreateDestination(
                spaceRef = args.str("space"),
                containerRef = args.str("container"),
                containerColorRaw = args.str("container_color"),
                folderRef = args.str("folder"),
                createMissing = true,
                fallbackInbox = true,
            )
        ) {
            is DestinationResult.Found -> res
            is DestinationResult.Error -> return res.result
        }
        if (noteRepository.isKeychainPlace(dest.place)) {
            return McpToolCallResult.error("Creating notes inside a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
        }
        val uuid = Uuid.random().toString()
        val noteId = noteRepository.createNote(
            place = dest.place,
            title = title,
            content = content,
            uuid = uuid,
            isFavorite = args.bool("favorite") ?: false,
            updatedInstant = clock.now(),
        )
        args.str("icon")?.trim()?.takeIf { it.isNotEmpty() }?.let { noteRepository.setNoteIcon(noteId, it, null) }
        if (args.bool("open") == true) uiActions.openNote(noteId, focusWindow = true)
        onCreated(noteId, title)
        val inspection = NoteeMcpInspector.inspect(content, buildLinkedNotesResolver(content, uuid, allowedSpacesTree()))
        return McpToolCallResult.json(buildJsonObject {
            put("note_id", noteId)
            put("uuid", uuid)
            put("title", title)
            put("space", dest.branch.space.name)
            put("content_hash", md5Hex(content))
            put("diagnostics", inspection.diagnosticsToJson())
        })
    }

    private suspend fun mutateNoteContent(
        args: JsonObject,
        requireBaseHash: Boolean,
        onResolved: (Long, String) -> Unit,
        transform: (currentContent: String) -> Pair<String?, String?>,
    ): McpToolCallResult = withAccessibleNote(args, onResolved) { resolved, tree ->
        val expectedHash = args.str("base_hash")?.trim()?.takeIf { it.isNotEmpty() }
        if (requireBaseHash && expectedHash == null) {
            return@withAccessibleNote McpToolCallResult.error(
                "base_hash is required (read the note first with read_note).",
                code = "BASE_HASH_REQUIRED",
            )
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
            return@withAccessibleNote McpToolCallResult.error(
                message = "Conflict: note changed since you last read it. Call read_note again before retrying.",
                code = "HASH_MISMATCH",
                details = buildJsonObject {
                    put("expected_hash", expectedHash)
                    put("current_hash", conflictHash)
                },
            )
        }
        if (transformError != null) return@withAccessibleNote McpToolCallResult.error(transformError!!, code = "EDIT_FAILED")
        if (!applied) return@withAccessibleNote McpToolCallResult.error("Failed to apply edit to note.", code = "EDIT_FAILED")

        val before = preEditContent
        val after = postEditContent ?: resolved.content
        val snapshotSaved = before != null && before != after && !resolved.isEncrypted
        if (snapshotSaved) {
            versionHistoryStore.recordSnapshot(
                noteUuid = resolved.note.uuid,
                title = resolved.note.title,
                content = before!!,
                noteUpdatedMillis = resolved.note.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = clock.now().toEpochMilliseconds(),
                reason = NoteSnapshotReason.MCP_EDIT,
            )
        }
        val inspection = NoteeMcpInspector.inspect(after, buildLinkedNotesResolver(after, resolved.note.uuid, tree))
        McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", resolved.displayTitle)
            put("content_hash", md5Hex(after))
            put("snapshot_saved", snapshotSaved)
            put("diagnostics", inspection.diagnosticsToJson())
            if (inspection.fields.isNotEmpty() || inspection.tables.isNotEmpty()) put("notee", inspection.toJson())
        })
    }

    private suspend fun toolPatchNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val oldText = args.str("old_text") ?: return McpToolCallResult.error("Missing 'old_text'.", code = "INVALID_PARAMS")
        val newText = args.str("new_text") ?: return McpToolCallResult.error("Missing 'new_text'.", code = "INVALID_PARAMS")
        if (oldText.isEmpty()) return McpToolCallResult.error("old_text must not be empty.", code = "INVALID_PARAMS")
        val replaceAll = args.bool("replace_all") ?: false
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            val firstIdx = current.indexOf(oldText)
            when {
                firstIdx < 0 -> null to "old_text not found in note."
                !replaceAll && current.indexOf(oldText, startIndex = firstIdx + oldText.length) >= 0 ->
                    null to "old_text matched multiple places. Provide more surrounding context or pass replace_all=true."
                replaceAll -> current.replace(oldText, newText) to null
                else -> current.replaceRange(firstIdx, firstIdx + oldText.length, newText) to null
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
                prepend -> markdown + (if (markdown.endsWith("\n")) "\n" else "\n\n") + current.trimStart('\n', '\r')
                else -> current + (if (current.endsWith("\n\n")) "" else if (current.endsWith("\n")) "\n" else "\n\n") + markdown
            }
            updated to null
        }
    }

    private suspend fun toolOverwriteNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val newContent = args.str("content") ?: return McpToolCallResult.error("Missing 'content'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = true, onResolved = onResolved) { newContent to null }
    }

    private suspend fun toolSetField(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val fieldName = args.str("field_name") ?: return McpToolCallResult.error("Missing 'field_name'.", code = "INVALID_PARAMS")
        val value = args.str("value") ?: return McpToolCallResult.error("Missing 'value'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            NoteeMcpInspector.setFieldValue(current, fieldName, value).toPair()
        }
    }

    private suspend fun toolAppendTableRow(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val valuesMap = (args["values"] as? JsonObject)?.entries?.associate { (k, v) -> k to v.asCellText() }
        val cellsList = (args["cells"] as? JsonArray)?.map { it.asCellText() }
        if (valuesMap == null && cellsList == null) {
            return McpToolCallResult.error("Provide either 'values' (column map) or 'cells' (ordered list).", code = "INVALID_PARAMS")
        }
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            NoteeMcpInspector.appendTableRow(current, args.str("table_name"), args.int("table_index"), valuesMap, cellsList).toPair()
        }
    }

    private suspend fun toolUpdateTableCell(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult {
        val rowIndex = args.int("row_index") ?: return McpToolCallResult.error("Missing 'row_index'.", code = "INVALID_PARAMS")
        val column = args.str("column") ?: return McpToolCallResult.error("Missing 'column'.", code = "INVALID_PARAMS")
        val value = args.str("value") ?: return McpToolCallResult.error("Missing 'value'.", code = "INVALID_PARAMS")
        return mutateNoteContent(args, requireBaseHash = false, onResolved = onResolved) { current ->
            NoteeMcpInspector.updateTableCell(current, args.str("table_name"), args.int("table_index"), rowIndex, column, value).toPair()
        }
    }

    private suspend fun toolRenameNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val newTitle = args.str("title")?.trim()?.takeIf { it.isNotEmpty() }
            val newFavorite = args.bool("favorite")
            if (newTitle != null) noteRepository.renameNote(resolved.note.id, newTitle)
            if (newFavorite != null) noteRepository.setFavorite(resolved.note.id, newFavorite)
            if ("icon" in args) {
                noteRepository.setNoteIcon(resolved.note.id, args.str("icon")?.trim()?.takeIf { it.isNotEmpty() }, resolved.note.iconColor)
            }
            val effectiveTitle = newTitle ?: resolved.displayTitle
            onResolved(resolved.note.id, effectiveTitle)
            McpToolCallResult.json(buildJsonObject {
                put("ok", true)
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", effectiveTitle)
                put("favorite", newFavorite ?: resolved.note.isFavorite)
            })
        }

    private suspend fun toolMoveNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val dest = when (
                val res = resolveOrCreateDestination(
                    spaceRef = args.str("space") ?: resolved.space.uuid,
                    containerRef = args.str("container"),
                    containerColorRaw = null,
                    folderRef = args.str("folder"),
                    createMissing = false,
                    fallbackInbox = false,
                )
            ) {
                is DestinationResult.Found -> res
                is DestinationResult.Error -> return@withAccessibleNote res.result
            }
            if (noteRepository.isKeychainPlace(dest.place)) {
                return@withAccessibleNote McpToolCallResult.error("Moving notes into a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
            }
            if (resolved.isEncrypted) {
                val targetContainerId = when (val place = dest.place) {
                    is NotePlace.Container -> place.containerId
                    is NotePlace.Folder -> dest.branch.tree.containers.firstOrNull { cb ->
                        cb.folders.any { it.folder.id == place.folderId }
                    }?.container?.id
                }
                if (targetContainerId != resolved.container?.id) {
                    return@withAccessibleNote McpToolCallResult.error(
                        "Refused: moving a note out of an encrypted container requires password confirmation in the Noteelus UI.",
                        code = "ENCRYPTED_BORDER",
                    )
                }
            }
            val outcome = if (dest.branch.space.id != resolved.space.id) {
                val moved = noteRepository.moveNoteToSpace(resolved.note.id, dest.branch.space.id)
                if (moved != PasteOutcome.Pasted && moved != PasteOutcome.AlreadyThere) moved
                else noteRepository.pasteNote(resolved.note.id, dest.place, isCut = true, copySuffix = "(copy)")
            } else {
                noteRepository.pasteNote(resolved.note.id, dest.place, isCut = true, copySuffix = "(copy)")
            }
            if (outcome != PasteOutcome.Pasted && outcome != PasteOutcome.AlreadyThere) {
                return@withAccessibleNote McpToolCallResult.error("Move refused or failed ($outcome).", code = "MOVE_FAILED")
            }
            McpToolCallResult.json(buildJsonObject {
                put("ok", true)
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("space", dest.branch.space.name)
            })
        }

    private suspend fun toolTrashNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            noteRepository.deleteNote(resolved.note.id)
            McpToolCallResult.json(buildJsonObject {
                put("ok", true)
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", resolved.displayTitle)
                put("trashed", true)
            })
        }

    private suspend fun toolCreateFolder(args: JsonObject): McpToolCallResult {
        val name = args.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return McpToolCallResult.error("name must not be empty.", code = "INVALID_PARAMS")
        val snap = loadAccessibleSnapshot()
        val branch = findSpaceBranch(snap.tree, args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val containerRef = args.str("container")?.trim()?.takeIf { it.isNotEmpty() }
        val parentContainer = if (containerRef != null) {
            if (snap.isKeychainRef(branch.space.id, containerRef)) {
                return McpToolCallResult.error("Creating folders inside a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
            }
            val cb = branch.tree.containers.firstOrNull {
                it.container.uuid.equals(containerRef, ignoreCase = true) || it.container.name.equals(containerRef, ignoreCase = true)
            } ?: return McpToolCallResult.error("Container '$containerRef' not found.", code = "CONTAINER_NOT_FOUND")
            if (cb.isLocked) throw ContainerLockedException()
            cb.container
        } else null

        val uuid = Uuid.random().toString()
        val id = noteRepository.createFolder(
            FolderEntity(name = name, uuid = uuid, containerId = parentContainer?.id, spaceId = if (parentContainer == null) branch.space.id else null)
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
        val branch = findSpaceBranch(allowedSpacesTree(), args.str("space"))
            ?: return McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val color = parseContainerColor(args.str("color"))
        val uuid = Uuid.random().toString()
        val id = containerDao.insertLast(ContainerEntity(name = name, color = color, uuid = uuid, spaceId = branch.space.id))
        return McpToolCallResult.json(buildJsonObject {
            put("container_id", id)
            put("uuid", uuid)
            put("name", name)
            put("color", color.name)
            put("space", branch.space.name)
        })
    }

    // ---- UI NAVIGATION ----

    private suspend fun toolOpenNote(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val opened = uiActions.openNote(resolved.note.id, focusWindow = args.bool("focus_window") ?: true)
            McpToolCallResult.json(buildJsonObject {
                put("ok", opened)
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", resolved.displayTitle)
            })
        }

    // ---- WEEKLY AGENDA TOOLS ----

    private suspend inline fun withAgenda(block: (AgendaRepository, SpacesTree) -> McpToolCallResult): McpToolCallResult {
        val repo = agendaRepository
            ?: return McpToolCallResult.error("Agenda repository is not available.", code = "AGENDA_UNAVAILABLE")
        return block(repo, allowedSpacesTree())
    }

    private suspend fun toolGetAgendaWeek(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val spaceFilter = args.str("space")
        val targetBranches = if (!spaceFilter.isNullOrBlank()) {
            val found = findSpaceBranch(tree, spaceFilter)
                ?: return@withAgenda McpToolCallResult.error("Space '$spaceFilter' not found or not allowed.", code = "SPACE_NOT_FOUND")
            listOf(found)
        } else tree.spaces
        val spaceIds = targetBranches.map { it.space.id }
        if (spaceIds.isEmpty()) return@withAgenda McpToolCallResult.error("No allowed Spaces available.", code = "NO_SPACES")
        val primarySpaceId = tree.activeBranch()?.space?.id?.takeIf { it in spaceIds } ?: spaceIds.first()
        val today = AgendaDate.today(clock)
        val targetDate = args.str("date")?.let {
            AgendaDate.parse(it) ?: return@withAgenda McpToolCallResult.error("Invalid ISO date '$it' (expected YYYY-MM-DD).", code = "INVALID_PARAMS")
        } ?: today
        val weekStart = targetDate.weekStartMonday()
        repo.ensureDefaultTemplates(primarySpaceId)
        spaceIds.forEach { repo.ensureRecurringMagnetsForWeek(it, weekStart) }
        val snapshot = repo.observeWeekSnapshot(spaceIds, primarySpaceId, weekStart, today).first()

        McpToolCallResult.json(buildJsonObject {
            put("week_iso", snapshot.weekIso)
            put("week_start", snapshot.weekStart.toIso())
            put("today", today.toIso())
            put("weekly_goal", snapshot.weeklyGoal)
            put("templates", buildJsonArray {
                snapshot.templates.forEach { t ->
                    add(buildJsonObject { put("uuid", t.uuid); put("label", t.label); put("icon", t.iconKey); put("color", t.color) })
                }
            })
            put("days", buildJsonArray {
                weekStart.weekDays().forEach { day ->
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
                        put("tasks", buildJsonArray { snapshot.dayTasksByDay[iso].orEmpty().forEach { add(agendaTaskJson(it)) } })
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
                                add(buildJsonObject { put("note_uuid", pn.pinned.noteUuid); put("title", pn.title) })
                            }
                        })
                    })
                }
            })
            put("weekly_tasks", buildJsonArray { snapshot.weeklyTasks.forEach { add(agendaTaskJson(it)) } })
            put("rollover_open_tasks", buildJsonArray { snapshot.rolloverOpenTasks.forEach { add(agendaTaskJson(it)) } })
            put("board", buildJsonObject {
                put("todo", buildJsonArray { snapshot.boardTodoTasks.forEach { add(agendaTaskJson(it)) } })
                put("waiting", buildJsonArray { snapshot.boardWaitingTasks.forEach { add(agendaTaskJson(it)) } })
                put("done", buildJsonArray { snapshot.boardDoneTasks.forEach { add(agendaTaskJson(it)) } })
                put("expired", buildJsonArray { snapshot.boardExpiredTasks.forEach { add(agendaTaskJson(it)) } })
            })
            put("pinned_notes", buildJsonArray {
                snapshot.pinnedNotes.filterNot { it.isLockedOrMissing }.forEach { pn ->
                    add(buildJsonObject { put("note_uuid", pn.pinned.noteUuid); put("title", pn.title) })
                }
            })
        })
    }

    private fun agendaTaskJson(tv: AgendaTaskView): JsonObject = buildJsonObject {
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
        tv.task.linkedAttachmentName?.let { put("linked_attachment_name", it) }
        tv.linkedAttachment?.displayName?.let { put("linked_attachment_label", it) }
        tv.task.linkedEventCalendarId?.let { put("linked_event_calendar_id", it) }
        tv.task.linkedEventId?.let { put("linked_event_id", it) }
        tv.linkedEvent?.title?.let { put("linked_event_title", it) }
        tv.task.linkedTaskUuid?.let { put("linked_task_uuid", it) }
        tv.linkedTask?.title?.let { put("linked_task_title", it) }
        if (tv.subtaskViews.isNotEmpty()) {
            tv.subtaskCompletionPercent?.let { put("completion_percent", it) }
            put("subtasks", buildJsonArray {
                tv.subtaskViews.forEach { sv ->
                    val st = sv.subtask
                    add(buildJsonObject {
                        put("id", st.id)
                        put("title", st.title)
                        put("done", st.done)
                        st.dueDateIso?.let { put("due_date", it) }
                        st.linkedNoteUuid?.let { put("linked_note_uuid", it) }
                        sv.linkedNoteTitle?.let { put("linked_note_title", it) }
                        st.linkedAttachmentName?.let { put("linked_attachment_name", it) }
                        sv.linkedAttachment?.displayName?.let { put("linked_attachment_label", it) }
                        st.linkedEventCalendarId?.let { put("linked_event_calendar_id", it) }
                        st.linkedEventId?.let { put("linked_event_id", it) }
                        sv.linkedEvent?.title?.let { put("linked_event_title", it) }
                        st.linkedTaskUuid?.let { put("linked_task_uuid", it) }
                        sv.linkedTask?.title?.let { put("linked_task_title", it) }
                    })
                }
            })
        }
    }

    private suspend fun toolAddAgendaTask(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val title = args.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return@withAgenda McpToolCallResult.error("title must not be empty.", code = "INVALID_PARAMS")
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return@withAgenda McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val dateIso = args.str("date")?.trim()?.takeIf { it.isNotEmpty() }
        val weekIso = args.str("week_iso")?.trim()?.takeIf { it.isNotEmpty() }
        val boardStatusRaw = args.str("board_status")?.trim()?.uppercase()
        val dueDateIso = args.str("due_date")?.trim()?.takeIf { it.isNotEmpty() }
        val priority = args.bool("priority") ?: false
        val linkedNoteUuid = args.str("linked_note_uuid")?.trim()?.takeIf { it.isNotEmpty() }
        if (linkedNoteUuid != null && resolveAccessibleNote(linkedNoteUuid, null, tree) == null) {
            return@withAgenda McpToolCallResult.error("linked_note_uuid '$linkedNoteUuid' not found or not accessible.", code = "NOTE_NOT_FOUND")
        }
        if (dateIso != null && AgendaDate.parse(dateIso) == null) {
            return@withAgenda McpToolCallResult.error("Invalid ISO date '$dateIso'.", code = "INVALID_PARAMS")
        }
        if (dueDateIso != null && AgendaDate.parse(dueDateIso) == null) {
            return@withAgenda McpToolCallResult.error("Invalid ISO due_date '$dueDateIso'.", code = "INVALID_PARAMS")
        }
        val (parsedSubtasks, subtasksErr) = parseMcpSubtasks(args, tree)
        if (subtasksErr != null) return@withAgenda subtasksErr
        val subtasks = parsedSubtasks ?: emptyList()

        val effectiveDueDate = dueDateIso ?: dateIso
        val status = AgendaBoardStatus.fromWire(boardStatusRaw) ?: AgendaBoardStatus.TODO
        val taskUuid = repo.addBoardTask(
            spaceId = branch.space.id,
            title = title,
            status = status,
            priority = priority,
            dueDateIso = effectiveDueDate,
            linkedNoteUuid = linkedNoteUuid,
            subtasks = subtasks,
        )
        McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("task_uuid", taskUuid)
            put("title", title)
            put("space", branch.space.name)
        })
    }

    private suspend fun toolUpdateAgendaTask(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val taskUuid = args.str("task_uuid")?.trim().orEmpty()
        if (taskUuid.isEmpty()) return@withAgenda McpToolCallResult.error("Missing 'task_uuid'.", code = "INVALID_PARAMS")
        val taskSpace = repo.taskSpaceId(taskUuid)
            ?: return@withAgenda McpToolCallResult.error("Agenda task '$taskUuid' not found.", code = "TASK_NOT_FOUND")
        if (tree.spaces.none { it.space.id == taskSpace }) {
            return@withAgenda McpToolCallResult.error("Agenda task belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }
        val (parsedSubtasks, subtasksErr) = parseMcpSubtasks(args, tree)
        if (subtasksErr != null) return@withAgenda subtasksErr
        args.str("title")?.trim()?.takeIf { it.isNotEmpty() }?.let { repo.updateTaskTitle(taskUuid, it) }
        args.str("board_status")?.trim()?.uppercase()?.let { raw ->
            val status = AgendaBoardStatus.fromWire(raw)
                ?: return@withAgenda McpToolCallResult.error("Invalid board_status '$raw'.", code = "INVALID_PARAMS")
            repo.setBoardTaskStatus(taskUuid, status)
        }
        args.bool("done")?.let { repo.setTaskDone(taskUuid, it) }
        args.bool("priority")?.let { repo.setTaskPriority(taskUuid, it) }
        if ("due_date" in args) {
            val raw = args.str("due_date")?.trim().orEmpty()
            if (raw.isNotEmpty() && AgendaDate.parse(raw) == null) {
                return@withAgenda McpToolCallResult.error("Invalid ISO due_date '$raw'.", code = "INVALID_PARAMS")
            }
            repo.setTaskDueDate(taskUuid, raw.takeIf { it.isNotEmpty() })
        }
        if ("linked_note_uuid" in args) {
            val raw = args.str("linked_note_uuid")?.trim().orEmpty()
            if (raw.isNotEmpty() && resolveAccessibleNote(raw, null, tree) == null) {
                return@withAgenda McpToolCallResult.error("linked_note_uuid '$raw' not found or not accessible.", code = "NOTE_NOT_FOUND")
            }
            repo.linkNoteToTask(taskUuid, raw.takeIf { it.isNotEmpty() })
        }
        if (parsedSubtasks != null) {
            repo.setTaskSubtasks(taskUuid, parsedSubtasks)
        }
        McpToolCallResult.json(buildJsonObject { put("ok", true); put("task_uuid", taskUuid) })
    }

    private suspend fun parseMcpSubtasks(
        args: JsonObject,
        tree: SpacesTree,
    ): Pair<List<AgendaSubtask>?, McpToolCallResult?> {
        if ("subtasks" !in args) return null to null
        val arr = args["subtasks"] as? JsonArray
            ?: return null to McpToolCallResult.error("subtasks must be an array of objects.", code = "INVALID_PARAMS")
        val result = ArrayList<AgendaSubtask>(arr.size)
        for (el in arr) {
            val obj = el as? JsonObject
                ?: return null to McpToolCallResult.error("Each subtask must be a JSON object.", code = "INVALID_PARAMS")
            val title = obj.str("title")?.trim().orEmpty()
            if (title.isEmpty()) {
                return null to McpToolCallResult.error("Subtask title must not be empty.", code = "INVALID_PARAMS")
            }
            val dueDate = obj.str("due_date")?.trim()?.takeIf { it.isNotEmpty() }
            if (dueDate != null && AgendaDate.parse(dueDate) == null) {
                return null to McpToolCallResult.error("Invalid subtask ISO due_date '$dueDate'.", code = "INVALID_PARAMS")
            }
            val linkedNoteUuid = obj.str("linked_note_uuid")?.trim()?.takeIf { it.isNotEmpty() }
            if (linkedNoteUuid != null && resolveAccessibleNote(linkedNoteUuid, null, tree) == null) {
                return null to McpToolCallResult.error("Subtask linked_note_uuid '$linkedNoteUuid' not found or not accessible.", code = "NOTE_NOT_FOUND")
            }
            result += AgendaSubtask(
                id = obj.str("id")?.trim()?.takeIf { it.isNotEmpty() } ?: Uuid.random().toString(),
                title = title,
                done = obj.bool("done") ?: false,
                dueDateIso = dueDate,
                linkedNoteUuid = linkedNoteUuid,
                linkedAttachmentName = obj.str("linked_attachment_name")?.trim()?.takeIf { it.isNotEmpty() },
                linkedAttachmentLabel = obj.str("linked_attachment_label")?.trim()?.takeIf { it.isNotEmpty() },
                linkedEventCalendarId = obj.str("linked_event_calendar_id")?.trim()?.takeIf { it.isNotEmpty() },
                linkedEventId = obj.str("linked_event_id")?.trim()?.takeIf { it.isNotEmpty() },
                linkedEventTitle = obj.str("linked_event_title")?.trim()?.takeIf { it.isNotEmpty() },
                linkedTaskUuid = obj.str("linked_task_uuid")?.trim()?.takeIf { it.isNotEmpty() },
                linkedTaskTitle = obj.str("linked_task_title")?.trim()?.takeIf { it.isNotEmpty() },
                remindersEnabled = obj.bool("reminders_enabled") ?: false,
            )
        }
        return result to null
    }

    private suspend fun toolDeleteAgendaTask(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val taskUuid = args.str("task_uuid")?.trim().orEmpty()
        if (taskUuid.isEmpty()) return@withAgenda McpToolCallResult.error("Missing 'task_uuid'.", code = "INVALID_PARAMS")
        val taskSpace = repo.taskSpaceId(taskUuid)
            ?: return@withAgenda McpToolCallResult.error("Agenda task '$taskUuid' not found.", code = "TASK_NOT_FOUND")
        if (tree.spaces.none { it.space.id == taskSpace }) {
            return@withAgenda McpToolCallResult.error("Agenda task belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }
        repo.deleteTask(taskUuid)
        McpToolCallResult.json(buildJsonObject { put("ok", true); put("task_uuid", taskUuid) })
    }

    private suspend fun toolSetWeeklyGoal(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val goal = args.str("goal") ?: return@withAgenda McpToolCallResult.error("Missing 'goal'.", code = "INVALID_PARAMS")
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return@withAgenda McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        val weekIso = args.str("week_iso")?.trim()?.takeIf { it.isNotEmpty() }
            ?: args.str("date")?.let {
                AgendaDate.parse(it)?.isoWeekKey()
                    ?: return@withAgenda McpToolCallResult.error("Invalid ISO date '$it'.", code = "INVALID_PARAMS")
            }
            ?: AgendaDate.today(clock).isoWeekKey()
        repo.updateWeeklyGoal(branch.space.id, weekIso, goal)
        McpToolCallResult.json(buildJsonObject {
            put("ok", true); put("space", branch.space.name); put("week_iso", weekIso); put("goal", goal)
        })
    }

    private suspend fun toolPlaceAgendaMagnet(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val dateIso = args.str("date")?.trim().orEmpty()
        val parsedDate = AgendaDate.parse(dateIso)
            ?: return@withAgenda McpToolCallResult.error("Invalid ISO date '$dateIso'.", code = "INVALID_PARAMS")
        val branch = findSpaceBranch(tree, args.str("space"))
            ?: return@withAgenda McpToolCallResult.error("Target Space not found or not allowed.", code = "SPACE_NOT_FOUND")
        repo.ensureDefaultTemplates(branch.space.id)
        val snap = repo.observeWeekSnapshot(listOf(branch.space.id), branch.space.id, parsedDate.weekStartMonday(), parsedDate).first()
        val templateUuidArg = args.str("template_uuid")?.trim()
        val templateLabelArg = args.str("template_label")?.trim()
        val template = when {
            !templateUuidArg.isNullOrEmpty() -> snap.templates.firstOrNull { it.uuid == templateUuidArg }
            !templateLabelArg.isNullOrEmpty() -> snap.templates.firstOrNull { it.label.equals(templateLabelArg, ignoreCase = true) }
            else -> return@withAgenda McpToolCallResult.error("Provide 'template_uuid' or 'template_label'.", code = "INVALID_PARAMS")
        } ?: return@withAgenda McpToolCallResult.error(
            "Magnet template not found. Available templates: ${snap.templates.joinToString(", ") { it.label }}",
            code = "TEMPLATE_NOT_FOUND",
        )
        val instanceUuid = repo.placeMagnet(branch.space.id, template.uuid, dateIso, args.str("detail").orEmpty())
        val recurring = args.bool("weekly_recurring") ?: false
        if (!recurring) {
            repo.setMagnetWeeklyRecurrence(instanceUuid, recurring = false)
        }
        McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("instance_uuid", instanceUuid)
            put("template", template.label)
            put("date", dateIso)
            put("recurring", recurring)
        })
    }

    private suspend fun toolToggleAgendaMagnet(args: JsonObject): McpToolCallResult = withAgenda { repo, tree ->
        val instanceUuid = args.str("instance_uuid")?.trim().orEmpty()
        if (instanceUuid.isEmpty()) return@withAgenda McpToolCallResult.error("Missing 'instance_uuid'.", code = "INVALID_PARAMS")
        val instSpace = repo.magnetInstanceSpaceId(instanceUuid)
            ?: return@withAgenda McpToolCallResult.error("Magnet instance '$instanceUuid' not found.", code = "MAGNET_NOT_FOUND")
        if (tree.spaces.none { it.space.id == instSpace }) {
            return@withAgenda McpToolCallResult.error("Magnet belongs to a Space not allowed by MCP settings.", code = "SPACE_FORBIDDEN")
        }
        if (args.bool("delete") == true) {
            repo.deleteMagnetInstance(instanceUuid)
            return@withAgenda McpToolCallResult.json(buildJsonObject { put("ok", true); put("instance_uuid", instanceUuid); put("deleted", true) })
        }
        val detail = args.str("detail")
        if (detail != null) repo.updateMagnetDetail(instanceUuid, detail)
        val doneArg = args.bool("done")
        when {
            doneArg != null -> repo.setMagnetDone(instanceUuid, doneArg)
            detail == null -> repo.toggleMagnetDone(instanceUuid)
        }
        McpToolCallResult.json(buildJsonObject { put("ok", true); put("instance_uuid", instanceUuid) })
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
            for (span in noteeEmbedSpansOf(line).orEmpty()) {
                val dest = span.embed.dest
                if (!STORED_NAME.matches(dest) || !seen.add(dest)) continue
                val legend = span.embed.alt.takeIf { it.isNotBlank() }
                result += ExtractedAttachment(dest, fileNames[dest] ?: legend ?: dest, legend, mimeTypeOf(dest))
            }
        }
        return result
    }

    private suspend fun toolListAttachments(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val list = extractAttachments(resolved.content, fileNamesByStoredName())
            McpToolCallResult.json(buildJsonObject {
                put("note_id", resolved.note.id)
                put("uuid", resolved.note.uuid)
                put("title", resolved.displayTitle)
                put("attachments", buildJsonArray {
                    list.forEach { att ->
                        val size = attachmentPort.sizeOfAttachment(att.storedName, resolved.encryptedContainerUuid)
                        add(buildJsonObject {
                            put("stored_name", att.storedName)
                            put("display_name", att.displayName)
                            att.legend?.let { put("legend", it) }
                            put("mime_type", att.mimeType)
                            size?.let { put("size_bytes", it) }
                            put("is_encrypted", resolved.isEncrypted)
                        })
                    }
                })
            })
        }

    private suspend fun toolReadAttachment(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val storedName = args.str("stored_name")?.trim().orEmpty()
            if (storedName.isEmpty() || !STORED_NAME.matches(storedName)) {
                return@withAccessibleNote McpToolCallResult.error("Invalid stored_name.", code = "INVALID_PARAMS")
            }
            val att = extractAttachments(resolved.content, fileNamesByStoredName())
                .firstOrNull { it.storedName.equals(storedName, ignoreCase = true) }
                ?: return@withAccessibleNote McpToolCallResult.error(
                    "Attachment '$storedName' is not referenced by this note.",
                    code = "ATTACHMENT_NOT_FOUND",
                )
            when (val read = attachmentPort.readAttachment(att.storedName, att.displayName, att.legend, resolved.encryptedContainerUuid)) {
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

    private suspend fun toolAttachFile(args: JsonObject, onResolved: (Long, String) -> Unit): McpToolCallResult =
        withAccessibleNote(args, onResolved) { resolved, _ ->
            val localPath = args.str("local_path")?.trim().orEmpty()
            if (localPath.isEmpty()) return@withAccessibleNote McpToolCallResult.error("Missing 'local_path'.", code = "INVALID_PARAMS")
            val appendToNote = args.bool("append_to_note") ?: true
            val attached = when (
                val outcome = attachmentPort.attachLocalFile(
                    noteId = resolved.note.id,
                    place = resolved.place,
                    openText = resolved.content,
                    localPath = localPath,
                    legend = args.str("legend").orEmpty(),
                )
            ) {
                is McpAttachFileResult.Attached -> outcome
                is McpAttachFileResult.Error -> return@withAccessibleNote McpToolCallResult.error(outcome.message, code = "ATTACH_ERROR")
            }
            if (appendToNote) {
                if (!resolved.isEncrypted) {
                    versionHistoryStore.recordSnapshot(
                        noteUuid = resolved.note.uuid,
                        title = resolved.note.title,
                        content = resolved.content,
                        noteUpdatedMillis = resolved.note.updatedInstant.toEpochMilliseconds(),
                        savedAtMillis = clock.now().toEpochMilliseconds(),
                        reason = NoteSnapshotReason.MCP_EDIT,
                    )
                }
                noteRepository.appendOrPrependNoteContent(resolved.note.id, attached.markdownEmbed, prepend = false)
            }
            McpToolCallResult.json(buildJsonObject {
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
        val items = clipboardPort.search(
            query = args.str("query"),
            kind = args.str("kind")?.lowercase(),
            pinnedOnly = args.bool("pinned_only") ?: false,
            limit = (args.int("limit") ?: 20).coerceIn(1, 100),
        )
        return McpToolCallResult.json(buildJsonObject {
            put("count", items.size)
            put("entries", buildJsonArray {
                items.forEach { item ->
                    add(buildJsonObject {
                        put("id", item.id)
                        put("kind", item.kind)
                        item.text?.let { put("text", it) }
                        if (item.filePaths.isNotEmpty()) put("file_paths", buildJsonArray { item.filePaths.forEach { add(JsonPrimitive(it)) } })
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
        "noteelus://guide/notee1" -> McpResourceContents(uri, "text/markdown", "# Noteelus Notee 1 Reference\n\n$NOTEE_1_SYNTAX_REFERENCE")
        "noteelus://workspace/index" -> McpResourceContents(
            uri, "application/json", toolGetWorkspaceTree(JsonObject(emptyMap())).content.firstOrNull()?.text.orEmpty()
        )
        "noteelus://active-note" -> {
            val resolved = noteRepository.noteEditorSession.openNoteId?.let { resolveAccessibleNote(null, it) }
            val text = resolved?.let {
                "<!-- uuid: ${it.note.uuid} | hash: ${md5Hex(it.content)} | path: ${it.pathLabel} -->\n# ${it.note.title}\n\n${it.content}"
            } ?: "<!-- No accessible note is currently open in Noteelus. -->"
            McpResourceContents(uri, "text/markdown", text)
        }
        "noteelus://agenda/this-week" -> McpResourceContents(
            uri, "application/json", toolGetAgendaWeek(JsonObject(emptyMap())).content.firstOrNull()?.text.orEmpty()
        )
        else -> null
    }

    private fun getPrompt(name: String, args: JsonObject): McpPromptResult? = when (name) {
        "summarize_active_note" -> {
            val style = args.str("style")?.takeIf { it.isNotBlank() } ?: "concise bullet points"
            McpPromptResult(
                description = "Summarize the active Noteelus note",
                messages = listOf(McpPromptMessage("user", McpContentBlock.text(
                    "Call `get_active_context` and `read_note` on the currently open note in Noteelus, then summarize it ($style), highlighting open tasks (`- [ ]`) and any evaluated Notee 1 `::var` fields or `Table:` totals. Reply in the note's language."
                ))),
            )
        }
        "weekly_review" -> {
            val dateHint = args.str("date")?.takeIf { it.isNotBlank() }?.let { " for date $it" }.orEmpty()
            McpPromptResult(
                description = "Weekly agenda review",
                messages = listOf(McpPromptMessage("user", McpContentBlock.text(
                    "Call `get_agenda_week`$dateHint and review my weekly goal, rollover tasks, day/weekly tasks, Kanban board, magnets, and cached calendar events. Propose a clear, prioritized plan for the rest of the week and ask before modifying anything."
                ))),
            )
        }
        "create_structured_note" -> {
            val topic = args.str("topic")?.takeIf { it.isNotBlank() } ?: "the requested topic"
            val dest = args.str("destination")?.takeIf { it.isNotBlank() }?.let { " in $it" }.orEmpty()
            McpPromptResult(
                description = "Author a structured Notee 1 note",
                messages = listOf(McpPromptMessage("user", McpContentBlock.text(
                    "First read resource `noteelus://guide/notee1`, then create a clean, well-structured Notee 1 note about $topic$dest using `create_note` (leveraging `::var` fields, named `Table:` formulas, callouts, or `:::details` where helpful). Verify `diagnostics` is empty."
                ))),
            )
        }
        else -> null
    }

    // ---- SMALL HELPERS ----

    private fun containerLockedError() = McpToolCallResult.error(
        "Target encrypted container is locked. Unlock it in Noteelus first.",
        code = "CONTAINER_LOCKED",
    )

    private fun parseContainerColor(raw: String?): ContainerColor =
        ContainerColor.fromWire(raw)

    private fun NoteeEditOutcome.toPair(): Pair<String?, String?> = when (this) {
        is NoteeEditOutcome.Updated -> newContent to null
        is NoteeEditOutcome.Failed -> null to message
    }

    private fun JsonElement.asCellText(): String = when (this) {
        is JsonNull -> ""
        is JsonPrimitive -> contentOrNull.orEmpty()
        else -> toString()
    }

    // ---- WHITEBOARD TOOLS ----

    private suspend fun toolReadWhiteboard(
        args: JsonObject,
        onResolved: (Long, String) -> Unit,
    ): McpToolCallResult = withAccessibleNote(args, onResolved) { resolved, tree ->
        val storageSvc = whiteboardStorage
            ?: return@withAccessibleNote McpToolCallResult.error("Whiteboard storage is unavailable.", code = "WHITEBOARD_UNAVAILABLE")
        val boardIndex = args.int("board_index") ?: 0
        val boardBlocks = parseNoteeBlocksUnprobed(resolved.content)
            .filterIsInstance<NoteeBlock.Code>()
            .filter { noteeBoardKindOf(it.language) != null }
        val block = boardBlocks.getOrNull(boardIndex)
            ?: return@withAccessibleNote McpToolCallResult.error(
                "No whiteboard block found at board_index=$boardIndex.",
                code = "WHITEBOARD_NOT_FOUND",
            )
        var spec = parseNoteeBoardFence(block)
        var docNoteId = resolved.note.id
        var storedFile = spec.storedFileName
        if (spec.linkedNoteUuid != null) {
            val linkedResolved = resolveAccessibleNote(spec.linkedNoteUuid, null, tree)
                ?: return@withAccessibleNote McpToolCallResult.error(
                    "Linked standalone whiteboard is locked, outside allowed Spaces, or missing.",
                    code = "NOTE_NOT_FOUND",
                )
            val linkedBlock = parseNoteeBlocksUnprobed(linkedResolved.content)
                .filterIsInstance<NoteeBlock.Code>()
                .firstOrNull { noteeBoardKindOf(it.language) != null }
                ?: return@withAccessibleNote McpToolCallResult.error("Linked note has no whiteboard block.", code = "WHITEBOARD_NOT_FOUND")
            val linkedSpec = parseNoteeBoardFence(linkedBlock)
            docNoteId = linkedResolved.note.id
            storedFile = linkedSpec.storedFileName
            spec = linkedSpec
        }
        val doc = if (storedFile != null) {
            storageSvc.loadBoard(docNoteId, storedFile) ?: WhiteboardDocument()
        } else {
            WhiteboardDocument()
        }
        McpToolCallResult.json(buildJsonObject {
            put("note_id", resolved.note.id)
            put("uuid", resolved.note.uuid)
            put("title", resolved.displayTitle)
            put("is_standalone", isStandaloneWhiteboardNote(resolved.content))
            put("board_index", boardIndex)
            storedFile?.let { put("stored_file_name", it) }
            put("content_hash", md5Hex(resolved.content))
            put("element_count", doc.elements.size)
            put("document", WhiteboardJsonCodec.encodeToJsonElement(doc))
        })
    }

    private suspend fun toolCreateWhiteboard(
        args: JsonObject,
        onCreated: (Long, String) -> Unit,
    ): McpToolCallResult {
        val storageSvc = whiteboardStorage
            ?: return McpToolCallResult.error("Whiteboard storage is unavailable.", code = "WHITEBOARD_UNAVAILABLE")
        val title = args.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return McpToolCallResult.error("title must not be empty.", code = "INVALID_PARAMS")
        val dest = when (
            val res = resolveOrCreateDestination(
                spaceRef = args.str("space"),
                containerRef = args.str("container"),
                containerColorRaw = args.str("container_color"),
                folderRef = args.str("folder"),
                createMissing = true,
                fallbackInbox = true,
            )
        ) {
            is DestinationResult.Found -> res
            is DestinationResult.Error -> return res.result
        }
        if (noteRepository.isKeychainPlace(dest.place)) {
            return McpToolCallResult.error("Creating whiteboards inside a Keychain container is prohibited.", code = "KEYCHAIN_FORBIDDEN")
        }

        val initialDoc = parseInitialWhiteboardDoc(args)
            ?: return McpToolCallResult.error("Invalid 'document' or 'elements' whiteboard JSON payload.", code = "INVALID_PARAMS")
        val storedFile = storageSvc.saveBoard(
            noteId = null,
            draftPlace = dest.place,
            openText = null,
            boardTitle = title,
            doc = initialDoc,
        )
        val content = formatNoteeBoardFence(
            isStandalone = true,
            title = title,
            storedFileName = storedFile,
            linkedNoteUuid = null,
            doc = initialDoc,
        )
        val uuid = Uuid.random().toString()
        val noteId = noteRepository.createNote(
            place = dest.place,
            title = title,
            content = content,
            uuid = uuid,
            updatedInstant = clock.now(),
        )
        noteRepository.setNoteIcon(noteId, NoteIcon.Whiteboard.wireValue, null)
        if (args.bool("open") == true) uiActions.openNote(noteId, focusWindow = true)
        onCreated(noteId, title)
        return McpToolCallResult.json(buildJsonObject {
            put("note_id", noteId)
            put("uuid", uuid)
            put("title", title)
            put("space", dest.branch.space.name)
            put("stored_file_name", storedFile)
            put("element_count", initialDoc.elements.size)
            put("content_hash", md5Hex(content))
        })
    }

    private suspend fun toolUpdateWhiteboard(
        args: JsonObject,
        onResolved: (Long, String) -> Unit,
    ): McpToolCallResult = withAccessibleNote(args, onResolved) { resolved, tree ->
        val storageSvc = whiteboardStorage
            ?: return@withAccessibleNote McpToolCallResult.error("Whiteboard storage is unavailable.", code = "WHITEBOARD_UNAVAILABLE")
        val expectedHash = args.str("base_hash")?.trim()?.takeIf { it.isNotEmpty() }
        if (expectedHash != null && !expectedHash.equals(md5Hex(resolved.content), ignoreCase = true)) {
            return@withAccessibleNote McpToolCallResult.error(
                message = "Conflict: note changed since you last read it.",
                code = "HASH_MISMATCH",
                details = buildJsonObject {
                    put("expected_hash", expectedHash)
                    put("current_hash", md5Hex(resolved.content))
                },
            )
        }

        val boardIndex = args.int("board_index") ?: 0
        val initialBlocks = parseNoteeBlocksUnprobed(resolved.content)
            .filterIsInstance<NoteeBlock.Code>()
            .filter { noteeBoardKindOf(it.language) != null }
        val initialBlock = initialBlocks.getOrNull(boardIndex)
            ?: return@withAccessibleNote McpToolCallResult.error(
                "No whiteboard block found at board_index=$boardIndex.",
                code = "WHITEBOARD_NOT_FOUND",
            )
        val initialSpec = parseNoteeBoardFence(initialBlock)
        val targetResolved = if (initialSpec.linkedNoteUuid != null) {
            resolveAccessibleNote(initialSpec.linkedNoteUuid, null, tree)
                ?: return@withAccessibleNote McpToolCallResult.error(
                    "Linked standalone whiteboard is locked, outside allowed Spaces, or missing.",
                    code = "NOTE_NOT_FOUND",
                )
        } else resolved

        val targetBlocks = parseNoteeBlocksUnprobed(targetResolved.content)
            .filterIsInstance<NoteeBlock.Code>()
            .filter { noteeBoardKindOf(it.language) != null }
        val targetBlock = if (initialSpec.linkedNoteUuid != null) targetBlocks.firstOrNull() else targetBlocks.getOrNull(boardIndex)
        if (targetBlock == null) {
            return@withAccessibleNote McpToolCallResult.error("Target whiteboard block not found.", code = "WHITEBOARD_NOT_FOUND")
        }
        val targetSpec = parseNoteeBoardFence(targetBlock)
        val targetStoredFileName = targetSpec.storedFileName
        val baseDoc = if (targetStoredFileName != null) {
            storageSvc.loadBoard(targetResolved.note.id, targetStoredFileName) ?: WhiteboardDocument()
        } else {
            WhiteboardDocument()
        }

        val updatedDoc = applyWhiteboardMcpPatch(baseDoc, args)
            ?: return@withAccessibleNote McpToolCallResult.error("Invalid whiteboard update payload.", code = "INVALID_PARAMS")

        val place = targetResolved.note.folderId?.let { NotePlace.Folder(it) }
            ?: targetResolved.note.containerId?.let { NotePlace.Container(it) }
        val newStored = storageSvc.saveBoard(
            noteId = targetResolved.note.id,
            draftPlace = place,
            openText = targetResolved.content,
            boardTitle = targetSpec.title.ifBlank { targetResolved.displayTitle },
            doc = updatedDoc,
        )

        var preEdit: String? = null
        var postEdit: String? = null
        val applied = noteRepository.transformNoteContent(targetResolved.note.id) { current ->
            val blocksNow = parseNoteeBlocksUnprobed(current)
                .filterIsInstance<NoteeBlock.Code>()
                .filter { noteeBoardKindOf(it.language) != null }
            val blkNow = (if (initialSpec.linkedNoteUuid != null) blocksNow.firstOrNull() else blocksNow.getOrNull(boardIndex))
                ?: return@transformNoteContent null
            val spNow = parseNoteeBoardFence(blkNow)
            val slice = current.substring(blkNow.start, blkNow.end)
            val edits = noteeBoardRewriteBlock(
                fenceBlock = slice,
                isStandalone = spNow.isStandalone,
                title = spNow.title,
                storedFileName = newStored,
                linkedNoteUuid = null,
                heightDp = if (spNow.isStandalone) null else spNow.heightDp,
                widthFraction = if (spNow.isStandalone) null else spNow.widthFraction,
                align = if (spNow.isStandalone) null else spNow.align,
                doc = updatedDoc,
            )
            preEdit = current
            val next = current.substring(0, blkNow.start) + slice.withNoteeEdits(edits) + current.substring(blkNow.end)
            postEdit = next
            next
        }
        if (!applied) {
            return@withAccessibleNote McpToolCallResult.error("Failed to apply whiteboard update.", code = "EDIT_FAILED")
        }
        if (preEdit != null && preEdit != postEdit && !targetResolved.isEncrypted) {
            versionHistoryStore.recordSnapshot(
                noteUuid = targetResolved.note.uuid,
                title = targetResolved.note.title,
                content = preEdit!!,
                noteUpdatedMillis = targetResolved.note.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = clock.now().toEpochMilliseconds(),
                reason = NoteSnapshotReason.MCP_EDIT,
            )
        }
        val finalContent = postEdit ?: targetResolved.content
        McpToolCallResult.json(buildJsonObject {
            put("ok", true)
            put("note_id", targetResolved.note.id)
            put("uuid", targetResolved.note.uuid)
            put("title", targetResolved.displayTitle)
            put("stored_file_name", newStored)
            put("element_count", updatedDoc.elements.size)
            put("content_hash", md5Hex(finalContent))
        })
    }

    private fun parseInitialWhiteboardDoc(args: JsonObject): WhiteboardDocument? {
        val docEl = args["document"]
        if (docEl != null && docEl !is JsonNull) {
            return WhiteboardJsonCodec.decodeFromJsonElement(docEl)
        }
        val elemsEl = args["elements"]
        if (elemsEl != null && elemsEl !is JsonNull) {
            val arr = elemsEl as? JsonArray ?: return null
            val elements = mutableListOf<BoardElement>()
            for (item in arr) {
                elements += WhiteboardJsonCodec.decodeElementFromJsonElement(item) ?: return null
            }
            return WhiteboardDocument(elements = elements)
        }
        return WhiteboardDocument()
    }

    private fun applyWhiteboardMcpPatch(base: WhiteboardDocument, args: JsonObject): WhiteboardDocument? {
        val docEl = args["document"]
        var doc = if (docEl != null && docEl !is JsonNull) {
            WhiteboardJsonCodec.decodeFromJsonElement(docEl) ?: return null
        } else {
            base
        }
        args.str("backdrop")?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            val bd = BoardBackdrop.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: return null
            doc = doc.copy(backdrop = bd)
        }
        val removeIdsEl = args["remove_element_ids"] as? JsonArray
        if (removeIdsEl != null && removeIdsEl.isNotEmpty()) {
            val removeSet = removeIdsEl.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
            doc = WhiteboardOperations.deleteElements(doc, removeSet)
        }
        val updateEls = args["update_elements"] as? JsonArray
        if (updateEls != null) {
            for (item in updateEls) {
                val parsed = WhiteboardJsonCodec.decodeElementFromJsonElement(item) ?: return null
                doc = WhiteboardOperations.updateElement(doc, parsed)
            }
        }
        val addEls = args["add_elements"] as? JsonArray
        if (addEls != null) {
            for (item in addEls) {
                val parsed = WhiteboardJsonCodec.decodeElementFromJsonElement(item) ?: return null
                doc = WhiteboardOperations.addElement(doc, parsed)
            }
        }
        return doc
    }
}
