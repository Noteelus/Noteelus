package com.melanoxy.noteelus.ui.screens.settings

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncService
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.CalendarAccountState
import com.melanoxy.noteelus.data.agenda.CalendarAuth
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.local.domain.entities.space.SpaceEntity
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.agenda_settings_add_calendar_account
import noteelus.composeapp.generated.resources.agenda_settings_calendars_header
import noteelus.composeapp.generated.resources.agenda_settings_connect
import noteelus.composeapp.generated.resources.agenda_settings_connected_badge
import noteelus.composeapp.generated.resources.agenda_settings_disconnect
import noteelus.composeapp.generated.resources.agenda_settings_disconnected_badge
import noteelus.composeapp.generated.resources.agenda_settings_no_calendars
import noteelus.composeapp.generated.resources.agenda_settings_reconnect
import noteelus.composeapp.generated.resources.agenda_settings_scope_note
import noteelus.composeapp.generated.resources.agenda_settings_sync_now
import noteelus.composeapp.generated.resources.drive_not_set_up
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

@Composable
fun AgendaSettingsSection(
    spaces: List<SpaceEntity>,
    driveAuth: DriveAuth?,
    calendarAuth: CalendarAuth? = currentKoinScope().getOrNull(),
    calendarSync: AgendaCalendarSyncService? = currentKoinScope().getOrNull(),
    preferences: AgendaPreferences? = currentKoinScope().getOrNull(),
) {
    val scope = rememberCoroutineScope()
    val primaryDrive by remember(driveAuth) {
        driveAuth?.account ?: MutableStateFlow<DriveAccount>(DriveAccount.NotSetUp)
    }.collectAsState()
    val secondaryDrive by remember(driveAuth) {
        driveAuth?.secondaryAccounts ?: MutableStateFlow(emptyList())
    }.collectAsState()
    val calStates by remember(calendarAuth) {
        calendarAuth?.accounts ?: MutableStateFlow(emptyMap())
    }.collectAsState()
    val calendarsByAccount by remember(calendarSync) {
        calendarSync?.calendarsByAccount ?: MutableStateFlow(emptyMap())
    }.collectAsState()
    val selectionRevision by remember(preferences) {
        preferences?.selectedCalendarsRevisionFlow ?: MutableStateFlow(0)
    }.collectAsState()

    val connectedDriveEmails = remember(primaryDrive, secondaryDrive) {
        buildList {
            when (val p = primaryDrive) {
                is DriveAccount.SignedIn -> add(p.email)
                is DriveAccount.MustReconnect -> add(p.email)
                else -> Unit
            }
            secondaryDrive.forEach { sec ->
                val e = when (val acc = sec.account) {
                    is DriveAccount.SignedIn -> acc.email
                    is DriveAccount.MustReconnect -> acc.email
                    else -> null
                }
                if (e != null && none { it.equals(e, ignoreCase = true) }) add(e)
            }
        }
    }

    val calendarAccountEmails = remember(connectedDriveEmails, calStates) {
        buildList<String> {
            fun addUnique(email: String) {
                if (email.isNotBlank() && none { it.equals(email, ignoreCase = true) }) {
                    add(email)
                }
            }
            connectedDriveEmails.forEach(::addUnique)
            calStates.values.forEach { state ->
                when (state) {
                    is CalendarAccountState.Connected -> addUnique(state.email)
                    is CalendarAccountState.MustReconnect -> addUnique(state.email)
                    else -> Unit
                }
            }
        }
    }

    LaunchedEffect(calendarAccountEmails, calStates) {
        val sync = calendarSync ?: return@LaunchedEffect
        calendarAccountEmails.forEach { email ->
            if (calStates[email.lowercase()] is CalendarAccountState.Connected) {
                if (calendarsByAccount[email.lowercase()].isNullOrEmpty()) {
                    sync.refreshCalendarsForAccount(email)
                }
            }
        }
    }

    if (calendarAuth == null || !calendarAuth.isAvailable) {
        SettingsCard(
            {
                SettingsRow(
                    label = stringResource(Res.string.drive_not_set_up),
                    description = stringResource(Res.string.agenda_settings_scope_note),
                    labelColor = Notee.colors.textMuted,
                )
            },
        )
        return
    }

    SettingsCard(
        *calendarAccountEmails.map { email ->
            @Composable {
                val calState = calStates[email.lowercase()] ?: calendarAuth.stateFor(email)
                val isConnected = calState is CalendarAccountState.Connected
                val needsReconnect = calState is CalendarAccountState.MustReconnect

                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        label = email,
                        description = when {
                            isConnected -> stringResource(Res.string.agenda_settings_connected_badge)
                            else -> stringResource(Res.string.agenda_settings_disconnected_badge)
                        },
                        trailingGoesUnderWhenNarrow = true,
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                when {
                                    isConnected -> {
                                        SettingsAction(stringResource(Res.string.agenda_settings_sync_now)) {
                                            scope.launch { calendarSync?.syncForSpaces(spaces) }
                                        }
                                        SettingsAction(
                                            text = stringResource(Res.string.agenda_settings_disconnect),
                                            color = MaterialTheme.colorScheme.error,
                                        ) {
                                            scope.launch { calendarSync?.disconnectAndClearAccount(email) }
                                        }
                                    }
                                    needsReconnect -> {
                                        SettingsAction(stringResource(Res.string.agenda_settings_reconnect)) {
                                            scope.launch {
                                                if (calendarAuth.connect(email)) {
                                                    calendarSync?.syncForSpaces(spaces)
                                                }
                                            }
                                        }
                                    }
                                    else -> {
                                        SettingsAction(stringResource(Res.string.agenda_settings_connect)) {
                                            scope.launch {
                                                if (calendarAuth.connect(email)) {
                                                    calendarSync?.syncForSpaces(spaces)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )

                    if (isConnected && preferences != null) {
                        val accountCalendars = calendarsByAccount[email.lowercase()].orEmpty()
                        val selectedIds = remember(selectionRevision, email, accountCalendars) {
                            preferences.selectedCalendarIds(email) ?: accountCalendars.map { it.id }.toSet()
                        }
                        var calendarsExpanded by remember(email) { mutableStateOf(false) }
                        val selectedCount = accountCalendars.count { it.id in selectedIds }

                        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.divider)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { calendarsExpanded = !calendarsExpanded }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (calendarsExpanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = Notee.colors.textMuted,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.agenda_settings_calendars_header),
                                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                                    )
                                }
                                if (accountCalendars.isNotEmpty()) {
                                    Text(
                                        text = "$selectedCount/${accountCalendars.size}",
                                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textHint),
                                    )
                                }
                            }
                            if (calendarsExpanded) {
                                if (accountCalendars.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.agenda_settings_no_calendars),
                                        modifier = Modifier.padding(start = 24.dp, top = 2.dp, bottom = 4.dp),
                                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textHint),
                                    )
                                } else {
                                    accountCalendars.forEach { cal ->
                                        val checked = cal.id in selectedIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .clickable {
                                                    val next = if (checked) selectedIds - cal.id else selectedIds + cal.id
                                                    preferences.setSelectedCalendarIds(email, next)
                                                    scope.launch { calendarSync?.syncForSpaces(spaces) }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(15.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (checked) Notee.colors.accent else Color.Transparent)
                                                    .border(
                                                        1.5.dp,
                                                        if (checked) Notee.colors.accent else Notee.colors.textHint,
                                                        RoundedCornerShape(4.dp),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (checked) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                }
                                            }
                                            val dotColor = parseCalendarHex(cal.colorHex) ?: Notee.colors.accent
                                            Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                                            Text(
                                                text = cal.summary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = NoteeStyle().copy(fontSize = 12.5.sp, color = Notee.colors.text),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.toTypedArray(),
        {
            SettingsRow(
                label = stringResource(Res.string.agenda_settings_add_calendar_account),
                trailing = {
                    SettingsAction(stringResource(Res.string.agenda_settings_connect)) {
                        scope.launch {
                            val added = calendarAuth.connectNewAccount()
                            if (added != null) {
                                calendarSync?.refreshCalendarsForAccount(added)
                                calendarSync?.syncForSpaces(spaces)
                            }
                        }
                    }
                },
            )
        },
        {
            SettingsRow(
                label = stringResource(Res.string.agenda_settings_scope_note),
                labelColor = Notee.colors.textMuted,
            )
        },
    )
}

private fun parseCalendarHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}
