package com.melanoxy.noteelus.data.drive

import androidx.room3.withWriteTransaction
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.common.mimeTypeOf
import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.drive.NoteSyncEntity
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_ONLY
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.core.database.entities.drive.SharedLinkEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.database.entities.drive.SharedRemoteItemEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENTS
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_DOC
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_PUBLIC_EXPORT_ROOT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ROOT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SHARE_MANIFEST
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SHARE_MANIFESTS
import com.melanoxy.noteelus.core.drive.DRIVE_PUBLIC_EXPORTS_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_SHARE_MANIFESTS_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.GOOGLE_DOC_MIME_TYPE
import com.melanoxy.noteelus.core.drive.PublicDownloadOutcome
import com.melanoxy.noteelus.core.drive.PublicDriveDownloader
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.drive.itemUuid
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.core.notee.GoogleDocInlineImage
import com.melanoxy.noteelus.core.notee.NoteeLinked
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.notee.noteToGoogleDocHtml
import com.melanoxy.noteelus.core.notee.noteeLinkedUuidsOf
import com.melanoxy.noteelus.core.notee.noteeLinkedValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import kotlin.io.encoding.Base64
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.WrongSizeException
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

sealed interface ShareOperationProgress {
    data object Preparing : ShareOperationProgress
    data object SyncingDrive : ShareOperationProgress
    data class UploadingAttachments(val current: Int, val total: Int) : ShareOperationProgress
    data object PublishingLink : ShareOperationProgress
    data class DownloadingAttachments(val current: Int, val total: Int) : ShareOperationProgress
}

sealed interface SharePublicOutcome {
    data class Ok(
        val manifestFileId: String,
        val shareUrl: String,
        val alreadyShared: Boolean = false,
        val accessMode: String = SHARED_MODE_READ_ONLY,
    ) : SharePublicOutcome

    data object EncryptedNotSupported : SharePublicOutcome
    data object ItemNotFound : SharePublicOutcome
    data object NotSignedIn : SharePublicOutcome
    data object NotSyncedYet : SharePublicOutcome
    data object Offline : SharePublicOutcome
    data object MustReconnect : SharePublicOutcome
    data class Failed(val message: String? = null) : SharePublicOutcome
}

sealed interface ConnectSharedOutcome {
    data class Connected(
        val linkId: Long,
        val title: String,
        val alreadyConnected: Boolean = false,
        val accessMode: String = SHARED_MODE_READ_ONLY,
        val contributorShareUrl: String? = null,
    ) : ConnectSharedOutcome

    data object InvalidLink : ConnectSharedOutcome
    data object NotFoundOrPrivate : ConnectSharedOutcome
    data object Offline : ConnectSharedOutcome
    data class Failed(val message: String? = null) : ConnectSharedOutcome
}

sealed interface AddCollaboratorOutcome {
    data class Ok(val email: String? = null, val alreadyAdded: Boolean = false) : AddCollaboratorOutcome
    data object InvalidLink : AddCollaboratorOutcome
    data object WrongTarget : AddCollaboratorOutcome
    data object NotFoundOrPrivate : AddCollaboratorOutcome
    data object Offline : AddCollaboratorOutcome
    data class Failed(val message: String? = null) : AddCollaboratorOutcome
}

data class SharedFolderNode(
    val folder: FolderEntity,
    val notes: List<NoteEntity>,
)

data class SharedLinkEntry(
    val link: SharedLinkEntity,
    val container: ContainerEntity? = null,
    val folders: List<SharedFolderNode> = emptyList(),
    val directNotes: List<NoteEntity> = emptyList(),
)

data class SharedWithMeTree(
    val entries: List<SharedLinkEntry> = emptyList(),
)

/**
 * Coordinates 100 % free public Google Drive sharing (using strictly non-sensitive `drive.file`
 * permissions on author-created files + a public manifest JSON) and unauthenticated read-only
 * « Partagés avec moi » synchronization via public Drive downloads (`uc?export=download`).
 */
class SharedDriveService(
    private val auth: DriveAuth,
    private val drive: DriveClient,
    private val database: NoteeDatabase,
    private val noteRepository: NoteRepository,
    private val scope: CoroutineScope,
    private val storage: FileStorageManager? = null,
    private val isHeld: () -> Boolean = { false },
    private val driveSync: () -> DriveSync? = { null },
    private val clock: Clock = Clock.System,
    private val refreshEvery: Duration = 2.minutes,
    private val context: CoroutineContext = Dispatchers.Default,
    private val versionHistory: NoteVersionHistoryStore? = null,
) {
    private val sharedDao = database.sharedDriveDao()
    private val driveDao = database.driveDao()
    private val spaceDao = database.spaceDao()
    private val containerDao = database.containerDao()
    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()
    private val documentFileDao = database.documentFileDao()

    private val outgoingMutex = Mutex()
    private val incomingMutex = Mutex()
    private val lastUploadedHashByOutKey = mutableMapOf<Triple<String, String, String>, String>()
    private val lastReconciledManifestVersionByFileId = mutableMapOf<String, String>()
    private val lastPublishedContentByNoteUuid = mutableMapOf<String, String>()
    private val lastPublishedContribHashByLinkId = mutableMapOf<Long, String>()

    private val syncingSharedState = MutableStateFlow(false)
    val syncingSharedFlow: StateFlow<Boolean> = syncingSharedState.asStateFlow()

    private var refreshJob: Job? = null
    private var localContributionJob: Job? = null

    @Volatile
    private var readOnlyNoteIdsSnapshot: Set<Long> = emptySet()

    val sharedOutFlow: Flow<List<SharedOutEntity>> = sharedDao.sharedOutFlow()

    val sharedLinksFlow: Flow<List<SharedLinkEntity>> = sharedDao.sharedLinksFlow()

    val readOnlyNoteIdsFlow: Flow<Set<Long>> = combine(
        sharedDao.readOnlySharedNoteIdsFlow(),
        sharedDao.writableSharedNoteIdsFlow(),
        auth.account,
    ) { readOnlyIds, writableIds, account ->
        if (account is DriveAccount.SignedIn) readOnlyIds.toSet()
        else (readOnlyIds + writableIds).toSet()
    }

    val isAnyDriveConnectedFlow: Flow<Boolean> = combine(auth.account, auth.secondaryAccounts) { primary, secondaries ->
        primary is DriveAccount.SignedIn || secondaries.any { it.account is DriveAccount.SignedIn }
    }

    val sharedWithMeFlow: Flow<SharedWithMeTree> = combine(
        sharedDao.sharedLinksFlow(),
        containerDao.getAllContainersFlow(),
        folderDao.getAllFoldersFlow(),
        containerDao.liveNotesFlow(),
    ) { links, containers, folders, notes ->
        buildSharedWithMeTree(links, containers, folders, notes)
    }

    init {
        noteRepository.noteEditorSession.readOnlyNoteIds = { readOnlyNoteIdsSnapshot }
        scope.launch(context) {
            readOnlyNoteIdsFlow.collect { ids -> readOnlyNoteIdsSnapshot = ids }
        }
    }

    @OptIn(FlowPreview::class)
    fun start() {
        if (refreshJob != null) return
        refreshJob = scope.launch(context) {
            if (!isHeld()) {
                if (sharedDao.allSharedLinks().isNotEmpty()) syncAllSharedLinks()
                if (signedInAccounts().isNotEmpty()) {
                    reconcileSharedOutFromDrive()
                }
                if (sharedDao.allSharedOut().any { it.accessMode == SHARED_MODE_READ_WRITE && parseCsv(it.collaboratorManifestIdsCsv).isNotEmpty() }) {
                    refreshAllSharedOutManifests()
                }
            }
            while (true) {
                delay(refreshEvery)
                if (!isHeld()) {
                    if (sharedDao.allSharedLinks().isNotEmpty()) syncAllSharedLinks()
                    if (sharedDao.allSharedOut().any { it.accessMode == SHARED_MODE_READ_WRITE && parseCsv(it.collaboratorManifestIdsCsv).isNotEmpty() }) {
                        refreshAllSharedOutManifests()
                    }
                }
            }
        }
        localContributionJob = scope.launch(context) {
            driveDao.changes().distinctUntilChanged().drop(1).debounce(4.seconds).collect {
                if (!isHeld() && sharedDao.allSharedLinks().any { it.accessMode == SHARED_MODE_READ_WRITE }) {
                    syncAllSharedLinks()
                }
            }
        }
    }

    // ---- OUTGOING PUBLIC SHARING ----

    suspend fun shareItemPublicly(
        itemKind: String,
        itemId: Long,
        accessMode: String = SHARED_MODE_READ_ONLY,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): SharePublicOutcome =
        withContext(context) {
            var needsDriveSync = false
            val outcome = outgoingMutex.withLock {
                try {
                    onProgress(ShareOperationProgress.Preparing)
                    val normalizedMode = normalizeShareMode(accessMode)
                    val res = shareItemPubliclyLocked(itemKind, itemId, normalizedMode, onProgress)
                    needsDriveSync = res.second
                    res.first
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: DriveException.Offline) {
                    SharePublicOutcome.Offline
                } catch (_: DriveException.Unauthorized) {
                    SharePublicOutcome.MustReconnect
                } catch (e: Exception) {
                    AppDiagnostics.recordError(
                        tag = "shared-drive",
                        event = "share_public_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                    SharePublicOutcome.Failed(e.message)
                }
            }
            if (needsDriveSync) runCatching { driveSync()?.syncNow() }
            outcome
        }

    suspend fun setPublicShareMode(
        out: SharedOutEntity,
        accessMode: String,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): SharePublicOutcome =
        withContext(context) {
            var needsDriveSync = false
            val outcome = outgoingMutex.withLock {
                try {
                    onProgress(ShareOperationProgress.Preparing)
                    val targetMode = normalizeShareMode(accessMode)
                    if ((out.accessMode == SHARED_MODE_UNIVERSAL) != (targetMode == SHARED_MODE_UNIVERSAL)) {
                        val localId = resolveLocalItemId(out.itemKind, out.itemUuid)
                            ?: return@withLock SharePublicOutcome.ItemNotFound
                        stopPublicSharingLocked(out)
                        val res = shareItemPubliclyLocked(out.itemKind, localId, targetMode, onProgress)
                        needsDriveSync = res.second
                        return@withLock res.first
                    }
                    val updatedOut = out.copy(accessMode = targetMode)
                    sharedDao.upsertSharedOut(updatedOut)
                    lastUploadedHashByOutKey.remove(Triple(out.accountKey, out.itemKind, out.itemUuid))
                    needsDriveSync = refreshSingleSharedOutLocked(updatedOut, onProgress)
                    val refreshed = sharedDao.sharedOut(out.accountKey, out.itemKind, out.itemUuid) ?: updatedOut
                    SharePublicOutcome.Ok(
                        manifestFileId = refreshed.manifestFileId,
                        shareUrl = refreshed.shareUrl,
                        alreadyShared = true,
                        accessMode = refreshed.accessMode,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: DriveException.Offline) {
                    SharePublicOutcome.Offline
                } catch (_: DriveException.Unauthorized) {
                    SharePublicOutcome.MustReconnect
                } catch (e: Exception) {
                    AppDiagnostics.recordError(
                        tag = "shared-drive",
                        event = "share_mode_unexpected",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                    SharePublicOutcome.Failed(e.message)
                }
            }
            if (needsDriveSync) runCatching { driveSync()?.syncNow() }
            outcome
        }

    suspend fun addCollaboratorLink(out: SharedOutEntity, rawUrlOrId: String): AddCollaboratorOutcome =
        withContext(context) {
            val contribId = parseDriveFileId(rawUrlOrId) ?: return@withContext AddCollaboratorOutcome.InvalidLink
            if (contribId == out.manifestFileId) return@withContext AddCollaboratorOutcome.WrongTarget
            var needsDriveSync = false
            val outcome = outgoingMutex.withLock {
                try {
                    val download = drive.publicDownloader().downloadText(contribId)
                    when (download) {
                        PublicDownloadOutcome.NotFoundOrPrivate -> AddCollaboratorOutcome.NotFoundOrPrivate
                        PublicDownloadOutcome.Offline -> AddCollaboratorOutcome.Offline
                        is PublicDownloadOutcome.Failed -> AddCollaboratorOutcome.Failed(download.reason)
                        is PublicDownloadOutcome.Ok -> {
                            val contrib = tryParseShareManifest(download.value)
                                ?: return@withLock AddCollaboratorOutcome.InvalidLink
                            if (!contrib.isContribution || contrib.targetManifestFileId != out.manifestFileId) {
                                return@withLock AddCollaboratorOutcome.WrongTarget
                            }
                            val currentOut = sharedDao.sharedOut(out.accountKey, out.itemKind, out.itemUuid) ?: out
                            val existingIds = parseCsv(currentOut.collaboratorManifestIdsCsv)
                            val alreadyAdded = contribId in existingIds
                            val nextIds = (existingIds + contribId).joinToString(",")
                            val upgraded = currentOut.copy(
                                accessMode = SHARED_MODE_READ_WRITE,
                                collaboratorManifestIdsCsv = nextIds,
                            )
                            sharedDao.upsertSharedOut(upgraded)
                            lastUploadedHashByOutKey.remove(Triple(upgraded.accountKey, upgraded.itemKind, upgraded.itemUuid))
                            needsDriveSync = refreshSingleSharedOutLocked(upgraded)
                            AddCollaboratorOutcome.Ok(email = contrib.ownerEmail, alreadyAdded = alreadyAdded)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: DriveException.Offline) {
                    AddCollaboratorOutcome.Offline
                } catch (e: Exception) {
                    AddCollaboratorOutcome.Failed(e.message)
                }
            }
            if (needsDriveSync) runCatching { driveSync()?.syncNow() }
            outcome
        }

    suspend fun removeCollaboratorLink(out: SharedOutEntity, collaboratorManifestId: String) {
        withContext(context) {
            outgoingMutex.withLock {
                val currentOut = sharedDao.sharedOut(out.accountKey, out.itemKind, out.itemUuid) ?: out
                val filtered = parseCsv(currentOut.collaboratorManifestIdsCsv) - collaboratorManifestId
                sharedDao.upsertSharedOut(currentOut.copy(collaboratorManifestIdsCsv = filtered.joinToString(",")))
            }
        }
    }

    private suspend fun shareItemPubliclyLocked(
        itemKind: String,
        itemId: Long,
        accessMode: String,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): Pair<SharePublicOutcome, Boolean> {
        val target = resolveLocalShareTarget(itemKind, itemId) ?: return SharePublicOutcome.ItemNotFound to false
        if (target.isEncrypted) return SharePublicOutcome.EncryptedNotSupported to false
        if (target.isInSharedWithMeSpace) return SharePublicOutcome.ItemNotFound to false

        val resolvedAccount = resolveDriveForAccount(target.accountKey) ?: return SharePublicOutcome.NotSignedIn to false
        val (accountKey, targetDrive, accountState) = resolvedAccount
        if (accountState is DriveAccount.MustReconnect) return SharePublicOutcome.MustReconnect to false
        if (accountState !is DriveAccount.SignedIn) return SharePublicOutcome.NotSignedIn to false

        var rootId = findOrEnsureRootId(accountKey, targetDrive)
        if (rootId == null || (accessMode != SHARED_MODE_UNIVERSAL && !hasRootSyncRow(itemKind, target.uuid, accountKey))) {
            onProgress(ShareOperationProgress.SyncingDrive)
            driveSync()?.syncNow()
            rootId = findOrEnsureRootId(accountKey, targetDrive)
        }
        if (rootId == null && accessMode == SHARED_MODE_UNIVERSAL) {
            rootId = targetDrive.createFolder(DRIVE_ROOT_NAME, null, mapOf(DRIVE_KIND to DRIVE_KIND_ROOT)).id
        }
        if (rootId == null || (accessMode != SHARED_MODE_UNIVERSAL && !hasRootSyncRow(itemKind, target.uuid, accountKey))) {
            return SharePublicOutcome.NotSyncedYet to false
        }

        var existing = sharedDao.sharedOut(accountKey, itemKind, target.uuid)
        if (accessMode == SHARED_MODE_UNIVERSAL) {
            if (existing != null && existing.accessMode != SHARED_MODE_UNIVERSAL) {
                stopPublicSharingLocked(existing)
                existing = null
            }
            val outcome = shareItemUniversallyLocked(
                accountKey = accountKey,
                targetDrive = targetDrive,
                rootId = rootId,
                itemKind = itemKind,
                itemUuid = target.uuid,
                existing = existing,
                onProgress = onProgress,
            )
            return outcome to false
        }

        if (existing != null && existing.accessMode == SHARED_MODE_UNIVERSAL) {
            stopPublicSharingLocked(existing)
            existing = null
        }

        val effectiveMode = if (existing != null && accessMode == SHARED_MODE_READ_ONLY && existing.accessMode == SHARED_MODE_READ_WRITE) {
            existing.accessMode
        } else {
            accessMode
        }
        var needsDriveSync = false
        if (existing != null && effectiveMode == SHARED_MODE_READ_WRITE) {
            val pulled = pullCollaboratorContributionsLocked(
                out = existing.copy(accessMode = effectiveMode),
                targetDrive = targetDrive,
            )
            needsDriveSync = pulled.needsDriveSync
        }

        val built = buildManifestAndEnsurePermissions(
            accountKey = accountKey,
            targetDrive = targetDrive,
            rootId = rootId,
            itemKind = itemKind,
            itemUuid = target.uuid,
            ownerEmail = accountState.email,
            accessMode = effectiveMode,
            ensureMissingAttachmentsUploaded = true,
            onProgress = onProgress,
        ) ?: return SharePublicOutcome.NotSyncedYet to needsDriveSync

        val json = encodeShareManifest(built.manifest)
        val manifestsFolderId = targetDrive.findShareManifestsFolder(rootId)?.id
            ?: targetDrive.createFolder(
                DRIVE_SHARE_MANIFESTS_NAME,
                rootId,
                mapOf(DRIVE_KIND to DRIVE_KIND_SHARE_MANIFESTS),
            ).id

        val manifestFile = upsertManifestFile(
            targetDrive = targetDrive,
            manifestsFolderId = manifestsFolderId,
            existingFileId = existing?.manifestFileId,
            itemKind = itemKind,
            itemUuid = target.uuid,
            json = json,
        )
        targetDrive.setPublicReaderPermission(manifestFile.id)
        lastReconciledManifestVersionByFileId[manifestFile.id] = manifestVersionStamp(manifestFile)

        val now = clock.now().toEpochMilliseconds()
        val url = noteelusShareUrl(manifestFile.id)
        sharedDao.upsertSharedOut(
            SharedOutEntity(
                accountKey = accountKey,
                itemKind = itemKind,
                itemUuid = target.uuid,
                driveFileId = built.rootDriveFileId,
                manifestFileId = manifestFile.id,
                shareUrl = url,
                sharedAttachmentIdsCsv = built.attachmentFileIds.joinToString(","),
                sharedAtMillis = existing?.sharedAtMillis ?: now,
                accessMode = effectiveMode,
                collaboratorManifestIdsCsv = existing?.collaboratorManifestIdsCsv.orEmpty(),
            )
        )
        lastUploadedHashByOutKey[Triple(accountKey, itemKind, target.uuid)] = built.structuralHash
        revokeUnusedAttachmentPermissions(
            accountKey = accountKey,
            targetDrive = targetDrive,
            previousAttachmentIds = parseCsv(existing?.sharedAttachmentIdsCsv),
            currentAttachmentIds = built.attachmentFileIds.toSet(),
            excludingItemUuid = target.uuid,
            excludingItemKind = itemKind,
        )
        return SharePublicOutcome.Ok(
            manifestFileId = manifestFile.id,
            shareUrl = url,
            alreadyShared = existing != null && existing.manifestFileId == manifestFile.id,
            accessMode = effectiveMode,
        ) to needsDriveSync
    }

    suspend fun stopPublicSharing(itemKind: String, itemId: Long) {
        withContext(context) {
            val resolved = resolveLocalShareTarget(itemKind, itemId) ?: return@withContext
            val out = sharedDao.sharedOut(resolved.accountKey, itemKind, resolved.uuid) ?: return@withContext
            stopPublicSharing(out)
        }
    }

    suspend fun stopPublicSharing(out: SharedOutEntity) {
        withContext(context) {
            outgoingMutex.withLock {
                stopPublicSharingLocked(out)
            }
        }
    }

    private suspend fun stopPublicSharingLocked(out: SharedOutEntity) {
        lastUploadedHashByOutKey.remove(Triple(out.accountKey, out.itemKind, out.itemUuid))
        lastReconciledManifestVersionByFileId.remove(out.manifestFileId)
        val resolvedAccount = resolveDriveForAccount(out.accountKey)
        if (out.accessMode == SHARED_MODE_UNIVERSAL) {
            if (resolvedAccount != null && resolvedAccount.third is DriveAccount.SignedIn) {
                val targetDrive = resolvedAccount.second
                runCatchingIgnoreNotFound { targetDrive.removePublicPermission(out.manifestFileId) }
                runCatchingIgnoreNotFound { targetDrive.delete(out.manifestFileId) }
            }
            sharedDao.deleteSharedOut(out.accountKey, out.itemKind, out.itemUuid)
            return
        }
        if (resolvedAccount != null && resolvedAccount.third is DriveAccount.SignedIn) {
            val targetDrive = resolvedAccount.second
            runCatchingIgnoreNotFound { targetDrive.removePublicPermission(out.manifestFileId) }
            runCatchingIgnoreNotFound { targetDrive.delete(out.manifestFileId) }
            runCatchingIgnoreNotFound { targetDrive.removePublicPermission(out.driveFileId) }
            when (out.itemKind) {
                SHARED_KIND_FOLDER -> {
                    val localFolder = driveDao.allFolders().firstOrNull { it.uuid == out.itemUuid }
                    if (localFolder != null) {
                        sharedDao.allNotesInFolder(localFolder.id).forEach { n ->
                            driveDao.noteSyncRow(n.uuid, out.accountKey)?.let { ns ->
                                runCatchingIgnoreNotFound { targetDrive.removePublicPermission(ns.fileId) }
                            }
                        }
                    }
                }
                SHARED_KIND_CONTAINER -> {
                    val localContainer = driveDao.allContainers().firstOrNull { it.uuid == out.itemUuid }
                    if (localContainer != null) {
                        val folders = sharedDao.allFoldersInContainer(localContainer.id)
                        val folderSyncByUuid = driveDao.folderSyncRows(out.accountKey).associateBy { it.uuid }
                        folders.forEach { f ->
                            folderSyncByUuid[f.uuid]?.let { fs ->
                                runCatchingIgnoreNotFound { targetDrive.removePublicPermission(fs.fileId) }
                            }
                            sharedDao.allNotesInFolder(f.id).forEach { n ->
                                driveDao.noteSyncRow(n.uuid, out.accountKey)?.let { ns ->
                                    runCatchingIgnoreNotFound { targetDrive.removePublicPermission(ns.fileId) }
                                }
                            }
                        }
                        sharedDao.allNotesInContainer(localContainer.id).forEach { n ->
                            driveDao.noteSyncRow(n.uuid, out.accountKey)?.let { ns ->
                                runCatchingIgnoreNotFound { targetDrive.removePublicPermission(ns.fileId) }
                            }
                        }
                    }
                }
            }
            revokeUnusedAttachmentPermissions(
                accountKey = out.accountKey,
                targetDrive = targetDrive,
                previousAttachmentIds = parseCsv(out.sharedAttachmentIdsCsv),
                currentAttachmentIds = emptySet(),
                excludingItemUuid = out.itemUuid,
                excludingItemKind = out.itemKind,
            )
        }
        sharedDao.deleteSharedOut(out.accountKey, out.itemKind, out.itemUuid)
    }

    suspend fun reconcileSharedOutFromDrive() {
        withContext(context) {
            outgoingMutex.withLock {
                reconcileSharedOutFromDriveLocked()
            }
        }
    }

    suspend fun refreshAllSharedOutManifests() {
        withContext(context) {
            var needsDriveSync = false
            outgoingMutex.withLock {
                val newlyDiscovered = reconcileSharedOutFromDriveLocked()
                val allOut = sharedDao.allSharedOut()
                if (allOut.isEmpty()) return@withLock
                for (out in allOut) {
                    val outKey = Triple(out.accountKey, out.itemKind, out.itemUuid)
                    if (outKey in newlyDiscovered &&
                        !(out.accessMode == SHARED_MODE_READ_WRITE && parseCsv(out.collaboratorManifestIdsCsv).isNotEmpty())
                    ) {
                        continue
                    }
                    try {
                        if (refreshSingleSharedOutLocked(out)) needsDriveSync = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Best-effort refresh; retry on next sync.
                    }
                }
            }
            if (needsDriveSync) runCatching { driveSync()?.syncNow() }
        }
    }

    private suspend fun reconcileSharedOutFromDriveLocked(): Set<Triple<String, String, String>> {
        val newlyDiscovered = mutableSetOf<Triple<String, String, String>>()
        for ((accountKey, targetDrive, _) in signedInAccounts()) {
            try {
                newlyDiscovered += reconcileAccountSharedOutLocked(accountKey, targetDrive)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort discovery; keep existing local sharedOut rows intact on network/auth failure.
            }
        }
        return newlyDiscovered
    }

    private data class DiscoveredRemoteShare(
        val entity: SharedOutEntity,
        val modifiedAtMillis: Long,
    )

    private suspend fun reconcileAccountSharedOutLocked(
        accountKey: String,
        targetDrive: DriveClient,
    ): Set<Triple<String, String, String>> {
        val rootId = findOrEnsureRootId(accountKey, targetDrive) ?: return emptySet()
        val exportsRoot = targetDrive.findPublicExportsFolder(rootId)
        val manifestsRoot = targetDrive.findShareManifestsFolder(rootId)
        val exportChildren = exportsRoot?.let { targetDrive.listChildren(it.id) }.orEmpty()
        val manifestChildren = manifestsRoot?.let { targetDrive.listChildren(it.id) }.orEmpty()

        val localForAccount = sharedDao.allSharedOut().filter { it.accountKey == accountKey }
        val localByKey = localForAccount.associateBy { it.itemKind to it.itemUuid }

        val discoveredByKey = mutableMapOf<Pair<String, String>, DiscoveredRemoteShare>()
        val remotePresentKeys = mutableSetOf<Pair<String, String>>()

        // 1. Universal public export folders under Noteelus/Public Shares
        for (child in exportChildren) {
            if (child.appProperties[DRIVE_KIND] != DRIVE_KIND_PUBLIC_EXPORT_FOLDER) continue
            val itemUuid = child.appProperties[DRIVE_UUID]?.takeIf { it.isNotBlank() } ?: continue
            val itemKind = child.appProperties["itemKind"]?.takeIf { it in VALID_SHARED_KINDS }
                ?: resolveLocalItemKindByUuid(itemUuid)
                ?: continue
            val key = itemKind to itemUuid
            remotePresentKeys += key
            if (!isShareableLocalItemPresent(itemKind, itemUuid)) continue

            val existing = localByKey[key]
            val modifiedMs = child.modifiedTime.toEpochMilliseconds()
            val candidate = SharedOutEntity(
                accountKey = accountKey,
                itemKind = itemKind,
                itemUuid = itemUuid,
                driveFileId = child.id,
                manifestFileId = child.id,
                shareUrl = drivePublicFolderUrl(child.id),
                sharedAttachmentIdsCsv = "",
                sharedAtMillis = existing?.sharedAtMillis
                    ?: child.createdTime.toEpochMilliseconds().takeIf { it > 0L }
                    ?: modifiedMs.takeIf { it > 0L }
                    ?: clock.now().toEpochMilliseconds(),
                accessMode = SHARED_MODE_UNIVERSAL,
                collaboratorManifestIdsCsv = "",
            )
            val prev = discoveredByKey[key]
            if (prev == null || modifiedMs >= prev.modifiedAtMillis) {
                discoveredByKey[key] = DiscoveredRemoteShare(candidate, modifiedMs)
            }
        }

        // 2. Noteelus .ntls manifests under Noteelus/Shared (excluding collaborator contrib_* files)
        for (child in manifestChildren) {
            if (child.appProperties[DRIVE_KIND] != DRIVE_KIND_SHARE_MANIFEST) continue
            val propUuid = child.appProperties[DRIVE_UUID]?.takeIf { it.isNotBlank() } ?: continue
            if (propUuid.startsWith("contrib_")) continue
            val propKind = child.appProperties["itemKind"]?.takeIf { it in VALID_SHARED_KINDS }
                ?: resolveLocalItemKindByUuid(propUuid)

            val versionStamp = manifestVersionStamp(child)
            val existingByProp = propKind?.let { localByKey[it to propUuid] }
            if (existingByProp != null &&
                existingByProp.manifestFileId == child.id &&
                existingByProp.accessMode != SHARED_MODE_UNIVERSAL &&
                lastReconciledManifestVersionByFileId[child.id] == versionStamp
            ) {
                val key = existingByProp.itemKind to existingByProp.itemUuid
                remotePresentKeys += key
                if (isShareableLocalItemPresent(existingByProp.itemKind, existingByProp.itemUuid)) {
                    val modifiedMs = child.modifiedTime.toEpochMilliseconds()
                    val prev = discoveredByKey[key]
                    if (prev == null || modifiedMs >= prev.modifiedAtMillis) {
                        discoveredByKey[key] = DiscoveredRemoteShare(existingByProp, modifiedMs)
                    }
                }
                continue
            }

            val raw = try {
                targetDrive.download(child.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (propKind != null) remotePresentKeys += (propKind to propUuid)
                continue
            }
            val manifest = tryParseShareManifest(raw) ?: continue
            if (manifest.isContribution) continue
            lastReconciledManifestVersionByFileId[child.id] = versionStamp

            val itemKind = manifest.kind
            val itemUuid = manifest.uuid
            val key = itemKind to itemUuid
            remotePresentKeys += key
            if (!isShareableLocalItemPresent(itemKind, itemUuid)) continue

            val existing = localByKey[key]
            val mode = normalizeShareMode(manifest.accessMode).let {
                if (it == SHARED_MODE_UNIVERSAL) SHARED_MODE_READ_ONLY else it
            }
            val rootDriveFileId = resolveRootDriveFileId(accountKey, itemKind, itemUuid, manifest)
                ?: existing?.driveFileId
                ?: ""
            val attachmentIdsCsv = manifest.attachments
                .map { it.driveFileId }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(",")
            val modifiedMs = child.modifiedTime.toEpochMilliseconds()
            val candidate = SharedOutEntity(
                accountKey = accountKey,
                itemKind = itemKind,
                itemUuid = itemUuid,
                driveFileId = rootDriveFileId,
                manifestFileId = child.id,
                shareUrl = noteelusShareUrl(child.id),
                sharedAttachmentIdsCsv = attachmentIdsCsv,
                sharedAtMillis = existing?.sharedAtMillis
                    ?: child.createdTime.toEpochMilliseconds().takeIf { it > 0L }
                    ?: modifiedMs.takeIf { it > 0L }
                    ?: clock.now().toEpochMilliseconds(),
                accessMode = mode,
                collaboratorManifestIdsCsv = existing?.collaboratorManifestIdsCsv.orEmpty(),
            )
            val prev = discoveredByKey[key]
            if (prev == null || modifiedMs >= prev.modifiedAtMillis) {
                discoveredByKey[key] = DiscoveredRemoteShare(candidate, modifiedMs)
            }
        }

        // 3. Upsert newly discovered or remotely updated outgoing shares
        val newlyDiscovered = mutableSetOf<Triple<String, String, String>>()
        for ((key, discovered) in discoveredByKey) {
            val existing = localByKey[key]
            val target = discovered.entity
            val outKey = Triple(accountKey, target.itemKind, target.itemUuid)
            if (existing != target) {
                sharedDao.upsertSharedOut(target)
                if (existing == null) {
                    newlyDiscovered += outKey
                    if (target.accessMode == SHARED_MODE_UNIVERSAL) {
                        val scope = collectUniversalScope(target.itemKind, target.itemUuid)
                        if (scope != null) {
                            val displayNames = buildAttachmentDisplayNames(scope.allNotes)
                            lastUploadedHashByOutKey[outKey] = computeUniversalStructuralHash(
                                target.itemKind,
                                target.itemUuid,
                                scope,
                                displayNames,
                            )
                        }
                    }
                } else if (existing.manifestFileId != target.manifestFileId || existing.accessMode != target.accessMode) {
                    lastUploadedHashByOutKey.remove(outKey)
                }
            }
        }

        // 4. Remove local sharedOut rows that were stopped/deleted on Drive from another device
        for (local in localForAccount) {
            val key = local.itemKind to local.itemUuid
            if (key !in remotePresentKeys) {
                sharedDao.deleteSharedOut(local.accountKey, local.itemKind, local.itemUuid)
                lastUploadedHashByOutKey.remove(Triple(local.accountKey, local.itemKind, local.itemUuid))
                lastReconciledManifestVersionByFileId.remove(local.manifestFileId)
            }
        }

        return newlyDiscovered
    }

    private fun manifestVersionStamp(file: DriveFile): String =
        "${file.version}:${file.modifiedTime.toEpochMilliseconds()}:${file.md5Checksum}"

    private suspend fun resolveLocalItemKindByUuid(uuid: String): String? {
        if (driveDao.allNotes().any { it.uuid == uuid && it.deletedAt == null }) return SHARED_KIND_NOTE
        if (driveDao.allFolders().any { it.uuid == uuid && it.deletedAt == null }) return SHARED_KIND_FOLDER
        if (driveDao.allContainers().any { it.uuid == uuid && it.deletedAt == null }) return SHARED_KIND_CONTAINER
        return null
    }

    private suspend fun resolveRootDriveFileId(
        accountKey: String,
        itemKind: String,
        itemUuid: String,
        manifest: ShareManifest,
    ): String? = when (itemKind) {
        SHARED_KIND_NOTE -> driveDao.noteSyncRow(itemUuid, accountKey)?.fileId
            ?: manifest.notes.firstOrNull { it.uuid == itemUuid }?.driveFileId
            ?: manifest.notes.firstOrNull()?.driveFileId
        SHARED_KIND_FOLDER -> driveDao.folderSyncRows(accountKey).firstOrNull { it.uuid == itemUuid }?.fileId
        SHARED_KIND_CONTAINER -> driveDao.containerSyncRows(accountKey).firstOrNull { it.uuid == itemUuid }?.fileId
        else -> null
    }

    private suspend fun refreshSingleSharedOutLocked(
        out: SharedOutEntity,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): Boolean {
        val resolvedAccount = resolveDriveForAccount(out.accountKey) ?: return false
        val (_, targetDrive, accountState) = resolvedAccount
        if (accountState !is DriveAccount.SignedIn) return false

        val stillValid = isShareableLocalItemPresent(out.itemKind, out.itemUuid)
        if (!stillValid) {
            stopPublicSharingLocked(out)
            return false
        }

        val outKey = Triple(out.accountKey, out.itemKind, out.itemUuid)
        if (out.accessMode == SHARED_MODE_UNIVERSAL) {
            val rootId = findOrEnsureRootId(out.accountKey, targetDrive) ?: return false
            val scope = collectUniversalScope(out.itemKind, out.itemUuid) ?: return false
            val displayNames = buildAttachmentDisplayNames(scope.allNotes)
            val hash = computeUniversalStructuralHash(out.itemKind, out.itemUuid, scope, displayNames)
            if (lastUploadedHashByOutKey[outKey] == hash) return false
            shareItemUniversallyLocked(
                accountKey = out.accountKey,
                targetDrive = targetDrive,
                rootId = rootId,
                itemKind = out.itemKind,
                itemUuid = out.itemUuid,
                existing = out,
                onProgress = onProgress,
            )
            return false
        }

        var needsDriveSync = false
        if (out.accessMode == SHARED_MODE_READ_WRITE) {
            val pulled = pullCollaboratorContributionsLocked(out, targetDrive)
            if (pulled.anyApplied) {
                lastUploadedHashByOutKey.remove(outKey)
            }
            needsDriveSync = pulled.needsDriveSync
        }

        val rootId = findOrEnsureRootId(out.accountKey, targetDrive) ?: return needsDriveSync
        val built = buildManifestAndEnsurePermissions(
            accountKey = out.accountKey,
            targetDrive = targetDrive,
            rootId = rootId,
            itemKind = out.itemKind,
            itemUuid = out.itemUuid,
            ownerEmail = accountState.email,
            accessMode = normalizeShareMode(out.accessMode),
            ensureMissingAttachmentsUploaded = true,
            onProgress = onProgress,
        ) ?: return needsDriveSync

        val currentAttachments = built.attachmentFileIds.toSet()
        val previousAttachments = parseCsv(out.sharedAttachmentIdsCsv)
        if (lastUploadedHashByOutKey[outKey] == built.structuralHash && currentAttachments == previousAttachments) {
            return needsDriveSync
        }

        val json = encodeShareManifest(built.manifest)
        val manifestsFolderId = targetDrive.findShareManifestsFolder(rootId)?.id
            ?: targetDrive.createFolder(
                DRIVE_SHARE_MANIFESTS_NAME,
                rootId,
                mapOf(DRIVE_KIND to DRIVE_KIND_SHARE_MANIFESTS),
            ).id

        val manifestFile = upsertManifestFile(
            targetDrive = targetDrive,
            manifestsFolderId = manifestsFolderId,
            existingFileId = out.manifestFileId,
            itemKind = out.itemKind,
            itemUuid = out.itemUuid,
            json = json,
        )
        targetDrive.setPublicReaderPermission(manifestFile.id)
        lastReconciledManifestVersionByFileId[manifestFile.id] = manifestVersionStamp(manifestFile)
        lastUploadedHashByOutKey[outKey] = built.structuralHash

        sharedDao.upsertSharedOut(
            out.copy(
                driveFileId = built.rootDriveFileId,
                manifestFileId = manifestFile.id,
                shareUrl = noteelusShareUrl(manifestFile.id),
                sharedAttachmentIdsCsv = built.attachmentFileIds.joinToString(","),
            )
        )
        revokeUnusedAttachmentPermissions(
            accountKey = out.accountKey,
            targetDrive = targetDrive,
            previousAttachmentIds = previousAttachments,
            currentAttachmentIds = currentAttachments,
            excludingItemUuid = out.itemUuid,
            excludingItemKind = out.itemKind,
        )
        return needsDriveSync
    }

    private data class PullContribResult(
        val anyApplied: Boolean = false,
        val needsDriveSync: Boolean = false,
    )

    private suspend fun pullCollaboratorContributionsLocked(
        out: SharedOutEntity,
        targetDrive: DriveClient,
    ): PullContribResult {
        val collaboratorIds = parseCsv(out.collaboratorManifestIdsCsv)
        if (collaboratorIds.isEmpty()) return PullContribResult()

        val initialScope = collectSharedOutNoteScope(out)
        if (initialScope.isEmpty()) return PullContribResult()
        val openId = noteRepository.noteEditorSession.editorStateFlow.value.noteId
        if (openId != null && initialScope.values.any { it.id == openId }) {
            noteRepository.noteEditorSession.flush()
        }

        val allowedNotesByUuid = collectSharedOutNoteScope(out)
        if (allowedNotesByUuid.isEmpty()) return PullContribResult()

        val downloader = drive.publicDownloader()
        var anyApplied = false
        var needsDriveSync = false

        for (collabId in collaboratorIds) {
            val download = downloader.downloadText(collabId)
            val contrib = (download as? PublicDownloadOutcome.Ok)?.let { tryParseShareManifest(it.value) } ?: continue
            if (!contrib.isContribution || contrib.targetManifestFileId != out.manifestFileId) continue

            downloadManifestAttachments(contrib.attachments, downloader)

            for (cn in contrib.notes) {
                val inlineContent = cn.inlineContent ?: continue
                val localSnapshot = allowedNotesByUuid[cn.uuid] ?: continue
                val syncRow = driveDao.noteSyncRow(localSnapshot.uuid, out.accountKey)
                val cachedBase = lastPublishedContentByNoteUuid[localSnapshot.uuid]

                var mergedTitleFinal: String? = null
                var mergedContentFinal: String? = null
                var mergedAtFinal = 0L

                val applied = noteRepository.noteEditorSession.holdForDrive {
                    val fresh = sharedDao.noteById(localSnapshot.id)?.takeIf { it.deletedAt == null && it.holdsItsText }
                        ?: return@holdForDrive false
                    val localMd5 = md5Hex(fresh.content)
                    if (cn.contentMd5 == localMd5 && cn.title == fresh.title) return@holdForDrive false

                    val baseText: String? = when {
                        cn.baseContentMd5 == localMd5 -> fresh.content
                        cachedBase != null && md5Hex(cachedBase) == cn.baseContentMd5 -> cachedBase
                        syncRow != null && md5Hex(syncRow.content) == cn.baseContentMd5 -> syncRow.content
                        else -> null
                    }
                    val localUpdatedMs = fresh.updatedInstant.toEpochMilliseconds()
                    val mergedContent = autoMergeSharedNoteText(
                        base = baseText,
                        mine = fresh.content,
                        theirs = inlineContent,
                        mineUpdatedAt = localUpdatedMs,
                        theirsUpdatedAt = cn.updatedAtMillis,
                    )
                    val mergedTitle = if (
                        cn.title.isNotBlank() &&
                        cn.title != fresh.title &&
                        (cn.baseContentMd5 == localMd5 || cn.updatedAtMillis > localUpdatedMs)
                    ) {
                        cn.title
                    } else {
                        fresh.title
                    }
                    if (mergedContent == fresh.content && mergedTitle == fresh.title) return@holdForDrive false

                    if (noteRepository.noteEditorSession.openNoteId == fresh.id && mergedContent != fresh.content) {
                        if (!noteRepository.noteEditorSession.replaceOpenTextAsSaved(fresh.id, fresh.content, mergedContent)) {
                            return@holdForDrive false
                        }
                    }
                    val updatedAt = maxOf(clock.now().toEpochMilliseconds(), cn.updatedAtMillis)
                    sharedDao.updateNoteFromShared(
                        id = fresh.id,
                        title = mergedTitle,
                        content = mergedContent,
                        folderId = fresh.folderId,
                        containerId = fresh.containerId,
                        position = fresh.position,
                        deletedAt = null,
                        updatedAt = updatedAt,
                    )
                    mergedTitleFinal = mergedTitle
                    mergedContentFinal = mergedContent
                    mergedAtFinal = updatedAt
                    true
                }

                if (applied && mergedContentFinal != null && mergedTitleFinal != null) {
                    anyApplied = true
                    lastPublishedContentByNoteUuid[localSnapshot.uuid] = mergedContentFinal!!
                    needsDriveSync = true
                }
            }
        }
        return PullContribResult(anyApplied = anyApplied, needsDriveSync = needsDriveSync)
    }

    private suspend fun collectSharedOutNoteScope(out: SharedOutEntity): Map<String, NoteEntity> {
        val result = linkedMapOf<String, NoteEntity>()
        when (out.itemKind) {
            SHARED_KIND_NOTE -> {
                val noteRow = driveDao.note(out.itemUuid) ?: return emptyMap()
                val note = sharedDao.noteById(noteRow.id)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal }
                if (note != null) result[note.uuid] = note
            }
            SHARED_KIND_FOLDER -> {
                val folder = driveDao.allFolders().firstOrNull { it.uuid == out.itemUuid && it.deletedAt == null } ?: return emptyMap()
                sharedDao.liveNotesInFolder(folder.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .forEach { result[it.uuid] = it }
            }
            SHARED_KIND_CONTAINER -> {
                val container = driveDao.allContainers().firstOrNull { it.uuid == out.itemUuid && it.deletedAt == null && !it.isEncrypted }
                    ?: return emptyMap()
                sharedDao.liveFoldersInContainer(container.id)
                    .filter { it.sealedHead == null && !it.waitsForSeal }
                    .forEach { f ->
                        sharedDao.liveNotesInFolder(f.id)
                            .filter { it.holdsItsText && !it.waitsForSeal }
                            .forEach { result[it.uuid] = it }
                    }
                sharedDao.liveNotesInContainer(container.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .forEach { result[it.uuid] = it }
            }
        }
        return result
    }

    // ---- INCOMING PUBLIC LINKS (« Partagés avec moi », UNAUTHENTICATED) ----

    suspend fun connectSharedLink(
        rawInput: String,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): ConnectSharedOutcome = withContext(context) {
        val fileId = parseDriveFileId(rawInput) ?: return@withContext ConnectSharedOutcome.InvalidLink
        incomingMutex.withLock {
            val existing = sharedDao.sharedLinkByManifestFileId(fileId)
            if (existing != null) {
                return@withLock when (val res = syncSharedLinkLocked(existing.id, onProgress)) {
                    is SyncLinkOutcome.Ok -> ConnectSharedOutcome.Connected(
                        linkId = existing.id,
                        title = res.title,
                        alreadyConnected = true,
                        accessMode = res.accessMode,
                        contributorShareUrl = res.contributorShareUrl,
                    )
                    SyncLinkOutcome.NotFoundOrPrivate -> ConnectSharedOutcome.NotFoundOrPrivate
                    SyncLinkOutcome.Offline -> ConnectSharedOutcome.Offline
                    is SyncLinkOutcome.Failed -> ConnectSharedOutcome.Failed(res.message)
                }
            }

            syncingSharedState.value = true
            try {
                when (val download = drive.publicDownloader().downloadText(fileId)) {
                    PublicDownloadOutcome.NotFoundOrPrivate -> ConnectSharedOutcome.NotFoundOrPrivate
                    PublicDownloadOutcome.Offline -> ConnectSharedOutcome.Offline
                    is PublicDownloadOutcome.Failed -> ConnectSharedOutcome.Failed(download.reason)
                    is PublicDownloadOutcome.Ok -> {
                        val rawText = download.value
                        val manifest = tryParseShareManifest(rawText)
                        if (manifest?.isContribution == true) {
                            return@withLock ConnectSharedOutcome.InvalidLink
                        }
                        val initialTitle = manifest?.title?.ifBlank { null }
                            ?: deriveStandaloneTitle(rawText)
                        val mode = normalizeShareMode(manifest?.accessMode)
                        val newLink = SharedLinkEntity(
                            manifestFileId = fileId,
                            kind = manifest?.kind ?: SHARED_KIND_NOTE,
                            title = initialTitle,
                            ownerEmail = manifest?.ownerEmail,
                            lastSyncedAtMillis = null,
                            accessMode = mode,
                        )
                        val linkId = sharedDao.insertSharedLink(newLink)
                        val savedLink = sharedDao.sharedLinkById(linkId) ?: newLink.copy(id = linkId)
                        val applyResult = try {
                            if (manifest != null) {
                                applyManifestLocked(savedLink, manifest, onProgress)
                            } else {
                                applyStandaloneTextLocked(savedLink, rawText)
                            }
                        } catch (cancelled: CancellationException) {
                            runCatching {
                                sharedDao.sharedLinkById(linkId)?.let { cleanupSharedLinkLocalData(it) }
                                    ?: sharedDao.deleteSharedLink(linkId)
                            }
                            throw cancelled
                        } catch (e: Exception) {
                            runCatching {
                                sharedDao.sharedLinkById(linkId)?.let { cleanupSharedLinkLocalData(it) }
                                    ?: sharedDao.deleteSharedLink(linkId)
                            }
                            return@withLock ConnectSharedOutcome.Failed(e.message)
                        }
                        when (applyResult) {
                            is SyncLinkOutcome.Ok -> ConnectSharedOutcome.Connected(
                                linkId = linkId,
                                title = applyResult.title,
                                accessMode = applyResult.accessMode,
                                contributorShareUrl = applyResult.contributorShareUrl,
                            )
                            SyncLinkOutcome.NotFoundOrPrivate -> {
                                sharedDao.sharedLinkById(linkId)?.let { cleanupSharedLinkLocalData(it) }
                                    ?: sharedDao.deleteSharedLink(linkId)
                                ConnectSharedOutcome.NotFoundOrPrivate
                            }
                            SyncLinkOutcome.Offline -> {
                                sharedDao.sharedLinkById(linkId)?.let { cleanupSharedLinkLocalData(it) }
                                    ?: sharedDao.deleteSharedLink(linkId)
                                ConnectSharedOutcome.Offline
                            }
                            is SyncLinkOutcome.Failed -> {
                                sharedDao.sharedLinkById(linkId)?.let { cleanupSharedLinkLocalData(it) }
                                    ?: sharedDao.deleteSharedLink(linkId)
                                ConnectSharedOutcome.Failed(applyResult.message)
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                ConnectSharedOutcome.Failed(e.message)
            } finally {
                syncingSharedState.value = false
            }
        }
    }

    suspend fun getOrPublishContributorShareUrl(linkId: Long): String? = withContext(context) {
        incomingMutex.withLock {
            val link = sharedDao.sharedLinkById(linkId) ?: return@withLock null
            if (link.accessMode != SHARED_MODE_READ_WRITE) return@withLock null
            val contribId = publishContributionManifestLocked(link) ?: return@withLock null
            contributorShareUrl(contribId)
        }
    }

    suspend fun syncAllSharedLinks() {
        withContext(context) {
            incomingMutex.withLock {
                val links = sharedDao.allSharedLinks()
                if (links.isEmpty()) return@withLock
                syncingSharedState.value = true
                try {
                    for (link in links) {
                        try {
                            syncSharedLinkLocked(link.id)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Keep going for remaining links.
                        }
                    }
                } finally {
                    syncingSharedState.value = false
                }
            }
        }
    }

    suspend fun syncSharedLink(linkId: Long): Boolean = withContext(context) {
        incomingMutex.withLock {
            syncingSharedState.value = true
            try {
                syncSharedLinkLocked(linkId) is SyncLinkOutcome.Ok
            } finally {
                syncingSharedState.value = false
            }
        }
    }

    suspend fun disconnectSharedLink(linkId: Long) {
        withContext(context) {
            incomingMutex.withLock {
                val link = sharedDao.sharedLinkById(linkId) ?: return@withLock
                cleanupSharedLinkLocalData(link)
                val contribId = link.contributorManifestFileId
                if (!contribId.isNullOrBlank() && auth.account.value is DriveAccount.SignedIn) {
                    runCatchingIgnoreNotFound { drive.removePublicPermission(contribId) }
                    runCatchingIgnoreNotFound { drive.delete(contribId) }
                }
                lastPublishedContribHashByLinkId.remove(linkId)
            }
        }
    }

    private suspend fun cleanupSharedLinkLocalData(link: SharedLinkEntity) {
        val linkId = link.id
        val noteIdsToClose = collectLocalNoteIdsForLink(link)
        val openNote = noteRepository.noteEditorSession.editorStateFlow.value
        val openNoteId = openNote.noteId
        if (openNoteId != null && openNoteId in noteIdsToClose) {
            noteRepository.noteEditorSession.leaveOpenNote(openNoteId, openNote.textFieldValue.text)
        }
        val noteUuids = noteIdsToClose.mapNotNull { sharedDao.noteById(it)?.uuid }
        noteUuids.forEach { uuid ->
            runCatching { versionHistory?.deleteForNote(uuid) }
        }
        database.withWriteTransaction {
            sharedDao.remoteItems(linkId).forEach { remote ->
                when (remote.kind) {
                    SHARED_KIND_NOTE -> sharedDao.hardDeleteNote(remote.localId)
                    SHARED_KIND_FOLDER -> {
                        sharedDao.allNotesInFolder(remote.localId).forEach { sharedDao.hardDeleteNote(it.id) }
                        sharedDao.hardDeleteFolder(remote.localId)
                    }
                }
            }
            link.localNoteId?.let { sharedDao.hardDeleteNote(it) }
            link.localFolderId?.let { folderId ->
                sharedDao.allNotesInFolder(folderId).forEach { sharedDao.hardDeleteNote(it.id) }
                sharedDao.hardDeleteFolder(folderId)
            }
            link.localContainerId?.let { containerId ->
                sharedDao.allNotesInContainer(containerId).forEach { sharedDao.hardDeleteNote(it.id) }
                sharedDao.allFoldersInContainer(containerId).forEach { f ->
                    sharedDao.allNotesInFolder(f.id).forEach { sharedDao.hardDeleteNote(it.id) }
                    sharedDao.hardDeleteFolder(f.id)
                }
                sharedDao.hardDeleteContainer(containerId)
            }
            sharedDao.deleteRemoteItemsForLink(linkId)
            sharedDao.deleteSharedLink(linkId)
        }
    }

    suspend fun flushForExit() {
        if (isHeld()) return
        withContext(context) {
            if (outgoingMutex.isLocked) {
                outgoingMutex.withLock {}
            }
            if (incomingMutex.isLocked) {
                incomingMutex.withLock {}
            }
            if (isHeld() || auth.account.value !is DriveAccount.SignedIn) return@withContext
            val rwLinks = sharedDao.allSharedLinks().filter { it.accessMode == SHARED_MODE_READ_WRITE }
            if (rwLinks.isEmpty()) return@withContext
            val openId = noteRepository.noteEditorSession.editorStateFlow.value.noteId
            if (openId != null && rwLinks.any { openId in collectLocalNoteIdsForLink(it) }) {
                noteRepository.noteEditorSession.flush()
            }
            val dirtyLinks = rwLinks.filter { computePendingContributionFingerprint(it) != null }
            if (dirtyLinks.isEmpty()) return@withContext
            incomingMutex.withLock {
                syncingSharedState.value = true
                try {
                    for (link in dirtyLinks) {
                        val fresh = sharedDao.sharedLinkById(link.id) ?: continue
                        if (computePendingContributionFingerprint(fresh) != null) {
                            publishContributionManifestLocked(fresh)
                        }
                    }
                } finally {
                    syncingSharedState.value = false
                }
            }
        }
    }

    private suspend fun computePendingContributionFingerprint(link: SharedLinkEntity): String? {
        if (link.accessMode != SHARED_MODE_READ_WRITE) return null
        val remotes = sharedDao.remoteItems(link.id).filter { it.kind == SHARED_KIND_NOTE }
        val dirtyEntries = mutableListOf<String>()
        for (remote in remotes) {
            val noteUuid = remote.remoteKey.removePrefix("note:")
            val local = sharedDao.noteById(remote.localId)?.takeIf { it.deletedAt == null } ?: continue
            val localMd5 = md5Hex(local.content)
            if (localMd5 != remote.baseContentMd5 || local.title != remote.title) {
                dirtyEntries += "$noteUuid:${local.title}:$localMd5"
            }
        }
        if (dirtyEntries.isEmpty()) return null
        dirtyEntries.sort()
        val hash = md5Hex(dirtyEntries.joinToString("\n"))
        if (link.contributorManifestFileId != null && lastPublishedContribHashByLinkId[link.id] == hash) {
            return null
        }
        return hash
    }

    suspend fun duplicateSharedItemLocally(linkId: Long, targetSpaceId: Long? = null): PasteOutcome =
        withContext(context) {
            val spaceId = resolveTargetSpaceId(targetSpaceId) ?: return@withContext PasteOutcome.TargetGone
            val link = sharedDao.sharedLinkById(linkId) ?: return@withContext PasteOutcome.SourceGone
            when (link.kind) {
                SHARED_KIND_NOTE -> {
                    val noteId = link.localNoteId ?: return@withContext PasteOutcome.SourceGone
                    noteRepository.copyNoteToSpace(noteId, spaceId)
                }
                SHARED_KIND_FOLDER -> {
                    val folderId = link.localFolderId ?: return@withContext PasteOutcome.SourceGone
                    noteRepository.copyFolderToSpace(folderId, spaceId)
                }
                SHARED_KIND_CONTAINER -> {
                    val containerId = link.localContainerId ?: return@withContext PasteOutcome.SourceGone
                    noteRepository.copyContainerToSpace(containerId, spaceId)
                }
                else -> PasteOutcome.SourceGone
            }
        }

    suspend fun duplicateSharedNoteLocally(noteId: Long, targetSpaceId: Long? = null): PasteOutcome =
        withContext(context) {
            val spaceId = resolveTargetSpaceId(targetSpaceId) ?: return@withContext PasteOutcome.TargetGone
            noteRepository.copyNoteToSpace(noteId, spaceId)
        }

    // ---- INTERNAL: INCOMING SYNC HELPERS ----

    private sealed interface SyncLinkOutcome {
        data class Ok(
            val title: String,
            val accessMode: String = SHARED_MODE_READ_ONLY,
            val contributorShareUrl: String? = null,
        ) : SyncLinkOutcome
        data object NotFoundOrPrivate : SyncLinkOutcome
        data object Offline : SyncLinkOutcome
        data class Failed(val message: String?) : SyncLinkOutcome
    }

    private suspend fun syncSharedLinkLocked(
        linkId: Long,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): SyncLinkOutcome {
        val link = sharedDao.sharedLinkById(linkId) ?: return SyncLinkOutcome.Failed(null)
        return when (val download = drive.publicDownloader().downloadText(link.manifestFileId)) {
            PublicDownloadOutcome.NotFoundOrPrivate -> {
                sharedDao.upsertSharedLink(link.copy(lastError = ERR_NOT_FOUND_OR_PRIVATE))
                SyncLinkOutcome.NotFoundOrPrivate
            }
            PublicDownloadOutcome.Offline -> SyncLinkOutcome.Offline
            is PublicDownloadOutcome.Failed -> {
                sharedDao.upsertSharedLink(link.copy(lastError = download.reason))
                SyncLinkOutcome.Failed(download.reason)
            }
            is PublicDownloadOutcome.Ok -> {
                val manifest = tryParseShareManifest(download.value)
                if (manifest != null) {
                    applyManifestLocked(link, manifest, onProgress)
                } else {
                    applyStandaloneTextLocked(link, download.value)
                }
            }
        }
    }

    private suspend fun applyStandaloneTextLocked(link: SharedLinkEntity, text: String): SyncLinkOutcome {
        val now = clock.now().toEpochMilliseconds()
        val spaceId = spaceDao.ensureSharedWithMeSpace(now).id
        val holderFolderId = ensureHolderFolder(link.localFolderId, spaceId, now)
        val title = deriveStandaloneTitle(text)
        val (noteId, _) = upsertMaterializedNote(
            existingNoteId = link.localNoteId,
            title = title,
            content = text,
            folderId = holderFolderId,
            containerId = null,
            position = 0,
            updatedAtMillis = now,
        )
        sharedDao.upsertSharedLink(
            link.copy(
                title = title,
                localFolderId = holderFolderId,
                localNoteId = noteId,
                lastSyncedAtMillis = now,
                lastError = null,
            )
        )
        return SyncLinkOutcome.Ok(title)
    }

    private suspend fun applyManifestLocked(
        link: SharedLinkEntity,
        manifest: ShareManifest,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): SyncLinkOutcome {
        val now = clock.now().toEpochMilliseconds()
        val spaceId = spaceDao.ensureSharedWithMeSpace(now).id
        val downloader = drive.publicDownloader()
        val mode = normalizeShareMode(manifest.accessMode)
        val isReadWrite = mode == SHARED_MODE_READ_WRITE

        if (isReadWrite) {
            val openId = noteRepository.noteEditorSession.editorStateFlow.value.noteId
            if (openId != null && openId in collectLocalNoteIdsForLink(link)) {
                noteRepository.noteEditorSession.flush()
            }
        }

        downloadManifestAttachments(manifest.attachments, downloader, onProgress)

        return when (manifest.kind) {
            SHARED_KIND_NOTE -> {
                val remoteNote = manifest.notes.firstOrNull()
                    ?: return recordLinkError(link, ERR_NOT_FOUND_OR_PRIVATE, SyncLinkOutcome.NotFoundOrPrivate)
                when (val textRes = downloader.downloadText(remoteNote.driveFileId)) {
                    PublicDownloadOutcome.NotFoundOrPrivate ->
                        recordLinkError(link, ERR_NOT_FOUND_OR_PRIVATE, SyncLinkOutcome.NotFoundOrPrivate)
                    PublicDownloadOutcome.Offline -> SyncLinkOutcome.Offline
                    is PublicDownloadOutcome.Failed ->
                        recordLinkError(link, textRes.reason, SyncLinkOutcome.Failed(textRes.reason))
                    is PublicDownloadOutcome.Ok -> {
                        val holderFolderId = ensureHolderFolder(link.localFolderId, spaceId, now)
                        if (link.localFolderId != holderFolderId) {
                            sharedDao.upsertSharedLink(link.copy(localFolderId = holderFolderId))
                        }
                        val remoteTitle = remoteNote.title.ifBlank { manifest.title }
                        val remoteMd5 = remoteNote.contentMd5.ifBlank { md5Hex(textRes.value) }
                        val prevRemote = sharedDao.remoteItem(link.id, remoteNoteKey(remoteNote.uuid))
                        val fallbackUpdatedAt = remoteNote.updatedAtMillis.takeIf { it > 0 } ?: now
                        val (noteId, applied) = upsertMaterializedNote(
                            existingNoteId = link.localNoteId,
                            title = remoteTitle,
                            content = textRes.value,
                            folderId = holderFolderId,
                            containerId = null,
                            position = remoteNote.position,
                            updatedAtMillis = fallbackUpdatedAt,
                            respectOpenEdits = isReadWrite,
                            mergeExisting = if (isReadWrite && prevRemote != null) {
                                { fresh ->
                                    val localMd5 = md5Hex(fresh.content)
                                    val localUpdatedMs = fresh.updatedInstant.toEpochMilliseconds()
                                    val baseText = prevRemote.baseContent.takeIf { it.isNotEmpty() || prevRemote.baseContentMd5 == md5Hex("") }
                                    val mergedContent = autoMergeSharedNoteText(
                                        base = baseText,
                                        mine = fresh.content,
                                        theirs = textRes.value,
                                        mineUpdatedAt = localUpdatedMs,
                                        theirsUpdatedAt = remoteNote.updatedAtMillis,
                                    )
                                    val mergedTitle = if (localMd5 == prevRemote.baseContentMd5 || remoteNote.updatedAtMillis > localUpdatedMs) {
                                        remoteTitle
                                    } else {
                                        fresh.title
                                    }
                                    MergedNoteFields(mergedTitle, mergedContent, fallbackUpdatedAt)
                                }
                            } else null,
                        )
                        if (applied) {
                            sharedDao.upsertRemoteItem(
                                SharedRemoteItemEntity(
                                    sharedLinkId = link.id,
                                    remoteKey = remoteNoteKey(remoteNote.uuid),
                                    kind = SHARED_KIND_NOTE,
                                    localId = noteId,
                                    title = remoteTitle,
                                    revision = remoteNote.revision,
                                    updatedAtMillis = remoteNote.updatedAtMillis,
                                    baseContentMd5 = remoteMd5,
                                    baseContent = textRes.value,
                                )
                            )
                        }
                        val updatedLink = link.copy(
                            title = remoteTitle,
                            ownerEmail = manifest.ownerEmail ?: link.ownerEmail,
                            localFolderId = holderFolderId,
                            localNoteId = noteId,
                            lastSyncedAtMillis = now,
                            lastError = null,
                            accessMode = mode,
                        )
                        sharedDao.upsertSharedLink(updatedLink)
                        val contribId = if (isReadWrite) publishContributionManifestLocked(updatedLink) else null
                        SyncLinkOutcome.Ok(
                            title = remoteTitle,
                            accessMode = mode,
                            contributorShareUrl = contribId?.let(::contributorShareUrl),
                        )
                    }
                }
            }

            SHARED_KIND_FOLDER -> {
                val remoteFolder = manifest.folders.firstOrNull()
                val folderTitle = remoteFolder?.name?.ifBlank { null } ?: manifest.title
                val folderId = upsertMaterializedFolder(
                    existingFolderId = link.localFolderId,
                    name = folderTitle,
                    containerId = null,
                    spaceId = spaceId,
                    position = remoteFolder?.position ?: 0,
                    updatedAtMillis = manifest.updatedAtMillis.takeIf { it > 0 } ?: now,
                )
                if (link.localFolderId != folderId) {
                    sharedDao.upsertSharedLink(link.copy(localFolderId = folderId))
                }
                val syncNotesOutcome = reconcileManifestNotesInPlaces(
                    linkId = link.id,
                    remoteNotes = manifest.notes,
                    placeForNote = { _ -> NotePlaceSpec(folderId = folderId, containerId = null) },
                    downloader = downloader,
                    now = now,
                    isReadWrite = isReadWrite,
                )
                if (syncNotesOutcome == SyncNotesOutcome.Offline) return SyncLinkOutcome.Offline
                val updatedLink = link.copy(
                    title = folderTitle,
                    ownerEmail = manifest.ownerEmail ?: link.ownerEmail,
                    localFolderId = folderId,
                    localNoteId = null,
                    lastSyncedAtMillis = now,
                    lastError = null,
                    accessMode = mode,
                )
                sharedDao.upsertSharedLink(updatedLink)
                val contribId = if (isReadWrite) publishContributionManifestLocked(updatedLink) else null
                SyncLinkOutcome.Ok(
                    title = folderTitle,
                    accessMode = mode,
                    contributorShareUrl = contribId?.let(::contributorShareUrl),
                )
            }

            SHARED_KIND_CONTAINER -> {
                val containerTitle = manifest.title
                val color = ContainerColor.fromWire(manifest.color)
                val containerId = upsertMaterializedContainer(
                    existingContainerId = link.localContainerId,
                    name = containerTitle,
                    color = color,
                    spaceId = spaceId,
                    updatedAtMillis = manifest.updatedAtMillis.takeIf { it > 0 } ?: now,
                )
                if (link.localContainerId != containerId) {
                    sharedDao.upsertSharedLink(link.copy(localContainerId = containerId))
                }

                val existingRemotes = sharedDao.remoteItems(link.id).associateBy { it.remoteKey }
                val folderIdByRemoteUuid = mutableMapOf<String, Long>()
                val keptFolderKeys = mutableSetOf<String>()

                for (remoteFolder in manifest.folders) {
                    val key = remoteFolderKey(remoteFolder.uuid)
                    keptFolderKeys += key
                    val existingFolderId = existingRemotes[key]?.localId
                    val localFolderId = upsertMaterializedFolder(
                        existingFolderId = existingFolderId,
                        name = remoteFolder.name,
                        containerId = containerId,
                        spaceId = spaceId,
                        position = remoteFolder.position,
                        updatedAtMillis = manifest.updatedAtMillis.takeIf { it > 0 } ?: now,
                    )
                    folderIdByRemoteUuid[remoteFolder.uuid] = localFolderId
                    sharedDao.upsertRemoteItem(
                        SharedRemoteItemEntity(
                            sharedLinkId = link.id,
                            remoteKey = key,
                            kind = SHARED_KIND_FOLDER,
                            localId = localFolderId,
                            title = remoteFolder.name,
                            revision = "",
                            updatedAtMillis = manifest.updatedAtMillis,
                        )
                    )
                }

                existingRemotes.values
                    .filter { it.kind == SHARED_KIND_FOLDER && it.remoteKey !in keptFolderKeys }
                    .forEach { gone ->
                        sharedDao.allNotesInFolder(gone.localId).forEach { n ->
                            closeIfOpen(n.id)
                            sharedDao.hardDeleteNote(n.id)
                        }
                        sharedDao.hardDeleteFolder(gone.localId)
                        sharedDao.deleteRemoteItem(link.id, gone.remoteKey)
                    }

                val syncNotesOutcome = reconcileManifestNotesInPlaces(
                    linkId = link.id,
                    remoteNotes = manifest.notes,
                    placeForNote = { rn ->
                        val fId = rn.folderUuid?.let { folderIdByRemoteUuid[it] }
                        if (fId != null) NotePlaceSpec(folderId = fId, containerId = null)
                        else NotePlaceSpec(folderId = null, containerId = containerId)
                    },
                    downloader = downloader,
                    now = now,
                    isReadWrite = isReadWrite,
                )
                if (syncNotesOutcome == SyncNotesOutcome.Offline) return SyncLinkOutcome.Offline

                val updatedLink = link.copy(
                    title = containerTitle,
                    ownerEmail = manifest.ownerEmail ?: link.ownerEmail,
                    localContainerId = containerId,
                    localFolderId = null,
                    localNoteId = null,
                    lastSyncedAtMillis = now,
                    lastError = null,
                    accessMode = mode,
                )
                sharedDao.upsertSharedLink(updatedLink)
                val contribId = if (isReadWrite) publishContributionManifestLocked(updatedLink) else null
                SyncLinkOutcome.Ok(
                    title = containerTitle,
                    accessMode = mode,
                    contributorShareUrl = contribId?.let(::contributorShareUrl),
                )
            }

            else -> recordLinkError(link, ERR_FAILED, SyncLinkOutcome.Failed("Unsupported kind: ${manifest.kind}"))
        }
    }

    private data class NotePlaceSpec(val folderId: Long?, val containerId: Long?)
    private enum class SyncNotesOutcome { Ok, Offline }

    private suspend fun reconcileManifestNotesInPlaces(
        linkId: Long,
        remoteNotes: List<ShareManifestNote>,
        placeForNote: (ShareManifestNote) -> NotePlaceSpec,
        downloader: PublicDriveDownloader,
        now: Long,
        isReadWrite: Boolean = false,
    ): SyncNotesOutcome {
        val existingRemotes = sharedDao.remoteItems(linkId).associateBy { it.remoteKey }
        val keptKeys = mutableSetOf<String>()

        for (rn in remoteNotes) {
            val key = remoteNoteKey(rn.uuid)
            val prev = existingRemotes[key]
            val place = placeForNote(rn)
            val existingLocal = prev?.localId?.let { sharedDao.noteById(it) }

            val textResult = downloader.downloadText(rn.driveFileId)
            when (textResult) {
                PublicDownloadOutcome.Offline -> return SyncNotesOutcome.Offline
                PublicDownloadOutcome.NotFoundOrPrivate -> {
                    if (existingLocal != null) {
                        if (closeIfOpen(existingLocal.id)) {
                            sharedDao.hardDeleteNote(existingLocal.id)
                            sharedDao.deleteRemoteItem(linkId, key)
                        } else {
                            keptKeys += key
                        }
                    } else {
                        sharedDao.deleteRemoteItem(linkId, key)
                    }
                    continue
                }
                is PublicDownloadOutcome.Failed -> {
                    if (existingLocal != null) keptKeys += key
                    continue
                }
                is PublicDownloadOutcome.Ok -> {
                    keptKeys += key
                    val remoteText = textResult.value
                    val remoteMd5 = rn.contentMd5.ifBlank { md5Hex(remoteText) }
                    val fallbackUpdatedAt = rn.updatedAtMillis.takeIf { it > 0 } ?: now
                    val (localId, applied) = upsertMaterializedNote(
                        existingNoteId = existingLocal?.id,
                        title = rn.title,
                        content = remoteText,
                        folderId = place.folderId,
                        containerId = place.containerId,
                        position = rn.position,
                        updatedAtMillis = fallbackUpdatedAt,
                        respectOpenEdits = isReadWrite,
                        mergeExisting = if (isReadWrite && prev != null) {
                            { fresh ->
                                val localMd5 = md5Hex(fresh.content)
                                val localUpdatedMs = fresh.updatedInstant.toEpochMilliseconds()
                                val baseText = prev.baseContent.takeIf { it.isNotEmpty() || prev.baseContentMd5 == md5Hex("") }
                                val mergedContent = autoMergeSharedNoteText(
                                    base = baseText,
                                    mine = fresh.content,
                                    theirs = remoteText,
                                    mineUpdatedAt = localUpdatedMs,
                                    theirsUpdatedAt = rn.updatedAtMillis,
                                )
                                val mergedTitle = if (localMd5 == prev.baseContentMd5 || rn.updatedAtMillis > localUpdatedMs) {
                                    rn.title
                                } else {
                                    fresh.title
                                }
                                val mergedUpdatedAt = if (mergedContent == fresh.content && mergedTitle == fresh.title) {
                                    localUpdatedMs
                                } else {
                                    fallbackUpdatedAt
                                }
                                MergedNoteFields(mergedTitle, mergedContent, mergedUpdatedAt)
                            }
                        } else null,
                    )
                    if (applied) {
                        sharedDao.upsertRemoteItem(
                            SharedRemoteItemEntity(
                                sharedLinkId = linkId,
                                remoteKey = key,
                                kind = SHARED_KIND_NOTE,
                                localId = localId,
                                title = rn.title,
                                revision = rn.revision,
                                updatedAtMillis = rn.updatedAtMillis,
                                baseContentMd5 = remoteMd5,
                                baseContent = remoteText,
                            )
                        )
                    }
                }
            }
        }

        existingRemotes.values
            .filter { it.kind == SHARED_KIND_NOTE && it.remoteKey !in keptKeys }
            .forEach { gone ->
                if (closeIfOpen(gone.localId)) {
                    sharedDao.hardDeleteNote(gone.localId)
                    sharedDao.deleteRemoteItem(linkId, gone.remoteKey)
                }
            }
        return SyncNotesOutcome.Ok
    }

    // Publishes collaborator B's edits for a read_write link onto B's own Google Drive using `drive.file`
    // (`anyone:reader` JSON manifest), returning B's manifest fileId or null when offline / signed out.
    private suspend fun publishContributionManifestLocked(link: SharedLinkEntity): String? {
        val accountState = auth.account.value
        if (accountState !is DriveAccount.SignedIn) return link.contributorManifestFileId
        if (link.accessMode != SHARED_MODE_READ_WRITE) return null

        val openId = noteRepository.noteEditorSession.editorStateFlow.value.noteId
        if (openId != null && openId in collectLocalNoteIdsForLink(link)) {
            noteRepository.noteEditorSession.flush()
        }

        return try {
            val rootId = findOrEnsureRootId("", drive)
                ?: drive.createFolder(DRIVE_ROOT_NAME, null, mapOf(DRIVE_KIND to DRIVE_KIND_ROOT)).id
            val remotes = sharedDao.remoteItems(link.id).filter { it.kind == SHARED_KIND_NOTE }
            val contribNotes = mutableListOf<ShareManifestNote>()
            val usedAttachmentNames = linkedSetOf<String>()

            for (remote in remotes) {
                val noteUuid = remote.remoteKey.removePrefix("note:")
                val local = sharedDao.noteById(remote.localId)?.takeIf { it.deletedAt == null } ?: continue
                val localMd5 = md5Hex(local.content)
                if (localMd5 != remote.baseContentMd5 || local.title != remote.title) {
                    contribNotes += ShareManifestNote(
                        uuid = noteUuid,
                        title = local.title,
                        driveFileId = "",
                        updatedAtMillis = local.updatedInstant.toEpochMilliseconds(),
                        position = local.position,
                        contentMd5 = localMd5,
                        baseContentMd5 = remote.baseContentMd5,
                        inlineContent = local.content,
                    )
                    usedAttachmentNames += attachmentNamesOf(local.content)
                }
            }

            val contribAttachments = mutableListOf<ShareManifestAttachment>()
            val localStorage = storage
            if (usedAttachmentNames.isNotEmpty() && localStorage != null) {
                val byName = oldestCopies(drive.listAttachments()).toMutableMap()
                var attachmentsFolderId: String? = null
                for (name in usedAttachmentNames) {
                    var df = byName[name]
                    if (df == null) {
                        val path = "${localStorage.getStoragePath()}/$name"
                        val size = runCatching { localStorage.fileSize(path) }.getOrNull()
                        if (size != null) {
                            val folderId = attachmentsFolderId
                                ?: (drive.findAttachmentsFolder(rootId)?.id
                                    ?: drive.createFolder(
                                        DRIVE_ATTACHMENTS_NAME,
                                        rootId,
                                        mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS),
                                    ).id).also { attachmentsFolderId = it }
                            df = drive.uploadFile(
                                name = name,
                                parentId = folderId,
                                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to name),
                                size = size,
                                mimeType = mimeTypeOf(name),
                            ) { offset, length ->
                                localStorage.readPiece(path, offset, length) ?: error("Attachment disappeared during share")
                            }
                            byName[name] = df
                        }
                    }
                    if (df != null) {
                        drive.setPublicReaderPermission(df.id)
                        contribAttachments += ShareManifestAttachment(storedName = name, driveFileId = df.id)
                    }
                }
            }

            val now = clock.now().toEpochMilliseconds()
            val contribManifest = ShareManifest(
                v = SHARE_MANIFEST_VERSION,
                kind = link.kind,
                uuid = link.manifestFileId,
                title = link.title,
                ownerEmail = accountState.email,
                updatedAtMillis = now,
                notes = contribNotes,
                attachments = contribAttachments,
                accessMode = SHARED_MODE_READ_WRITE,
                isContribution = true,
                targetManifestFileId = link.manifestFileId,
            )
            val json = encodeShareManifest(contribManifest)
            val manifestsFolderId = drive.findShareManifestsFolder(rootId)?.id
                ?: drive.createFolder(
                    DRIVE_SHARE_MANIFESTS_NAME,
                    rootId,
                    mapOf(DRIVE_KIND to DRIVE_KIND_SHARE_MANIFESTS),
                ).id
            val contribKey = "contrib_${link.manifestFileId}"
            val file = upsertManifestFile(
                targetDrive = drive,
                manifestsFolderId = manifestsFolderId,
                existingFileId = link.contributorManifestFileId,
                itemKind = link.kind,
                itemUuid = contribKey,
                json = json,
            )
            drive.setPublicReaderPermission(file.id)
            if (link.contributorManifestFileId != file.id) {
                sharedDao.upsertSharedLink(link.copy(contributorManifestFileId = file.id))
            }
            if (contribNotes.isNotEmpty()) {
                val contribFingerprint = md5Hex(
                    contribNotes.map { "${it.uuid}:${it.title}:${it.contentMd5}" }.sorted().joinToString("\n")
                )
                lastPublishedContribHashByLinkId[link.id] = contribFingerprint
            } else {
                lastPublishedContribHashByLinkId.remove(link.id)
            }
            file.id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            link.contributorManifestFileId
        }
    }

    private suspend fun downloadManifestAttachments(
        attachments: List<ShareManifestAttachment>,
        downloader: PublicDriveDownloader,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ) {
        val mgr = storage ?: return
        val baseDir = mgr.getStoragePath()
        val maxFiles = 200
        val maxFileBytes = 50L * 1024 * 1024
        val maxTotalBytes = 200L * 1024 * 1024
        val safeDriveId = Regex("^[A-Za-z0-9_-]{10,128}$")
        var totalDownloaded = 0L
        val toDownload = attachments.filter { att ->
            if (!STORED_NAME.matches(att.storedName)) return@filter false
            if (!safeDriveId.matches(att.driveFileId.trim())) return@filter false
            val path = "$baseDir/${att.storedName}"
            !runCatching { mgr.fileExists(path) }.getOrDefault(false)
        }.take(maxFiles)
        toDownload.forEachIndexed { index, att ->
            if (totalDownloaded >= maxTotalBytes) return@forEachIndexed
            onProgress(ShareOperationProgress.DownloadingAttachments(current = index + 1, total = toDownload.size))
            try {
                downloader.downloadTo(att.driveFileId) { channel ->
                    val remaining = maxTotalBytes - totalDownloaded
                    val budget = minOf(maxFileBytes, remaining)
                    val path = "$baseDir/${att.storedName}"
                    mgr.saveFileNamed(att.storedName, channel, size = null)
                    val sz = runCatching { mgr.fileSize(path) }.getOrNull() ?: 0L
                    if (sz > budget) {
                        runCatching { mgr.deleteFile(path) }
                    } else {
                        totalDownloaded += sz
                    }
                }
            } catch (_: WrongSizeException) {
                runCatching {
                    downloader.downloadTo(att.driveFileId) { channel ->
                        mgr.saveFileNamed(att.storedName, channel, size = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort attachment download.
            }
        }
    }

    private suspend fun ensureHolderFolder(existingFolderId: Long?, spaceId: Long, now: Long): Long {
        val existing = existingFolderId?.let { sharedDao.folderById(it) }
        if (existing != null) {
            if (existing.deletedAt != null) {
                sharedDao.updateFolderFromShared(existing.id, existing.name, existing.position, null, now)
            }
            return existing.id
        }
        return folderDao.upsert(
            FolderEntity(
                name = SHARED_HOLDER_FOLDER_NAME,
                spaceId = spaceId,
                containerId = null,
                uuid = Uuid.random().toString(),
            )
        )
    }

    private suspend fun upsertMaterializedFolder(
        existingFolderId: Long?,
        name: String,
        containerId: Long?,
        spaceId: Long,
        position: Int,
        updatedAtMillis: Long,
    ): Long {
        val existing = existingFolderId?.let { sharedDao.folderById(it) }
        if (existing != null) {
            if (existing.name == name && existing.position == position && existing.deletedAt == null) {
                return existing.id
            }
            sharedDao.updateFolderFromShared(existing.id, name, position, null, updatedAtMillis)
            return existing.id
        }
        return folderDao.upsert(
            FolderEntity(
                name = name,
                containerId = containerId,
                spaceId = spaceId,
                position = position,
                uuid = Uuid.random().toString(),
            )
        )
    }

    private suspend fun upsertMaterializedContainer(
        existingContainerId: Long?,
        name: String,
        color: ContainerColor,
        spaceId: Long,
        updatedAtMillis: Long,
    ): Long {
        val existing = existingContainerId?.let { sharedDao.containerById(it) }
        if (existing != null) {
            if (existing.name == name && existing.color == color && existing.deletedAt == null) {
                return existing.id
            }
            sharedDao.updateContainerFromShared(existing.id, name, color, null, updatedAtMillis)
            return existing.id
        }
        return containerDao.insert(
            ContainerEntity(
                name = name,
                color = color,
                spaceId = spaceId,
                isEncrypted = false,
                uuid = Uuid.random().toString(),
            )
        )
    }

    private data class MergedNoteFields(
        val title: String,
        val content: String,
        val updatedAtMillis: Long,
    )

    private suspend fun upsertMaterializedNote(
        existingNoteId: Long?,
        title: String,
        content: String,
        folderId: Long?,
        containerId: Long?,
        position: Int,
        updatedAtMillis: Long,
        respectOpenEdits: Boolean = false,
        mergeExisting: ((NoteEntity) -> MergedNoteFields)? = null,
    ): Pair<Long, Boolean> {
        val existing = existingNoteId?.let { sharedDao.noteById(it) }
        if (existing != null) {
            if (respectOpenEdits) {
                val applied = noteRepository.noteEditorSession.holdForDrive {
                    val fresh = sharedDao.noteById(existing.id) ?: return@holdForDrive false
                    val target = mergeExisting?.invoke(fresh) ?: MergedNoteFields(title, content, updatedAtMillis)
                    if (fresh.content == target.content && fresh.title == target.title &&
                        fresh.folderId == folderId && fresh.containerId == containerId &&
                        fresh.position == position && fresh.deletedAt == null
                    ) {
                        return@holdForDrive true
                    }
                    if (noteRepository.noteEditorSession.openNoteId == fresh.id && fresh.content != target.content) {
                        if (!noteRepository.noteEditorSession.replaceOpenTextAsSaved(fresh.id, fresh.content, target.content)) {
                            return@holdForDrive false
                        }
                    }
                    sharedDao.updateNoteFromShared(
                        id = fresh.id,
                        title = target.title,
                        content = target.content,
                        folderId = folderId,
                        containerId = containerId,
                        position = position,
                        deletedAt = null,
                        updatedAt = target.updatedAtMillis,
                    )
                    true
                }
                return existing.id to applied
            }
            val target = mergeExisting?.invoke(existing) ?: MergedNoteFields(title, content, updatedAtMillis)
            if (existing.content == target.content && existing.title == target.title &&
                existing.folderId == folderId && existing.containerId == containerId &&
                existing.position == position && existing.deletedAt == null
            ) {
                return existing.id to true
            }
            val previousContent = existing.content
            sharedDao.updateNoteFromShared(
                id = existing.id,
                title = target.title,
                content = target.content,
                folderId = folderId,
                containerId = containerId,
                position = position,
                deletedAt = null,
                updatedAt = target.updatedAtMillis,
            )
            if (previousContent != target.content) {
                noteRepository.noteEditorSession.replaceOpenTextAsSaved(existing.id, previousContent, target.content)
            }
            return existing.id to true
        }
        val createdId = noteDao.upsert(
            NoteEntity(
                folderId = folderId,
                containerId = containerId,
                title = title,
                content = content,
                position = position,
                uuid = Uuid.random().toString(),
            )
        )
        return createdId to true
    }

    private suspend fun closeIfOpen(noteId: Long): Boolean =
        noteRepository.noteEditorSession.holdForDrive {
            val open = noteRepository.noteEditorSession.editorStateFlow.value
            if (open.noteId != noteId) return@holdForDrive true
            noteRepository.noteEditorSession.leaveOpenNote(noteId, open.textFieldValue.text)
        }

    private suspend fun recordLinkError(
        link: SharedLinkEntity,
        error: String,
        outcome: SyncLinkOutcome,
    ): SyncLinkOutcome {
        sharedDao.upsertSharedLink(link.copy(lastError = error))
        return outcome
    }

    // ---- INTERNAL: OUTGOING HELPERS ----

    private data class ResolvedLocalTarget(
        val uuid: String,
        val accountKey: String,
        val isEncrypted: Boolean,
        val isInSharedWithMeSpace: Boolean,
    )

    private suspend fun resolveLocalShareTarget(itemKind: String, itemId: Long): ResolvedLocalTarget? {
        return when (itemKind) {
            SHARED_KIND_NOTE -> {
                val note = sharedDao.noteById(itemId)?.takeIf { it.deletedAt == null } ?: return null
                val folder = note.folderId?.let { sharedDao.folderById(it) }
                val containerId = note.containerId ?: folder?.containerId
                val container = containerId?.let { sharedDao.containerById(it) }
                val isEncrypted = !note.holdsItsText || note.waitsForSeal || (container?.isEncrypted == true)
                val spaceId = container?.spaceId ?: folder?.spaceId
                val inSharedSpace = note.id in sharedDao.allSharedNoteIds() || isSharedWithMeSpaceId(spaceId)
                ResolvedLocalTarget(
                    uuid = note.uuid,
                    accountKey = resolveAccountKeyForSpaceId(spaceId),
                    isEncrypted = isEncrypted,
                    isInSharedWithMeSpace = inSharedSpace,
                )
            }
            SHARED_KIND_FOLDER -> {
                val folder = sharedDao.folderById(itemId)?.takeIf { it.deletedAt == null } ?: return null
                val container = folder.containerId?.let { sharedDao.containerById(it) }
                val isEncrypted = folder.sealedHead != null || folder.waitsForSeal || (container?.isEncrypted == true)
                val spaceId = container?.spaceId ?: folder.spaceId
                val inSharedSpace = isSharedWithMeSpaceId(spaceId) || sharedDao.allSharedLinks().any { it.localFolderId == folder.id }
                ResolvedLocalTarget(
                    uuid = folder.uuid,
                    accountKey = resolveAccountKeyForSpaceId(spaceId),
                    isEncrypted = isEncrypted,
                    isInSharedWithMeSpace = inSharedSpace,
                )
            }
            SHARED_KIND_CONTAINER -> {
                val container = sharedDao.containerById(itemId)?.takeIf { it.deletedAt == null } ?: return null
                val inSharedSpace = isSharedWithMeSpaceId(container.spaceId) || sharedDao.allSharedLinks().any { it.localContainerId == container.id }
                ResolvedLocalTarget(
                    uuid = container.uuid,
                    accountKey = resolveAccountKeyForSpaceId(container.spaceId),
                    isEncrypted = container.isEncrypted,
                    isInSharedWithMeSpace = inSharedSpace,
                )
            }
            else -> null
        }
    }

    private suspend fun isSharedWithMeSpaceId(spaceId: Long?): Boolean {
        if (spaceId == null) return false
        if (spaceDao.spaceByUuid(SHARED_WITH_ME_SPACE_UUID)?.id == spaceId) return true
        return spaceDao.spaceById(spaceId)?.isLanSpace == true
    }

    private suspend fun resolveAccountKeyForSpaceId(spaceId: Long?): String {
        val space = spaceId?.let { spaceDao.spaceById(it) } ?: return ""
        val email = space.driveAccountEmail?.trim()?.lowercase()?.ifEmpty { null } ?: return ""
        val isSecondary = auth.secondaryAccounts.value.any { it.email.equals(email, ignoreCase = true) }
        return if (isSecondary) email else ""
    }

    private fun signedInAccounts(): List<Triple<String, DriveClient, DriveAccount.SignedIn>> = buildList {
        val primary = auth.account.value
        if (primary is DriveAccount.SignedIn) {
            add(Triple("", drive, primary))
        }
        for (sec in auth.secondaryAccounts.value) {
            val secAccount = sec.account
            if (secAccount is DriveAccount.SignedIn) {
                val secAuth = auth.authForSecondary(sec.email) ?: continue
                add(Triple(sec.email.trim().lowercase(), drive.withAuth(secAuth), secAccount))
            }
        }
    }

    private fun resolveDriveForAccount(accountKey: String): Triple<String, DriveClient, DriveAccount>? {
        if (accountKey.isEmpty()) {
            return Triple("", drive, auth.account.value)
        }
        val sec = auth.secondaryAccounts.value.firstOrNull { it.email.equals(accountKey, ignoreCase = true) }
            ?: return null
        val secAuth = auth.authForSecondary(sec.email) ?: return null
        return Triple(accountKey, drive.withAuth(secAuth), sec.account)
    }

    private suspend fun findOrEnsureRootId(accountKey: String, targetDrive: DriveClient): String? {
        return driveDao.rootFolderId(accountKey) ?: targetDrive.findRoot()?.id
    }

    private suspend fun hasRootSyncRow(itemKind: String, uuid: String, accountKey: String): Boolean {
        return when (itemKind) {
            SHARED_KIND_NOTE -> driveDao.noteSyncRow(uuid, accountKey) != null
            SHARED_KIND_FOLDER -> driveDao.folderSyncRows(accountKey).any { it.uuid == uuid }
            SHARED_KIND_CONTAINER -> driveDao.containerSyncRows(accountKey).any { it.uuid == uuid }
            else -> false
        }
    }

    private suspend fun isShareableLocalItemPresent(itemKind: String, uuid: String): Boolean {
        return when (itemKind) {
            SHARED_KIND_NOTE -> {
                val n = driveDao.allNotes().firstOrNull { it.uuid == uuid } ?: return false
                if (n.deletedAt != null) return false
                val entity = sharedDao.noteById(n.id) ?: return false
                val containerId = entity.containerId ?: entity.folderId?.let { sharedDao.folderById(it)?.containerId }
                val encrypted = !entity.holdsItsText || entity.waitsForSeal ||
                    (containerId?.let { sharedDao.containerById(it)?.isEncrypted } == true)
                !encrypted
            }
            SHARED_KIND_FOLDER -> {
                val f = driveDao.allFolders().firstOrNull { it.uuid == uuid } ?: return false
                if (f.deletedAt != null || f.sealedHead != null || f.waitsForSeal) return false
                val encrypted = f.containerId?.let { sharedDao.containerById(it)?.isEncrypted } == true
                !encrypted
            }
            SHARED_KIND_CONTAINER -> {
                val c = driveDao.allContainers().firstOrNull { it.uuid == uuid } ?: return false
                c.deletedAt == null && !c.isEncrypted
            }
            else -> false
        }
    }

    private data class BuiltManifest(
        val manifest: ShareManifest,
        val rootDriveFileId: String,
        val attachmentFileIds: List<String>,
        val structuralHash: String,
    )

    private suspend fun buildManifestAndEnsurePermissions(
        accountKey: String,
        targetDrive: DriveClient,
        rootId: String,
        itemKind: String,
        itemUuid: String,
        ownerEmail: String?,
        accessMode: String = SHARED_MODE_READ_ONLY,
        ensureMissingAttachmentsUploaded: Boolean,
        onProgress: suspend (ShareOperationProgress) -> Unit = {},
    ): BuiltManifest? {
        val folderSyncByUuid = driveDao.folderSyncRows(accountKey).associateBy { it.uuid }
        val collectedNotes = mutableListOf<Pair<NoteEntity, ShareManifestNote>>()
        val collectedFolders = mutableListOf<ShareManifestFolder>()
        val permissionFileIds = linkedSetOf<String>()

        val title: String
        var containerColorName: String? = null
        val rootDriveFileId: String

        when (itemKind) {
            SHARED_KIND_NOTE -> {
                val sync = driveDao.noteSyncRow(itemUuid, accountKey) ?: return null
                val noteRow = driveDao.note(itemUuid) ?: return null
                val note = sharedDao.noteById(noteRow.id)?.takeIf { it.deletedAt == null && it.holdsItsText } ?: return null
                rootDriveFileId = sync.fileId
                title = note.title
                permissionFileIds += sync.fileId
                collectedNotes += note to ShareManifestNote(
                    uuid = note.uuid,
                    title = note.title,
                    driveFileId = sync.fileId,
                    revision = sync.revision,
                    updatedAtMillis = note.updatedInstant.toEpochMilliseconds(),
                    folderUuid = null,
                    position = note.position,
                    contentMd5 = md5Hex(note.content),
                )
            }

            SHARED_KIND_FOLDER -> {
                val sync = folderSyncByUuid[itemUuid] ?: return null
                val folder = driveDao.allFolders().firstOrNull { it.uuid == itemUuid && it.deletedAt == null } ?: return null
                rootDriveFileId = sync.fileId
                title = folder.name
                permissionFileIds += sync.fileId
                collectedFolders += ShareManifestFolder(
                    uuid = folder.uuid,
                    name = folder.name,
                    position = folder.position,
                )
                sharedDao.liveNotesInFolder(folder.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .forEach { n ->
                        val ns = driveDao.noteSyncRow(n.uuid, accountKey) ?: return@forEach
                        permissionFileIds += ns.fileId
                        collectedNotes += n to ShareManifestNote(
                            uuid = n.uuid,
                            title = n.title,
                            driveFileId = ns.fileId,
                            revision = ns.revision,
                            updatedAtMillis = n.updatedInstant.toEpochMilliseconds(),
                            folderUuid = folder.uuid,
                            position = n.position,
                            contentMd5 = md5Hex(n.content),
                        )
                    }
            }

            SHARED_KIND_CONTAINER -> {
                val sync = driveDao.containerSyncRows(accountKey).firstOrNull { it.uuid == itemUuid } ?: return null
                val container = driveDao.allContainers().firstOrNull { it.uuid == itemUuid && it.deletedAt == null && !it.isEncrypted }
                    ?: return null
                rootDriveFileId = sync.fileId
                title = container.name
                containerColorName = container.color.name
                permissionFileIds += sync.fileId

                val folders = sharedDao.liveFoldersInContainer(container.id)
                    .filter { it.sealedHead == null && !it.waitsForSeal }
                for (f in folders) {
                    val fs = folderSyncByUuid[f.uuid] ?: continue
                    permissionFileIds += fs.fileId
                    collectedFolders += ShareManifestFolder(
                        uuid = f.uuid,
                        name = f.name,
                        position = f.position,
                    )
                    sharedDao.liveNotesInFolder(f.id)
                        .filter { it.holdsItsText && !it.waitsForSeal }
                        .forEach { n ->
                            val ns = driveDao.noteSyncRow(n.uuid, accountKey) ?: return@forEach
                            permissionFileIds += ns.fileId
                            collectedNotes += n to ShareManifestNote(
                                uuid = n.uuid,
                                title = n.title,
                                driveFileId = ns.fileId,
                                revision = ns.revision,
                                updatedAtMillis = n.updatedInstant.toEpochMilliseconds(),
                                folderUuid = f.uuid,
                                position = n.position,
                                contentMd5 = md5Hex(n.content),
                            )
                        }
                }
                sharedDao.liveNotesInContainer(container.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .forEach { n ->
                        val ns = driveDao.noteSyncRow(n.uuid, accountKey) ?: return@forEach
                        permissionFileIds += ns.fileId
                        collectedNotes += n to ShareManifestNote(
                            uuid = n.uuid,
                            title = n.title,
                            driveFileId = ns.fileId,
                            revision = ns.revision,
                            updatedAtMillis = n.updatedInstant.toEpochMilliseconds(),
                            folderUuid = null,
                            position = n.position,
                            contentMd5 = md5Hex(n.content),
                        )
                    }
            }

            else -> return null
        }

        val attachmentNames = collectedNotes.flatMapTo(linkedSetOf()) { (note, _) ->
            attachmentNamesOf(note.content)
        }
        val manifestAttachments = mutableListOf<ShareManifestAttachment>()
        val attachmentFileIds = mutableListOf<String>()
        if (attachmentNames.isNotEmpty()) {
            val byName = oldestCopies(targetDrive.listAttachments()).toMutableMap()
            var attachmentsFolderId: String? = null
            val localStorage = storage
            val localSizesByName = if (ensureMissingAttachmentsUploaded && localStorage != null) {
                attachmentNames.mapNotNull { name ->
                    if (byName[name] != null) return@mapNotNull null
                    val path = "${localStorage.getStoragePath()}/$name"
                    val size = runCatching { localStorage.fileSize(path) }.getOrNull() ?: return@mapNotNull null
                    name to size
                }.toMap()
            } else {
                emptyMap()
            }
            var uploadIndex = 0
            val uploadTotal = localSizesByName.size
            for (name in attachmentNames) {
                var df = byName[name]
                val size = localSizesByName[name]
                if (df == null && size != null && localStorage != null) {
                    uploadIndex++
                    onProgress(ShareOperationProgress.UploadingAttachments(current = uploadIndex, total = uploadTotal))
                    val path = "${localStorage.getStoragePath()}/$name"
                    val folderId = attachmentsFolderId
                        ?: (targetDrive.findAttachmentsFolder(rootId)?.id
                            ?: targetDrive.createFolder(
                                DRIVE_ATTACHMENTS_NAME,
                                rootId,
                                mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS),
                            ).id).also { attachmentsFolderId = it }
                    df = targetDrive.uploadFile(
                        name = name,
                        parentId = folderId,
                        appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to name),
                        size = size,
                        mimeType = mimeTypeOf(name),
                    ) { offset, length ->
                        localStorage.readPiece(path, offset, length) ?: error("Attachment disappeared during share")
                    }
                    byName[name] = df
                }
                if (df != null) {
                    permissionFileIds += df.id
                    attachmentFileIds += df.id
                    manifestAttachments += ShareManifestAttachment(
                        storedName = name,
                        driveFileId = df.id,
                    )
                }
            }
        }

        onProgress(ShareOperationProgress.PublishingLink)
        for (fileId in permissionFileIds) {
            targetDrive.setPublicReaderPermission(fileId)
        }

        collectedNotes.forEach { (note, _) ->
            lastPublishedContentByNoteUuid[note.uuid] = note.content
        }

        val now = clock.now().toEpochMilliseconds()
        val manifestNotes = collectedNotes.map { it.second }
        val manifest = ShareManifest(
            v = SHARE_MANIFEST_VERSION,
            kind = itemKind,
            uuid = itemUuid,
            title = title,
            color = containerColorName,
            ownerEmail = ownerEmail,
            updatedAtMillis = now,
            folders = collectedFolders,
            notes = manifestNotes,
            attachments = manifestAttachments,
            accessMode = normalizeShareMode(accessMode),
        )
        val structuralHash = computeStructuralHash(manifest)
        return BuiltManifest(
            manifest = manifest,
            rootDriveFileId = rootDriveFileId,
            attachmentFileIds = attachmentFileIds,
            structuralHash = structuralHash,
        )
    }

    private data class UniversalScope(
        val title: String,
        val folders: List<Pair<FolderEntity, List<NoteEntity>>>,
        val rootNotes: List<NoteEntity>,
    ) {
        val allNotes: List<NoteEntity>
            get() = folders.flatMap { it.second } + rootNotes
    }

    private suspend fun resolveLocalItemId(itemKind: String, itemUuid: String): Long? = when (itemKind) {
        SHARED_KIND_NOTE -> driveDao.allNotes().firstOrNull { it.uuid == itemUuid && it.deletedAt == null }?.id
        SHARED_KIND_FOLDER -> driveDao.allFolders().firstOrNull { it.uuid == itemUuid && it.deletedAt == null }?.id
        SHARED_KIND_CONTAINER -> driveDao.allContainers().firstOrNull { it.uuid == itemUuid && it.deletedAt == null }?.id
        else -> null
    }

    private suspend fun collectUniversalScope(itemKind: String, itemUuid: String): UniversalScope? {
        return when (itemKind) {
            SHARED_KIND_NOTE -> {
                val noteRow = driveDao.note(itemUuid) ?: return null
                val note = sharedDao.noteById(noteRow.id)?.takeIf { it.deletedAt == null && it.holdsItsText && !it.waitsForSeal }
                    ?: return null
                UniversalScope(
                    title = note.title.ifBlank { "Note" },
                    folders = emptyList(),
                    rootNotes = listOf(note),
                )
            }
            SHARED_KIND_FOLDER -> {
                val folder = driveDao.allFolders().firstOrNull { it.uuid == itemUuid && it.deletedAt == null } ?: return null
                val notes = sharedDao.liveNotesInFolder(folder.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .sortedBy { it.position }
                UniversalScope(
                    title = folder.name.ifBlank { "Folder" },
                    folders = emptyList(),
                    rootNotes = notes,
                )
            }
            SHARED_KIND_CONTAINER -> {
                val container = driveDao.allContainers().firstOrNull { it.uuid == itemUuid && it.deletedAt == null && !it.isEncrypted }
                    ?: return null
                val folderPairs = sharedDao.liveFoldersInContainer(container.id)
                    .filter { it.sealedHead == null && !it.waitsForSeal }
                    .sortedBy { it.position }
                    .map { f ->
                        val notes = sharedDao.liveNotesInFolder(f.id)
                            .filter { it.holdsItsText && !it.waitsForSeal }
                            .sortedBy { it.position }
                        f to notes
                    }
                val rootNotes = sharedDao.liveNotesInContainer(container.id)
                    .filter { it.holdsItsText && !it.waitsForSeal }
                    .sortedBy { it.position }
                UniversalScope(
                    title = container.name.ifBlank { "Container" },
                    folders = folderPairs,
                    rootNotes = rootNotes,
                )
            }
            else -> null
        }
    }

    private suspend fun buildAttachmentDisplayNames(notes: List<NoteEntity>): Map<String, String> {
        val attachmentNames = notes.flatMapTo(linkedSetOf()) { attachmentNamesOf(it.content) }
        if (attachmentNames.isEmpty()) return emptyMap()
        val docFilesByStored = runCatching {
            documentFileDao.getAllDocumentFilesFlow().first()
                .associate { it.filePath.substringAfterLast('/') to it.fileName }
        }.getOrDefault(emptyMap())
        val altByStored = mutableMapOf<String, String>()
        for (note in notes) {
            for (line in note.content.lineSequence()) {
                readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                    if (embed.dest in attachmentNames && embed.alt.isNotBlank() && embed.dest !in altByStored) {
                        altByStored[embed.dest] = embed.alt
                    }
                }
            }
            noteeMapEmbedsIn(note.content).forEach { embed ->
                if (embed.dest in attachmentNames && embed.alt.isNotBlank() && embed.dest !in altByStored) {
                    altByStored[embed.dest] = embed.alt
                }
            }
            noteeTableEmbedsIn(note.content).forEach { embed ->
                if (embed.dest in attachmentNames && embed.alt.isNotBlank() && embed.dest !in altByStored) {
                    altByStored[embed.dest] = embed.alt
                }
            }
        }
        val usedNames = mutableSetOf<String>()
        val result = linkedMapOf<String, String>()
        for (storedName in attachmentNames) {
            val ext = storedName.substringAfterLast('.', "")
            val rawBase = docFilesByStored[storedName]?.takeIf { it.isNotBlank() }
                ?: altByStored[storedName]?.takeIf { it.isNotBlank() }
                ?: "attachment"
            val sanitized = sanitizeUniversalFileName(rawBase, ext)
            var candidate = sanitized
            var suffix = 2
            while (!usedNames.add(candidate.lowercase())) {
                val dot = sanitized.lastIndexOf('.')
                candidate = if (dot > 0) {
                    "${sanitized.take(dot)} ($suffix)${sanitized.substring(dot)}"
                } else {
                    "$sanitized ($suffix)"
                }
                suffix++
            }
            result[storedName] = candidate
        }
        return result
    }

    private suspend fun shareItemUniversallyLocked(
        accountKey: String,
        targetDrive: DriveClient,
        rootId: String,
        itemKind: String,
        itemUuid: String,
        existing: SharedOutEntity?,
        onProgress: suspend (ShareOperationProgress) -> Unit,
    ): SharePublicOutcome {
        val scope = collectUniversalScope(itemKind, itemUuid) ?: return SharePublicOutcome.ItemNotFound
        val displayNames = buildAttachmentDisplayNames(scope.allNotes)
        val exportsRootId = targetDrive.findPublicExportsFolder(rootId)?.id
            ?: targetDrive.createFolder(
                DRIVE_PUBLIC_EXPORTS_NAME,
                rootId,
                mapOf(DRIVE_KIND to DRIVE_KIND_PUBLIC_EXPORT_ROOT),
            ).id

        val folderTitle = sanitizeUniversalFolderName(scope.title)
        var exportFolderId: String? = existing?.manifestFileId?.takeIf { it.isNotBlank() }
        var existingRootChildren: List<DriveFile>? = null
        if (exportFolderId != null) {
            existingRootChildren = try {
                targetDrive.listChildren(exportFolderId)
            } catch (e: DriveException.Http) {
                if (e.status == 404) {
                    exportFolderId = null
                    null
                } else {
                    throw e
                }
            }
        }
        if (exportFolderId == null) {
            val existingRemote = targetDrive.listChildren(exportsRootId).firstOrNull {
                it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_FOLDER &&
                    it.appProperties[DRIVE_UUID] == itemUuid
            }
            if (existingRemote != null) {
                exportFolderId = existingRemote.id
                if (existingRemote.name != folderTitle) {
                    targetDrive.rename(exportFolderId, folderTitle)
                }
                existingRootChildren = targetDrive.listChildren(exportFolderId)
            } else {
                exportFolderId = targetDrive.createFolder(
                    name = folderTitle,
                    parentId = exportsRootId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_PUBLIC_EXPORT_FOLDER,
                        DRIVE_UUID to itemUuid,
                        "itemKind" to itemKind,
                    ),
                ).id
                existingRootChildren = emptyList()
            }
        } else {
            val meta = targetDrive.fileMetadata(exportFolderId)
            if (meta != null && meta.name != folderTitle) {
                targetDrive.rename(exportFolderId, folderTitle)
            }
        }

        val rootChildren = existingRootChildren ?: emptyList()

        // Sync attachments BEFORE Google Docs so each Doc can embed Drive URLs for its attachments
        val keptSubfolderIds = mutableSetOf<String>()
        val hasAttachments = displayNames.isNotEmpty()
        val existingAttSubfolder = rootChildren.firstOrNull {
            it.appProperties[DRIVE_KIND] == DRIVE_KIND_ATTACHMENTS
        }
        val attFolderId: String?
        val existingAttChildren: List<DriveFile>
        if (itemKind == SHARED_KIND_NOTE) {
            attFolderId = if (hasAttachments) exportFolderId else null
            existingAttChildren = rootChildren.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT }
        } else if (hasAttachments) {
            if (existingAttSubfolder != null) {
                attFolderId = existingAttSubfolder.id
                keptSubfolderIds += attFolderId
                existingAttChildren = targetDrive.listChildren(attFolderId)
            } else {
                attFolderId = targetDrive.createFolder(
                    name = DRIVE_ATTACHMENTS_NAME,
                    parentId = exportFolderId,
                    appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS),
                ).id
                keptSubfolderIds += attFolderId
                existingAttChildren = emptyList()
            }
        } else {
            attFolderId = null
            existingAttChildren = emptyList()
        }

        // Sync attachments inside attFolderId and record their shareable Drive URLs
        val attachmentUrls = mutableMapOf<String, String>()
        val byStored = existingAttChildren
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT }
            .associateBy { it.appProperties[DRIVE_STORED_NAME].orEmpty() }
        for (stale in existingAttChildren) {
            val sn = stale.appProperties[DRIVE_STORED_NAME]
            if (stale.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT && (sn == null || sn !in displayNames)) {
                runCatchingIgnoreNotFound { targetDrive.delete(stale.id) }
            }
        }
        if (attFolderId != null && displayNames.isNotEmpty()) {
            val missing = displayNames.keys.filter { it !in byStored }
            val driveAttachmentsByName = if (missing.isNotEmpty()) oldestCopies(targetDrive.listAttachments()) else emptyMap()
            val localStorage = storage
            val toUploadLocally = if (localStorage != null) {
                missing.mapNotNull { sn ->
                    if (driveAttachmentsByName[sn] != null) return@mapNotNull null
                    val path = "${localStorage.getStoragePath()}/$sn"
                    val size = runCatching { localStorage.fileSize(path) }.getOrNull() ?: return@mapNotNull null
                    Triple(sn, path, size)
                }
            } else emptyList()
            var uploadIdx = 0
            val uploadTotal = toUploadLocally.size
            val uploadByStored = toUploadLocally.associateBy { it.first }
            for ((storedName, displayName) in displayNames) {
                val existingAtt = byStored[storedName]
                if (existingAtt != null) {
                    if (existingAtt.name != displayName) {
                        targetDrive.rename(existingAtt.id, displayName)
                    }
                    attachmentUrls[storedName] = drivePublicShareUrl(existingAtt.id)
                    continue
                }
                val onDrive = driveAttachmentsByName[storedName]
                val props = mapOf(
                    DRIVE_KIND to DRIVE_KIND_PUBLIC_EXPORT_ATTACHMENT,
                    DRIVE_STORED_NAME to storedName,
                )
                val syncedFile = if (onDrive != null) {
                    targetDrive.copyFile(
                        fileId = onDrive.id,
                        name = displayName,
                        parentId = attFolderId,
                        appProperties = props,
                    )
                } else {
                    val localInfo = uploadByStored[storedName] ?: continue
                    uploadIdx++
                    onProgress(ShareOperationProgress.UploadingAttachments(current = uploadIdx, total = uploadTotal))
                    targetDrive.uploadFile(
                        name = displayName,
                        parentId = attFolderId,
                        appProperties = props,
                        size = localInfo.third,
                        mimeType = mimeTypeOf(storedName),
                    ) { offset, length ->
                        localStorage!!.readPiece(localInfo.second, offset, length) ?: error("Attachment disappeared during share")
                    }
                }
                attachmentUrls[storedName] = drivePublicShareUrl(syncedFile.id)
            }
        }

        // Sync folders if sharing a container
        val folderIdByUuid = mutableMapOf<String, String>()
        val existingFolderChildren = rootChildren.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_FOLDER }
        for ((folder, notes) in scope.folders) {
            val fTitle = sanitizeUniversalFolderName(folder.name.ifBlank { "Folder" })
            val existingSub = existingFolderChildren.firstOrNull { it.appProperties[DRIVE_UUID] == folder.uuid }
            val subId = if (existingSub != null) {
                if (existingSub.name != fTitle) targetDrive.rename(existingSub.id, fTitle)
                existingSub.id
            } else {
                targetDrive.createFolder(
                    name = fTitle,
                    parentId = exportFolderId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_PUBLIC_EXPORT_FOLDER,
                        DRIVE_UUID to folder.uuid,
                    ),
                ).id
            }
            keptSubfolderIds += subId
            folderIdByUuid[folder.uuid] = subId
            val subChildren = if (existingSub != null) targetDrive.listChildren(subId) else emptyList()
            syncUniversalDocsInFolder(targetDrive, subId, notes, subChildren, displayNames, attachmentUrls)
        }

        // Sync root-level notes (single note, folder notes, or container root notes)
        syncUniversalDocsInFolder(targetDrive, exportFolderId, scope.rootNotes, rootChildren, displayNames, attachmentUrls)

        // Delete stale subfolders no longer in scope
        for (child in rootChildren) {
            val kind = child.appProperties[DRIVE_KIND]
            if ((kind == DRIVE_KIND_PUBLIC_EXPORT_FOLDER || kind == DRIVE_KIND_ATTACHMENTS) && child.id !in keptSubfolderIds) {
                runCatchingIgnoreNotFound { targetDrive.delete(child.id) }
            }
        }

        onProgress(ShareOperationProgress.PublishingLink)
        targetDrive.setPublicReaderPermission(exportFolderId)

        val now = clock.now().toEpochMilliseconds()
        val url = drivePublicFolderUrl(exportFolderId)
        val hash = computeUniversalStructuralHash(itemKind, itemUuid, scope, displayNames)
        sharedDao.upsertSharedOut(
            SharedOutEntity(
                accountKey = accountKey,
                itemKind = itemKind,
                itemUuid = itemUuid,
                driveFileId = exportFolderId,
                manifestFileId = exportFolderId,
                shareUrl = url,
                sharedAttachmentIdsCsv = "",
                sharedAtMillis = existing?.sharedAtMillis ?: now,
                accessMode = SHARED_MODE_UNIVERSAL,
                collaboratorManifestIdsCsv = "",
            )
        )
        lastUploadedHashByOutKey[Triple(accountKey, itemKind, itemUuid)] = hash
        return SharePublicOutcome.Ok(
            manifestFileId = exportFolderId,
            shareUrl = url,
            alreadyShared = existing?.manifestFileId == exportFolderId,
            accessMode = SHARED_MODE_UNIVERSAL,
        )
    }

    private suspend fun syncUniversalDocsInFolder(
        targetDrive: DriveClient,
        parentFolderId: String,
        notes: List<NoteEntity>,
        existingChildren: List<DriveFile>,
        displayNames: Map<String, String>,
        attachmentUrls: Map<String, String>,
    ) {
        val existingDocs = existingChildren
            .filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_DOC }
            .associateBy { it.appProperties[DRIVE_UUID].orEmpty() }
        val currentNoteUuids = notes.mapTo(mutableSetOf()) { it.uuid }
        for (stale in existingChildren) {
            if (stale.appProperties[DRIVE_KIND] == DRIVE_KIND_PUBLIC_EXPORT_DOC) {
                val uuid = stale.appProperties[DRIVE_UUID]
                if (uuid == null || uuid !in currentNoteUuids) {
                    runCatchingIgnoreNotFound { targetDrive.delete(stale.id) }
                }
            }
        }
        for (note in notes) {
            val docTitle = sanitizeUniversalFolderName(note.title.ifBlank { "Untitled" })
            val inlineImages = buildInlineImagesForNote(note.content)
            val linkedOf = buildLinkedNotesLookup(note)
            val html = noteToGoogleDocHtml(
                title = note.title,
                content = note.content,
                attachmentDisplayNames = displayNames,
                attachmentUrls = attachmentUrls,
                inlineImages = inlineImages,
                linkedOf = linkedOf,
            )
            val existingDoc = existingDocs[note.uuid]
            if (existingDoc != null) {
                targetDrive.update(
                    fileId = existingDoc.id,
                    name = docTitle,
                    content = html,
                    trashed = false,
                    mimeType = "text/html",
                    contentMimeType = "text/html",
                    metadataMimeType = GOOGLE_DOC_MIME_TYPE,
                )
            } else {
                targetDrive.createFile(
                    name = docTitle,
                    parentId = parentFolderId,
                    appProperties = mapOf(
                        DRIVE_KIND to DRIVE_KIND_PUBLIC_EXPORT_DOC,
                        DRIVE_UUID to note.uuid,
                    ),
                    content = html,
                    mimeType = GOOGLE_DOC_MIME_TYPE,
                    contentMimeType = "text/html",
                )
            }
        }
    }

    private suspend fun buildInlineImagesForNote(content: String): Map<String, GoogleDocInlineImage> {
        val localStorage = storage ?: return emptyMap()
        val names = attachmentNamesOf(content)
        if (names.isEmpty()) return emptyMap()
        val result = linkedMapOf<String, GoogleDocInlineImage>()
        var totalBytes = 0L
        for (storedName in names) {
            val ext = storedName.substringAfterLast('.', "").lowercase()
            val mimeType = when (ext) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                else -> continue
            }
            val path = "${localStorage.getStoragePath()}/$storedName"
            val size = runCatching { localStorage.fileSize(path) }.getOrNull() ?: continue
            if (size <= 0L || size > MAX_INLINE_IMAGE_BYTES || totalBytes + size > MAX_INLINE_IMAGES_TOTAL_BYTES) {
                continue
            }
            val bytes = runCatching { localStorage.readPiece(path, 0L, size.toInt()) }.getOrNull() ?: continue
            if (bytes.size.toLong() != size || !isValidRasterImage(ext, bytes)) continue
            result[storedName] = GoogleDocInlineImage(mimeType = mimeType, base64 = Base64.encode(bytes))
            totalBytes += size
        }
        return result
    }

    private fun isValidRasterImage(ext: String, bytes: ByteArray): Boolean = when (ext) {
        "png" -> bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        "jpg", "jpeg" -> bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        "gif" -> bytes.size >= 6 &&
            bytes[0] == 0x47.toByte() &&
            bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() &&
            bytes[3] == 0x38.toByte()
        else -> false
    }

    private suspend fun buildLinkedNotesLookup(note: NoteEntity): (NoteeNoteLink) -> NoteeLinked {
        val blocks = parseNoteeBlocksUnprobed(note.content)
        val linkedUuids = noteeLinkedUuidsOf(blocks)
        if (linkedUuids.isEmpty()) return { NoteeLinked.Absent }
        val loadedByUuid = mutableMapOf<String, NoteEntity?>()
        val encryptedByUuid = mutableSetOf<String>()
        for (uuid in linkedUuids) {
            if (uuid == note.uuid) continue
            val noteRow = driveDao.note(uuid) ?: run {
                loadedByUuid[uuid] = null
                continue
            }
            val entity = sharedDao.noteById(noteRow.id)
            if (entity == null) {
                loadedByUuid[uuid] = null
                continue
            }
            val containerId = entity.containerId ?: entity.folderId?.let { sharedDao.folderById(it)?.containerId }
            val encrypted = !entity.holdsItsText || entity.waitsForSeal ||
                (containerId?.let { sharedDao.containerById(it)?.isEncrypted } == true)
            if (encrypted) {
                encryptedByUuid += uuid
            } else {
                loadedByUuid[uuid] = entity
            }
        }
        return { link ->
            when {
                link.uuid == note.uuid -> NoteeLinked.Itself
                link.uuid in encryptedByUuid -> NoteeLinked.Locked
                else -> {
                    val entity = loadedByUuid[link.uuid]
                    if (entity == null) {
                        NoteeLinked.Absent
                    } else {
                        NoteeLinked.Found(
                            noteId = entity.id,
                            title = entity.title,
                            isTrashed = entity.deletedAt != null,
                            values = noteeLinkedValuesOf(parseNoteeBlocksUnprobed(entity.content), link.name),
                        )
                    }
                }
            }
        }
    }

    private fun computeUniversalStructuralHash(
        itemKind: String,
        itemUuid: String,
        scope: UniversalScope,
        displayNames: Map<String, String>,
    ): String = buildString {
        append("U2|").append(itemKind).append('|').append(itemUuid).append('|').append(scope.title).append('|')
        scope.folders.forEach { (f, notes) ->
            append("F:").append(f.uuid).append(':').append(f.name).append(':').append(f.position).append(';')
            notes.forEach { n ->
                append("N:").append(n.uuid).append(':').append(n.title).append(':').append(md5Hex(n.content)).append(';')
            }
        }
        scope.rootNotes.forEach { n ->
            append("R:").append(n.uuid).append(':').append(n.title).append(':').append(md5Hex(n.content)).append(';')
        }
        displayNames.forEach { (k, v) ->
            append("A:").append(k).append('=').append(v).append(';')
        }
    }.hashCode().toString()

    private suspend fun upsertManifestFile(
        targetDrive: DriveClient,
        manifestsFolderId: String,
        existingFileId: String?,
        itemKind: String,
        itemUuid: String,
        json: String,
    ): DriveFile {
        val name = "$itemUuid.ntls"
        val mime = "application/octet-stream"
        if (existingFileId != null) {
            try {
                return targetDrive.update(
                    fileId = existingFileId,
                    name = name,
                    content = json,
                    trashed = false,
                    mimeType = mime,
                )
            } catch (e: DriveException.Http) {
                if (e.status != 404) throw e
            }
        }
        val found = targetDrive.findShareManifest(manifestsFolderId, itemUuid)
        if (found != null) {
            return targetDrive.update(
                fileId = found.id,
                name = name,
                content = json,
                trashed = false,
                mimeType = mime,
            )
        }
        return targetDrive.createFile(
            name = name,
            parentId = manifestsFolderId,
            appProperties = mapOf(
                DRIVE_KIND to DRIVE_KIND_SHARE_MANIFEST,
                DRIVE_UUID to itemUuid,
                "itemKind" to itemKind,
            ),
            content = json,
            mimeType = mime,
        )
    }

    private suspend fun revokeUnusedAttachmentPermissions(
        accountKey: String,
        targetDrive: DriveClient,
        previousAttachmentIds: Set<String>,
        currentAttachmentIds: Set<String>,
        excludingItemUuid: String,
        excludingItemKind: String,
    ) {
        val removed = previousAttachmentIds - currentAttachmentIds
        if (removed.isEmpty()) return
        val stillUsedElsewhere = sharedDao.allSharedOut()
            .filter { !(it.accountKey == accountKey && it.itemKind == excludingItemKind && it.itemUuid == excludingItemUuid) }
            .flatMapTo(mutableSetOf()) { parseCsv(it.sharedAttachmentIdsCsv) }
        for (fileId in removed) {
            if (fileId !in stillUsedElsewhere) {
                runCatchingIgnoreNotFound { targetDrive.removePublicPermission(fileId) }
            }
        }
    }

    private suspend fun resolveTargetSpaceId(targetSpaceId: Long?): Long? {
        if (targetSpaceId != null) return targetSpaceId
        noteRepository.activeSpaceIdFlow.value?.let { activeId ->
            if (spaceDao.spaceById(activeId) != null) return activeId
        }
        return spaceDao.liveSpaces().firstOrNull()?.id
    }

    private suspend fun collectLocalNoteIdsForLink(link: SharedLinkEntity): Set<Long> {
        val ids = mutableSetOf<Long>()
        link.localNoteId?.let { ids += it }
        link.localFolderId?.let { fId -> sharedDao.allNotesInFolder(fId).forEach { ids += it.id } }
        link.localContainerId?.let { cId ->
            sharedDao.allNotesInContainer(cId).forEach { ids += it.id }
            sharedDao.allFoldersInContainer(cId).forEach { f ->
                sharedDao.allNotesInFolder(f.id).forEach { ids += it.id }
            }
        }
        sharedDao.remoteItems(link.id).filter { it.kind == SHARED_KIND_NOTE }.forEach { ids += it.localId }
        return ids
    }

    private fun buildSharedWithMeTree(
        links: List<SharedLinkEntity>,
        containers: List<ContainerEntity>,
        folders: List<FolderEntity>,
        notes: List<NoteEntity>,
    ): SharedWithMeTree {
        if (links.isEmpty()) return SharedWithMeTree()
        val containerById = containers.associateBy { it.id }
        val folderById = folders.associateBy { it.id }
        val foldersByContainer = folders.filter { it.containerId != null }.groupBy { it.containerId!! }
        val notesByFolder = notes.filter { it.folderId != null }.groupBy { it.folderId!! }
        val notesByContainer = notes.filter { it.folderId == null && it.containerId != null }.groupBy { it.containerId!! }

        val entries = links.map { link ->
            when (link.kind) {
                SHARED_KIND_CONTAINER -> {
                    val container = link.localContainerId?.let { containerById[it] }
                    val cFolders = if (container != null) {
                        foldersByContainer[container.id].orEmpty().map { f ->
                            SharedFolderNode(f, notesByFolder[f.id].orEmpty())
                        }
                    } else emptyList()
                    val directNotes = if (container != null) notesByContainer[container.id].orEmpty() else emptyList()
                    SharedLinkEntry(link = link, container = container, folders = cFolders, directNotes = directNotes)
                }
                SHARED_KIND_FOLDER -> {
                    val folder = link.localFolderId?.let { folderById[it] }
                    val fNodes = if (folder != null) {
                        listOf(SharedFolderNode(folder, notesByFolder[folder.id].orEmpty()))
                    } else emptyList()
                    SharedLinkEntry(link = link, folders = fNodes)
                }
                else -> {
                    val direct = link.localNoteId?.let { nId -> notes.firstOrNull { it.id == nId } }
                    SharedLinkEntry(link = link, directNotes = listOfNotNull(direct))
                }
            }
        }
        return SharedWithMeTree(entries)
    }

    private suspend inline fun runCatchingIgnoreNotFound(crossinline block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: DriveException.Http) {
            if (e.status != 404) {
                // Best-effort revocation.
            }
        } catch (_: Exception) {
            // Best-effort revocation.
        }
    }

    companion object {
        const val ERR_NOT_FOUND_OR_PRIVATE = "not_found_or_private"
        const val ERR_FAILED = "failed"
        private const val SHARED_HOLDER_FOLDER_NAME = "__shared_note__"
    }
}

private const val MAX_INLINE_IMAGE_BYTES = 1_500_000L
private const val MAX_INLINE_IMAGES_TOTAL_BYTES = 2_500_000L

private fun normalizeShareMode(mode: String?): String = when (mode) {
    SHARED_MODE_UNIVERSAL -> SHARED_MODE_UNIVERSAL
    SHARED_MODE_READ_WRITE -> SHARED_MODE_READ_WRITE
    else -> SHARED_MODE_READ_ONLY
}

private val VALID_SHARED_KINDS = setOf(
    SHARED_KIND_NOTE,
    SHARED_KIND_FOLDER,
    SHARED_KIND_CONTAINER,
)

private fun sanitizeUniversalFolderName(raw: String): String =
    raw.trim().replace(Regex("[/\\\\]"), "_").ifBlank { "Shared" }.take(120)

private fun sanitizeUniversalFileName(raw: String, expectedExt: String): String {
    val clean = raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "attachment" }.take(100)
    if (expectedExt.isBlank()) return clean
    val hasMatchingExt = clean.substringAfterLast('.', "").equals(expectedExt, ignoreCase = true)
    return if (hasMatchingExt) clean else "$clean.$expectedExt"
}

private fun contributorShareUrl(fileId: String): String = "noteelus://contrib/$fileId"

private fun parseCsv(csv: String?): Set<String> =
    csv.orEmpty().split(',').mapNotNull { it.trim().ifEmpty { null } }.toSet()

private fun remoteFolderKey(uuid: String) = "folder:$uuid"
private fun remoteNoteKey(uuid: String) = "note:$uuid"

private fun deriveStandaloneTitle(rawText: String): String {
    val firstLine = rawText.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return "Note partagée"
    val stripped = firstLine.removePrefix("#").trim()
    return stripped.ifBlank { "Note partagée" }.take(80)
}

private fun computeStructuralHash(manifest: ShareManifest): String {
    val stable = buildString {
        append(manifest.v).append('|')
        append(manifest.kind).append('|')
        append(manifest.accessMode).append('|')
        append(manifest.uuid).append('|')
        append(manifest.title).append('|')
        append(manifest.color.orEmpty()).append('|')
        manifest.folders.forEach { f ->
            append("F:").append(f.uuid).append(':').append(f.name).append(':').append(f.position).append(';')
        }
        manifest.notes.forEach { n ->
            append("N:").append(n.uuid).append(':').append(n.title).append(':').append(n.driveFileId)
                .append(':').append(n.contentMd5).append(':').append(n.folderUuid.orEmpty())
                .append(':').append(n.updatedAtMillis).append(':').append(n.position).append(';')
        }
        manifest.attachments.forEach { a ->
            append("A:").append(a.storedName).append(':').append(a.driveFileId).append(';')
        }
    }
    return stable.hashCode().toString()
}
