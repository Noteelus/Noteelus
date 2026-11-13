package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The owner's table of 13 November, wider than his editor: why it showed as typed
class EditorWideTablesTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        screen?.close()
        app.close()
    }

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let { found = it to node.boundsInRoot }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private suspend fun openTheNote(text: String, width: Int): TestScene {
        val scene = TestScene(width = width) {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, 600.dp)) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                )
            }
        }.also { screen = it }
        val (folder, notes) = app.folder("Dossier", "Projet" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor is laid out") { scene.renderFrame(); runCatching { scene.field() }.isSuccess }
        app.settle()
        scene.renderFrame()
        return scene
    }

    @Test
    fun hisTableLinesUpWhenTheEditorIsWideEnough() = runBlocking {
        val scene = openTheNote(OWNERS_NOTE, width = 1_400)
        val shown = scene.field().first.layoutInput.text.text
        println("1400 px:\n$shown")
        assertTrue("| Maquettes          | Inès        |" in shown, shown)
    }

    companion object {
        // The source in his screenshot, lines 12 to 21
        val OWNERS_TABLE = """
            Table: Lots
            | Lot | Responsable | Prévus (j) | Passés (j) | Reste (j) | État |
            |:----|:------------|-----------:|-----------:|----------:|:----:|
            | Maquettes | Inès | 12 | 12 | =prévus - passés | Fini {bg=green} |
            | API de réservation | Karim | 25 | 19 | =prévus - passés | En cours {bg=blue} |
            | Paiement | Léa | 15 | 6 | =prévus - passés | En retard {bg=red} |
            | Tests | Karim | 10 | 0 | =prévus - passés | À faire |
            | **Total** | | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) | |
        """.trimIndent()

        val OWNERS_NOTE = "# Refonte du site\n\n$OWNERS_TABLE\n\nIl reste **\${sum(lots.reste)} jours** de travail : à trois, environ \${round(sum(lots.reste) / 3, 1)} jours chacun."
    }
}
