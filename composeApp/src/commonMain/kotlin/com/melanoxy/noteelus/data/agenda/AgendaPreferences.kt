package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AgendaDesktopViewMode(val wire: String) {
    Columns("columns"),
    List("list");

    companion object {
        fun fromWire(value: String?): AgendaDesktopViewMode =
            when (value) {
                "list" -> List
                else -> Columns
            }
    }
}

enum class AgendaMobileMode {
    Day,
    Week,
}

private const val KEY_DESKTOP_VIEW_MODE = "agenda.desktop.view_mode"
private const val KEY_DESKTOP_STRIP_OPEN = "agenda.desktop.strip_open"
private const val KEY_SCOPE_ALL_SPACES = "agenda.scope_all_spaces"
private const val KEY_SELECTED_CALENDARS_PREFIX = "agenda.selected_calendars."
private const val KEY_CALENDAR_SYNC_TOKEN_PREFIX = "agenda.calendar_sync_token."

class AgendaPreferences(private val settings: DeviceSettings) {

    private val desktopViewModeState = MutableStateFlow(
        AgendaDesktopViewMode.fromWire(settings.string(KEY_DESKTOP_VIEW_MODE))
    )
    val desktopViewModeFlow: StateFlow<AgendaDesktopViewMode> = desktopViewModeState.asStateFlow()

    private val stripOpenState = MutableStateFlow(
        settings.boolean(KEY_DESKTOP_STRIP_OPEN) ?: true
    )
    val stripOpenFlow: StateFlow<Boolean> = stripOpenState.asStateFlow()

    private val scopeAllSpacesState = MutableStateFlow(
        settings.boolean(KEY_SCOPE_ALL_SPACES) ?: false
    )
    val scopeAllSpacesFlow: StateFlow<Boolean> = scopeAllSpacesState.asStateFlow()

    private val selectedCalendarsRevision = MutableStateFlow(0)
    val selectedCalendarsRevisionFlow: StateFlow<Int> = selectedCalendarsRevision.asStateFlow()

    fun setDesktopViewMode(mode: AgendaDesktopViewMode) {
        settings.setString(KEY_DESKTOP_VIEW_MODE, mode.wire)
        desktopViewModeState.value = mode
    }

    fun setStripOpen(open: Boolean) {
        settings.setBoolean(KEY_DESKTOP_STRIP_OPEN, open)
        stripOpenState.value = open
    }

    fun setScopeAllSpaces(all: Boolean) {
        settings.setBoolean(KEY_SCOPE_ALL_SPACES, all)
        scopeAllSpacesState.value = all
    }

    /** Null means all calendars of this account are enabled by default. */
    fun selectedCalendarIds(accountEmail: String): Set<String>? {
        val raw = settings.string(selectedKey(accountEmail)) ?: return null
        if (raw.isEmpty()) return emptySet()
        return raw.split('\u001F').filter { it.isNotEmpty() }.toSet()
    }

    fun setSelectedCalendarIds(accountEmail: String, calendarIds: Set<String>) {
        settings.setString(selectedKey(accountEmail), calendarIds.sorted().joinToString("\u001F"))
        selectedCalendarsRevision.value += 1
    }

    fun calendarSyncToken(accountEmail: String, calendarId: String): String? =
        settings.string(syncTokenKey(accountEmail, calendarId))?.takeIf { it.isNotEmpty() }

    fun setCalendarSyncToken(accountEmail: String, calendarId: String, token: String?) {
        settings.setString(syncTokenKey(accountEmail, calendarId), token.orEmpty())
    }

    private fun selectedKey(email: String) = "$KEY_SELECTED_CALENDARS_PREFIX${email.lowercase()}"
    private fun syncTokenKey(email: String, calendarId: String) =
        "$KEY_CALENDAR_SYNC_TOKEN_PREFIX${email.lowercase()}|$calendarId"
}
