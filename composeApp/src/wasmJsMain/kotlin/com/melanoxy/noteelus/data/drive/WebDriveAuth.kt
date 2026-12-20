package com.melanoxy.noteelus.data.drive

import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js
import kotlin.time.Clock

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsRuntimeWebClientId(): String = js(
    "((typeof window !== 'undefined' && typeof window.__NOTEELUS_WEB_CLIENT_ID === 'string') ? window.__NOTEELUS_WEB_CLIENT_ID : '')"
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun resolvedWebClientId(): String =
    jsRuntimeWebClientId().trim().ifEmpty { GOOGLE_WEB_CLIENT_ID.trim() }

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsIsGisReady(): Boolean = js(
    "(typeof window !== 'undefined' && typeof window.google !== 'undefined' && window.google.accounts && window.google.accounts.oauth2 && typeof window.google.accounts.oauth2.initTokenClient === 'function')"
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsRequestGoogleAccessToken(
    clientId: String,
    scope: String,
    prompt: String,
    loginHint: String,
    onResult: (token: String, expiresInSeconds: Int, error: String) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            if (!window.google || !window.google.accounts || !window.google.accounts.oauth2) {
                onResult('', 0, 'gis_unavailable');
                return;
            }
            var settled = false;
            var cfg = {
                client_id: clientId,
                scope: scope,
                callback: function(resp) {
                    if (settled) return;
                    settled = true;
                    if (resp && resp.access_token) {
                        var exp = parseInt(resp.expires_in, 10);
                        onResult(String(resp.access_token), isNaN(exp) ? 3500 : exp, '');
                    } else {
                        onResult('', 0, (resp && resp.error) ? String(resp.error) : 'no_token');
                    }
                },
                error_callback: function(err) {
                    if (settled) return;
                    settled = true;
                    onResult('', 0, (err && err.type) ? String(err.type) : 'popup_error');
                }
            };
            if (loginHint && loginHint.length > 0) cfg.hint = loginHint;
            var client = window.google.accounts.oauth2.initTokenClient(cfg);
            var req = {};
            if (prompt !== null && prompt !== undefined) req.prompt = prompt;
            client.requestAccessToken(req);
        } catch (e) {
            onResult('', 0, (e && e.message) ? String(e.message) : 'exception');
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
internal fun jsRevokeGoogleAccessToken(token: String): Unit = js(
    """
    (function() {
        try {
            if (token && window.google && window.google.accounts && window.google.accounts.oauth2) {
                window.google.accounts.oauth2.revoke(token, function() {});
            }
        } catch (e) {}
    })()
    """
)

internal data class WebTokenResponse(
    val accessToken: String,
    val expiresInSeconds: Int,
    val error: String,
)

internal suspend fun requestWebOAuthToken(
    clientId: String,
    scope: String,
    prompt: String,
    loginHint: String = "",
): WebTokenResponse {
    // Wait briefly if GIS script is still loading asynchronously
    var tries = 0
    while (!jsIsGisReady() && tries < 25) {
        kotlinx.coroutines.delay(120)
        tries++
    }
    if (!jsIsGisReady()) {
        return WebTokenResponse("", 0, "gis_unavailable")
    }
    return suspendCancellableCoroutine { cont ->
        jsRequestGoogleAccessToken(clientId, scope, prompt, loginHint) { token, expiresIn, error ->
            if (cont.isActive) {
                cont.resume(WebTokenResponse(token, expiresIn, error))
            }
        }
    }
}

private const val TOKEN_REFRESH_MARGIN_MS = 90_000L

/**
 * RAM-only Google Identity Services [DriveAuth] for Noteelus Web.
 * Never persists tokens to localStorage/IndexedDB; closing the tab or signing out wipes all state.
 */
class WebDriveAuth(
    private val http: HttpClient,
    private val clientIdProvider: () -> String = ::resolvedWebClientId,
    private val onSignOutCleanup: suspend () -> Unit = {},
) : DriveAuth {

    private data class InMemoryGrant(
        val email: String,
        val accessToken: String,
        val expiresAtMillis: Long,
    )

    private val mutex = Mutex()
    private var primaryGrant: InMemoryGrant? = null
    private val secondaryGrants = linkedMapOf<String, InMemoryGrant>()
    private val secondaryViews = linkedMapOf<String, SecondaryWebDriveAuth>()

    private val initialAccount: DriveAccount =
        if (clientIdProvider().isBlank()) DriveAccount.NotSetUp else DriveAccount.SignedOut

    private val accountMutable = MutableStateFlow(initialAccount)
    override val account: StateFlow<DriveAccount> = accountMutable.asStateFlow()

    private val secondaryAccountsMutable = MutableStateFlow<List<SecondaryDriveAccount>>(emptyList())
    override val secondaryAccounts: StateFlow<List<SecondaryDriveAccount>> = secondaryAccountsMutable.asStateFlow()

    private val lastErrorMutable = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = lastErrorMutable.asStateFlow()

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    override suspend fun accessToken(forceRefresh: Boolean): String? {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) return null
        val current = mutex.withLock { primaryGrant } ?: return null
        val freshEnough = !forceRefresh && nowMillis() + TOKEN_REFRESH_MARGIN_MS < current.expiresAtMillis
        if (freshEnough) return current.accessToken

        // Attempt silent GIS refresh without interrupting the user
        val refreshed = requestWebOAuthToken(
            clientId = clientId,
            scope = DRIVE_FILE_SCOPE,
            prompt = "",
            loginHint = current.email,
        )
        if (refreshed.accessToken.isNotBlank()) {
            val updated = current.copy(
                accessToken = refreshed.accessToken,
                expiresAtMillis = nowMillis() + refreshed.expiresInSeconds * 1000L,
            )
            mutex.withLock { primaryGrant = updated }
            accountMutable.value = DriveAccount.SignedIn(updated.email)
            return updated.accessToken
        }
        // Token expired and silent refresh failed -> prompt user cleanly via MustReconnect
        accountMutable.value = DriveAccount.MustReconnect(current.email)
        return null
    }

    override suspend fun signIn() {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) {
            accountMutable.value = DriveAccount.NotSetUp
            return
        }
        lastErrorMutable.value = null
        val hint = (accountMutable.value as? DriveAccount.MustReconnect)?.email.orEmpty()
        val resp = requestWebOAuthToken(
            clientId = clientId,
            scope = DRIVE_FILE_SCOPE,
            prompt = if (hint.isBlank()) "select_account" else "",
            loginHint = hint,
        )
        if (resp.accessToken.isBlank()) {
            if (resp.error != "popup_closed" && resp.error != "access_denied") {
                lastErrorMutable.value = resp.error
            }
            return
        }
        val email = runCatching { driveAccountEmail(http, resp.accessToken) }.getOrNull()
        if (email.isNullOrBlank()) {
            lastErrorMutable.value = "email_unavailable"
            return
        }
        val grant = InMemoryGrant(
            email = email,
            accessToken = resp.accessToken,
            expiresAtMillis = nowMillis() + resp.expiresInSeconds * 1000L,
        )
        mutex.withLock { primaryGrant = grant }
        accountMutable.value = DriveAccount.SignedIn(email)
    }

    override suspend fun signInSecondary(): String? {
        val clientId = clientIdProvider()
        if (clientId.isBlank()) return null
        val resp = requestWebOAuthToken(
            clientId = clientId,
            scope = DRIVE_FILE_SCOPE,
            prompt = "select_account",
        )
        if (resp.accessToken.isBlank()) return null
        val email = runCatching { driveAccountEmail(http, resp.accessToken) }.getOrNull() ?: return null
        val key = email.lowercase()
        val primaryEmail = mutex.withLock { primaryGrant?.email?.lowercase() }
        if (key == primaryEmail) return email
        val grant = InMemoryGrant(
            email = email,
            accessToken = resp.accessToken,
            expiresAtMillis = nowMillis() + resp.expiresInSeconds * 1000L,
        )
        mutex.withLock {
            secondaryGrants[key] = grant
            secondaryViews.getOrPut(key) { SecondaryWebDriveAuth(key, email) }.setAccount(DriveAccount.SignedIn(email))
            publishSecondariesLocked()
        }
        return email
    }

    override fun authForSecondary(email: String): DriveAuth? {
        val key = email.lowercase()
        return secondaryViews[key]
    }

    override suspend fun signOut() {
        val tokensToRevoke = mutex.withLock {
            buildList {
                primaryGrant?.accessToken?.let(::add)
                secondaryGrants.values.forEach { add(it.accessToken) }
                primaryGrant = null
                secondaryGrants.clear()
                secondaryViews.clear()
                publishSecondariesLocked()
            }
        }
        tokensToRevoke.forEach { jsRevokeGoogleAccessToken(it) }
        runCatching { onSignOutCleanup() }
        accountMutable.value = if (clientIdProvider().isBlank()) DriveAccount.NotSetUp else DriveAccount.SignedOut
    }

    override suspend fun signOutSecondary(email: String) {
        val key = email.lowercase()
        val token = mutex.withLock {
            secondaryViews.remove(key)
            val removed = secondaryGrants.remove(key)
            publishSecondariesLocked()
            removed?.accessToken
        }
        if (token != null) jsRevokeGoogleAccessToken(token)
    }

    private fun publishSecondariesLocked() {
        secondaryAccountsMutable.value = secondaryGrants.entries.map { (key, grant) ->
            val state = secondaryViews[key]?.account?.value ?: DriveAccount.SignedIn(grant.email)
            SecondaryDriveAccount(email = grant.email, account = state)
        }
    }

    private inner class SecondaryWebDriveAuth(
        private val key: String,
        private val email: String,
    ) : DriveAuth {
        private val stateFlow = MutableStateFlow<DriveAccount>(DriveAccount.SignedIn(email))
        override val account: StateFlow<DriveAccount> = stateFlow.asStateFlow()

        fun setAccount(newState: DriveAccount) {
            stateFlow.value = newState
        }

        override suspend fun accessToken(forceRefresh: Boolean): String? {
            val clientId = clientIdProvider()
            if (clientId.isBlank()) return null
            val current = mutex.withLock { secondaryGrants[key] } ?: return null
            if (!forceRefresh && nowMillis() + TOKEN_REFRESH_MARGIN_MS < current.expiresAtMillis) {
                return current.accessToken
            }
            val refreshed = requestWebOAuthToken(
                clientId = clientId,
                scope = DRIVE_FILE_SCOPE,
                prompt = "",
                loginHint = email,
            )
            if (refreshed.accessToken.isNotBlank()) {
                val updated = current.copy(
                    accessToken = refreshed.accessToken,
                    expiresAtMillis = nowMillis() + refreshed.expiresInSeconds * 1000L,
                )
                mutex.withLock {
                    secondaryGrants[key] = updated
                    stateFlow.value = DriveAccount.SignedIn(email)
                    publishSecondariesLocked()
                }
                return updated.accessToken
            }
            mutex.withLock {
                stateFlow.value = DriveAccount.MustReconnect(email)
                publishSecondariesLocked()
            }
            return null
        }

        override suspend fun signIn() {
            val clientId = clientIdProvider()
            if (clientId.isBlank()) return
            val resp = requestWebOAuthToken(
                clientId = clientId,
                scope = DRIVE_FILE_SCOPE,
                prompt = "",
                loginHint = email,
            )
            if (resp.accessToken.isNotBlank()) {
                mutex.withLock {
                    secondaryGrants[key] = InMemoryGrant(
                        email = email,
                        accessToken = resp.accessToken,
                        expiresAtMillis = nowMillis() + resp.expiresInSeconds * 1000L,
                    )
                    stateFlow.value = DriveAccount.SignedIn(email)
                    publishSecondariesLocked()
                }
            }
        }

        override suspend fun signOut() {
            signOutSecondary(email)
        }
    }
}
