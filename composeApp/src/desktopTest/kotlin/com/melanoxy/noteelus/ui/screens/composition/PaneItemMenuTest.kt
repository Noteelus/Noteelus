package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_api_enter_key
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import noteelus.composeapp.generated.resources.composition_menu_edit_in_editor
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Every item of the rendered pane has an edit-in-editor menu, opening without breaking existing clicks
class PaneItemMenuTest {

    private val editedKeys = CopyOnWriteArrayList<String>()
    private var actionClicked = false
    private var detailsOpen = true

    private val realLocale = Locale.getDefault()

    private val codeItem = CompositionItem.Code(
        key = "code 0",
        language = "kotlin",
        code = AnnotatedString("val answer = 42")
    )
    private val paragraphItem = CompositionItem.Text(
        key = "text 0",
        text = AnnotatedString("A simple paragraph to edit in editor")
    )
    private val innerCode = CompositionItem.Code(
        key = "inner code",
        language = "kotlin",
        code = AnnotatedString("val inner = 1")
    )
    private val innerText = CompositionItem.Text(
        key = "inner text",
        text = AnnotatedString("inner text block")
    )
    private val detailsItem = CompositionItem.Details(
        key = "details 0",
        title = AnnotatedString("Section title"),
        isOpen = detailsOpen,
        onOpenChange = { detailsOpen = it },
        items = listOf(innerCode, innerText)
    )
    private val errorItem = CompositionItem.Error(
        key = "error 0",
        raw = "error raw",
        reason = Res.string.composition_error_cannot_show,
        action = CompositionAction(Res.string.composition_api_enter_key, onClick = { actionClicked = true })
    )

    private val uiState = CompositionUiState(
        windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
        compositionItemListStateFlow = MutableStateFlow(
            listOf(codeItem, paragraphItem, detailsItem, errorItem)
        ),
        isFullScreenStateFlow = MutableStateFlow(false),
        onLeaveFullScreen = {},
        onEditInEditor = { editedKeys += it }
    )

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(realLocale)
    }

    @Test
    fun rightClickOnCodeBlockOpensMenuAndClickingItCallsOnEditInEditor() = runBlocking<Unit> {
        val scene = TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = uiState)
            }
        }
        scene.renderFrame()
        try {
            val codeBounds = scene.texts.first { it.first == "val answer = 42" }.second
            scene.rightClickAt(codeBounds.center.x, codeBounds.center.y)
            scene.renderFrame()

            val menuText = getString(Res.string.composition_menu_edit_in_editor)
            assertNotNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
                },
                "Menu entry node appears after right clicking"
            )

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
            }
            scene.renderFrame()

            assertEquals(listOf("code 0"), editedKeys.toList(), "onEditInEditor called once with code block key")
            // The popup leaves with an animation: the clock has to move for it to be gone
            var isGone = false
            repeat(40) {
                if (!isGone) {
                    scene.clockMillis += 500
                    scene.renderFrame()
                    Thread.sleep(50)
                    isGone = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true } == null
                }
            }
            assertTrue(isGone, "Menu closes after choosing entry")
        } finally {
            scene.close()
        }
    }

    @Test
    fun longPressOnParagraphOpensMenuAndClickingItCallsOnEditInEditor() = runBlocking<Unit> {
        val scene = TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = uiState)
            }
        }
        scene.renderFrame()
        try {
            val paragraphBounds = scene.texts.first { it.first.contains("A simple paragraph") }.second
            scene.longPressAt(paragraphBounds.center.x, paragraphBounds.center.y)
            scene.renderFrame()

            val menuText = getString(Res.string.composition_menu_edit_in_editor)
            assertNotNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
                },
                "Menu entry node appears after long press"
            )

            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
            }
            scene.renderFrame()

            assertEquals(listOf("text 0"), editedKeys.toList(), "onEditInEditor called once with paragraph key")
        } finally {
            scene.close()
        }
    }

    @Test
    fun theMenuEntryReadsInEnglishAndInFrench() = runBlocking<Unit> {
        fun entryIn(locale: Locale): String = runBlocking {
            Locale.setDefault(locale)
            getString(Res.string.composition_menu_edit_in_editor)
        }
        assertEquals("Edit in editor", entryIn(Locale.US))
        assertEquals("Modifier dans l'éditeur", entryIn(Locale.FRANCE))
    }

    // Opens the menu of the item with a right click at the middle of the text, and chooses its entry
    private fun rightClickAndChoose(text: String) = runBlocking {
        val menuText = getString(Res.string.composition_menu_edit_in_editor)
        fun isEntry(node: androidx.compose.ui.semantics.SemanticsNode) =
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
        val scene = TestScene { NoteeTheme { CompositionScreen(compositionUiState = uiState) } }
        scene.renderFrame()
        try {
            val bounds = scene.texts.first { it.first == text }.second
            scene.rightClickAt(bounds.center.x, bounds.center.y)
            scene.renderFrame()
            assertEquals(1, scene.allBoundsOf(::isEntry).size, "One menu opens, not the menu of each item around")
            scene.clickOn(::isEntry)
            scene.renderFrame()
        } finally {
            scene.close()
        }
    }

    @Test
    fun aRightClickOnAnInnerItemOpensTheMenuOfThatItemOnly() {
        rightClickAndChoose("val inner = 1")

        assertEquals(listOf("inner code"), editedKeys.toList())
    }

    @Test
    fun aRightClickOnTheTitleOfASectionOpensTheMenuOfTheSection() {
        rightClickAndChoose("Section title")

        assertEquals(listOf("details 0"), editedKeys.toList())
    }

    @Test
    fun normalClicksKeepWorkingForTogglesDetailsAndButtons() = runBlocking<Unit> {
        val app = EditorTestApp()
        val (folder, notes) = app.folder("Folder", "Note" to "- [ ] a")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText("- [ ] a")

        val scene = TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
        scene.renderFrame()
        try {
            app.waitUntil("toggle is drawn") { scene.toggles.isNotEmpty() }
            scene.clickAt(scene.toggles[0].second.x, scene.toggles[0].second.y)
            app.waitForEditorText("- [x] a")
        } finally {
            scene.close()
            app.close()
        }

        // Test Details title click and Error action click with the explicit pane
        val testScene = TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = uiState)
            }
        }
        testScene.renderFrame()
        try {
            val titleBounds = testScene.texts.first { it.first == "Section title" }.second
            testScene.clickAt(titleBounds.center.x, titleBounds.center.y)
            testScene.renderFrame()
            assertEquals(false, detailsOpen, "Clicking Details title toggles its open state")

            val actionText = getString(Res.string.composition_api_enter_key)
            testScene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == actionText } == true
            }
            testScene.renderFrame()
            assertTrue(actionClicked, "Clicking error card action button fires onClick")
        } finally {
            testScene.close()
        }
    }

    @Test
    fun primaryClickOnCodeBlockOpensNoMenu() = runBlocking<Unit> {
        val scene = TestScene {
            NoteeTheme {
                CompositionScreen(compositionUiState = uiState)
            }
        }
        scene.renderFrame()
        try {
            val codeBounds = scene.texts.first { it.first == "val answer = 42" }.second
            scene.clickAt(codeBounds.center.x, codeBounds.center.y)
            scene.renderFrame()

            val menuText = getString(Res.string.composition_menu_edit_in_editor)
            assertNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
                },
                "Normal primary click opens no menu"
            )
            assertTrue(editedKeys.isEmpty())
        } finally {
            scene.close()
        }
    }

    @Test
    fun itemCalledWithOneArgumentDrawsNoMenu() = runBlocking<Unit> {
        val scene = TestScene {
            NoteeTheme {
                NoteeCompositionItem(item = codeItem)
            }
        }
        scene.renderFrame()
        try {
            val codeBounds = scene.texts.first { it.first == "val answer = 42" }.second
            scene.rightClickAt(codeBounds.center.x, codeBounds.center.y)
            scene.renderFrame()

            val menuText = getString(Res.string.composition_menu_edit_in_editor)
            assertNull(
                scene.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == menuText } == true
                },
                "One argument call draws no menu on right click"
            )
        } finally {
            scene.close()
        }
    }
}
