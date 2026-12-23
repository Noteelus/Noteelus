package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaBoardStatus
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaCalendarEventCacheEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaEventNoteLinkEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaMagnetTemplateEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaPinnedNoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec
import com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaTaskEntity
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.isAStoredName
import com.melanoxy.noteelus.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.common.getString
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_encrypted_note_placeholder

internal class ResolvedNote(
    val noteId: Long?,
    val title: String,
    val isLocked: Boolean,
    val icon: String? = null,
)

internal class HostNoteRecord(
    val noteUuid: String,
    val noteId: Long,
    val spaceId: Long,
    val title: String,
    val icon: String?,
)

internal class IndexedAttachment(
    val storedName: String,
    val extension: String,
    val isSealed: Boolean,
    val containerUuid: String?,
) {
    val legends = LinkedHashSet<String>()
    val hostsByUuid = LinkedHashMap<String, HostNoteRecord>()
}

internal class NotesAndAttachmentsGraph(
    private val byUuid: Map<String, NoteEntity>,
    private val folderById: Map<Long, FolderEntity>,
    private val containerById: Map<Long, ContainerEntity>,
    private val unlockedNotesById: Map<Long, Pair<String, String>>,
    private val docsByLowerName: Map<String, DocumentFileEntity>,
    private val attachmentsByKey: Map<String, IndexedAttachment>,
    private val openContainerUuids: Set<String>,
    val encryptedPlaceholder: String,
) {
    fun resolveNote(uuid: String): ResolvedNote? {
        val note = byUuid[uuid] ?: return null
        val folder = note.folderId?.let { folderById[it] }
        val containerId = folder?.containerId ?: note.containerId
        val container = containerId?.let { containerById[it] }
        if (container?.isKeychain == true) return null
        val isSealed = note.sealedHead != null || container?.isEncrypted == true
        val isLocked = isSealed && container?.uuid !in openContainerUuids
        if (isLocked) {
            return ResolvedNote(noteId = null, title = encryptedPlaceholder, isLocked = true, icon = null)
        }
        val unlocked = if (isSealed) unlockedNotesById[note.id] else null
        val titleSource = unlocked?.first ?: note.title
        val contentSource = unlocked?.second ?: note.content
        val title = titleSource.ifBlank {
            contentSource.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "Note" }
        }
        return ResolvedNote(noteId = note.id, title = title, isLocked = false, icon = note.icon)
    }

    fun resolveAttachment(storedName: String, fallbackLabel: String? = null): AgendaResolvedAttachmentInfo {
        val key = storedName.lowercase()
        val entry = attachmentsByKey[key]
        val docRow = docsByLowerName[key]
        val displayName = docRow?.fileName?.takeIf { it.isNotBlank() }
            ?: entry?.legends?.firstOrNull { it.isNotBlank() }
            ?: fallbackLabel?.takeIf { it.isNotBlank() }
            ?: entry?.storedName
            ?: storedName
        val hosts = entry?.hostsByUuid?.values?.map { host ->
            AgendaLinkedNoteRef(
                noteUuid = host.noteUuid,
                noteId = host.noteId,
                title = host.title,
                icon = host.icon,
            )
        }.orEmpty()
        return AgendaResolvedAttachmentInfo(
            storedName = entry?.storedName ?: storedName,
            displayName = displayName,
            extension = entry?.extension ?: storedName.substringAfterLast('.', "").lowercase(),
            isSealed = entry?.isSealed ?: false,
            containerUuid = entry?.containerUuid,
            hostNotes = hosts,
        )
    }

    fun linkableAttachments(allowedSpaceIds: Set<Long>): List<AgendaLinkableAttachment> {
        return attachmentsByKey.entries.mapNotNull { (key, entry) ->
            val filteredHosts = entry.hostsByUuid.values.filter { it.spaceId in allowedSpaceIds }
            if (filteredHosts.isEmpty()) return@mapNotNull null
            val docRow = docsByLowerName[key]
            val displayName = docRow?.fileName?.takeIf { it.isNotBlank() }
                ?: entry.legends.firstOrNull { it.isNotBlank() }
                ?: entry.storedName
            AgendaLinkableAttachment(
                storedName = entry.storedName,
                displayName = displayName,
                extension = entry.extension,
                spaceId = filteredHosts.first().spaceId,
                isSealed = entry.isSealed,
                containerUuid = entry.containerUuid,
                legends = entry.legends.toList(),
                hostNotes = filteredHosts.map { host ->
                    AgendaLinkableNote(
                        noteId = host.noteId,
                        noteUuid = host.noteUuid,
                        spaceId = host.spaceId,
                        title = host.title,
                    )
                },
            )
        }.sortedBy { it.displayName.lowercase() }
    }
}

internal class AgendaEventsLookup(
    private val byCalAndEventId: Map<String, AgendaResolvedEventInfo>,
    private val byEventId: Map<String, AgendaResolvedEventInfo>,
) {
    fun resolve(calendarId: String?, eventId: String): AgendaResolvedEventInfo? {
        val cleanCal = calendarId?.trim()?.takeIf { it.isNotEmpty() }
        return (cleanCal?.let { byCalAndEventId["$it|$eventId"] }) ?: byEventId[eventId]
    }
}

internal val EmptyAgendaEventsLookup = AgendaEventsLookup(emptyMap(), emptyMap())

internal suspend fun collectUnlockedSealedNotes(
    vault: ContainerVault?,
    containers: List<ContainerEntity>,
    openContainerUuids: Set<String>,
): Map<Long, Pair<String, String>> {
    val targetVault = vault ?: return emptyMap()
    if (openContainerUuids.isEmpty()) return emptyMap()
    val result = mutableMapOf<Long, Pair<String, String>>()
    for (container in containers) {
        if (container.deletedAt != null || container.isKeychain || !container.isEncrypted) continue
        if (container.uuid !in openContainerUuids) continue
        targetVault.liveNotesOf(container)?.forEach { (id, title, content) ->
            result[id] = title to content
        }
    }
    return result
}

internal fun resolveClearNoteTitle(
    note: NoteEntity,
    isSealed: Boolean,
    unlockedNotesById: Map<Long, Pair<String, String>>,
): String? {
    val unlocked = if (isSealed) unlockedNotesById[note.id] else null
    val titleSource = unlocked?.first ?: note.title
    val contentSource = unlocked?.second ?: note.content
    return titleSource.ifBlank { contentSource.lineSequence().firstOrNull()?.trim().orEmpty() }
        .takeIf { it.isNotBlank() }
}

internal suspend fun buildNotesAndAttachmentsGraph(
    vault: ContainerVault?,
    notes: List<NoteEntity>,
    folders: List<FolderEntity>,
    containers: List<ContainerEntity>,
    docFiles: List<DocumentFileEntity>,
    openContainerUuids: Set<String>,
): NotesAndAttachmentsGraph {
    val placeholder = runCatching { getString(Res.string.agenda_encrypted_note_placeholder) }
        .getOrDefault("Note chiffrée")
    val unlockedNotesById = collectUnlockedSealedNotes(vault, containers, openContainerUuids)
    val containerById = containers.associateBy { it.id }
    val folderById = folders.associateBy { it.id }
    val docsByLowerName = docFiles.associateBy {
        it.filePath.substringAfterLast('/').substringAfterLast('\\').lowercase()
    }

    val liveNotesByUuid = mutableMapOf<String, NoteEntity>()
    val attachmentsByKey = linkedMapOf<String, IndexedAttachment>()

    for (note in notes) {
        if (note.deletedAt != null) continue
        liveNotesByUuid[note.uuid] = note
        val folder = note.folderId?.let { folderById[it] }
        val containerId = folder?.containerId ?: note.containerId
        val container = containerId?.let { containerById[it] }
        if (container?.isKeychain == true) continue
        val isSealed = note.sealedHead != null || container?.isEncrypted == true
        if (isSealed && container?.uuid !in openContainerUuids) continue
        val spaceId = container?.spaceId ?: folder?.spaceId ?: continue
        val unlocked = if (isSealed) unlockedNotesById[note.id] else null
        val content = unlocked?.second ?: if (isSealed) continue else note.content
        if ("![" !in content) continue
        val title = (unlocked?.first ?: note.title).ifBlank {
            content.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "Note" }
        }
        val hostRecord = HostNoteRecord(
            noteUuid = note.uuid,
            noteId = note.id,
            spaceId = spaceId,
            title = title,
            icon = note.icon,
        )
        extractStoredEmbeds(content).forEach { (storedDest, alt) ->
            val key = storedDest.lowercase()
            val acc = attachmentsByKey.getOrPut(key) {
                IndexedAttachment(
                    storedName = storedDest,
                    extension = storedDest.substringAfterLast('.', "").lowercase(),
                    isSealed = isSealed,
                    containerUuid = container?.uuid?.takeIf { isSealed },
                )
            }
            val cleanAlt = alt.trim()
            if (cleanAlt.isNotEmpty()) acc.legends += cleanAlt
            if (note.uuid !in acc.hostsByUuid) acc.hostsByUuid[note.uuid] = hostRecord
        }
    }

    return NotesAndAttachmentsGraph(
        byUuid = liveNotesByUuid,
        folderById = folderById,
        containerById = containerById,
        unlockedNotesById = unlockedNotesById,
        docsByLowerName = docsByLowerName,
        attachmentsByKey = attachmentsByKey,
        openContainerUuids = openContainerUuids,
        encryptedPlaceholder = placeholder,
    )
}

private fun extractStoredEmbeds(content: String): List<Pair<String, String>> {
    val found = mutableListOf<Pair<String, String>>()
    for (line in content.lineSequence()) {
        if ("![" !in line) continue
        readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
            if (isAStoredName(embed.dest)) found += embed.dest to embed.alt
        }
    }
    noteeMapEmbedsIn(content).forEach { embed ->
        if (isAStoredName(embed.dest)) found += embed.dest to embed.alt
    }
    noteeTableEmbedsIn(content).forEach { embed ->
        if (isAStoredName(embed.dest)) found += embed.dest to embed.alt
    }
    return found
}

internal fun buildAgendaEventsLookup(
    events: List<AgendaCalendarEventCacheEntity>,
    linksByEventKey: Map<String, AgendaEventNoteLinkEntity>,
    linksBySpaceAndEventId: Map<String, AgendaEventNoteLinkEntity>,
    aliasIdsByCanonical: Map<String, List<String>>,
    graph: NotesAndAttachmentsGraph,
): AgendaEventsLookup {
    if (events.isEmpty()) return EmptyAgendaEventsLookup
    val byCalAndId = linkedMapOf<String, AgendaResolvedEventInfo>()
    val byId = linkedMapOf<String, AgendaResolvedEventInfo>()
    for (ev in events) {
        val dateIso = if (ev.allDay) {
            AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L).toIso()
        } else {
            AgendaDate.fromEpochMillisToLocalDateTime(ev.startEpochMs).date.toIso()
        }
        val link = linksByEventKey["${ev.spaceId}|${ev.calendarId}|${ev.eventId}"]
            ?: linksBySpaceAndEventId["${ev.spaceId}|${ev.eventId}"]
            ?: aliasIdsByCanonical[ev.eventId]
                ?.firstNotNullOfOrNull { aliasId -> linksBySpaceAndEventId["${ev.spaceId}|$aliasId"] }
        val resolvedNote = link?.noteUuid?.let { graph.resolveNote(it) }
        val info = AgendaResolvedEventInfo(
            calendarId = ev.calendarId,
            eventId = ev.eventId,
            title = ev.title,
            dateIso = dateIso,
            startEpochMs = ev.startEpochMs,
            endEpochMs = ev.endEpochMs,
            allDay = ev.allDay,
            colorHex = ev.colorHex,
            eventEntity = ev,
            linkedNoteId = resolvedNote?.noteId,
            linkedNoteTitle = resolvedNote?.title,
            linkedNoteUuid = if (resolvedNote != null) link.noteUuid else null,
            linkedNoteIcon = resolvedNote?.icon,
        )
        byCalAndId["${ev.calendarId}|${ev.eventId}"] = info
        if (ev.eventId !in byId) {
            byId[ev.eventId] = info
        }
    }
    return AgendaEventsLookup(byCalAndId, byId)
}

internal fun AgendaTaskEntity.toResolvedTaskInfo(): AgendaResolvedTaskInfo {
    val status = AgendaBoardStatus.fromWire(boardStatus)
    return AgendaResolvedTaskInfo(
        taskUuid = uuid,
        title = title,
        done = done || status == AgendaBoardStatus.DONE,
        boardStatus = boardStatus,
        dueDateIso = dueDateIso ?: dateIso,
        dateIso = null,
    )
}

internal fun toAgendaTaskView(
    task: AgendaTaskEntity,
    graph: NotesAndAttachmentsGraph,
    eventsLookup: AgendaEventsLookup = EmptyAgendaEventsLookup,
    tasksByUuid: Map<String, AgendaTaskEntity> = emptyMap(),
): AgendaTaskView {
    val resolved = task.linkedNoteUuid?.let { graph.resolveNote(it) }
    val subtasks = AgendaSubtaskCodec.decode(task.subtasksJson)
    val resolvedSubtaskNotesByUuid = buildMap {
        for (subtask in subtasks) {
            val noteUuid = subtask.linkedNoteUuid ?: continue
            if (noteUuid in this) continue
            val subResolved = graph.resolveNote(noteUuid) ?: continue
            put(
                noteUuid,
                AgendaResolvedNoteInfo(
                    noteId = subResolved.noteId,
                    title = subResolved.title,
                    icon = subResolved.icon,
                )
            )
        }
    }
    val resolvedTaskAttachment = task.linkedAttachmentName
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { graph.resolveAttachment(it) }
    val resolvedSubtaskAttachmentsByName = buildMap {
        for (subtask in subtasks) {
            val attName = subtask.linkedAttachmentName?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val key = attName.lowercase()
            if (key in this) continue
            put(key, graph.resolveAttachment(attName, fallbackLabel = subtask.linkedAttachmentLabel))
        }
    }
    val resolvedTaskEvent = task.linkedEventId
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { evId -> eventsLookup.resolve(task.linkedEventCalendarId, evId) }
    val resolvedSubtaskEventsById = buildMap {
        for (subtask in subtasks) {
            val evId = subtask.linkedEventId?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val calId = subtask.linkedEventCalendarId?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedEv = eventsLookup.resolve(calId, evId) ?: continue
            if (calId != null) put("$calId|$evId", resolvedEv)
            put(evId, resolvedEv)
        }
    }
    val resolvedTaskRef = task.linkedTaskUuid
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { uuid -> tasksByUuid[uuid]?.toResolvedTaskInfo() }
    val resolvedSubtaskTasksByUuid = buildMap {
        for (subtask in subtasks) {
            val tUuid = subtask.linkedTaskUuid?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (tUuid in this) continue
            val tEntity = tasksByUuid[tUuid] ?: continue
            put(tUuid, tEntity.toResolvedTaskInfo())
        }
    }
    return AgendaTaskView(
        task = task,
        linkedNoteId = resolved?.noteId,
        linkedNoteTitle = resolved?.title,
        linkedNoteIcon = resolved?.icon,
        resolvedSubtaskNotesByUuid = resolvedSubtaskNotesByUuid,
        linkedAttachment = resolvedTaskAttachment,
        resolvedSubtaskAttachmentsByName = resolvedSubtaskAttachmentsByName,
        linkedEvent = resolvedTaskEvent,
        resolvedSubtaskEventsById = resolvedSubtaskEventsById,
        linkedTask = resolvedTaskRef,
        resolvedSubtaskTasksByUuid = resolvedSubtaskTasksByUuid,
    )
}

internal fun toAgendaPinnedView(pinned: AgendaPinnedNoteEntity, graph: NotesAndAttachmentsGraph): AgendaPinnedNoteView {
    val resolved = graph.resolveNote(pinned.noteUuid)
    return if (resolved == null) {
        AgendaPinnedNoteView(
            pinned = pinned,
            noteId = null,
            title = graph.encryptedPlaceholder,
            isLockedOrMissing = true,
            noteIcon = null,
        )
    } else {
        AgendaPinnedNoteView(
            pinned = pinned,
            noteId = resolved.noteId,
            title = resolved.title,
            isLockedOrMissing = resolved.isLocked,
            noteIcon = resolved.icon,
        )
    }
}

internal fun eventOccurrenceOnDay(
    ev: AgendaCalendarEventCacheEntity,
    day: AgendaDate,
): AgendaCalendarEventCacheEntity? {
    if (ev.accountEmail.isEmpty() && !ev.recurrenceRule.isNullOrBlank()) {
        return localRecurringOccurrenceOnDay(ev, day)
    }
    return if (eventCoversDate(ev, day)) ev else null
}

private fun eventCoversDate(ev: AgendaCalendarEventCacheEntity, date: AgendaDate): Boolean {
    if (ev.allDay) {
        val startDate = AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L)
        val exclusiveEndDate = AgendaDate.fromEpochDay(ev.endEpochMs / 86_400_000L)
        return date >= startDate && date < exclusiveEndDate
    }
    val dayStartMs = date.toLocalEpochMillis(0, 0)
    val dayEndMs = date.plusDays(1).toLocalEpochMillis(0, 0)
    return ev.startEpochMs < dayEndMs && ev.endEpochMs > dayStartMs
}

internal data class DeduplicatedCalendarEvents(
    val events: List<AgendaCalendarEventCacheEntity>,
    val aliasEventIds: Map<String, String> = emptyMap(),
)

internal fun deduplicateCalendarEvents(
    events: List<AgendaCalendarEventCacheEntity>,
): DeduplicatedCalendarEvents {
    if (events.size <= 1) return DeduplicatedCalendarEvents(events)

    fun preferenceScore(ev: AgendaCalendarEventCacheEntity): Int {
        var score = 0
        if (ev.calendarId != "primary" && ev.calendarId != "local") score += 100
        if (ev.colorHex != null) score += 20
        if (ev.accountEmail.isNotEmpty()) score += 10
        if (ev.dirtyOp != null) score += 5
        return score
    }

    val expandedPrefixes = events.asSequence()
        .filter { !it.eventId.startsWith("local:") && '_' in it.eventId }
        .map { "${it.accountEmail}|${it.calendarId}|${it.eventId.substringBefore('_')}" }
        .toHashSet()

    val winnerByNonLocalId = linkedMapOf<String, AgendaCalendarEventCacheEntity>()
    val localEvents = mutableListOf<AgendaCalendarEventCacheEntity>()
    for (ev in events) {
        if (ev.eventId.startsWith("local:")) {
            localEvents += ev
            continue
        }
        if ("${ev.accountEmail}|${ev.calendarId}|${ev.eventId}" in expandedPrefixes && !ev.recurrenceRule.isNullOrBlank()) {
            continue
        }
        val currentWinner = winnerByNonLocalId[ev.eventId]
        if (currentWinner == null) {
            winnerByNonLocalId[ev.eventId] = ev
        } else {
            val newScore = preferenceScore(ev)
            val oldScore = preferenceScore(currentWinner)
            if (newScore > oldScore || (newScore == oldScore && ev.updatedAt > currentWinner.updatedAt)) {
                winnerByNonLocalId[ev.eventId] = ev
            }
        }
    }

    val keptRemote = winnerByNonLocalId.values.filter { it.accountEmail.isNotEmpty() }
    val remoteBySignature = keptRemote.associateBy {
        "${it.spaceId}|${it.title.trim().lowercase()}|${it.startEpochMs}|${it.endEpochMs}|${it.allDay}"
    }

    val finalEvents = mutableListOf<AgendaCalendarEventCacheEntity>()
    finalEvents += winnerByNonLocalId.values
    val aliasIds = linkedMapOf<String, String>()
    for (localEv in localEvents) {
        if (localEv.accountEmail.isEmpty() && localEv.calendarId == "local" && localEv.recurrenceRule.isNullOrBlank()) {
            val sig = "${localEv.spaceId}|${localEv.title.trim().lowercase()}|${localEv.startEpochMs}|${localEv.endEpochMs}|${localEv.allDay}"
            val remoteMatch = remoteBySignature[sig]
            if (remoteMatch != null) {
                aliasIds[localEv.eventId] = remoteMatch.eventId
                continue
            }
        }
        finalEvents += localEv
    }
    return DeduplicatedCalendarEvents(events = finalEvents, aliasEventIds = aliasIds)
}

internal fun deduplicateDockTemplates(
    templates: List<AgendaMagnetTemplateEntity>,
    primarySpaceId: Long,
): List<AgendaMagnetTemplateEntity> {
    if (templates.size <= 1) return templates
    val result = mutableListOf<AgendaMagnetTemplateEntity>()
    val defaultIndexByKey = linkedMapOf<String, Int>()
    val seenCustomUuids = hashSetOf<String>()
    for (tmpl in templates) {
        if (tmpl.uuid.startsWith("default:")) {
            val key = tmpl.uuid.substringAfterLast(':')
            val existingIdx = defaultIndexByKey[key]
            if (existingIdx == null) {
                defaultIndexByKey[key] = result.size
                result += tmpl
            } else {
                val existing = result[existingIdx]
                val preferNew = (tmpl.spaceId == primarySpaceId && existing.spaceId != primarySpaceId) ||
                    ((tmpl.spaceId == primarySpaceId) == (existing.spaceId == primarySpaceId) && tmpl.updatedAt > existing.updatedAt)
                if (preferNew) result[existingIdx] = tmpl
            }
        } else if (seenCustomUuids.add(tmpl.uuid)) {
            result += tmpl
        }
    }
    return result
}

internal fun localRecurringOccurrenceOnDay(
    ev: AgendaCalendarEventCacheEntity,
    day: AgendaDate,
): AgendaCalendarEventCacheEntity? {
    val recurrence = AgendaEventRecurrence.fromRrule(ev.recurrenceRule)
    val originDate: AgendaDate
    val startHour: Int
    val startMin: Int
    val durationMs: Long
    if (ev.allDay) {
        originDate = AgendaDate.fromEpochDay(ev.startEpochMs / 86_400_000L)
        startHour = 0
        startMin = 0
        val spanDays = ((ev.endEpochMs - ev.startEpochMs) / 86_400_000L).coerceAtLeast(1L)
        durationMs = spanDays * 86_400_000L
    } else {
        val parts = AgendaDate.fromEpochMillisToLocalDateTime(ev.startEpochMs)
        originDate = parts.date
        startHour = parts.hour
        startMin = parts.minute
        durationMs = (ev.endEpochMs - ev.startEpochMs).coerceAtLeast(15 * 60_000L)
    }

    if (day < originDate) return null
    val matches = when (recurrence) {
        AgendaEventRecurrence.None -> day == originDate
        AgendaEventRecurrence.Daily -> true
        AgendaEventRecurrence.Weekdays -> day.dayOfWeek in 1..5
        AgendaEventRecurrence.Weekly -> day.dayOfWeek == originDate.dayOfWeek
        AgendaEventRecurrence.Monthly -> day.day == originDate.day.coerceAtMost(AgendaDate.daysInMonth(day.year, day.month))
        AgendaEventRecurrence.Yearly -> {
            day.month == originDate.month && day.day == originDate.day.coerceAtMost(AgendaDate.daysInMonth(day.year, day.month))
        }
    }
    if (!matches) return null
    if (day == originDate) return ev

    val newStartMs: Long
    val newEndMs: Long
    if (ev.allDay) {
        newStartMs = day.toEpochDay() * 86_400_000L
        newEndMs = newStartMs + durationMs
    } else {
        newStartMs = day.toLocalEpochMillis(startHour, startMin)
        newEndMs = newStartMs + durationMs
    }
    return ev.copy(startEpochMs = newStartMs, endEpochMs = newEndMs)
}
