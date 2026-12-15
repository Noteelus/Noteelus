package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.containerId
import com.melanoxy.noteelus.data.local.domain.model.folderId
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
private const val KEY_DESKTOP_BOARD_HEIGHT_DP = "agenda.desktop.board_height_dp"
internal const val DEFAULT_AGENDA_BOARD_HEIGHT_DP = 148f
internal const val MIN_AGENDA_BOARD_HEIGHT_DP = 96f
internal const val MAX_AGENDA_BOARD_HEIGHT_DP = 360f
private const val KEY_DESKTOP_SIDE_NOTE_OPEN = "agenda.desktop.side_note_open"
private const val KEY_DESKTOP_SIDE_NOTE_PREVIEW = "agenda.desktop.side_note_preview"
private const val KEY_DESKTOP_SIDE_NOTE_SPLIT_RATIO = "agenda.desktop.side_note_split_ratio"
private const val DEFAULT_SIDE_NOTE_SPLIT_RATIO = 0.58f
internal const val MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO = 0.35f
internal const val MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO = 0.75f
private const val KEY_SELECTED_CALENDARS_PREFIX = "agenda.selected_calendars."
private const val KEY_CALENDAR_SYNC_TOKEN_PREFIX = "agenda.calendar_sync_token."
private const val KEY_CALENDAR_SYNCED_WINDOW_PREFIX = "agenda.calendar_synced_window."
private const val KEY_LAST_NOTE_SPACE_ID = "agenda.note.last_space_id"
private const val KEY_LAST_NOTE_PLACE_KIND = "agenda.note.last_place_kind"
private const val KEY_LAST_NOTE_PLACE_ID = "agenda.note.last_place_id"
private const val KEY_GOOGLE_REMINDERS_DEFAULT = "agenda.reminders.google_default"
private const val KEY_APP_REMINDERS_ENABLED = "agenda.reminders.app_enabled"
private const val KEY_FIRED_REMINDER_KEYS = "agenda.reminders.fired_keys"
private const val KEY_ANDROID_NOTIF_PERMISSION_ASKED = "agenda.reminders.android_perm_asked"
private const val FIRED_REMINDER_RETENTION_DAYS = 3L

class AgendaPreferences(private val settings: DeviceSettings) {

    private val desktopViewModeState = MutableStateFlow(
        AgendaDesktopViewMode.fromWire(settings.string(KEY_DESKTOP_VIEW_MODE))
    )
    val desktopViewModeFlow: StateFlow<AgendaDesktopViewMode> = desktopViewModeState.asStateFlow()

    private val stripOpenState = MutableStateFlow(
        settings.boolean(KEY_DESKTOP_STRIP_OPEN) ?: true
    )
    val stripOpenFlow: StateFlow<Boolean> = stripOpenState.asStateFlow()

    private val boardHeightDpState = MutableStateFlow(
        (settings.float(KEY_DESKTOP_BOARD_HEIGHT_DP) ?: DEFAULT_AGENDA_BOARD_HEIGHT_DP)
            .coerceIn(MIN_AGENDA_BOARD_HEIGHT_DP, MAX_AGENDA_BOARD_HEIGHT_DP)
    )
    val boardHeightDpFlow: StateFlow<Float> = boardHeightDpState.asStateFlow()

    private val sideNoteOpenState = MutableStateFlow(
        settings.boolean(KEY_DESKTOP_SIDE_NOTE_OPEN) ?: false
    )
    val sideNoteOpenFlow: StateFlow<Boolean> = sideNoteOpenState.asStateFlow()

    private val sideNoteShowPreviewState = MutableStateFlow(
        settings.boolean(KEY_DESKTOP_SIDE_NOTE_PREVIEW) ?: false
    )
    val sideNoteShowPreviewFlow: StateFlow<Boolean> = sideNoteShowPreviewState.asStateFlow()

    private val sideNoteSplitRatioState = MutableStateFlow(
        (settings.float(KEY_DESKTOP_SIDE_NOTE_SPLIT_RATIO) ?: DEFAULT_SIDE_NOTE_SPLIT_RATIO)
            .coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO)
    )
    val sideNoteSplitRatioFlow: StateFlow<Float> = sideNoteSplitRatioState.asStateFlow()

    private val selectedCalendarsRevision = MutableStateFlow(0)
    val selectedCalendarsRevisionFlow: StateFlow<Int> = selectedCalendarsRevision.asStateFlow()

    private val googleRemindersEnabledState = MutableStateFlow(
        settings.boolean(KEY_GOOGLE_REMINDERS_DEFAULT) ?: true
    )
    val googleRemindersEnabledFlow: StateFlow<Boolean> = googleRemindersEnabledState.asStateFlow()

    private val appRemindersEnabledState = MutableStateFlow(
        settings.boolean(KEY_APP_REMINDERS_ENABLED) ?: true
    )
    val appRemindersEnabledFlow: StateFlow<Boolean> = appRemindersEnabledState.asStateFlow()

    fun setDesktopViewMode(mode: AgendaDesktopViewMode) {
        settings.setString(KEY_DESKTOP_VIEW_MODE, mode.wire)
        desktopViewModeState.value = mode
    }

    fun setStripOpen(open: Boolean) {
        settings.setBoolean(KEY_DESKTOP_STRIP_OPEN, open)
        stripOpenState.value = open
    }

    fun setBoardHeightDp(heightDp: Float) {
        val clamped = heightDp.coerceIn(MIN_AGENDA_BOARD_HEIGHT_DP, MAX_AGENDA_BOARD_HEIGHT_DP)
        settings.setFloat(KEY_DESKTOP_BOARD_HEIGHT_DP, clamped)
        boardHeightDpState.value = clamped
    }

    fun setSideNoteOpen(open: Boolean) {
        settings.setBoolean(KEY_DESKTOP_SIDE_NOTE_OPEN, open)
        sideNoteOpenState.value = open
    }

    fun setSideNoteShowPreview(preview: Boolean) {
        settings.setBoolean(KEY_DESKTOP_SIDE_NOTE_PREVIEW, preview)
        sideNoteShowPreviewState.value = preview
    }

    fun setSideNoteSplitRatio(ratio: Float) {
        val clamped = ratio.coerceIn(MIN_AGENDA_SIDE_NOTE_SPLIT_RATIO, MAX_AGENDA_SIDE_NOTE_SPLIT_RATIO)
        settings.setFloat(KEY_DESKTOP_SIDE_NOTE_SPLIT_RATIO, clamped)
        sideNoteSplitRatioState.value = clamped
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
        if (token.isNullOrEmpty()) {
            setCalendarSyncedWindow(accountEmail, calendarId, null, null)
        }
    }

    fun calendarSyncedWindow(accountEmail: String, calendarId: String): Pair<Long, Long>? {
        val raw = settings.string(syncedWindowKey(accountEmail, calendarId))?.takeIf { it.isNotEmpty() }
            ?: return null
        val sep = raw.indexOf(':')
        if (sep <= 0 || sep >= raw.lastIndex) return null
        val minDay = raw.substring(0, sep).toLongOrNull() ?: return null
        val maxDay = raw.substring(sep + 1).toLongOrNull() ?: return null
        if (maxDay < minDay) return null
        return minDay to maxDay
    }

    fun setCalendarSyncedWindow(
        accountEmail: String,
        calendarId: String,
        minEpochDay: Long?,
        maxEpochDay: Long?,
    ) {
        val value = if (minEpochDay != null && maxEpochDay != null && maxEpochDay >= minEpochDay) {
            "$minEpochDay:$maxEpochDay"
        } else {
            ""
        }
        settings.setString(syncedWindowKey(accountEmail, calendarId), value)
    }

    fun clearAllCalendarSyncState(accountEmail: String, calendarIds: Collection<String>) {
        for (calId in calendarIds) {
            setCalendarSyncToken(accountEmail, calId, null)
        }
    }

    fun lastNoteSpaceId(): Long? = settings.long(KEY_LAST_NOTE_SPACE_ID)?.takeIf { it > 0L }

    fun lastNotePlace(): NotePlace? {
        val id = settings.long(KEY_LAST_NOTE_PLACE_ID)?.takeIf { it > 0L } ?: return null
        return when (settings.string(KEY_LAST_NOTE_PLACE_KIND)) {
            "folder" -> NotePlace.Folder(id)
            "container" -> NotePlace.Container(id)
            else -> null
        }
    }

    fun setLastNoteDestination(spaceId: Long, place: NotePlace) {
        settings.setLong(KEY_LAST_NOTE_SPACE_ID, spaceId)
        when (place) {
            is NotePlace.Folder -> {
                settings.setString(KEY_LAST_NOTE_PLACE_KIND, "folder")
                settings.setLong(KEY_LAST_NOTE_PLACE_ID, place.folderId)
            }
            is NotePlace.Container -> {
                settings.setString(KEY_LAST_NOTE_PLACE_KIND, "container")
                settings.setLong(KEY_LAST_NOTE_PLACE_ID, place.containerId)
            }
        }
    }

    fun setGoogleRemindersEnabled(enabled: Boolean) {
        settings.setBoolean(KEY_GOOGLE_REMINDERS_DEFAULT, enabled)
        googleRemindersEnabledState.value = enabled
    }

    fun setAppRemindersEnabled(enabled: Boolean) {
        settings.setBoolean(KEY_APP_REMINDERS_ENABLED, enabled)
        appRemindersEnabledState.value = enabled
    }

    fun firedReminderKeys(todayEpochDay: Long): Set<String> =
        readFiredReminderEntries(todayEpochDay).keys

    fun markReminderKeysFired(keys: Collection<String>, todayEpochDay: Long) {
        if (keys.isEmpty()) return
        val entries = readFiredReminderEntries(todayEpochDay).toMutableMap()
        for (key in keys) {
            if (key.isNotBlank()) entries[key] = todayEpochDay
        }
        val encoded = entries.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        settings.setString(KEY_FIRED_REMINDER_KEYS, encoded)
    }

    fun wasAndroidNotificationPermissionAsked(): Boolean =
        settings.boolean(KEY_ANDROID_NOTIF_PERMISSION_ASKED) ?: false

    fun markAndroidNotificationPermissionAsked() {
        settings.setBoolean(KEY_ANDROID_NOTIF_PERMISSION_ASKED, true)
    }

    private fun readFiredReminderEntries(todayEpochDay: Long): Map<String, Long> {
        val raw = settings.string(KEY_FIRED_REMINDER_KEYS)?.takeIf { it.isNotEmpty() } ?: return emptyMap()
        val minDay = todayEpochDay - FIRED_REMINDER_RETENTION_DAYS
        val out = linkedMapOf<String, Long>()
        for (line in raw.lineSequence()) {
            val sep = line.lastIndexOf('\t')
            if (sep <= 0 || sep >= line.lastIndex) continue
            val key = line.substring(0, sep)
            val day = line.substring(sep + 1).toLongOrNull() ?: continue
            if (day >= minDay) out[key] = day
        }
        return out
    }

    private fun selectedKey(email: String) = "$KEY_SELECTED_CALENDARS_PREFIX${email.lowercase()}"
    private fun syncTokenKey(email: String, calendarId: String) =
        "$KEY_CALENDAR_SYNC_TOKEN_PREFIX${email.lowercase()}|$calendarId"
    private fun syncedWindowKey(email: String, calendarId: String) =
        "$KEY_CALENDAR_SYNCED_WINDOW_PREFIX${email.lowercase()}|$calendarId"
}
