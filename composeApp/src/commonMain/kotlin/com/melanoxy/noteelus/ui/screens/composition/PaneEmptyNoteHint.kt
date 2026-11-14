package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.pane_empty_hint
import org.jetbrains.compose.resources.stringResource

// What a note with no block shows, in the rendered pane that is alone on the screen: a faint line where
// its first block will be, in that block's own type, that a tap turns into its first paragraph to type
// in (the same one a tap below the last block opens). It is no text of the note: nothing is written
// until a key is typed, and it is gone as soon as the note has a block
@Composable
internal fun PaneEmptyNoteHint(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Text(
            text = stringResource(Res.string.pane_empty_hint),
            style = NoteeStyle().copy(fontWeight = FontWeight.Normal, color = Notee.colors.textHint),
        )
    }
}
