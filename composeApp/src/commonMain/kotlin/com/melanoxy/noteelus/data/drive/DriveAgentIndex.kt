package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.database.dao.SyncedNoteRow
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.space.DEFAULT_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.notee.noteeExportedSchemaOf

// Deterministic, read-only workspace map written to `Noteelus/INDEX.md` on Google Drive.
// Sorted strictly by (name.lowercase(), uuid) with no volatile timestamps so every synced device
// generates byte-for-byte identical output and never ping-pongs rewrites.
// Encrypted containers appear ONLY by their already-visible Drive folder name and colour with
// `[encrypted — do not modify]`; nothing inside an encrypted container is ever listed.
internal fun buildAgentIndexMarkdown(
    spaceContext: DriveSpaceContext,
    spaces: List<SpaceEntity>,
    containers: List<ContainerEntity>,
    sealedContainerUuids: Set<String>,
    sealedFolderUuids: Set<String>,
    sealedNoteUuids: Set<String>,
    folders: List<FolderEntity>,
    notes: List<SyncedNoteRow>,
    containerFileIds: Map<String, String>,
    folderFileIds: Map<String, String>,
    noteFileIds: Map<String, String>,
): String = buildString {
    appendLine("# Noteelus — Workspace Index")
    appendLine()
    appendLine("Auto-maintained by Noteelus. Do not edit manually. Read `AGENTS.md` for instructions and `INBOX.md` to create notes.")
    appendLine("- Use `drive_id` to read or update an existing `.md` note directly on Google Drive.")
    appendLine("- Use `uuid` for cross-note links (`::note[Label]{alias=<uuid>}`) or `INBOX.md` updates (pass `md5` as `base_hash` for optimistic concurrency).")
    appendLine("- Encrypted containers are marked `[encrypted — do not modify]`; their contents are intentionally omitted.")
    appendLine()

    val liveContainers = containers.filter { it.deletedAt == null }
    val livePlainFolders = folders.filter {
        it.deletedAt == null && it.uuid !in sealedFolderUuids && it.uuid in folderFileIds
    }
    val livePlainNotes = notes.filter {
        it.deletedAt == null && it.uuid !in sealedNoteUuids && it.uuid in noteFileIds
    }

    val foldersByContainerId = livePlainFolders.filter { it.containerId != null }.groupBy { it.containerId!! }
    val notesByFolderId = livePlainNotes.filter { it.folderId != null }.groupBy { it.folderId!! }
    val directNotesByContainerId = livePlainNotes.filter { it.folderId == null && it.containerId != null }.groupBy { it.containerId!! }

    if (spaceContext.active) {
        val liveSpaces = spaces
            .filter { it.deletedAt == null && it.uuid in spaceContext.spaceFolderIds }
            .sortedWith(compareBy<SpaceEntity>({ it.name.lowercase() }, { it.uuid }))
        val defaultUuid = liveSpaces.firstOrNull { it.uuid == DEFAULT_SPACE_UUID }?.uuid
            ?: liveSpaces.firstOrNull()?.uuid

        if (liveSpaces.isEmpty()) {
            appendLine("*(No synced spaces yet)*")
            return@buildString
        }

        val containersBySpaceId = liveContainers.groupBy { it.spaceId ?: spaceContext.defaultSpaceId }
        val rootFoldersBySpaceId = livePlainFolders.filter { it.containerId == null }.groupBy { it.spaceId ?: spaceContext.defaultSpaceId }

        for (space in liveSpaces) {
            val spaceDriveId = spaceContext.spaceFolderIds[space.uuid] ?: continue
            val defaultTag = if (space.uuid == defaultUuid) " (default)" else ""
            appendLine("## Space: ${cleanIndexLabel(space.name)}$defaultTag | drive_id: $spaceDriveId")
            appendLine()
            val spaceContainers = containersBySpaceId[space.id].orEmpty()
                .sortedWith(compareBy<ContainerEntity>({ it.name.lowercase() }, { it.uuid }))
            val spaceRootFolders = rootFoldersBySpaceId[space.id].orEmpty()
                .sortedWith(compareBy<FolderEntity>({ it.name.lowercase() }, { it.uuid }))

            appendHierarchyBody(
                pathPrefix = space.name,
                containers = spaceContainers,
                rootFolders = spaceRootFolders,
                sealedContainerUuids = sealedContainerUuids,
                foldersByContainerId = foldersByContainerId,
                notesByFolderId = notesByFolderId,
                directNotesByContainerId = directNotesByContainerId,
                containerFileIds = containerFileIds,
                folderFileIds = folderFileIds,
                noteFileIds = noteFileIds,
            )
        }
    } else {
        val sortedContainers = liveContainers.sortedWith(compareBy<ContainerEntity>({ it.name.lowercase() }, { it.uuid }))
        val sortedRootFolders = livePlainFolders.filter { it.containerId == null }
            .sortedWith(compareBy<FolderEntity>({ it.name.lowercase() }, { it.uuid }))

        if (sortedContainers.isEmpty() && sortedRootFolders.isEmpty()) {
            appendLine("*(No synced folders or containers yet)*")
            return@buildString
        }

        appendHierarchyBody(
            pathPrefix = null,
            containers = sortedContainers,
            rootFolders = sortedRootFolders,
            sealedContainerUuids = sealedContainerUuids,
            foldersByContainerId = foldersByContainerId,
            notesByFolderId = notesByFolderId,
            directNotesByContainerId = directNotesByContainerId,
            containerFileIds = containerFileIds,
            folderFileIds = folderFileIds,
            noteFileIds = noteFileIds,
        )
    }
}

private fun StringBuilder.appendHierarchyBody(
    pathPrefix: String?,
    containers: List<ContainerEntity>,
    rootFolders: List<FolderEntity>,
    sealedContainerUuids: Set<String>,
    foldersByContainerId: Map<Long, List<FolderEntity>>,
    notesByFolderId: Map<Long, List<SyncedNoteRow>>,
    directNotesByContainerId: Map<Long, List<SyncedNoteRow>>,
    containerFileIds: Map<String, String>,
    folderFileIds: Map<String, String>,
    noteFileIds: Map<String, String>,
) {
    var wroteAny = false
    for (container in containers) {
        val isEncrypted = container.isEncrypted || container.uuid in sealedContainerUuids
        if (isEncrypted) {
            wroteAny = true
            appendLine("### Container: ${cleanIndexLabel(container.name)} [color: ${container.color.name}] [encrypted — do not modify]")
            appendLine()
            continue
        }
        val containerDriveId = containerFileIds[container.uuid] ?: continue
        wroteAny = true
        val containerPath = joinPath(pathPrefix, container.name)
        appendLine("### Container: ${cleanIndexLabel(container.name)} [color: ${container.color.name}] | drive_id: $containerDriveId")
        val directNotes = directNotesByContainerId[container.id].orEmpty()
            .sortedWith(compareBy<SyncedNoteRow>({ it.title.lowercase() }, { it.uuid }))
        for (note in directNotes) {
            appendNoteLine(note, joinPath(containerPath, noteFileName(note.title)), noteFileIds.getValue(note.uuid))
        }
        val childFolders = foldersByContainerId[container.id].orEmpty()
            .sortedWith(compareBy<FolderEntity>({ it.name.lowercase() }, { it.uuid }))
        if (directNotes.isNotEmpty() && childFolders.isNotEmpty()) appendLine()
        for (folder in childFolders) {
            val folderDriveId = folderFileIds[folder.uuid] ?: continue
            val folderPath = joinPath(containerPath, folder.name)
            appendLine("#### Folder: ${cleanIndexLabel(folder.name)} | drive_id: $folderDriveId")
            val folderNotes = notesByFolderId[folder.id].orEmpty()
                .sortedWith(compareBy<SyncedNoteRow>({ it.title.lowercase() }, { it.uuid }))
            if (folderNotes.isEmpty()) {
                appendLine("- *(empty)*")
            } else {
                for (note in folderNotes) {
                    appendNoteLine(note, joinPath(folderPath, noteFileName(note.title)), noteFileIds.getValue(note.uuid))
                }
            }
            appendLine()
        }
        if (childFolders.isEmpty()) {
            if (directNotes.isEmpty()) appendLine("- *(empty)*")
            appendLine()
        }
    }

    for (folder in rootFolders) {
        val folderDriveId = folderFileIds[folder.uuid] ?: continue
        wroteAny = true
        val folderPath = joinPath(pathPrefix, folder.name)
        appendLine("### Folder: ${cleanIndexLabel(folder.name)} | drive_id: $folderDriveId")
        val folderNotes = notesByFolderId[folder.id].orEmpty()
            .sortedWith(compareBy<SyncedNoteRow>({ it.title.lowercase() }, { it.uuid }))
        if (folderNotes.isEmpty()) {
            appendLine("- *(empty)*")
        } else {
            for (note in folderNotes) {
                appendNoteLine(note, joinPath(folderPath, noteFileName(note.title)), noteFileIds.getValue(note.uuid))
            }
        }
        appendLine()
    }

    if (!wroteAny) {
        appendLine("*(empty)*")
        appendLine()
    }
}

private fun StringBuilder.appendNoteLine(note: SyncedNoteRow, path: String, driveId: String) {
    val schema = noteeExportedSchemaOf(note.content)
    append("- ")
    append(cleanIndexLabel(note.title.ifBlank { "(untitled)" }))
    append(" | path: ")
    append(cleanIndexLabel(path))
    append(" | uuid: ")
    append(note.uuid)
    append(" | drive_id: ")
    append(driveId)
    append(" | md5: ")
    append(md5Hex(note.content))
    if (schema.vars.isNotEmpty()) {
        append(" | vars: ")
        append(schema.vars.joinToString(", "))
    }
    if (schema.tables.isNotEmpty()) {
        append(" | tables: ")
        append(
            schema.tables.joinToString(", ") { table ->
                if (table.columns.isEmpty()) table.name else "${table.name}(${table.columns.joinToString(", ")})"
            }
        )
    }
    appendLine()
}

private fun joinPath(prefix: String?, child: String): String =
    if (prefix.isNullOrEmpty()) child else "$prefix/$child"

private fun cleanIndexLabel(text: String): String =
    text.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace('|', '/').trim()
