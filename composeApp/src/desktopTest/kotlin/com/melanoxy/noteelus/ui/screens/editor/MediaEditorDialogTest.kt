package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.services.DesktopMediaEditorEngine
import com.melanoxy.noteelus.data.services.MediaEditorEngine
import com.melanoxy.noteelus.data.services.VideoAudioTrack
import com.melanoxy.noteelus.data.vault.uuidsIn
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_menu_edit_video
import noteelus.composeapp.generated.resources.composition_picture_options
import noteelus.composeapp.generated.resources.composition_video_seek
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_new_files
import noteelus.composeapp.generated.resources.dialog_box_confirm_add_old_files
import noteelus.composeapp.generated.resources.dialog_box_edit_before_import
import noteelus.composeapp.generated.resources.dialog_box_hint_legend
import noteelus.composeapp.generated.resources.media_editor_add
import noteelus.composeapp.generated.resources.media_editor_back
import noteelus.composeapp.generated.resources.media_editor_image_title
import noteelus.composeapp.generated.resources.media_editor_reset
import noteelus.composeapp.generated.resources.media_editor_rotate_right
import noteelus.composeapp.generated.resources.media_editor_save
import noteelus.composeapp.generated.resources.media_editor_video_cut_segment
import noteelus.composeapp.generated.resources.media_editor_video_restart
import noteelus.composeapp.generated.resources.media_editor_video_set_end
import noteelus.composeapp.generated.resources.media_editor_video_set_start
import noteelus.composeapp.generated.resources.media_editor_video_split
import noteelus.composeapp.generated.resources.media_editor_video_step_back
import noteelus.composeapp.generated.resources.media_editor_video_step_forward
import noteelus.composeapp.generated.resources.media_editor_video_title
import noteelus.composeapp.generated.resources.toolbar_media
import noteelus.composeapp.generated.resources.toolbar_undo
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.io.File
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class MediaEditorDialogTest {

    private val tempDir = createTempDirectory("media-editor-ui-test").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val fakeEngine = object : MediaEditorEngine by DesktopMediaEditorEngine() {
        override val supportsVideoExport: Boolean = true
        override fun supportsVideoExportFor(fileName: String): Boolean = true
        var lastExportRanges: List<LongRange>? = null
        var lastPreviewRanges: List<LongRange>? = null
        var previewRenderCount: Int = 0
        var lastSelectedAudioTrackIndex: Int? = null
        var probeAudioTracks: List<VideoAudioTrack> = emptyList()
        override suspend fun probeVideoAudioTracks(sourcePath: String): List<VideoAudioTrack> = probeAudioTracks
        override suspend fun probeVideoPoster(sourcePath: String, maxWidth: Int, atMillis: Long) =
            com.melanoxy.noteelus.data.services.VideoPoster(picture = null, width = 1280, height = 720, durationMillis = 75_000L)
        override suspend fun exportVideoSegments(
            sourcePath: String,
            keptRanges: List<LongRange>,
            outputPath: String,
            selectedAudioTrackIndex: Int?,
            onProgress: (Float) -> Unit,
        ): Result<Unit> {
            lastExportRanges = keptRanges
            lastSelectedAudioTrackIndex = selectedAudioTrackIndex
            File(outputPath).apply {
                parentFile?.mkdirs()
                writeBytes("FAKE-EDITED-MP4".encodeToByteArray())
            }
            return Result.success(Unit)
        }
        override suspend fun exportVideoPreview(
            sourcePath: String,
            keptRanges: List<LongRange>,
            outputPath: String,
            selectedAudioTrackIndex: Int?,
            maxWidth: Int,
        ): Result<Unit> {
            previewRenderCount++
            lastPreviewRanges = keptRanges
            File(outputPath).apply {
                parentFile?.mkdirs()
                writeBytes("FAKE-PREVIEW-MP4".encodeToByteArray())
            }
            return Result.success(Unit)
        }
    }
    private val app = EditorTestApp(withVault = true, mediaEditorEngine = fakeEngine)
    private val locale = Locale.getDefault()

    @BeforeTest
    fun french() {
        Locale.setDefault(Locale.FRANCE)
        app.fileStorageManager.folder = File(tempDir, "storage").apply { mkdirs() }.absolutePath
    }

    @AfterTest
    fun close() {
        Locale.setDefault(locale)
        scope.cancel()
        app.close()
        tempDir.deleteRecursively()
    }

    private fun scene() = TestScene { App(AppConfiguration(960.dp, 720.dp)) }

    private fun hasText(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true }

    private fun described(label: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text == label } == true }

    private fun TestScene.editableTexts(): List<String> {
        val found = mutableListOf<String>()
        allBoundsOf { node ->
            node.config.getOrNull(SemanticsProperties.EditableText)?.let { found += it.text }
            false
        }
        return found
    }

    private suspend fun TestScene.typeInto(label: String, text: String) {
        clickOn {
            it.config.getOrNull(SemanticsProperties.EditableText) != null &&
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }
        typeText(text)
        app.settle()
    }

    private suspend fun TestScene.typeIntoOutlineField(label: String, text: String) {
        clickOn {
            it.config.getOrNull(SemanticsProperties.EditableText) != null &&
                it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == label } == true
        }
        typeText(text)
        app.settle()
    }

    private fun createSamplePng(name: String = "photo.png", w: Int = 80, h: Int = 40): File {
        val surface = Surface.makeRasterN32Premul(w, h)
        val c = surface.canvas
        c.drawRect(Rect.makeXYWH(0f, 0f, w.toFloat(), h.toFloat()), Paint().apply { color = 0xFF3366CC.toInt() })
        c.drawRect(Rect.makeXYWH(0f, 0f, w / 2f, h / 2f), Paint().apply { color = 0xFFE65100.toInt() })
        val bytes = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        return File(tempDir, name).apply { writeBytes(bytes) }
    }

    private suspend fun TestScene.openJoinDialog() {
        app.waitUntil("App listens", 10_000) { app.noteeManager.isListenedTo }
        app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_media }.action!!() }
        app.waitUntil("Join dialog shown") { boundsOf(hasText(getString(Res.string.dialog_box_edit_before_import))) != null }
        app.settle()
    }

    @Test
    fun joinDialogShowsEditFileButtonAndCancellingPickerKeepsDialogOpen() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "Une note" to "Texte")
        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            val oldFilesBounds = assertNotNull(screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_old_files))))
            val newFilesBounds = assertNotNull(screen.boundsOf(hasText(getString(Res.string.dialog_box_confirm_add_new_files))))
            assertNotNull(screen.boundsOf(hasText(getString(Res.string.dialog_box_edit_before_import))))
            assertTrue(oldFilesBounds.right <= newFilesBounds.left, "Left/right footer buttons expected")

            // Enabling "Edit before import" then clicking "Add new files" keeps Join dialog open and waits for picker
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.waitUntil("Media picker requested via FilePicker") { app.filePicker.requests.isNotEmpty() }
            val requestedExtensions = app.filePicker.requests.last()
            assertTrue("png" in requestedExtensions && "mp4" in requestedExtensions, "Expected image/video extensions, got $requestedExtensions")
            app.settle()
            assertNotNull(screen.boundsOf(hasText(getString(Res.string.dialog_box_edit_before_import))))

            // Cancelling the OS file picker leaves Join dialog open
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(null) }
            app.settle()
            assertNotNull(screen.boundsOf(hasText(getString(Res.string.dialog_box_edit_before_import))))
        }
    }

    @Test
    fun editImageRotateAndImportIntoPlainNoteAndUndo() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "Voyage" to "Bonjour")
        val pngFile = createSamplePng("plage.png", 80, 40)

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Bonjour")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(pngFile)) }
            app.waitUntil("Image editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_image_title))) != null
            }
            app.settle()

            // Verify subtitle shows original dimensions 80 x 40
            assertNotNull(screen.boundsOf(hasText("plage.png · 80 × 40")))

            // Rotate 90 degrees clockwise -> dimensions become 40 x 80 and Reset appears
            screen.clickOn(described(getString(Res.string.media_editor_rotate_right)))
            app.settle()
            assertNotNull(screen.boundsOf(hasText("plage.png · 80 × 40 → 40 × 80")))
            assertNotNull(screen.boundsOf(hasText(getString(Res.string.media_editor_reset))))

            // Type legend and click Add
            screen.typeInto(getString(Res.string.dialog_box_hint_legend), "Vue tournée")
            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Edited image inserted") {
                app.editorText.contains("![plage](")
            }
            assertEquals("Vue tournée", app.joinedFiles().single().fileDescription)

            val storedName = app.fileStorageManager.files.keys.single { it.endsWith(".png") }
            val storedBytes = app.fileStorageManager.files.getValue(storedName)
            val storedSize = DesktopMediaEditorEngine().probeImageSize(storedBytes)
            assertEquals(40 to 80, storedSize)

            // Single undo step reverts insertion
            app.ui { app.editorViewModel.editorUiState.toolbarItemList.value.single { it.labelResourceId == Res.string.toolbar_undo }.action!!() }
            app.waitForEditorText("Bonjour")
        }
    }

    @Test
    fun editedImageInsideEncryptedContainerIsSealedNeverPlain() = runBlocking<Unit> {
        val vault = checkNotNull(app.vault)
        val coffre = app.noteRepository.createContainer("Coffre")
        vault.encrypt(coffre, "secret".toCharArray())
        val uuid = checkNotNull(app.database.sealedDao().container(coffre)).uuid
        val noteId = app.noteRepository.createNote(NotePlace.Container(coffre), "Confidentiel", "Texte", Uuid.random().toString())
        val pngFile = createSamplePng("secret.png", 60, 30)

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(noteId)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(pngFile)) }
            app.waitUntil("Image editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_image_title))) != null
            }
            app.settle()

            screen.clickOn(described(getString(Res.string.media_editor_rotate_right)))
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Sealed image inserted") {
                app.editorText.contains(".png)")
            }

            // No plain file on disk and no DocumentFileEntity row in DB
            assertTrue(app.fileStorageManager.files.isEmpty(), "No plain file may exist for encrypted container")
            assertTrue(app.joinedFiles().isEmpty(), "No DocumentFile row may exist in clear")
            assertEquals(1, vault.sealedFilesHere(uuid).size)
        }
    }

    @Test
    fun backButtonRestoresJoinDialogWithLegendAndLockClosesEditor() = runBlocking<Unit> {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val (_, notes) = app.folder("Notes", "Note" to "Texte")
        val pngFile = createSamplePng("test.png", 50, 50)

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.typeIntoOutlineField(getString(Res.string.dialog_box_hint_legend), "Ma légende")
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(pngFile)) }
            app.waitUntil("Image editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_image_title))) != null
            }
            app.settle()

            // Back returns to Join dialog with legend preserved
            screen.clickOn(described(getString(Res.string.media_editor_back)))
            app.waitUntil("Back to Join dialog") {
                screen.boundsOf(hasText(getString(Res.string.dialog_box_edit_before_import))) != null
            }
            assertTrue("Ma légende" in screen.editableTexts(), "legend preserved: ${screen.editableTexts()}")

            // Re-open editor (edit toggle stays ON) and trigger AppLock -> editor closes cleanly without writing
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(pngFile)) }
            app.waitUntil("Image editor shown again") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_image_title))) != null
            }
            assertTrue(lock.setPassword("1234", lockNow = true))
            app.waitUntil("Editor closed on lock") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_image_title))) == null
            }
            assertEquals("Texte", app.editorText)
        }
    }

    private fun TestScene.stepTenths(steps: Int, forward: Boolean = true) {
        val desc = runBlocking {
            getString(if (forward) Res.string.media_editor_video_step_forward else Res.string.media_editor_video_step_back)
        }
        repeat(steps) { clickOn(described(desc)) }
    }

    @Test
    fun editVideoSplitCutAndExportWritesEditedVideoToNote() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "VideoNote" to "Début")
        val videoFile = File(tempDir, "clip.mp4").apply { writeBytes("RAW-MP4".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Début")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(videoFile)) }
            app.waitUntil("Video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            // Seek forward 2 seconds, split, cut second segment, export
            screen.stepTenths(20, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_split)))
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_cut_segment)))
            app.settle()

            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Edited video written to note") {
                app.editorText.contains(".mp4)")
            }

            assertEquals(listOf(0L..2_000L), fakeEngine.lastExportRanges)
            val storedName = app.fileStorageManager.files.keys.single { it.endsWith(".mp4") }
            assertEquals("FAKE-EDITED-MP4", app.fileStorageManager.files.getValue(storedName).decodeToString())
            val uuid = mutableSetOf<String>()
            uuidsIn(app.editorText, uuid)
            assertFalse(uuid.isEmpty())
        }
    }

    @Test
    fun editExistingVideoViaThreeDotMenuReplacesEmbedAndSupportsUndo() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "ExistingVideo" to "![Vacances](v.mp4){w=70% poster=10s}")
        val storage = app.fileStorageManager.getStoragePath()
        val origBytes = "ORIG-MP4".encodeToByteArray()
        app.fileStorageManager.files["$storage/v.mp4"] = origBytes
        File(storage, "v.mp4").writeBytes(origBytes)

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("![Vacances](v.mp4){w=70% poster=10s}")

            val seekLabel = getString(Res.string.composition_video_seek)
            app.waitUntil("Video card rendered") {
                screen.boundsOf(described(seekLabel)) != null
            }
            val seekBounds = screen.boundsOf(described(seekLabel))!!
            screen.hoverAt(seekBounds.left + seekBounds.width / 2f, (seekBounds.top - 24f).coerceAtLeast(10f))
            screen.clockMillis += 1_000
            screen.renderFrame()

            val optionsLabel = getString(Res.string.composition_picture_options)
            app.waitUntil("Options button shows") {
                screen.boundsOf(described(optionsLabel))?.isEmpty == false
            }
            screen.clickOn(described(optionsLabel))
            screen.renderFrame()

            val editVideoLabel = getString(Res.string.composition_menu_edit_video)
            app.waitUntil("Edit video menu entry shows") {
                screen.boundsOf(hasText(editVideoLabel)) != null
            }
            screen.clickOn(hasText(editVideoLabel))
            app.waitUntil("Post-import video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            // Existing caption loaded and Back arrow hidden (no Join step to return to)
            assertTrue("Vacances" in screen.editableTexts(), "caption should be prefilled: ${screen.editableTexts()}")
            assertEquals(null, screen.boundsOf(described(getString(Res.string.media_editor_back))))

            // Split at +2s and cut the second segment, then click Enregistrer
            screen.stepTenths(20, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_split)))
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_cut_segment)))
            app.settle()

            screen.clickOn(hasText(getString(Res.string.media_editor_save)))
            app.waitUntil("Edited video replaced original embed") {
                app.editorText != "![Vacances](v.mp4){w=70% poster=10s}" && app.editorText.contains(".mp4)")
            }
            app.waitUntil("Video editor dialog closed before undo") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) == null
            }

            assertEquals(listOf(0L..2_000L), fakeEngine.lastExportRanges)
            assertTrue(app.editorText.contains("{w=70%}"), "Expected w=70% preserved in: ${app.editorText}")
            assertFalse(app.editorText.contains("poster="), "Expected stale poster stripped in: ${app.editorText}")
            assertFalse(app.editorText.contains("(v.mp4)"), "Expected new stored file in: ${app.editorText}")

            // Undo restores original embed intact
            screen.clickOn(described(getString(Res.string.toolbar_undo)))
            app.waitForEditorText("![Vacances](v.mp4){w=70% poster=10s}")
        }
    }

    @Test
    fun multiAudioTrackSelectionAndTimelineZoomWorkInVideoEditor() = runBlocking<Unit> {
        fakeEngine.probeAudioTracks = listOf(
            VideoAudioTrack(0, language = "eng", title = "Stereo AAC 2.0", codec = "aac", channels = 2, isDefault = true),
            VideoAudioTrack(1, language = "fra", title = "Commentaire", codec = "aac", channels = 2, isDefault = false),
        )
        val (_, notes) = app.folder("Notes", "MkvAudio" to "Texte")
        val mkvFile = File(tempDir, "film.mp4").apply { writeBytes("RAW-MP4".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(mkvFile)) }
            app.waitUntil("Video editor shown with audio selector") {
                screen.boundsOf(hasText("ENG · Stereo AAC 2.0")) != null &&
                    screen.boundsOf(hasText("1×")) != null
            }

            // Timeline zoom + and -
            screen.clickOn(hasText("+"))
            app.waitUntil("Timeline zoomed to 2x") {
                screen.boundsOf(hasText("2×")) != null
            }
            screen.clickOn(hasText("−"))
            app.waitUntil("Timeline zoomed back to 1x") {
                screen.boundsOf(hasText("1×")) != null
            }

            // Switch to Track 2 and confirm without cutting timeline -> exports with selectedAudioTrackIndex = 1
            screen.clickOn(hasText("ENG · Stereo AAC 2.0"))
            app.waitUntil("Audio menu shows Track 2") {
                screen.boundsOf(hasText("FRA · Commentaire · AAC 2.0")) != null
            }
            screen.clickOn(hasText("FRA · Commentaire · AAC 2.0"))
            app.settle()

            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Exported video inserted") {
                app.editorText.contains(".mp4)")
            }
            assertEquals(1, fakeEngine.lastSelectedAudioTrackIndex)
        }
    }

    @Test
    fun twoSplitsSelectAndCutMiddlePassageWithoutCuttingTail() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "MiddleCut" to "Texte")
        val videoFile = File(tempDir, "clip.mp4").apply { writeBytes("RAW-MP4".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(videoFile)) }
            app.waitUntil("Video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            // Seek to +2s, split; seek to +5s, split -> newly framed [2s..5s] is auto-selected
            screen.stepTenths(20, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_split)))
            app.settle()

            screen.stepTenths(30, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_split)))
            app.settle()

            // Click Cut passage directly without manually re-selecting
            screen.clickOn(hasText(getString(Res.string.media_editor_video_cut_segment)))
            app.settle()

            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Exported video inserted") {
                app.editorText.contains(".mp4)")
            }
            assertEquals(listOf(0L..2_000L, 5_000L..75_000L), fakeEngine.lastExportRanges)
        }
    }

    @Test
    fun setStartHereAndSetEndHereSnapTrimHandlesToPlayhead() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "SetStartEnd" to "Texte")
        val videoFile = File(tempDir, "clip.mp4").apply { writeBytes("RAW-MP4".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(videoFile)) }
            app.waitUntil("Video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            screen.stepTenths(20, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_set_start)))
            app.settle()

            screen.stepTenths(30, forward = true)
            app.settle()
            app.waitUntil("Tenths timecode displayed") {
                screen.boundsOf(hasText("00:05.0 / 01:15.0")) != null
            }
            screen.clickOn(hasText(getString(Res.string.media_editor_video_set_end)))
            app.settle()

            screen.clickOn(hasText(getString(Res.string.media_editor_add)))
            app.waitUntil("Exported video inserted") {
                app.editorText.contains(".mp4)")
            }
            assertEquals(listOf(2_000L..5_000L), fakeEngine.lastExportRanges)
        }
    }

    @Test
    fun spacebarPlaysFutureResultSkippingCutsAndRespectsCaptionFocus() = runBlocking<Unit> {
        val (_, notes) = app.folder("Notes", "SpaceNative" to "Texte")
        val videoFile = File(tempDir, "clip.mp4").apply { writeBytes("RAW-MP4".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(videoFile)) }
            app.waitUntil("Video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            val fakeVideo = app.videoPlayer.loaded.single()
            assertFalse(fakeVideo.isPlaying)

            // Cut [0..2s], then step back to 0s so child buttons are clicked right before Space
            screen.stepTenths(20, forward = true)
            app.settle()
            screen.clickOn(hasText(getString(Res.string.media_editor_video_set_start)))
            app.settle()
            screen.stepTenths(20, forward = false)
            app.waitUntil("Playhead back at start") {
                screen.boundsOf(hasText("00:00.0 / 01:15.0")) != null
            }
            app.settle()

            // Space jumps past the cut [0..2s] and plays from 2_000ms
            screen.pressKey(Key.Spacebar)
            app.waitUntil("Video plays from kept start after Spacebar") {
                fakeVideo.isPlaying && fakeVideo.positionMillis >= 2_000L
            }

            // Space again pauses
            screen.pressKey(Key.Spacebar)
            app.waitUntil("Video pauses on second Spacebar") {
                !fakeVideo.isPlaying
            }

            // Advance then click Restart button -> jumps to first kept start (2_000ms) and plays
            screen.stepTenths(5, forward = true)
            app.settle()
            screen.clickOn(described(getString(Res.string.media_editor_video_restart)))
            app.waitUntil("Restart button plays from kept start") {
                fakeVideo.isPlaying && fakeVideo.positionMillis == 2_000L
            }
            screen.pressKey(Key.Spacebar)
            app.waitUntil("Video pauses after restart check") {
                !fakeVideo.isPlaying
            }

            // Focusing the caption field lets Space type normally instead of playing video
            val hintLegend = getString(Res.string.dialog_box_hint_legend)
            screen.clickOn {
                it.config.getOrNull(SemanticsProperties.EditableText) != null &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(hintLegend) == true
            }
            app.settle()
            screen.pressKey(Key.Spacebar)
            app.settle()
            assertFalse(fakeVideo.isPlaying)
        }
    }

    @Test
    fun spacebarOnMkvRendersAndPlaysPreviewClip() = runBlocking<Unit> {
        app.videoPlayer.opensOutside += "mkv"
        val (_, notes) = app.folder("Notes", "SpaceMkv" to "Texte")
        val mkvFile = File(tempDir, "movie.mkv").apply { writeBytes("RAW-MKV".encodeToByteArray()) }

        scene().use { screen ->
            app.noteRepository.noteEditorSession.openNote(notes.single().id)
            app.waitForEditorText("Texte")
            screen.openJoinDialog()
            screen.clickOn(hasText(getString(Res.string.dialog_box_edit_before_import)))
            screen.clickOn(hasText(getString(Res.string.dialog_box_confirm_add_new_files)))
            app.settle()
            app.ui { app.editorViewModel.editorUiState.onSelectedMediaToEdit(PlatformFile(mkvFile)) }
            app.waitUntil("MKV video editor shown") {
                screen.boundsOf(hasText(getString(Res.string.media_editor_video_title))) != null
            }
            app.settle()

            assertEquals(0, app.videoPlayer.loaded.size)
            screen.pressKey(Key.Spacebar)
            app.waitUntil("MKV preview clip rendered and playing") {
                fakeEngine.previewRenderCount == 1 && app.videoPlayer.loaded.singleOrNull()?.isPlaying == true
            }

            screen.pressKey(Key.Spacebar)
            app.waitUntil("MKV preview clip paused") {
                app.videoPlayer.loaded.single().isPlaying.not()
            }
        }
    }
}
