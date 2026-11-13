package com.melanoxy.noteelus.ui.theme

import androidx.compose.ui.text.LinkAnnotation
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// What is coloured outside composition follows the theme: the editor's text and the pane's links
class ThemeColouringTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private fun editorPlainColours() = app.noteRepository.noteEditorSession.editorStateFlow.value
        .textFieldValue.annotatedString.spanStyles.map { it.item.color }.toSet()

    @Test
    fun theOpenNoteIsColouredAgainWhenTheThemeChanges() = runBlocking {
        val (_, notes) = app.folder("Dossier", "Note" to "du texte simple")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.settle()
        val light = editorPlainColours()
        assertEquals(true, RavenBlackColor in light, "light: the editor's plain text is RavenBlack")

        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        app.waitUntil("the editor is coloured for the dark theme") { RavenBlackColor !in editorPlainColours() }

        app.appearanceState.publish(lightNoteeColors())
        app.waitUntil("and back to light") { RavenBlackColor in editorPlainColours() }
        assertEquals("du texte simple", app.noteRepository.noteEditorSession.editorStateFlow.value.textFieldValue.text)
    }

    @Test
    fun thePanesLinksTakeTheThemesLinkColour() = runBlocking {
        val (_, notes) = app.folder("Dossier", "Note" to "un [lien](https://example.com)")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        fun linkColour() = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Text>().firstOrNull()
            ?.text?.getLinkAnnotations(0, Int.MAX_VALUE)?.firstOrNull()
            ?.let { (it.item as LinkAnnotation.Url).styles?.style?.color }

        app.waitUntil("the link is laid out in light") { linkColour() == lightNoteeColors().link }
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        app.waitUntil("the link takes the dark link colour") { linkColour() == darkNoteeColors(DarkBackground.Graphite).link }
    }

    @Test
    fun attachmentFallbackLinksTakeTheThemesLinkColour() = runBlocking {
        val (_, notes) = app.folder("Dossier", "Note" to "![image web](https://example.com/p.jpg)")
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        fun linkColour() = app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Text>().firstOrNull()
            ?.text?.getLinkAnnotations(0, Int.MAX_VALUE)?.firstOrNull()
            ?.let { (it.item as LinkAnnotation.Url).styles?.style?.color }

        app.waitUntil("the fallback link is laid out in light") { linkColour() == lightNoteeColors().link }
        app.appearanceState.publish(darkNoteeColors(DarkBackground.Graphite))
        app.waitUntil("the fallback link takes the dark link colour") { linkColour() == darkNoteeColors(DarkBackground.Graphite).link }
    }
}
