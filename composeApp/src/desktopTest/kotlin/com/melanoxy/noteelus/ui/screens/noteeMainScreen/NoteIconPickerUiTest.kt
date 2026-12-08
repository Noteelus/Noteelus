package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.allNotes
import com.melanoxy.noteelus.ui.components.fileTree.Bonsai
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerTree
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.explorerMenuEntries
import com.melanoxy.noteelus.ui.components.fileTree.explorerSelectionMenuEntries
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.components.items.noteIconPicker.NoteIconPickerContent
import com.melanoxy.noteelus.ui.components.items.noteIconPicker.NoteIconPickerDialog
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabMenuAction
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.ui.components.items.noteeTab.forNote
import com.melanoxy.noteelus.ui.components.items.noteeTab.noteTabMenuEntries
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_menu_icon
import noteelus.composeapp.generated.resources.note_icon_picker_apply
import noteelus.composeapp.generated.resources.note_icon_picker_reset
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteIconPickerUiTest {

    @Test
    fun explorerSingleSelectionAndTabMenusOfferIconAction() = runBlocking<Unit> {
        val iconMenuLabel = getString(Res.string.explorer_menu_icon)
        val folder = FolderEntity(id = 1L, name = "Projets")
        val note1 = NoteEntity(id = 10L, folderId = 1L, title = "Note A", content = "")
        val note2 = NoteEntity(id = 11L, folderId = 1L, title = "Note B", content = "")
        val element1 = NoteElement(id = 10L, name = "Note A", folderEntity = folder, noteEntity = note1)
        val element2 = NoteElement(id = 11L, name = "Note B", folderEntity = folder, noteEntity = note2)
        val singleActions = mutableListOf<ActionBarAction>()
        val multiActions = mutableListOf<ActionBarAction>()
        val tabActions = mutableListOf<NoteTabMenuAction>()

        val scene = TestScene(400, 300) {
            NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                val singleEntries = explorerMenuEntries(
                    element = element1,
                    hasSomethingToPaste = false,
                    onAction = { singleActions += it },
                )
                val singleIconEntry = singleEntries.filterIsInstance<NoteeMenuEntry.Action>()
                    .singleOrNull { it.label == iconMenuLabel }
                assertNotNull(singleIconEntry)
                singleIconEntry.onClick()

                val multiEntries = explorerSelectionMenuEntries(
                    rows = listOf(element1, element2),
                    onAction = { multiActions += it },
                )
                val multiIconEntry = multiEntries.filterIsInstance<NoteeMenuEntry.Action>()
                    .singleOrNull { it.label == iconMenuLabel }
                assertNotNull(multiIconEntry)
                multiIconEntry.onClick()

                val tabEntries = noteTabMenuEntries(
                    tab = NoteTabStateItem(index = 0, noteId = 10L, title = "Note A", selected = true),
                    onAction = { tabActions += it },
                )
                val tabIconEntry = tabEntries.filterIsInstance<NoteeMenuEntry.Action>()
                    .singleOrNull { it.label == iconMenuLabel }
                assertNotNull(tabIconEntry)
                tabIconEntry.onClick()
            }
        }
        try {
            scene.renderFrame()
            assertTrue(singleActions.any { it == ActionBarAction.OpenNoteIconPicker(listOf(10L)) })
            assertTrue(multiActions.any { it == ActionBarAction.OpenNoteIconPicker(listOf(10L, 11L)) })
            assertTrue(tabActions.contains(NoteTabMenuAction.ChangeIcon))
            assertEquals(ActionBarAction.OpenNoteIconPicker(listOf(10L)), NoteTabMenuAction.ChangeIcon.forNote(10L))
        } finally {
            scene.close()
        }
    }

    @Test
    fun noteIconPickerDialogSelectsIconWithoutColorsAndResetUpdatesViewModel() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Travail"))
            val noteA = app.noteDao.insertLast(NoteEntity(folderId = folderId, title = "Roadmap", content = ""))
            val noteB = app.noteDao.insertLast(NoteEntity(folderId = folderId, title = "Budget", content = ""))
            app.waitUntil("notes appear in spaces tree") {
                val allIds = app.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow.value.spaces
                    .flatMap { it.tree.allNotes() }.map { it.id }.toSet()
                noteA in allIds && noteB in allIds
            }

            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteIconPicker(listOf(noteA))) }
            app.waitUntil("icon picker opens") { app.sharedComponentViewModel.noteIconPickerStateFlow.value != null }

            val applyLabel = getString(Res.string.note_icon_picker_apply)
            val resetLabel = getString(Res.string.note_icon_picker_reset)
            val scene = TestScene(800, 720) {
                val pickerState by app.sharedComponentViewModel.noteIconPickerStateFlow.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 720.dp)) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize()) {
                            pickerState?.let { state ->
                                NoteIconPickerDialog(
                                    state = state,
                                    onApply = { icon -> app.sharedComponentViewModel.applyNoteIcon(state.noteIds, icon) },
                                    onDismiss = { app.sharedComponentViewModel.dismissNoteIconPicker() },
                                )
                            }
                        }
                    }
                }
            }
            try {
                scene.renderFrame()
                assertNull(
                    scene.boundsOf {
                        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("note_icon_color_") == true
                    },
                    "Colour swatches must not be shown",
                )
                scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_rocket" }
                scene.renderFrame()
                scene.clickOn { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyLabel } == true
                }
                scene.renderFrame()

                app.waitUntil("note A icon updated") {
                    val saved = app.noteDao.getNoteById(noteA).first()
                    saved?.icon == NoteIcon.Rocket.wireValue && saved.iconColor == null
                }
                assertNull(app.sharedComponentViewModel.noteIconPickerStateFlow.value)

                // Re-open on note A -> Reset clears icon back to null
                app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteIconPicker(listOf(noteA))) }
                app.waitUntil("icon picker re-opens") { app.sharedComponentViewModel.noteIconPickerStateFlow.value != null }
                scene.renderFrame()
                scene.clickOn { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == resetLabel } == true
                }
                scene.renderFrame()
                scene.clickOn { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyLabel } == true
                }
                scene.renderFrame()
                app.waitUntil("note A icon reset to default") {
                    val saved = app.noteDao.getNoteById(noteA).first()
                    saved != null && saved.icon == null && saved.iconColor == null
                }

                // Multi-note apply updates both notes together
                app.ui { app.sharedComponentViewModel.applyNoteIcon(listOf(noteA, noteB), NoteIcon.Terminal.wireValue) }
                app.waitUntil("both notes updated") {
                    val a = app.noteDao.getNoteById(noteA).first()
                    val b = app.noteDao.getNoteById(noteB).first()
                    a?.icon == NoteIcon.Terminal.wireValue && a.iconColor == null &&
                        b?.icon == NoteIcon.Terminal.wireValue && b.iconColor == null
                }
            } finally {
                scene.close()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun noteIconPickerFiltersByLocalizedLabelAndCategory() = runBlocking<Unit> {
        val app = EditorTestApp()
        try {
            val folderId = app.folderDao.upsert(FolderEntity(name = "Travail"))
            val noteId = app.noteDao.insertLast(NoteEntity(folderId = folderId, title = "Architecture", content = ""))
            app.waitUntil("note appears in spaces tree") {
                app.sharedComponentViewModel.actionBarUiState.spacesTreeStateFlow.value.spaces
                    .flatMap { it.tree.allNotes() }.any { it.id == noteId }
            }

            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteIconPicker(listOf(noteId))) }
            app.waitUntil("icon picker opens") { app.sharedComponentViewModel.noteIconPickerStateFlow.value != null }

            val applyLabel = getString(Res.string.note_icon_picker_apply)
            val scene = TestScene(800, 720) {
                val pickerState by app.sharedComponentViewModel.noteIconPickerStateFlow.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 720.dp)) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize()) {
                            pickerState?.let { state ->
                                NoteIconPickerDialog(
                                    state = state,
                                    onApply = { icon -> app.sharedComponentViewModel.applyNoteIcon(state.noteIds, icon) },
                                    onDismiss = { app.sharedComponentViewModel.dismissNoteIconPicker() },
                                )
                            }
                        }
                    }
                }
            }
            try {
                scene.renderFrame()
                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_star" })

                scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_picker_search" }
                scene.typeText("anchor")
                scene.renderFrame()

                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_anchor" })
                assertNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_star" })

                // Clear restores all sections
                scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_picker_clear_search" }
                scene.renderFrame()
                assertNotNull(scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_star" })

                // Filter again and apply
                scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_picker_search" }
                scene.typeText("anchor")
                scene.renderFrame()
                scene.clickOn { it.config.getOrNull(SemanticsProperties.TestTag) == "note_icon_option_anchor" }
                scene.renderFrame()
                scene.clickOn { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == applyLabel } == true
                }
                scene.renderFrame()

                app.waitUntil("anchor icon saved") {
                    val saved = app.noteDao.getNoteById(noteId).first()
                    saved?.icon == NoteIcon.Anchor.wireValue && saved.iconColor == null
                }
            } finally {
                scene.close()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun renderLightAndDarkPreview() = runBlocking<Unit> {
        if (System.getenv("NOTEELUS_RENDER_PREVIEW") != "1") return@runBlocking
        val outFile = File("/Users/maguillaud/.gemini/antigravity/brain/afc488b9-4705-48fd-8513-7c27c4151c31/note_icon_preview_light_dark.png")
        outFile.parentFile?.mkdirs()

        val folder = FolderEntity(id = 1L, name = "Projets")
        val sampleNotes = listOf(
            NoteEntity(id = 1L, folderId = 1L, title = "Lancement v2", content = "", icon = NoteIcon.Rocket.wireValue),
            NoteEntity(id = 2L, folderId = 1L, title = "Idées produit", content = "", icon = NoteIcon.Sparkles.wireValue),
            NoteEntity(id = 3L, folderId = 1L, title = "Checklist sprint", content = "", icon = NoteIcon.Checklist.wireValue),
            NoteEntity(id = 4L, folderId = 1L, title = "Assistant IA", content = "", icon = NoteIcon.Robot.wireValue),
            NoteEntity(id = 5L, folderId = 1L, title = "Voyage Japon", content = "", icon = NoteIcon.Plane.wireValue),
            NoteEntity(id = 6L, folderId = 1L, title = "Note classique", content = ""),
        )
        val elements = sampleNotes.map { NoteElement(it.id, it.title, folder, it) }

        val scene = TestScene(width = 1960, height = 2880, density = 2f) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(980.dp, 1440.dp)) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NoteeTheme(themeMode = ThemeMode.Light, darkBackground = DarkBackground.Graphite) {
                        PreviewColumn(
                            label = "Light",
                            elements = elements,
                            modifier = Modifier.weight(1f).fillMaxSize().background(Notee.colors.windowBg).padding(16.dp),
                        )
                    }
                    NoteeTheme(themeMode = ThemeMode.Dark, darkBackground = DarkBackground.Graphite) {
                        PreviewColumn(
                            label = "Dark",
                            elements = elements,
                            modifier = Modifier.weight(1f).fillMaxSize().background(Notee.colors.windowBg).padding(16.dp),
                        )
                    }
                }
            }
        }
        try {
            scene.renderFrame()
            outFile.writeBytes(scene.png())
        } finally {
            scene.close()
        }
    }
}

@Composable
private fun PreviewColumn(
    label: String,
    elements: List<NoteElement>,
    modifier: Modifier = Modifier,
) {
    val colors = Notee.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textMuted),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.dialogBg)
                .border(1.dp, colors.menuBorder, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = noteIconVector(NoteIcon.Rocket),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Choisir une icône",
                    style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.text),
                )
            }
            HorizontalDivider(color = colors.divider)
            NoteIconPickerContent(
                previewTitle = "Lancement v2",
                noteCount = 1,
                selectedIcon = NoteIcon.Rocket,
                isTouch = false,
                onSelectIcon = {},
                gridMaxHeight = null,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                .padding(8.dp),
        ) {
            Bonsai(
                tree = ExplorerTree(elements),
                style = ExplorerBonsaiStyle(openNoteId = 1L),
                onClick = {},
            )
        }
    }
}
