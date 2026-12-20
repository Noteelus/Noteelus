package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveAttachmentInfo
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_ONLINE_ONLY
import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_ONLINE_ONLY_LARGE
import com.melanoxy.noteelus.data.local.domain.model.LARGE_ATTACHMENT_THRESHOLD_BYTES
import com.melanoxy.noteelus.data.local.domain.model.NoteMediaStorage
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.noteDetails.NoteAttachmentLocalStatus
import com.melanoxy.noteelus.ui.components.items.noteDetails.NoteDetailsDialog
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_attachment_play
import noteelus.composeapp.generated.resources.explorer_menu_details
import noteelus.composeapp.generated.resources.explorer_menu_drive_storage
import noteelus.composeapp.generated.resources.explorer_menu_restore_previous_version
import noteelus.composeapp.generated.resources.note_details_action_download_local
import noteelus.composeapp.generated.resources.note_details_action_remove_local
import noteelus.composeapp.generated.resources.note_details_action_save_copy
import noteelus.composeapp.generated.resources.note_details_title
import noteelus.composeapp.generated.resources.note_details_version_restore
import noteelus.composeapp.generated.resources.note_details_versions_section
import noteelus.composeapp.generated.resources.note_storage_online_only
import noteelus.composeapp.generated.resources.note_storage_online_only_large
import org.jetbrains.compose.resources.getString
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class NoteDetailsAndStorageUiTest {

    private class RecordingDriveSync : DriveSync {
        override val state = MutableStateFlow<DriveSyncState>(DriveSyncState.Synced(Clock.System.now()))
        override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
        override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
        override val remoteAttachments = MutableStateFlow<Map<String, DriveAttachmentInfo>>(emptyMap())
        override val tempTransfers = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
        override val localMediaVersion = MutableStateFlow(0L)

        val fetchedTemp = CopyOnWriteArrayList<Set<String>>()
        val fetchedPosters = CopyOnWriteArrayList<String>()
        val clearTempCalls = AtomicInteger()
        val downloadedLocally = CopyOnWriteArrayList<Pair<String, Long?>>()
        val evictedLocally = CopyOnWriteArrayList<Pair<String, Long?>>()
        val appliedPolicies = CopyOnWriteArrayList<Pair<Long, NoteMediaStorage>>()
        val exportBytes = LinkedHashMap<String, ByteArray>()

        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}

        override fun fetchTempAttachments(names: Set<String>) {
            fetchedTemp += names
        }

        override fun clearTempAttachments(clearAll: Boolean) {
            clearTempCalls.incrementAndGet()
        }

        override suspend fun fetchVideoPoster(storedName: String): String? {
            fetchedPosters += storedName
            return null
        }

        override suspend fun downloadAttachmentLocally(name: String, noteId: Long?): Boolean {
            downloadedLocally += name to noteId
            return true
        }

        override suspend fun evictAttachmentLocally(name: String, noteId: Long?): Boolean {
            evictedLocally += name to noteId
            return true
        }

        override suspend fun applyNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {
            appliedPolicies += noteId to mode
        }

        override suspend fun readAttachmentBytesForExport(name: String, noteId: Long?): ByteArray? =
            exportBytes[name]
    }

    private fun hasText(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == expected } == true
    }

    private fun hasContentDescription(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == expected } == true
    }

    @Test
    fun explorerMenuShowsDetailsAlwaysAndStorageSubmenuOnlyWhenDriveConnected() = runBlocking<Unit> {
        val folder = FolderEntity(id = 1L, name = "Dossier")
        val note = NoteElement(
            id = 42L,
            name = "Ma note",
            folderEntity = folder,
            noteEntity = NoteEntity(id = 42L, folderId = 1L, title = "Ma note", content = "bonjour"),
        )
        val detailsLabel = getString(Res.string.explorer_menu_details)
        val storageLabel = getString(Res.string.explorer_menu_drive_storage)
        val largeLabel = getString(Res.string.note_storage_online_only_large)
        val onlineLabel = getString(Res.string.note_storage_online_only)

        var connectedEntries: List<NoteeMenuEntry> = emptyList()
        var offlineEntries: List<NoteeMenuEntry> = emptyList()
        val actions = mutableListOf<ActionBarAction>()

        val scene = TestScene(400, 200) {
            connectedEntries = explorerMenuEntries(
                element = note,
                hasSomethingToPaste = false,
                onAction = { actions += it },
                isDriveConnected = true,
            )
            offlineEntries = explorerMenuEntries(
                element = note,
                hasSomethingToPaste = false,
                onAction = { actions += it },
                isDriveConnected = false,
            )
        }
        try {
            scene.renderFrame()

            val detailsEntry = connectedEntries.filterIsInstance<NoteeMenuEntry.Action>().single { it.label == detailsLabel }
            val storageSubMenu = connectedEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().singleOrNull { it.label == storageLabel }
            assertNotNull(storageSubMenu)

            detailsEntry.onClick()
            val largeEntry = storageSubMenu.entries.filterIsInstance<NoteeMenuEntry.Action>().single { it.label == largeLabel }
            largeEntry.onClick()
            val onlineEntry = storageSubMenu.entries.filterIsInstance<NoteeMenuEntry.Action>().single { it.label == onlineLabel }
            onlineEntry.onClick()

            assertEquals(
                listOf(
                    ActionBarAction.OpenNoteDetails(42L),
                    ActionBarAction.SetNoteMediaStorage(42L, NoteMediaStorage.ONLINE_ONLY_LARGE),
                    ActionBarAction.SetNoteMediaStorage(42L, NoteMediaStorage.ONLINE_ONLY),
                ),
                actions.filterNot { it is ActionBarAction.ExplorerHighlightChanged },
            )

            assertTrue(offlineEntries.filterIsInstance<NoteeMenuEntry.Action>().any { it.label == detailsLabel })
            assertNull(offlineEntries.filterIsInstance<NoteeMenuEntry.SubMenu>().firstOrNull { it.label == storageLabel })
        } finally {
            scene.close()
        }
    }

    @Test
    fun noteDetailsDialogDisplaysMetadataSizesAndPerAttachmentButtons() = runBlocking<Unit> {
        val driveSync = RecordingDriveSync()
        val video = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        val videoBytes = ByteArray(2048) { 5 }
        val pictureBytes = ByteArray(512) { 9 }
        driveSync.remoteAttachments.value = mapOf(
            video to DriveAttachmentInfo(video, videoBytes.size.toLong()),
            picture to DriveAttachmentInfo(picture, pictureBytes.size.toLong()),
        )
        driveSync.exportBytes[video] = videoBytes
        driveSync.exportBytes[picture] = pictureBytes

        val app = EditorTestApp(driveSync = driveSync)
        try {
            app.fileStorageManager.saveFileNamed(video, videoBytes)
            val folderId = app.folderDao.upsert(FolderEntity(name = "Voyage"))
            val noteId = app.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Bilan",
                    content = "Un deux\n![Clip]($video)\n![Photo]($picture)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )

            val dialogTitle = getString(Res.string.note_details_title)
            val downloadDesc = getString(Res.string.note_details_action_download_local)
            val removeDesc = getString(Res.string.note_details_action_remove_local)
            val saveCopyDesc = getString(Res.string.note_details_action_save_copy)

            val scene = TestScene(900, 820) {
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(900.dp, 820.dp)) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        val state by app.sharedComponentViewModel.noteDetailsStateFlow.collectAsStateWithLifecycle()
                        Box(Modifier.fillMaxSize()) {
                            state?.let { current ->
                                NoteDetailsDialog(
                                    state = current,
                                    onDismiss = { app.sharedComponentViewModel.dismissNoteDetails() },
                                    onSetMediaStorage = { app.sharedComponentViewModel.setNoteMediaStorage(current.noteId, it) },
                                    onDownloadAttachmentLocally = {
                                        app.sharedComponentViewModel.downloadAttachmentLocally(current.noteId, it)
                                    },
                                    onRemoveAttachmentLocally = {
                                        app.sharedComponentViewModel.removeAttachmentLocally(current.noteId, it)
                                    },
                                    onSaveAttachmentCopy = { app.sharedComponentViewModel.saveAttachmentCopy(current.noteId, it) },
                                )
                            }
                        }
                    }
                }
            }
            try {
                app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteDetails(noteId)) }
                app.waitUntil("note details state ready") { app.sharedComponentViewModel.noteDetailsStateFlow.value != null }

                val details = app.sharedComponentViewModel.noteDetailsStateFlow.value!!
                assertEquals("Voyage", details.locationLabel)
                assertEquals(3, details.lineCount)
                assertEquals(videoBytes.size.toLong(), details.totalLocalBytes)
                assertEquals((videoBytes.size + pictureBytes.size).toLong(), details.totalDriveBytes)
                assertEquals(
                    NoteAttachmentLocalStatus.LOCAL,
                    details.attachments.single { it.storedName == video }.status,
                )
                assertEquals(
                    NoteAttachmentLocalStatus.ONLINE_ONLY,
                    details.attachments.single { it.storedName == picture }.status,
                )

                scene.renderFrame()
                assertNotNull(scene.boundsOf(hasText(dialogTitle)))
                assertNotNull(scene.boundsOf(hasText("Voyage")))

                scene.clickOn(hasContentDescription(downloadDesc))
                app.waitUntil("download locally called") { driveSync.downloadedLocally.isNotEmpty() }
                assertEquals(listOf(picture to noteId), driveSync.downloadedLocally.toList())

                scene.clickOn(hasContentDescription(removeDesc))
                app.waitUntil("evict locally called") { driveSync.evictedLocally.isNotEmpty() }
                assertEquals(listOf(video to noteId), driveSync.evictedLocally.toList())

                scene.clickOn(hasContentDescription(saveCopyDesc))
                app.waitUntil("file saver called") { app.fileSaver.files.isNotEmpty() }
                assertContentEquals(videoBytes, app.fileSaver.files.first().bytes)
            } finally {
                scene.close()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun onlineOnlyNoteShowsVideoCardWithoutAutoFetchAndAutoFetchesImageUntilNoteChanges() = runBlocking<Unit> {
        val driveSync = RecordingDriveSync()
        val video = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        driveSync.remoteAttachments.value = mapOf(
            video to DriveAttachmentInfo(video, 4096L),
            picture to DriveAttachmentInfo(picture, 1024L),
        )

        val app = EditorTestApp(driveSync = driveSync)
        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Drive"))
            val folder = app.folderDao.getFolderById(folderId).let { flow ->
                var found: FolderEntity? = null
                app.liveFolders().single { it.id == folderId }.also { found = it }
                found!!
            }
            val onlineId = app.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "En ligne",
                    content = "![Clip]($video)\n![Photo]($picture)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            val otherId = app.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Autre",
                    content = "Juste du texte",
                    mediaStorage = MEDIA_STORAGE_LOCAL,
                )
            )
            val onlineNote = app.liveNotes().single { it.id == onlineId }
            val otherNote = app.liveNotes().single { it.id == otherId }

            val playLabel = getString(Res.string.composition_attachment_play)
            val downloadDesc = getString(Res.string.note_details_action_download_local)
            val scene = TestScene(700, 600) {
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(700.dp, 600.dp)) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        val items by app.compositionViewModel.compositionUiState.compositionItemListStateFlow.collectAsStateWithLifecycle()
                        Column(Modifier.fillMaxSize()) {
                            items.filterIsInstance<CompositionItem.Attachment>().forEach { item ->
                                NoteeAttachment(uiState = item.uiState, itemKey = item.key)
                            }
                        }
                    }
                }
            }
            try {
                app.ui { app.clickNote(folder, onlineNote) }

                // Les images sont préchargées en temp à l'ouverture, jamais les vidéos
                app.waitUntil("online-only cards rendered and image auto-fetched") {
                    val items = app.renderedItems.filterIsInstance<CompositionItem.Attachment>()
                    items.any { it.uiState.kind == NoteeAttachmentKind.OnlineOnly && it.uiState.files.any { f -> f.name == video } } &&
                        driveSync.fetchedTemp.any { picture in it }
                }
                assertTrue(driveSync.fetchedTemp.none { video in it })

                val videoAttachment = app.renderedItems
                    .filterIsInstance<CompositionItem.Attachment>()
                    .first { it.uiState.kind == NoteeAttachmentKind.OnlineOnly && it.uiState.files.any { f -> f.name == video } }
                val videoFile = videoAttachment.uiState.files.single { it.name == video }
                assertFalse(videoFile.isTempFetch)

                scene.renderFrame()
                app.waitUntil("online video poster requested") { video in driveSync.fetchedPosters }
                assertTrue(driveSync.fetchedTemp.none { video in it })

                // Clic Lecture sur la carte vidéo -> téléchargement temporaire à la demande
                scene.clickOn(hasText(playLabel))
                app.waitUntil("video temp fetch requested") { driveSync.fetchedTemp.any { video in it } }

                // Clic Télécharger en local sur la carte vidéo -> épinglage permanent local
                scene.clickOn(hasContentDescription(downloadDesc))
                app.waitUntil("video download locally requested") { driveSync.downloadedLocally.any { it.first == video } }

                // Changer de note nettoie les téléchargements temporaires
                val clearsBefore = driveSync.clearTempCalls.get()
                app.ui { app.clickNote(folder, otherNote) }
                app.waitUntil("temp cleaned on note leave") { driveSync.clearTempCalls.get() > clearsBefore }
            } finally {
                scene.close()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun onlineOnlyLargeShowsOnlineOnlyCardsOnlyForVideosAndLargeFiles() = runBlocking<Unit> {
        val driveSync = RecordingDriveSync()
        val video = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
        val bigPdf = "93593688-7f1b-45eb-b03d-639ba4ec1cee.pdf"
        val smallPdf = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.pdf"
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        driveSync.remoteAttachments.value = mapOf(
            video to DriveAttachmentInfo(video, 50_000L),
            bigPdf to DriveAttachmentInfo(bigPdf, LARGE_ATTACHMENT_THRESHOLD_BYTES),
            smallPdf to DriveAttachmentInfo(smallPdf, 1024L),
            picture to DriveAttachmentInfo(picture, 1024L),
        )

        val app = EditorTestApp(driveSync = driveSync)
        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Drive"))
            val folder = app.liveFolders().single { it.id == folderId }
            val noteId = app.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Gros fichiers",
                    content = "![Vid]($video)\n![Big]($bigPdf)\n![Small]($smallPdf)\n![Pic]($picture)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY_LARGE,
                )
            )
            val note = app.liveNotes().single { it.id == noteId }

            app.ui { app.clickNote(folder, note) }
            app.waitUntil("selective online-only attachments rendered") {
                app.renderedItems.filterIsInstance<CompositionItem.Attachment>().size == 4
            }

            val attachments = app.renderedItems.filterIsInstance<CompositionItem.Attachment>()
            fun itemFor(name: String) = attachments.single { it.uiState.files.any { f -> f.name == name } }

            assertEquals(NoteeAttachmentKind.OnlineOnly, itemFor(video).uiState.kind)
            assertEquals(NoteeAttachmentKind.OnlineOnly, itemFor(bigPdf).uiState.kind)
            assertEquals(NoteeAttachmentKind.Missing, itemFor(smallPdf).uiState.kind)
            assertFalse(itemFor(smallPdf).uiState.files.single().isTempFetch)
            assertEquals(NoteeAttachmentKind.Missing, itemFor(picture).uiState.kind)
            assertFalse(itemFor(picture).uiState.files.single().isTempFetch)
        } finally {
            app.close()
        }
    }

    @Test
    fun noteDetailsAndExplorerMenuShowAndRestorePreviousVersions() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Work"))
            val folder = app.liveFolders().single { it.id == folderId }
            val noteId = app.noteDao.insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Spec",
                    content = "Latest overwritten content",
                )
            )
            val note = app.liveNotes().single { it.id == noteId }

            app.versionHistory.recordSnapshot(
                noteUuid = note.uuid,
                title = "Spec",
                content = "Original version with links",
                noteUpdatedMillis = 1_700_000_000_000L,
                savedAtMillis = 1_700_000_050_000L,
                reason = com.melanoxy.noteelus.data.services.NoteSnapshotReason.DRIVE_PULL,
            )

            // Explorer menu entry visibility depends on hasPreviousVersion
            val restoreMenuLabel = getString(Res.string.explorer_menu_restore_previous_version)
            val element = NoteElement(id = note.id, name = note.title, folderEntity = folder, noteEntity = note)
            val entriesWithout = mutableListOf<NoteeMenuEntry>()
            val entriesWith = mutableListOf<NoteeMenuEntry>()
            val menuScene = TestScene(400, 300) {
                NoteeTheme {
                    entriesWithout.clear()
                    entriesWithout += explorerMenuEntries(element, hasSomethingToPaste = false, onAction = {}, hasPreviousVersion = false)
                    entriesWith.clear()
                    entriesWith += explorerMenuEntries(element, hasSomethingToPaste = false, onAction = {}, hasPreviousVersion = true)
                }
            }
            try {
                menuScene.renderFrame()
                assertFalse(entriesWithout.filterIsInstance<NoteeMenuEntry.Action>().any { it.label == restoreMenuLabel })
                assertTrue(entriesWith.filterIsInstance<NoteeMenuEntry.Action>().any { it.label == restoreMenuLabel })
            } finally {
                menuScene.close()
            }

            // Open Note Details dialog -> shows Previous versions (1) and Restore restores content
            val versionsHeader = getString(Res.string.note_details_versions_section, 1)
            val restoreBtn = getString(Res.string.note_details_version_restore)
            val detailsScene = TestScene(900, 900) {
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(900.dp, 900.dp)) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        val details by app.sharedComponentViewModel.noteDetailsStateFlow.collectAsStateWithLifecycle()
                        Box(Modifier.fillMaxSize()) {
                            details?.let { state ->
                                NoteDetailsDialog(
                                    state = state,
                                    onDismiss = { app.sharedComponentViewModel.dismissNoteDetails() },
                                    onSetMediaStorage = { mode -> app.sharedComponentViewModel.setNoteMediaStorage(state.noteId, mode) },
                                    onDownloadAttachmentLocally = {},
                                    onRemoveAttachmentLocally = {},
                                    onSaveAttachmentCopy = {},
                                    onRestoreVersion = { snapId -> app.sharedComponentViewModel.restoreNoteVersion(state.noteId, snapId) },
                                )
                            }
                        }
                    }
                }
            }
            try {
                app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteDetails(noteId)) }
                app.waitUntil("note details state has 1 previous version") {
                    app.sharedComponentViewModel.noteDetailsStateFlow.value?.previousVersions?.size == 1
                }
                app.waitUntil("versions header rendered") {
                    detailsScene.texts.any { it.first == versionsHeader }
                }
                detailsScene.clickOn(hasText(restoreBtn))
                app.waitUntil("note restored to original version") {
                    app.liveNotes().single { it.id == noteId }.content == "Original version with links"
                }
                app.waitUntil("BEFORE_RESTORE snapshot recorded") {
                    app.versionHistory.snapshotsFor(note.uuid).firstOrNull()?.content == "Latest overwritten content"
                }
            } finally {
                detailsScene.close()
            }
        } finally {
            app.close()
        }
    }
}
