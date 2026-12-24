package com.melanoxy.noteelus.feature.editor.composition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SimilarNoteItem
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import com.melanoxy.noteelus.feature.pane.tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_similar_notes_toggle
import com.melanoxy.noteelus.core.resources.similar_notes_title
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Collapsible strip shown below the open note with semantically related notes.
 * Renders identically on Desktop (local EmbeddingGemma 2) and Android (synced quantized vectors).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimilarNotesStrip(
    openNoteUuid: String?,
    onOpenNote: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by SemanticSearchBridge.settingsFlow.collectAsState()
    var items by remember { mutableStateOf<List<SimilarNoteItem>>(emptyList()) }
    var expanded by remember { mutableStateOf(true) }

    LaunchedEffect(
        openNoteUuid,
        settings.showSimilarNotes,
        settings.totalVectors,
    ) {
        val uuid = openNoteUuid?.takeIf { it.isNotBlank() }
        if (uuid == null || !settings.showSimilarNotes || settings.totalVectors == 0) {
            items = emptyList()
        } else {
            items = withContext(Dispatchers.Default) {
                runCatching { SemanticSearchBridge.findSimilarNotes(uuid, limit = 5) }.getOrDefault(emptyList())
            }
        }
    }

    if (items.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.borderSoft)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = NoteeIconPack.CaretRight,
                contentDescription = stringResource(Res.string.a11y_similar_notes_toggle),
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp).rotate(if (expanded) 90f else 0f),
            )
            Text(
                text = stringResource(Res.string.similar_notes_title, items.size),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.textMuted,
                ),
            )
        }

        AnimatedVisibility(visible = expanded) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (item in items) {
                    SimilarNoteCard(
                        item = item,
                        onClick = { onOpenNote(item.noteId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SimilarNoteCard(
    item: SimilarNoteItem,
    onClick: () -> Unit,
) {
    val dotColor = accentColorOf(item.spaceAccentColor ?: com.melanoxy.noteelus.core.database.model.AccentColor.Blue)
    val pct = (item.similarity * 100f).roundToInt().coerceIn(1, 99)
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = Modifier
            .widthIn(min = 160.dp, max = 240.dp)
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(1.dp, Notee.colors.borderSoft, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = noteIconVector(item.icon),
                contentDescription = null,
                tint = Notee.colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = item.title,
                style = NoteeStyle().copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.text,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$pct%",
                style = EditorStyle().copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.accent,
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            val subtitle = if (item.pathLabel.isNotBlank()) "${item.spaceName} · ${item.pathLabel}" else item.spaceName
            Text(
                text = subtitle,
                style = EditorStyle().copy(
                    fontSize = 11.sp,
                    color = Notee.colors.textMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
