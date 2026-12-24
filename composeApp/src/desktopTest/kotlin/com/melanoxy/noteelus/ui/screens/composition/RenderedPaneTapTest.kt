package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.state.ToggleableState
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteeUriHandler
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// A tap on the drawn rendered pane: a box writes itself into the note, a link opens through the
// platform
class RenderedPaneTapTest {

    private val app = EditorTestApp()

    // The addresses the pane asked the platform to open
    private val opened = CopyOnWriteArrayList<String>()

    // When true the platform throws, as Desktop.browse does for an address java.net.URI cannot read
    @Volatile
    private var platformCannotOpen = false

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
            if (platformCannotOpen) throw IllegalStateException("Cannot open $uri")
        }
    }

    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    @Test
    fun tappingABoxOfThePaneTicksItInTheNote() = runBlocking {
        openNote("- [ ] a\n- [ ] b")
        app.waitUntil("two boxes are drawn") { scene.toggles.size == 2 }

        scene.clickAt(scene.toggles[1].second.x, scene.toggles[1].second.y)

        app.waitForEditorText("- [ ] a\n- [x] b")
        app.waitUntil("the box is drawn ticked") {
            scene.toggles.map { it.first } == listOf(ToggleableState.Off, ToggleableState.On)
        }
    }

    @Test
    fun tappingALinkOfThePaneOpensItsAddress() = runBlocking {
        openNote("Read [the doc](https://example.com/doc) first")
        app.waitUntil("the paragraph is drawn") { scene.texts.any { it.first == "Read the doc first" } }
        val paragraph = scene.texts.first { it.first == "Read the doc first" }.second

        // Into "the doc": past "Read ", about a third of the way
        scene.clickAt(paragraph.left + paragraph.width / 3, paragraph.center.y)

        app.waitUntil("the address is opened") { opened.toList() == listOf("https://example.com/doc") }
    }

    // A phone keyboard types Https:// at the start of a line, and Android finds no app for it
    @Test
    fun tappingALinkTypedWithACapitalOpensItsSchemeInSmallLetters() = runBlocking {
        openNote("Https://example.com/Horaires")
        app.waitUntil("the address is drawn") { scene.texts.any { it.first == "Https://example.com/Horaires" } }
        val address = scene.texts.first { it.first == "Https://example.com/Horaires" }.second

        scene.clickAt(address.left + address.width / 3, address.center.y)

        app.waitUntil("the address is opened") { opened.toList() == listOf("https://example.com/Horaires") }
    }

    @Test
    fun tappingALinkThePlatformCannotOpenDoesNothing() = runBlocking {
        platformCannotOpen = true
        openNote("Read [the doc](https://example.com/doc) first")
        app.waitUntil("the paragraph is drawn") { scene.texts.any { it.first == "Read the doc first" } }
        val paragraph = scene.texts.first { it.first == "Read the doc first" }.second

        // A tap that throws would come out of here
        scene.clickAt(paragraph.left + paragraph.width / 3, paragraph.center.y)

        app.waitUntil("the platform is asked") { opened.toList() == listOf("https://example.com/doc") }
    }

    @Test
    fun aLinkThePlatformCannotOpenDoesNothing() {
        val failing = object : UriHandler {
            override fun openUri(uri: String) = throw IllegalStateException("No browser for $uri")
        }

        NoteeUriHandler(failing).openUri("https://example.com/doc")
        NoteeUriHandler(platformUriHandler).openUri("https://example.com/doc")

        assertEquals(listOf("https://example.com/doc"), opened.toList())
    }
}
