package com.melanoxy.noteelus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.data.local.domain.model.EDITOR_LINE_SPACING_RANGE
import com.melanoxy.noteelus.data.local.domain.model.EditorFont
import com.melanoxy.noteelus.ui.components.items.TextFieldWithLineCount
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.EditorFontFamily
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.NoteeFontFamily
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
                assertEquals(EditorFontFamily(), defaultStyle.fontFamily)
                assertEquals(DefaultTextSize * 1.2, defaultStyle.lineHeight)

                val interStyle = EditorStyle(font = EditorFont.Inter, lineSpacing = 1.5f)
                assertEquals(NoteeFontFamily(), interStyle.fontFamily)
                assertEquals(DefaultTextSize * 1.2 * 1.5f, interStyle.lineHeight)
            }
        }.use {
            // Evaluated in composition above
        }
    }

    // At spacing 1.5, and also with Inter, each gutter number sits level with its text line.
    // Compare the bounds of the number « 3 » with the third line of the text, within one pixel.
    @Test
    fun gutterNumbersSitLevelWithTextLinesAtSpacingAndWithInter() = runBlocking {
        val cases = listOf(
            EditorFont.Mono to 1.5f,
            EditorFont.Inter to 1.5f,
        )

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
                    fileStorageManager = app.fileStorageManager
                )
            }
        }.use { scene ->
            app.settle()
            scene.texts.forEach { println("TEXT: '${it.first}' at ${it.second}") }

            assertEquals(EditorFont.Mono, preferences.userPreferencesFlow.first().editorFont)
            assertEquals(EDITOR_LINE_SPACING_DEFAULT, preferences.userPreferencesFlow.first().editorLineSpacing)

            // Choosing Inter in LeftRightSelector stores EditorFont.Inter
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Inter" } == true
            }
            app.waitUntil("EditorFont.Inter is stored") {
                preferences.userPreferencesFlow.first().editorFont == EditorFont.Inter
            }
            assertEquals(EditorFont.Inter, preferences.userPreferencesFlow.first().editorFont)

            // Moving the slider stores a spacing within the range
            var sliderMoved = false
            scene.boundsOf { node ->
                val rangeInfo = node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                val setProgress = node.config.getOrNull(SemanticsActions.SetProgress)
                if (rangeInfo != null && setProgress != null && rangeInfo.range == EDITOR_LINE_SPACING_RANGE) {
                    sliderMoved = true
                    setProgress.action?.invoke(1.5f)
                    true
                } else false
            }

            if (!sliderMoved) {
                // Scroll down if needed to find slider
                scene.scrollBy({ node ->
                    node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == EDITOR_LINE_SPACING_RANGE
                }, 300f)
                app.settle()
                scene.boundsOf { node ->
                    val rangeInfo = node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
                    val setProgress = node.config.getOrNull(SemanticsActions.SetProgress)
                    if (rangeInfo != null && setProgress != null && rangeInfo.range == EDITOR_LINE_SPACING_RANGE) {
                        sliderMoved = true
                        setProgress.action?.invoke(1.5f)
                        true
                    } else false
                }
            }

            assertTrue(sliderMoved, "Line spacing slider should be found in settings")

            app.waitUntil("line spacing is stored within range") {
                val spacing = preferences.userPreferencesFlow.first().editorLineSpacing
                spacing in EDITOR_LINE_SPACING_RANGE && spacing != EDITOR_LINE_SPACING_DEFAULT
            }
            val stored = preferences.userPreferencesFlow.first().editorLineSpacing
            assertTrue(stored in EDITOR_LINE_SPACING_RANGE, "Stored spacing $stored must be within $EDITOR_LINE_SPACING_RANGE")
        }
    }
}
