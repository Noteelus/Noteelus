package com.melanoxy.noteelus.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.agenda.AgendaReminderBatch
import com.melanoxy.noteelus.data.agenda.AgendaReminderItem
import com.melanoxy.noteelus.data.agenda.AgendaReminderStage
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.NoteIcon
import com.melanoxy.noteelus.ui.capture.captureWindowShadow
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_reminder_batch_title
import noteelus.composeapp.generated.resources.agenda_reminder_dismiss_a11y
import noteelus.composeapp.generated.resources.agenda_reminder_more_count
import noteelus.composeapp.generated.resources.agenda_reminder_open_action
import noteelus.composeapp.generated.resources.agenda_reminder_stage_today
import noteelus.composeapp.generated.resources.agenda_reminder_stage_tomorrow
import noteelus.composeapp.generated.resources.agenda_reminder_title_today
import noteelus.composeapp.generated.resources.agenda_reminder_title_tomorrow
import org.jetbrains.compose.resources.stringResource
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo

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
                            text = item.timeLabel,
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
    val toastPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp)
    val visibleRows = batch.items.size.coerceAtMost(3)
    val hasExtra = batch.items.size > 3
    val toastW = 396.dp
    val toastH = (78 + visibleRows * 30 + if (hasExtra) 18 else 0).dp

    val pos = remember(batch.id, toastH) {
        val bounds = runCatching {
            val pointerLoc = MouseInfo.getPointerInfo()?.location
            val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
            val screen = env.screenDevices.firstOrNull { dev ->
                pointerLoc != null && dev.defaultConfiguration.bounds.contains(pointerLoc)
            } ?: env.defaultScreenDevice
            screen.defaultConfiguration.bounds
        }.getOrNull() ?: java.awt.Rectangle(0, 0, 1440, 900)
        WindowPosition(
            (bounds.x + bounds.width - toastW.value.toInt() - 4).dp,
            (bounds.y + bounds.height - toastH.value.toInt() - 12).dp,
        )
    }
    val state = rememberWindowState(position = pos, size = DpSize(toastW, toastH))
    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus Agenda Reminder",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = state,
    ) {
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(toastPadding),
            ) {
                AgendaReminderToastCard(
                    batch = batch,
                    onOpenItem = onOpenItem,
                    onOpenBatch = onOpenBatch,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(
                            cornerRadius = 13.dp,
                            isDark = Notee.colors.isDark,
                            ambientSigma = 7.dp,
                            ambientOffsetY = 4.dp,
                            contactSigma = 2.5.dp,
                            contactOffsetY = 1.5.dp,
                        ),
                )
            }
        }
    }
}

private fun parseReminderHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}
