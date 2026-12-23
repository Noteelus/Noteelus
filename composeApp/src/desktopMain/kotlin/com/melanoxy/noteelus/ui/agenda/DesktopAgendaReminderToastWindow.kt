package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaReminderBatch
import com.melanoxy.noteelus.data.agenda.AgendaReminderItem
import com.melanoxy.noteelus.data.agenda.AgendaReminderStage
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.designsystem.window.DesktopCornerToastWindow
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_reminder_batch_title
import com.melanoxy.noteelus.core.resources.agenda_reminder_dismiss_a11y
import com.melanoxy.noteelus.core.resources.agenda_reminder_more_count
import com.melanoxy.noteelus.core.resources.agenda_reminder_open_action
import com.melanoxy.noteelus.core.resources.agenda_reminder_stage_today
import com.melanoxy.noteelus.core.resources.agenda_reminder_stage_tomorrow
import com.melanoxy.noteelus.core.resources.agenda_reminder_title_today
import com.melanoxy.noteelus.core.resources.agenda_reminder_title_tomorrow
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AgendaReminderToastCard(
    batch: AgendaReminderBatch,
    onOpenItem: (AgendaReminderItem) -> Unit,
    onOpenBatch: (AgendaReminderBatch) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    val items = batch.items
    val headerTitle = if (items.size == 1) {
        when (items.first().stage) {
            AgendaReminderStage.DAY_BEFORE -> stringResource(Res.string.agenda_reminder_title_tomorrow)
            AgendaReminderStage.SAME_DAY -> stringResource(Res.string.agenda_reminder_title_today)
        }
    } else {
        stringResource(Res.string.agenda_reminder_batch_title, items.size)
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = noteIconVector(NoteIcon.Bell),
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = headerTitle,
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.accent,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(Res.string.agenda_reminder_open_action),
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.accent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.12f))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onOpenBatch(batch) }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.agenda_reminder_dismiss_a11y),
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val preview = items.take(3)
            preview.forEach { item ->
                val dotColor = parseReminderHex(item.accentHex) ?: Notee.colors.accent
                val stageText = when (item.stage) {
                    AgendaReminderStage.DAY_BEFORE -> stringResource(Res.string.agenda_reminder_stage_tomorrow)
                    AgendaReminderStage.SAME_DAY -> stringResource(Res.string.agenda_reminder_stage_today)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(Notee.colors.insetBg)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onOpenItem(item) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                    if (items.size > 1) {
                        Text(
                            text = stageText,
                            maxLines = 1,
                            style = NoteeStyle().copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (item.stage == AgendaReminderStage.SAME_DAY) Notee.colors.accent else Notee.colors.textMuted,
                            ),
                        )
                    }
                    if (!item.timeLabel.isNullOrBlank()) {
                        Text(
                            text = item.timeLabel!!,
                            maxLines = 1,
                            style = NoteeStyle().copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Notee.colors.textMuted,
                            ),
                        )
                    }
                    Text(
                        text = buildString {
                            append(item.title)
                            item.subtitle?.takeIf { it.isNotBlank() }?.let {
                                append(" — ")
                                append(it)
                            }
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = NoteeStyle().copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.text,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val extra = items.size - preview.size
            if (extra > 0) {
                Text(
                    text = stringResource(Res.string.agenda_reminder_more_count, extra),
                    style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun DesktopAgendaReminderToastWindow(
    batch: AgendaReminderBatch?,
    appearance: UserPreferencesEntity,
    onOpenItem: (AgendaReminderItem) -> Unit,
    onOpenBatch: (AgendaReminderBatch) -> Unit,
    onDismiss: () -> Unit,
) {
    if (batch == null || batch.items.isEmpty()) return
    val visibleRows = batch.items.size.coerceAtMost(3)
    val hasExtra = batch.items.size > 3
    val toastW = 396.dp
    val toastH = (78 + visibleRows * 30 + if (hasExtra) 18 else 0).dp

    DesktopCornerToastWindow(
        title = "Noteelus Agenda Reminder",
        width = toastW,
        height = toastH,
        cornerRadius = 13.dp,
        positionKey = batch.id to toastH,
        appearance = appearance,
        onDismiss = onDismiss,
    ) { cardModifier ->
        AgendaReminderToastCard(
            batch = batch,
            onOpenItem = onOpenItem,
            onOpenBatch = onOpenBatch,
            onDismiss = onDismiss,
            modifier = cardModifier,
        )
    }
}

private fun parseReminderHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}
