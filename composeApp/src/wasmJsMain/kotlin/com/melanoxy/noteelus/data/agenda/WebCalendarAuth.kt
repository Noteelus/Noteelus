package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.data.drive.jsRevokeGoogleAccessToken
import com.melanoxy.noteelus.data.drive.requestWebOAuthToken
import com.melanoxy.noteelus.data.drive.resolvedWebClientId
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

private const val CALENDAR_AND_TASKS_SCOPES =
    "$CALENDAR_EVENTS_SCOPE $CALENDAR_LIST_READONLY_SCOPE $GOOGLE_TASKS_SCOPE"
private const val CALENDAR_REFRESH_MARGIN_MS = 90_000L

/**
 * Incremental RAM-only Google Identity Services [CalendarAuth] for Google Calendar & Tasks on Web.
 * Scopes are requested only when the user opts into Calendar/Tasks sync inside Agenda or Settings.
 */
class WebCalendarAuth(
    private val http: HttpClient,
    private val clientIdProvider: () -> String = ::resolvedWebClientId,
) : CalendarAuth {

    private data class CalendarGrant(
        val email: String,
        val accessToken: String,
        val expiresAtMillis: Long,
    ) {
        override fun toString(): String = "CalendarGrant(email=$email, accessToken=<redacted>, expiresAtMillis=$expiresAtMillis)"
    }

    private val mutex = Mutex()
    private val grants = linkedMapOf<String, CalendarGrant>()
    private val accountsMutable = MutableStateFlow<Map<String, CalendarAccountState>>(emptyMap())

    override val isAvailable: Boolean
        get() = clientIdProvider().isNotBlank()

    override val accounts: StateFlow<Map<String, CalendarAccountState>> = accountsMutable.asStateFlow()

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    override suspend fun connect(email: String): Boolean {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) return false
        val resp = requestWebOAuthToken(
            clientId = clientId,
            scope = CALENDAR_AND_TASKS_SCOPES,
            prompt = "consent",
            loginHint = email,
        )
        if (resp.accessToken.isBlank()) return false
        val actualEmail = runCatching { calendarAccountEmail(http, resp.accessToken) }.getOrNull()
        if (actualEmail == null || !actualEmail.equals(email, ignoreCase = true)) return false
        val key = email.lowercase()
        mutex.withLock {
            grants[key] = CalendarGrant(
                email = email,
                accessToken = resp.accessToken,
                expiresAtMillis = nowMillis() + resp.expiresInSeconds * 1000L,
            )
            accountsMutable.value = accountsMutable.value + (key to CalendarAccountState.Connected(email))
        }
        return true
    }

    override suspend fun connectNewAccount(): String? {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) return null
        val resp = requestWebOAuthToken(
            clientId = clientId,
            scope = CALENDAR_AND_TASKS_SCOPES,
            prompt = "select_account consent",
        )
        if (resp.accessToken.isBlank()) return null
        val email = runCatching { calendarAccountEmail(http, resp.accessToken) }.getOrNull() ?: return null
        val key = email.lowercase()
        mutex.withLock {
            grants[key] = CalendarGrant(
                email = email,
                accessToken = resp.accessToken,
                expiresAtMillis = nowMillis() + resp.expiresInSeconds * 1000L,
            )
            accountsMutable.value = accountsMutable.value + (key to CalendarAccountState.Connected(email))
        }
        return email
    }

    override suspend fun disconnect(email: String) {
        val key = email.lowercase()
        val token = mutex.withLock {
            accountsMutable.value = accountsMutable.value - key
            grants.remove(key)?.accessToken
        }
        if (token != null) jsRevokeGoogleAccessToken(token)
    }

    override suspend fun accessToken(email: String, forceRefresh: Boolean): String? {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) return null
        val key = email.lowercase()
        val current = mutex.withLock { grants[key] } ?: return null
        if (!forceRefresh && nowMillis() + CALENDAR_REFRESH_MARGIN_MS < current.expiresAtMillis) {
            return current.accessToken
        }
        val refreshed = requestWebOAuthToken(
            clientId = clientId,
            scope = CALENDAR_AND_TASKS_SCOPES,
            prompt = "",
            loginHint = current.email,
        )
        if (refreshed.accessToken.isNotBlank()) {
            val updated = current.copy(
                accessToken = refreshed.accessToken,
                expiresAtMillis = nowMillis() + refreshed.expiresInSeconds * 1000L,
            )
            mutex.withLock {
                grants[key] = updated
                accountsMutable.value = accountsMutable.value + (key to CalendarAccountState.Connected(current.email))
            }
            return updated.accessToken
        }
        mutex.withLock {
            accountsMutable.value = accountsMutable.value + (key to CalendarAccountState.MustReconnect(current.email))
        }
        return null
    }

    suspend fun clearAll() {
        val tokens = mutex.withLock {
            val all = grants.values.map { it.accessToken }
            grants.clear()
            accountsMutable.value = emptyMap()
            all
        }
        tokens.forEach { jsRevokeGoogleAccessToken(it) }
    }
}
