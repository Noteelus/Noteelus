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
import com.melanoxy.noteelus.core.designsystem.settings.SettingsAction
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitchRow
import com.melanoxy.noteelus.data.agenda.AgendaCalendarSyncService
import com.melanoxy.noteelus.data.agenda.AgendaGoogleTasksSyncService
import com.melanoxy.noteelus.data.agenda.AgendaGoogleTasksSyncStatus
import com.melanoxy.noteelus.data.agenda.AgendaSyncCoordinator
import com.melanoxy.noteelus.data.agenda.AgendaPreferences
import com.melanoxy.noteelus.data.agenda.CalendarAccountState
import com.melanoxy.noteelus.data.agenda.CalendarAuth
import com.melanoxy.noteelus.data.agenda.GoogleCalendarInfo
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.agenda_google_calendar_title
import com.melanoxy.noteelus.core.resources.agenda_settings_app_reminders_desc
import com.melanoxy.noteelus.core.resources.agenda_settings_app_reminders_title
import com.melanoxy.noteelus.core.resources.agenda_settings_calendars_header
import com.melanoxy.noteelus.core.resources.agenda_settings_connect
import com.melanoxy.noteelus.core.resources.agenda_settings_connected_badge
import com.melanoxy.noteelus.core.resources.agenda_settings_disconnect_calendar
import com.melanoxy.noteelus.core.resources.agenda_settings_disconnected_badge
import com.melanoxy.noteelus.core.resources.agenda_settings_google_reminders_desc
import com.melanoxy.noteelus.core.resources.agenda_settings_google_reminders_title
import com.melanoxy.noteelus.core.resources.agenda_settings_no_calendars
import com.melanoxy.noteelus.core.resources.agenda_settings_reconnect
import com.melanoxy.noteelus.core.resources.agenda_settings_sync_now
import com.melanoxy.noteelus.core.resources.agenda_settings_tasks_reconnect_hint
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.currentKoinScope

private suspend fun triggerAgendaSync(
    syncCoordinator: AgendaSyncCoordinator?,
    calendarSync: AgendaCalendarSyncService?,
    tasksSync: AgendaGoogleTasksSyncService?,
    spaces: List<SpaceEntity>,
    forceFullRefresh: Boolean = false,
    includeTasks: Boolean = true,
) {
    if (syncCoordinator != null) {
        syncCoordinator.syncNow(spaces, forceFullRefresh = forceFullRefresh, includeTasks = includeTasks)
    } else {
        calendarSync?.syncForSpaces(spaces, forceFullRefresh = forceFullRefresh)
        if (includeTasks) tasksSync?.syncForSpaces(spaces)
    }
}

class AgendaCalendarSettingsState(
    private val spaces: List<SpaceEntity>,
    private val scope: CoroutineScope,
    private val calendarAuth: CalendarAuth,
    private val calendarSync: AgendaCalendarSyncService?,
    private val tasksSync: AgendaGoogleTasksSyncService?,
    private val syncCoordinator: AgendaSyncCoordinator?,
    private val preferences: AgendaPreferences?,
    private val calStates: Map<String, CalendarAccountState>,
    private val calendarsByAccount: Map<String, List<GoogleCalendarInfo>>,
    val tasksNeedsReconnectEmails: Set<String> = emptySet(),
    val tasksErrorMessage: String? = null,
    @Suppress("unused") private val selectionRevision: Int,
) {
    fun stateFor(email: String): CalendarAccountState =
        calStates[email.lowercase()] ?: calendarAuth.stateFor(email)

    fun calendarsFor(email: String): List<GoogleCalendarInfo> =
        calendarsByAccount[email.lowercase()].orEmpty()

    fun selectedIdsFor(email: String): Set<String> {
        val cals = calendarsFor(email)
        return preferences?.selectedCalendarIds(email) ?: cals.map { it.id }.toSet()
    }

    fun standaloneCalendarEmails(driveEmailsLower: Set<String>): List<String> = buildList<String> {
        calStates.values.forEach { state ->
            val email = when (state) {
                is CalendarAccountState.Connected -> state.email
                is CalendarAccountState.MustReconnect -> state.email
                else -> null
            } ?: return@forEach
            val lower = email.lowercase()
            if (lower !in driveEmailsLower && none { it.equals(email, ignoreCase = true) }) {
                add(email)
            }
        }
    }

    private suspend fun performSync(forceFullRefresh: Boolean = false, includeTasks: Boolean = true) =
        triggerAgendaSync(syncCoordinator, calendarSync, tasksSync, spaces, forceFullRefresh, includeTasks)

    fun connect(email: String) {
        scope.launch {
            if (calendarAuth.connect(email)) {
                tasksSync?.clearNeedsReconnect(email)
                performSync(forceFullRefresh = true)
            }
        }
    }

    fun connectNewAccount() {
        scope.launch {
            val added = calendarAuth.connectNewAccount()
            if (added != null) {
                tasksSync?.clearNeedsReconnect(added)
                calendarSync?.refreshCalendarsForAccount(added)
                performSync(forceFullRefresh = true)
            }
        }
    }

    fun syncNow() {
        scope.launch { performSync(forceFullRefresh = true) }
    }

    fun disconnect(email: String) {
        scope.launch {
            calendarSync?.disconnectAndClearAccount(email)
            tasksSync?.clearAccount(email)
        }
    }

    fun toggleCalendar(email: String, calendarId: String, checked: Boolean) {
        val prefs = preferences ?: return
        val current = selectedIdsFor(email)
        val next = if (checked) current + calendarId else current - calendarId
        prefs.setSelectedCalendarIds(email, next)
        scope.launch { performSync(includeTasks = false) }
    }
}

@Composable
fun rememberAgendaCalendarSettingsState(
    spaces: List<SpaceEntity>,
    calendarAuth: CalendarAuth? = currentKoinScope().getOrNull(),
    calendarSync: AgendaCalendarSyncService? = currentKoinScope().getOrNull(),
    tasksSync: AgendaGoogleTasksSyncService? = currentKoinScope().getOrNull(),
    syncCoordinator: AgendaSyncCoordinator? = currentKoinScope().getOrNull(),
    preferences: AgendaPreferences? = currentKoinScope().getOrNull(),
): AgendaCalendarSettingsState? {
    if (calendarAuth == null || !calendarAuth.isAvailable) return null
    val scope = rememberCoroutineScope()
    val calStates by remember(calendarAuth) { calendarAuth.accounts }.collectAsState()
    val calendarsByAccount by remember(calendarSync) {
        calendarSync?.calendarsByAccount ?: MutableStateFlow(emptyMap())
    }.collectAsState()
    val tasksNeedsReconnectEmails by remember(tasksSync) {
        tasksSync?.needsReconnectEmails ?: MutableStateFlow(emptySet())
    }.collectAsState()
    val tasksSyncState by remember(tasksSync) {
        tasksSync?.syncState ?: MutableStateFlow(AgendaGoogleTasksSyncStatus.Idle)
    }.collectAsState()
    val tasksErrorMessage = (tasksSyncState as? AgendaGoogleTasksSyncStatus.Error)?.message
    val selectionRevision by remember(preferences) {
        preferences?.selectedCalendarsRevisionFlow ?: MutableStateFlow(0)
    }.collectAsState()

    LaunchedEffect(calStates) {
        val sync = calendarSync ?: return@LaunchedEffect
        var refreshedAny = false
        calStates.values.filterIsInstance<CalendarAccountState.Connected>().forEach { acc ->
            if (calendarsByAccount[acc.email.lowercase()].isNullOrEmpty()) {
                sync.refreshCalendarsForAccount(acc.email)
                refreshedAny = true
            }
        }
        if (refreshedAny) {
            triggerAgendaSync(syncCoordinator, sync, null, spaces)
        }
    }

    return remember(spaces, calendarAuth, calendarSync, tasksSync, syncCoordinator, preferences, calStates, calendarsByAccount, tasksNeedsReconnectEmails, tasksSyncState, selectionRevision) {
        AgendaCalendarSettingsState(
            spaces = spaces,
            scope = scope,
            calendarAuth = calendarAuth,
            calendarSync = calendarSync,
            tasksSync = tasksSync,
            syncCoordinator = syncCoordinator,
            preferences = preferences,
            calStates = calStates,
            calendarsByAccount = calendarsByAccount,
            tasksNeedsReconnectEmails = tasksNeedsReconnectEmails,
            tasksErrorMessage = tasksErrorMessage,
            selectionRevision = selectionRevision,
        )
    }
}

/** Embedded Google Calendar control/list rendered directly inside an account block. */
@Composable
fun AccountCalendarSubSection(
    email: String,
    state: AgendaCalendarSettingsState,
) {
    val calState = state.stateFor(email)
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = Notee.colors.divider,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        when (calState) {
            is CalendarAccountState.Connected -> {
                val accountCalendars = state.calendarsFor(email)
                val selectedIds = remember(calState, accountCalendars, state) {
                    state.selectedIdsFor(email)
                }
                var expanded by remember(email) { mutableStateOf(false) }
                val selectedCount = accountCalendars.count { it.id in selectedIds }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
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
                    if (email.lowercase() in state.tasksNeedsReconnectEmails) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(Res.string.agenda_settings_tasks_reconnect_hint),
                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.accent),
                                modifier = Modifier.weight(1f),
                            )
                            SettingsAction(stringResource(Res.string.agenda_settings_reconnect)) {
                                state.connect(email)
                            }
                        }
                    } else if (!state.tasksErrorMessage.isNullOrBlank()) {
                        Text(
                            text = state.tasksErrorMessage,
                            style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.error),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                    if (expanded) {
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
                                        .clickable { state.toggleCalendar(email, cal.id, !checked) }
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
            else -> {
                val actionRes = if (calState is CalendarAccountState.MustReconnect) {
                    Res.string.agenda_settings_reconnect
                } else {
                    Res.string.agenda_settings_connect
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.agenda_google_calendar_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                    )
                    SettingsAction(stringResource(actionRes)) {
                        state.connect(email)
                    }
                }
            }
        }
    }
}

/** Standalone Google Calendar account card matching `DriveAccountBlock` styling. */
@Composable
fun StandaloneCalendarAccountBlock(
    email: String,
    state: AgendaCalendarSettingsState,
) {
    val calState = state.stateFor(email)
    val isConnected = calState is CalendarAccountState.Connected
    val mustReconnect = calState is CalendarAccountState.MustReconnect
    DriveAccountBlock(
        email = email,
        statusText = stringResource(
            if (isConnected) Res.string.agenda_settings_connected_badge
            else Res.string.agenda_settings_disconnected_badge
        ),
        mustReconnect = mustReconnect,
        isErrorState = mustReconnect,
        reconnectLabel = stringResource(Res.string.agenda_settings_reconnect),
        onReconnect = { state.connect(email) },
        syncLabel = stringResource(Res.string.agenda_settings_sync_now),
        onSyncNow = if (isConnected) state::syncNow else null,
        disconnectLabel = stringResource(Res.string.agenda_settings_disconnect_calendar),
        onDisconnect = { state.disconnect(email) },
        belowContent = { AccountCalendarSubSection(email = email, state = state) },
    )
}

@Composable
fun agendaReminderSettingsRows(
    showGoogleRemindersToggle: Boolean,
    preferences: AgendaPreferences? = currentKoinScope().getOrNull(),
    syncCoordinator: AgendaSyncCoordinator? = currentKoinScope().getOrNull(),
): Array<@Composable () -> Unit> {
    val prefs = preferences ?: return emptyArray()
    val appRemindersEnabled by prefs.appRemindersEnabledFlow.collectAsState()
    val googleRemindersEnabled by prefs.googleRemindersEnabledFlow.collectAsState()
    val rows = mutableListOf<@Composable () -> Unit>()
    rows.add {
        SettingsSwitchRow(
            label = stringResource(Res.string.agenda_settings_app_reminders_title),
            description = stringResource(Res.string.agenda_settings_app_reminders_desc),
            checked = appRemindersEnabled,
            onCheckedChange = { prefs.setAppRemindersEnabled(it) },
        )
    }
    if (showGoogleRemindersToggle) {
        rows.add {
            SettingsSwitchRow(
                label = stringResource(Res.string.agenda_settings_google_reminders_title),
                description = stringResource(Res.string.agenda_settings_google_reminders_desc),
                checked = googleRemindersEnabled,
                onCheckedChange = { enabled ->
                    prefs.setGoogleRemindersEnabled(enabled)
                    syncCoordinator?.scheduleSync()
                },
            )
        }
    }
    return rows.toTypedArray()
}

private fun parseCalendarHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}
