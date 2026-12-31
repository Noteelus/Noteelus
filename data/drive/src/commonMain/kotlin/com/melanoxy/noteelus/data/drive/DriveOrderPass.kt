package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.dao.DriveDao
import com.melanoxy.noteelus.core.database.entities.drive.ExplorerOrderSyncEntity
import com.melanoxy.noteelus.core.database.entities.space.syncUuid
import com.melanoxy.noteelus.core.drive.DRIVE_EXPLORER_ORDER_FILE_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_EXPLORER_ORDER
import com.melanoxy.noteelus.core.drive.DRIVE_TRACKED_KINDS
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.changedSinceTheListing
import com.melanoxy.noteelus.core.drive.toRemoteEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val LEGACY_ROOT_KEY = "root"

private val explorerOrderJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

// Per-account manual explorer order manifest stored on Google Drive as `explorer-order.json`.
// Holds UUIDs ONLY (never titles, names, or content), so it safely includes locked encrypted
// containers and their sealed folders/notes without exposing plaintext metadata.
@Serializable
internal data class ExplorerOrderPayload(
    val version: Int = 1,
    val spaces: List<String> = emptyList(),
    val containers: Map<String, List<String>> = emptyMap(),
    val rootFolders: Map<String, List<String>> = emptyMap(),
    val containerFolders: Map<String, List<String>> = emptyMap(),
    val folderNotes: Map<String, List<String>> = emptyMap(),
    val containerNotes: Map<String, List<String>> = emptyMap(),
) {
    fun canonicalize(): ExplorerOrderPayload {
        fun cleanList(list: List<String>): List<String> =
            list.distinct().takeIf { it.size >= 2 }.orEmpty()

        fun cleanMap(map: Map<String, List<String>>): Map<String, List<String>> =
            map.entries
                .mapNotNull { (key, value) ->
                    val cleaned = cleanList(value)
                    if (cleaned.isEmpty()) null else key to cleaned
                }
                .sortedBy { it.first }
                .toMap(LinkedHashMap())

        return ExplorerOrderPayload(
            version = 1,
            spaces = cleanList(spaces),
            containers = cleanMap(containers),
            rootFolders = cleanMap(rootFolders),
            containerFolders = cleanMap(containerFolders),
            folderNotes = cleanMap(folderNotes),
            containerNotes = cleanMap(containerNotes),
        )
    }

    fun isEmpty(): Boolean =
        spaces.isEmpty() &&
            containers.isEmpty() &&
            rootFolders.isEmpty() &&
            containerFolders.isEmpty() &&
            folderNotes.isEmpty() &&
            containerNotes.isEmpty()
}

private fun encodeOrder(payload: ExplorerOrderPayload): String =
    explorerOrderJson.encodeToString(ExplorerOrderPayload.serializer(), payload.canonicalize())

private fun decodeOrder(raw: String?): ExplorerOrderPayload? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        explorerOrderJson.decodeFromString(ExplorerOrderPayload.serializer(), raw)
    }.getOrNull()
}

// 3-way merge of a single sibling UUID list against its last-synced base order.
// `local` holds the live UUIDs in current local (position, id) order.
internal fun mergeOrderList(
    local: List<String>,
    base: List<String>?,
    remote: List<String>?,
): List<String> {
    if (local.size <= 1 || remote == null) return local
    val liveSet = local.toSet()
    val remoteLive = remote.filter { it in liveSet }.distinct()
    val remoteSet = remoteLive.toSet()
    if (base == null) return remoteLive + local.filter { it !in remoteSet }

    val baseLive = base.filter { it in liveSet }.distinct()
    val baseSet = baseLive.toSet()
    val localOnBase = local.filter { it in baseSet }
    val remoteOnBase = remoteLive.filter { it in baseSet }
    val addedLocally = local.filter { it !in baseSet && it !in remoteSet }
    val addedFromRemote = remoteLive.filter { it !in baseSet }
    val localReorderedBase = localOnBase != baseLive
    val remoteReorderedBase = remoteOnBase != baseLive

    return when {
        // Branch 1: only remote changed (or neither changed).
        !localReorderedBase && addedLocally.isEmpty() ->
            remoteLive + local.filter { it !in remoteSet }
        // Branch 2: only local changed.
        !remoteReorderedBase && addedFromRemote.isEmpty() ->
            local
        // Branch 3: remote reordered/added, and local only inserted new items without reordering base.
        !localReorderedBase && addedLocally.isNotEmpty() -> {
            val result = remoteLive.toMutableList()
            for (item in addedLocally) {
                val localIdx = local.indexOf(item)
                val anchor = if (localIdx >= 0) {
                    local.subList(localIdx + 1, local.size).firstOrNull { it in baseSet }
                } else {
                    null
                }
                val insertAt = anchor?.let { result.indexOf(it) } ?: -1
                if (insertAt >= 0) {
                    result.add(insertAt, item)
                } else {
                    result.add(item)
                }
            }
            result
        }
        // Branch 4: both sides reordered existing items -> keep local order.
        else -> local
    }
}

internal class DriveOrderPass(
    private val drive: DriveClient,
    private val dao: DriveDao,
    private val rawDao: DriveDao,
    private val accountKey: String,
    private val cacheMutex: Mutex,
) {
    private class OrderItem(val id: Long, val uuid: String, val position: Int)

    private class LocalGroups(
        val spaces: List<OrderItem>,
        val containers: Map<String, List<OrderItem>>,
        val rootFolders: Map<String, List<OrderItem>>,
        val containerFolders: Map<String, List<OrderItem>>,
        val folderNotes: Map<String, List<OrderItem>>,
        val containerNotes: Map<String, List<OrderItem>>,
    ) {
        fun toPayload(): ExplorerOrderPayload = ExplorerOrderPayload(
            version = 1,
            spaces = spaces.map { it.uuid },
            containers = containers.mapValues { (_, items) -> items.map { it.uuid } },
            rootFolders = rootFolders.mapValues { (_, items) -> items.map { it.uuid } },
            containerFolders = containerFolders.mapValues { (_, items) -> items.map { it.uuid } },
            folderNotes = folderNotes.mapValues { (_, items) -> items.map { it.uuid } },
            containerNotes = containerNotes.mapValues { (_, items) -> items.map { it.uuid } },
        ).canonicalize()
    }

    private suspend fun cacheRemote(file: DriveFile): DriveFile {
        if (file.appProperties[DRIVE_KIND] in DRIVE_TRACKED_KINDS) {
            cacheMutex.withLock {
                dao.upsertRemoteFiles(listOf(file.toRemoteEntity(accountKey)))
            }
        }
        return file
    }

    private fun sortedRootOrderFiles(files: List<DriveFile>, rootId: String): List<DriveFile> =
        files.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_EXPLORER_ORDER && rootId in it.parents && !it.trashed }
            .sortedWith(compareBy<DriveFile> { it.createdTime }.thenBy { it.id })

    private suspend fun readLocalGroups(spacesMode: Boolean, keptOutContainers: Set<String>): LocalGroups {
        val orderComparator = compareBy<OrderItem>({ it.position }, { it.id })
        val liveSpaces = if (spacesMode) {
            rawDao.allSpacesForAccount(accountKey).filter { it.deletedAt == null }
        } else {
            emptyList()
        }
        val spaceSyncUuidById = liveSpaces.associate { it.id to it.syncUuid }
        val defaultSpaceUuid = liveSpaces.firstOrNull()?.syncUuid
        val spaceItems = liveSpaces
            .map { OrderItem(it.id, it.syncUuid, it.position) }
            .sortedWith(orderComparator)

        fun spaceKeyOf(spaceId: Long?): String? =
            if (!spacesMode) LEGACY_ROOT_KEY else (spaceId?.let { spaceSyncUuidById[it] } ?: defaultSpaceUuid)

        val allContainers = dao.allContainers()
        val keptOutContainerIds = allContainers
            .filter { it.uuid in keptOutContainers }
            .mapTo(HashSet()) { it.id }
        val liveContainers = allContainers.filter { it.deletedAt == null && it.uuid !in keptOutContainers }
        val containerUuidById = liveContainers.associate { it.id to it.uuid }

        val containersBySpace = liveContainers
            .mapNotNull { c ->
                val key = spaceKeyOf(c.spaceId) ?: return@mapNotNull null
                key to OrderItem(c.id, c.uuid, c.position)
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, items) -> items.sortedWith(orderComparator) }

        val liveFolders = dao.allFolders().filter {
            it.deletedAt == null && !it.waitsForSeal && (it.containerId == null || it.containerId !in keptOutContainerIds)
        }
        val folderUuidById = liveFolders.associate { it.id to it.uuid }

        val rootFoldersBySpace = liveFolders
            .filter { it.containerId == null }
            .mapNotNull { f ->
                val key = spaceKeyOf(f.spaceId) ?: return@mapNotNull null
                key to OrderItem(f.id, f.uuid, f.position)
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, items) -> items.sortedWith(orderComparator) }

        val containerFolders = liveFolders
            .filter { it.containerId != null }
            .mapNotNull { f ->
                val key = containerUuidById[f.containerId] ?: return@mapNotNull null
                key to OrderItem(f.id, f.uuid, f.position)
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, items) -> items.sortedWith(orderComparator) }

        val liveNotes = dao.allNoteOrderRows().filter {
            it.deletedAt == null && !it.waitsForSeal && (it.containerId == null || it.containerId !in keptOutContainerIds)
        }

        val folderNotes = liveNotes
            .filter { it.folderId != null }
            .mapNotNull { n ->
                val key = folderUuidById[n.folderId] ?: return@mapNotNull null
                key to OrderItem(n.id, n.uuid, n.position)
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, items) -> items.sortedWith(orderComparator) }

        val containerNotes = liveNotes
            .filter { it.folderId == null && it.containerId != null }
            .mapNotNull { n ->
                val key = containerUuidById[n.containerId] ?: return@mapNotNull null
                key to OrderItem(n.id, n.uuid, n.position)
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, items) -> items.sortedWith(orderComparator) }

        return LocalGroups(
            spaces = spaceItems,
            containers = containersBySpace,
            rootFolders = rootFoldersBySpace,
            containerFolders = containerFolders,
            folderNotes = folderNotes,
            containerNotes = containerNotes,
        )
    }

    suspend fun hasChangesToPush(keptOutContainers: Set<String> = emptySet()): Boolean {
        val spacesMode = rawDao.allSpaces().isNotEmpty()
        val localPayload = readLocalGroups(spacesMode, keptOutContainers).toPayload()
        val syncRow = dao.explorerOrderSync()
        return if (syncRow == null) {
            !localPayload.isEmpty()
        } else {
            syncRow.snapshotJson != encodeOrder(localPayload)
        }
    }

    suspend fun sync(
        rootId: String,
        files: List<DriveFile>,
        spaceContext: DriveSpaceContext,
        keptOutContainers: Set<String> = emptySet(),
    ) {
        val localGroups = readLocalGroups(spaceContext.active, keptOutContainers)
        val localPayload = localGroups.toPayload()
        val localJson = encodeOrder(localPayload)
        val allRootFiles = sortedRootOrderFiles(files, rootId)
        val remoteFile = allRootFiles.firstOrNull()
        val duplicateFiles = if (allRootFiles.size > 1) allRootFiles.drop(1) else emptyList()
        val syncRow = dao.explorerOrderSync()

        // Fast paths
        if (remoteFile == null) {
            if (localPayload.isEmpty()) {
                if (syncRow != null) dao.deleteExplorerOrderSync()
                return
            }
            val created = cacheRemote(
                drive.createFile(
                    name = DRIVE_EXPLORER_ORDER_FILE_NAME,
                    parentId = rootId,
                    appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_EXPLORER_ORDER),
                    content = localJson,
                    mimeType = "application/json",
                )
            )
            dao.upsertExplorerOrderSync(
                ExplorerOrderSyncEntity(
                    accountKey = accountKey,
                    fileId = created.id,
                    revision = created.revision,
                    snapshotJson = localJson,
                )
            )
            return
        }

        if (duplicateFiles.isEmpty() && syncRow != null && syncRow.fileId == remoteFile.id && syncRow.revision == remoteFile.revision) {
            if (syncRow.snapshotJson == localJson) return
            if (drive.changedSinceTheListing(remoteFile)) return
            val updated = cacheRemote(
                drive.update(
                    fileId = remoteFile.id,
                    content = localJson,
                    mimeType = "application/json",
                )
            )
            dao.upsertExplorerOrderSync(
                ExplorerOrderSyncEntity(
                    accountKey = accountKey,
                    fileId = updated.id,
                    revision = updated.revision,
                    snapshotJson = localJson,
                )
            )
            return
        }

        // Download & 3-way merge path (when duplicates exist, prefer the newest-modified copy so no reorder is lost)
        val mergeSource = if (duplicateFiles.isNotEmpty()) {
            allRootFiles.maxWithOrNull(compareBy<DriveFile> { it.modifiedTime }.thenBy { it.createdTime }.thenBy { it.id })
                ?: remoteFile
        } else {
            remoteFile
        }
        val remotePayload = decodeOrder(drive.download(mergeSource.id))
            ?: if (mergeSource.id != remoteFile.id) decodeOrder(drive.download(remoteFile.id)) else null
        val basePayload = decodeOrder(syncRow?.snapshotJson)

        val mergedSpaces = mergeOrderList(
            local = localGroups.spaces.map { it.uuid },
            base = basePayload?.spaces?.takeIf { it.isNotEmpty() },
            remote = remotePayload?.spaces,
        )
        val mergedContainers = mergeGroupMap(localGroups.containers, basePayload?.containers, remotePayload?.containers)
        val mergedRootFolders = mergeGroupMap(localGroups.rootFolders, basePayload?.rootFolders, remotePayload?.rootFolders)
        val mergedContainerFolders = mergeGroupMap(localGroups.containerFolders, basePayload?.containerFolders, remotePayload?.containerFolders)
        val mergedFolderNotes = mergeGroupMap(localGroups.folderNotes, basePayload?.folderNotes, remotePayload?.folderNotes)
        val mergedContainerNotes = mergeGroupMap(localGroups.containerNotes, basePayload?.containerNotes, remotePayload?.containerNotes)

        // Apply merged positions locally without modifying updatedInstant or sealed columns.
        if (spaceContext.active) {
            applySpacePositions(localGroups.spaces, mergedSpaces)
        }
        applyGroupPositions(localGroups.containers, mergedContainers) { id, pos -> dao.writeContainerPosition(id, pos) }
        applyGroupPositions(localGroups.rootFolders, mergedRootFolders) { id, pos -> dao.writeFolderPosition(id, pos) }
        applyGroupPositions(localGroups.containerFolders, mergedContainerFolders) { id, pos -> dao.writeFolderPosition(id, pos) }
        applyGroupPositions(localGroups.folderNotes, mergedFolderNotes) { id, pos -> dao.writeNotePosition(id, pos) }
        applyGroupPositions(localGroups.containerNotes, mergedContainerNotes) { id, pos -> dao.writeNotePosition(id, pos) }

        val mergedPayload = ExplorerOrderPayload(
            version = 1,
            spaces = mergedSpaces,
            containers = mergedContainers,
            rootFolders = mergedRootFolders,
            containerFolders = mergedContainerFolders,
            folderNotes = mergedFolderNotes,
            containerNotes = mergedContainerNotes,
        ).canonicalize()
        val mergedJson = encodeOrder(mergedPayload)
        val remoteCanonicalJson = remotePayload?.let(::encodeOrder)

        val mustUpdateCanonical = mergedJson != remoteCanonicalJson || mergeSource.id != remoteFile.id
        if (mustUpdateCanonical) {
            if (drive.changedSinceTheListing(remoteFile)) return
            val updated = cacheRemote(
                drive.update(
                    fileId = remoteFile.id,
                    content = mergedJson,
                    mimeType = "application/json",
                )
            )
            dao.upsertExplorerOrderSync(
                ExplorerOrderSyncEntity(
                    accountKey = accountKey,
                    fileId = updated.id,
                    revision = updated.revision,
                    snapshotJson = mergedJson,
                )
            )
        } else {
            dao.upsertExplorerOrderSync(
                ExplorerOrderSyncEntity(
                    accountKey = accountKey,
                    fileId = remoteFile.id,
                    revision = remoteFile.revision,
                    snapshotJson = mergedJson,
                )
            )
        }

        // Best-effort trash of duplicate explorer-order.json files once the canonical file is up to date.
        for (dup in duplicateFiles) {
            runCatching { cacheRemote(drive.trash(dup.id)) }
        }
    }

    private fun mergeGroupMap(
        localGroups: Map<String, List<OrderItem>>,
        baseMap: Map<String, List<String>>?,
        remoteMap: Map<String, List<String>>?,
    ): Map<String, List<String>> =
        localGroups.mapValues { (key, items) ->
            mergeOrderList(
                local = items.map { it.uuid },
                base = baseMap?.get(key),
                remote = remoteMap?.get(key),
            )
        }

    // Multi-account safe slot-preserving update: only rearranges this account's Space IDs among
    // the slot indices they already occupy in the global live Space list.
    private suspend fun applySpacePositions(localSpaces: List<OrderItem>, mergedUuids: List<String>) {
        if (mergedUuids.size <= 1) return
        val currentUuids = localSpaces.map { it.uuid }
        if (mergedUuids == currentUuids) return
        val idByUuid = localSpaces.associate { it.uuid to it.id }
        val mergedIds = mergedUuids.mapNotNull { idByUuid[it] }
        val mergedIdSet = mergedIds.toSet()

        val globalLive = rawDao.allSpaces()
            .filter { it.deletedAt == null }
            .sortedWith(compareBy({ it.position }, { it.id }))
        val slotIndices = globalLive.indices.filter { globalLive[it].id in mergedIdSet }
        if (slotIndices.size != mergedIds.size) return

        val nextGlobalIds = globalLive.map { it.id }.toMutableList()
        slotIndices.forEachIndexed { idx, slotIndex ->
            nextGlobalIds[slotIndex] = mergedIds[idx]
        }
        nextGlobalIds.forEachIndexed { index, spaceId ->
            rawDao.writeSpacePosition(spaceId, index)
        }
    }

    private suspend fun applyGroupPositions(
        localGroups: Map<String, List<OrderItem>>,
        mergedGroups: Map<String, List<String>>,
        writePosition: suspend (id: Long, position: Int) -> Unit,
    ) {
        for ((key, mergedUuids) in mergedGroups) {
            if (mergedUuids.size <= 1) continue
            val items = localGroups[key] ?: continue
            val currentUuids = items.map { it.uuid }
            val alreadyNormalized = items.withIndex().all { (idx, item) -> item.position == idx }
            if (mergedUuids == currentUuids && alreadyNormalized) continue
            val idByUuid = items.associate { it.uuid to it.id }
            mergedUuids.forEachIndexed { index, uuid ->
                val id = idByUuid[uuid] ?: return@forEachIndexed
                writePosition(id, index)
            }
        }
    }
}
