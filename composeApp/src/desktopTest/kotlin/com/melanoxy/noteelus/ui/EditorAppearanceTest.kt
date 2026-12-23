package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_RANGE
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.data.local.domain.model.PaneFont
import com.melanoxy.noteelus.ui.components.items.TextFieldWithLineCount
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.screens.settings.SettingsSection
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.EditorFontFamily
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EditorAppearanceTest {

    private val app = EditorTestApp()
    private val preferences = app.userPreferencesRepository
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(realLocale)
    }

    // EditorStyle() with the defaults equals today's style: same font family and same lineHeight
    @Test
    fun editorStyleDefaultsEqualTodayStyle() = runBlocking {
        TestScene {
            NoteeTheme {
                val defaultStyle = EditorStyle()
                assertEquals(EditorFontFamily(EditorFont.Mono), defaultStyle.fontFamily)
                assertEquals(DefaultTextSize * 1.2, defaultStyle.lineHeight)

                for (font in EditorFont.entries) {
                    val style = EditorStyle(font = font, lineSpacing = 1.5f)
                    assertEquals(EditorFontFamily(font), style.fontFamily)
                    assertEquals(DefaultTextSize * 1.2 * 1.5f, style.lineHeight)
                }

                for (font in PaneFont.entries) {
                    val style = NoteeStyle(lineSpacing = 1.25f, font = font)
                    assertEquals(NoteeFontFamily(font), style.fontFamily)
                    assertEquals(DefaultTextSize * 1.2 * 1.25f, style.lineHeight)
                }
            }
        }.use {
            // Evaluated in composition above
        }
    }

    // At spacing 1.5, across all three monospace fonts, each gutter number sits level with its text line.
    // Compare the bounds of the number « 3 » with the third line of the text, within one pixel.
    @Test
    fun gutterNumbersSitLevelWithTextLinesAtSpacingForAllMonoFonts() = runBlocking {
        val cases = EditorFont.entries.map { it to 1.5f }

        for ((font, spacing) in cases) {
            val text = "Line 1\nLine 2\nLine 3"
            TestScene {
                NoteeTheme {
                    Box(Modifier.fillMaxSize()) {
                        TextFieldWithLineCount(
                            bufferId = 1L,
                            textFieldValue = TextFieldValue(text),
                            onValueChange = {},
                            onKeyShortcutPressed = {},
                            showLineNumbers = true,
                            editorFont = font,
                            editorLineSpacing = spacing,
                        )
                    }
                }
            }.use { scene ->
                app.waitUntil("gutter number 3 is rendered for font=$font") {
                    scene.texts.any { it.first.trim() == "3" }
                }

                // Find gutter number "3"
                val gutter3Node = scene.texts.firstOrNull { it.first.trim() == "3" }
                assertNotNull(gutter3Node, "Gutter number 3 should be found for font=$font, spacing=$spacing")
                val gutter3Bounds = gutter3Node.second

                // Find BasicTextField node and its TextLayoutResult
                var layoutResult: TextLayoutResult? = null
                var fieldBounds: Rect? = null
                scene.boundsOf { node ->
                    val getLayout = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
                    if (getLayout != null) {
                        val list = mutableListOf<TextLayoutResult>()
                        getLayout.action?.invoke(list)
                        if (list.isNotEmpty() && list.first().lineCount >= 3) {
                            layoutResult = list.first()
                            fieldBounds = node.boundsInRoot
                            true
                        } else false
                    } else false
                }

                val textLayout = checkNotNull(layoutResult) { "TextLayoutResult should be found for font=$font" }
                val textFieldRect = checkNotNull(fieldBounds)

                // Line 3 is line index 2 (0-based)
                val line3TopInRoot = textFieldRect.top + textLayout.getLineTop(2)
                val line3BottomInRoot = textFieldRect.top + textLayout.getLineBottom(2)

                assertTrue(
                    abs(gutter3Bounds.top - line3TopInRoot) <= 1.0f,
                    "Gutter 3 top (${gutter3Bounds.top}) must match line 3 top ($line3TopInRoot) within 1px for font=$font, spacing=$spacing"
                )
                assertTrue(
                    abs(gutter3Bounds.bottom - line3BottomInRoot) <= 1.0f,
                    "Gutter 3 bottom (${gutter3Bounds.bottom}) must match line 3 bottom ($line3BottomInRoot) within 1px for font=$font, spacing=$spacing"
                )
            }
        }
    }

    // In Réglages, choosing Inter stores EditorFont.Inter, and moving the slider stores a spacing within the range
    @Test
    fun reglagesEditorFontAndLineSpacingSettings() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.EDITOR),
                )
            }
        }.use { scene ->
            app.settle()

            assertEquals(EditorFont.Mono, preferences.userPreferencesFlow.first().editorFont)
            assertEquals(PaneFont.Inter, preferences.paneFontFlow.value)
            assertEquals(EDITOR_LINE_SPACING_DEFAULT, preferences.userPreferencesFlow.first().editorLineSpacing)

            // Choosing Space Mono / Cascadia Code in the editor font picker stores the corresponding EditorFont
            val spaceMono: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Space Mono" } == true
            }
            scene.scrollIntoView(spaceMono)
            scene.clickOn(spaceMono)
            app.waitUntil("EditorFont.SpaceMono is stored") {
                preferences.userPreferencesFlow.first().editorFont == EditorFont.SpaceMono
            }

            val cascadiaCode: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Cascadia" } == true
            }
            scene.scrollIntoView(cascadiaCode)
            scene.clickOn(cascadiaCode)
            app.waitUntil("EditorFont.CascadiaCode is stored") {
                preferences.userPreferencesFlow.first().editorFont == EditorFont.CascadiaCode
            }

            // Moving the editor line spacing slider stores an editor spacing within the range while leaving pretty view spacing at 1.0
            val editorSpacingSlider: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == EDITOR_LINE_SPACING_RANGE &&
                    node.config.getOrNull(SemanticsActions.SetProgress) != null
            }
            scene.scrollIntoView(editorSpacingSlider)
            scene.setProgress(editorSpacingSlider, 1.5f)
            app.waitUntil("editor line spacing is stored within range") {
                val spacing = preferences.userPreferencesFlow.first().editorLineSpacing
                spacing in EDITOR_LINE_SPACING_RANGE && spacing != EDITOR_LINE_SPACING_DEFAULT
            }
            val storedEditor = preferences.userPreferencesFlow.first().editorLineSpacing
            assertTrue(storedEditor in EDITOR_LINE_SPACING_RANGE, "Stored editor spacing $storedEditor must be within $EDITOR_LINE_SPACING_RANGE")
            assertEquals(EDITOR_LINE_SPACING_DEFAULT, preferences.paneLineSpacingFlow.value)
            app.settle()
            scene.renderFrame()

            // Choosing Literata / Nunito in the rendered view font picker stores the corresponding PaneFont
            val literata: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Literata" } == true
            }
            scene.scrollIntoView(literata)
            scene.clickOn(literata)
            app.waitUntil("PaneFont.Literata is stored") {
                preferences.paneFontFlow.value == PaneFont.Literata
            }

            val nunito: (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Nunito" } == true
            }
            scene.scrollIntoView(nunito)
            scene.clickOn(nunito)
            app.waitUntil("PaneFont.Nunito is stored") {
                preferences.paneFontFlow.value == PaneFont.Nunito
            }

            // Moving the pretty view line spacing slider stores a pretty view spacing independently of the editor spacing
            val prettySpacingSlider: (SemanticsNode) -> Boolean = { node ->
                val info = node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                info?.range == EDITOR_LINE_SPACING_RANGE &&
                    info.current == EDITOR_LINE_SPACING_DEFAULT &&
                    node.config.getOrNull(SemanticsActions.SetProgress) != null
            }
            scene.scrollIntoView(prettySpacingSlider)
            scene.setProgress(prettySpacingSlider, 1.8f)
            app.waitUntil("pretty view line spacing is stored within range") {
                val spacing = preferences.paneLineSpacingFlow.value
                spacing in EDITOR_LINE_SPACING_RANGE && spacing != EDITOR_LINE_SPACING_DEFAULT
            }
            assertEquals(storedEditor, preferences.userPreferencesFlow.first().editorLineSpacing)
            assertTrue(preferences.paneLineSpacingFlow.value > 1.7f)
        }
    }

    @Test
    fun prettyViewLineSpacingScalesRenderedParagraphIndependentlyOfEditor() = runBlocking {
        val text = "Première ligne\nDeuxième ligne\nTroisième ligne"
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        preferences.setEditorLineSpacing(1.0f)
        preferences.setPaneLineSpacing(1.0f)

        TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }.use { scene ->
            app.waitUntil("rendered paragraph is drawn") {
                scene.texts.any { it.first.startsWith("Première ligne") }
            }
            val baseHeight = scene.texts.first { it.first.startsWith("Première ligne") }.second.height

            // Changing editor line spacing does not alter pretty view paragraph height
            preferences.setEditorLineSpacing(1.8f)
            app.settle()
            scene.renderFrame()
            val afterEditorChangeHeight = scene.texts.first { it.first.startsWith("Première ligne") }.second.height
            assertEquals(baseHeight, afterEditorChangeHeight)

            // Changing pretty view line spacing scales the rendered paragraph height
            preferences.setPaneLineSpacing(1.8f)
            app.settle()
            scene.renderFrame()
            val afterPrettyChangeHeight = scene.texts.first { it.first.startsWith("Première ligne") }.second.height
            assertTrue(
                afterPrettyChangeHeight > baseHeight * 1.5f,
                "Rendered paragraph height ($afterPrettyChangeHeight) should grow when pretty view line spacing increases from $baseHeight"
            )
        }
    }
}
