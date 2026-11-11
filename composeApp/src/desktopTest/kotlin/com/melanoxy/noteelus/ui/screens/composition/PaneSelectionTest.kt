package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_api_enter_key
import noteelus.composeapp.generated.resources.composition_banner_newer_version
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Read-only items allow selection and copying within each item boundary
class PaneSelectionTest {

    private var actionClicked = false

    private val codeItem = CompositionItem.Code(
        key = "code 0",
        language = "kotlin",
        code = AnnotatedString("val firstLine = 1\nval secondLine = 2\nval thirdLine = 3")
    )
    private val unknownItem = CompositionItem.Unknown(
        key = "unknown 0",
        raw = "::foo[x]"
    )
    private val errorItem = CompositionItem.Error(
        key = "error 0",
        raw = "error raw text",
        reason = Res.string.composition_error_cannot_show,
        action = CompositionAction(Res.string.composition_api_enter_key, onClick = { actionClicked = true })
    )
    private val bannerItem = CompositionItem.Banner(
        key = "banner 0",
        text = Res.string.composition_banner_newer_version
    )
    private val paragraphItem = CompositionItem.Text(
        key = "text 0",
        text = AnnotatedString("A paragraph of plain text placed below the read-only items")
    )

    private val uiState = CompositionUiState(
        windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
        compositionItemListStateFlow = MutableStateFlow(
            listOf(codeItem, unknownItem, errorItem, bannerItem, paragraphItem)
        ),
        isFullScreenStateFlow = MutableStateFlow(false),
        onLeaveFullScreen = {}
    )

    // Drawn once before each test reads it: the frames of the scene come on their own a little later
    private val scene = TestScene {
        NoteeTheme {
            CompositionScreen(compositionUiState = uiState)
        }
    }.also { it.renderFrame() }

    @AfterTest
    fun close() = scene.close()

    // Checks whether any pixel changed inside the given rectangle between two frames
    private fun hasPixelsChanged(before: ByteArray, after: ByteArray, rect: Rect): Boolean {
        val imgBefore = ImageIO.read(ByteArrayInputStream(before))
        val imgAfter = ImageIO.read(ByteArrayInputStream(after))
        val left = rect.left.toInt().coerceAtLeast(0)
        val top = rect.top.toInt().coerceAtLeast(0)
        val right = rect.right.toInt().coerceAtMost(imgBefore.width)
        val bottom = rect.bottom.toInt().coerceAtMost(imgBefore.height)
        for (y in top until bottom) {
            for (x in left until right) {
                if (imgBefore.getRGB(x, y) != imgAfter.getRGB(x, y)) return true
            }
        }
        return false
    }

    @Test
    fun draggingAcrossCodeBlockSelectsTextAndChangesPixels() {
        val bounds = scene.texts.first { it.first.contains("firstLine") }.second
        val before = scene.png()

        scene.drag(bounds.left + 5f, bounds.center.y, bounds.right - 5f, bounds.center.y)
        scene.renderFrame()

        val after = scene.png()
        assertTrue(hasPixelsChanged(before, after, bounds), "Dragging across code text changes its pixels")
    }

    @Test
    fun draggingAcrossUnknownLineSelectsTextAndChangesPixels() {
        val bounds = scene.texts.first { it.first == "::foo[x]" }.second
        val before = scene.png()

        scene.drag(bounds.left + 5f, bounds.center.y, bounds.right - 5f, bounds.center.y)
        scene.renderFrame()

        val after = scene.png()
        assertTrue(hasPixelsChanged(before, after, bounds), "Dragging across unknown directive text changes its pixels")
    }

    // Under load the scene's own thread has not drawn yet when a test starts, and no text is found
    @BeforeTest
    fun waitForTheFirstFrame() {
        repeat(300) {
            if (scene.texts.isNotEmpty()) return
            scene.renderFrame()
            Thread.sleep(10)
        }
    }

    @Test
    fun draggingAcrossErrorCardTextChangesPixels() {
        val bounds = scene.texts.first { it.first == "error raw text" }.second
        val before = scene.png()

        scene.drag(bounds.left + 5f, bounds.center.y, bounds.right - 5f, bounds.center.y)
        scene.renderFrame()

        val after = scene.png()
        assertTrue(hasPixelsChanged(before, after, bounds), "Dragging across error card text changes its pixels")
    }

    @Test
    fun draggingAcrossBannerTextChangesPixels() {
        val bannerText = runBlocking { getString(Res.string.composition_banner_newer_version) }
        val bounds = scene.texts.first { it.first == bannerText }.second
        val before = scene.png()

        scene.drag(bounds.left + 5f, bounds.center.y, bounds.right - 5f, bounds.center.y)
        scene.renderFrame()

        val after = scene.png()
        assertTrue(hasPixelsChanged(before, after, bounds), "Dragging across banner text changes its pixels")
    }

    @Test
    fun dragStartingInCodeAndEndingInParagraphDoesNotSelectParagraph() {
        val codeBounds = scene.texts.first { it.first.contains("firstLine") }.second
        val paragraphBounds = scene.texts.first { it.first.contains("plain text") }.second
        val before = scene.png()

        scene.drag(codeBounds.left + 5f, codeBounds.center.y, paragraphBounds.center.x, paragraphBounds.center.y)
        scene.renderFrame()

        val after = scene.png()
        assertFalse(
            hasPixelsChanged(before, after, paragraphBounds),
            "Selection does not spill into the paragraph below"
        )
    }

    @Test
    fun errorCardActionButtonStillFiresOnClick() {
        val actionText = runBlocking { getString(Res.string.composition_api_enter_key) }
        scene.clickOn { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == actionText } == true
        }
        scene.renderFrame()

        assertTrue(actionClicked, "The error card action button still handles clicks")
    }
}
