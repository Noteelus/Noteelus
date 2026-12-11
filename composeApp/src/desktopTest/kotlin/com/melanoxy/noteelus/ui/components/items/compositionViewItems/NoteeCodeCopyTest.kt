package com.melanoxy.noteelus.ui.components.items.compositionViewItems

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode.NoteeCode
import com.melanoxy.noteelus.ui.screens.composition.LocalDrawsPdf
import com.melanoxy.noteelus.ui.screens.composition.NoteePaneBlock
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownWritten
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_code_copied
import noteelus.composeapp.generated.resources.composition_code_copy
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeCodeCopyTest {

    private class FakeClipboard : ClipboardManager {
        @Volatile
        var text: String? = null

        override fun getText(): AnnotatedString? = text?.let { AnnotatedString(it) }

        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString.text
        }
    }

    private suspend fun waitUntil(
        what: String,
        timeoutMillis: Long = 3_000,
        condition: suspend () -> Boolean,
    ) {
        val met = withTimeoutOrNull(timeoutMillis) {
            while (!condition()) delay(10)
            true
        }
        assertTrue(met == true, "Timed out waiting until $what")
    }

    private fun TestScene.findByDescription(description: String) = boundsOf {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    @Test
    fun copyButtonIsHiddenAtRestAndAppearsOnHoverToCopy() = runBlocking {
        val copyLabel = getString(Res.string.composition_code_copy)
        val copiedLabel = getString(Res.string.composition_code_copied)
        val codeText = "{\n  \"a\": 1\n}"
        val clipboard = FakeClipboard()

        TestScene {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().padding(24.dp)) {
                        NoteeCode(code = AnnotatedString(codeText))
                    }
                }
            }
        }.use { screen ->
            screen.renderFrame()
            assertNull(screen.findByDescription(copyLabel), "Copy button should be hidden at rest")

            val codeRect = checkNotNull(screen.texts.firstOrNull { it.first == codeText }?.second)
            screen.hoverAt(codeRect.center.x, codeRect.center.y)
            waitUntil("copy button appears on hover") {
                screen.clockMillis += 50
                screen.findByDescription(copyLabel) != null
            }

            val buttonBounds = checkNotNull(screen.findByDescription(copyLabel))
            assertTrue(buttonBounds.right <= 776f && buttonBounds.right >= 740f, "Button should sit inside the right edge of the code box (got $buttonBounds)")
            assertTrue(buttonBounds.top >= 24f && buttonBounds.top <= 40f, "Button should sit near the top edge of the code box (got $buttonBounds)")
            assertTrue(buttonBounds.center.x > codeRect.center.x, "Button should sit on the right side of the code box")

            screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyLabel) == true
            }
            assertEquals(codeText, clipboard.text)

            waitUntil("button switches to copied state") {
                screen.clockMillis += 50
                screen.findByDescription(copiedLabel) != null
            }

            // Move outside the code box and wait past the 1500 ms confirmation delay + fade out
            screen.hoverAt(10f, 550f)
            waitUntil("copy button fades away after leaving and confirmation ends", timeoutMillis = 4_000) {
                screen.clockMillis += 100
                screen.findByDescription(copyLabel) == null && screen.findByDescription(copiedLabel) == null
            }
        }
    }

    @Test
    fun copyButtonWorksInEditableCodeBlockWithoutWriting() = runBlocking {
        val copyLabel = getString(Res.string.composition_code_copy)
        val copiedLabel = getString(Res.string.composition_code_copied)
        val codeText = "println(\"hello\")"
        val clipboard = FakeClipboard()
        var wrote = false
        var focusChanged = false
        val editing = NoteeShownEditing(
            block = NoteePaneBlock(start = 0, text = "```kotlin\n$codeText\n```"),
            write = { _, _, _, _, _, _, _ ->
                wrote = true
                NoteeShownWritten.Refused
            },
            isInNote = { true },
            onUndo = {},
            onRedo = {},
            onFocusChange = { _, _ -> focusChanged = true },
            tabText = "    ",
        )

        TestScene {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().padding(24.dp)) {
                        NoteeCode(code = AnnotatedString(codeText), editing = editing)
                    }
                }
            }
        }.use { screen ->
            screen.renderFrame()
            assertNull(screen.findByDescription(copyLabel))

            val codeRect = checkNotNull(screen.texts.firstOrNull { it.first == codeText }?.second)
            screen.hoverAt(codeRect.center.x, codeRect.center.y)
            waitUntil("copy button appears on hover in editable code block") {
                screen.clockMillis += 50
                screen.findByDescription(copyLabel) != null
            }

            screen.clickOn {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(copyLabel) == true
            }
            assertEquals(codeText, clipboard.text)
            waitUntil("copied confirmation appears") {
                screen.clockMillis += 50
                screen.findByDescription(copiedLabel) != null
            }
            assertFalse(wrote, "Copying must not write to the note")
            assertFalse(focusChanged, "Clicking copy must not steal or change field focus")
        }
    }

    @Test
    fun copyButtonDoesNotAppearForEmptyCodeOrExport() = runBlocking {
        val copyLabel = getString(Res.string.composition_code_copy)
        val clipboard = FakeClipboard()

        TestScene {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().padding(24.dp)) {
                        NoteeCode(code = AnnotatedString(""))
                    }
                }
            }
        }.use { screen ->
            screen.renderFrame()
            screen.hoverAt(100f, 36f)
            screen.clockMillis += 300
            screen.renderFrame()
            assertNull(screen.findByDescription(copyLabel), "Empty code block should not show copy button")
        }

        TestScene {
            CompositionLocalProvider(
                LocalClipboardManager provides clipboard,
                LocalDrawsPdf provides true,
            ) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize().padding(24.dp)) {
                        NoteeCode(code = AnnotatedString("val x = 1"))
                    }
                }
            }
        }.use { screen ->
            screen.renderFrame()
            val codeRect = screen.texts.firstOrNull { it.first == "val x = 1" }?.second
            assertNotNull(codeRect)
            screen.hoverAt(codeRect.center.x, codeRect.center.y)
            screen.clockMillis += 300
            screen.renderFrame()
            assertNull(screen.findByDescription(copyLabel), "Export rendering should not show copy button")
        }
    }
}
