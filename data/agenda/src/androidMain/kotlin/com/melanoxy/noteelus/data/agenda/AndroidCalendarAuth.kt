package com.melanoxy.noteelus.data.agenda

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.data.drive.DriveSignInActivity
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val CAL_PREFS = "calendar_accounts"
private const val CAL_EMAILS = "emails"
private const val CAL_RECONNECT_PREFIX = "mustReconnect:"
private const val TOKEN_REUSE_MILLIS = 10 * 60_000L

class AndroidCalendarAuth(
    context: Context,
    private val http: HttpClient,
) : CalendarAuth {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(CAL_PREFS, Context.MODE_PRIVATE)
    private val client = Identity.getAuthorizationClient(appContext)
    private val calendarOnlyScopes = listOf(Scope(CALENDAR_EVENTS_SCOPE), Scope(CALENDAR_LIST_READONLY_SCOPE))
    private val scopes = calendarOnlyScopes + Scope(GOOGLE_TASKS_SCOPE)

    private val mutex = Mutex()
    private val tokenByEmail = linkedMapOf<String, Pair<String, Long>>()
    private val statesByEmail = linkedMapOf<String, CalendarAccountState>()
    private val accountsState = MutableStateFlow(loadInitial())
    override val accounts: StateFlow<Map<String, CalendarAccountState>> = accountsState.asStateFlow()

    private fun loadInitial(): Map<String, CalendarAccountState> {
        val saved = prefs.getStringSet(CAL_EMAILS, emptySet()).orEmpty()
        for (email in saved) {
            val key = email.lowercase()
            val mustReconnect = prefs.getBoolean("$CAL_RECONNECT_PREFIX$key", false)
            statesByEmail[key] = if (mustReconnect) {
                CalendarAccountState.MustReconnect(email)
            } else {
                CalendarAccountState.Connected(email)
            }
        }
        return statesByEmail.toMap()
    }

    override suspend fun accessToken(email: String, forceRefresh: Boolean): String? = mutex.withLock {
        val key = email.lowercase()
        val currentState = statesByEmail[key] as? CalendarAccountState.Connected ?: return@withLock null
        val cached = tokenByEmail[key]
        if (forceRefresh && cached != null) {
            runCatching { client.clearToken(ClearTokenRequest.builder().setToken(cached.first).build()).await() }
            tokenByEmail.remove(key)
        } else if (cached != null && SystemClock.elapsedRealtime() - cached.second < TOKEN_REUSE_MILLIS) {
            return@withLock cached.first
        }

        var result = try {
            client.authorize(
                AuthorizationRequest.builder()
                    .setRequestedScopes(scopes)
                    .setAccount(Account(currentState.email, "com.google"))
                    .build()
            ).await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: ApiException) {
            if (e.statusCode in OFFLINE_CODES) throw DriveException.Offline()
            return@withLock null
        }

        if (result.hasResolution() || result.accessToken == null) {
            // Fall back to Calendar-only scopes so existing users keep Calendar sync active until reconnecting for Tasks.
            result = try {
                client.authorize(
                    AuthorizationRequest.builder()
                        .setRequestedScopes(calendarOnlyScopes)
                        .setAccount(Account(currentState.email, "com.google"))
                        .build()
                ).await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: ApiException) {
                if (e.statusCode in OFFLINE_CODES) throw DriveException.Offline()
                return@withLock null
            }
        }

        if (result.hasResolution() || result.accessToken == null) {
            tokenByEmail.remove(key)
            prefs.edit().putBoolean("$CAL_RECONNECT_PREFIX$key", true).apply()
            statesByEmail[key] = CalendarAccountState.MustReconnect(currentState.email)
            accountsState.value = statesByEmail.toMap()
            return@withLock null
        }

        val token = result.accessToken!!
        tokenByEmail[key] = token to SystemClock.elapsedRealtime()
        token
    }

    override suspend fun connect(email: String): Boolean {
        if (email.isBlank()) return false
        return try {
            var result = client.authorize(
                AuthorizationRequest.builder()
                    .setRequestedScopes(scopes)
                    .setAccount(Account(email, "com.google"))
                    .build()
            ).await()
            if (result.hasResolution()) {
                val answer = consent(result.pendingIntent ?: return false) ?: return false
                result = client.getAuthorizationResultFromIntent(answer)
            }
            val accessToken = result.accessToken ?: return false
            if (CALENDAR_EVENTS_SCOPE !in result.grantedScopes) return false
            recordConnected(email, accessToken)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun connectNewAccount(): String? = try {
        var result = client.authorize(
            AuthorizationRequest.builder()
                .setRequestedScopes(scopes)
                .build()
        ).await()
        if (result.hasResolution()) {
            val answer = consent(result.pendingIntent ?: return null) ?: return null
            result = client.getAuthorizationResultFromIntent(answer)
        }
        val accessToken = result.accessToken ?: return null
        if (CALENDAR_EVENTS_SCOPE !in result.grantedScopes) return null
        val email = calendarAccountEmail(http, accessToken) ?: return null
        recordConnected(email, accessToken)
        email
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    suspend fun adoptGrant(email: String, accessToken: String) {
        if (email.isBlank() || accessToken.isBlank()) return
        recordConnected(email, accessToken)
    }

    private suspend fun recordConnected(email: String, accessToken: String) {
        val key = email.lowercase()
        mutex.withLock {
            tokenByEmail[key] = accessToken to SystemClock.elapsedRealtime()
            statesByEmail[key] = CalendarAccountState.Connected(email)
            val existing = prefs.getStringSet(CAL_EMAILS, emptySet()).orEmpty().toMutableSet()
            existing += email
            prefs.edit()
                .putStringSet(CAL_EMAILS, existing)
                .putBoolean("$CAL_RECONNECT_PREFIX$key", false)
                .apply()
            accountsState.value = statesByEmail.toMap()
        }
    }

    override suspend fun disconnect(email: String) {
        val key = email.lowercase()
        mutex.withLock {
            val cached = tokenByEmail.remove(key)
            if (cached != null) {
                runCatching { client.clearToken(ClearTokenRequest.builder().setToken(cached.first).build()).await() }
            }
            statesByEmail.remove(key)
            val existing = prefs.getStringSet(CAL_EMAILS, emptySet()).orEmpty()
                .filterNot { it.equals(email, ignoreCase = true) }
                .toSet()
            prefs.edit()
                .putStringSet(CAL_EMAILS, existing)
                .remove("$CAL_RECONNECT_PREFIX$key")
                .apply()
            accountsState.value = statesByEmail.toMap()
        }
    }

    private suspend fun consent(screen: PendingIntent): Intent? {
        val answer = CompletableDeferred<Intent?>()
        DriveSignInActivity.answer?.complete(null)
        DriveSignInActivity.answer = answer
        appContext.startActivity(
            Intent(appContext, DriveSignInActivity::class.java)
                .putExtra(DriveSignInActivity.SCREEN, screen)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return answer.await()
    }

    private companion object {
        val OFFLINE_CODES = setOf(
            CommonStatusCodes.NETWORK_ERROR,
            CommonStatusCodes.TIMEOUT,
            CommonStatusCodes.INTERRUPTED,
        )
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
