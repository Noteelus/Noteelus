package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonLook
import com.melanoxy.noteelus.core.designsystem.components.NoteeTooltip
import com.melanoxy.noteelus.core.designsystem.components.iconButtonBackground
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowLeft
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_back_to_previous_note
import org.jetbrains.compose.resources.stringResource

// The note a ::note chip was followed from, while the note it led to is the open one: its title as
// it is now, and the keys of Précédent where the device has a keyboard
class PaneLinkOrigin(val title: String, val keys: String? = null)

// Where the pane's way back to that note shows: a line of its own under the pane's band, with the
// note's title, or the arrow alone in the band of a desktop's pane. The owner chooses from the
// pictures of docs/design/history-and-insert; the other one then goes. A phone's pane has no band:
// it always has the line
enum class PaneBackPlace { UnderTheBand, InTheBand }

internal val LocalPaneBackPlace = staticCompositionLocalOf { PaneBackPlace.UnderTheBand }

// The way back the pane shows now at this place, null on a note no link led to. Each place reads
// it on its own, so that a key typed in the note, which draws the pane again, reads nothing again
@Composable
private fun linkOriginAt(state: CompositionUiState, place: PaneBackPlace): PaneLinkOrigin? {
    val origin by state.linkOriginStateFlow.collectAsStateWithLifecycle()
    val chosen = if (platformIsDesktop()) LocalPaneBackPlace.current else PaneBackPlace.UnderTheBand
    return origin?.takeIf { chosen == place }
}

// « ← Bienvenue » over the note, where its text starts: quiet, in the muted colour of a caption,
// lit as an icon button of the bars is under the pointer and while pressed. A finger gets 40 dp
@Composable
internal fun PaneBackLine(state: CompositionUiState, isTouch: Boolean) {
    val origin = linkOriginAt(state, PaneBackPlace.UnderTheBand) ?: return
    val onBack = state.onBackToLinkOrigin
    val back = stringResource(Res.string.composition_back_to_previous_note)
    val interactionSource = remember { MutableInteractionSource() }
    // The band's 6 dp inside the lit shape: the arrow starts where the note's text does
    Row(Modifier.fillMaxWidth().padding(start = BigPadding - 6.dp, end = BigPadding, top = if (isTouch) 4.dp else 6.dp)) {
        NoteeTooltip(labelResourceId = Res.string.composition_back_to_previous_note, shortcut = origin.keys) {
            val pillShape = RoundedCornerShape(if (isTouch) 50 else 6)
            Row(
                modifier = Modifier
                    .clip(pillShape)
                    .let {
                        if (isTouch) {
                            it.background(Notee.colors.insetBg)
                                .border(0.5.dp, Notee.colors.menuBorder, pillShape)
                        } else {
                            it.background(iconButtonBackground(interactionSource))
                        }
                    }
                    .hoverable(interactionSource)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .semantics { contentDescription = back }
                    .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onBack)
                    .heightIn(min = if (isTouch) 36.dp else 24.dp)
                    .padding(start = if (isTouch) 10.dp else 6.dp, end = if (isTouch) 12.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = ActionbarIconPack.ArrowLeft,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(if (isTouch) 18.dp else 14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = origin.title.ifBlank { back },
                    style = NoteeStyle().copy(
                        fontSize = if (isTouch) 14.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.textMuted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// The arrow alone, at the left of the pane's band, whose buttons stay at its right
@Composable
internal fun RowScope.PaneBackInTheBand(state: CompositionUiState) {
    val origin = linkOriginAt(state, PaneBackPlace.InTheBand) ?: return
    Spacer(Modifier.width(MediumPadding))
    NoteeIconButton(
        icon = ActionbarIconPack.ArrowLeft,
        onClick = state.onBackToLinkOrigin,
        tooltip = Res.string.composition_back_to_previous_note,
        shortcut = origin.keys,
        size = SmallIconSize,
        backgroundPadding = 2.dp,
        iconSize = 14.dp,
    )
}
