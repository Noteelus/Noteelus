package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.dao.DriveDao
import com.melanoxy.noteelus.data.local.dao.ExplorerOrderDao
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.dao.SealedDao
import com.melanoxy.noteelus.data.local.dao.SharedDriveDao
import com.melanoxy.noteelus.data.local.dao.SpaceDao
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_READER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_WRITER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedRemoteItemEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.WrongSizeException
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

private const val SHARED_NOTES_HOLDER_FOLDER_UUID = "00000000-0000-4000-8000-000000000003"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"
private const val SHARED_SYNC_ERROR_OFFLINE = "offline"
private const val SHARED_SYNC_ERROR_AUTH = "auth"
private const val SHARED_SYNC_ERROR_NOT_FOUND = "not_found"
private const val SHARED_SYNC_ERROR_ACCESS = "access_denied"

sealed interface SharePublicOutcome {
    data class Shared(val url: String, val role: String, val attachmentsCount: Int) : SharePublicOutcome
    data object EncryptedNotAllowed : SharePublicOutcome
    data object NotConnected : SharePublicOutcome
    data object ItemNotFound : SharePublicOutcome
    data object NeedsReconnectScope : SharePublicOutcome
    data object Offline : SharePublicOutcome
    data object Failed : SharePublicOutcome
}

sealed interface ConnectSharedOutcome {
    data class Connected(val link: SharedLinkEntity, val openNoteId: Long?) : ConnectSharedOutcome
    data object InvalidLink : ConnectSharedOutcome
    data object NotSignedIn : ConnectSharedOutcome
    data object NeedsReconnectScope : ConnectSharedOutcome
    data object AccessDenied : ConnectSharedOutcome
    data object NotFound : ConnectSharedOutcome
    data object Offline : ConnectSharedOutcome
    data object Failed : ConnectSharedOutcome
}

sealed class SharedWithMeTreeItem {
    abstract val link: SharedLinkEntity

    data class SingleNote(
        override val link: SharedLinkEntity,
        val note: NoteEntity?,
    ) : SharedWithMeTreeItem()

    data class SharedFolder(
        override val link: SharedLinkEntity,
        val folder: FolderEntity?,
        val notes: List<NoteEntity>,
    ) : SharedWithMeTreeItem()

    data class SharedContainer(
        override val link: SharedLinkEntity,
        val container: ContainerEntity?,
        val folders: List<Pair<FolderEntity, List<NoteEntity>>>,
        val directNotes: List<NoteEntity>,
    ) : SharedWithMeTreeItem()
}

// Manages outgoing public Drive shares (Notes, Folders, non-encrypted Containers + attachments)
// and incoming « Partagés avec moi » bidirectional collaborative sync.
class SharedDriveService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val noteRepository: NoteRepository,
    private val scope: CoroutineScope,
    private val context: CoroutineContext = Dispatchers.Default,
    private val clock: Clock = Clock.System,
    private val storage: FileStorageManager? = null,
    private val afterAnEdit: Duration = 5.seconds,
    private val every: Duration = 5.minutes,
    private val isHeld: () -> Boolean = { false },
    private val driveSync: () -> DriveSync? = { null },
) {
    private val sharedDao: SharedDriveDao = database.sharedDriveDao()
    private val driveDao: DriveDao = database.driveDao()
    private val sealedDao: SealedDao = database.sealedDao()
    private val spaceDao: SpaceDao = database.spaceDao()
    private val folderDao: FolderDao = database.folderDao()
    private val containerDao: com.melanoxy.noteelus.data.local.dao.ContainerDao = database.containerDao()
    private val noteDao: NoteDao = database.noteDao()
    private val explorerOrderDao: ExplorerOrderDao = database.explorerOrderDao()
    private val session: NoteEditorSession = noteRepository.noteEditorSession

    private val mutex = Mutex()
    private var started = false

    private val syncingMutable = MutableStateFlow(false)
    val syncingSharedFlow: StateFlow<Boolean> = syncingMutable.asStateFlow()

    val sharedOutFlow: StateFlow<List<SharedOutEntity>> = sharedDao.sharedOutFlow()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val sharedLinksFlow: StateFlow<List<SharedLinkEntity>> = sharedDao.sharedLinksFlow()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val readOnlyNoteIdsFlow: StateFlow<Set<Long>> = sharedDao.readOnlySharedNoteIdsFlow()
        .map { it.toSet() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val isAnyDriveConnectedFlow: StateFlow<Boolean> = combine(auth.account, auth.secondaryAccounts) { primary, secondaries ->
        primary is DriveAccount.SignedIn || secondaries.any { it.account is DriveAccount.SignedIn }
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)

    val sharedWithMeFlow: StateFlow<List<SharedWithMeTreeItem>> = combine(
        combine(
            sharedLinksFlow,
            containerDao.getAllContainersFlow(),
            folderDao.getAllFoldersFlow(),
            containerDao.liveNotesFlow(),
        ) { links, containers, folders, notes ->
            Quad(links, containers, folders, notes)
        },
        explorerOrderDao.sortModeFlow().map { it ?: SortMode.Manual }.distinctUntilChanged(),
    ) { (links, containers, folders, notes), sortMode ->
        if (links.isEmpty()) return@combine emptyList()
        val containerById = containers.associateBy { it.id }
        val folderById = folders.associateBy { it.id }
        val noteById = notes.associateBy { it.id }
        val foldersByContainer = folders.filter { it.containerId != null }.groupBy { it.containerId!! }
        val notesByFolder = notes.filter { it.folderId != null }.groupBy { it.folderId!! }
        val directNotesByContainer = notes.filter { it.folderId == null && it.containerId != null }.groupBy { it.containerId!! }
        links.map { link ->
            when (link.kind) {
                SHARED_KIND_NOTE -> SharedWithMeTreeItem.SingleNote(
                    link = link,
                    note = link.localNoteId?.let { noteById[it] },
                )
                SHARED_KIND_FOLDER -> SharedWithMeTreeItem.SharedFolder(
                    link = link,
                    folder = link.localFolderId?.let { folderById[it] },
                    notes = link.localFolderId?.let { notesByFolder[it].orEmpty().inExplorerOrder(sortMode) }.orEmpty(),
                )
                else -> {
                    val container = link.localContainerId?.let { containerById[it] }
                    val childFolders = if (container != null) {
                        foldersByContainer[container.id].orEmpty().inExplorerOrder(sortMode).map { folder ->
                            folder to notesByFolder[folder.id].orEmpty().inExplorerOrder(sortMode)
                        }
                    } else emptyList()
                    val direct = if (container != null) {
                        directNotesByContainer[container.id].orEmpty().inExplorerOrder(sortMode)
                    } else emptyList()
                    SharedWithMeTreeItem.SharedContainer(
                        link = link,
                        container = container,
                        folders = childFolders,
                        directNotes = direct,
                    )
                }
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch(context) {
            launch {
                driveDao.changes().drop(1).debounce(afterAnEdit).collect {
                    if (!isHeld() && sharedLinksFlow.value.any { it.canEdit }) {
                        syncAllSharedLinks()
                    }
                }
            }
            launch {
                combine(auth.account, auth.secondaryAccounts) { p, s ->
                    (p as? DriveAccount.SignedIn)?.email to s.map { it.email to (it.account is DriveAccount.SignedIn) }
                }.distinctUntilChanged().collect {
                    if (sharedLinksFlow.value.isNotEmpty()) syncAllSharedLinks()
                }
            }
            launch {
                while (true) {
                    delay(every)
                    if (sharedLinksFlow.value.isNotEmpty() || sharedOutFlow.value.isNotEmpty()) {
                        syncAllSharedLinks()
                    }
                }
            }
        }
    }

    // ---- OUTGOING PUBLIC SHARING ----

    suspend fun shareItemPublicly(kind: String, localId: Long, role: String): SharePublicOutcome = withContext(context) {
        val preCheck = mutex.withLock {
            val resolved = resolveOutgoingItem(kind, localId) ?: return@withContext SharePublicOutcome.ItemNotFound
            if (resolved.isEncrypted) return@withContext SharePublicOutcome.EncryptedNotAllowed
            val client = clientForAccount(resolved.accountKey) ?: return@withContext SharePublicOutcome.NotConnected
            session.flush()
            val fileId = findSyncFileId(resolved.accountKey, kind, resolved.uuid)
            Triple(resolved, client, fileId)
        }
        val (resolved, client, existingFileId) = preCheck
        if (existingFileId == null) {
            try {
                driveSync()?.syncNow()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        mutex.withLock {
            val driveFileId = existingFileId ?: findSyncFileId(resolved.accountKey, kind, resolved.uuid)
                ?: return@withLock SharePublicOutcome.Failed

            try {
                client.setPublicPermission(driveFileId, role)
                val attachmentsCount = when (kind) {
                    SHARED_KIND_NOTE -> syncPublicSingleNoteAttachments(client, resolved.accountKey, resolved.uuid, driveFileId)
                    SHARED_KIND_FOLDER, SHARED_KIND_CONTAINER -> syncPublicFolderAttachments(client, kind, localId, driveFileId)
                    else -> 0
                }
                val url = driveShareUrl(driveFileId, kind)
                sharedDao.upsertSharedOut(
                    SharedOutEntity(
                        accountKey = resolved.accountKey,
                        itemKind = kind,
                        itemUuid = resolved.uuid,
                        driveFileId = driveFileId,
                        role = role,
                        shareUrl = url,
                        sharedAtMillis = clock.now().toEpochMilliseconds(),
                    )
                )
                SharePublicOutcome.Shared(url, role, attachmentsCount)
            } catch (e: CancellationException) {
                throw e
            } catch (_: DriveException.Offline) {
                SharePublicOutcome.Offline
            } catch (_: DriveException.Unauthorized) {
                SharePublicOutcome.NeedsReconnectScope
            } catch (e: DriveException.Http) {
                if (e.status == 403 || e.status == 404) SharePublicOutcome.NeedsReconnectScope else SharePublicOutcome.Failed
            } catch (_: Exception) {
                SharePublicOutcome.Failed
            }
        }
    }

    suspend fun stopPublicSharing(kind: String, localId: Long): Boolean = withContext(context) {
        mutex.withLock {
            val resolved = resolveOutgoingItem(kind, localId) ?: return@withLock false
            val existing = sharedDao.sharedOut(resolved.accountKey, kind, resolved.uuid) ?: return@withLock false
            val client = clientForAccount(resolved.accountKey) ?: return@withLock false
            try {
                client.removePublicPermission(existing.driveFileId)
                if (kind == SHARED_KIND_NOTE) {
                    val remote = client.getFile(existing.driveFileId)
                    if (remote != null) {
                        val saProps = parseSharedAttachmentProps(remote.appProperties)
                        val clearSa = remote.appProperties.keys
                            .filter { it.startsWith(SHARED_ATTACHMENT_PROP_PREFIX) }
                            .associateWith { null }
                        if (clearSa.isNotEmpty()) {
                            client.update(existing.driveFileId, appProperties = clearSa)
                        }
                        val otherSharedNoteAttachmentIds = collectOtherSharedNoteAttachmentIds(client, existing)
                        saProps.values.filter { it !in otherSharedNoteAttachmentIds }.forEach { attId ->
                            runCatching { client.removePublicPermission(attId) }
                        }
                    }
                }
                sharedDao.deleteSharedOut(resolved.accountKey, kind, resolved.uuid)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }

    private suspend fun collectOtherSharedNoteAttachmentIds(client: DriveClient, excluding: SharedOutEntity): Set<String> {
        val ids = mutableSetOf<String>()
        sharedDao.allSharedOut()
            .filter {
                it.itemKind == SHARED_KIND_NOTE &&
                    !(it.accountKey == excluding.accountKey && it.itemUuid == excluding.itemUuid)
            }
            .forEach { other ->
                val remote = runCatching { client.getFile(other.driveFileId) }.getOrNull() ?: return@forEach
                ids += parseSharedAttachmentProps(remote.appProperties).values
            }
        return ids
    }

    // Ensures every attachment referenced by a single publicly shared note is on Drive with anyone/reader
    // permission, and records "sa:*" properties on the note file.
    private suspend fun syncPublicSingleNoteAttachments(
        client: DriveClient,
        accountKey: String,
        noteUuid: String,
        noteDriveId: String,
    ): Int {
        val note = driveDao.note(noteUuid) ?: return 0
        val names = attachmentNamesOf(note.content)
        val remote = client.getFile(noteDriveId) ?: return 0
        val existingSa = parseSharedAttachmentProps(remote.appProperties)
        if (names.isEmpty() && existingSa.isEmpty()) return 0

        val rootId = driveDao.rootFolderId(accountKey) ?: client.findRoot()?.id
        val onDrive = if (names.isNotEmpty()) oldestCopies(client.listAttachments()) else emptyMap()
        var attFolderId: String? = null
        val mapped = linkedMapOf<String, String>()
        for (name in names.sorted()) {
            var attId = onDrive[name]?.id ?: existingSa[name]
            if (attId == null && storage != null) {
                val path = pathOf(name)
                if (storage.fileExists(path)) {
                    val size = storage.fileSize(path)
                    if (size != null) {
                        if (attFolderId == null && rootId != null) {
                            attFolderId = findOrCreatePersonalAttachmentsFolder(client, rootId)
                        }
                        if (attFolderId != null) {
                            attId = client.uploadFile(
                                name = name,
                                parentId = attFolderId,
                                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to name),
                                size = size,
                                mimeType = mimeTypeOf(name),
                            ) { offset, length ->
                                storage.readPiece(path, offset, length) ?: ByteArray(0)
                            }.id
                        }
                    }
                }
            }
            if (attId != null) {
                client.setPublicPermission(attId, SHARED_ROLE_READER)
                mapped[name] = attId
            }
        }
        val newSa = encodeSharedAttachmentProps(mapped)
        val updates = mutableMapOf<String, String?>()
        remote.appProperties.keys
            .filter { it.startsWith(SHARED_ATTACHMENT_PROP_PREFIX) && it !in newSa }
            .forEach { updates[it] = null }
        newSa.forEach { (k, v) -> if (remote.appProperties[k] != v) updates[k] = v }
        if (updates.isNotEmpty()) {
            client.update(noteDriveId, appProperties = updates)
        }
        return mapped.size
    }

    // Ensures every attachment referenced by notes inside a shared folder or container is copied into
    // a child "Attachments" subfolder inside the shared folder/container so collaborators inherit access.
    private suspend fun syncPublicFolderAttachments(
        client: DriveClient,
        kind: String,
        localId: Long,
        parentDriveId: String,
    ): Int {
        val names = collectAttachmentNamesInLocalTree(kind, localId)
        val children = client.listChildren(parentDriveId)
        val existingAttFolder = children.firstOrNull { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SHARED_ATTACHMENTS }
        if (names.isEmpty() && existingAttFolder == null) return 0

        val attFolderId = existingAttFolder?.id ?: client.createFolder(
            name = DRIVE_ATTACHMENTS_NAME,
            parentId = parentDriveId,
            appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_SHARED_ATTACHMENTS),
        ).id
        val existingFiles = client.listChildren(attFolderId)
            .filter { it.appProperties[DRIVE_STORED_NAME] != null }
            .associateBy { it.appProperties.getValue(DRIVE_STORED_NAME) }
        var count = existingFiles.size
        for (name in names.sorted()) {
            if (name in existingFiles) continue
            if (uploadLocalAttachmentToFolder(client, name, attFolderId, DRIVE_KIND_SHARED_ATTACHMENT) != null) {
                count++
            }
        }
        return count
    }

    private suspend fun collectAttachmentNamesInLocalTree(kind: String, localId: Long): Set<String> {
        val names = mutableSetOf<String>()
        when (kind) {
            SHARED_KIND_FOLDER -> {
                sharedDao.liveNotesInFolder(localId).forEach { names += attachmentNamesOf(it.content) }
            }
            SHARED_KIND_CONTAINER -> {
                sharedDao.liveNotesInContainer(localId).forEach { names += attachmentNamesOf(it.content) }
                sharedDao.liveFoldersInContainer(localId).forEach { folder ->
                    sharedDao.liveNotesInFolder(folder.id).forEach { names += attachmentNamesOf(it.content) }
                }
            }
        }
        return names
    }

    // Called during sync so the owner also pulls collaborator-added attachments from shared-out folders/notes.
    suspend fun syncSharedOutAttachments() = withContext(context) {
        if (isHeld()) return@withContext
        val outList = sharedDao.allSharedOut()
        if (outList.isEmpty()) return@withContext
        mutex.withLock {
            for (out in outList) {
                val client = clientForAccount(out.accountKey) ?: continue
                try {
                    when (out.itemKind) {
                        SHARED_KIND_NOTE -> {
                            val remote = client.getFile(out.driveFileId) ?: continue
                            downloadSaAttachments(client, parseSharedAttachmentProps(remote.appProperties))
                            val note = driveDao.note(out.itemUuid) ?: continue
                            if (attachmentNamesOf(note.content).isNotEmpty()) {
                                syncPublicSingleNoteAttachments(client, out.accountKey, out.itemUuid, out.driveFileId)
                            }
                        }
                        SHARED_KIND_FOLDER, SHARED_KIND_CONTAINER -> {
                            val children = client.listChildren(out.driveFileId)
                            val attFolder = children.firstOrNull { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SHARED_ATTACHMENTS }
                            if (attFolder != null) {
                                val remoteAtts = oldestCopies(client.listChildren(attFolder.id))
                                downloadMissingAttachments(client, remoteAtts)
                            }
                            val localId = findLocalIdByUuid(out.itemKind, out.itemUuid)
                            if (localId != null) {
                                syncPublicFolderAttachments(client, out.itemKind, localId, out.driveFileId)
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }

    // ---- INCOMING « PARTAGÉS AVEC MOI » ----

    suspend fun connectSharedLink(rawUrl: String): ConnectSharedOutcome = withContext(context) {
        val driveFileId = parseDriveFileId(rawUrl) ?: return@withContext ConnectSharedOutcome.InvalidLink
        val (accountKey, client) = defaultConnectedClient() ?: return@withContext ConnectSharedOutcome.NotSignedIn

        mutex.withLock {
            sharedDao.sharedLinkByDriveFileId(driveFileId)?.let { existing ->
                val openId = existing.localNoteId ?: firstNoteIdOfLink(existing)
                return@withLock ConnectSharedOutcome.Connected(existing, openId)
            }

            val remote = try {
                client.getFile(driveFileId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: DriveException.Offline) {
                return@withLock ConnectSharedOutcome.Offline
            } catch (_: DriveException.Unauthorized) {
                return@withLock ConnectSharedOutcome.NeedsReconnectScope
            } catch (e: DriveException.Http) {
                return@withLock when (e.status) {
                    403 -> ConnectSharedOutcome.NeedsReconnectScope
                    404 -> ConnectSharedOutcome.NotFound
                    else -> ConnectSharedOutcome.Failed
                }
            } catch (_: Exception) {
                return@withLock ConnectSharedOutcome.Failed
            } ?: return@withLock ConnectSharedOutcome.NotFound

            val kind = detectSharedKind(client, remote)
            val sharedSpace = spaceDao.ensureSharedWithMeSpace(clock.now().toEpochMilliseconds())
            val link = when (kind) {
                SHARED_KIND_CONTAINER -> {
                    val containerId = containerDao.insertLast(
                        ContainerEntity(
                            name = remote.name.ifBlank { "Shared" },
                            color = ContainerColor.entries.firstOrNull { it.name == remote.appProperties[CONTAINER_COLOR] } ?: ContainerColor.Blue,
                            spaceId = sharedSpace.id,
                        )
                    )
                    val insertedId = sharedDao.insertSharedLink(
                        SharedLinkEntity(
                            driveFileId = driveFileId,
                            kind = SHARED_KIND_CONTAINER,
                            title = remote.name.ifBlank { "Shared" },
                            ownerEmail = remote.ownerEmail,
                            canEdit = remote.canEdit,
                            accountKey = accountKey,
                            localContainerId = containerId,
                        )
                    )
                    sharedDao.sharedLinkById(insertedId)!!
                }
                SHARED_KIND_FOLDER -> {
                    val folderId = folderDao.insertLast(
                        FolderEntity(
                            name = remote.name.ifBlank { "Shared" },
                            containerId = null,
                            spaceId = sharedSpace.id,
                        )
                    )
                    val insertedId = sharedDao.insertSharedLink(
                        SharedLinkEntity(
                            driveFileId = driveFileId,
                            kind = SHARED_KIND_FOLDER,
                            title = remote.name.ifBlank { "Shared" },
                            ownerEmail = remote.ownerEmail,
                            canEdit = remote.canEdit,
                            accountKey = accountKey,
                            localFolderId = folderId,
                        )
                    )
                    sharedDao.sharedLinkById(insertedId)!!
                }
                else -> {
                    val holderFolderId = ensureSharedNotesHolderFolder(sharedSpace.id)
                    val noteTitle = noteTitleOf(remote.name).ifBlank { "Shared" }
                    val noteId = noteDao.insertLast(
                        NoteEntity(
                            folderId = holderFolderId,
                            title = noteTitle,
                            content = "",
                        )
                    )
                    val insertedId = sharedDao.insertSharedLink(
                        SharedLinkEntity(
                            driveFileId = driveFileId,
                            kind = SHARED_KIND_NOTE,
                            title = noteTitle,
                            ownerEmail = remote.ownerEmail,
                            canEdit = remote.canEdit,
                            accountKey = accountKey,
                            localNoteId = noteId,
                        )
                    )
                    sharedDao.sharedLinkById(insertedId)!!
                }
            }
            syncLinkLocked(link)
            val updated = sharedDao.sharedLinkById(link.id) ?: link
            val openId = updated.localNoteId ?: firstNoteIdOfLink(updated)
            ConnectSharedOutcome.Connected(updated, openId)
        }
    }

    suspend fun syncAllSharedLinks() = withContext(context) {
        if (isHeld()) return@withContext
        val links = sharedDao.allSharedLinks()
        if (links.isEmpty() && sharedDao.allSharedOut().isEmpty()) return@withContext
        syncingMutable.value = true
        try {
            if (links.isNotEmpty()) {
                session.flush()
                mutex.withLock {
                    for (link in sharedDao.allSharedLinks()) {
                        syncLinkLocked(link)
                    }
                }
            }
            syncSharedOutAttachments()
        } finally {
            syncingMutable.value = false
        }
    }

    suspend fun syncSharedLink(linkId: Long) = withContext(context) {
        if (isHeld()) return@withContext
        syncingMutable.value = true
        try {
            session.flush()
            mutex.withLock {
                val link = sharedDao.sharedLinkById(linkId) ?: return@withLock
                syncLinkLocked(link)
            }
        } finally {
            syncingMutable.value = false
        }
    }

    suspend fun disconnectSharedLink(linkId: Long) = withContext(context) {
        mutex.withLock {
            val link = sharedDao.sharedLinkById(linkId) ?: return@withLock
            val noteIdsToLeave = collectLocalNoteIdsForLink(link)
            session.holdForDrive {
                for (noteId in noteIdsToLeave) {
                    if (session.openNoteId == noteId) {
                        val content = sharedDao.noteById(noteId)?.content.orEmpty()
                        session.leaveOpenNote(noteId, content)
                    }
                }
                when (link.kind) {
                    SHARED_KIND_NOTE -> link.localNoteId?.let { sharedDao.hardDeleteNote(it) }
                    SHARED_KIND_FOLDER -> link.localFolderId?.let { folderId ->
                        sharedDao.allNotesInFolder(folderId).forEach { sharedDao.hardDeleteNote(it.id) }
                        sharedDao.hardDeleteFolder(folderId)
                    }
                    SHARED_KIND_CONTAINER -> link.localContainerId?.let { containerId ->
                        sharedDao.allNotesInContainer(containerId).forEach { sharedDao.hardDeleteNote(it.id) }
                        sharedDao.allFoldersInContainer(containerId).forEach { folder ->
                            sharedDao.allNotesInFolder(folder.id).forEach { sharedDao.hardDeleteNote(it.id) }
                            sharedDao.hardDeleteFolder(folder.id)
                        }
                        sharedDao.hardDeleteContainer(containerId)
                    }
                }
                sharedDao.deleteRemoteItemsForLink(link.id)
                sharedDao.deleteSharedLink(link.id)
            }
        }
    }

    // Copies a connected shared note, folder, or container into the given personal Space as local editable rows.
    suspend fun duplicateSharedItemLocally(linkId: Long, targetSpaceId: Long, copySuffix: String): Long? = withContext(context) {
        mutex.withLock {
            session.flush()
            val link = sharedDao.sharedLinkById(linkId) ?: return@withLock null
            when (link.kind) {
                SHARED_KIND_NOTE -> {
                    val src = link.localNoteId?.let { sharedDao.noteById(it) } ?: return@withLock null
                    val targetFolderId = firstPlainFolderInSpace(targetSpaceId)
                        ?: folderDao.insertLast(FolderEntity(name = "Notes", spaceId = targetSpaceId))
                    val newId = noteDao.insertLast(
                        NoteEntity(
                            folderId = targetFolderId,
                            title = src.title,
                            content = src.content,
                        )
                    )
                    newId
                }
                SHARED_KIND_FOLDER -> {
                    val srcFolder = link.localFolderId?.let { sharedDao.folderById(it) } ?: return@withLock null
                    val newFolderId = folderDao.insertLast(
                        FolderEntity(name = srcFolder.name, containerId = null, spaceId = targetSpaceId)
                    )
                    var firstNote: Long? = null
                    for (note in sharedDao.liveNotesInFolder(srcFolder.id)) {
                        val id = noteDao.insertLast(
                            NoteEntity(folderId = newFolderId, title = note.title, content = note.content)
                        )
                        if (firstNote == null) firstNote = id
                    }
                    firstNote
                }
                SHARED_KIND_CONTAINER -> {
                    val srcContainer = link.localContainerId?.let { sharedDao.containerById(it) } ?: return@withLock null
                    val newContainerId = containerDao.insertLast(
                        ContainerEntity(name = srcContainer.name, color = srcContainer.color, spaceId = targetSpaceId)
                    )
                    var firstNote: Long? = null
                    for (note in sharedDao.liveNotesInContainer(srcContainer.id)) {
                        val id = noteDao.insertLast(
                            NoteEntity(folderId = null, containerId = newContainerId, title = note.title, content = note.content)
                        )
                        if (firstNote == null) firstNote = id
                    }
                    for (folder in sharedDao.liveFoldersInContainer(srcContainer.id)) {
                        val newFolderId = folderDao.insertLast(
                            FolderEntity(name = folder.name, containerId = newContainerId, spaceId = null)
                        )
                        for (note in sharedDao.liveNotesInFolder(folder.id)) {
                            val id = noteDao.insertLast(
                                NoteEntity(folderId = newFolderId, title = note.title, content = note.content)
                            )
                            if (firstNote == null) firstNote = id
                        }
                    }
                    firstNote
                }
                else -> null
            }
        }
    }

    // ---- SYNC IMPLEMENTATION ----

    private suspend fun syncLinkLocked(link: SharedLinkEntity) {
        val client = clientForAccount(link.accountKey) ?: defaultConnectedClient()?.second
        if (client == null) {
            sharedDao.upsertSharedLink(link.copy(lastError = SHARED_SYNC_ERROR_AUTH))
            return
        }
        try {
            val remote = client.getFile(link.driveFileId)
            if (remote == null || remote.trashed) {
                sharedDao.upsertSharedLink(link.copy(lastError = SHARED_SYNC_ERROR_NOT_FOUND))
                return
            }
            when (link.kind) {
                SHARED_KIND_NOTE -> syncSingleNoteLink(client, link, remote)
                SHARED_KIND_FOLDER -> syncFolderOrContainerLink(client, link, remote, isContainer = false)
                SHARED_KIND_CONTAINER -> syncFolderOrContainerLink(client, link, remote, isContainer = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: DriveException.Offline) {
            sharedDao.upsertSharedLink(link.copy(lastError = SHARED_SYNC_ERROR_OFFLINE))
        } catch (_: DriveException.Unauthorized) {
            sharedDao.upsertSharedLink(link.copy(lastError = SHARED_SYNC_ERROR_AUTH))
        } catch (e: DriveException.Http) {
            val err = when (e.status) {
                403 -> SHARED_SYNC_ERROR_ACCESS
                404 -> SHARED_SYNC_ERROR_NOT_FOUND
                else -> "http_${e.status}"
            }
            sharedDao.upsertSharedLink(link.copy(lastError = err))
        } catch (_: Exception) {
            sharedDao.upsertSharedLink(link.copy(lastError = "unexpected"))
        }
    }

    private suspend fun syncSingleNoteLink(client: DriveClient, link: SharedLinkEntity, remote: DriveFile) {
        val localNoteId = link.localNoteId ?: return
        val local = sharedDao.noteById(localNoteId) ?: return
        val base = sharedDao.remoteItem(link.id, remote.id)
        val remoteTitle = noteTitleOf(remote.name).ifBlank { remote.name }

        val localChanged = base != null && (local.title != base.title || local.content != base.content)
        val remoteChanged = base == null || remote.revision != base.revision || remoteTitle != base.title

        var syncedTitle = local.title
        var syncedContent = local.content
        var syncedRevision = base?.revision ?: ""
        var syncedVersion = base?.version ?: ""

        when {
            base == null || (!localChanged && remoteChanged) -> {
                val remoteText = client.download(remote.id)
                writeLocalSharedNote(local, remoteTitle, remoteText, local.folderId, local.containerId, deletedAt = null)
                syncedTitle = remoteTitle
                syncedContent = remoteText
                syncedRevision = remote.revision
                syncedVersion = remote.version
            }
            localChanged && !remoteChanged -> {
                if (remote.canEdit) {
                    if (!hasConflictMarkers(local.content)) {
                        val updated = client.update(remote.id, name = noteFileName(local.title), content = local.content)
                        syncedTitle = local.title
                        syncedContent = local.content
                        syncedRevision = updated.revision
                        syncedVersion = updated.version
                    }
                } else {
                    val remoteText = client.download(remote.id)
                    writeLocalSharedNote(local, remoteTitle, remoteText, local.folderId, local.containerId, deletedAt = null)
                    syncedTitle = remoteTitle
                    syncedContent = remoteText
                    syncedRevision = remote.revision
                    syncedVersion = remote.version
                }
            }
            localChanged && remoteChanged -> {
                val remoteText = client.download(remote.id)
                if (remote.canEdit) {
                    val merged = mergeWithMarkers(local.content, remoteText)
                    writeLocalSharedNote(local, remoteTitle, merged, local.folderId, local.containerId, deletedAt = null)
                    syncedTitle = remoteTitle
                    syncedContent = remoteText
                    syncedRevision = remote.revision
                    syncedVersion = remote.version
                } else {
                    writeLocalSharedNote(local, remoteTitle, remoteText, local.folderId, local.containerId, deletedAt = null)
                    syncedTitle = remoteTitle
                    syncedContent = remoteText
                    syncedRevision = remote.revision
                    syncedVersion = remote.version
                }
            }
            else -> {
                syncedRevision = remote.revision
                syncedVersion = remote.version
            }
        }

        // Sync sa:* attachments
        val remoteSa = parseSharedAttachmentProps(remote.appProperties)
        downloadSaAttachments(client, remoteSa)
        if (remote.canEdit) {
            val wantedNames = attachmentNamesOf(syncedContent)
            val missingOnRemote = wantedNames - remoteSa.keys
            if (missingOnRemote.isNotEmpty() && storage != null) {
                val rootId = driveDao.rootFolderId(link.accountKey) ?: client.findRoot()?.id
                val attFolderId = rootId?.let { findOrCreatePersonalAttachmentsFolder(client, it) }
                val newMap = remoteSa.toMutableMap()
                for (name in missingOnRemote) {
                    if (attFolderId == null) break
                    val uploaded = uploadLocalAttachmentToFolder(client, name, attFolderId, DRIVE_KIND_ATTACHMENT)
                    if (uploaded != null) {
                        client.setPublicPermission(uploaded, SHARED_ROLE_READER)
                        newMap[name] = uploaded
                    }
                }
                if (newMap != remoteSa) {
                    val props = encodeSharedAttachmentProps(newMap)
                    val updates = mutableMapOf<String, String?>()
                    remote.appProperties.keys.filter { it.startsWith(SHARED_ATTACHMENT_PROP_PREFIX) && it !in props }.forEach { updates[it] = null }
                    props.forEach { (k, v) -> if (remote.appProperties[k] != v) updates[k] = v }
                    if (updates.isNotEmpty()) {
                        client.update(remote.id, appProperties = updates)
                    }
                }
            }
        }

        sharedDao.upsertRemoteItem(
            SharedRemoteItemEntity(
                sharedLinkId = link.id,
                driveFileId = remote.id,
                kind = SHARED_KIND_NOTE,
                localId = local.id,
                parentFileId = null,
                title = syncedTitle,
                content = syncedContent,
                revision = syncedRevision,
                version = syncedVersion,
                deleted = false,
            )
        )
        sharedDao.upsertSharedLink(
            link.copy(
                title = syncedTitle,
                ownerEmail = remote.ownerEmail ?: link.ownerEmail,
                canEdit = remote.canEdit,
                lastSyncedAtMillis = clock.now().toEpochMilliseconds(),
                lastError = null,
            )
        )
    }

    private suspend fun syncFolderOrContainerLink(
        client: DriveClient,
        link: SharedLinkEntity,
        rootRemote: DriveFile,
        isContainer: Boolean,
    ) {
        val rootLocalId = (if (isContainer) link.localContainerId else link.localFolderId) ?: return
        val remoteChildren = client.listChildren(rootRemote.id)
        var sharedAttFolder = remoteChildren.firstOrNull { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SHARED_ATTACHMENTS }
        val remoteFolders = if (isContainer) {
            remoteChildren.filter { it.mimeType == FOLDER_MIME && it.appProperties[DRIVE_KIND] != DRIVE_KIND_SHARED_ATTACHMENTS }
        } else emptyList()

        val remoteNotes = mutableListOf<Pair<DriveFile, String>>() // note file + parent drive id
        remoteChildren.filter { it.mimeType != FOLDER_MIME && it.appProperties[DRIVE_KIND] != DRIVE_KIND_SHARED_ATTACHMENT }
            .forEach { remoteNotes += it to rootRemote.id }

        val folderBaseRows = sharedDao.remoteItems(link.id).filter { it.kind == SHARED_KIND_FOLDER }.associateBy { it.driveFileId }
        val folderLocalByRemote = mutableMapOf<String, Long>() // remote folderId -> local folderId
        val remoteFolderByLocal = mutableMapOf<Long, String>()

        if (isContainer) {
            // Update local container name from remote root
            sharedDao.containerById(rootLocalId)?.let { localContainer ->
                if (localContainer.name != rootRemote.name) {
                    sharedDao.updateContainerFromShared(localContainer.id, rootRemote.name, null, clock.now().toEpochMilliseconds())
                }
            }
            // Pull / merge remote subfolders
            val localFolders = sharedDao.allFoldersInContainer(rootLocalId).associateBy { it.id }
            val matchedLocalIds = mutableSetOf<Long>()
            for (rf in remoteFolders) {
                val base = folderBaseRows[rf.id]
                val local = base?.localId?.let { localFolders[it] }
                val localFolder = if (local != null) {
                    matchedLocalIds += local.id
                    if (rf.name != local.name && base.title != rf.name) {
                        sharedDao.updateFolderFromShared(local.id, rf.name, null, clock.now().toEpochMilliseconds())
                    } else if (rootRemote.canEdit && local.name != base.title && rf.name == base.title) {
                        client.rename(rf.id, local.name)
                    }
                    sharedDao.folderById(local.id) ?: local
                } else {
                    val newId = folderDao.insertLast(FolderEntity(name = rf.name, containerId = rootLocalId, spaceId = null))
                    matchedLocalIds += newId
                    sharedDao.folderById(newId)!!
                }
                folderLocalByRemote[rf.id] = localFolder.id
                remoteFolderByLocal[localFolder.id] = rf.id
                sharedDao.upsertRemoteItem(
                    SharedRemoteItemEntity(
                        sharedLinkId = link.id,
                        driveFileId = rf.id,
                        kind = SHARED_KIND_FOLDER,
                        localId = localFolder.id,
                        parentFileId = rootRemote.id,
                        title = localFolder.name,
                        revision = rf.revision,
                        version = rf.version,
                        deleted = false,
                    )
                )
                // Collect notes inside subfolder + any Attachments subfolder inside it
                val subChildren = client.listChildren(rf.id)
                if (sharedAttFolder == null) {
                    sharedAttFolder = subChildren.firstOrNull { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SHARED_ATTACHMENTS }
                }
                subChildren.filter { it.mimeType != FOLDER_MIME && it.appProperties[DRIVE_KIND] != DRIVE_KIND_SHARED_ATTACHMENT }
                    .forEach { remoteNotes += it to rf.id }
            }
            // Push new local folders created by collaborator in this shared container
            if (rootRemote.canEdit) {
                for (lf in localFolders.values) {
                    if (lf.id in matchedLocalIds || lf.deletedAt != null) continue
                    val created = client.createFolder(
                        name = lf.name,
                        parentId = rootRemote.id,
                        appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER, DRIVE_UUID to lf.uuid),
                    )
                    folderLocalByRemote[created.id] = lf.id
                    remoteFolderByLocal[lf.id] = created.id
                    sharedDao.upsertRemoteItem(
                        SharedRemoteItemEntity(
                            sharedLinkId = link.id,
                            driveFileId = created.id,
                            kind = SHARED_KIND_FOLDER,
                            localId = lf.id,
                            parentFileId = rootRemote.id,
                            title = lf.name,
                            revision = created.revision,
                            version = created.version,
                            deleted = false,
                        )
                    )
                }
            }
            // Remove local folders deleted remotely
            for ((driveFolderId, base) in folderBaseRows) {
                if (remoteFolders.none { it.id == driveFolderId }) {
                    sharedDao.allNotesInFolder(base.localId).forEach { n ->
                        if (session.openNoteId == n.id) session.holdForDrive { session.leaveOpenNote(n.id, n.content) }
                        sharedDao.hardDeleteNote(n.id)
                    }
                    sharedDao.hardDeleteFolder(base.localId)
                    sharedDao.deleteRemoteItem(link.id, driveFolderId)
                }
            }
        } else {
            // Update local folder name from remote root
            sharedDao.folderById(rootLocalId)?.let { localFolder ->
                if (localFolder.name != rootRemote.name) {
                    sharedDao.updateFolderFromShared(localFolder.id, rootRemote.name, null, clock.now().toEpochMilliseconds())
                }
            }
        }

        // Sync notes inside this shared folder/container
        val noteBaseRows = sharedDao.remoteItems(link.id).filter { it.kind == SHARED_KIND_NOTE }.associateBy { it.driveFileId }
        val localNotes = collectAllLocalNotesForFolderOrContainer(isContainer, rootLocalId).associateBy { it.id }
        val matchedNoteIds = mutableSetOf<Long>()
        val allLiveContents = mutableListOf<String>()

        for ((rf, parentDriveId) in remoteNotes) {
            val base = noteBaseRows[rf.id]
            val local = base?.localId?.let { localNotes[it] }
            val remoteTitle = noteTitleOf(rf.name).ifBlank { rf.name }
            val targetPlace = resolveLocalPlaceForRemoteParent(isContainer, rootLocalId, rootRemote.id, parentDriveId, folderLocalByRemote)

            if (local == null) {
                val text = client.download(rf.id)
                val newId = noteDao.insertLast(
                    NoteEntity(
                        folderId = targetPlace.folderId,
                        containerId = targetPlace.containerId,
                        title = remoteTitle,
                        content = text,
                    )
                )
                matchedNoteIds += newId
                allLiveContents += text
                sharedDao.upsertRemoteItem(
                    SharedRemoteItemEntity(
                        sharedLinkId = link.id,
                        driveFileId = rf.id,
                        kind = SHARED_KIND_NOTE,
                        localId = newId,
                        parentFileId = parentDriveId,
                        title = remoteTitle,
                        content = text,
                        revision = rf.revision,
                        version = rf.version,
                        deleted = false,
                    )
                )
                continue
            }

            matchedNoteIds += local.id
            val localDeleted = local.deletedAt != null
            val localChanged = local.title != base.title || local.content != base.content || localDeleted != base.deleted
            val remoteChanged = rf.revision != base.revision || remoteTitle != base.title

            if (localDeleted && rootRemote.canEdit) {
                client.trash(rf.id)
                sharedDao.deleteRemoteItem(link.id, rf.id)
                continue
            }

            var syncedTitle = local.title
            var syncedContent = local.content
            var syncedRevision = rf.revision
            var syncedVersion = rf.version

            when {
                !localChanged && remoteChanged -> {
                    val remoteText = client.download(rf.id)
                    writeLocalSharedNote(local, remoteTitle, remoteText, targetPlace.folderId, targetPlace.containerId, null)
                    syncedTitle = remoteTitle
                    syncedContent = remoteText
                }
                localChanged && !remoteChanged -> {
                    if (rootRemote.canEdit && !hasConflictMarkers(local.content)) {
                        val updated = client.update(rf.id, name = noteFileName(local.title), content = local.content)
                        syncedRevision = updated.revision
                        syncedVersion = updated.version
                    } else if (!rootRemote.canEdit) {
                        val remoteText = client.download(rf.id)
                        writeLocalSharedNote(local, remoteTitle, remoteText, targetPlace.folderId, targetPlace.containerId, null)
                        syncedTitle = remoteTitle
                        syncedContent = remoteText
                    }
                }
                localChanged && remoteChanged -> {
                    val remoteText = client.download(rf.id)
                    if (rootRemote.canEdit) {
                        val merged = mergeWithMarkers(local.content, remoteText)
                        writeLocalSharedNote(local, remoteTitle, merged, targetPlace.folderId, targetPlace.containerId, null)
                        syncedTitle = remoteTitle
                        syncedContent = remoteText
                    } else {
                        writeLocalSharedNote(local, remoteTitle, remoteText, targetPlace.folderId, targetPlace.containerId, null)
                        syncedTitle = remoteTitle
                        syncedContent = remoteText
                    }
                }
            }
            if (!localDeleted) allLiveContents += syncedContent
            sharedDao.upsertRemoteItem(
                SharedRemoteItemEntity(
                    sharedLinkId = link.id,
                    driveFileId = rf.id,
                    kind = SHARED_KIND_NOTE,
                    localId = local.id,
                    parentFileId = parentDriveId,
                    title = syncedTitle,
                    content = syncedContent,
                    revision = syncedRevision,
                    version = syncedVersion,
                    deleted = false,
                )
            )
        }

        // Handle notes deleted on remote or newly created locally by collaborator
        val remoteIds = remoteNotes.map { it.first.id }.toSet()
        for ((driveNoteId, base) in noteBaseRows) {
            if (driveNoteId !in remoteIds) {
                val local = localNotes[base.localId]
                if (local != null) {
                    if (session.openNoteId == local.id) {
                        session.holdForDrive { session.leaveOpenNote(local.id, local.content) }
                    }
                    sharedDao.hardDeleteNote(local.id)
                }
                sharedDao.deleteRemoteItem(link.id, driveNoteId)
            }
        }
        if (rootRemote.canEdit) {
            for (local in localNotes.values) {
                if (local.id in matchedNoteIds || local.deletedAt != null) continue
                val parentDriveId = if (!isContainer) rootRemote.id else {
                    local.folderId?.let { remoteFolderByLocal[it] } ?: rootRemote.id
                }
                val created = client.createFile(
                    name = noteFileName(local.title),
                    parentId = parentDriveId,
                    appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_NOTE, DRIVE_UUID to local.uuid),
                    content = local.content,
                )
                allLiveContents += local.content
                sharedDao.upsertRemoteItem(
                    SharedRemoteItemEntity(
                        sharedLinkId = link.id,
                        driveFileId = created.id,
                        kind = SHARED_KIND_NOTE,
                        localId = local.id,
                        parentFileId = parentDriveId,
                        title = local.title,
                        content = local.content,
                        revision = created.revision,
                        version = created.version,
                        deleted = false,
                    )
                )
            }
        }

        // Sync attachments inside DRIVE_KIND_SHARED_ATTACHMENTS
        val wantedAttNames = allLiveContents.flatMapTo(mutableSetOf()) { attachmentNamesOf(it) }
        if (sharedAttFolder != null) {
            val remoteAtts = oldestCopies(client.listChildren(sharedAttFolder.id))
            downloadMissingAttachments(client, remoteAtts)
            if (rootRemote.canEdit && storage != null) {
                for (name in wantedAttNames - remoteAtts.keys) {
                    uploadLocalAttachmentToFolder(client, name, sharedAttFolder.id, DRIVE_KIND_SHARED_ATTACHMENT)
                }
            }
        } else if (rootRemote.canEdit && wantedAttNames.isNotEmpty() && storage != null) {
            val createdAttFolder = client.createFolder(
                name = DRIVE_ATTACHMENTS_NAME,
                parentId = rootRemote.id,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_SHARED_ATTACHMENTS),
            )
            for (name in wantedAttNames) {
                uploadLocalAttachmentToFolder(client, name, createdAttFolder.id, DRIVE_KIND_SHARED_ATTACHMENT)
            }
        }

        sharedDao.upsertSharedLink(
            link.copy(
                title = rootRemote.name,
                ownerEmail = rootRemote.ownerEmail ?: link.ownerEmail,
                canEdit = rootRemote.canEdit,
                lastSyncedAtMillis = clock.now().toEpochMilliseconds(),
                lastError = null,
            )
        )
    }

    private suspend fun writeLocalSharedNote(
        local: NoteEntity,
        title: String,
        content: String,
        folderId: Long?,
        containerId: Long?,
        deletedAt: Long?,
    ) {
        session.holdForDrive {
            sharedDao.updateNoteFromShared(
                id = local.id,
                title = title,
                content = content,
                folderId = folderId,
                containerId = containerId,
                deletedAt = deletedAt,
                updatedAt = clock.now().toEpochMilliseconds(),
            )
            if (session.openNoteId == local.id && content != local.content) {
                session.replaceOpenText(local.id, local.content, content)
            }
        }
    }

    private suspend fun downloadSaAttachments(client: DriveClient, saMap: Map<String, String>) {
        val storage = storage ?: return
        for ((name, fileId) in saMap) {
            val path = pathOf(name)
            if (storage.fileExists(path)) continue
            val remote = runCatching { client.getFile(fileId) }.getOrNull() ?: continue
            downloadAttachmentFile(client, name, remote)
        }
    }

    private suspend fun downloadMissingAttachments(client: DriveClient, remoteAtts: Map<String, DriveFile>) {
        val storage = storage ?: return
        for ((name, file) in remoteAtts) {
            val path = pathOf(name)
            if (storage.fileExists(path)) continue
            downloadAttachmentFile(client, name, file)
        }
    }

    private suspend fun downloadAttachmentFile(client: DriveClient, name: String, file: DriveFile) {
        val storage = storage ?: return
        try {
            try {
                client.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            } catch (_: WrongSizeException) {
                client.downloadTo(file.id) { storage.saveFileNamed(name, it, file.size) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun uploadLocalAttachmentToFolder(
        client: DriveClient,
        name: String,
        folderId: String,
        kind: String,
    ): String? {
        val storage = storage ?: return null
        val path = pathOf(name)
        if (!storage.fileExists(path)) return null
        val size = storage.fileSize(path) ?: return null
        return try {
            client.uploadFile(
                name = name,
                parentId = folderId,
                appProperties = mapOf(DRIVE_KIND to kind, DRIVE_STORED_NAME to name),
                size = size,
                mimeType = mimeTypeOf(name),
            ) { offset, length ->
                storage.readPiece(path, offset, length) ?: ByteArray(0)
            }.id
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // ---- HELPERS ----

    private data class ResolvedOutgoing(
        val uuid: String,
        val accountKey: String,
        val isEncrypted: Boolean,
    )

    private suspend fun resolveOutgoingItem(kind: String, localId: Long): ResolvedOutgoing? {
        return when (kind) {
            SHARED_KIND_NOTE -> {
                val note = sharedDao.noteById(localId) ?: return null
                val folder = note.folderId?.let { sharedDao.folderById(it) }
                val containerId = note.containerId ?: folder?.containerId
                val container = containerId?.let { sharedDao.containerById(it) }
                val isEncrypted = note.sealedHead != null || container?.isEncrypted == true
                val spaceId = container?.spaceId ?: folder?.spaceId
                val accountKey = resolveAccountKeyForSpace(spaceId)
                ResolvedOutgoing(note.uuid, accountKey, isEncrypted)
            }
            SHARED_KIND_FOLDER -> {
                val folder = sharedDao.folderById(localId) ?: return null
                val container = folder.containerId?.let { sharedDao.containerById(it) }
                val isEncrypted = folder.sealedHead != null || container?.isEncrypted == true
                val spaceId = container?.spaceId ?: folder.spaceId
                val accountKey = resolveAccountKeyForSpace(spaceId)
                ResolvedOutgoing(folder.uuid, accountKey, isEncrypted)
            }
            SHARED_KIND_CONTAINER -> {
                val container = sharedDao.containerById(localId) ?: return null
                val accountKey = resolveAccountKeyForSpace(container.spaceId)
                ResolvedOutgoing(container.uuid, accountKey, container.isEncrypted)
            }
            else -> null
        }
    }

    private suspend fun resolveAccountKeyForSpace(spaceId: Long?): String {
        if (spaceId == null) return ""
        val space = driveDao.allSpaces().firstOrNull { it.id == spaceId } ?: return ""
        return normalizeAccountKey(space.driveAccountEmail)
    }

    private suspend fun findSyncFileId(accountKey: String, kind: String, uuid: String): String? = when (kind) {
        SHARED_KIND_NOTE -> driveDao.noteSyncRow(uuid, accountKey)?.fileId
        SHARED_KIND_FOLDER -> driveDao.folderSyncRows(accountKey).firstOrNull { it.uuid == uuid }?.fileId
        SHARED_KIND_CONTAINER -> driveDao.containerSyncRows(accountKey).firstOrNull { it.uuid == uuid }?.fileId
        else -> null
    }

    private suspend fun findLocalIdByUuid(kind: String, uuid: String): Long? = when (kind) {
        SHARED_KIND_NOTE -> driveDao.note(uuid)?.id
        SHARED_KIND_FOLDER -> driveDao.allFolders().firstOrNull { it.uuid == uuid }?.id
        SHARED_KIND_CONTAINER -> driveDao.allContainers().firstOrNull { it.uuid == uuid }?.id
        else -> null
    }

    private fun clientForAccount(accountKey: String): DriveClient? {
        if (accountKey.isEmpty()) {
            return if (auth.account.value is DriveAccount.SignedIn) drive else null
        }
        val secAuth = auth.authForSecondary(accountKey) ?: return null
        return if (secAuth.account.value is DriveAccount.SignedIn) drive.withAuth(secAuth) else null
    }

    private fun defaultConnectedClient(): Pair<String, DriveClient>? {
        if (auth.account.value is DriveAccount.SignedIn) return "" to drive
        val sec = auth.secondaryAccounts.value.firstOrNull { it.account is DriveAccount.SignedIn } ?: return null
        val secAuth = auth.authForSecondary(sec.email) ?: return null
        return sec.email.lowercase() to drive.withAuth(secAuth)
    }

    private suspend fun detectSharedKind(client: DriveClient, remote: DriveFile): String {
        if (remote.mimeType != FOLDER_MIME) return SHARED_KIND_NOTE
        if (remote.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER) return SHARED_KIND_CONTAINER
        val children = runCatching { client.listChildren(remote.id) }.getOrNull().orEmpty()
        val hasSubfolders = children.any { it.mimeType == FOLDER_MIME && it.appProperties[DRIVE_KIND] != DRIVE_KIND_SHARED_ATTACHMENTS }
        return if (hasSubfolders) SHARED_KIND_CONTAINER else SHARED_KIND_FOLDER
    }

    private suspend fun ensureSharedNotesHolderFolder(sharedSpaceId: Long): Long {
        val existing = driveDao.allFolders().firstOrNull { it.uuid == SHARED_NOTES_HOLDER_FOLDER_UUID }
        if (existing != null) return existing.id
        return folderDao.upsert(
            FolderEntity(
                name = "__shared_notes__",
                containerId = null,
                spaceId = sharedSpaceId,
                uuid = SHARED_NOTES_HOLDER_FOLDER_UUID,
            )
        )
    }

    private suspend fun firstPlainFolderInSpace(spaceId: Long): Long? {
        val containers = driveDao.allContainers().filter { it.spaceId == spaceId && !it.isEncrypted && it.deletedAt == null }.map { it.id }.toSet()
        return driveDao.allFolders().firstOrNull {
            it.deletedAt == null && it.sealedHead == null &&
                ((it.containerId == null && it.spaceId == spaceId) || it.containerId in containers)
        }?.id
    }

    private suspend fun findOrCreatePersonalAttachmentsFolder(client: DriveClient, rootId: String): String {
        val existing = client.findAttachmentsFolder(rootId)
        if (existing != null) return existing.id
        return client.createFolder(DRIVE_ATTACHMENTS_NAME, rootId, mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS)).id
    }

    private suspend fun collectAllLocalNotesForFolderOrContainer(isContainer: Boolean, rootLocalId: Long): List<NoteEntity> {
        if (!isContainer) return sharedDao.allNotesInFolder(rootLocalId)
        val result = mutableListOf<NoteEntity>()
        result += sharedDao.allNotesInContainer(rootLocalId)
        sharedDao.allFoldersInContainer(rootLocalId).forEach { folder ->
            result += sharedDao.allNotesInFolder(folder.id)
        }
        return result
    }

    private suspend fun collectLocalNoteIdsForLink(link: SharedLinkEntity): Set<Long> {
        return when (link.kind) {
            SHARED_KIND_NOTE -> setOfNotNull(link.localNoteId)
            SHARED_KIND_FOLDER -> link.localFolderId?.let { sharedDao.allNotesInFolder(it).mapTo(mutableSetOf()) { n -> n.id } }.orEmpty()
            SHARED_KIND_CONTAINER -> link.localContainerId?.let { collectAllLocalNotesForFolderOrContainer(true, it).mapTo(mutableSetOf()) { n -> n.id } }.orEmpty()
            else -> emptySet()
        }
    }

    private suspend fun firstNoteIdOfLink(link: SharedLinkEntity): Long? = when (link.kind) {
        SHARED_KIND_NOTE -> link.localNoteId
        SHARED_KIND_FOLDER -> link.localFolderId?.let { sharedDao.liveNotesInFolder(it).firstOrNull()?.id }
        SHARED_KIND_CONTAINER -> link.localContainerId?.let { cid ->
            sharedDao.liveNotesInContainer(cid).firstOrNull()?.id
                ?: sharedDao.liveFoldersInContainer(cid).firstNotNullOfOrNull { f -> sharedDao.liveNotesInFolder(f.id).firstOrNull()?.id }
        }
        else -> null
    }

    private fun resolveLocalPlaceForRemoteParent(
        isContainer: Boolean,
        rootLocalId: Long,
        rootRemoteId: String,
        parentDriveId: String,
        folderLocalByRemote: Map<String, Long>,
    ): NotePlace {
        if (!isContainer) return NotePlace.Folder(rootLocalId)
        if (parentDriveId == rootRemoteId) return NotePlace.Container(rootLocalId)
        val folderId = folderLocalByRemote[parentDriveId]
        return if (folderId != null) NotePlace.Folder(folderId) else NotePlace.Container(rootLocalId)
    }

    private fun pathOf(name: String): String = "${storage?.getStoragePath().orEmpty()}/$name"

    private fun mimeTypeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "heic" -> "image/heic"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }
}
