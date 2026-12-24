package com.melanoxy.noteelus.feature.editor.twoPaneLayout

import com.melanoxy.noteelus.feature.pane.LocalPaneTouchBand
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.swing.SwingUtilities

internal const val FakeEditorTag = "fake_editor"
internal const val FakeNoteTag = "fake_note"
internal const val FakeActionBarTag = "fake_action_bar"

internal fun emptyActionBarUiState() = ActionBarUiState(
    actionStateItems = emptyList(),
    explorerToolItem = emptyList(),
    onActionClick = {},
    explorerEventSharedFlow = MutableSharedFlow(),
)

// A stand-in for a pane: it says while it is composed, in [composed]
@Composable
internal fun FakePane(tag: String, composed: MutableSet<String>, content: @Composable () -> Unit = {}) {
    DisposableEffect(tag) {
        composed += tag
        onDispose { composed -= tag }
    }
    Box(Modifier.fillMaxSize().semantics { testTag = tag }) { content() }
}

// Stands for the note's band: it hosts what the tablet's layout puts at its end, its three dots
@Composable
internal fun FakeBand() {
    val band = LocalPaneTouchBand.current ?: return
    Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.End) { band.trailing(this) }
}

internal fun tagged(tag: String): (SemanticsNode) -> Boolean =
    { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

internal fun TestScene.isShown(tag: String) = allBoundsOf(tagged(tag)).isNotEmpty()

// Moves the clock on until the effects have run and the handle stands still
internal fun TestScene.settle() {
    repeat(60) {
        clockMillis += 50
        renderFrame()
        Thread.sleep(5)
    }
}

internal fun TestScene.clickTag(tag: String) {
    clickOn(tagged(tag))
    settle()
}

internal fun onUi(block: () -> Unit) = SwingUtilities.invokeAndWait(block)
