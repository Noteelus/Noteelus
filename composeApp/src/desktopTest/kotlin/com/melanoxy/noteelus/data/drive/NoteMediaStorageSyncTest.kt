package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.LARGE_ATTACHMENT_THRESHOLD_BYTES
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_LOCAL
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_ONLINE_ONLY
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_ONLINE_ONLY_LARGE
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_KEY_FP
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepositoryImp
import com.melanoxy.noteelus.data.notes.services.FILES_GONE_NAME
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteMediaStorageSyncTest {

    private val video = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
    private val videoBytes = ByteArray(1024) { (it % 127).toByte() }
    private val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
    private val pictureBytes = byteArrayOf(10, 20, 30, 40, 50)

    @Test
    fun defaultSettingControlsNewlyCreatedNoteStorage() = runBlocking<Unit> {
        val drive = FakeDrive()
        val device = SyncDevice(drive)
        try {
            val prefs = UserPreferencesRepositoryImp(device.database.userPreferencesDao())
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val repo = NoteRepositoryImp(
                    device.database.folderDao(),
                    device.database.noteDao(),
                    device.database.explorerOrderDao(),
                    device.database.trashDao(),
                    device.database.containerDao(),
                    scope,
                    vault = device.vault,
                    spaceDao = device.database.spaceDao(),
                    defaultMediaStorage = { prefs.defaultNoteMediaStorageFlow.value },
                )
                assertEquals(NoteMediaStorage.ONLINE_ONLY_LARGE, prefs.defaultNoteMediaStorageFlow.value)

                val folderId = device.folder("Vidéos")
                val defaultId = repo.createNote(
                    NotePlace.Folder(folderId),
                    "Défaut",
                    "texte",
                    "00000000-0000-4000-8000-000000000001",
                )
                assertEquals(MEDIA_STORAGE_ONLINE_ONLY_LARGE, device.database.noteDao().getNoteById(defaultId).first()?.mediaStorage)

                prefs.setDefaultNoteMediaStorage(NoteMediaStorage.LOCAL)
                assertEquals(NoteMediaStorage.LOCAL, prefs.defaultNoteMediaStorageFlow.value)

                val localId = repo.createNote(
                    NotePlace.Folder(folderId),
                    "Locale",
                    "texte",
                    "11111111-1111-4111-8111-111111111111",
                )
                assertEquals(MEDIA_STORAGE_LOCAL, device.database.noteDao().getNoteById(localId).first()?.mediaStorage)

                prefs.setDefaultNoteMediaStorage(NoteMediaStorage.ONLINE_ONLY)
                assertEquals(NoteMediaStorage.ONLINE_ONLY, prefs.defaultNoteMediaStorageFlow.value)

                val onlineId = repo.createNote(
                    NotePlace.Folder(folderId),
                    "En ligne",
                    "texte",
                    "22222222-2222-4222-8222-222222222222",
                )
                assertEquals(MEDIA_STORAGE_ONLINE_ONLY, device.database.noteDao().getNoteById(onlineId).first()?.mediaStorage)
            } finally {
                scope.cancel()
            }
        } finally {
            device.close()
        }
    }

    @Test
    fun onlineOnlyNoteKeepsLocalWhileOfflineAndEvictsOnlyAfterDriveConfirmsUpload() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val folderId = a.folder("Voyages")
            a.file(video, videoBytes)
            a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Clip",
                    content = "![Vidéo]($video)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )

            // Tant que Drive est hors ligne, rien n'est supprimé localement
            drive.offline = true
            a.sync.syncNow()
            a.sync.syncFilesNow()
            assertContentEquals(videoBytes, a.fileOrNull(video))
            assertTrue(drive.attachmentFiles().isEmpty())

            // Une fois en ligne, Drive reçoit le fichier puis le local est libéré sans marquer files-gone
            drive.offline = false
            a.syncedWithFiles()
            assertNull(a.fileOrNull(video))
            val remote = drive.attachmentFiles().single()
            assertFalse(drive.isTrashed(remote))
            assertContentEquals(videoBytes, remote.bytes)
            assertNull(a.storage.files["${a.storage.getStoragePath()}/$FILES_GONE_NAME"])
            assertTrue(video in a.sync.remoteAttachments.value)
        } finally {
            a.close()
        }
    }

    @Test
    fun switchingStorageModeSyncsAcrossDevicesAndUpdatesLocalAttachments() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            a.file(video, videoBytes)
            val noteIdA = a.note(a.folder("Cours"), "Démo", "![Clip]($video)")
            a.syncedWithFiles()
            b.syncedWithFiles()

            assertContentEquals(videoBytes, a.fileOrNull(video))
            assertContentEquals(videoBytes, b.fileOrNull(video))
            val noteB = b.note("Démo")
            assertEquals(MEDIA_STORAGE_LOCAL, noteB.mediaStorage)

            // Passage en ligne uniquement sur A -> supprimé en local sur A et B, conservé sur Drive
            a.sync.applyNoteMediaStorage(noteIdA, NoteMediaStorage.ONLINE_ONLY)
            a.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY, a.note("Démo").mediaStorage)
            assertNull(a.fileOrNull(video))

            b.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY, b.note("Démo").mediaStorage)
            assertNull(b.fileOrNull(video))
            assertFalse(drive.isTrashed(drive.attachmentFiles().single()))

            // Retour en local sur A -> retéléchargé sur A et B
            a.sync.applyNoteMediaStorage(noteIdA, NoteMediaStorage.LOCAL)
            a.syncedWithFiles()
            assertContentEquals(videoBytes, a.fileOrNull(video))

            b.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_LOCAL, b.note("Démo").mediaStorage)
            assertContentEquals(videoBytes, b.fileOrNull(video))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun changingMediaStorageWhileAnotherDeviceEditsTextMergesWithoutConflict() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            a.file(picture, pictureBytes)
            val noteIdA = a.note(a.folder("Projets"), "Spec", "Initial\n![Photo]($picture)")
            a.syncedWithFiles()
            b.syncedWithFiles()

            val noteIdB = b.note("Spec").id
            a.sync.applyNoteMediaStorage(noteIdA, NoteMediaStorage.ONLINE_ONLY)
            b.edit(noteIdB, "Modifié sur B\n![Photo]($picture)")

            a.syncedWithFiles()
            b.syncedWithFiles()
            a.syncedWithFiles()

            assertEquals(emptyList(), a.conflicts())
            assertEquals(emptyList(), b.conflicts())
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY, b.note("Spec").mediaStorage)
            assertTrue(b.note("Spec").content.startsWith("Modifié sur B"))
            assertNull(b.fileOrNull(picture))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun sharedAttachmentStaysLocalWhileAnotherLocalNoteReferencesIt() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val folderId = a.folder("Partagés")
            a.file(video, videoBytes)
            val onlineNoteId = a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Note A",
                    content = "![Clip]($video)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            val localNoteId = a.note(folderId, "Note B", "![Même clip]($video)")

            a.syncedWithFiles()
            // Note B est locale : le fichier partagé reste sur le disque
            assertContentEquals(videoBytes, a.fileOrNull(video))

            // Quand Note B passe aussi en ligne uniquement, le fichier est libéré
            a.sync.applyNoteMediaStorage(localNoteId, NoteMediaStorage.ONLINE_ONLY)
            a.syncedWithFiles()
            assertNull(a.fileOrNull(video))
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY, a.note("Note A").mediaStorage)
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY, a.note("Note B").mediaStorage)
            assertNotNull(onlineNoteId)
        } finally {
            a.close()
        }
    }

    @Test
    fun individualDownloadAndEvictPersistAcrossSyncUntilRemoteNoteModeSwitches() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val folderId = a.folder("Médias")
            a.file(video, videoBytes)
            a.file(picture, pictureBytes)
            val noteIdA = a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Mix",
                    content = "![V]($video)\n![P]($picture)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            a.syncedWithFiles()
            b.syncedWithFiles()

            val noteIdB = b.note("Mix").id
            assertNull(b.fileOrNull(video))
            assertNull(b.fileOrNull(picture))

            // Téléchargement individuel d'une vidéo dans une note en ligne uniquement : reste gardé au sync suivant
            assertTrue(b.sync.downloadAttachmentLocally(video, noteIdB))
            assertContentEquals(videoBytes, b.fileOrNull(video))
            assertNull(b.fileOrNull(picture))
            b.syncedWithFiles()
            assertContentEquals(videoBytes, b.fileOrNull(video))

            // Éviction individuelle dans une note locale : reste évincé même après sync
            a.sync.applyNoteMediaStorage(noteIdA, NoteMediaStorage.LOCAL)
            a.syncedWithFiles()
            b.syncedWithFiles()
            assertContentEquals(pictureBytes, b.fileOrNull(picture))

            assertTrue(b.sync.evictAttachmentLocally(picture, noteIdB))
            assertNull(b.fileOrNull(picture))
            b.syncedWithFiles()
            assertNull(b.fileOrNull(picture))
            assertContentEquals(videoBytes, b.fileOrNull(video))

            // Un changement distant du mode de la note prime sur les choix individuels précédents
            a.sync.applyNoteMediaStorage(noteIdA, NoteMediaStorage.ONLINE_ONLY)
            a.syncedWithFiles()
            b.syncedWithFiles()
            assertNull(b.fileOrNull(video))
            assertNull(b.fileOrNull(picture))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun tempFetchDownloadsOnlyToTempAndCleanUpRemovesTempWithoutDeletingUnuploadedMedia() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val folderId = a.folder("Temporaire")
            a.file(video, videoBytes)
            a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Visionnage",
                    content = "![V]($video)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
                )
            )
            a.syncedWithFiles()
            assertNull(a.fileOrNull(video))

            // Téléchargement temporaire sur demande
            a.sync.fetchTempAttachments(setOf(video))
            withTimeout(5_000) { while (!a.storage.tempFileExists(video)) delay(10) }
            assertNull(a.fileOrNull(video))
            assertContentEquals(videoBytes, a.sync.readAttachmentBytesForExport(video))

            a.sync.clearTempAttachments()
            withTimeout(5_000) { while (a.storage.tempFileExists(video)) delay(10) }
            assertFalse(a.storage.tempFileExists(video))

            // Ajoute un fichier temporaire + un média local pas encore envoyé, puis vérifie cleanUpAtLaunch
            val pending = "0f5c7a52-2a43-4f6b-9a40-3d1f0c6e2b11.mp4"
            val pendingBytes = byteArrayOf(7, 8, 9)
            a.sync.fetchTempAttachments(setOf(video))
            withTimeout(5_000) { while (!a.storage.tempFileExists(video)) delay(10) }
            a.file(pending, pendingBytes)
            val noteRow = a.note("Visionnage")
            a.edit(noteRow.id, "![V]($video)\n![Local]($pending)")

            val noteFiles = NoteFiles(
                a.storage,
                a.database,
                DocumentFileRepositoryImp(a.database.documentFileDao()),
                a.vault,
                session = { a.session },
            )
            noteFiles.cleanUpAtLaunch()
            assertFalse(a.storage.tempFileExists(video))
            assertContentEquals(pendingBytes, a.fileOrNull(pending))
        } finally {
            a.close()
        }
    }

    @Test
    fun onlineOnlyLargeEvictsVideosAndFilesAtLeast3MbWhileKeepingImagesAndSmallFilesLocal() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val bigImage = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
            val smallVideo = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
            val smallPdf = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.pdf"
            val bigPdf = "93593688-7f1b-45eb-b03d-639ba4ec1cee.pdf"

            val bigImageBytes = ByteArray(LARGE_ATTACHMENT_THRESHOLD_BYTES.toInt() + 100) { 1 }
            val smallVideoBytes = ByteArray(1024) { 2 }
            val smallPdfBytes = ByteArray(100 * 1024) { 3 }
            val bigPdfBytes = ByteArray(LARGE_ATTACHMENT_THRESHOLD_BYTES.toInt()) { 4 }

            val folderId = a.folder("Mixte")
            a.file(bigImage, bigImageBytes)
            a.file(smallVideo, smallVideoBytes)
            a.file(smallPdf, smallPdfBytes)
            a.file(bigPdf, bigPdfBytes)
            a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Sélectif",
                    content = "![BigImg]($bigImage)\n![SmallVid]($smallVideo)\n![SmallPdf]($smallPdf)\n![BigPdf]($bigPdf)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY_LARGE,
                )
            )

            a.syncedWithFiles()
            // Sur A : image (>3Mo) et petit PDF (<3Mo) gardés en local ; petite vidéo et gros PDF (>=3Mo) évincés après upload
            assertContentEquals(bigImageBytes, a.fileOrNull(bigImage))
            assertContentEquals(smallPdfBytes, a.fileOrNull(smallPdf))
            assertNull(a.fileOrNull(smallVideo))
            assertNull(a.fileOrNull(bigPdf))
            assertEquals(4, drive.attachmentFiles().size)

            b.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_ONLINE_ONLY_LARGE, b.note("Sélectif").mediaStorage)
            // Sur B : image et petit PDF téléchargés ; vidéo et gros PDF restent en ligne uniquement sans être téléchargés
            assertContentEquals(bigImageBytes, b.fileOrNull(bigImage))
            assertContentEquals(smallPdfBytes, b.fileOrNull(smallPdf))
            assertNull(b.fileOrNull(smallVideo))
            assertNull(b.fileOrNull(bigPdf))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun videoPosterDownloadsFromDriveThumbnailAndSurvivesEvictionWhileOrphanPosterIsPruned() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val folderId = a.folder("Ciné")
            a.file(video, videoBytes)
            a.database.noteDao().insertLast(
                NoteEntity(
                    folderId = folderId,
                    title = "Bande-annonce",
                    content = "![Teaser]($video)",
                    mediaStorage = MEDIA_STORAGE_ONLINE_ONLY_LARGE,
                )
            )
            a.syncedWithFiles()
            val posterJpeg = byteArrayOf(-1, -40, -1, -39) // minimal JPEG header/trailer markers
            drive.attachmentFiles().single().thumbnailBytes = posterJpeg

            b.syncedWithFiles()
            assertNull(b.fileOrNull(video))

            val posterPath = b.sync.fetchVideoPoster(video)
            assertEquals(b.storage.posterPathOf(video), posterPath)
            assertTrue(b.storage.posterFileExists(video))
            assertContentEquals(posterJpeg, b.storage.files[posterPath])

            // Un poster orphelin sans note active est nettoyé au lancement tandis que le poster actif reste
            val orphan = "00000000-0000-4000-8000-000000000999.mp4"
            b.storage.savePosterFile(orphan, byteArrayOf(1, 2, 3))
            assertTrue(b.storage.posterFileExists(orphan))

            val noteFiles = NoteFiles(
                b.storage,
                b.database,
                DocumentFileRepositoryImp(b.database.documentFileDao()),
                b.vault,
                session = { b.session },
            )
            noteFiles.cleanUpAtLaunch()
            assertTrue(b.storage.posterFileExists(video))
            assertFalse(b.storage.posterFileExists(orphan))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun manualPlainVideoEvictionCapturesPosterBeforeDeletingLocalFile() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val posterJpeg = "MANUAL-PLAIN-POSTER".encodeToByteArray()
            a.onCaptureVideoPoster = { _, storedName ->
                a.storage.savePosterFile(storedName, posterJpeg)
            }
            val folderId = a.folder("Local")
            a.file(video, videoBytes)
            val noteId = a.note(folderId, "Clip", "![Clip]($video)")
            a.syncedWithFiles()
            assertFalse(a.storage.posterFileExists(video))

            assertTrue(a.sync.evictAttachmentLocally(video, noteId))
            assertNull(a.fileOrNull(video))
            assertTrue(a.storage.posterFileExists(video))
            assertContentEquals(posterJpeg, a.storage.files[a.storage.posterPathOf(video)])
        } finally {
            a.close()
        }
    }

    @Test
    fun sealedOnlineOnlyVideoCapturesEncryptedPosterAndExposesRemoteSizeAcrossDevices() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "Secret", "Texte")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "secret.mp4", videoBytes))
            val fileUuid = stored.substringBefore('.')
            val vaultA = a.vaultHere()
            a.type(noteId, "![Vidéo]($stored)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)

            val markerText = "SECRET-POSTER-BYTES-1234"
            val posterJpeg = markerText.encodeToByteArray()
            a.onCaptureVideoPoster = { filePath, _ ->
                vaultA.saveSealedPosterForShownPath(filePath, posterJpeg)
            }

            a.syncedWithFiles()

            // Sur A : la vidéo chiffrée est évincée après upload, mais sa miniature chiffrée est capturée et envoyée sur Drive
            val sealedFilesA = checkNotNull(a.sealedFiles)
            assertFalse(sealedFilesA.exists(sealedFilesA.sealedFileOf(containerUuid, fileUuid)))
            val posterOnDiskA = sealedFilesA.sealedPosterOf(containerUuid, fileUuid)
            assertTrue(sealedFilesA.exists(posterOnDiskA))
            assertFalse(markerText in sealedFilesA.readBytes(posterOnDiskA).decodeToString())

            val drivePosters = drive.files.values.filter {
                it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid &&
                    !drive.isTrashed(it)
            }
            assertEquals(1, drivePosters.size)
            val drivePosterBytes = checkNotNull(drivePosters.single().bytes)
            assertFalse(markerText in drivePosterBytes.decodeToString())
            assertTrue((a.sync.remoteAttachments.value[stored]?.sizeBytes ?: 0L) > 0L)

            // Sur B : déverrouillage -> la miniature chiffrée vient automatiquement, la vidéo reste en ligne uniquement, et la taille Drive est connue
            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()

            val sealedFilesB = checkNotNull(b.sealedFiles)
            assertFalse(sealedFilesB.exists(sealedFilesB.sealedFileOf(onB.uuid, fileUuid)))
            assertTrue(sealedFilesB.exists(sealedFilesB.sealedPosterOf(onB.uuid, fileUuid)))
            assertTrue((b.sync.remoteAttachments.value[stored]?.sizeBytes ?: 0L) > 0L)

            val shownPoster = checkNotNull(b.vaultHere().shownPosterPathOf(onB.uuid, stored))
            assertContentEquals(posterJpeg, b.vaultHere().openPicture(shownPoster))

            // Verrouillé sur B : impossible d'ouvrir la miniature sans clé
            b.lock(onB.id)
            assertNull(b.vaultHere().openPicture(shownPoster))
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun replacedSealedVideoPosterOnDeviceASyncsAndOverwritesOldPosterOnDeviceB() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "Secret", "Texte")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val stored = checkNotNull(a.vaultHere().sealNewFile(noteId, "secret.mp4", videoBytes))
            val fileUuid = stored.substringBefore('.')
            val vaultA = a.vaultHere()
            a.type(noteId, "![Vidéo]($stored)\n")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)

            val initialPoster = "FRAME-0-INITIAL-POSTER".encodeToByteArray()
            a.onCaptureVideoPoster = { filePath, _ ->
                vaultA.saveSealedPosterForShownPath(filePath, initialPoster)
            }
            a.syncedWithFiles()

            // Device B receives the initial frame-0 poster
            b.syncedWithFiles()
            val onB = b.containerNamed("Coffre")
            b.unlock(onB.id)
            b.syncedWithFiles()
            val shownPosterB = checkNotNull(b.vaultHere().shownPosterPathOf(onB.uuid, stored))
            assertContentEquals(initialPoster, b.vaultHere().openPicture(shownPosterB))

            // Device A chooses a custom preview frame (marks poster dirty + replaces on Drive)
            val customPoster = "FRAME-30S-CUSTOM-POSTER-UPDATED".encodeToByteArray()
            assertNotNull(vaultA.saveSealedPoster(containerUuid, stored, customPoster, markDirty = true))
            a.syncedWithFiles()

            // Device B syncs and must re-download the updated encrypted poster over its cached frame-0 poster
            val versionBefore = b.sync.localMediaVersion.value
            b.syncedWithFiles()
            assertTrue(b.sync.localMediaVersion.value > versionBefore, "Device B must bump localMediaVersion when a remote poster is replaced")
            assertContentEquals(
                customPoster,
                b.vaultHere().openPicture(shownPosterB),
                "Device B must overwrite its cached frame-0 poster with the updated custom frame from Drive",
            )
            // Only the newest poster remains active on Drive (the old copy was trashed)
            val activePosters = drive.files.values.filter {
                it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid &&
                    !drive.isTrashed(it)
            }
            assertEquals(1, activePosters.size)

            // Now save a real JPEG poster with an embedded encrypted timestamp marker:
            // Device B decrypts the timestamp privately with zero clear metadata in Drive appProperties.
            val jpegImage = java.awt.image.BufferedImage(32, 18, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val rawJpeg = java.io.ByteArrayOutputStream().also {
                javax.imageio.ImageIO.write(jpegImage, "jpg", it)
            }.toByteArray()
            val tagged = com.melanoxy.noteelus.core.platform.withPosterMillisMarker(rawJpeg, 42_500L)
            assertEquals(42_500L, com.melanoxy.noteelus.core.platform.readPosterMillisMarker(tagged))
            // Re-tagging replaces the COM segment without duplicating it and stays a valid decodable JPEG
            val retagged = com.melanoxy.noteelus.core.platform.withPosterMillisMarker(tagged, 91_200L)
            assertEquals(91_200L, com.melanoxy.noteelus.core.platform.readPosterMillisMarker(retagged))
            val decoded = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(retagged))
            assertEquals(32, decoded.width)
            assertEquals(18, decoded.height)

            assertNotNull(vaultA.saveSealedPoster(containerUuid, stored, rawJpeg, markDirty = true, posterMillis = 42_500L))
            a.syncedWithFiles()
            // Sync Device B while LOCKED first, then unlock and confirm timestamp is read from ciphertext
            b.vaultHere().lock(onB.id)
            b.syncedWithFiles()
            b.unlock(onB.id)
            assertEquals(
                42_500L,
                b.vaultHere().sealedPosterMillisOf(onB.uuid, stored),
                "Device B must recover the exact posterMillis from the encrypted JPEG after syncing while locked",
            )
            // Verify Drive appProperties never leaks posterMillis in plaintext (only kind, stored uuid, and zero-knowledge keyFp)
            val latestDrivePoster = drive.files.values.single {
                it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER &&
                    it.appProperties[DRIVE_STORED_NAME] == fileUuid &&
                    !drive.isTrashed(it)
            }
            assertEquals(setOf(DRIVE_KIND, DRIVE_STORED_NAME, DRIVE_SEALED_KEY_FP), latestDrivePoster.appProperties.keys)
        } finally {
            a.close()
            b.close()
        }
    }

    @Test
    fun concurrentSealedPosterUploadsPreserveAllDriveIdsAndOfflineUploadDoesNotCrash() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val box = a.container("Coffre")
            val noteId = a.noteIn(box, "Vidéos", "Texte")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val vaultA = a.vaultHere()

            val storedNames = (1..6).map { i ->
                val stored = checkNotNull(vaultA.sealNewFile(noteId, "video-$i.mp4", videoBytes))
                val poster = "POSTER-$i".encodeToByteArray()
                assertNotNull(vaultA.saveSealedPoster(containerUuid, stored, poster))
                stored
            }
            a.type(noteId, storedNames.joinToString("\n") { "![Vidéo]($it)" } + "\n")

            // Sync once so the sealed container folder exists on Drive
            a.synced()

            // Concurrently upload all 6 posters without prior posters on Drive
            storedNames.map { stored ->
                async(Dispatchers.IO) {
                    a.sync.uploadSealedVideoPoster(containerUuid, stored)
                }
            }.awaitAll()

            val filesA = checkNotNull(a.sealedFiles)
            val syncedMap = filesA.syncedPosterDriveIdsOf(containerUuid)
            val fileUuids = storedNames.map { it.substringBefore('.') }.toSet()
            assertEquals(fileUuids, syncedMap.keys)

            val uploadedPosters = drive.files.values.filter {
                it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_POSTER && !drive.isTrashed(it)
            }
            assertEquals(6, uploadedPosters.size)
            assertEquals(fileUuids, uploadedPosters.mapNotNull { it.appProperties[DRIVE_STORED_NAME] }.toSet())
            for (poster in uploadedPosters) {
                val uuid = poster.appProperties.getValue(DRIVE_STORED_NAME)
                assertEquals(poster.id, syncedMap[uuid])
            }

            // Offline replace upload must return cleanly without throwing an uncaught exception
            val firstStored = storedNames.first()
            assertNotNull(vaultA.saveSealedPoster(containerUuid, firstStored, "OFFLINE-POSTER".encodeToByteArray(), markDirty = true))
            drive.offline = true
            a.sync.uploadSealedVideoPoster(containerUuid, firstStored, replace = true)
        } finally {
            a.close()
        }
    }

    @Test
    fun evictAttachmentLocallyRefusesLanOrSharedSpaceOrPendingReseal() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            // 1. LAN space: evictAttachmentLocally must refuse because Drive does not back LAN Spaces.
            val lanSpaceId = a.repository.createSpace(
                name = "Salon",
                accentColor = null,
                driveAccountEmail = com.melanoxy.noteelus.core.database.entities.space.LAN_SPACE_ACCOUNT_SENTINEL,
            )
            a.repository.selectSpace(lanSpaceId, reopenLastNote = false)
            val lanFolder = a.folder("LANFolder")
            a.file(video, videoBytes)
            val lanNoteId = a.note(lanFolder, "LanClip", "![Clip]($video)")
            assertFalse(a.sync.evictAttachmentLocally(video, lanNoteId))
            assertNotNull(a.fileOrNull(video), "LAN space attachment must not be evicted")

            // 2. Sealed file whose Drive copy has a stale keyFp: evictAttachmentLocally must refuse
            //    while offline, and once online must auto-replace the stale Drive copy before evicting.
            val defaultSpace = a.repository.createSpace(
                name = "Personnel",
                accentColor = null,
                driveAccountEmail = null,
            )
            a.repository.selectSpace(defaultSpace, reopenLastNote = false)
            val box = a.container("Coffre")
            val sealedNoteId = a.noteIn(box, "Secret", "Texte")
            a.encrypt(box)
            val containerUuid = checkNotNull(a.database.sealedDao().container(box)).uuid
            val currentFp = checkNotNull(a.vaultHere().keyFingerprintOf(containerUuid))
            val stored = checkNotNull(a.vaultHere().sealNewFile(sealedNoteId, "secret.mp4", videoBytes))
            val fileUuid = stored.substringBefore('.')
            a.type(sealedNoteId, "![Secret]($stored)\n")
            a.syncedWithFiles()

            val staleRemote = drive.ofKind(DRIVE_KIND_SEALED_FILE).single {
                !drive.isTrashed(it) && it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            staleRemote.appProperties[DRIVE_SEALED_KEY_FP] = "00000000deadbeef"
            drive.offline = true
            assertFalse(a.sync.evictAttachmentLocally(stored, sealedNoteId))
            assertTrue(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(containerUuid, fileUuid)))

            drive.offline = false
            assertTrue(a.sync.evictAttachmentLocally(stored, sealedNoteId))
            assertFalse(checkNotNull(a.sealedFiles).exists(checkNotNull(a.sealedFiles).sealedFileOf(containerUuid, fileUuid)))
            assertTrue(drive.isTrashed(staleRemote), "Stale wrong-key Drive copy must be trashed before eviction")
            val freshRemote = drive.ofKind(DRIVE_KIND_SEALED_FILE).single {
                !drive.isTrashed(it) && it.appProperties[DRIVE_STORED_NAME] == fileUuid
            }
            assertEquals(currentFp, freshRemote.appProperties[DRIVE_SEALED_KEY_FP])
        } finally {
            a.close()
        }
    }

    @Test
    fun restartedDeviceSeedsRemoteSizesFromCacheSoEvictedLargeMp3StaysOnlineOnly() = runBlocking<Unit> {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        try {
            val mp3Name = "4179eae2-6fbc-4e6d-955c-58acfee8492e.mp3"
            val mp3Size = LARGE_ATTACHMENT_THRESHOLD_BYTES + 1024L
            val mp3Bytes = ByteArray(mp3Size.toInt()) { (it % 97).toByte() }
            val folderId = a.folder("Musique")
            a.file(mp3Name, mp3Bytes)
            val noteId = a.note(folderId, "Note 2", "![Justice - Starting From Zero]($mp3Name)")
            a.sync.applyNoteMediaStorage(noteId, NoteMediaStorage.ONLINE_ONLY_LARGE)
            a.syncedWithFiles()
            assertNull(a.fileOrNull(mp3Name), "MP3 >= 3MB should be evicted locally after upload")

            // Restart app on the same database without triggering a network file pass:
            // remoteAttachments must seed from driveRemoteFile cache so the pane shows OnlineOnly, never Missing.
            val restarted = a.restarted()
            restarted.sync.start()
            val waited = kotlinx.coroutines.withTimeoutOrNull(3_000) {
                while (restarted.sync.remoteAttachments.value[mp3Name]?.sizeBytes == null) {
                    delay(10)
                }
                true
            }
            assertEquals(true, waited, "remoteAttachments should hydrate cached MP3 size on startup")
            val knownSizes = restarted.sync.remoteAttachments.value.mapNotNull { (k, v) -> v.sizeBytes?.let { k to it } }.toMap()
            val items = com.melanoxy.noteelus.ui.screens.composition.attachmentItemsOf(
                key = "test",
                raw = "![Justice - Starting From Zero]($mp3Name)",
                storage = restarted.storage,
                noteMediaStorage = NoteMediaStorage.ONLINE_ONLY_LARGE,
                isDriveConnected = true,
                knownSizes = knownSizes,
            )
            val attachment = items?.singleOrNull() as? com.melanoxy.noteelus.ui.screens.composition.CompositionItem.Attachment
            assertNotNull(attachment)
            assertEquals(
                com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind.OnlineOnly,
                attachment.uiState.kind,
            )
            assertEquals(mp3Size, attachment.uiState.files.single().sizeBytes)
        } finally {
            a.close()
        }
    }

    @Test
    fun webForceOnlineOnlyMediaSkipsBulkDownloadWithoutMutatingDriveMetadata() = runBlocking<Unit> {
        val drive = FakeDrive()
        val desktop = SyncDevice(drive)
        val web = SyncDevice(drive, forceOnlineOnlyMedia = true)
        try {
            desktop.file(video, videoBytes)
            desktop.file(picture, pictureBytes)
            desktop.note(desktop.folder("Vacances"), "Album", "![Clip]($video)\n![Photo]($picture)")
            desktop.syncedWithFiles()

            // Web syncs the note whose mediaStorage is LOCAL on Desktop:
            // attachments must NOT be bulk-downloaded into browser RAM, and note.mediaStorage stays LOCAL.
            web.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_LOCAL, web.note("Album").mediaStorage)
            assertNull(web.fileOrNull(video), "Web must not bulk-download LOCAL video into RAM")
            assertNull(web.fileOrNull(picture), "Web must not bulk-download LOCAL picture into RAM")
            assertTrue(video in web.sync.remoteAttachments.value)
            assertTrue(picture in web.sync.remoteAttachments.value)

            // Syncing back to Desktop keeps LOCAL metadata and files intact.
            desktop.syncedWithFiles()
            assertEquals(MEDIA_STORAGE_LOCAL, desktop.note("Album").mediaStorage)
            assertContentEquals(videoBytes, desktop.fileOrNull(video))
            assertContentEquals(pictureBytes, desktop.fileOrNull(picture))

            // On-demand download on Web still works when the user opens a media item.
            assertTrue(web.sync.downloadAttachmentLocally(video))
            assertContentEquals(videoBytes, web.fileOrNull(video))
        } finally {
            web.close()
            desktop.close()
        }
    }
}
