@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.actionStateItems
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A phone drawer is 304 dp wide, a 360 dp screen less the 56 dp the drawer leaves, and its column
// keeps 8 dp on each side: the panel has 288 dp. Density 3, as on a phone
private const val PANEL_WIDTH_DP = 288f
private const val SCENE_HEIGHT_DP = 200f
private const val DENSITY = 3f
private const val MIN_TOUCH_TARGET_DP = 48f
// A drawer is its screen less 56 dp: 264 dp on the 320 dp of the smallest phones, 280 on 336
// and 304 on 360
private val DRAWER_WIDTHS_DP = listOf(264f, 280f, 304f)
private const val DRAWER_COLUMN_PADDING_DP = 16f
// The system font size: the default, two larger steps and the largest of Android
private val FONT_SCALES = listOf(1f, 1.15f, 1.3f, 2f)
// The label's size, and the smallest it is made to fit its cell
private const val LABEL_TEXT_SIZE_SP = 11f
private const val LABEL_MIN_TEXT_SIZE_DP = 9f
// How far apart the icons of a row may be drawn, and the least gap between two labels
private const val MAX_ICON_OFFSET_DP = 0.5f
private const val MIN_LABEL_GAP_DP = 2f

// The panel of the phone drawer, composed for real with the real list of actions, in French: the
// language with the longest labels
class ActionPanelTest {

    // What a cell shows, what a screen reader says of it and what a click on it sends
    private class Cell(val label: String, val description: String, val action: ActionBarAction)

    // In the order of the grid: 1 compact row of 4 cells
    private val cells = listOf(
        Cell("Favori", "Favoris", ActionBarAction.BookmarkCurrentNote),
        Cell("Importer", "Importer une note", ActionBarAction.ImportNote),
        Cell("Exporter", "Exporter", ActionBarAction.DownloadCurrentNote),
        Cell("Partager", "Partager", ActionBarAction.ShareCurrentNote),
    )

    private val exportMenuActions = listOf(
        "Télécharger note" to ActionBarAction.DownloadCurrentNote,
        "Télécharger dossier" to ActionBarAction.DownloadCurrentFolder,
        "Exporter en image" to ActionBarAction.ExportCurrentNoteAsImage,
        "Exporter en PDF" to ActionBarAction.ExportCurrentNoteAsPdf,
    )

    // An icon that fills its whole box
    private val square = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(0f, 0f)
        horizontalLineTo(24f)
        verticalLineTo(24f)
        horizontalLineTo(0f)
        close()
    }.build()

    private val sent = mutableListOf<ActionBarAction>()

    private lateinit var scene: ImageComposeScene
    private var frameNanos = 0L

    @BeforeTest
    fun composeThePanelInFrench() = composeThePanel(Locale.FRANCE)

    private fun composeThePanel(
        locale: Locale,
        items: List<ActionStateItem> = actionStateItems { sent += it },
        panelWidthDp: Float = PANEL_WIDTH_DP,
        sceneHeightDp: Float = SCENE_HEIGHT_DP,
        fontScale: Float = 1f
    ) {
        Locale.setDefault(locale)
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(
                width = (panelWidthDp * DENSITY).roundToInt(),
                height = (sceneHeightDp * DENSITY).roundToInt(),
                density = Density(DENSITY, fontScale),
                coroutineContext = Dispatchers.Main
            ) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        ActionPanel(actionStateItems = items)
                    }
                }
            }
        }
        render()
    }

    @AfterTest
    fun closeThePanel() {
        SwingUtilities.invokeAndWait { scene.close() }
    }

    @Test
    fun fourCellsEachNamedByTheFullLabelOfItsAction() {
        val cellNodes = cellNodes()

        assertEquals(4, cellNodes.size)
        assertEquals(
            cells.map { listOf(it.description) },
            cellNodes.map { it.config.getOrNull(SemanticsProperties.ContentDescription) }
        )
    }

    @Test
    fun eachCellShowsItsLabelAndIsWideEnoughForIt() {
        cellNodes().zip(cells).forEach { (node, cell) ->
            assertEquals(listOf(cell.label), node.config.getOrNull(SemanticsProperties.Text)?.map { it.text })

            val layout = labelLayout(cell.label)
            val labelWidth = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            assertTrue(
                labelWidth <= node.boundsInRoot.width,
                "'${cell.label}' needs ${labelWidth / DENSITY} dp, its cell has ${node.boundsInRoot.width / DENSITY} dp"
            )
            // A label too narrow for its box is cut where its one line breaks, or ends in an ellipsis
            assertTrue(layout.getLineEnd(0) == cell.label.length && !layout.isLineEllipsized(0), "'${cell.label}' is cut")
        }
    }

    // A label too wide for its cell is made smaller: whole, on one line and inside its cell
    @Test
    fun everyLabelIsWholeInItsCellAtEveryDrawerWidthAndFontSize() {
        val cut = mutableListOf<String>()

        atEveryDrawerWidthAndFontSize { panel ->
            cellNodes().forEach { cell ->
                val label = cell.config[SemanticsProperties.Text].single().text
                val layout = labelLayout(label)
                val labelBounds = labelNode(label).boundsInRoot
                val cellBounds = cell.boundsInRoot
                val labelWidth = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                val whole = layout.lineCount == 1 && layout.getLineEnd(0) == label.length &&
                    !layout.isLineEllipsized(0) && !layout.multiParagraph.didExceedMaxLines
                val inside = labelWidth <= cellBounds.width &&
                    labelBounds.left >= cellBounds.left && labelBounds.right <= cellBounds.right &&
                    labelBounds.top >= cellBounds.top && labelBounds.bottom <= cellBounds.bottom
                if (!whole || !inside) {
                    cut += "$panel: '$label' needs ${labelWidth / DENSITY} dp, its cell has ${cellBounds.width / DENSITY} dp"
                }
            }
        }

        assertTrue(cut.isEmpty(), cut.joinToString("\n"))
    }

    // A smaller label does not move its icon down: the icons of a row are level. Every cell has
    // the same red square here, so the first red row of pixels in a cell is the top of its icon
    @Test
    fun theIconsOfARowAreLevelAtEveryDrawerWidthAndFontSize() {
        val squares = actionStateItems { }.map {
            if (it.imageVector == ActionbarIconPack.Dots) it else it.copy(imageVector = square, iconTint = Color.Red)
        }
        val notLevel = mutableListOf<String>()

        atEveryDrawerWidthAndFontSize(squares) { panel ->
            val pixels = render()
            cellNodes().groupBy { it.boundsInRoot.top }.values.forEach { row ->
                val tops = row.map { cell ->
                    val bounds = cell.boundsInRoot
                    val x = bounds.center.x.roundToInt()
                    val top = bounds.top.roundToInt()
                    (top until bounds.bottom.roundToInt()).first { y -> pixels[x, y].isRed() } - top
                }
                if (tops.max() - tops.min() > MAX_ICON_OFFSET_DP * DENSITY) {
                    notLevel += "$panel: the icons are ${tops.map { it / DENSITY }} dp under the top of their cell"
                }
            }
        }

        assertTrue(notLevel.isEmpty(), notLevel.joinToString("\n"))
    }

    // Two labels that touch read as one word: « NouvelleImporter »
    @Test
    fun neighbouringLabelsKeepAGapAtEveryDrawerWidthAndFontSize() {
        val touching = mutableListOf<String>()

        atEveryDrawerWidthAndFontSize { panel ->
            cellNodes().groupBy { it.boundsInRoot.top }.values.forEach { row ->
                row.map { labelNode(it.label()) }
                    .sortedBy { it.boundsInRoot.left }
                    .zipWithNext { left, right ->
                        val gap = right.boundsInRoot.left - left.boundsInRoot.right
                        if (gap < MIN_LABEL_GAP_DP * DENSITY) {
                            touching += "$panel: '${left.label()}' and '${right.label()}' are ${gap / DENSITY} dp apart"
                        }
                    }
            }
        }

        assertTrue(touching.isEmpty(), touching.joinToString("\n"))
    }

    // The panel at every drawer width and font size, in French and in English
    private fun atEveryDrawerWidthAndFontSize(
        items: List<ActionStateItem> = actionStateItems { sent += it },
        check: (panel: String) -> Unit
    ) {
        listOf(Locale.FRANCE, Locale.US).forEach { locale ->
            DRAWER_WIDTHS_DP.forEach { drawerWidth ->
                FONT_SCALES.forEach { fontScale ->
                    closeThePanel()
                    composeThePanel(locale, items, panelWidthDp = drawerWidth - DRAWER_COLUMN_PADDING_DP, fontScale = fontScale)
                    check("${locale.language}, drawer ${drawerWidth.roundToInt()} dp, font x$fontScale")
                }
            }
        }
    }

    // Under 9 dp a label is not made smaller: it ends in an ellipsis. Skia draws the ellipsis but
    // does not report it, and the layout keeps the size of the style, so the test looks at the
    // label's width, which follows its size, and at what it is laid out with
    @Test
    fun aLabelTooWideAtTheSmallestSizeEndsInAnEllipsis() {
        val widthAtFullSize = labelLayout("Partager").multiParagraph.intrinsics.maxIntrinsicWidth
        closeThePanel()
        composeThePanel(Locale.FRANCE, panelWidthDp = 120f, fontScale = 2f)

        val layout = labelLayout("Partager")
        assertEquals(
            LABEL_MIN_TEXT_SIZE_DP / LABEL_TEXT_SIZE_SP,
            layout.multiParagraph.intrinsics.maxIntrinsicWidth / widthAtFullSize,
            0.01f
        )
        assertEquals(1, layout.layoutInput.maxLines)
        assertEquals(TextOverflow.Ellipsis, layout.layoutInput.overflow)
    }

    @Test
    fun eachCellIsATouchTargetOfAtLeast48dp() {
        cellNodes().zip(cells).forEach { (node, cell) ->
            val bounds = node.boundsInRoot
            assertTrue(
                bounds.width >= MIN_TOUCH_TARGET_DP * DENSITY && bounds.height >= MIN_TOUCH_TARGET_DP * DENSITY,
                "'${cell.label}' is ${bounds.width / DENSITY} x ${bounds.height / DENSITY} dp"
            )
        }
    }

    // The short labels are new: without them in values/ the drawer stops on a missing resource
    // on a phone that is not in French
    @Test
    fun theLabelsAreInEnglishToo() {
        closeThePanel()
        composeThePanel(Locale.US)

        assertEquals(
            listOf("Bookmark", "Import", "Export", "Share"),
            cellNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.single()?.text }
        )
        assertEquals("Export", cellNodes()[2].config[SemanticsProperties.ContentDescription].single())
    }

    @Test
    fun aClickOnACellSendsItsAction() {
        cellNodes().zip(cells).forEach { (node, cell) ->
            if (cell.label == "Exporter") return@forEach
            clickAt(node.boundsInRoot.center)
            render()

            assertEquals(listOf(cell.action), sent, cell.label)
            sent.clear()
        }
    }

    @Test
    fun clickingExporterOpensMenuWithAllFourExportActions() {
        closeThePanel()
        composeThePanel(Locale.FRANCE, sceneHeightDp = 360f)
        exportMenuActions.forEach { (menuLabel, expectedAction) ->
            val exportCell = cellNodes().single { it.label() == "Exporter" }
            clickAt(exportCell.boundsInRoot.center)
            render()

            val menuItem = onUi {
                scene.semanticsOwners.flatMap { allNodes(it.rootSemanticsNode) }
                    .first {
                        SemanticsActions.OnClick in it.config &&
                            it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == menuLabel } == true
                    }
            }
            clickAt(menuItem.boundsInRoot.center)
            render()

            assertEquals(listOf(expectedAction), sent, menuLabel)
            sent.clear()
        }
    }

    // Behind the panel the real ViewModel: clicking Favori with no note open asks to open one
    @Test
    fun aClickOnFavoriWithNoNoteOpenAsksToOpenOne() = runBlocking {
        EditorTestApp().use { app ->
            closeThePanel()
            composeThePanel(Locale.FRANCE, app.sharedComponentViewModel.actionBarUiState.actionStateItems)

            val favori = cellNodes().single { it.config.getOrNull(SemanticsProperties.Text)?.single()?.text == "Favori" }
            clickAt(favori.boundsInRoot.center)
            render()

            assertEquals(listOf("Ouvrez une note pour la mettre en favori"), app.noteeManager.snackbars.map { it.toTextString() })
        }
    }

    // A grid line would run across the whole grid: no column or row of pixels between the first
    // and the last cell may be mostly something else than the card
    @Test
    fun noGridLineIsDrawnBetweenTheCells() {
        val pixels = render()
        val cellBounds = cellNodes().map { it.boundsInRoot }
        val xs = cellBounds.minOf { it.left }.roundToInt() until cellBounds.maxOf { it.right }.roundToInt()
        val ys = cellBounds.minOf { it.top }.roundToInt() until cellBounds.maxOf { it.bottom }.roundToInt()
        val card = xs.flatMap { x -> ys.map { y -> pixels[x, y] } }.groupingBy { it }.eachCount().maxBy { it.value }.key
        val isInk = { x: Int, y: Int -> !pixels[x, y].isCloseTo(card) }

        xs.forEach { x ->
            val ink = ys.count { y -> isInk(x, y) }
            assertTrue(ink < ys.count() * 0.8f, "a line runs down at ${x / DENSITY} dp")
        }
        ys.forEach { y ->
            val ink = xs.count { x -> isInk(x, y) }
            assertTrue(ink < xs.count() * 0.8f, "a line runs across at ${y / DENSITY} dp")
        }
    }

    private fun Color.isCloseTo(other: Color) =
        abs(red - other.red) < 0.12f && abs(green - other.green) < 0.12f && abs(blue - other.blue) < 0.12f

    // Not the white card, not the grey label
    private fun Color.isRed() = red - green > 0.3f && red - blue > 0.3f

    private fun SemanticsNode.label() = config[SemanticsProperties.Text].single().text

    // The clickable elements, the top row first and each row from the left
    private fun cellNodes(): List<SemanticsNode> = onUi {
        scene.semanticsOwners.flatMap { allNodes(it.rootSemanticsNode) }
            .filter { SemanticsActions.OnClick in it.config }
            .sortedWith(compareBy({ it.boundsInRoot.top }, { it.boundsInRoot.left }))
    }

    // The text of the label, under its cell
    private fun labelNode(label: String): SemanticsNode = onUi {
        scene.semanticsOwners.flatMap { allNodes(it.unmergedRootSemanticsNode) }
            .single { it.config.getOrNull(SemanticsProperties.Text)?.map { text -> text.text } == listOf(label) }
    }

    // The text layout of the label as the cell drew it
    private fun labelLayout(label: String): TextLayoutResult {
        val node = labelNode(label)
        return onUi {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            layouts.single()
        }
    }

    private fun allNodes(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap { allNodes(it) }

    private fun clickAt(position: Offset) = SwingUtilities.invokeAndWait {
        scene.sendPointerEvent(PointerEventType.Move, position)
        scene.sendPointerEvent(
            PointerEventType.Press,
            position,
            buttons = PointerButtons(isPrimaryPressed = true),
            button = PointerButton.Primary
        )
        scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
    }

    // A few frames, so what a click changed is composed and drawn
    private fun render(): PixelMap = onUi {
        repeat(3) {
            frameNanos += 16_000_000L
            scene.render(frameNanos)
        }
        scene.render(frameNanos).toComposeImageBitmap().toPixelMap()
    }

    private fun <T> onUi(block: () -> T): T {
        var result: Result<T>? = null
        SwingUtilities.invokeAndWait { result = runCatching(block) }
        return result!!.getOrThrow()
    }
}
