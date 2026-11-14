package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.EditorResultsWay
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// Renders the editor's name highlight in both themes and at desktop and phone widths into
// docs/design/editor-tables/ (name-highlight-uses-* and name-highlight-fold-*)
class EditorNameHighlightPicturesTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private val out = File("../docs/design/editor-tables").apply { mkdirs() }

    private val linkUuid = "e7f2880a-6950-4820-8328-3d3663528768"

    private val usesNote = """
        # Budget du voyage
        
        ::var-edit-int[Nombre de voyageurs]{voyageurs=2}
        ::var-edit-int[Nombre de nuits]{nuits=3}
        ::var[Prix de la chambre par nuit (€)]{chambre=95}
        
        Table: Dépenses
        | Poste | Par personne (€) | Total (€) |
        |:------|-----------------:|----------:|
        | Avion aller-retour | 142 | =par_personne * voyageurs |
        | Hôtel | =chambre * nuits / voyageurs | =chambre * nuits |
        | Repas | 120 | =par_personne * voyageurs |
        | Visites | 48 | =par_personne * voyageurs |
        | **Total** | =sum(dépenses.par_personne) | =sum(dépenses.total) |
        
        Le séjour pour ${'$'}voyageurs personnes revient à ${'$'}{sum(dépenses.total) / voyageurs} € chacune.
    """.trimIndent()

    private val foldNote = """
        # Suivi du chantier
        
        ::var[Marge de sécurité (j)]{marge=3}
        ::note[Projet Atlas : suivi]{suivi=$linkUuid}
        
        Table: Lots
        | Lot | Prévus (j) | Passés (j) | Reste (j) |
        |:----|-----------:|-----------:|----------:|
        | Maquettes | 12 | 12 | =prévus - passés |
        | API | 25 | 19 | =prévus - passés |
        | Paiement | 15 | 6 | =prévus - passés |
        | **Total** | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) |
        
        Voir ${'$'}{suivi.reste} : avec ${'$'}{suivi.marge} et nos ${'$'}{sum(lots.reste) + marge} jours.
    """.trimIndent()

    private fun scene(width: Int, height: Int, theme: ThemeMode) =
        TestScene(width = width * 2, height = height * 2, density = 2f) {
            NoteeTheme(themeMode = theme) {
                val colors = Notee.colors
                LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp)) {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        editorResults = app.compositionViewModel.editorResultsStateFlow,
                        resultsWay = EditorResultsWay.After,
                    )
                }
            }
        }

    private fun TestScene.shownText(): String? {
        var text: String? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            text = layouts.firstOrNull()?.layoutInput?.text?.text
            text != null
        }
        return text
    }

    private var noteCount = 0

    private suspend fun renderPicture(
        fileName: String,
        text: String,
        caret: Int,
        width: Int,
        height: Int,
        theme: ThemeMode,
        ready: (String) -> Boolean,
    ) {
        scene(width, height, theme).use { screen ->
            val (folder, notes) = app.folder("Dossier ${noteCount++}", "Note" to text)
            app.ui { app.clickNote(folder, notes.single()) }
            app.waitForEditorText(text)
            screen.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
            app.select(TextRange(caret))
            app.waitUntil("editor ready for $fileName", 10_000) {
                screen.renderFrame()
                screen.shownText()?.let(ready) == true
            }
            app.settle()
            repeat(6) {
                screen.renderFrame()
                delay(20)
            }
            File(out, fileName).writeBytes(screen.png())
        }
    }

    @Test
    fun picturesInBothThemesAndWidths() = runBlocking {
        val (linkedFolder, _) = app.folder("Projets", "Autre" to "")
        app.noteRepository.createNote(
            NotePlace.Folder(linkedFolder.id),
            "Projet Atlas : suivi",
            "::var[Reste]{reste=9}\n::var[Marge]{marge=3}",
            linkUuid,
        )
        val caretInVoyageurs = usesNote.indexOf("=par_personne * voyageurs") + "=par_personne * voy".length
        val caretInSuivi = foldNote.indexOf("suivi.reste") + 2

        for (theme in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val themeName = theme.name.lowercase()
            renderPicture(
                fileName = "name-highlight-uses-desktop-$themeName.png",
                text = usesNote,
                caret = caretInVoyageurs,
                width = 880,
                height = 460,
                theme = theme,
            ) { "→ 284" in it }

            renderPicture(
                fileName = "name-highlight-uses-phone-$themeName.png",
                text = usesNote,
                caret = caretInVoyageurs,
                width = 360,
                height = 640,
                theme = theme,
            ) { "→ 2" in it }

            renderPicture(
                fileName = "name-highlight-fold-desktop-$themeName.png",
                text = foldNote,
                caret = caretInSuivi,
                width = 880,
                height = 460,
                theme = theme,
            ) { linkUuid !in it && "→ 9" in it && "#NOM?" !in it }

            renderPicture(
                fileName = "name-highlight-fold-phone-$themeName.png",
                text = foldNote,
                caret = caretInSuivi,
                width = 360,
                height = 640,
                theme = theme,
            ) { linkUuid !in it && "→ 18" in it && "#NOM?" !in it }
        }

        assertTrue(File(out, "name-highlight-uses-desktop-light.png").length() > 0)
        assertTrue(File(out, "name-highlight-uses-desktop-dark.png").length() > 0)
        assertTrue(File(out, "name-highlight-uses-phone-light.png").length() > 0)
        assertTrue(File(out, "name-highlight-uses-phone-dark.png").length() > 0)
        assertTrue(File(out, "name-highlight-fold-desktop-light.png").length() > 0)
        assertTrue(File(out, "name-highlight-fold-desktop-dark.png").length() > 0)
        assertTrue(File(out, "name-highlight-fold-phone-light.png").length() > 0)
        assertTrue(File(out, "name-highlight-fold-phone-dark.png").length() > 0)
    }
}
