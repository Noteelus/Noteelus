package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.common.window.TabletSettings
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FieldTag = "fake_field"

// The phone's layout given a tablet: one pane or two by the window's class, and panes that keep
// what they remember from one arrangement to the other
class MobileTwoPaneLayoutTabletTest {

    private val settings = TabletSettings(InMemoryDeviceSettings())
    private val paneIndex = MutableStateFlow(0)
    private val composed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private var isTablet by mutableStateOf(false)

    // How many times the fake editor started anew, and what its remembered value holds
    private var editorStarts = 0
    private var held: (() -> Int)? = null
    private var hold: ((Int) -> Unit)? = null

    private var scene: TestScene? = null

    @AfterTest
    fun close() {
        scene?.close()
    }

    private fun mount(hasTablet: Boolean = true): TestScene = TestScene(width = 1194, height = 834) {
        NoteeTheme(themeMode = ThemeMode.Light) {
            MobileTwoPaneLayout(
                modifier = Modifier.fillMaxSize(),
                twoPaneLayoutUiState = remember {
                    TwoPaneLayoutUiState(
                        twoPaneLayoutEventSharedFlow = MutableSharedFlow<TwoPaneEvent>(),
                        isOnMinimalistVersionStateFlow = MutableStateFlow(false),
                        isSecondScreenToFoldStateFlow = MutableStateFlow(false),
                        onUnFoldSecondScreen = {},
                        paneIndexStateFlow = paneIndex,
                        onPaneIndexChange = { paneIndex.value = it },
                    )
                },
                actionBarUiState = remember { emptyActionBarUiState() },
                firstContent = {
                    FakePane(FakeEditorTag, composed) {
                        var number by remember { editorStarts++; mutableStateOf(0) }
                        var text by remember { mutableStateOf("") }
                        held = { number }
                        hold = { number = it }
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.semantics { testTag = FieldTag },
                        )
                    }
                },
                secondContent = { FakePane(FakeNoteTag, composed) },
                actionBar = {},
                adaptToSoftKeyboard = false,
                tablet = if (hasTablet) remember(isTablet) { TabletLayout(isTablet, settings) } else null,
            )
        }
    }.also { scene = it; it.settle() }

    private fun TestScene.become(tablet: Boolean) {
        onUi { isTablet = tablet }
        settle()
    }

    private fun TestScene.fieldText(): String? {
        var text: String? = null
        fun matches(node: androidx.compose.ui.semantics.SemanticsNode): Boolean {
            if (node.config.getOrNull(SemanticsProperties.TestTag) != FieldTag) return false
            text = node.config.getOrNull(SemanticsProperties.EditableText)?.text
            return true
        }
        allBoundsOf(::matches)
        return text
    }

    @Test
    fun aPhonesWindowShowsOnePaneAndATabletsShowsBoth() {
        val scene = mount()
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))

        scene.become(tablet = true)
        assertEquals(setOf(FakeEditorTag, FakeNoteTag), composed.toSet())
        assertTrue(scene.isShown(TabletHandleTag))

        scene.become(tablet = false)
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))
    }

    @Test
    fun thePanesKeepWhatTheyRememberWhenTheWindowChangesClass() {
        val scene = mount()
        scene.become(tablet = true)
        val startsBefore = editorStarts
        onUi { hold!!(7) }
        scene.requestFocus(tagged(FieldTag))
        scene.settle()
        scene.typeText("kept")
        scene.settle()
        assertEquals("kept", scene.fieldText())

        scene.become(tablet = false)
        assertEquals(7, held!!())
        assertEquals("kept", scene.fieldText())

        scene.become(tablet = true)
        assertEquals(7, held!!())
        assertEquals("kept", scene.fieldText())
        assertEquals(startsBefore, editorStarts, "the editor was composed anew")
    }

    // A window made narrow shows the pane the user was in on the tablet
    @Test
    fun aNarrowedWindowShowsThePaneLastTouched() {
        val scene = mount()
        scene.become(tablet = true)
        scene.clickAt(1194 * 0.25f, 200f)
        scene.settle()
        scene.become(tablet = false)
        assertEquals(setOf(FakeNoteTag), composed.toSet())
    }

    @Test
    fun withNoTabletTheLayoutIsThePhones() {
        isTablet = true
        val scene = mount(hasTablet = false)
        assertEquals(setOf(FakeEditorTag), composed.toSet())
        assertFalse(scene.isShown(TabletHandleTag))

        onUi { paneIndex.value = 1 }
        scene.settle()
        assertEquals(setOf(FakeNoteTag), composed.toSet())
    }
}
