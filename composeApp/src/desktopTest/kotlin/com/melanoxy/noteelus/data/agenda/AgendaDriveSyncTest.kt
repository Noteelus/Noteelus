package com.melanoxy.noteelus.data.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AgendaDriveSyncTest {

    @Test
    fun mergeAgendaPayloadsAppliesPerItemLastWriteWinsAndTombstoneTieBreak() {
        val local = AgendaDrivePayload(
            templates = listOf(
                AgendaMagnetTemplateDto("t1", "Sport", "run", "Green", updatedAt = 100L),
                AgendaMagnetTemplateDto("t2", "Courses", "cart", "Gold", updatedAt = 200L),
            ),
            magnetInstances = listOf(
                AgendaMagnetInstanceDto("i1", "t1", "2026-12-07", done = false, updatedAt = 100L),
                AgendaMagnetInstanceDto("i2", "t2", "2026-12-08", done = false, updatedAt = 300L),
            ),
            tasks = listOf(
                AgendaTaskDto(
                    "k1",
                    dateIso = "2026-12-10",
                    title = "Local newer",
                    boardStatus = "WAITING",
                    dueDateIso = "2026-12-16",
                    completedAt = null,
                    subtasksJson = """[{"id":"s1","title":"Étape 1","done":true},{"id":"s2","title":"Étape 2","done":false}]""",
                    updatedAt = 500L,
                ),
                AgendaTaskDto("k2", dateIso = "2026-12-10", title = "Tied", updatedAt = 400L, deletedAt = null),
            ),
            weekMetas = listOf(
                AgendaWeekMetaDto("2026-W50", goalText = "Old goal", updatedAt = 100L),
            ),
        )
        val remote = AgendaDrivePayload(
            templates = listOf(
                AgendaMagnetTemplateDto("t1", "Sport +", "run", "Green", updatedAt = 250L),
                AgendaMagnetTemplateDto("t3", "Médecin", "heart", "Coral", updatedAt = 150L),
            ),
            magnetInstances = listOf(
                AgendaMagnetInstanceDto("i1", "t1", "2026-12-07", done = true, updatedAt = 250L),
                AgendaMagnetInstanceDto("i3", "t3", "2026-12-09", done = false, updatedAt = 200L),
            ),
            tasks = listOf(
                AgendaTaskDto("k1", dateIso = "2026-12-10", title = "Remote older", updatedAt = 300L),
                AgendaTaskDto("k2", dateIso = "2026-12-10", title = "Tied", updatedAt = 400L, deletedAt = 400L),
            ),
            weekMetas = listOf(
                AgendaWeekMetaDto("2026-W50", goalText = "Updated goal", updatedAt = 350L),
            ),
        )

        val merged = mergeAgendaPayloads(local, remote)

        // Both devices' distinct items survive
        assertEquals(setOf("t1", "t2", "t3"), merged.templates.map { it.uuid }.toSet())
        assertEquals("Sport +", merged.templates.first { it.uuid == "t1" }.label)

        assertEquals(setOf("i1", "i2", "i3"), merged.magnetInstances.map { it.uuid }.toSet())
        assertTrue(merged.magnetInstances.first { it.uuid == "i1" }.done)

        assertEquals("Local newer", merged.tasks.first { it.uuid == "k1" }.title)
        assertEquals("WAITING", merged.tasks.first { it.uuid == "k1" }.boardStatus)
        assertEquals("2026-12-16", merged.tasks.first { it.uuid == "k1" }.dueDateIso)
        assertEquals(
            """[{"id":"s1","title":"Étape 1","done":true},{"id":"s2","title":"Étape 2","done":false}]""",
            merged.tasks.first { it.uuid == "k1" }.subtasksJson,
        )
        // Tombstone wins timestamp ties
        assertNotNull(merged.tasks.first { it.uuid == "k2" }.deletedAt)

        assertEquals("Updated goal", merged.weekMetas.single().goalText)
    }

    @Test
    fun subtaskDueDateAndLinkedNoteRoundTripAcrossCodecAndMerge() {
        val encoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s1",
                    title = "RDV mairie",
                    done = false,
                    dueDateIso = "2026-12-17",
                    linkedNoteUuid = "note-rdv",
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s2",
                    title = "Photos",
                    done = true,
                ),
            )
        )
        assertNotNull(encoded)
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t1", title = "Papiers", subtasksJson = encoded, updatedAt = 500L)),
            ),
            remote = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t1", title = "Old", subtasksJson = null, updatedAt = 200L)),
            ),
        )
        val decoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(
            merged.tasks.single().subtasksJson
        )
        assertEquals(2, decoded.size)
        assertEquals("2026-12-17", decoded[0].dueDateIso)
        assertEquals("note-rdv", decoded[0].linkedNoteUuid)
        assertEquals(null, decoded[1].dueDateIso)
        assertEquals(null, decoded[1].linkedNoteUuid)
    }

    @Test
    fun attachmentLinksRoundTripAcrossCodecAndDriveSync() {
        val attName = "11111111-1111-4111-8111-111111111111.pdf"
        val taskAtt = "22222222-2222-4222-8222-222222222222.png"
        val encoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s1",
                    title = "Joindre facture",
                    done = false,
                    linkedAttachmentName = attName,
                    linkedAttachmentLabel = "facture-edf.pdf",
                )
            )
        )
        assertNotNull(encoded)
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                tasks = listOf(
                    AgendaTaskDto(
                        uuid = "t-att",
                        title = "Dossier",
                        linkedAttachmentName = taskAtt,
                        subtasksJson = encoded,
                        updatedAt = 500L,
                    )
                ),
            ),
            remote = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t-att", title = "Dossier", updatedAt = 100L)),
            ),
        )
        val dto = merged.tasks.single()
        assertEquals(taskAtt, dto.linkedAttachmentName)
        val decoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(dto.subtasksJson)
        assertEquals(attName, decoded.single().linkedAttachmentName)
        assertEquals("facture-edf.pdf", decoded.single().linkedAttachmentLabel)
    }

    @Test
    fun eventAndTaskLinksRoundTripAcrossCodecAndDriveSync() {
        val encoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s1",
                    title = "RDV plombier",
                    done = false,
                    linkedEventCalendarId = "perso@example.com",
                    linkedEventId = "gcal-123",
                    linkedEventTitle = "Plombier",
                    linkedTaskUuid = "task-sub-target",
                    linkedTaskTitle = "Préparer devis",
                )
            )
        )
        assertNotNull(encoded)
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                tasks = listOf(
                    AgendaTaskDto(
                        uuid = "t-links",
                        title = "Dossier fuite",
                        linkedEventCalendarId = "perso@example.com",
                        linkedEventId = "gcal-123",
                        linkedTaskUuid = "task-parent-target",
                        subtasksJson = encoded,
                        updatedAt = 700L,
                    )
                ),
            ),
            remote = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t-links", title = "Dossier fuite", updatedAt = 100L)),
            ),
        )
        val dto = merged.tasks.single()
        assertEquals("perso@example.com", dto.linkedEventCalendarId)
        assertEquals("gcal-123", dto.linkedEventId)
        assertEquals("task-parent-target", dto.linkedTaskUuid)
        val decoded = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(dto.subtasksJson)
        assertEquals("perso@example.com", decoded.single().linkedEventCalendarId)
        assertEquals("gcal-123", decoded.single().linkedEventId)
        assertEquals("Plombier", decoded.single().linkedEventTitle)
        assertEquals("task-sub-target", decoded.single().linkedTaskUuid)
        assertEquals("Préparer devis", decoded.single().linkedTaskTitle)
    }

    @Test
    fun googleTaskMappingsMergeAcrossDevicesCaseInsensitivelyByFresherTimestamp() {
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                googleTaskMappings = listOf(
                    AgendaGoogleTaskMappingDto(
                        accountEmail = "Perso@Example.com",
                        localKey = "sub:t1:s1",
                        taskUuid = "t1",
                        subtaskId = "s1",
                        googleTaskId = "gt-old",
                        lastSyncedTitle = "Photos",
                        lastSyncedDueIso = "2026-12-15",
                        lastSyncedLocalUpdatedAt = 100L,
                        lastSyncedRemoteUpdatedAt = 200L,
                    )
                ),
            ),
            remote = AgendaDrivePayload(
                googleTaskMappings = listOf(
                    AgendaGoogleTaskMappingDto(
                        accountEmail = "perso@example.com",
                        localKey = "sub:t1:s1",
                        taskUuid = "t1",
                        subtaskId = "s1",
                        googleTaskId = "gt-new",
                        lastSyncedTitle = "Photos d'identité",
                        lastSyncedDueIso = "2026-12-16",
                        lastSyncedLocalUpdatedAt = 300L,
                        lastSyncedRemoteUpdatedAt = 400L,
                    ),
                    AgendaGoogleTaskMappingDto(
                        accountEmail = "perso@example.com",
                        localKey = "task:t2",
                        taskUuid = "t2",
                        googleTaskId = "gt-task-2",
                        lastSyncedTitle = "Vérifier OAuth",
                        lastSyncedDueIso = "2026-12-17",
                        lastSyncedLocalUpdatedAt = 350L,
                        lastSyncedRemoteUpdatedAt = 350L,
                    ),
                ),
            ),
        )
        assertEquals(2, merged.googleTaskMappings.size)
        val subMapping = merged.googleTaskMappings.single { it.localKey == "sub:t1:s1" }
        assertEquals("perso@example.com", subMapping.accountEmail)
        assertEquals("gt-new", subMapping.googleTaskId)
        assertEquals("2026-12-16", subMapping.lastSyncedDueIso)
        assertEquals("gt-task-2", merged.googleTaskMappings.single { it.localKey == "task:t2" }.googleTaskId)
    }

    @Test
    fun mergeAgendaPayloadsPrunesGoogleTaskMappingsForDeletedTasks() {
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                tasks = listOf(
                    AgendaTaskDto("t-live", title = "Active task", updatedAt = 500L),
                    AgendaTaskDto("t-dead", title = "Deleted task", updatedAt = 600L, deletedAt = 600L),
                ),
                googleTaskMappings = listOf(
                    AgendaGoogleTaskMappingDto("perso@example.com", "task:t-live", "t-live", googleTaskId = "gt-live"),
                ),
            ),
            remote = AgendaDrivePayload(
                tasks = listOf(
                    AgendaTaskDto("t-dead", title = "Deleted task", updatedAt = 200L),
                ),
                googleTaskMappings = listOf(
                    AgendaGoogleTaskMappingDto("perso@example.com", "task:t-dead", "t-dead", googleTaskId = "gt-dead"),
                ),
            ),
        )
        assertEquals(listOf("task:t-live"), merged.googleTaskMappings.map { it.localKey })
    }

    @Test
    fun mergeAgendaPayloadsMergesConcurrentSubtaskEditsAndDeletionsPerSubtaskId() {
        val localSubtasks = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s1",
                    title = "Pré-inscription",
                    done = true,
                    updatedAt = 500L,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s2",
                    title = "Photos d'identité",
                    done = false,
                    dueDateIso = "2026-12-16",
                    updatedAt = 200L,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s-removed",
                    title = "Ancienne étape",
                    done = false,
                    updatedAt = 600L,
                    deletedAt = 600L,
                ),
            )
        )
        val remoteSubtasks = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.encode(
            listOf(
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s1",
                    title = "Pré-inscription",
                    done = false,
                    updatedAt = 200L,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s2",
                    title = "Photos d'identité",
                    done = false,
                    dueDateIso = "2026-12-18",
                    updatedAt = 700L,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s-removed",
                    title = "Ancienne étape",
                    done = false,
                    updatedAt = 200L,
                ),
                com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtask(
                    id = "s3",
                    title = "Récupérer carte",
                    done = false,
                    updatedAt = 750L,
                ),
            )
        )
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t1", title = "CNI", subtasksJson = localSubtasks, updatedAt = 600L)),
            ),
            remote = AgendaDrivePayload(
                tasks = listOf(AgendaTaskDto("t1", title = "CNI", subtasksJson = remoteSubtasks, updatedAt = 750L)),
            ),
        )
        val activeSubs = com.melanoxy.noteelus.data.local.domain.entities.agenda.AgendaSubtaskCodec.decode(
            merged.tasks.single().subtasksJson
        )
        assertEquals(setOf("s1", "s2", "s3"), activeSubs.map { it.id }.toSet())
        assertTrue(activeSubs.single { it.id == "s1" }.done, "Phone check on s1 must survive Mac edit on s2")
        assertEquals("2026-12-18", activeSubs.single { it.id == "s2" }.dueDateIso, "Mac reschedule on s2 must survive Phone check on s1")
        assertEquals("Récupérer carte", activeSubs.single { it.id == "s3" }.title)
    }

    @Test
    fun mergeAgendaPayloadsNormalizesLegacyDayTasksIntoUnifiedBoardTasks() {
        val merged = mergeAgendaPayloads(
            local = AgendaDrivePayload(),
            remote = AgendaDrivePayload(
                tasks = listOf(
                    AgendaTaskDto(
                        uuid = "t-reddit",
                        dateIso = "2026-12-23",
                        weekIso = "2026-W52",
                        title = "Poster sur Reddit",
                        boardStatus = null,
                        dueDateIso = null,
                        updatedAt = 500L,
                    )
                ),
            ),
        )
        val dto = merged.tasks.single()
        assertEquals("TODO", dto.boardStatus)
        assertEquals("2026-12-23", dto.dueDateIso)
        assertEquals(null, dto.dateIso)
        assertEquals(null, dto.weekIso)
    }
}
