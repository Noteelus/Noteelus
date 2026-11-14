@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Tests the editor's name highlight on the real EditorScreen: definition vs uses tint, prose and
// non-collapsed selection or lost focus clearing it, folded identifiers, formula results, aligned
// table padding spaces, wide tables cut to width, and that the note's text is never changed
class EditorNameHighlightTest {

    private val app = EditorTestApp()
    private var screen: TestScene? = null
    private var focusManager: FocusManager? = null

    @AfterTest
    fun closeApp() {
        runCatching { screen?.close() }
        app.close()
    }

    private val clipboard = object : Clipboard {
        @Volatile
        var entry: ClipEntry? = null

        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            entry = clipEntry
        }

        val text: String? get() = (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private val linkUuid = "e7f2880a-6950-4820-8328-3d3663528768"

    private val note = """
        # Refonte
        
        ::var[Marge]{marge=5}
        ::note[Projet Atlas : suivi]{suivi=$linkUuid}
        
        Table: Lots
        | Lot | Prévus | Passés | Reste |
        |:----|-------:|-------:|------:|
        | API | 16 | 10 | =prévus - passés |
        | **Total** | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) |
        
        Il reste ${'$'}{sum(lots.reste) + marge} jours et ${'$'}{suivi.total}.
    """.trimIndent()

    private var noteCount = 0

    private suspend fun open(
        text: String = note,
        width: Int = 960,
        height: Int = 560,
        theme: ThemeMode = ThemeMode.Light,
    ): TestScene {
        val scene = TestScene(width = width, height = height) {
            NoteeTheme(themeMode = theme) {
                val colors = Notee.colors
                LaunchedEffect(colors) { app.appearanceState.publish(colors) }
                focusManager = LocalFocusManager.current
                CompositionLocalProvider(
                    LocalAppConfiguration provides AppConfiguration(width.dp, height.dp),
                    LocalClipboard provides clipboard,
                ) {
                    EditorScreen(
                        editorUiState = app.editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = app.editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed,
                        editorResults = app.compositionViewModel.editorResultsStateFlow,
                    )
                }
            }
        }.also { screen = it }
        val (folder, notes) = app.folder("Dossier ${noteCount++}", "Note" to text)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(text)
        app.waitUntil("the editor is laid out") { scene.renderFrame(); runCatching { scene.field() }.isSuccess }
        scene.requestFocus { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        app.settle()
        scene.frames(6)
        return scene
    }

    private fun TestScene.field(): Pair<TextLayoutResult, Rect> {
        var found: Pair<TextLayoutResult, Rect>? = null
        boundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (action == null || node.config.getOrNull(SemanticsProperties.EditableText) == null) return@boundsOf false
            val layouts = mutableListOf<TextLayoutResult>()
            action.action?.invoke(layouts)
            layouts.firstOrNull()?.let {
                found = it to Rect(
                    node.positionInRoot,
                    androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()),
                )
            }
            found != null
        }
        return checkNotNull(found) { "no editor on the screen" }
    }

    private fun TestScene.shownText(): String = field().first.layoutInput.text.text

    private suspend fun TestScene.frames(times: Int = 4) = repeat(times) {
        renderFrame()
        delay(15)
    }

    private suspend fun TestScene.caretAt(selection: TextRange) {
        app.select(selection)
        app.settle()
        frames(6)
    }

    private fun TestScene.capture(): BufferedImage = ImageIO.read(ByteArrayInputStream(png()))

    // Samples the background pixel near the top of a character's bounding box in the shown text
    // (above the glyphs so glyph strokes do not interfere with the background tint measurement)
    private fun TestScene.backgroundRgbAt(image: BufferedImage, shownIndex: Int): Int {
        val (layout, bounds) = field()
        val box = layout.getBoundingBox(shownIndex)
        val line = layout.getLineForOffset(shownIndex)
        val lineTop = layout.getLineTop(line)
        val x = (bounds.left + box.center.x).toInt().coerceIn(0, image.width - 1)
        val y = (bounds.top + lineTop + 2f).toInt().coerceIn(0, image.height - 1)
        return image.getRGB(x, y) and 0xFFFFFF
    }

    private fun colorDistance(rgb1: Int, rgb2: Int): Int {
        val r1 = (rgb1 shr 16) and 0xFF
        val g1 = (rgb1 shr 8) and 0xFF
        val b1 = rgb1 and 0xFF
        val r2 = (rgb2 shr 16) and 0xFF
        val g2 = (rgb2 shr 8) and 0xFF
        val b2 = rgb2 and 0xFF
        return abs(r1 - r2) + abs(g1 - g2) + abs(b1 - b2)
    }

    @Test
    fun caretInDefinedNameLightsDefinitionAndUsesAndClearsOutsideSelectionOrBlur() = runBlocking {
        val scene = open()
        app.waitUntil("results and folds are shown") {
            scene.renderFrame()
            val shown = scene.shownText()
            "→ 6" in shown && linkUuid !in shown
        }

        // Caret in prose ("# Refonte"): nothing is lit
        scene.caretAt(TextRange(2))
        val proseImage = scene.capture()
        val shown = scene.shownText()
        val defShownIdx = shown.indexOf("Reste |") + 2
        val use1ShownIdx = shown.indexOf("lots.reste)") + 6
        val use2ShownIdx = shown.lastIndexOf("lots.reste") + 6
        val baseDefRgb = scene.backgroundRgbAt(proseImage, defShownIdx)
        val baseUse1Rgb = scene.backgroundRgbAt(proseImage, use1ShownIdx)
        val baseUse2Rgb = scene.backgroundRgbAt(proseImage, use2ShownIdx)

        // Move caret into `reste` in `sum(lots.reste) + marge`
        val caretInReste = note.lastIndexOf("lots.reste") + 7
        scene.caretAt(TextRange(caretInReste))
        val litImage = scene.capture()
        val litDefRgb = scene.backgroundRgbAt(litImage, defShownIdx)
        val litUse1Rgb = scene.backgroundRgbAt(litImage, use1ShownIdx)
        val litUse2Rgb = scene.backgroundRgbAt(litImage, use2ShownIdx)

        val defDist = colorDistance(baseDefRgb, litDefRgb)
        val use1Dist = colorDistance(baseUse1Rgb, litUse1Rgb)
        val use2Dist = colorDistance(baseUse2Rgb, litUse2Rgb)
        assertTrue(defDist >= 15, "Definition of 'Reste' should be lit (dist=$defDist)")
        assertTrue(use1Dist >= 10, "First use of 'reste' should be lit (dist=$use1Dist)")
        assertTrue(use2Dist >= 10, "Second use of 'reste' should be lit (dist=$use2Dist)")
        // Definition tint is stronger than use tint
        assertTrue(defDist > use1Dist, "Definition tint ($defDist) should be stronger than use tint ($use1Dist)")

        // Non-collapsed selection clears the highlight
        scene.caretAt(TextRange(caretInReste - 2, caretInReste + 2))
        val selectedImage = scene.capture()
        assertEquals(baseDefRgb, scene.backgroundRgbAt(selectedImage, defShownIdx), "Selection must clear highlight")

        // Restore collapsed caret on `marge` (on another line so current-line band is not on Reste), then blur
        val caretInMarge = note.indexOf("marge=5") + 2
        scene.caretAt(TextRange(caretInMarge))
        val margeUseShownIdx = shown.indexOf("+ marge") + 3
        val litMargeRgb = scene.backgroundRgbAt(scene.capture(), margeUseShownIdx)
        assertTrue(colorDistance(baseUse2Rgb, litMargeRgb) >= 10, "Use of 'marge' should be lit when focused")

        app.ui { focusManager?.clearFocus() }
        scene.frames(6)
        val blurredImage = scene.capture()
        assertEquals(baseUse2Rgb, scene.backgroundRgbAt(blurredImage, margeUseShownIdx), "Blur must clear highlight")
    }

    @Test
    fun livesWithFoldsInlineResultsTablePaddingAndWideTableCut() = runBlocking {
        val scene = open()
        app.waitUntil("results and folds are shown") {
            scene.renderFrame()
            val shown = scene.shownText()
            "→ 6" in shown && linkUuid !in shown
        }
        val shown = scene.shownText()

        // 1. Baseline in prose
        scene.caretAt(TextRange(2))
        val baseImage = scene.capture()
        val suiviDefShownIdx = shown.indexOf("{suivi}") + 2
        val baseSuiviDefRgb = scene.backgroundRgbAt(baseImage, suiviDefShownIdx)

        // Caret on `suivi` in `${suivi.total}` lights `suivi` before the folded uuid in `{suivi=<uuid>}`
        val caretInSuiviUse = note.indexOf("suivi.total") + 2
        scene.caretAt(TextRange(caretInSuiviUse))
        val suiviLitImage = scene.capture()
        val litSuiviDefRgb = scene.backgroundRgbAt(suiviLitImage, suiviDefShownIdx)
        assertTrue(colorDistance(baseSuiviDefRgb, litSuiviDefRgb) >= 15, "Folded ::note name 'suivi' should be lit")

        // 2. Caret on `passés` in `=sum(lots.passés)`: on the API row, `passés` in `=prévus - passés`
        // is lit, the result ` → 6` after it is NOT lit, and the padding spaces before `Passés` in
        // the aligned header are NOT lit
        val caretInPasses = note.indexOf("lots.passés") + "lots.pass".length
        scene.caretAt(TextRange(caretInPasses))
        val passesImage = scene.capture()
        val cellUseIdx = shown.indexOf("=prévus - passés") + "=prévus - pass".length
        val resultArrowIdx = shown.indexOf("→ 6") + 2
        val headerPadIdx = shown.indexOf("Passés |") - 2 // a padding space before `Passés` in right-aligned header
        val headerLetterIdx = shown.indexOf("Passés |") + 1
        assertTrue(
            colorDistance(
                scene.backgroundRgbAt(baseImage, cellUseIdx),
                scene.backgroundRgbAt(passesImage, cellUseIdx),
            ) >= 10,
            "Use 'passés' before inline formula result must be lit",
        )
        assertEquals(
            scene.backgroundRgbAt(baseImage, resultArrowIdx),
            scene.backgroundRgbAt(passesImage, resultArrowIdx),
            "Inline formula result after the name must not be lit",
        )
        assertEquals(
            scene.backgroundRgbAt(baseImage, headerPadIdx),
            scene.backgroundRgbAt(passesImage, headerPadIdx),
            "Table alignment padding spaces before 'Passés' must not be lit",
        )
        assertTrue(
            colorDistance(
                scene.backgroundRgbAt(baseImage, headerLetterIdx),
                scene.backgroundRgbAt(passesImage, headerLetterIdx),
            ) >= 15,
            "Header 'Passés' letters must be lit",
        )

        // Nothing changed in the note or copied to clipboard
        assertEquals(note, app.editorText)
        val lineStart = note.indexOf("| API")
        val lineEnd = note.indexOf('\n', lineStart)
        scene.caretAt(TextRange(lineStart, lineEnd))
        scene.pressKey(Key.C, withCommandKey = true)
        app.waitUntil("copied") { clipboard.text != null }
        assertEquals(note.substring(lineStart, lineEnd), clipboard.text)
    }

    @Test
    fun wideTableCutClipsToVisibleFieldAndNeverDrawsOverLineNumbers() = runBlocking {
        val wideNote = EditorWideTablesTest.OWNERS_NOTE
        val scene = open(text = wideNote, width = 420, height = 500)
        app.waitUntil("table is cut to width") {
            scene.renderFrame()
            "État" !in scene.shownText()
        }
        // Baseline on prose line 0
        scene.caretAt(TextRange(2))
        val baseImage = scene.capture()
        val (_, bounds) = scene.field()
        val tableLineY = (bounds.top + scene.field().first.getLineTop(4) + 4f).toInt()
        val gutterX = 12 // inside the line numbers gutter

        // Put caret on `lots` in `${sum(lots.reste)}` (outside the table so the table stays scrolled to left)
        // `reste` column in the table is cut off on the right at width 420
        val caretInResteOutside = wideNote.indexOf("lots.reste") + 6
        scene.caretAt(TextRange(caretInResteOutside))
        val litImage = scene.capture()
        assertEquals(
            baseImage.getRGB(gutterX, tableLineY),
            litImage.getRGB(gutterX, tableLineY),
            "Nothing may be drawn over the line numbers gutter",
        )
    }

    @Test
    fun noStaleHighlightOnTyping() = runBlocking {
        val scene = open()
        app.waitUntil("results and folds are shown") {
            scene.renderFrame()
            val shown = scene.shownText()
            "→ 6" in shown && linkUuid !in shown
        }

        // Baseline in prose ("# Refonte"): nothing is lit at the use of `marge`
        scene.caretAt(TextRange(2))
        val baseImage = scene.capture()
        val shownBefore = scene.shownText()
        val useStartBefore = shownBefore.indexOf("+ marge") + 2
        val baseUseRgbs = (0 until "marge".length).map { i ->
            scene.backgroundRgbAt(baseImage, useStartBefore + i)
        }

        // Put caret at the end of the definition `marge` in `::var[Marge]{marge=5}`
        val caretInMargeDef = note.indexOf("marge=5") + "marge".length
        scene.caretAt(TextRange(caretInMargeDef))
        val litImage = scene.capture()
        for (i in 0 until "marge".length) {
            val litRgb = scene.backgroundRgbAt(litImage, useStartBefore + i)
            val dist = colorDistance(baseUseRgbs[i], litRgb)
            assertTrue(dist >= 10, "Use of 'marge' character $i should be lit before typing (dist=$dist)")
        }

        // Type "x" so the definition becomes `margex`, which has no uses
        val expectedNote = note.replace("{marge=5}", "{margex=5}")
        scene.typeText("x")
        app.waitForEditorText(expectedNote)
        app.settle()
        scene.frames(6)

        val afterImage = scene.capture()
        val shownAfter = scene.shownText()
        val useStartAfter = shownAfter.indexOf("+ marge") + 2
        for (i in 0 until "marge".length) {
            assertEquals(
                baseUseRgbs[i],
                scene.backgroundRgbAt(afterImage, useStartAfter + i),
                "Former use of 'marge' character $i must return to baseline after typing 'x'",
            )
        }
        assertEquals(expectedNote, app.editorText)
    }
}
