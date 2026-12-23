package com.melanoxy.noteelus.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.agenda.AgendaReminderBatch
import com.melanoxy.noteelus.data.agenda.AgendaReminderStage
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_reminder_batch_title
import com.melanoxy.noteelus.core.resources.agenda_reminder_dismiss_a11y
import com.melanoxy.noteelus.core.resources.agenda_reminder_open_action
import com.melanoxy.noteelus.core.resources.agenda_reminder_title_today
import com.melanoxy.noteelus.core.resources.agenda_reminder_title_tomorrow
import org.jetbrains.compose.resources.stringResource

/** Compact floating reminder banner shown inside the app on mobile platforms when an Agenda reminder triggers. */
@Composable
fun AgendaReminderInAppBanner(
    batch: AgendaReminderBatch,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = batch.items.firstOrNull() ?: return
    val header = if (batch.items.size == 1) {
        when (first.stage) {
            AgendaReminderStage.DAY_BEFORE -> stringResource(Res.string.agenda_reminder_title_tomorrow)
            AgendaReminderStage.SAME_DAY -> stringResource(Res.string.agenda_reminder_title_today)
        }
    } else {
        stringResource(Res.string.agenda_reminder_batch_title, batch.items.size)
    }
    val summary = buildString {
        if (!first.timeLabel.isNullOrBlank()) {
            append(first.timeLabel)
            append(" · ")
        }
        append(first.title)
        if (batch.items.size > 1) {
            append(" (+${batch.items.size - 1})")
        }
    }
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .shadow(6.dp, shape)
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.75.dp, Notee.colors.menuBorder, shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                imageVector = noteIconVector(NoteIcon.Bell),
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = header,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.accent,
                    ),
                )
                Text(
                    text = summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                )
            }
            Text(
                text = stringResource(Res.string.agenda_reminder_open_action),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Notee.colors.accent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Notee.colors.accent.copy(alpha = 0.12f))
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NoteeIconPack.X,
                    contentDescription = stringResource(Res.string.agenda_reminder_dismiss_a11y),
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
