@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.app.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import com.melanoxy.noteelus.app.perf.SyntheticArranNote
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import com.melanoxy.noteelus.core.notee.code.utils.highlightNotee
import com.melanoxy.noteelus.core.notee.noteeEditorTableVisualsOf
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.feature.pane.shownAnnotated
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditorTableVisualsTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null

    @AfterTest
    fun closeApp() {
        runCatching { screen?.close() }
        app.close()
    }

    private fun openScene(width: Int = 1000, height: Int = 520): TestScene = TestScene(width = width, height = height) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(width.dp, height.dp)) {
            EditorScreen(
                editorUiState = app.editorViewModel.editorUiState,
                onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                editorResults = app.compositionViewModel.editorResultsStateFlow,
            )
        }
    }.also { screen = it }

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let { found = it to Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat())) }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private fun TestScene.shownText() = field().first.layoutInput.text.text

    private fun TestScene.pointOf(shownIndex: Int, part: Float = 0.5f): Offset {
        val (layout, bounds) = field()
        val box = layout.getBoundingBox(shownIndex)
        return Offset(bounds.left + box.left + box.width * part, bounds.top + box.center.y)
    }

    private suspend fun TestScene.frames(times: Int = 3) = repeat(times) {
        renderFrame()
        delay(12)
    }

    private suspend fun openNote(text: String, width: Int = 1000, height: Int = 520): TestScene {
        val scene = openScene(width, height)
        val (folder, notes) = app.folder("BD", "Terres" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.waitUntil("editor laid out") { scene.renderFrame(); runCatching { scene.field() }.isSuccess }
        scene.frames(4)
        return scene
    }

    private suspend fun setAlign(on: Boolean) {
        app.userPreferencesRepository.setAlignEditorTables(on)
        app.waitUntil("alignEditorTables == $on") {
            app.userPreferencesRepository.userPreferencesFlow.first().alignEditorTables == on
        }
    }

    private val shortNote = """
        # Terres d'Arran

        | Série | Tome | Titre | Lu |
        |:---|:---:|:---|:---:|
        | Orcs {bg=green} | T05 {bg=green} | [La Poisse](https://www.monde-aquilon.com/livre/orcs-et-gobelins-t05/) {bg=green} | [ ] {bg=green} |
        | Elfes {bg=blue} | T33 {bg=blue} | Une guerre | [x] {bg=blue} |
        | Ogon | T01 | Zul Kassaï | [ ] |
        | Vide | {bg=red} | x | [ ] |
    """.trimIndent()

    @Test
    fun bgTagsAndUrlsFoldCleanlyAndToggleOffWithAlignTables() = runBlocking {
        val scene = openNote(shortNote)
        app.waitUntil("bg tags and urls are folded") {
            scene.renderFrame()
            val shown = scene.shownText()
            "{bg=" !in shown && "https://www.monde-aquilon.com" !in shown && "[La Poisse](…)" in shown
        }
        val shownLines = scene.shownText().lines().filter { it.startsWith("|") }
        assertEquals(1, shownLines.map { it.length }.distinct().size, shownLines.joinToString("\n"))
        val t33Col = shownLines[3].indexOf("T33")
        val t01Col = shownLines[4].indexOf("T01")
        assertEquals(t33Col, t01Col, "T33 and T01 should stay aligned after folding {bg=blue}")
        assertEquals(shortNote, app.editorText)

        // Click folded `(…)` to unfold the URL inline, Escape to fold it back
        val ellipsis = scene.shownText().indexOf("(…)")
        Thread.sleep(350)
        scene.clickAt(scene.pointOf(ellipsis + 1).x, scene.pointOf(ellipsis + 1).y)
        app.waitUntil("clicking (…) unfolds URL") {
            scene.frames(1)
            "https://www.monde-aquilon.com/livre/orcs-et-gobelins-t05/" in scene.shownText()
        }
        scene.pressKey(Key.Escape)
        app.waitUntil("Escape folds URL again") {
            scene.frames(1)
            "[La Poisse](…)" in scene.shownText() && "https://www.monde-aquilon.com" !in scene.shownText()
        }

        // Turning alignEditorTables off restores exact raw text
        setAlign(false)
        app.waitUntil("raw text restored") {
            scene.renderFrame()
            scene.shownText() == shortNote
        }
    }

    @Test
    fun typingInColoredAndEmptyColoredCellsPreservesBgTag() = runBlocking {
        val scene = openNote(shortNote)
        app.waitUntil("folded") { scene.renderFrame(); "{bg=" !in scene.shownText() }

        // Type inside `| T05 {bg=green} |`
        val t05End = shortNote.indexOf("T05") + 3
        app.select(TextRange(t05End))
        scene.frames(2)
        scene.typeText("!")
        val expected1 = shortNote.replace("T05 {bg=green}", "T05! {bg=green}")
        app.waitForEditorText(expected1)

        // Type inside empty colored cell `| {bg=red} |`
        val emptyBg = expected1.indexOf("{bg=red}")
        app.select(TextRange(emptyBg))
        scene.frames(2)
        scene.typeText("Z")
        val expected2 = expected1.replace("| {bg=red} |", "| Z {bg=red} |")
        app.waitForEditorText(expected2)
    }

    @Test
    fun scrollingTallTableDisplaysStickyHeader() = runBlocking {
        val rows = (1..30).joinToString("\n") { i ->
            val colour = when (i % 3) { 0 -> "red"; 1 -> "green"; else -> "blue" }
            "| Série {bg=$colour} | T${i.toString().padStart(2, '0')} {bg=$colour} | Tome $i {bg=$colour} | [ ] {bg=$colour} |"
        }
        val tallNote = "# Intro\n\n| Série | Tome | Titre | Lu |\n|:---|:---:|:---|:---:|\n$rows"
        val scene = openNote(tallNote, width = 900, height = 400)
        app.waitUntil("table rendered") { scene.renderFrame(); "{bg=" !in scene.shownText() }

        assertEquals(null, scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "editor_table_sticky_header" })

        // Move caret to row 28 to scroll the editor past the header row
        val lastRowOffset = tallNote.indexOf("T28")
        app.select(TextRange(lastRowOffset))
        app.waitUntil("sticky header appears on scroll") {
            scene.clockMillis += 100
            scene.renderFrame()
            scene.boundsOf { it.config.getOrNull(SemanticsProperties.TestTag) == "editor_table_sticky_header" } != null
        }
    }

    @Test
    fun imageEmbedsAndUuidEmbedsFoldInTableCellsAndRespectShowIdentifiers() = runBlocking {
        val uuid = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"
        val note = """
            | Couv | Fichier |
            |---|---|
            | ![Nains T07](023_nains_t07.jpeg) {bg=red} | ![Elfes T17]($uuid.jpeg) {bg=blue} |
        """.trimIndent()
        val scene = openNote(note)
        app.waitUntil("both embeds compacted") {
            scene.renderFrame()
            val shown = scene.shownText()
            "![Nains T07](…)" in shown && "![Elfes T17](…)" in shown && "023_nains_t07.jpeg" !in shown && uuid !in shown
        }
        // Click first `(…)` to unfold filename inline, Escape to re-fold
        val firstEllipsis = scene.shownText().indexOf("(…)")
        Thread.sleep(350)
        scene.clickAt(scene.pointOf(firstEllipsis + 1).x, scene.pointOf(firstEllipsis + 1).y)
        app.waitUntil("filename unfolded on click") {
            scene.frames(1)
            "023_nains_t07.jpeg" in scene.shownText()
        }
        scene.pressKey(Key.Escape)
        app.waitUntil("filename refolded on Escape") {
            scene.frames(1)
            "023_nains_t07.jpeg" !in scene.shownText()
        }
        // Enabling showIdentifiers shows the UUID target again
        app.userPreferencesRepository.setShowIdentifiers(true)
        app.waitUntil("UUID visible when showIdentifiers is on") {
            scene.frames(1)
            uuid in scene.shownText()
        }
    }

    @Test
    fun shownAnnotatedReplacesPipeSpansWithoutAddingDuplicates() {
        val note = SyntheticArranNote.generate(SyntheticArranNote.defaultImageNames())
        val colors = lightNoteeColors()
        val source = highlightNotee(note, colors, codeThemeOf(colors))
        val visuals = noteeEditorTableVisualsOf(note)
        val shown = NoteeTableAligner().shownOf(note, 120)!!
        val pipeStyle = SpanStyle(color = Color.Gray.copy(alpha = 0.25f))
        val transformed = shownAnnotated(source, shown, tablePipeStyle = pipeStyle, tableVisuals = visuals)
        assertTrue(transformed.spanStyles.size <= source.spanStyles.size, "Expected no extra pipe spans: ${transformed.spanStyles.size} vs ${source.spanStyles.size}")
        assertTrue(transformed.spanStyles.any { it.item == pipeStyle })
    }
}
