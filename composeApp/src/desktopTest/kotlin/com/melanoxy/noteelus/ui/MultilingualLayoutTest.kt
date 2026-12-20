package com.melanoxy.noteelus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.data.local.domain.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.data.local.domain.model.FolderBranch
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.data.local.domain.model.SpaceBranch
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.ui.components.EmailNoteAttachmentItem
import com.melanoxy.noteelus.ui.components.EmailNoteDialogState
import com.melanoxy.noteelus.ui.components.NoteExportDialogState
import com.melanoxy.noteelus.ui.components.items.noteExport.EmailNoteDialogCard
import com.melanoxy.noteelus.ui.components.items.noteExport.NoteExportDialogCard
import com.melanoxy.noteelus.ui.screens.composition.NoteExportFormat
import com.melanoxy.noteelus.ui.screens.composition.NoteExportOptions
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.SharingSettingsCallbacks
import com.melanoxy.noteelus.ui.screens.settings.SharingSettingsPanel
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.utils.getString
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_dismiss_button
import noteelus.composeapp.generated.resources.email_dialog_confirm
import noteelus.composeapp.generated.resources.export_dialog_export_pdf
import noteelus.composeapp.generated.resources.export_dialog_send_email
import noteelus.composeapp.generated.resources.settings_sharing_refresh_all
import noteelus.composeapp.generated.resources.share_connect_link
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

class MultilingualLayoutTest {

    private val locales = listOf(
        Locale.ENGLISH,
        Locale.FRANCE,
        Locale.forLanguageTag("es"),
        Locale.forLanguageTag("pt"),
        Locale.forLanguageTag("ru"),
        Locale.forLanguageTag("tr"),
        Locale.SIMPLIFIED_CHINESE,
    )

    private fun sampleSpacesTree(): SpacesTree {
        val folder = FolderEntity(id = 1L, name = "Projet", uuid = "f-1")
        return SpacesTree(
            spaces = listOf(
                SpaceBranch(
                    space = SpaceEntity(id = 1L, name = "Personnel"),
                    tree = NotesTree(folders = listOf(FolderBranch(folder = folder, notes = emptyList()))),
                ),
            ),
        )
    }

    private fun sampleSharedOut(): List<SharedOutEntity> = listOf(
        SharedOutEntity(
            accountKey = "main",
            itemKind = SHARED_KIND_FOLDER,
            itemUuid = "f-1",
            driveFileId = "drv-1",
            manifestFileId = "man-1",
            shareUrl = "https://noteelus.example/f1",
            sharedAtMillis = 1_766_232_000_000L,
            accessMode = SHARED_MODE_UNIVERSAL,
        ),
    )

    private fun assertSingleLineHeight(scene: TestScene, label: String, locale: Locale, surface: String) {
        val match = scene.texts.firstOrNull { it.first == label } ?: return
        val height = match.second.height
        // At 11.5-13sp and density 1f, a single line is ~14-24px tall; >= 30px means it wrapped!
        assertTrue(
            height < 30f,
            "Text '$label' wrapped onto multiple lines (height=${height}px) in $locale on $surface",
        )
    }

    @Test
    fun sharingFooterNeverWrapsAcrossAllSevenLocalesAtNarrowWidths() = runBlocking {
        val prev = Locale.getDefault()
        try {
            for (locale in locales) {
                Locale.setDefault(locale)
                val refreshLabel = getString(Res.string.settings_sharing_refresh_all)
                val connectLabel = "+ ${getString(Res.string.share_connect_link)}"
                for (width in listOf(280, 360)) {
                    TestScene(width = width, height = 700, density = 1f) {
                        NoteeTheme(themeMode = ThemeMode.Light) {
                            Box(Modifier.fillMaxSize().background(Notee.colors.cardBg).padding(4.dp)) {
                                SharingSettingsPanel(
                                    sharedOutItems = sampleSharedOut(),
                                    sharedLinks = emptyList(),
                                    lanSpaces = emptyList(),
                                    lanRoomStatuses = emptyMap(),
                                    lanProtectedRoomUuids = emptySet(),
                                    discoveredLanPeers = emptyList(),
                                    spacesTree = sampleSpacesTree(),
                                    callbacks = SharingSettingsCallbacks(),
                                )
                            }
                        }
                    }.use { scene ->
                        repeat(3) { scene.renderFrame() }
                        assertSingleLineHeight(scene, refreshLabel, locale, "SharingSettingsPanel@${width}dp")
                        assertSingleLineHeight(scene, connectLabel, locale, "SharingSettingsPanel@${width}dp")
                    }
                }
            }
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun emailAndExportDialogFooterButtonsStaySingleLineAcrossAllSevenLocales() = runBlocking {
        val prev = Locale.getDefault()
        try {
            val open = NoteEditorState(
                folderId = 1L,
                noteId = 1L,
                textFieldValue = TextFieldValue("Hello world"),
                savedText = "Hello world",
                bufferId = 1L,
            )
            val emailState = EmailNoteDialogState(
                open = open,
                noteId = 1L,
                noteTitle = "Rapport",
                subject = "Rapport",
                attachments = listOf(
                    EmailNoteAttachmentItem("a.pdf", "Rapport.pdf", 44_200L, isOnlineOnly = false, isSelectable = true, isSelected = true),
                ),
            )
            val exportState = NoteExportDialogState(
                open = open,
                noteTitle = "Rapport",
                fileBaseName = "Rapport",
                options = NoteExportOptions(format = NoteExportFormat.Pdf),
                isRendering = false,
            )
            for (locale in locales) {
                Locale.setDefault(locale)
                val cancelLabel = getString(Res.string.dialog_box_dismiss_button)
                val emailConfirm = getString(Res.string.email_dialog_confirm)
                val exportEmail = getString(Res.string.export_dialog_send_email)
                val exportPdf = getString(Res.string.export_dialog_export_pdf)

                TestScene(width = 360, height = 720, density = 1f) {
                    NoteeTheme(themeMode = ThemeMode.Light) {
                        EmailNoteDialogCard(
                            state = emailState,
                            onSubjectChange = {},
                            onIncludeBodyChange = {},
                            onIncludePdfChange = {},
                            onToggleAttachment = {},
                            onSetAllAttachmentsSelected = {},
                            onConfirm = {},
                            onDismiss = {},
                        )
                    }
                }.use { scene ->
                    repeat(3) { scene.renderFrame() }
                    assertSingleLineHeight(scene, cancelLabel, locale, "EmailNoteDialogCard@360dp")
                    assertSingleLineHeight(scene, emailConfirm, locale, "EmailNoteDialogCard@360dp")
                }

                TestScene(width = 360, height = 720, density = 1f) {
                    NoteeTheme(themeMode = ThemeMode.Light) {
                        NoteExportDialogCard(
                            state = exportState,
                            isWide = false,
                            dialogWidth = 345.dp,
                            dialogHeight = 680.dp,
                            onUpdateOptions = {},
                            onResetOptions = {},
                            onRetryPreview = {},
                            onConfirm = {},
                            onDismiss = {},
                            onEmail = {},
                        )
                    }
                }.use { scene ->
                    repeat(3) { scene.renderFrame() }
                    assertSingleLineHeight(scene, cancelLabel, locale, "NoteExportDialogCard@360dp")
                    assertSingleLineHeight(scene, exportEmail, locale, "NoteExportDialogCard@360dp")
                    assertSingleLineHeight(scene, exportPdf, locale, "NoteExportDialogCard@360dp")
                }
            }
        } finally {
            Locale.setDefault(prev)
        }
    }
}
