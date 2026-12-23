package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.deterministicUuid
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.ContainerSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.DriveConflictEntity
import com.melanoxy.noteelus.core.database.entities.drive.FolderSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.entities.space.syncUuid
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.containerId
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.core.drive.DRIVE_AGENT_CONTENT_MD5
import com.melanoxy.noteelus.core.drive.DRIVE_AGENT_DOC_VERSION
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_GUIDE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INBOX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_AGENT_INDEX
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_TRACKED_KINDS
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.NOTE_CONTENT_MD5
import com.melanoxy.noteelus.core.drive.NOTE_ICON
import com.melanoxy.noteelus.core.drive.NOTE_ICON_COLOR
import com.melanoxy.noteelus.core.drive.NOTE_MEDIA_STORAGE
import com.melanoxy.noteelus.core.drive.NOTE_SYNC_ID
import com.melanoxy.noteelus.core.drive.changedSinceTheListing
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.notee.isNoteeUuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Instant

// Maintains the three AI entry-point files at the root of each synced Google Drive `Noteelus/` folder:
// 1. `AGENTS.md` — versioned instructions (preserving user-customizable section at the bottom).
// 2. `INBOX.md` — Noteelus-owned intake file for creating notes (and optional uuid: updates).
// 3. `INDEX.md` — deterministic map of Spaces, Containers, Folders, and plain Notes with UUIDs & Drive IDs.
//
// Idle overhead is zero extra Drive calls: all three files arrive in DriveSyncEngine's single
// `listItems()` query and are checked purely via `appProperties` and `md5Checksum`.
internal class DriveAgentPass(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val rawDao: DriveDao,
    private val accountKey: String,
    private val session: NoteEditorSession,
    private val clock: Clock,
    private val versionHistory: NoteVersionHistoryStore? = null,
    private val cacheMutex: Mutex = Mutex(),
) {
    private suspend fun cacheRemote(file: DriveFile): DriveFile {
        if (file.appProperties[DRIVE_KIND] in DRIVE_TRACKED_KINDS) {
            cacheMutex.withLock {
                dao.upsertRemoteFiles(listOf(file.toRemoteEntity(accountKey)))
            }
        }
        return file
    }

    suspend fun sync(
        rootId: String,
        files: List<DriveFile>,
        spaceContext: DriveSpaceContext,
        sealedContainers: Set<String>,
        sealedFolders: Set<String>,
        sealedNotes: Set<String>,
        locallyModifiedNoteUuids: Set<String> = emptySet(),
        skipIndexWrite: Boolean,
    ) {
        ensureAgentGuide(rootId, files)
        syncAgentInbox(rootId, files, spaceContext, sealedContainers, sealedNotes, locallyModifiedNoteUuids)
        if (!skipIndexWrite) {
            syncAgentIndex(rootId, files, spaceContext, sealedContainers, sealedFolders, sealedNotes)
        }
    }

    private fun pickOldestRootFile(files: List<DriveFile>, rootId: String, kind: String): DriveFile? =
        files.filter { it.appProperties[DRIVE_KIND] == kind && rootId in it.parents && !it.trashed }
            .minWithOrNull(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })

    // ---- AGENTS.md ----

    private suspend fun ensureAgentGuide(rootId: String, files: List<DriveFile>) {
        val existing = pickOldestRootFile(files, rootId, DRIVE_KIND_AGENT_GUIDE)
        if (existing == null) {
            val content = buildAgentGuideMarkdown()
            cacheRemote(
                drive.createFile(
                    name = DRIVE_AGENT_GUIDE_NAME,
                    parentId = rootId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_AGENT_GUIDE,
                        DRIVE_AGENT_DOC_VERSION to DRIVE_AGENT_DOC_VERSION_CURRENT,
                    ),
                    content = content,
                )
            )
            return
        }
        val needsVersionUpgrade = existing.appProperties[DRIVE_AGENT_DOC_VERSION] != DRIVE_AGENT_DOC_VERSION_CURRENT
        val needsRename = existing.name != DRIVE_AGENT_GUIDE_NAME
        if (!needsVersionUpgrade && !needsRename) return

        val oldText = drive.download(existing.id)
        val preservedUserSection = extractAgentUserInstructions(oldText)
        val updatedContent = buildAgentGuideMarkdown(preservedUserSection)
        cacheRemote(
            drive.update(
                fileId = existing.id,
                name = DRIVE_AGENT_GUIDE_NAME.takeIf { needsRename },
                content = updatedContent,
                appProperties = mapOf(DRIVE_AGENT_DOC_VERSION to DRIVE_AGENT_DOC_VERSION_CURRENT),
            )
        )
    }

    // ---- INBOX.md ----

    private suspend fun syncAgentInbox(
        rootId: String,
        files: List<DriveFile>,
        spaceContext: DriveSpaceContext,
        sealedContainers: Set<String>,
        sealedNotes: Set<String>,
        locallyModifiedNoteUuids: Set<String>,
    ) {
        val existing = pickOldestRootFile(files, rootId, DRIVE_KIND_AGENT_INBOX)
        if (existing == null) {
            val template = buildInboxTemplate(emptyList())
            cacheRemote(
                drive.createFile(
                    name = DRIVE_AGENT_INBOX_NAME,
                    parentId = rootId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_AGENT_INBOX,
                        DRIVE_AGENT_CONTENT_MD5 to md5Hex(template),
                    ),
                    content = template,
                )
            )
            return
        }
        val expectedMd5 = existing.appProperties[DRIVE_AGENT_CONTENT_MD5]
        val needsRename = existing.name != DRIVE_AGENT_INBOX_NAME
        if (!needsRename && expectedMd5 != null && existing.md5Checksum.isNotEmpty() && existing.md5Checksum.equals(expectedMd5, ignoreCase = true)) {
            return
        }

        val raw = drive.download(existing.id)
        if (!needsRename && expectedMd5 != null && md5Hex(raw).equals(expectedMd5, ignoreCase = true)) {
            return
        }

        val priorReceipts = extractInboxReceiptLines(raw)
        val requests = parseInboxContent(raw)
        val newReceipts = mutableListOf<InboxImportReceipt>()

        if (requests.isNotEmpty()) {
            val encryptedIds = dao.allContainers()
                .filter { it.isEncrypted || it.uuid in sealedContainers }
                .mapTo(HashSet()) { it.id }
            val encryptedFolderIds = dao.allFolders()
                .filter { it.containerId in encryptedIds }
                .mapTo(HashSet()) { it.id }

            val filesById = files.associateBy { it.id }
            for ((index, req) in requests.withIndex()) {
                val receipt = if (req.uuid != null) {
                    applyInboxUpdate(req, sealedNotes, encryptedIds, encryptedFolderIds, locallyModifiedNoteUuids, filesById)
                } else {
                    applyInboxCreate(rootId, existing, index, req, spaceContext, sealedContainers)
                }
                newReceipts += receipt
            }
        }

        // Only reset INBOX.md if no AI wrote a newer revision while we were processing this one.
        if (drive.changedSinceTheListing(existing)) return

        val mergedReceipts = (newReceipts.map { it.toLine() } + priorReceipts).take(INBOX_MAX_RECEIPTS)
        val resetContent = buildInboxTemplate(mergedReceipts)
        cacheRemote(
            drive.update(
                fileId = existing.id,
                name = DRIVE_AGENT_INBOX_NAME.takeIf { needsRename },
                content = resetContent,
                appProperties = mapOf(DRIVE_AGENT_CONTENT_MD5 to md5Hex(resetContent)),
            )
        )
    }

    private suspend fun applyInboxUpdate(
        req: InboxNoteRequest,
        sealedNotes: Set<String>,
        encryptedContainerIds: Set<Long>,
        encryptedFolderIds: Set<Long>,
        locallyModifiedNoteUuids: Set<String>,
        filesById: Map<String, DriveFile> = emptyMap(),
    ): InboxImportReceipt {
        val ts = clock.now().toString()
        val requestedUuid = req.uuid!!
        val fallbackTitle = req.title ?: "(untitled)"
        if (!isNoteeUuid(requestedUuid)) {
            return InboxImportReceipt(ts, "ERROR", fallbackTitle, "-", requestedUuid, null, "Invalid UUID format")
        }
        val local = dao.allNotes().firstOrNull { it.uuid.equals(requestedUuid, ignoreCase = true) }
        if (local == null || local.uuid in sealedNotes || local.containerId in encryptedContainerIds || local.folderId in encryptedFolderIds) {
            return InboxImportReceipt(ts, "ERROR", fallbackTitle, "-", requestedUuid, null, "Note not found in this Drive account or inside an encrypted container")
        }

        val targetTitle = req.title?.trim()?.takeIf { it.isNotEmpty() } ?: local.title
        val targetContent = req.content
        val nowInstant = clock.now()
        val nowMs = nowInstant.toEpochMilliseconds()
        val syncRow = dao.noteSyncRow(local.uuid)
        val remoteFile = syncRow?.fileId?.let { filesById[it] }
        val existingConflict = dao.conflict(local.uuid)
        val localState = NoteState(local.title, local.content, local.folderUuid, local.deletedAt != null)
        val hasLocalChanges = local.uuid in locallyModifiedNoteUuids ||
            (syncRow != null && localState != NoteState(syncRow.title, syncRow.content, syncRow.folderUuid, syncRow.deleted))
        val targetPlace = local.place
        val location = describePlace(targetPlace)

        val currentContentMd5 = md5Hex(local.content)
        val staleBaseHash = req.baseHash != null && !req.baseHash.equals(currentContentMd5, ignoreCase = true)
        val parsedBaseModified = req.baseModified?.let(::parseBaseModifiedMillis)
        val staleBaseModified = parsedBaseModified != null && local.updatedInstant > parsedBaseModified + 1_000L
        val hasStaleBase = staleBaseHash || staleBaseModified

        suspend fun recordExternalConflict(detail: String): InboxImportReceipt {
            versionHistory?.markExternalConflict(accountKey, local.uuid, driveNotPushed = true)
            dao.upsertConflict(
                DriveConflictEntity(
                    noteUuid = local.uuid,
                    localTitle = local.title,
                    localText = local.content,
                    localDeleted = local.deletedAt != null,
                    localMillis = local.updatedInstant,
                    driveFileId = syncRow?.fileId,
                    driveRevision = syncRow?.revision.orEmpty(),
                    driveTitle = targetTitle,
                    driveText = targetContent,
                    driveFolderUuid = local.folderUuid,
                    driveDeleted = false,
                    driveMillis = nowMs,
                )
            )
            return InboxImportReceipt(ts, "CONFLICT", targetTitle, location, local.uuid, syncRow?.fileId, detail)
        }

        if (existingConflict != null) {
            return InboxImportReceipt(
                ts,
                "CONFLICT",
                targetTitle,
                location,
                local.uuid,
                existingConflict.driveFileId ?: syncRow?.fileId,
                "Existing unresolved conflict; resolve in Noteelus before applying agent updates",
            )
        }

        if (hasLocalChanges) {
            return recordExternalConflict("Concurrent local edits detected; resolve in Noteelus")
        }

        // Idempotent under network cuts: if already matching the requested title/content and live, skip redundant push.
        if (local.deletedAt == null && local.title == targetTitle && local.content == targetContent) {
            return InboxImportReceipt(ts, "SKIPPED", targetTitle, location, local.uuid, syncRow?.fileId, "Already up to date")
        }

        if (hasStaleBase) {
            // Stale optimistic-concurrency base_hash/base_modified: do NOT push stale AI text to Drive;
            // route straight to the conflict resolver while keeping Drive and local intact.
            return recordExternalConflict("Note changed since base_hash/base_modified; resolve in Noteelus")
        }

        // No local divergence: apply locally (respecting an open editor) and push cleanly to Drive.
        val writtenLocally = session.holdForDrive {
            var readContent = local.content
            if (session.openNoteId == local.id && targetContent != local.content) {
                if (!session.replaceOpenText(local.id, local.content, targetContent)) return@holdForDrive false
                readContent = targetContent
            }
            dao.updateNoteWithStorageIfUnchanged(
                local.id, targetTitle, targetContent, targetPlace.folderId, targetPlace.containerId, null, nowMs,
                local.mediaStorage,
                local.title, readContent, local.folderId, local.containerId, local.deletedAt, local.mediaStorage,
                local.icon, local.iconColor, local.icon, local.iconColor,
            ) == 1
        }
        if (!writtenLocally) {
            return recordExternalConflict("Concurrent local edits detected; resolve in Noteelus")
        }
        if (targetTitle != local.title || targetContent != local.content) {
            versionHistory?.recordSnapshot(
                noteUuid = local.uuid,
                title = local.title,
                content = local.content,
                noteUpdatedMillis = local.updatedInstant,
                savedAtMillis = nowMs,
                reason = NoteSnapshotReason.INBOX_UPDATE,
            )
        }
        dao.restoreFoldersOfLiveNotes(nowMs)

        val pushedFile = if (syncRow != null && syncRow.fileId.isNotEmpty()) {
            cacheRemote(
                drive.update(
                    fileId = syncRow.fileId,
                    name = noteFileName(targetTitle).takeIf { targetTitle != syncRow.title },
                    trashed = false.takeIf { syncRow.deleted },
                    content = targetContent,
                    appProperties = mapOf(
                        NOTE_EDITED_AT to nowMs.toString(),
                        NOTE_CONTENT_MD5 to md5Hex(targetContent),
                        NOTE_SYNC_ID to nextNoteSyncId(remoteFile),
                    ),
                )
            )
        } else {
            val parentDriveId = resolveParentDriveId(local.folderUuid)
            if (parentDriveId != null) {
                cacheRemote(
                    drive.createFile(
                        name = noteFileName(targetTitle),
                        parentId = parentDriveId,
                        appProperties = buildMap {
                            put(DRIVE_KIND, DRIVE_KIND_NOTE)
                            put(DRIVE_UUID, local.uuid)
                            put(NOTE_EDITED_AT, nowMs.toString())
                            put(NOTE_CONTENT_MD5, md5Hex(targetContent))
                            put(NOTE_SYNC_ID, "1")
                            if (local.mediaStorage != MEDIA_STORAGE_LOCAL) put(NOTE_MEDIA_STORAGE, local.mediaStorage)
                            local.icon?.let { put(NOTE_ICON, it) }
                            local.iconColor?.let { put(NOTE_ICON_COLOR, it) }
                        },
                        content = targetContent,
                    )
                )
            } else null
        }

        if (pushedFile != null) {
            dao.upsertNoteSyncRow(
                NoteSyncEntity(
                    uuid = local.uuid,
                    fileId = pushedFile.id,
                    revision = pushedFile.revision,
                    title = targetTitle,
                    content = targetContent,
                    folderUuid = local.folderUuid,
                    deleted = false,
                    version = pushedFile.version,
                    mediaStorage = local.mediaStorage,
                    icon = local.icon,
                    iconColor = local.iconColor,
                )
            )
        }
        return InboxImportReceipt(ts, "UPDATED", targetTitle, location, local.uuid, pushedFile?.id ?: syncRow?.fileId)
    }

    private suspend fun applyInboxCreate(
        rootId: String,
        inboxFile: DriveFile,
        entryIndex: Int,
        req: InboxNoteRequest,
        spaceContext: DriveSpaceContext,
        sealedContainers: Set<String>,
    ): InboxImportReceipt {
        val ts = clock.now().toString()
        val nowInstant = clock.now()
        val nowMs = nowInstant.toEpochMilliseconds()
        val contentSeed = md5Hex(
            "${req.title.orEmpty()}\u0000${req.space.orEmpty()}\u0000${req.container.orEmpty()}\u0000${req.folder.orEmpty()}\u0000${req.content}"
        )
        val seed = "noteelus-inbox:${inboxFile.id}:$contentSeed:$entryIndex"
        val noteUuid = deterministicUuid(seed)

        val already = rawDao.note(noteUuid)
        if (already != null) {
            val existingRow = dao.noteSyncRow(noteUuid)
            return InboxImportReceipt(
                timestamp = ts,
                status = "SKIPPED",
                title = already.title,
                location = describePlace(already.place),
                uuid = noteUuid,
                driveFileId = existingRow?.fileId,
                detail = "Already imported from this inbox revision",
            )
        }

        val warnings = mutableListOf<String>()

        // 1. Resolve target Space (never auto-creates a Space).
        val targetSpace: SpaceEntity?
        val spaceParentDriveId: String
        if (spaceContext.active) {
            val liveSpaces = rawDao.allSpacesForAccount(accountKey).filter { it.deletedAt == null }
            val defaultSpace = liveSpaces.firstOrNull { it.uuid == DEFAULT_SPACE_UUID }
                ?: liveSpaces.firstOrNull()
            val matchedSpace = req.space?.let { wanted ->
                liveSpaces.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            }
            if (req.space != null && matchedSpace == null) {
                warnings += "Space '${req.space}' not found; routed to default Space"
            }
            targetSpace = matchedSpace ?: defaultSpace
            spaceParentDriveId = targetSpace?.syncUuid?.let { spaceContext.spaceFolderIds[it] } ?: rootId
        } else {
            targetSpace = null
            spaceParentDriveId = rootId
        }

        // 2. Resolve or auto-create target Container (refuse encrypted containers).
        val containerSyncByUuid = dao.containerSyncRows().associateBy { it.uuid }
        var targetContainer: ContainerEntity? = null
        var targetContainerDriveId: String? = null
        var effectiveFolderName: String? = req.folder

        if (req.container != null) {
            val candidates = dao.allContainers().filter {
                it.deletedAt == null && (!spaceContext.active || it.spaceId == targetSpace?.id)
            }
            val matched = candidates.firstOrNull { it.name.equals(req.container, ignoreCase = true) }
            if (matched != null && (matched.isEncrypted || matched.uuid in sealedContainers)) {
                warnings += "Encrypted container '${matched.name}' cannot receive AI notes; routed to $DRIVE_AGENT_DEFAULT_FOLDER"
                targetContainer = null
                effectiveFolderName = DRIVE_AGENT_DEFAULT_FOLDER
            } else if (matched != null) {
                targetContainer = matched
                targetContainerDriveId = containerSyncByUuid[matched.uuid]?.fileId
                    ?: createRemoteContainer(matched, spaceParentDriveId, targetSpace?.syncUuid)
            } else {
                val color = parseContainerColorIgnoreCase(req.containerColor)
                val baseContainerSeed = "noteelus-inbox-container:${inboxFile.id}:${targetSpace?.syncUuid.orEmpty()}:${req.container.lowercase()}"
                val candidateContainerUuid = deterministicUuid(baseContainerSeed)
                val containerUuid = if (rawDao.container(candidateContainerUuid) == null) {
                    candidateContainerUuid
                } else {
                    deterministicUuid("$baseContainerSeed:$nowMs")
                }
                val insertedId = dao.insertContainer(
                    ContainerEntity(
                        name = req.container,
                        color = color,
                        uuid = containerUuid,
                        updatedInstant = nowInstant,
                        creationInstant = nowInstant,
                        position = dao.nextContainerPosition(targetSpace?.id),
                        spaceId = targetSpace?.id,
                    )
                )
                val createdContainer = dao.allContainers().firstOrNull { it.id == insertedId }
                    ?: ContainerEntity(
                        id = insertedId,
                        name = req.container,
                        color = color,
                        uuid = containerUuid,
                        updatedInstant = nowInstant,
                        creationInstant = nowInstant,
                        position = 0,
                        spaceId = targetSpace?.id,
                    )
                targetContainer = createdContainer
                targetContainerDriveId = createRemoteContainer(createdContainer, spaceParentDriveId, targetSpace?.syncUuid)
            }
        } else if (effectiveFolderName == null) {
            effectiveFolderName = DRIVE_AGENT_DEFAULT_FOLDER
        }

        // 3. Resolve or auto-create target Folder (or land directly inside targetContainer).
        val folderSyncByUuid = dao.folderSyncRows().associateBy { it.uuid }
        val place: NotePlace
        val parentDriveId: String
        val folderUuidForSync: String
        val locationParts = mutableListOf<String>()
        if (targetSpace != null) locationParts += targetSpace.name
        if (targetContainer != null) locationParts += targetContainer.name

        if (effectiveFolderName != null) {
            val candidates = dao.allFolders().filter { folder ->
                folder.deletedAt == null &&
                    folder.containerId == targetContainer?.id &&
                    (targetContainer != null || !spaceContext.active || folder.spaceId == targetSpace?.id)
            }
            val matched = candidates.firstOrNull { it.name.equals(effectiveFolderName, ignoreCase = true) }
            val folderParentDriveId = targetContainerDriveId ?: spaceParentDriveId
            val targetFolder: FolderEntity
            val targetFolderDriveId: String
            if (matched != null) {
                targetFolder = matched
                targetFolderDriveId = folderSyncByUuid[matched.uuid]?.fileId
                    ?: createRemoteFolder(matched, folderParentDriveId, targetContainer?.uuid, if (targetContainer == null) targetSpace?.syncUuid else null)
            } else {
                val parentSeed = targetContainer?.uuid ?: targetSpace?.syncUuid.orEmpty()
                val baseFolderSeed = "noteelus-inbox-folder:${inboxFile.id}:$parentSeed:${effectiveFolderName.lowercase()}"
                val candidateFolderUuid = deterministicUuid(baseFolderSeed)
                val folderUuid = if (rawDao.folder(candidateFolderUuid) == null) {
                    candidateFolderUuid
                } else {
                    deterministicUuid("$baseFolderSeed:$nowMs")
                }
                val insertedId = dao.insertFolder(
                    FolderEntity(
                        name = effectiveFolderName,
                        uuid = folderUuid,
                        updatedInstant = nowInstant,
                        creationInstant = nowInstant,
                        position = dao.nextFolderPosition(targetContainer?.id, if (targetContainer == null) targetSpace?.id else null),
                        containerId = targetContainer?.id,
                        spaceId = if (targetContainer == null) targetSpace?.id else null,
                    )
                )
                val createdFolder = dao.allFolders().firstOrNull { it.id == insertedId }
                    ?: FolderEntity(
                        id = insertedId,
                        name = effectiveFolderName,
                        uuid = folderUuid,
                        updatedInstant = nowInstant,
                        creationInstant = nowInstant,
                        position = 0,
                        containerId = targetContainer?.id,
                        spaceId = if (targetContainer == null) targetSpace?.id else null,
                    )
                targetFolder = createdFolder
                targetFolderDriveId = createRemoteFolder(
                    createdFolder,
                    folderParentDriveId,
                    targetContainer?.uuid,
                    if (targetContainer == null) targetSpace?.syncUuid else null,
                )
            }
            locationParts += targetFolder.name
            place = NotePlace.Folder(targetFolder.id)
            parentDriveId = targetFolderDriveId
            folderUuidForSync = targetFolder.uuid
        } else {
            val container = checkNotNull(targetContainer)
            place = NotePlace.Container(container.id)
            parentDriveId = checkNotNull(targetContainerDriveId)
            folderUuidForSync = container.uuid
        }

        // 4. Deduplicate title within the target folder/container (never overwrite).
        val baseTitle = req.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: inferTitleFromMarkdown(req.content)
            ?: "Untitled note"
        val existingTitles = dao.allNotes()
            .filter { it.deletedAt == null && it.place == place }
            .mapTo(HashSet()) { it.title.lowercase() }
        val finalTitle = uniqueTitle(baseTitle, existingTitles)

        // 5. Insert locally & upload immediately to Drive so UUID + drive_id exist in the receipt and INDEX.md.
        dao.insertNote(
            NoteEntity(
                folderId = place.folderId,
                containerId = place.containerId,
                title = finalTitle,
                content = req.content,
                uuid = noteUuid,
                creationInstant = nowInstant,
                updatedInstant = nowInstant,
                position = dao.nextNotePosition(place),
            )
        )
        val createdFile = cacheRemote(
            drive.createFile(
                name = noteFileName(finalTitle),
                parentId = parentDriveId,
                appProperties = mapOf(
                    DRIVE_KIND to DRIVE_KIND_NOTE,
                    DRIVE_UUID to noteUuid,
                    NOTE_EDITED_AT to nowMs.toString(),
                    NOTE_CONTENT_MD5 to md5Hex(req.content),
                    NOTE_SYNC_ID to "1",
                ),
                content = req.content,
            )
        )
        dao.upsertNoteSyncRow(
            NoteSyncEntity(
                uuid = noteUuid,
                fileId = createdFile.id,
                revision = createdFile.revision,
                title = finalTitle,
                content = req.content,
                folderUuid = folderUuidForSync,
                deleted = false,
                version = createdFile.version,
            )
        )

        return InboxImportReceipt(
            timestamp = ts,
            status = "CREATED",
            title = finalTitle,
            location = locationParts.joinToString(" / "),
            uuid = noteUuid,
            driveFileId = createdFile.id,
            detail = warnings.joinToString("; ").takeIf { it.isNotEmpty() },
        )
    }

    private suspend fun createRemoteContainer(container: ContainerEntity, parentDriveId: String, spaceUuid: String?): String {
        val file = cacheRemote(
            drive.createFolder(
                name = container.name,
                parentId = parentDriveId,
                appProperties = mapOf(
                    DRIVE_KIND to DRIVE_KIND_CONTAINER,
                    DRIVE_UUID to container.uuid,
                    CONTAINER_COLOR to container.color.name,
                ),
            )
        )
        dao.upsertContainerSyncRow(
            ContainerSyncEntity(
                uuid = container.uuid,
                fileId = file.id,
                name = container.name,
                color = container.color.name,
                deleted = false,
                spaceUuid = spaceUuid,
            )
        )
        return file.id
    }

    private suspend fun createRemoteFolder(
        folder: FolderEntity,
        parentDriveId: String,
        containerUuid: String?,
        spaceUuid: String?,
    ): String {
        val file = cacheRemote(
            drive.createFolder(
                name = folder.name,
                parentId = parentDriveId,
                appProperties = mapOf(
                    DRIVE_KIND to DRIVE_KIND_FOLDER,
                    DRIVE_UUID to folder.uuid,
                ),
            )
        )
        dao.upsertFolderSyncRow(
            FolderSyncEntity(
                uuid = folder.uuid,
                fileId = file.id,
                name = folder.name,
                deleted = false,
                containerUuid = containerUuid,
                spaceUuid = spaceUuid,
            )
        )
        return file.id
    }

    private suspend fun resolveParentDriveId(folderOrContainerUuid: String): String? {
        dao.folderSyncRows().firstOrNull { it.uuid == folderOrContainerUuid }?.let { return it.fileId }
        dao.containerSyncRows().firstOrNull { it.uuid == folderOrContainerUuid }?.let { return it.fileId }
        return null
    }

    private suspend fun describePlace(place: NotePlace): String {
        val spacesById = rawDao.allSpacesForAccount(accountKey).associateBy { it.id }
        val containersById = dao.allContainers().associateBy { it.id }
        return when (place) {
            is NotePlace.Folder -> {
                val folder = dao.allFolders().firstOrNull { it.id == place.folderId } ?: return DRIVE_AGENT_DEFAULT_FOLDER
                val container = folder.containerId?.let { containersById[it] }
                val space = (container?.spaceId ?: folder.spaceId)?.let { spacesById[it] }
                listOfNotNull(space?.name, container?.name, folder.name).joinToString(" / ")
            }
            is NotePlace.Container -> {
                val container = containersById[place.containerId] ?: return "-"
                val space = container.spaceId?.let { spacesById[it] }
                listOfNotNull(space?.name, container.name).joinToString(" / ")
            }
        }
    }

    // ---- INDEX.md ----

    private suspend fun syncAgentIndex(
        rootId: String,
        files: List<DriveFile>,
        spaceContext: DriveSpaceContext,
        sealedContainers: Set<String>,
        sealedFolders: Set<String>,
        sealedNotes: Set<String>,
    ) {
        val containerFileIds = dao.containerSyncRows().associate { it.uuid to it.fileId }
        val folderFileIds = dao.folderSyncRows().associate { it.uuid to it.fileId }
        val noteFileIds = dao.noteSyncRows().filter { it.fileId.isNotEmpty() }.associate { it.uuid to it.fileId }
        val spaces = if (spaceContext.active) rawDao.allSpacesForAccount(accountKey) else emptyList()

        val indexContent = buildAgentIndexMarkdown(
            spaceContext = spaceContext,
            spaces = spaces,
            containers = dao.allContainers(),
            sealedContainerUuids = sealedContainers,
            sealedFolderUuids = sealedFolders,
            sealedNoteUuids = sealedNotes,
            folders = dao.allFolders(),
            notes = dao.allNotes(),
            containerFileIds = containerFileIds,
            folderFileIds = folderFileIds,
            noteFileIds = noteFileIds,
        )
        val indexMd5 = md5Hex(indexContent)
        val existing = pickOldestRootFile(files, rootId, DRIVE_KIND_AGENT_INDEX)
        if (existing == null) {
            cacheRemote(
                drive.createFile(
                    name = DRIVE_AGENT_INDEX_NAME,
                    parentId = rootId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_AGENT_INDEX,
                        DRIVE_AGENT_CONTENT_MD5 to indexMd5,
                    ),
                    content = indexContent,
                )
            )
            return
        }
        val needsRename = existing.name != DRIVE_AGENT_INDEX_NAME
        if (!needsRename && existing.appProperties[DRIVE_AGENT_CONTENT_MD5].equals(indexMd5, ignoreCase = true)) {
            return
        }
        cacheRemote(
            drive.update(
                fileId = existing.id,
                name = DRIVE_AGENT_INDEX_NAME.takeIf { needsRename },
                content = indexContent,
                appProperties = mapOf(DRIVE_AGENT_CONTENT_MD5 to indexMd5),
            )
        )
    }
}

private fun parseContainerColorIgnoreCase(raw: String?): ContainerColor =
    ContainerColor.fromWire(raw)

internal fun uniqueTitle(baseTitle: String, existingLowercase: Set<String>): String {
    if (baseTitle.lowercase() !in existingLowercase) return baseTitle
    var n = 2
    while (true) {
        val candidate = "$baseTitle ($n)"
        if (candidate.lowercase() !in existingLowercase) return candidate
        n++
    }
}
