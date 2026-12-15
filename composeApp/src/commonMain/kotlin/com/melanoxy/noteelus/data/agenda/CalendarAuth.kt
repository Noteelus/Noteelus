package com.melanoxy.noteelus.data.agenda

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val CALENDAR_EVENTS_SCOPE = "https://www.googleapis.com/auth/calendar.events"
const val CALENDAR_LIST_READONLY_SCOPE = "https://www.googleapis.com/auth/calendar.calendarlist.readonly"
const val GOOGLE_TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"

sealed interface CalendarAccountState {
    data object NotSetUp : CalendarAccountState
    data object Disconnected : CalendarAccountState
    data class Connected(val email: String) : CalendarAccountState
    data class MustReconnect(val email: String) : CalendarAccountState
}

/**
 * Incremental OAuth grant for Google Calendar per Google account email.
 * Keeps initial Drive sign-in (`drive.file` only) untouched until the user enables Calendar.
 */
interface CalendarAuth {
    val isAvailable: Boolean get() = true

    val accounts: StateFlow<Map<String, CalendarAccountState>>

    fun stateFor(email: String): CalendarAccountState =
        accounts.value[email.lowercase()] ?: CalendarAccountState.Disconnected

    suspend fun connect(email: String): Boolean

    suspend fun connectNewAccount(): String? = null

    suspend fun disconnect(email: String)

    suspend fun accessToken(email: String, forceRefresh: Boolean = false): String?
}

class UnavailableCalendarAuth : CalendarAuth {
    private val state = MutableStateFlow<Map<String, CalendarAccountState>>(emptyMap())
    override val isAvailable: Boolean = false
    override val accounts: StateFlow<Map<String, CalendarAccountState>> = state.asStateFlow()
    override fun stateFor(email: String): CalendarAccountState = CalendarAccountState.NotSetUp
    override suspend fun connect(email: String): Boolean = false
    override suspend fun connectNewAccount(): String? = null
    override suspend fun disconnect(email: String) {}
    override suspend fun accessToken(email: String, forceRefresh: Boolean): String? = null
}
