package com.melanoxy.noteelus.data.agenda

import com.melanoxy.noteelus.core.drive.CALENDAR_EVENTS_SCOPE
import com.melanoxy.noteelus.core.drive.CALENDAR_LIST_READONLY_SCOPE
import com.melanoxy.noteelus.core.drive.DriveException
import com.melanoxy.noteelus.core.drive.GOOGLE_TASKS_SCOPE
import com.melanoxy.noteelus.data.drive.LoopbackReceiver
import com.melanoxy.noteelus.data.drive.LoopbackRedirect
import com.melanoxy.noteelus.data.drive.authorizationUrl
import com.melanoxy.noteelus.core.drive.driveAccountEmail
import com.melanoxy.noteelus.data.drive.openInBrowser
import com.melanoxy.noteelus.data.drive.pkceChallenge
import com.melanoxy.noteelus.data.drive.randomUrlSafe
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.notee.NoteeKey
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

const val CALENDAR_KEYCHAIN_SERVICE = "com.melanoxy.noteelus.calendar"
private const val KEY_PREFIX = "cal:"
private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
private const val EARLY_MILLIS = 60_000L

class DesktopCalendarAuth(
    private val clientId: String,
    private val clientSecret: String,
    private val http: HttpClient,
    private val store: NoteeKeyStore,
    private val openBrowser: (String) -> Boolean = ::openInBrowser,
    private val timeout: Duration = 5.minutes,
    private val now: () -> Long = System::currentTimeMillis,
) : CalendarAuth {

    private inner class Slot(
        val emailKey: String,
        val displayEmail: String,
    ) {
        val mutex = Mutex()
        var refreshToken: String? = null
        var accessToken: String? = null
        var expiresAt: Long = 0L
        var state: CalendarAccountState = CalendarAccountState.Disconnected
    }

    private val pendingSignIn = AtomicReference<LoopbackReceiver?>(null)
    private val slots = ConcurrentHashMap<String, Slot>()
    private val accountsState = MutableStateFlow<Map<String, CalendarAccountState>>(emptyMap())
    override val isAvailable: Boolean get() = clientSecret.isNotEmpty()
    override val accounts: StateFlow<Map<String, CalendarAccountState>> = accountsState.asStateFlow()

    init {
        if (clientSecret.isNotEmpty()) {
            store.keys()
                .filter { it.name.lowercase().startsWith(KEY_PREFIX) }
                .forEach { info ->
                    val key = info.name.lowercase()
                    val email = info.host.ifEmpty { key.removePrefix(KEY_PREFIX) }
                    val kept = store.keyOf(key)
                    val slot = Slot(key.removePrefix(KEY_PREFIX), email)
                    if (kept != null) {
                        slot.refreshToken = kept.secret.takeIf { it.isNotEmpty() }
                        slot.state = if (kept.secret.isEmpty()) {
                            CalendarAccountState.MustReconnect(email)
                        } else {
                            CalendarAccountState.Connected(email)
                        }
                        slots[slot.emailKey] = slot
                    }
                }
            refreshSnapshot()
        }
    }

    private fun refreshSnapshot() {
        accountsState.value = slots.mapValues { it.value.state }
    }

    override fun stateFor(email: String): CalendarAccountState {
        if (clientSecret.isEmpty()) return CalendarAccountState.NotSetUp
        return slots[email.lowercase()]?.state ?: CalendarAccountState.Disconnected
    }

    override suspend fun accessToken(email: String, forceRefresh: Boolean): String? {
        if (clientSecret.isEmpty()) return null
        val key = email.lowercase()
        val slot = slots[key] ?: return null
        return slot.mutex.withLock {
            if (slot.state !is CalendarAccountState.Connected) return@withLock null
            val current = slot.accessToken
            if (!forceRefresh && current != null && now() < slot.expiresAt - EARLY_MILLIS) {
                return@withLock current
            }
            val refresh = slot.refreshToken
                ?: withContext(Dispatchers.IO) { store.keyOf("$KEY_PREFIX$key") }?.secret?.takeIf { it.isNotEmpty() }
            if (refresh == null) {
                markMustReconnect(slot)
                return@withLock null
            }
            when (val answer = tokenCall("refresh_token" to refresh, "grant_type" to "refresh_token")) {
                is CalTokenAnswer.Granted -> {
                    slot.refreshToken = refresh
                    slot.accessToken = answer.accessToken
                    slot.expiresAt = now() + answer.expiresInSeconds * 1000
                    answer.accessToken
                }
                CalTokenAnswer.InvalidGrant -> {
                    markMustReconnect(slot)
                    null
                }
            }
        }
    }

    override suspend fun connect(email: String): Boolean {
        if (clientSecret.isEmpty() || email.isBlank()) return false
        val signedIn = runOAuthLoopback(
            loginHint = email,
            selectAccount = false,
            expectedEmail = email,
        ) ?: return false
        saveConnectedSlot(signedIn)
        return true
    }

    override suspend fun connectNewAccount(): String? {
        if (clientSecret.isEmpty()) return null
        val signedIn = runOAuthLoopback(
            loginHint = null,
            selectAccount = true,
            expectedEmail = null,
        ) ?: return null
        saveConnectedSlot(signedIn)
        return signedIn.email
    }

    suspend fun adoptGrant(
        email: String,
        refreshToken: String,
        accessToken: String,
        expiresInSeconds: Long,
    ) {
        if (clientSecret.isEmpty() || email.isBlank() || refreshToken.isBlank()) return
        saveConnectedSlot(
            CalendarGrantResult(
                email = email,
                accessToken = accessToken,
                expiresInSeconds = expiresInSeconds,
                refreshToken = refreshToken,
            )
        )
    }

    private suspend fun runOAuthLoopback(
        loginHint: String?,
        selectAccount: Boolean,
        expectedEmail: String?,
    ): CalendarGrantResult? = withContext(Dispatchers.IO) {
        val verifier = randomUrlSafe(32)
        val state = randomUrlSafe(16)
        val receiver = try {
            LoopbackReceiver(state)
        } catch (_: java.io.IOException) {
            return@withContext null
        }
        pendingSignIn.getAndSet(receiver)?.replace()
        try {
            val url = authorizationUrl(
                clientId = clientId,
                redirectUri = receiver.redirectUri,
                challenge = pkceChallenge(verifier),
                state = state,
                loginHint = loginHint,
                selectAccount = selectAccount,
                scopes = listOf(CALENDAR_EVENTS_SCOPE, CALENDAR_LIST_READONLY_SCOPE, GOOGLE_TASKS_SCOPE),
                includeGrantedScopes = expectedEmail != null,
                forceConsent = expectedEmail != null,
            )
            if (!openBrowser(url)) return@withContext null
            val redirect = withTimeoutOrNull(timeout) { receiver.await() }
            val code = (redirect as? LoopbackRedirect.Code)?.code ?: return@withContext null
            receiver.close()
            exchangeCodeForCalendarGrant(code, verifier, receiver.redirectUri, expectedEmail = expectedEmail)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            receiver.close()
            pendingSignIn.compareAndSet(receiver, null)
        }
    }

    private suspend fun saveConnectedSlot(signedIn: CalendarGrantResult) {
        val key = signedIn.email.lowercase()
        val slot = slots.computeIfAbsent(key) { Slot(key, signedIn.email) }
        slot.mutex.withLock {
            slot.refreshToken = signedIn.refreshToken
            slot.accessToken = signedIn.accessToken
            slot.expiresAt = now() + signedIn.expiresInSeconds * 1000
            slot.state = CalendarAccountState.Connected(signedIn.email)
            withContext(Dispatchers.IO) {
                store.save("$KEY_PREFIX$key", NoteeKey(signedIn.email, signedIn.refreshToken))
            }
        }
        refreshSnapshot()
    }

    override suspend fun disconnect(email: String) {
        val key = email.lowercase()
        val slot = slots.remove(key)
        if (slot != null) {
            slot.mutex.withLock {
                slot.refreshToken = null
                slot.accessToken = null
                slot.expiresAt = 0L
                slot.state = CalendarAccountState.Disconnected
                withContext(Dispatchers.IO) { store.delete("$KEY_PREFIX$key") }
            }
        } else {
            withContext(Dispatchers.IO) { store.delete("$KEY_PREFIX$key") }
        }
        refreshSnapshot()
    }

    private fun markMustReconnect(slot: Slot) {
        slot.refreshToken = null
        slot.accessToken = null
        slot.expiresAt = 0L
        slot.state = CalendarAccountState.MustReconnect(slot.displayEmail)
        store.save("$KEY_PREFIX${slot.emailKey}", NoteeKey(slot.displayEmail, ""))
        refreshSnapshot()
    }

    private suspend fun exchangeCodeForCalendarGrant(
        code: String,
        verifier: String,
        redirectUri: String,
        expectedEmail: String?,
    ): CalendarGrantResult? {
        val answer = tokenCall(
            "code" to code,
            "code_verifier" to verifier,
            "redirect_uri" to redirectUri,
            "grant_type" to "authorization_code",
        )
        val granted = answer as? CalTokenAnswer.Granted ?: return null
        val fallbackRefresh = expectedEmail?.lowercase()?.let { key ->
            slots[key]?.refreshToken ?: store.keyOf("$KEY_PREFIX$key")?.secret?.takeIf { it.isNotEmpty() }
        }
        val refresh = granted.refreshToken ?: fallbackRefresh ?: return null
        val hasRequiredScope = CALENDAR_EVENTS_SCOPE in granted.scopes ||
            (expectedEmail != null && GOOGLE_TASKS_SCOPE in granted.scopes)
        if (!hasRequiredScope) return null
        val resolvedEmail = calendarAccountEmail(http, granted.accessToken)
            ?: runCatching { driveAccountEmail(http, granted.accessToken) }.getOrNull()
        if (expectedEmail != null && resolvedEmail != null && !resolvedEmail.equals(expectedEmail, ignoreCase = true)) {
            return null
        }
        val finalEmail = resolvedEmail ?: expectedEmail ?: return null
        return CalendarGrantResult(
            email = finalEmail,
            accessToken = granted.accessToken,
            expiresInSeconds = granted.expiresInSeconds,
            refreshToken = refresh,
        )
    }

    private suspend fun tokenCall(vararg values: Pair<String, String>): CalTokenAnswer {
        val (status, body) = try {
            val response = http.submitForm(
                TOKEN_URL,
                parameters {
                    append("client_id", clientId)
                    append("client_secret", clientSecret)
                    values.forEach { (name, value) -> append(name, value) }
                },
            )
            response.status.value to response.bodyAsText()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw DriveException.Offline()
        }
        if (status in 200..299) {
            val parsed = runCatching { calAuthJson.decodeFromString<CalTokenJson>(body) }.getOrNull()
                ?: throw DriveException.Http(status, null)
            if (parsed.access_token.isEmpty()) throw DriveException.Http(status, null)
            return CalTokenAnswer.Granted(
                accessToken = parsed.access_token,
                expiresInSeconds = parsed.expires_in,
                refreshToken = parsed.refresh_token,
                scopes = parsed.scope.split(' ').toSet(),
            )
        }
        val err = runCatching { calAuthJson.decodeFromString<CalTokenErrorJson>(body).error }.getOrNull()
        if (err == "invalid_grant") return CalTokenAnswer.InvalidGrant
        throw DriveException.Http(status, err)
    }

    private class CalendarGrantResult(
        val email: String,
        val accessToken: String,
        val expiresInSeconds: Long,
        val refreshToken: String,
    )

    private sealed interface CalTokenAnswer {
        class Granted(
            val accessToken: String,
            val expiresInSeconds: Long,
            val refreshToken: String?,
            val scopes: Set<String>,
        ) : CalTokenAnswer

        data object InvalidGrant : CalTokenAnswer
    }
}

private val calAuthJson = Json { ignoreUnknownKeys = true }

@Suppress("PropertyName")
@Serializable
private class CalTokenJson(
    val access_token: String = "",
    val expires_in: Long = 3600,
    val refresh_token: String? = null,
    val scope: String = "",
)

@Serializable
private class CalTokenErrorJson(val error: String? = null)
