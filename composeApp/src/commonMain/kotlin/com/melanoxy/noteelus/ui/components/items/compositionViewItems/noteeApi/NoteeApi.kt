package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.RavenBlackColor
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.designsystem.theme.SteamyGrayColor
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_api_answered
import com.melanoxy.noteelus.core.resources.composition_api_refresh
import com.melanoxy.noteelus.core.resources.composition_keys_title
import org.jetbrains.compose.resources.stringResource

// An api of the note: its name, the host it asks and how its last answer went, in a thin frame,
// with ↻ to ask again. The values it gives show where the note reads them
@Composable
fun NoteeApi(
    modifier: Modifier = Modifier,
    uiState: NoteeApiUiState,
) {

    Row(
        modifier = modifier.fillMaxWidth()
            .border(1.dp, SteamyGrayColor, RoundedCornerShape(CornerShapeInSize))
            .padding(MediumPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column(modifier = Modifier.weight(1f)) {
            Text(text = uiState.name, style = NoteeStyle().copy(color = RavenBlackColor, fontWeight = FontWeight.Bold))
            Text(
                text = uiState.host,
                style = EditorStyle().copy(color = RavenBlackColor.copy(alpha = 0.6f), fontSize = SmallTextSize, fontWeight = FontWeight.Normal)
            )
            Text(
                text = when (val status = uiState.status) {
                    NoteeApiStatus.Waiting -> "…"
                    // When it arrived, quietly after it: « réponse reçue · il y a 3 min »
                    NoteeApiStatus.Answered -> uiState.receivedAt?.let { at ->
                        "${stringResource(Res.string.composition_api_answered)} · ${noteeAgoText(rememberNoteeAgo(at))}"
                    } ?: stringResource(Res.string.composition_api_answered)
                    is NoteeApiStatus.Failed -> stringResource(status.text, *status.args.toTypedArray())
                },
                style = NoteeStyle().copy(
                    color = RavenBlackColor.copy(alpha = 0.6f), fontSize = SmallTextSize, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal
                )
            )
        }

        uiState.onKeys?.let { onKeys ->
            val keys = stringResource(Res.string.composition_keys_title)
            TextButton(modifier = Modifier.semantics { contentDescription = keys }, onClick = onKeys) {
                Text(text = "🔑", style = NoteeStyle().copy(color = RavenBlackColor))
            }
        }

        val refresh = stringResource(Res.string.composition_api_refresh)
        TextButton(modifier = Modifier.semantics { contentDescription = refresh }, onClick = uiState.onRefresh) {
            Text(text = "↻", style = NoteeStyle().copy(color = RavenBlackColor))
        }

    }

}
