@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.BigTitleTextSize
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The rendered pane at narrow, medium and wide widths: titles shrink only when they would wrap past
// two lines, fields stack below the threshold, wide tables scroll sideways, and graphs stay inside
class PaneWidthTest {

    private val app = EditorTestApp()

    private val referenceNote = File("../docs/notee1/final-reference-note.md").readText()

    // The tables in final-reference-note.md have 4 and 2 short columns, narrower than 420 and 800 dp
    private val wideTableNote = listOf(
        (1..12).joinToString(" | ", prefix = "| ", postfix = " |") { "Colonne numéro $it" },
        (1..12).joinToString("|", prefix = "|", postfix = "|") { "---" },
        (1..12).joinToString(" | ", prefix = "| ", postfix = " |") { "Valeur assez longue $it" },
    ).joinToString("\n")

    @AfterTest
    fun closeApp() = app.close()

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.waitUntil("the pane has rendered the note") { app.renderedItems.isNotEmpty() }
    }

    private fun nodesOf(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::nodesOf)

    private fun allNodes(scene: ImageComposeScene): List<SemanticsNode> =
        scene.semanticsOwners.flatMap { nodesOf(it.unmergedRootSemanticsNode) }

    private fun textNode(scene: ImageComposeScene, text: String): SemanticsNode =
        allNodes(scene).first { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    private fun editableNode(scene: ImageComposeScene, text: String): SemanticsNode =
        allNodes(scene).first { node ->
            node.config.getOrNull(SemanticsProperties.EditableText)?.text == text
        }

    private fun textLayoutOf(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.first()
    }

    @Test
    fun referenceNoteAdaptsAcrossPaneWidths() = runBlocking {
        openNote(referenceNote)

        listOf(280, 420, 800).forEach { width ->
            val scene = ImageComposeScene(width = width, height = 4_000, density = Density(1f)) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
            try {
                val pixels = scene.render().toComposeImageBitmap().toPixelMap()
                val titleNode = textNode(scene, "Courses de la semaine")
                val titleLayout = textLayoutOf(titleNode)
                val titleBounds = titleNode.boundsInRoot

                if (width == 280) {
                    assertTrue(
                        titleLayout.lineCount <= 2,
                        "At 280 dp the first title takes ${titleLayout.lineCount} lines"
                    )
                }
                assertTrue(
                    titleBounds.left >= 0f && titleBounds.right <= width.toFloat(),
                    "At $width dp the first title bounds $titleBounds are outside 0..$width"
                )

                val budgetName = textNode(scene, "BUDGET :").boundsInRoot
                val budgetInput = editableNode(scene, "80").boundsInRoot
                val faitName = textNode(scene, "FAIT :").boundsInRoot
                val faitLabel = textNode(scene, "Courses faites ?").boundsInRoot
                val faitSwitch = allNodes(scene).first {
                    SemanticsProperties.ToggleableState in it.config && it.boundsInRoot.top >= faitName.top - 10f
                }.boundsInRoot
                val magasinName = textNode(scene, "MAGASIN :").boundsInRoot
                val magasinInput = editableNode(scene, "marché").boundsInRoot

                if (width == 280) {
                    assertStacked("budget", budgetName, budgetInput)
                    assertStacked("fait label", faitName, faitLabel)
                    assertTrue(
                        faitSwitch.top >= faitName.bottom - 1f,
                        "At 280 dp the switch $faitSwitch is not below its name $faitName"
                    )
                    assertStacked("magasin", magasinName, magasinInput)
                }
                if (width == 800) {
                    assertSideBySide("budget", budgetName, budgetInput)
                    assertSideBySide("fait", faitName, faitLabel)
                    assertSideBySide("magasin", magasinName, magasinInput)
                }

                // Nothing a graph draws goes beyond the pane's right edge
                listOf("Dépenses (€)", "Températures (°C)").forEach { graphTitle ->
                    val graphTitleBounds = textNode(scene, graphTitle).boundsInRoot
                    assertTrue(
                        graphTitleBounds.right <= width.toFloat(),
                        "At $width dp graph title '$graphTitle' goes past $width: $graphTitleBounds"
                    )
                    val canvasTop = graphTitleBounds.bottom.roundToInt().coerceAtLeast(0)
                    val canvasBottom = (canvasTop + 300).coerceAtMost(pixels.height)
                    val cardEdgeBg = pixels[width - 1, canvasTop]
                    val rightOverflow = (canvasTop until canvasBottom).any { y ->
                        pixels[width - 1, y] != cardEdgeBg
                    }
                    assertTrue(
                        !rightOverflow,
                        "At $width dp graph '$graphTitle' draws at the pane's outer right pixel"
                    )
                }
            } finally {
                scene.close()
            }
        }
    }

    // The reference title fits on two lines at its own size, so these 22-character titles make the pane shrink them
    @Test
    fun aLongTitleShrinksToTwoLinesInANarrowPaneOnly() = runBlocking {
        val titles = listOf("# Réunion hebdomadaire 1", "## Réunion hebdomadaire 2", "### Réunion hebdomadaire 3")
        openNote(titles.joinToString("\n"))

        listOf(280, 800).forEach { width ->
            val scene = ImageComposeScene(width = width, height = 1_000, density = Density(1f)) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
            try {
                scene.render()
                val layouts = titles.map { textLayoutOf(textNode(scene, it.substringAfter(" "))) }
                layouts.forEachIndexed { i, layout ->
                    assertTrue(layout.lineCount <= 2, "At $width dp title ${i + 1} takes ${layout.lineCount} lines")
                }
                val firstSize = layouts.first().layoutInput.style.fontSize
                if (width == 280) assertTrue(firstSize < BigTitleTextSize, "At 280 dp the first title stays at $firstSize")
                else assertEquals(BigTitleTextSize, firstSize, "At 800 dp the first title is not at its own size")
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun wideTableStaysInHorizontalScrollWithinPane() = runBlocking {
        openNote(wideTableNote)

        listOf(280, 420, 800).forEach { width ->
            val scene = ImageComposeScene(width = width, height = 1_000, density = Density(1f)) {
                NoteeTheme {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
            try {
                scene.render()
                val scrollNode = allNodes(scene).first {
                    SemanticsProperties.HorizontalScrollAxisRange in it.config
                }
                val scrollRange = scrollNode.config[SemanticsProperties.HorizontalScrollAxisRange]
                val containerBounds = scrollNode.boundsInRoot
                val contentWidth = containerBounds.width + scrollRange.maxValue()

                assertTrue(
                    containerBounds.width <= width.toFloat() && containerBounds.right <= width.toFloat(),
                    "At $width dp the table scroll container $containerBounds is wider than the pane"
                )
                assertTrue(
                    scrollRange.maxValue() > 0f && contentWidth > width.toFloat(),
                    "At $width dp the wide table content ($contentWidth) is not wider than the pane ($width)"
                )
            } finally {
                scene.close()
            }
        }
    }

    private fun assertStacked(what: String, name: Rect, input: Rect) {
        // The input starts at or left of the name's left edge plus a small padding (BigPadding = 16 dp)
        assertTrue(
            input.left <= name.left + 20f,
            "At 280 dp $what input (${input.left}) is to the right of name left (${name.left}) + padding"
        )
        assertTrue(
            input.top >= name.bottom - 1f,
            "At 280 dp $what input top (${input.top}) is above name bottom (${name.bottom})"
        )
    }

    private fun assertSideBySide(what: String, name: Rect, input: Rect) {
        assertTrue(
            input.left >= name.right - 1f,
            "At 800 dp $what input left (${input.left}) is not right of name right (${name.right})"
        )
    }
}
