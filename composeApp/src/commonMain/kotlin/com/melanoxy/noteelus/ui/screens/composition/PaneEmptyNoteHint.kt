package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.pane_empty_hint
import org.jetbrains.compose.resources.stringResource

// Subtle blinking cursor shown inside an empty pane or an empty open :::details section so the user
// sees where typing will begin without displaying language-specific placeholder words.
@Composable
internal fun PaneEmptyNoteHint(onClick: () -> Unit) {
    val description = stringResource(Res.string.pane_empty_hint)
    val transition = rememberInfiniteTransition(label = "paneEmptyCursor")
    val cursorAlpha by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "paneEmptyCursorAlpha",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp)
            .pointerHoverIcon(PointerIcon.Text)
            .semantics {
                testTag = PANE_EMPTY_HINT_TAG
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .width(1.5.dp)
                .height(18.dp)
                .graphicsLayer { alpha = cursorAlpha }
                .background(Notee.colors.textHint, RoundedCornerShape(1.dp)),
        )
    }
}

internal const val PANE_EMPTY_HINT_TAG = "pane_empty_hint"
